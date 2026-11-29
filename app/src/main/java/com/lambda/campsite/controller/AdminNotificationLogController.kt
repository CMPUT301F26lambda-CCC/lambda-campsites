/*
 * Purpose: the admin's notification log (US 03.08.01, Flow 26). It listens to
 * every notification the app has sent, newest first, so the log stays current
 * as new ones are sent. The admin can search the log by recipient: the search
 * applies when they press the search button, like the entrant's campsite search.
 *
 * Outstanding issues:none
 */
/*
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code in November
 * 2026, helped Harmanjoth Kaur with the Kotlin code for the live list and the
 * recipient search, and with the KDoc. Harmanjoth Kaur reviewed and committed it.
 */
package com.lambda.campsite.controller

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.lambda.campsite.LambdaApplication
import com.lambda.campsite.model.Notification
import com.lambda.campsite.model.repository.NotificationRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.lambda.campsite.model.repository.ProfileRepository
import kotlinx.coroutines.flow.combine

/**
 * What the admin's notification log shows (US 03.08.01).
 * @property notifications the notifications that match [submittedQuery], newest first.
 * @property names each recipient's name by their ID, so the log shows names instead of IDs.
 * @property query the text in the search box, which isn't applied until the
 *   admin presses search.
 * @property submittedQuery the search that's applied, or blank for every notification.
 * @property isLoading `true` until the notifications load for the first time.
 * @property loadFailed `true` when the notifications couldn't load.
 */
data class AdminNotificationLogUiState(
    val notifications: List<Notification> = emptyList(),
    val names: Map<String, String> = emptyMap(),
    val query: String = "",
    val submittedQuery: String = "",
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
)

/**
 * Shows the admin every notification sent to entrants and owners, and lets
 * them search it by recipient (US 03.08.01).
 *
 * The list is live, so a notification sent while the admin has the log open
 * appears straight away. A notification matches the search when the recipient's name or ID contains
 * the search text, ignoring capital letters.
 *
 * @param repository where every notification is loaded from.
 */
class AdminNotificationLogController(
    private val repository: NotificationRepository,
    private val profiles: ProfileRepository,
) : ViewModel() {
    private var all = emptyList<Notification>()
    private var names = emptyMap<String, String>()
    private var listener: Job? = null
    private val mutableState = MutableStateFlow(AdminNotificationLogUiState())

    /** State collected by the Logs screen. */
    val state: StateFlow<AdminNotificationLogUiState> = mutableState.asStateFlow()

    init {
        observe()
    }

    /** Changes the text in the search box without applying it yet. */
    fun onQueryChanged(query: String) {
        mutableState.update { it.copy(query = query) }
    }

    /** Applies the text in the search box, so only matching notifications show. */
    fun onSearch() {
        val query = state.value.query.trim()
        mutableState.update { it.copy(submittedQuery = query, notifications = matching(query)) }
    }

    /** Clears the search, so every notification shows again. */
    fun onClearSearch() {
        mutableState.update { it.copy(query = "", submittedQuery = "", notifications = all) }
    }

    /** Starts listening again after the notifications couldn't load. */
    fun onRetry() = observe()

    private fun observe() {
        listener?.cancel()
        mutableState.update { it.copy(isLoading = true, loadFailed = false) }
        listener = viewModelScope.launch {
            combine(
                repository.allNotifications(),
                // Without names the log still works, and shows IDs instead.
                profiles.allProfiles().catch { emit(emptyList()) },
            ) { loaded, people -> loaded to people.associate { it.deviceId to it.name } }
                .catch { failure ->
                    if (failure is CancellationException) throw failure
                    mutableState.update { it.copy(isLoading = false, loadFailed = true) }
                }
                .collect { (loaded, loadedNames) ->
                    all = loaded
                    names = loadedNames
                    mutableState.update {
                        it.copy(
                            notifications = matching(it.submittedQuery),
                            names = loadedNames,
                            isLoading = false,
                            loadFailed = false,
                        )
                    }
                }
        }
    }

    private fun matching(query: String): List<Notification> =
        if (query.isBlank()) all else all.filter {
            it.recipientId.contains(query, ignoreCase = true) ||
                    names[it.recipientId].orEmpty().contains(query, ignoreCase = true)
        }

    companion object {
        /** Creates the controller with the app's notification repository. */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as LambdaApplication
                AdminNotificationLogController(app.container.notificationRepository, app.container.profileRepository)
            }
        }
    }
}
