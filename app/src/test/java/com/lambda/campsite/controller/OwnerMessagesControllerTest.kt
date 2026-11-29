/*
 * Purpose: tests the owner's Messages list: chats paired with their
 * bookings, newest first, empty chats left out, unread totals and retry
 * (US 02.12.01).
 *
 * Outstanding issues: None known.
 *
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code, helped
 * Sashreek Addanki write these tests on November 29, 2026. Sashreek Addanki
 * reviewed them.
 */
package com.lambda.campsite.controller

import com.google.firebase.Timestamp
import com.lambda.campsite.model.Conversation
import com.lambda.campsite.model.Reservation
import com.lambda.campsite.model.repository.ConversationRepository
import com.lambda.campsite.model.repository.FakeConversationRepository
import com.lambda.campsite.model.repository.FakeReservationRepository
import com.lambda.campsite.testutil.MainDispatcherRule
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class OwnerMessagesControllerTest {
    @get:Rule val dispatcher = MainDispatcherRule()

    private val owner = "owner-1"

    private fun booking(id: String, guest: String, campsite: String) = Reservation(
        id = id, guestId = "guest-$id", guestName = guest, ownerId = owner, campsiteId = "site-$id",
        campsiteName = campsite, lotteryId = "lottery-1", checkIn = LocalDate.of(2027, 5, 21),
        checkOut = LocalDate.of(2027, 5, 24), guests = 2, rulesAgreedAt = Timestamp(0, 0),
        createdAt = Timestamp(0, 0))

    private fun chat(id: String, text: String?, seconds: Long, unread: Int = 0) = Conversation(
        id = id, ownerId = owner, guestId = "guest-$id", lastMessage = text,
        lastMessageAt = text?.let { Timestamp(seconds, 0) }, lastMessageId = text?.let { "m-$id" },
        ownerUnreadCount = unread)

    private val bookings = FakeReservationRepository(myUserId = owner, initial = listOf(
        booking("res-a", "Jordan Patel", "Miquelon Lake Campground"),
        booking("res-b", "Sofia Martins", "Sandy Beach Campground"),
        booking("res-c", "Liam Fraser", "Wabamun Lake Campground"),
    ))

    @Test fun `chats come with their guest and campsite, newest first, with the unread total`() {
        val chats = FakeConversationRepository(myUserId = owner, initial = listOf(
            chat("res-a", "Is it okay if we arrive after 9 pm?", 200, unread = 2),
            chat("res-b", "Thanks, see you then!", 300),
        ))
        val state = OwnerMessagesController(chats, bookings).state.value

        assertEquals(listOf("Sofia Martins", "Jordan Patel"), state.threads.map { it.guestName })
        assertEquals("Miquelon Lake Campground", state.threads[1].campsiteName)
        assertEquals("Is it okay if we arrive after 9 pm?", state.threads[1].lastMessage)
        assertEquals(2, state.unreadTotal)
        assertFalse(state.isLoading)
    }

    @Test fun `a chat with no messages yet, or no booking of this owner's, is left out`() {
        val chats = FakeConversationRepository(myUserId = owner, initial = listOf(
            chat("res-c", null, 0),
            chat("res-gone", "Hello?", 100, unread = 1),
            chat("res-a", "Hi!", 50),
        ))
        val state = OwnerMessagesController(chats, bookings).state.value

        assertEquals(listOf("res-a"), state.threads.map { it.reservationId })
        assertEquals(0, state.unreadTotal)
    }

    @Test fun `a failed listener shows the error and retry starts it again`() {
        val base = FakeConversationRepository(myUserId = owner, initial = listOf(chat("res-a", "Hi!", 50)))
        var failing = true
        val chats = object : ConversationRepository by base {
            override fun ownerConversations(): Flow<List<Conversation>> =
                if (failing) flow { throw IOException("offline") } else base.ownerConversations()
        }
        val control = OwnerMessagesController(chats, bookings)
        assertTrue(control.state.value.loadFailed)
        assertTrue(control.state.value.threads.isEmpty())

        failing = false
        control.onRetry()
        assertFalse(control.state.value.loadFailed)
        assertEquals(listOf("res-a"), control.state.value.threads.map { it.reservationId })
    }
}
