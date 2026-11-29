/*
 * Purpose: Loads one profile with its photo for the admin's profile details
 * screen (US 03.05.01).
 * Outstanding issues: None known.
 * AI use: GLM 5.3 Flash (Z.ai), through OpenCode, helped Raghav Sethi write
 * this Flow 24 details controller, following ProfilePhotoController; human
 * review is pending.
 */
package com.lambda.campsite.controller

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.lambda.campsite.LambdaApplication
import com.lambda.campsite.model.Profile
import com.lambda.campsite.model.Role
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
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * State for the admin's profile details screen (US 03.05.01).
 *
 * @property profile the profile being viewed, or `null` while it's still
 *   loading or if there's no such profile.
 * @property isLoading whether the profile is still loading.
 * @property loadFailed whether the live listener failed and can be retried.
 * @property photoUrl where to load the profile photo from, or `null` while
 *   it's loading, when there's no photo, or when its address couldn't be
 *   found. The screen shows the person's initials until it's set.
 */
data class AdminProfileDetailsUiState(
    val profile: Profile? = null,
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val photoUrl: String? = null,
    val activeCampsiteCount: Int = 0,
    val isCurrentUser: Boolean = false,
    val pendingAction: AdminProfileAction? = null,
    val isSaving: Boolean = false,
    val actionFailed: Boolean = false,
    val completedAction: AdminProfileAction? = null,
)

/** The two policy actions available from an admin's profile details. */
enum class AdminProfileAction { REMOVE_PROFILE, BAN_OWNER }

/**
 * Watches one profile for the admin's profile details screen. The security
 * rules let admins read any profile; for a non-admin opening someone else's,
 * the listener fails and the screen shows the load failure.
 */
class AdminProfileDetailsController(
    private val deviceId: String,
    private val profileRepository: ProfileRepository,
    private val imageRepository: ImageRepository,
    private val campsiteRepository: CampsiteRepository? = null,
) : ViewModel() {
    private val mutableState = MutableStateFlow(AdminProfileDetailsUiState())
    /** The current details state. The screen reads it with `collectAsStateWithLifecycle()`. */
    val state: StateFlow<AdminProfileDetailsUiState> = mutableState.asStateFlow()
    private var listener: Job? = null
    private var shownImageId: String? = null

    init { observe() }

    /** Starts the profile listener again after a load failure. */
    fun onRetry() = observe()

    /** Asks for confirmation before removing another user's profile. */
    fun onRemoveProfileRequested() = requestAction(AdminProfileAction.REMOVE_PROFILE)

    /** Asks for confirmation before permanently removing another user's Owner role. */
    fun onBanOwnerRequested() = requestAction(AdminProfileAction.BAN_OWNER)

    private fun requestAction(action: AdminProfileAction) {
        mutableState.update { current ->
            val profile = current.profile
            if (current.isLoading || current.isSaving || current.isCurrentUser ||
                profile == null || profile.removed ||
                (action == AdminProfileAction.BAN_OWNER &&
                    (!profile.hasRole(Role.OWNER) || profile.ownerBanned))) current
            else current.copy(pendingAction = action, actionFailed = false, completedAction = null)
        }
    }

    /** Closes the confirmation without changing the profile. */
    fun onActionDismissed() {
        mutableState.update { if (it.isSaving) it else it.copy(pendingAction = null, actionFailed = false) }
    }

    /** Performs the confirmed action. The dialog stays open if it needs a retry. */
    fun onActionConfirmed() {
        val current = mutableState.value
        val action = current.pendingAction ?: return
        if (current.isSaving || current.isCurrentUser || current.profile == null ||
            current.profile.removed) return
        mutableState.update { it.copy(isSaving = true, actionFailed = false) }
        viewModelScope.launch {
            try {
                when (action) {
                    AdminProfileAction.REMOVE_PROFILE -> profileRepository.removeProfile(deviceId)
                    AdminProfileAction.BAN_OWNER -> profileRepository.banOwner(deviceId)
                }
                mutableState.update { it.copy(isSaving = false, pendingAction = null,
                    completedAction = action) }
            } catch (failure: CancellationException) {
                throw failure
            } catch (_: Exception) {
                mutableState.update { it.copy(isSaving = false, actionFailed = true) }
            }
        }
    }

    private fun observe() {
        listener?.cancel()
        shownImageId = null
        mutableState.update { it.copy(isLoading = true, loadFailed = false, photoUrl = null) }
        listener = viewModelScope.launch {
            combine(profileRepository.profile(deviceId), profileRepository.currentProfile(),
                campsiteRepository?.allCampsites() ?: flowOf(emptyList())) { profile, current, campsites ->
                Triple(profile, current.deviceId,
                    campsites.count { it.ownerId == deviceId && it.published })
            }
                .catch {
                    if (it is CancellationException) throw it
                    mutableState.update { it.copy(isLoading = false, loadFailed = true) }
                }
                .collect { (profile, currentUserId, activeCount) ->
                    mutableState.update { it.copy(profile = profile, isLoading = false,
                        loadFailed = false, activeCampsiteCount = activeCount,
                        isCurrentUser = currentUserId == deviceId) }
                    if (profile?.imageId != shownImageId) {
                        shownImageId = profile?.imageId
                        findPhoto(profile?.imageId)
                    }
                }
        }
    }

    // Offline, the photo address can't be found, so the initials stay.
    private fun findPhoto(imageId: String?) {
        if (imageId == null) {
            mutableState.update { it.copy(photoUrl = null) }
            return
        }
        viewModelScope.launch {
            val url = try {
                imageRepository.downloadUrl(imageId)
            } catch (failure: CancellationException) {
                throw failure
            } catch (_: Exception) {
                null
            }
            if (shownImageId == imageId) mutableState.update { it.copy(photoUrl = url) }
        }
    }

    companion object {
        /** Supplies the repositories for one profile details route. */
        fun createFactory(deviceId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                    as LambdaApplication
                AdminProfileDetailsController(
                    deviceId,
                    app.container.profileRepository,
                    app.container.imageRepository,
                    app.container.campsiteRepository,
                )
            }
        }
    }
}
