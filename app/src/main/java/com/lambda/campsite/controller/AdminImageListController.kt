/*
 * Purpose: Loads every uploaded image for the admin, works out which campsite
 * or profile each one belongs to, and removes one on the admin's behalf
 * (US 03.06.01).
 * Outstanding issues: None known.
 * AI use: GLM 5.3 Flash (Z.ai), through OpenCode, helped Raghav Sethi write
 * this Flow 24 image list controller, its owner lookup and its removal
 * states, following AdminCampsiteModerationController; human review is
 * pending.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
 * Addanki name the person who uploaded each image, instead of the campsite,
 * on November 30, 2026. Sashreek Addanki reviewed it.
 */
package com.lambda.campsite.controller

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.lambda.campsite.LambdaApplication
import com.lambda.campsite.model.Campsite
import com.lambda.campsite.model.Image
import com.lambda.campsite.model.Profile
import com.lambda.campsite.model.repository.CampsiteRepository
import com.lambda.campsite.model.repository.ImageRepository
import com.lambda.campsite.model.repository.ProfileRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Which campsite or profile an image belongs to. */
enum class ImageOwnerKind {
    /** The promo photo of the campsite named in the owner info. */
    CAMPSITE,

    /** The profile photo of the person named in the owner info. */
    PROFILE,

    /** An uploaded photo no campsite or profile points at any more. */
    UNUSED,
}

/**
 * The campsite or profile an image belongs to (US 03.06.01). Image documents
 * only store who uploaded them, so the controller matches every image ID
 * against the campsites' and profiles' `imageId`s.
 *
 * @property kind whether it belongs to a campsite, a profile, or nothing.
 * @property name the campsite's or person's name, or `null` when [kind] is
 *   [ImageOwnerKind.UNUSED].
 * @property ownerId the image document's uploader, for the details line.
 * @property uploaderName the uploader's name, for "Uploaded by …", or `null`
 *   when nobody with that ID has a name.
 */
data class ImageOwnerInfo(
    val kind: ImageOwnerKind,
    val name: String?,
    val ownerId: String,
    val uploaderName: String? = null,
)

/**
 * State for the admin's image list (US 03.06.01).
 *
 * @property images every uploaded image, campsite promo photos and profile
 *   photos alike, sorted by ID so the list holds still.
 * @property owners which campsite or profile each image belongs to, by image ID.
 * @property urls each image's Storage download URL, by image ID. A `null`
 *   value means the address couldn't be found and the row shows a
 *   placeholder.
 * @property isLoading whether the images, campsites and profiles are still
 *   loading.
 * @property loadFailed whether their live listeners failed and can be retried.
 * @property pendingRemoval the image ID the admin asked to remove, awaiting
 *   confirmation.
 * @property removing the image ID whose removal is in progress.
 * @property removalFailed the removal that failed and can be retried.
 * @property removed the last image ID that was removed, for an announcement.
 */
data class AdminImageListUiState(
    val images: List<Image> = emptyList(),
    val owners: Map<String, ImageOwnerInfo> = emptyMap(),
    val urls: Map<String, String?> = emptyMap(),
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val pendingRemoval: String? = null,
    val removing: String? = null,
    val removalFailed: String? = null,
    val removed: String? = null,
)

/**
 * The admin's view of every uploaded image. The list and its owner labels
 * refresh on their own as images are uploaded, attached and removed, and a
 * removal runs against the server: the clean-up Cloud Function then deletes
 * the file and the owner falls back to its placeholder.
 */
