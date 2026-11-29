/*
 * Purpose: checks AdminMessageLogController (US 03.12.01, #50).
 * 1. The log lists every message, with resolved names, newest first.
 * 2. A message sent while the log is open appears straight away.
 * 3. A name that can't be resolved falls back to the ID.
 * 4. Searching by sender or recipient name, once the admin presses search,
 *    and clearing the search shows them all again.
 * 5. When the log can't load, it says so, and retry loads it.
 *
 * Outstanding issues: None known.
 *
 * AI use: Claude Sonnet 5 (Anthropic), used through Claude Code, helped
 * write these tests in November 2026, following
 * AdminNotificationLogControllerTest's pattern.
 */
package com.lambda.campsite.controller

import com.google.firebase.Timestamp
import com.lambda.campsite.model.Conversation
import com.lambda.campsite.model.ConversationMessage
import com.lambda.campsite.model.Message
import com.lambda.campsite.model.Profile
import com.lambda.campsite.model.repository.ConversationRepository
import com.lambda.campsite.model.repository.FakeConversationRepository
import com.lambda.campsite.model.repository.FakeProfileRepository
import com.lambda.campsite.testutil.MainDispatcherRule
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AdminMessageLogControllerTest {
    @get:Rule val dispatcher = MainDispatcherRule()

    private val conversation = Conversation(id = "res-1", ownerId = "owner-1", guestId = "guest-1")
    private val fromOwner = Message(id = "m1", senderId = "owner-1", text = "Hi there", sentAt = Timestamp(1, 0))
    private val fromGuest = Message(id = "m2", senderId = "guest-1", text = "On my way", sentAt = Timestamp(2, 0))

    private fun profiles() = FakeProfileRepository(Profile(deviceId = "admin-1", name = "Admin", email = "")).also {
        it.otherProfiles.value = listOf(
            Profile(deviceId = "owner-1", name = "Alex Kim", email = ""),
            Profile(deviceId = "guest-1", name = "Jordan Lee", email = ""),
        )
    }

    private fun conversations(vararg messages: Message) = FakeConversationRepository(initial = listOf(conversation)).also {
        for (message in messages) it.receiveElsewhere("res-1", message)
    }

    private fun AdminMessageLogController.ids() = state.value.rows.map { it.id }

    @Test fun `the log lists every message with resolved names newest first`() {
        val control = AdminMessageLogController(conversations(fromOwner, fromGuest), profiles())

        val rows = control.state.value.rows
        assertEquals(listOf("res-1/m2", "res-1/m1"), rows.map { it.id })
        assertEquals("Jordan Lee", rows[0].senderName)
        assertEquals("Alex Kim", rows[0].recipientName)
        assertEquals("Alex Kim", rows[1].senderName)
        assertEquals("Jordan Lee", rows[1].recipientName)
        assertFalse(control.state.value.isLoading)
    }

    @Test fun `a message sent while the log is open appears straight away`() {
        val repository = conversations(fromOwner)
        val control = AdminMessageLogController(repository, profiles())

        repository.receiveElsewhere("res-1", fromGuest)

        assertEquals(listOf("res-1/m2", "res-1/m1"), control.ids())
    }

    @Test fun `a name that cant be resolved falls back to the ID`() {
        val control = AdminMessageLogController(conversations(fromOwner), FakeProfileRepository(
            Profile(deviceId = "admin-1", name = "Admin", email = ""),
        ))

        val row = control.state.value.rows.single()
        assertEquals("owner-1", row.senderName)
        assertEquals("guest-1", row.recipientName)
    }

    @Test fun `searching by sender or recipient name shows only matches, and clearing shows them all`() {
        val control = AdminMessageLogController(conversations(fromOwner, fromGuest), profiles())

        // Typing alone doesn't change the list.
        control.onQueryChanged("JORDAN")
        assertEquals(listOf("res-1/m2", "res-1/m1"), control.ids())

        // Pressing search applies it, ignoring capital letters.
        control.onSearch()
        assertEquals(listOf("res-1/m1", "res-1/m2"), control.ids().sorted())

        // A search with no match shows nothing.
        control.onQueryChanged("nobody")
        control.onSearch()
        assertTrue(control.ids().isEmpty())

        control.onClearSearch()
        assertEquals(listOf("res-1/m2", "res-1/m1"), control.ids())
        assertEquals("", control.state.value.query)
    }

    @Test fun `a failed load says so, and retry loads the log`() {
        val loads = MutableStateFlow(false)
        val base = conversations(fromOwner)
        val repository = object : ConversationRepository by base {
            override fun allMessages(): Flow<List<ConversationMessage>> =
                if (loads.value) base.allMessages() else flow { throw IOException("Offline") }
        }
        val control = AdminMessageLogController(repository, profiles())

        assertTrue(control.state.value.loadFailed)
        assertFalse(control.state.value.isLoading)

        loads.value = true
        control.onRetry()

        assertFalse(control.state.value.loadFailed)
        assertEquals(listOf("res-1/m1"), control.ids())
    }
}
