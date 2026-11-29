/*
 * Purpose: loads every message across every conversation for the admin
 * message log, resolves each sender's and recipient's name, and filters
 * by a search query (US 03.12.01, #50).
 *
 * Outstanding issues: None known.
 *
 * AI use: Claude Sonnet 5 (Anthropic), used through Claude Code, helped
 * write this file in November 2026.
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * One message in the admin's log, with its sender's and recipient's
 * resolved names (US 03.12.01).
 *
 * @property id the message's document ID, unique within its conversation.
 * @property senderName the sender's profile name, or their user ID if it
 *   couldn't be resolved.
 * @property recipientName the other side's profile name, or their user ID.
 * @property text what was sent.
 * @property sentAt when the server received it.
 */
data class MessageLogRow(
    val id: String,
    val senderName: String,
    val recipientName: String,
    val text: String,
    val sentAt: Timestamp,
)

/**
 * State for the admin message log screen (US 03.12.01).
 *
 * @property rows the messages matching [query], newest first.
 * @property query the current search text, matched against sender and
 *   recipient names.
 * @property isLoading `true` while the log is still loading.
 * @property loadFailed `true` if the last load failed.
 */
data class AdminMessageLogUiState(
    val rows: List<MessageLogRow> = emptyList(),
    val query: String = "",
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
)

/**
 * Controller for the admin message log (US 03.12.01). An Android
 * [ViewModel], so it survives screen rotation.
 *
 * Combines every conversation and every message across them, works out
 * each message's recipient (the side of the conversation that isn't the
 * sender), and resolves names lazily: an unresolved ID shows as itself
 * until its profile loads, then the log recombines with the name filled
 * in.
 */
class AdminMessageLogController(
    private val conversationRepository: ConversationRepository,
    private val profileRepository: ProfileRepository,
) : ViewModel() {

    private val mutableState = MutableStateFlow(AdminMessageLogUiState())
    val state: StateFlow<AdminMessageLogUiState> = mutableState.asStateFlow()

    private val names = MutableStateFlow<Map<String, String>>(emptyMap())
    private val resolving = mutableSetOf<String>()
    private var allRows: List<MessageLogRow> = emptyList()

    init {
        viewModelScope.launch {
            combine(
                conversationRepository.allConversations(),
                conversationRepository.allMessages(),
                names,
            ) { conversations, messages, names -> Triple(conversations.associateBy { it.id }, messages, names) }
                .catch {
                    if (it is CancellationException) throw it
                    mutableState.update { state -> state.copy(isLoading = false, loadFailed = true) }
                }
                .collect { (conversationsById, messages, resolvedNames) ->
                    val rows = messages.mapNotNull { entry ->
                        val conversation = conversationsById[entry.reservationId] ?: return@mapNotNull null
                        val senderId = entry.message.senderId
                        val recipientId =
                            if (senderId == conversation.ownerId) conversation.guestId else conversation.ownerId
                        requestName(senderId)
                        requestName(recipientId)
                        MessageLogRow(
                            id = "${entry.reservationId}/${entry.message.id}",
                            senderName = resolvedNames[senderId] ?: senderId,
                            recipientName = resolvedNames[recipientId] ?: recipientId,
                            text = entry.message.text,
                            sentAt = entry.message.sentAt,
                        )
                    }.sortedByDescending { it.sentAt }
                    allRows = rows
                    mutableState.update { it.copy(rows = matching(rows, it.query), isLoading = false, loadFailed = false) }
                }
        }
    }

    /** Filters the loaded log by [query], matched against sender and recipient names. */
    fun onQueryChanged(query: String) {
        mutableState.update { it.copy(query = query, rows = matching(allRows, query)) }
    }

    private fun matching(rows: List<MessageLogRow>, query: String): List<MessageLogRow> {
        if (query.isBlank()) return rows
        return rows.filter {
            it.senderName.contains(query, ignoreCase = true) || it.recipientName.contains(query, ignoreCase = true)
        }
    }

    /** Looks up [uid]'s name once, caching the result (or the ID itself, if it can't be read). */
    private fun requestName(uid: String) {
        if (uid in names.value || uid in resolving) return
        resolving += uid
        viewModelScope.launch {
            val resolved = try {
                profileRepository.profile(uid)?.name?.takeIf { it.isNotBlank() } ?: uid
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                uid
            }
            names.update { it + (uid to resolved) }
        }
    }

    companion object {
        /** Creates an [AdminMessageLogController] with the app's repositories. */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                    as LambdaApplication
                AdminMessageLogController(application.container.conversationRepository, application.container.profileRepository)
            }
        }
    }
}
