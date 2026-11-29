/*
 * Purpose: Loads one campsite's full details, ratings and reviews for the
 * admin, and removes the ones that break the app's policy.
 * Outstanding issues: None known.
 * AI use: GLM 5.3 Flash (Z.ai), through OpenCode, helped Raghav Sethi write
 * this Flow 27 moderation controller, its state and its retry behavior,
 * following CampsiteReviewController; human review is pending. Flow 24 (#44):
 * the same assistant helped expand it with the campsite's photo for the full
 * details view; human review is pending.
 */
package com.lambda.campsite.controller

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.lambda.campsite.LambdaApplication
import com.lambda.campsite.model.Campsite
import com.lambda.campsite.model.CampsiteReview
import com.lambda.campsite.model.Rating
import com.lambda.campsite.model.repository.CampsiteRatingRepository
import com.lambda.campsite.model.repository.CampsiteRepository
import com.lambda.campsite.model.repository.CampsiteReviewRepository
import com.lambda.campsite.model.repository.ImageRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Which saved item a moderation action names. A rating and a review from the
 * same entrant share their author ID, so removing one has to say which kind
 * it means.
 *
 * @property isRating `true` for a rating, `false` for a written review.
 * @property id the author's ID, which is the document ID of either kind.
 */
data class ModerationItemId(val isRating: Boolean, val id: String)

/**
 * Moderation state for one campsite (US 03.09.01, 03.10.01).
 *
 * @property campsite the campsite being moderated, with its live average rating.
 * @property photoUrl where to load the campsite's promo photo from, or `null`
 *   while it's loading, when there's no photo, or when its address couldn't
 *   be found.
 * @property ratings its star ratings, newest first.
 * @property reviews its written reviews, newest first.
 * @property isLoading whether the campsite, ratings and reviews are still loading.
 * @property loadFailed whether their live listeners failed and can be retried.
 * @property pendingRemoval the item the admin asked to remove, awaiting confirmation.
 * @property removing the item whose removal is in progress.
 * @property removalFailed the removal that failed and can be retried.
 * @property removed the last item that was removed, for an announcement.
 */
data class AdminCampsiteModerationUiState(
    val campsite: Campsite? = null,
    val photoUrl: String? = null,
    val ratings: List<Rating> = emptyList(),
    val reviews: List<CampsiteReview> = emptyList(),
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val pendingRemoval: ModerationItemId? = null,
    val removing: ModerationItemId? = null,
    val removalFailed: ModerationItemId? = null,
    val removed: ModerationItemId? = null,
)

/**
 * The admin's moderation of one campsite's ratings and reviews. Removals run
 * against the server and the lists refresh live, so a removed rating leaves
 * the average and a removed review leaves the details screens on their own.
 */
class AdminCampsiteModerationController(
    private val campsiteId: String,
    private val campsiteRepository: CampsiteRepository,
    private val ratingRepository: CampsiteRatingRepository,
    private val reviewRepository: CampsiteReviewRepository,
    private val imageRepository: ImageRepository? = null,
) : ViewModel() {
    private val mutableState = MutableStateFlow(AdminCampsiteModerationUiState())
    /** The current moderation state. The screen reads it with `collectAsStateWithLifecycle()`. */
    val state: StateFlow<AdminCampsiteModerationUiState> = mutableState.asStateFlow()
    private var listener: Job? = null
    private var shownImageId: String? = null

    init { observe() }

    /** Asks for confirmation before removing [item], since a removal is permanent. */
    fun onRemoveRequested(item: ModerationItemId) {
        mutableState.update {
            if (it.removing != null) it
            else it.copy(pendingRemoval = item, removed = null, removalFailed = null)
        }
    }

    /** Closes the confirmation without removing anything. */
    fun onRemovalDismissed() {
        mutableState.update { it.copy(pendingRemoval = null) }
    }

    /** Removes the confirmed rating or review, or keeps the request for a retry. */
    fun onRemovalConfirmed() {
        val item = mutableState.value.pendingRemoval ?: return
        if (mutableState.value.removing != null) return
        mutableState.update {
            it.copy(pendingRemoval = null, removing = item, removalFailed = null, removed = null)
        }
        viewModelScope.launch {
            try {
                if (item.isRating) ratingRepository.remove(campsiteId, item.id)
                else reviewRepository.remove(campsiteId, item.id)
                // The live listener drops the row and updateRatingStats fixes
                // the average; the state only records the result for the
                // screen to announce.
                mutableState.update { it.copy(removing = null, removed = item) }
            } catch (failure: CancellationException) {
                throw failure
            } catch (_: Exception) {
                mutableState.update {
                    it.copy(removing = null, removalFailed = item, removed = null)
                }
            }
        }
    }

    /** Retries the removal that failed. */
    fun onRemovalRetry() {
        val failed = mutableState.value.removalFailed ?: return
        mutableState.update { it.copy(pendingRemoval = failed, removalFailed = null) }
        onRemovalConfirmed()
    }

    /** Starts the campsite, rating and review listeners again after a load failure. */
    fun onRetry() = observe()

    private fun observe() {
        listener?.cancel()
        shownImageId = null
        mutableState.update { it.copy(isLoading = true, loadFailed = false, photoUrl = null) }
        listener = viewModelScope.launch {
            combine(
                campsiteRepository.campsite(campsiteId),
                ratingRepository.ratings(campsiteId),
                reviewRepository.reviews(campsiteId),
            ) { campsite, ratings, reviews ->
                Triple(campsite, ratings, reviews)
            }
                .catch {
                    if (it is CancellationException) throw it
                    mutableState.update { it.copy(isLoading = false, loadFailed = true) }
                }
                .collect { (campsite, ratings, reviews) ->
                    mutableState.update {
                        it.copy(campsite = campsite, ratings = ratings, reviews = reviews,
                            isLoading = false, loadFailed = false)
                    }
                    if (campsite?.imageId != shownImageId) {
                        shownImageId = campsite?.imageId
                        findPhoto(campsite?.imageId)
                    }
                }
        }
    }

    // Offline, the photo address can't be found, so the placeholder stays.
    private fun findPhoto(imageId: String?) {
        val images = imageRepository ?: return
        if (imageId == null) {
            mutableState.update { it.copy(photoUrl = null) }
            return
        }
        viewModelScope.launch {
            val url = try {
                images.downloadUrl(imageId)
            } catch (failure: CancellationException) {
                throw failure
            } catch (_: Exception) {
                null
            }
            if (shownImageId == imageId) mutableState.update { it.copy(photoUrl = url) }
        }
    }

    companion object {
        /** Supplies the repositories for one moderation route. */
        fun createFactory(campsiteId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                    as LambdaApplication
                AdminCampsiteModerationController(campsiteId,
                    app.container.campsiteRepository, app.container.campsiteRatingRepository,
                    app.container.campsiteReviewRepository, app.container.imageRepository)
            }
        }
    }
}
