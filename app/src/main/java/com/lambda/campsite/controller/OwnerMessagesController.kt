/*
 * Purpose: the owner's Messages list: every guest chat about the owner's
 * campsites in one place, newest first, with unread counts (US 02.12.01).
 *
 * Outstanding issues: None known.
 *
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code, helped
 * Sashreek Addanki write this file on November 29, 2026. Sashreek Addanki
 * reviewed it.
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
import com.lambda.campsite.model.Reservation
import com.lambda.campsite.model.repository.ConversationRepository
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
 * One guest chat in the owner's Messages list.
 *
 * @property reservationId the booking the chat is about, which is also the
 *   chat's ID.
 * @property guestName who booked.
 * @property campsiteName the campsite they booked.
 * @property checkIn the first night of the stay.
 * @property checkOut the morning the stay ends.
 * @property lastMessage the newest message's text.
 * @property lastMessageAt when the newest message was sent.
 * @property unreadCount messages the owner hasn't read yet.
 */
data class OwnerMessageThread(
    val reservationId: String,
    val guestName: String,
    val campsiteName: String,
    val checkIn: LocalDate,
    val checkOut: LocalDate,
    val lastMessage: String,
    val lastMessageAt: Timestamp,
    val unreadCount: Int,
)

/**
 * State for the owner's Messages list.
 *
 * @property threads the chats with at least one message, newest first.
 * @property isLoading `true` until both the chats and the bookings arrive.
 * @property loadFailed `true` when either listener failed; Retry starts them again.
 */
data class OwnerMessagesUiState(
    val threads: List<OwnerMessageThread> = emptyList(),
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
) {
    /** Unread messages across every chat, for the badge on Owner Home. */
    val unreadTotal: Int get() = threads.sumOf { it.unreadCount }
}

/**
 * Watches the owner's chats and bookings together. Each chat's ID is its
 * booking's ID, which gives the guest's name, the campsite and the dates.
 * A chat nobody has written in yet is left out, and so is one whose booking
 * isn't among the owner's, since the chat screen couldn't open it.
 */
class OwnerMessagesController(
    private val conversations: ConversationRepository,
    private val reservations: ReservationRepository,
) : ViewModel() {
    private val mutableState = MutableStateFlow(OwnerMessagesUiState())

    /** The current list. The screens read it with `collectAsStateWithLifecycle()`. */
    val state: StateFlow<OwnerMessagesUiState> = mutableState.asStateFlow()
    private var listener: Job? = null

    init { observe() }

    /** Starts both listeners again after a failure. */
    fun onRetry() = observe()

    private fun observe() {
        listener?.cancel()
        mutableState.update { it.copy(isLoading = true, loadFailed = false) }
        listener = viewModelScope.launch {
            combine(conversations.ownerConversations(), reservations.ownerReservations(), ::threads)
                .catch { failure ->
                    if (failure is CancellationException) throw failure
                    mutableState.update { it.copy(isLoading = false, loadFailed = true) }
                }
                .collect { threads ->
                    mutableState.update { it.copy(threads = threads, isLoading = false, loadFailed = false) }
                }
        }
    }

    private fun threads(chats: List<Conversation>, bookings: List<Reservation>): List<OwnerMessageThread> {
        val byId = bookings.associateBy { it.id }
        return chats.mapNotNull { chat ->
            val text = chat.lastMessage ?: return@mapNotNull null
            val sentAt = chat.lastMessageAt ?: return@mapNotNull null
            val booking = byId[chat.id] ?: return@mapNotNull null
            OwnerMessageThread(chat.id, booking.guestName, booking.campsiteName, booking.checkIn,
                booking.checkOut, text, sentAt, chat.ownerUnreadCount)
        }.sortedByDescending { it.lastMessageAt }
    }

    companion object {
        /** Supplies the chat and reservation repositories from the app container. */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as LambdaApplication
                OwnerMessagesController(app.container.conversationRepository, app.container.reservationRepository)
            }
        }
    }
}
