/*
 * Purpose: Loads one campsite's full details, ratings and reviews for the
 * admin, and removes the ones that break the app's policy. Also removes the
 * campsite itself (US 03.01.01, Flow 25, #41), warning first if an open
 * lottery or active reservation still covers it.
 * Outstanding issues: None known.
 * AI use: GLM 5.3 Flash (Z.ai), through OpenCode, helped Raghav Sethi write
 * this Flow 27 moderation controller, its state and its retry behavior,
 * following CampsiteReviewController; human review is pending. Flow 24 (#44):
 * the same assistant helped expand it with the campsite's photo for the full
 * details view; human review is pending.
 *
 * The campsite removal flow was added by Aarush Bhat with the assistance of
 * Claude Sonnet 5 (Anthropic), through Claude Code, in November 2026. Aarush
 * Bhat reviewed and committed it.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
 * Addanki load the removal warning apart from the ratings and reviews, and
 * keep the confirmation open while the campsite is removed (#41), on
 * November 28, 2026. Sashreek Addanki reviewed it.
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
import com.lambda.campsite.model.LotteryStatus
import com.lambda.campsite.model.Rating
import com.lambda.campsite.model.ReservationStatus
import com.lambda.campsite.model.repository.CampsiteRatingRepository
import com.lambda.campsite.model.repository.CampsiteRepository
import com.lambda.campsite.model.repository.CampsiteReviewRepository
import com.lambda.campsite.model.repository.ImageRepository
import com.lambda.campsite.model.repository.LotteryRepository
import com.lambda.campsite.model.repository.ReservationRepository
import java.time.LocalDate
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
 * @property hasActiveLottery `true` if an OPEN lottery covers this campsite.
 * @property hasActiveReservation `true` if a CONFIRMED reservation at this
 *   campsite hasn't checked out yet.
 * @property confirmingCampsiteRemoval `true` while the confirm-removal dialog is showing.
 * @property removingCampsite `true` while the campsite's own removal is in progress.
 * @property campsiteRemoved `true` once the campsite itself has been removed.
 * @property campsiteRemovalFailed `true` if the campsite's removal failed and can be retried.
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
    val hasActiveLottery: Boolean = false,
    val hasActiveReservation: Boolean = false,
    val confirmingCampsiteRemoval: Boolean = false,
    val removingCampsite: Boolean = false,
    val campsiteRemoved: Boolean = false,
    val campsiteRemovalFailed: Boolean = false,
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
    private val lotteryRepository: LotteryRepository,
    private val reservationRepository: ReservationRepository,
    private val imageRepository: ImageRepository? = null,
) : ViewModel() {
    private val mutableState = MutableStateFlow(AdminCampsiteModerationUiState())
    /** The current moderation state. The screen reads it with `collectAsStateWithLifecycle()`. */
    val state: StateFlow<AdminCampsiteModerationUiState> = mutableState.asStateFlow()
    private var listener: Job? = null
    private var shownImageId: String? = null
    private var warningListener: Job? = null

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

    /** Starts the campsite, rating, review and warning listeners again after a load failure. */
    fun onRetry() = observe()

    /**
     * Opens the confirm-removal dialog for the campsite itself (US 03.01.01).
     * The dialog warns if [AdminCampsiteModerationUiState.hasActiveLottery]
     * or [AdminCampsiteModerationUiState.hasActiveReservation] is set, but
     * removal always proceeds on confirm either way: a policy-violating
     * campsite is more likely, not less, to have something active on it,
     * and there is no separate admin flow to wind those down first.
     */
    fun onRemoveCampsiteClicked() {
        mutableState.update { it.copy(confirmingCampsiteRemoval = true, campsiteRemovalFailed = false) }
    }

    /** Closes the confirm-removal dialog without removing the campsite. */
    fun onRemoveCampsiteDismissed() {
        mutableState.update { it.copy(confirmingCampsiteRemoval = false) }
    }

    /**
     * Removes the campsite regardless of any active lottery or reservation
     * (US 03.01.01). The confirmation stays open, showing progress, until the
     * delete finishes.
     */
    fun onRemoveCampsiteConfirmed() {
        if (mutableState.value.removingCampsite) return
        mutableState.update { it.copy(removingCampsite = true, campsiteRemovalFailed = false) }
        viewModelScope.launch {
            try {
                campsiteRepository.delete(campsiteId)
                mutableState.update {
                    it.copy(removingCampsite = false, confirmingCampsiteRemoval = false, campsiteRemoved = true)
                }
            } catch (failure: CancellationException) {
                throw failure
            } catch (_: Exception) {
                mutableState.update {
                    it.copy(removingCampsite = false, confirmingCampsiteRemoval = false, campsiteRemovalFailed = true)
                }
            }
        }
    }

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
        observeWarning()
    }

    // The warning has its own listener, so if the lottery or reservation
    // query fails, the ratings and reviews still load and the campsite can
    // still be removed, just without the warning.
    private fun observeWarning() {
        warningListener?.cancel()
        warningListener = viewModelScope.launch {
            combine(
                lotteryRepository.lotteriesFor(campsiteId),
                reservationRepository.reservationsFor(campsiteId),
            ) { lotteries, reservations ->
                val today = LocalDate.now()
                Pair(
                    lotteries.any { it.status == LotteryStatus.OPEN },
                    reservations.any { it.status == ReservationStatus.CONFIRMED && today.isBefore(it.checkOut) },
                )
            }
                .catch {
                    if (it is CancellationException) throw it
                    emit(Pair(false, false))
                }
                .collect { (lottery, reservation) ->
                    mutableState.update { it.copy(hasActiveLottery = lottery, hasActiveReservation = reservation) }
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
                    app.container.campsiteReviewRepository, app.container.lotteryRepository,
                    app.container.reservationRepository, app.container.imageRepository)
            }
        }
    }
}
