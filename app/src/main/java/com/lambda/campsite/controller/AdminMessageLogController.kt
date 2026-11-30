/*
 * Purpose: the admin's message log (US 03.12.01, #50). It listens to every message an owner sent
 * to an entrant, newest first, resolves each one's
 * sender and recipient to their profile name, and lets the admin search by
 * either, applied on search like the notification log's recipient search.
 *
 * Outstanding issues: None known.
 *
 * AI use: Claude Sonnet 5 (Anthropic), used through Claude Code, helped
 * write this file in November 2026, following AdminNotificationLogController's
 * pattern.
 *
 * Harmanjoth Kaur, November 2026: Claude Opus 5.5 (Anthropic), through Claude
 * Code, helped limit the log to owner-to-entrant messages (US 03.12.01), from
 * review feedback on #220.
 */
package com.lambda.campsite.controller

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.google.firebase.Timestamp
import com.lambda.campsite.LambdaApplication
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
 * One row in the admin's message log, with its sender's and recipient's
 * resolved names (US 03.12.01).
 *
 * @property id the message's document ID, unique within its conversation.
 * @property senderName the sender's profile name, or their user ID if it
 *   couldn't be resolved.
 * @property recipientName the other side's profile name, or their user ID.
 * @property text what was sent.
 * @property sentAt when the server received it.
 */
data class AdminMessageLogRow(
    val id: String,
    val senderName: String,
    val recipientName: String,
    val text: String,
    val sentAt: Timestamp,
)

/**
 * What the admin's message log shows (US 03.12.01).
 * @property rows the messages that match [submittedQuery], newest first.
 * @property query the text in the search box, which isn't applied until the
 *   admin presses search.
 * @property submittedQuery the search that's applied, or blank for every message.
 * @property isLoading `true` until the log loads for the first time.
 * @property loadFailed `true` when the log couldn't load.
 */
data class AdminMessageLogUiState(
    val rows: List<AdminMessageLogRow> = emptyList(),
    val query: String = "",
    val submittedQuery: String = "",
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
)

/**
 * Shows the admin every message an owner sent to an entrant, with each
 * side's name instead of their ID, and lets them search it by sender or
 * recipient (US 03.12.01).
 *
 * The list is live, so a message sent while the log is open appears
 * straight away. Only messages the campsite's owner sent are shown, so each one's recipient
 * is the conversation's guest, the entrant.
 *
 * @param conversationRepository where every conversation and message comes from.
 * @param profileRepository where every profile's name comes from.
 */
class AdminMessageLogController(
    private val conversationRepository: ConversationRepository,
    private val profileRepository: ProfileRepository,
) : ViewModel() {
    private var all = emptyList<AdminMessageLogRow>()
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

    /** Applies the text in the search box, so only matching rows show. */
    fun onSearch() {
        val query = state.value.query.trim()
        mutableState.update { it.copy(submittedQuery = query, rows = matching(query)) }
    }

    /** Clears the search, so every row shows again. */
    fun onClearSearch() {
        mutableState.update { it.copy(query = "", submittedQuery = "", rows = all) }
    }

    /** Starts listening again after the log couldn't load. */
    fun onRetry() = observe()

    private fun observe() {
        listener?.cancel()
        mutableState.update { it.copy(isLoading = true, loadFailed = false) }
        listener = viewModelScope.launch {
            combine(
                conversationRepository.allConversations(),
                conversationRepository.allMessages(),
                profileRepository.allProfiles(),
            ) { conversations, messages, profiles ->
                val conversationsById = conversations.associateBy { it.id }
                val namesById = profiles.associateBy({ it.deviceId }, { it.name })
                messages.mapNotNull { entry ->
                    val conversation = conversationsById[entry.reservationId] ?: return@mapNotNull null
                    val senderId = entry.message.senderId
                    if (senderId != conversation.ownerId) return@mapNotNull null
                    val recipientId = conversation.guestId
                    AdminMessageLogRow(
                        id = "${entry.reservationId}/${entry.message.id}",
                        senderName = namesById[senderId]?.takeIf { it.isNotBlank() } ?: senderId,
                        recipientName = namesById[recipientId]?.takeIf { it.isNotBlank() } ?: recipientId,
                        text = entry.message.text,
                        sentAt = entry.message.sentAt,
                    )
                }.sortedByDescending { it.sentAt }
            }
                .catch { failure ->
                    if (failure is CancellationException) throw failure
                    mutableState.update { it.copy(isLoading = false, loadFailed = true) }
                }
                .collect { rows ->
                    all = rows
                    mutableState.update { it.copy(rows = matching(it.submittedQuery), isLoading = false, loadFailed = false) }
                }
        }
    }

    private fun matching(query: String): List<AdminMessageLogRow> =
        if (query.isBlank()) all
        else all.filter {
            it.senderName.contains(query, ignoreCase = true) || it.recipientName.contains(query, ignoreCase = true)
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
