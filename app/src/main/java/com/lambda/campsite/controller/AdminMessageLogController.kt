/*
 * Purpose: the admin's message log (US 03.12.01, Flow 26). It listens to
 * every message owners and entrants have sent each other, newest first, so
 * the log stays current as new ones are sent. Each entry shows who sent it,
 * who it was to, what it said and when. The admin can search the log by the
 * sender's or recipient's name or ID: the search applies when they press the
 * search button, like the notification log.
 *
 * Outstanding issues: none known.
 */
/*
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code in November
 * 2026, helped Harmanjoth Kaur with the Kotlin code for combining messages,
 * conversations and names, and with the KDoc. Harmanjoth Kaur reviewed and
 * committed it.
 */
package com.lambda.campsite.controller

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.google.firebase.Timestamp
import com.lambda.campsite.LambdaApplication
import com.lambda.campsite.model.Conversation
import com.lambda.campsite.model.LoggedMessage
import com.lambda.campsite.model.repository.ConversationRepository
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

/**
 * One message in the admin's message log (US 03.12.01).
 * @property id the message's ID.
 * @property reservationId the reservation the conversation is about.
 * @property senderId who sent it.
 * @property recipientId who it was sent to, or `null` if its conversation
 *   can't be found.
 * @property fromOwner `true` when the campsite's owner sent it, `false` when
 *   the entrant did.
 * @property text what the message said.
 * @property sentAt when it was sent.
 */
data class AdminMessageLogEntry(
    val id: String,
    val reservationId: String,
    val senderId: String,
    val recipientId: String?,
    val fromOwner: Boolean,
    val text: String,
    val sentAt: Timestamp,
)

/**
 * What the admin's message log shows (US 03.12.01).
 * @property messages the messages that match [submittedQuery], newest first.
 * @property names each person's name by their ID, so the log shows names instead of IDs.
 * @property query the text in the search box, which isn't applied until the
 *   admin presses search.
 * @property submittedQuery the search that's applied, or blank for every message.
 * @property isLoading `true` until the messages load for the first time.
 * @property loadFailed `true` when the messages couldn't load.
 */
data class AdminMessageLogUiState(
    val messages: List<AdminMessageLogEntry> = emptyList(),
    val names: Map<String, String> = emptyMap(),
    val query: String = "",
    val submittedQuery: String = "",
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
)

/**
 * Shows the admin every message owners and entrants sent each other, and
 * lets them search it by person (US 03.12.01).
 *
 * A message only stores who sent it, so its conversation gives the other
 * person: the owner's messages go to the guest, and the guest's to the
 * owner. The list is live, so a message sent while the admin has the log
 * open appears straight away. A message matches the search when the
 * sender's or recipient's name or ID contains the search text, ignoring
 * capital letters.
 *
 * @param conversations where every conversation and message is loaded from.
 * @param profiles where everyone's names come from.
 */
class AdminMessageLogController(
    private val conversations: ConversationRepository,
    private val profiles: ProfileRepository,
) : ViewModel() {
    private var all = emptyList<AdminMessageLogEntry>()
    private var names = emptyMap<String, String>()
    private var listener: Job? = null
    private val mutableState = MutableStateFlow(AdminMessageLogUiState())

    /** State collected by the Logs screen. */
    val state: StateFlow<AdminMessageLogUiState> = mutableState.asStateFlow()

    init {
        observe()
    }

    /** Changes the text in the search box without applying it yet. */
    fun onQueryChanged(query: String) {
        mutableState.update { it.copy(query = query) }
    }

    /** Applies the text in the search box, so only matching messages show. */
    fun onSearch() {
        val query = state.value.query.trim()
        mutableState.update { it.copy(submittedQuery = query, messages = matching(query)) }
    }

    /** Clears the search, so every message shows again. */
    fun onClearSearch() {
        mutableState.update { it.copy(query = "", submittedQuery = "", messages = all) }
    }

    /** Starts listening again after the messages couldn't load. */
    fun onRetry() = observe()

    private fun observe() {
        listener?.cancel()
        mutableState.update { it.copy(isLoading = true, loadFailed = false) }
        listener = viewModelScope.launch {
            combine(
                conversations.allMessages(),
                conversations.allConversations(),
                // Without names the log still works, and shows IDs instead.
                profiles.allProfiles().catch { emit(emptyList()) },
            ) { messages, chats, people ->
                entries(messages, chats.associateBy { it.id }) to people.associate { it.deviceId to it.name }
            }
                .catch { failure ->
                    if (failure is CancellationException) throw failure
                    mutableState.update { it.copy(isLoading = false, loadFailed = true) }
                }
                .collect { (loaded, loadedNames) ->
                    all = loaded
                    names = loadedNames
                    mutableState.update {
                        it.copy(
                            messages = matching(it.submittedQuery),
                            names = loadedNames,
                            isLoading = false,
                            loadFailed = false,
                        )
                    }
                }
        }
    }

    private fun entries(messages: List<LoggedMessage>, chats: Map<String, Conversation>): List<AdminMessageLogEntry> =
        messages.map { logged ->
            val chat = chats[logged.reservationId]
            val fromOwner = logged.message.senderId == chat?.ownerId
            AdminMessageLogEntry(
                id = logged.message.id,
                reservationId = logged.reservationId,
                senderId = logged.message.senderId,
                recipientId = chat?.let { if (fromOwner) it.guestId else it.ownerId },
                fromOwner = fromOwner,
                text = logged.message.text,
                sentAt = logged.message.sentAt,
            )
        }

    private fun matching(query: String): List<AdminMessageLogEntry> =
        if (query.isBlank()) all else all.filter { entry ->
            listOfNotNull(entry.senderId, entry.recipientId).any { id ->
                id.contains(query, ignoreCase = true) ||
                        names[id].orEmpty().contains(query, ignoreCase = true)
            }
        }

    companion object {
        /** Creates the controller with the app's conversation and profile repositories. */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as LambdaApplication
                AdminMessageLogController(app.container.conversationRepository, app.container.profileRepository)
            }
        }
    }
}