class AdminImageListController(
    private val imageRepository: ImageRepository,
    private val campsiteRepository: CampsiteRepository,
    private val profileRepository: ProfileRepository,
) : ViewModel() {
    private val mutableState = MutableStateFlow(AdminImageListUiState())
    /** The current image list state. The screen reads it with `collectAsStateWithLifecycle()`. */
    val state: StateFlow<AdminImageListUiState> = mutableState.asStateFlow()
    private var listener: Job? = null
    private val urlsInFlight = mutableSetOf<String>()

    init { observe() }

    /** Asks for confirmation before removing the image with [imageId], since a removal is permanent. */
    fun onRemoveRequested(imageId: String) {
        mutableState.update {
            if (it.removing != null) it
            else it.copy(pendingRemoval = imageId, removed = null, removalFailed = null)
        }
    }

    /** Closes the confirmation without removing anything. */
    fun onRemovalDismissed() {
        mutableState.update { it.copy(pendingRemoval = null) }
    }

    /** Removes the confirmed image, or keeps the request for a retry. */
    fun onRemovalConfirmed() {
        val imageId = mutableState.value.pendingRemoval ?: return
        if (mutableState.value.removing != null) return
        mutableState.update {
            it.copy(pendingRemoval = null, removing = imageId, removalFailed = null, removed = null)
        }
        viewModelScope.launch {
            try {
                imageRepository.remove(imageId)
                // The live listener drops the row on its own; the clean-up
                // Cloud Function deletes the file and clears the owner. The
                // state only records the result for the screen to announce.
                mutableState.update { it.copy(removing = null, removed = imageId) }
            } catch (failure: CancellationException) {
                throw failure
            } catch (_: Exception) {
                mutableState.update {
                    it.copy(removing = null, removalFailed = imageId, removed = null)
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

    /** Starts the image, campsite and profile listeners again after a load failure. */
    fun onRetry() = observe()

    private fun observe() {
        listener?.cancel()
        mutableState.update { it.copy(isLoading = true, loadFailed = false) }
        listener = viewModelScope.launch {
            combine(
                imageRepository.allImages(),
                campsiteRepository.allCampsites(),
                profileRepository.allProfiles(),
            ) { images, campsites, profiles ->
                images to ownersByImageId(images, campsites, profiles)
            }
                .catch {
                    if (it is CancellationException) throw it
                    mutableState.update { it.copy(isLoading = false, loadFailed = true) }
                }
                .collect { (images, owners) ->
                    val sorted = images.sortedBy(Image::id)
                    mutableState.update {
                        it.copy(
                            images = sorted,
                            owners = owners,
                            isLoading = false,
                            loadFailed = false,
                        )
                    }
                    sorted.forEach { image -> findUrl(image.id) }
                }
        }
    }

    // Image documents only store who uploaded them, so showing which campsite
    // or profile an image belongs to needs a lookup against both collections
    // (US 03.06.01). An image no owner points at any more, like a replaced
    // photo, shows as unused.
    private fun ownersByImageId(
        images: List<Image>,
        campsites: List<Campsite>,
        profiles: List<Profile>,
    ): Map<String, ImageOwnerInfo> {
        val owners = mutableMapOf<String, ImageOwnerInfo>()
        // "Uploaded by" names a person: the campsite's owner, not the campsite.
        val names = profiles.associate { it.deviceId to it.name.takeIf(String::isNotBlank) }
        campsites.forEach { campsite ->
            campsite.imageId?.let { imageId ->
                owners[imageId] = ImageOwnerInfo(ImageOwnerKind.CAMPSITE, campsite.name, campsite.ownerId,
                    campsite.ownerName.takeIf(String::isNotBlank) ?: names[campsite.ownerId])
            }
        }
        profiles.forEach { profile ->
            profile.imageId?.let { imageId ->
                owners[imageId] = ImageOwnerInfo(ImageOwnerKind.PROFILE, profile.name, profile.deviceId,
                    profile.name.takeIf(String::isNotBlank))
            }
        }
        images.forEach { image ->
            owners.getOrPut(image.id) { ImageOwnerInfo(ImageOwnerKind.UNUSED, null, image.ownerId, names[image.ownerId]) }
        }
        return owners
    }

    // The rows load their previews one address at a time, like the profile
    // photo does. A failed address leaves a null, and the row keeps its
    // placeholder instead of trying again in a loop.
    private fun findUrl(imageId: String) {
        if (imageId in urlsInFlight || state.value.urls.containsKey(imageId)) return
        urlsInFlight += imageId
        viewModelScope.launch {
            val url = try {
                imageRepository.downloadUrl(imageId)
            } catch (failure: CancellationException) {
                throw failure
            } catch (_: Exception) {
                null
            }
            urlsInFlight -= imageId
            mutableState.update { it.copy(urls = it.urls + (imageId to url)) }
        }
    }

    companion object {
        /** Supplies the repositories for the admin images tab. */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                    as LambdaApplication
                AdminImageListController(
                    app.container.imageRepository,
                    app.container.campsiteRepository,
                    app.container.profileRepository,
                )
            }
        }
    }
}
