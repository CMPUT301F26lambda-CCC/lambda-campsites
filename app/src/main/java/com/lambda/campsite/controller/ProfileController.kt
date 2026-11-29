// Flow 23 (#203): GPT-6 through Codex assisted Lalith Valluru with role selection and restriction checks.
/*
 * Purpose: the controller (an Android ViewModel) for the profile screen and
 * for which role the app is used as. It sits between the profile screens
 * and ProfileRepository in the app's MVC design.
 *
 * Outstanding issues:
 * - onPushTokenAvailable isn't a user action like the other `on` methods.
 *   It lives here because this controller already owns the profile.
 *   Running it from LambdaApplication instead would also run it during
 *   every instrumented test, racing the tests' own profile writes.
 *
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code, helped write
 * this file in October 2026. It helped with the Kotlin code, the ViewModel and
 * StateFlow setup, syntax and KDoc. It also helped add the load error when the
 * profile moved to Firestore. Sashreek Addanki reviewed it, ran the tests and
 * committed it.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, also helped
 * Sashreek Addanki add onPushTokenAvailable, on November 1, 2026. Sashreek
 * Addanki reviewed it.
 *
 * Flow 14: Harmanjoth Kaur added onFinishFirstLaunch, onSaveProfile, onEditProfileClosed and
 *  onSetNotificationsOn (November 2026).
 * AI use: GPT-6 (OpenAI), used through the ChatGPT website in November 2026 connect
 * onSetNotificationsOn to the Settings screen's notifications toggle, resolve an error with the
 * toggle and KDoc. Harmanjoth Kaur reviewed it, ran and committed it.
 */
package com.lambda.campsite.controller

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.lambda.campsite.LambdaApplication
import com.lambda.campsite.model.Profile
import com.lambda.campsite.model.CampsitePreferences
import com.lambda.campsite.model.Role
import com.lambda.campsite.model.repository.ProfileRepository
import com.lambda.campsite.model.repository.ProfileSignInException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Why the last profile action didn't work. The screen turns each one into a message. */
enum class ProfileError {
    /** The profile doesn't hold the role the user tried to switch to. */
    ROLE_NOT_HELD,

    /** An admin banned this profile from being an owner (US 03.07.01). */
    OWNER_BANNED,

    /** The profile couldn't be saved, for example because the phone is offline. */
    SAVE_FAILED,

    /** The profile couldn't be loaded, for example because Firestore refused to send it. */
    LOAD_FAILED,

    /** The confirmed profile deletion could not be completed. */
    DELETE_FAILED,
}

/**
 * Everything the profile screen and the nav bar need.
 *
 * @property profile the signed-in profile, or `null` while it's still loading.
 * @property activeRole the role the app is being used as, which picks the nav bar.
 * @property error why the last action failed, or `null` if it worked.
 * @property isDeleting whether the confirmed profile deletion is still running.
 * @property isSavingPreferences whether a featured choice save is in progress.
 */
data class ProfileUiState(
    val profile: Profile? = null,
    val activeRole: Role = Role.ENTRANT,
    val error: ProfileError? = null,
    val isDeleting: Boolean = false,
    val isSavingPreferences: Boolean = false,
)

/**
 * Controller for the profile screen and for the role the app is used as
 * (US 03.11.01). It's an Android [ViewModel], so it survives screen rotation.
 *
 * It listens to [repository] for profile changes and publishes [state] for the
 * screens to show. Each `on` method handles one user action, except
 * [onPushTokenAvailable], which `MainActivity` calls when the app starts.
 *
 * @param repository where the profile is loaded from and saved to.
 */
