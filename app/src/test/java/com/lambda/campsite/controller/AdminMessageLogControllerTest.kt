/*
 * Purpose: tests the admin message log's name resolution, sender/recipient
 * derivation and search filter (US 03.12.01, #50).
 * Outstanding issues: None known.
 * AI use: Claude Sonnet 5 (Anthropic), used through Claude Code, helped
 * write these tests in November 2026, following SearchControllerTest's
 * pattern.
 */
package com.lambda.campsite.controller

import com.google.firebase.Timestamp
import com.lambda.campsite.model.Conversation
import com.lambda.campsite.model.ConversationMessage
import com.lambda.campsite.model.Message
import com.lambda.campsite.model.Profile
import com.lambda.campsite.model.repository.FakeConversationRepository
import com.lambda.campsite.model.repository.FakeProfileRepository
import com.lambda.campsite.testutil.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AdminMessageLogControllerTest {
    @get:Rule val dispatcher = MainDispatcherRule()

    private fun controller(
        conversations: List<Conversation>,
        messages: Map<String, List<Message>>,
        profiles: Map<String, Profile>,
    ): AdminMessageLogController {
        val conversationRepository = FakeConversationRepository(initial = conversations)
        for ((reservationId, msgs) in messages) {
            for (message in msgs) conversationRepository.receiveElsewhere(reservationId, message)
        }
        val profileRepository = FakeProfileRepository(Profile(deviceId = "admin-1", name = "Admin", email = ""))
        profileRepository.others = profiles
        return AdminMessageLogController(conversationRepository, profileRepository)
    }

    @Test fun `rows show the resolved sender and recipient names newest first`() {
        val conversation = Conversation(id = "res-1", ownerId = "owner-1", guestId = "guest-1")
        val older = Message(id = "m1", senderId = "owner-1", text = "Hi there", sentAt = Timestamp(1, 0))
        val newer = Message(id = "m2", senderId = "guest-1", text = "On my way", sentAt = Timestamp(2, 0))
        val control = controller(
            conversations = listOf(conversation),
            messages = mapOf("res-1" to listOf(older, newer)),
            profiles = mapOf(
                "owner-1" to Profile(deviceId = "owner-1", name = "Alex Kim", email = ""),
                "guest-1" to Profile(deviceId = "guest-1", name = "Jordan Lee", email = ""),
            ),
        )

        val rows = control.state.value.rows
        assertEquals(listOf("On my way", "Hi there"), rows.map { it.text })
        assertEquals("Jordan Lee", rows[0].senderName)
        assertEquals("Alex Kim", rows[0].recipientName)
        assertEquals("Alex Kim", rows[1].senderName)
        assertEquals("Jordan Lee", rows[1].recipientName)
    }

    @Test fun `a name that cant be resolved falls back to the ID`() {
        val conversation = Conversation(id = "res-1", ownerId = "owner-1", guestId = "guest-1")
        val message = Message(id = "m1", senderId = "owner-1", text = "Hi", sentAt = Timestamp(1, 0))
        val control = controller(
            conversations = listOf(conversation),
            messages = mapOf("res-1" to listOf(message)),
            profiles = emptyMap(),
        )

        assertEquals("owner-1", control.state.value.rows.single().senderName)
        assertEquals("guest-1", control.state.value.rows.single().recipientName)
    }

    @Test fun `search filters rows by sender or recipient name`() {
        val conversation = Conversation(id = "res-1", ownerId = "owner-1", guestId = "guest-1")
        val fromOwner = Message(id = "m1", senderId = "owner-1", text = "Hi", sentAt = Timestamp(1, 0))
        val fromGuest = Message(id = "m2", senderId = "guest-1", text = "Hello", sentAt = Timestamp(2, 0))
        val control = controller(
            conversations = listOf(conversation),
            messages = mapOf("res-1" to listOf(fromOwner, fromGuest)),
            profiles = mapOf(
                "owner-1" to Profile(deviceId = "owner-1", name = "Alex Kim", email = ""),
                "guest-1" to Profile(deviceId = "guest-1", name = "Jordan Lee", email = ""),
            ),
        )

        control.onQueryChanged("jordan")

        val filtered = control.state.value.rows
        assertEquals(2, filtered.size)
        control.onQueryChanged("nobody")
        assertTrue(control.state.value.rows.isEmpty())
    }
}
