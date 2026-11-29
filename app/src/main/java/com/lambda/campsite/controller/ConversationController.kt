/*
 * Purpose: Keeps one reservation conversation's live messages and send state for Flow 20.
 * Outstanding issues: None known.
 */
package com.lambda.campsite.controller

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.lambda.campsite.LambdaApplication
import com.lambda.campsite.model.Message
import com.lambda.campsite.model.repository.ConversationRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Screen state for a single reservation chat (US 02.12.01 and 01.14.01).
 * @property messages visible messages, oldest first, including loaded earlier pages.
 * @property draft text in the composer, kept if sending fails.
 * @property isLoading whether opening the conversation or its first page is pending.
 * @property loadFailed whether opening or listening failed.
 * @property isSending whether a message write is pending.
 * @property sendFailed whether the current draft can be retried.
 * @property isLoadingOlder whether an earlier page is being fetched.
 * @property hasOlder whether an earlier page might still exist.
 * @property olderLoadFailed whether the earlier page can be retried.
 */
data class ConversationUiState(
    val messages: List<Message> = emptyList(),
    val draft: String = "",
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val isSending: Boolean = false,
    val sendFailed: Boolean = false,
    val isLoadingOlder: Boolean = false,
    val hasOlder: Boolean = false,
    val olderLoadFailed: Boolean = false,
)

/** Loads a live chat and sends messages through [ConversationRepository]. */
class ConversationController(
    private val reservationId: String,
    private val repository: ConversationRepository,
    private val pageSize: Int = 20,
) : ViewModel() {
    private val mutableState = MutableStateFlow(ConversationUiState())
    /** Live messages and the current send or loading result for the chat screen. */
    val state: StateFlow<ConversationUiState> = mutableState.asStateFlow()
    private var listener: Job? = null
    private var readJob: Job? = null
    private var latest: List<Message> = emptyList()
    private var older: List<Message> = emptyList()

    init { observe() }

    /** Changes the message being composed; editing clears an earlier send error. */
    fun onDraftChanged(text: String) {
        mutableState.update { it.copy(draft = text, sendFailed = false) }
    }

    /** Sends the current draft, or retries it after a failed send. */
    fun onSend() {
        val text = state.value.draft.trim()
        if (text.isEmpty() || state.value.isSending || state.value.isLoading || state.value.loadFailed) return
        mutableState.update { it.copy(isSending = true, sendFailed = false) }
        viewModelScope.launch {
            try {
                repository.sendMessage(reservationId, text)
                mutableState.update { it.copy(draft = "", isSending = false) }
            } catch (failure: CancellationException) {
                throw failure
            } catch (_: Exception) {
                mutableState.update { it.copy(isSending = false, sendFailed = true) }
            }
        }
    }

    /** Loads the next older page while the newest page stays live. */
    fun onLoadOlder() {
        val current = state.value
        if (!current.hasOlder || current.isLoadingOlder || current.messages.isEmpty()) return
        val before = current.messages.first()
        mutableState.update { it.copy(isLoadingOlder = true, olderLoadFailed = false) }
        viewModelScope.launch {
            try {
                val page = repository.loadOlderMessages(reservationId, before)
                older = (page + older).distinctBy { it.id }
                mutableState.update { it.copy(
                    messages = combinedMessages(), isLoadingOlder = false,
                    hasOlder = page.size >= pageSize, olderLoadFailed = false,
                ) }
            } catch (failure: CancellationException) {
                throw failure
            } catch (_: Exception) {
                mutableState.update { it.copy(isLoadingOlder = false, olderLoadFailed = true) }
            }
        }
    }

    /** Retries opening the conversation and its live listener after a load error. */
    fun onRetry() = observe()

    private fun observe() {
        listener?.cancel()
        readJob?.cancel()
        mutableState.update { it.copy(isLoading = true, loadFailed = false) }
        listener = viewModelScope.launch {
            try {
                repository.openConversation(reservationId)
                repository.messages(reservationId).collect { page ->
                    // Keep messages that moved off the newest page when a reply arrives.
                    older = (older + latest.filterNot { previous -> page.any { it.id == previous.id } })
                        .distinctBy { it.id }
                    latest = page
                    mutableState.update { current -> current.copy(
                        messages = combinedMessages(), isLoading = false, loadFailed = false,
                        hasOlder = if (older.isEmpty()) page.size >= pageSize else current.hasOlder,
                    ) }
                    // A slow read acknowledgement must not hold up new messages.
                    readJob?.cancel()
                    readJob = viewModelScope.launch {
                        try { repository.markRead(reservationId) } catch (failure: CancellationException) {
                            throw failure
                        } catch (_: Exception) { }
                    }
                }
            } catch (failure: CancellationException) {
                throw failure
            } catch (_: Exception) {
                mutableState.update { it.copy(isLoading = false, loadFailed = true) }
            }
        }
    }

    private fun combinedMessages(): List<Message> =
        (older + latest).distinctBy { it.id }.sortedWith(
            compareBy<Message> { if (it.sentAt.seconds == 0L) Long.MAX_VALUE else it.sentAt.seconds }
                .thenBy { it.sentAt.nanoseconds }.thenBy { it.id })

    companion object {
        /** Builds the controller with the shared Firestore conversation repository. */
        fun createFactory(reservationId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as LambdaApplication
                ConversationController(reservationId, app.container.conversationRepository)
            }
        }
    }
}