class ProfileController(
    private val repository: ProfileRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(ProfileUiState())
    private var tokenForProfile: Pair<String, String>? = null

    /** The current state. Screens read it with `collectAsStateWithLifecycle()`. */
    val state: StateFlow<ProfileUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                repository.resumePendingDeletion()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = ProfileError.LOAD_FAILED) }
                return@launch
            }
            repository.currentProfile()
                // Without this, a loading error would crash the app.
                .catch { _state.update { it.copy(error = ProfileError.LOAD_FAILED) } }
                .collect { profile ->
                    _state.update { current ->
                        // If the active role was taken away, for example by an admin, go back to entrant.
                        val role = if (profile.hasRole(current.activeRole) &&
                            !(current.activeRole == Role.OWNER && profile.ownerBanned)
                        ) current.activeRole else Role.ENTRANT
                        current.copy(
                            profile = profile,
                            activeRole = role,
                            isDeleting = current.isDeleting && profile.deviceId == current.profile?.deviceId,
                        )
                    }
                }
        }
    }

    /** Switches the app to [role], for the "Use the app as" buttons (US 03.11.01). */
    fun onSwitchRole(role: Role) {
        val profile = _state.value.profile ?: return
        if (profile.removed) return
        if (role == Role.OWNER && profile.ownerBanned) {
            _state.update { it.copy(error = ProfileError.OWNER_BANNED) }
            return
        }
        if (!profile.hasRole(role)) {
            _state.update { it.copy(error = ProfileError.ROLE_NOT_HELD) }
            return
        }
        _state.update { it.copy(activeRole = role, error = null) }
    }

    /** Selects a held role, or requests Owner without ever granting Admin (Flow 23, #203). */
    fun onRoleSelected(role: Role) {
        val profile = _state.value.profile ?: return
        if (profile.removed) return
        if (role == Role.OWNER && !profile.hasRole(Role.OWNER)) onBecomeOwner()
        else onSwitchRole(role)
    }

    /**
     * Adds the owner role and switches to owner mode, for "List your campsite".
     * Refused while an admin's ban is in place (US 03.07.01).
     */
    fun onBecomeOwner() {
        val profile = _state.value.profile ?: return
        if (profile.removed) return
        if (profile.ownerBanned) {
            _state.update { it.copy(error = ProfileError.OWNER_BANNED) }
            return
        }
        viewModelScope.launch {
            try {
                repository.addOwnerRole()
                _state.update { it.copy(activeRole = Role.OWNER, error = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = ProfileError.SAVE_FAILED) }
            }
        }
    }

    /**
     * Saves [token], this device's current FCM token, if the profile doesn't
     * hold it yet (US 01.10.01). `MainActivity` calls it every time the app
     * starts, so a token `FcmTokenService` couldn't save, or one the first
     * launch's profile create wiped, is put back.
     *
     * MainActivity calls this whenever the profile UID changes. A failed save
     * shows no error, since the user didn't ask for it; the next app start
     * or a missing-token profile update tries again.
     */
    fun onPushTokenAvailable(token: String, expectedUid: String? = null) {
        val profile = _state.value.profile ?: return
        if (profile.removed || _state.value.isDeleting ||
            (expectedUid != null && expectedUid != profile.deviceId)) return
        tokenForProfile = profile.deviceId to token
        if (profile.pushToken == token) return
        viewModelScope.launch {
            try {
                repository.savePushToken(token)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Nothing to show the user. The next start tries again.
            }
        }
    }

    /**
     * Saves the user's name and their agreement to the current app policy
     * when they finish the first-launch screen (US 01.11.01).
     *
     * @param name the name entered by the user.
     */
    fun onFinishFirstLaunch(name: String) {

        val profile = _state.value.profile ?: return
        if (profile.removed) return

        viewModelScope.launch {
            try {
                repository.save(
                    profile.copy(
                        name = name.trim(),
                        policyVersionAgreed = 1,
                        // A token update can still be in flight while the
                        // user finishes onboarding. Keep that token in the
                        // whole-document profile save.
                        pushToken = profile.pushToken ?: tokenForProfile
                            ?.takeIf { it.first == profile.deviceId }?.second,
                    )
                )
                _state.update { it.copy(error = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update {
                    it.copy(error = ProfileError.SAVE_FAILED)
                }
            }
        }
    }

    /**
     * Saves the updated profile information after the user edits their profile.
     *(US 01.07.03 – Update personal information, #51).
     * Checks whether the name, email or phone number has changed before saving.
     * If no changes are detected, invokes [onSaved] without making an unnecessary
     * repository update.
     *
     * If changes are detected, creates an updated copy of the existing profile
     * and saves it through [ProfileRepository]. On successful saving, clears
     * any existing error and invokes [onSaved] so the screen can return to
     * the Profile screen. If saving fails, updates the controller state with
     * [ProfileError.SAVE_FAILED].
     *
     * @param name the updated name entered by the user.
     * @param email the updated email address entered by the user.
     * @param phone the updated phone number entered by the user.
     * @param onSaved callback invoked after a successful save or when no
     *                profile changes are detected.
     */
    fun onSaveProfile(name: String, email: String, phone: String, onSaved: () -> Unit = {}) {
        val profile = _state.value.profile ?: return
        if (profile.removed) return
        if (name.trim() == profile.name &&
            email.trim() == profile.email &&
            phone.trim() == profile.phone.orEmpty()
        ) {
            onSaved()
            return
        }
        viewModelScope.launch {
            try {
                repository.save(
                    profile.copy(name = name.trim(), email = email.trim(), phone = phone.trim()),
                )
                _state.update { it.copy(error = null) }
                onSaved()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = ProfileError.SAVE_FAILED) }
            }
        }
    }

    /** Saves or clears the entrant's featured choices without replacing their other profile fields. */
    fun onSaveCampsitePreferences(preferences: CampsitePreferences, onSaved: () -> Unit = {}) {
        if (_state.value.profile == null || _state.value.profile?.removed == true ||
            _state.value.isDeleting || _state.value.isSavingPreferences) return
        if (!preferences.isValid()) {
            _state.update { it.copy(error = ProfileError.SAVE_FAILED) }
            return
        }
        _state.update { it.copy(isSavingPreferences = true, error = null) }
        viewModelScope.launch {
            try {
                repository.saveCampsitePreferences(preferences)
                _state.update { it.copy(isSavingPreferences = false, error = null) }
                onSaved()
            } catch (failure: CancellationException) {
                throw failure
            } catch (_: Exception) {
                _state.update { it.copy(isSavingPreferences = false, error = ProfileError.SAVE_FAILED) }
            }
        }
    }
    /**
     * Clears any existing profile error when the user closes the Edit Profile screen.
     *US 01.07.03
     * Resets the error field in [ProfileUiState] to null while preserving
     * the remaining state, preventing previous error messages from appearing
     * when the user opens the Edit Profile screen again.
     */
    fun onEditProfileClosed() {
        _state.update { it.copy(error = null) }
    }

    /** Deletes the profile after confirmation (US 01.08.01). */
    fun onDeleteProfile() {
        if (_state.value.profile == null || _state.value.isDeleting) return
        _state.update { it.copy(isDeleting = true, error = null) }
        viewModelScope.launch {
            try {
                // The repository switches to a new anonymous user after the
                // delete. Its empty profile opens FirstLaunchScreen.
                repository.deleteCurrentProfile()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ProfileSignInException) {
                _state.update {
                    it.copy(profile = null, isDeleting = false, error = ProfileError.LOAD_FAILED)
                }
            } catch (e: Exception) {
                _state.update { it.copy(isDeleting = false, error = ProfileError.DELETE_FAILED) }
            }
        }
    }

    /** Clears the error once the screen has shown it. */
    fun onErrorShown() {
        _state.update { it.copy(error = null) }
    }

    companion object {
        /** Creates a [ProfileController] with the app's repository from the AppContainer. */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                    as LambdaApplication
                ProfileController(application.container.profileRepository)
            }
        }
    }
    /**
     * Updates the user's notification preference
     * (US 01.10.01)
     * Checks whether the user's notification preference has changed before
     * saving. If the preference is already set to the requested value,
     * no unnecessary repository update is performed.
     *
     * Creates an updated copy of the existing profile with the new
     * notification preference and saves it through [ProfileRepository].
     * On successful saving, clears any existing error. If saving fails,
     * updates the controller state with [ProfileError.SAVE_FAILED].
     *
     * @param enabled true to enable notifications or false to opt out
     *                 of notifications.
     */
    fun onSetNotificationsOn(enabled: Boolean) {
        val profile = _state.value.profile ?: return
        if (profile.notificationsOn == enabled) return
        viewModelScope.launch {
            try {
                repository.save(profile.copy(notificationsOn = enabled))
                _state.update { it.copy(error = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = ProfileError.SAVE_FAILED) }
            }
        }
    }
}
