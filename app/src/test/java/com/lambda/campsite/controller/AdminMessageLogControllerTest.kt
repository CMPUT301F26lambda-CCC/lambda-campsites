/*
 * Purpose: checks AdminMessageLogController (US 03.12.01, Flow 26).
 * 1. The log lists every message newest first, with who sent it and who it
 *    was to: an owner's message goes to the guest, a guest's to the owner.
 * 2. A message sent while the log is open appears straight away.
 * 3. Searching by the sender's or recipient's name only shows their messages,
 *    once the admin presses search, and clearing shows them all again.
 * 4. When the messages can't load, the log says so, and retry loads them.
 *
 * Outstanding issues: none known.
 */
/*
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code in November
 * 2026, helped Harmanjoth Kaur with the syntax of the test cases and the KDoc.
 * Harmanjoth Kaur chose the test cases, reviewed and committed them.
 */
package com.lambda.campsite.controller

import com.google.firebase.Timestamp
import com.lambda.campsite.model.Conversation
import com.lambda.campsite.model.LoggedMessage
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

/** Tests the admin's live message log and its sender and recipient search. */
class AdminMessageLogControllerTest {
    @get:Rule val dispatcher = MainDispatcherRule()

    // Sam owns the campsite. Jordan and Priya each have a reservation with him.
    private val jordanChat = Conversation(id = "res-jordan", ownerId = "owner-sam", guestId = "entrant-jordan")
    private val priyaChat = Conversation(id = "res-priya", ownerId = "owner-sam", guestId = "entrant-priya")

    private val toJordan = Message("m1", "owner-sam", "Please arrive before 8 PM.", Timestamp(1000, 0))
    private val fromJordan = Message("m2", "entrant-jordan", "Thanks, see you then!", Timestamp(2000, 0))
    private val toPriya = Message("m3", "owner-sam", "Your reservation details are ready.", Timestamp(3000, 0))

    private val admin = Profile(deviceId = "admin-1", name = "Admin", email = "admin@example.com")
    private fun people() = FakeProfileRepository(admin).apply {
        otherProfiles.value = listOf(
            Profile(deviceId = "owner-sam", name = "Sam Carter", email = "sam@example.com"),
            Profile(deviceId = "entrant-jordan", name = "Jordan Lee", email = "jordan@example.com"),
            Profile(deviceId = "entrant-priya", name = "Priya Shah", email = "priya@example.com"),
        )
    }

    private fun chats() = FakeConversationRepository(initial = listOf(jordanChat, priyaChat)).apply {
        receiveElsewhere("res-jordan", toJordan)
        receiveElsewhere("res-jordan", fromJordan)
        receiveElsewhere("res-priya", toPriya)
    }

    private fun AdminMessageLogController.ids() = state.value.messages.map { it.id }

    @Test fun `the log lists every message newest first with its sender and recipient`() {
        val control = AdminMessageLogController(chats(), people())

        assertEquals(listOf("m3", "m2", "m1"), control.ids())
        val messages = control.state.value.messages.associateBy { it.id }
        // Sam's message goes to the guest, and Jordan's reply goes to the owner.
        assertEquals("entrant-jordan", messages.getValue("m1").recipientId)
        assertTrue(messages.getValue("m1").fromOwner)
        assertEquals("owner-sam", messages.getValue("m2").recipientId)
        assertFalse(messages.getValue("m2").fromOwner)
        assertEquals("Jordan Lee", control.state.value.names["entrant-jordan"])
        assertFalse(control.state.value.isLoading)
    }

    @Test fun `a message sent while the log is open appears straight away`() {
        val repository = chats()
        val control = AdminMessageLogController(repository, people())

        repository.receiveElsewhere("res-priya", Message("m4", "entrant-priya", "Can I bring a dog?", Timestamp(4000, 0)))

        assertEquals(listOf("m4", "m3", "m2", "m1"), control.ids())
    }

    @Test fun `searching by sender or recipient name shows only theirs, and clearing shows them all`() {
        val control = AdminMessageLogController(chats(), people())

        // Typing alone doesn't change the list.
        control.onQueryChanged("PRIYA")
        assertEquals(listOf("m3", "m2", "m1"), control.ids())

        // Priya only received m3, so searching her name finds it as the recipient.
        control.onSearch()
        assertEquals(listOf("m3"), control.ids())

        // Jordan sent m2 and received m1.
        control.onQueryChanged("jordan")
        control.onSearch()
        assertEquals(listOf("m2", "m1"), control.ids())

        // A search with no match shows nothing.
        control.onQueryChanged("taylor")
        control.onSearch()
        assertTrue(control.ids().isEmpty())

        control.onClearSearch()
        assertEquals(listOf("m3", "m2", "m1"), control.ids())
        assertEquals("", control.state.value.query)
    }

    @Test fun `a failed load says so, and retry loads the messages`() {
        val loads = MutableStateFlow(false)
        val base = chats()
        val repository = object : ConversationRepository by base {
            override fun allMessages(): Flow<List<LoggedMessage>> =
                if (loads.value) base.allMessages() else flow { throw IOException("Offline") }
        }
        val control = AdminMessageLogController(repository, people())

        assertTrue(control.state.value.loadFailed)
        assertFalse(control.state.value.isLoading)

        loads.value = true
        control.onRetry()

        assertFalse(control.state.value.loadFailed)
        assertEquals(listOf("m3", "m2", "m1"), control.ids())
    }
}