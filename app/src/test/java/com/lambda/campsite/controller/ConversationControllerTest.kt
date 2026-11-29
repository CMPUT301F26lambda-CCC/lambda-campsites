/*
 * Purpose: Checks Flow 20 live messages, sending, retry and older-page state.
 * Outstanding issues: None known.
 */
package com.lambda.campsite.controller

import com.google.firebase.Timestamp
import com.lambda.campsite.model.Conversation
import com.lambda.campsite.model.Message
import com.lambda.campsite.model.repository.FakeConversationRepository
import com.lambda.campsite.testutil.MainDispatcherRule
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Tests owner and entrant actions for US 02.12.01 and 01.14.01. */
class ConversationControllerTest {
    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    private val id = "booking-1"
    private fun repository(pageSize: Int = Int.MAX_VALUE) = FakeConversationRepository(
        myUserId = "owner", participants = mapOf(id to ("owner" to "guest")), pageSize = pageSize)

    @Test fun `opening a reservation and receiving a reply updates the live conversation`() {
        val repo = repository()
        val controller = ConversationController(id, repo)
        assertFalse(controller.state.value.isLoading)
        assertTrue(controller.state.value.messages.isEmpty())

        controller.onDraftChanged("  Please arrive before 8 PM.  ")
        controller.onSend()
        assertEquals("", controller.state.value.draft)
        assertEquals("Please arrive before 8 PM.", controller.state.value.messages.single().text)

        repo.receiveElsewhere(id, Message("reply", "guest", "Thanks!", Timestamp(2_000_000_000, 0)))
        assertEquals(listOf("Please arrive before 8 PM.", "Thanks!"),
            controller.state.value.messages.map { it.text })
        assertEquals(Conversation(id, "owner", "guest").id,
            runBlocking { repo.myConversations().first().single().id })
    }

    @Test fun `failed send keeps the message so the same text can be retried`() {
        val repo = repository()
        val controller = ConversationController(id, repo)
        controller.onDraftChanged("Gate code is in your details")
        repo.failSaves = true

        controller.onSend()
        assertTrue(controller.state.value.sendFailed)
        assertEquals("Gate code is in your details", controller.state.value.draft)
        assertTrue(controller.state.value.messages.isEmpty())

        repo.failSaves = false
        controller.onSend()
        assertFalse(controller.state.value.sendFailed)
        assertEquals("", controller.state.value.draft)
        assertEquals(1, controller.state.value.messages.size)
    }

    @Test fun `rejected local message disappears before retry adds one confirmed message`() {
        val repo = repository()
        val controller = ConversationController(id, repo)
        controller.onDraftChanged("Please use the north gate")
        repo.rejectNextSend = true

        controller.onSend()
        assertTrue(controller.state.value.sendFailed)
        assertEquals("Please use the north gate", controller.state.value.draft)
        assertEquals(listOf("Please use the north gate"), controller.state.value.messages.map { it.text })

        repo.rollBackRejectedMessage()
        assertTrue(controller.state.value.messages.isEmpty())

        controller.onSend()
        assertFalse(controller.state.value.sendFailed)
        assertEquals(listOf("Please use the north gate"), controller.state.value.messages.map { it.text })
    }

    @Test fun `open failure has a retry and blank messages are not sent`() {
        val repo = repository()
        repo.failSaves = true
        val controller = ConversationController(id, repo)
        assertTrue(controller.state.value.loadFailed)

        repo.failSaves = false
        controller.onRetry()
        assertFalse(controller.state.value.loadFailed)
        controller.onDraftChanged("   ")
        controller.onSend()
        assertTrue(controller.state.value.messages.isEmpty())
    }

    @Test fun `earlier pages remain visible when a new reply arrives`() {
        val repo = repository(pageSize = 2)
        (1..4).forEach { number ->
            repo.receiveElsewhere(id, Message("m$number", "guest", "Message $number", Timestamp(number.toLong(), 0)))
        }
        val controller = ConversationController(id, repo, pageSize = 2)
        assertEquals(listOf("m3", "m4"), controller.state.value.messages.map { it.id })
        assertTrue(controller.state.value.hasOlder)

        controller.onLoadOlder()
        assertEquals(listOf("m1", "m2", "m3", "m4"), controller.state.value.messages.map { it.id })
        repo.receiveElsewhere(id, Message("m5", "guest", "Message 5", Timestamp(5, 0)))
        assertEquals(listOf("m1", "m2", "m3", "m4", "m5"),
            controller.state.value.messages.map { it.id })
        controller.onLoadOlder()
        assertFalse(controller.state.value.hasOlder)
    }

    @Test fun `load earlier fills replies missed between live pages after reconnecting`() {
        val repo = repository(pageSize = 2)
        (1..4).forEach { number ->
            repo.receiveElsewhere(id, Message("m$number", "guest", "Message $number", Timestamp(number.toLong(), 0)))
        }
        val controller = ConversationController(id, repo, pageSize = 2)
        assertEquals(listOf("m3", "m4"), controller.state.value.messages.map { it.id })

        repo.receiveManyElsewhere(id, (5..8).map { number ->
            Message("m$number", "guest", "Message $number", Timestamp(number.toLong(), 0))
        })
        assertEquals(listOf("m3", "m4", "m7", "m8"), controller.state.value.messages.map { it.id })

        controller.onLoadOlder()
        assertEquals(listOf("m3", "m4", "m5", "m6", "m7", "m8"),
            controller.state.value.messages.map { it.id })
        controller.onLoadOlder()
        controller.onLoadOlder()
        assertEquals((1..8).map { "m$it" }, controller.state.value.messages.map { it.id })
    }

    @Test fun `full server page enables older messages after partial cached page`() {
        val repo = repository(pageSize = 2)
        repo.receiveElsewhere(id, Message("m6", "guest", "Message 6", Timestamp(6, 0)))
        val controller = ConversationController(id, repo, pageSize = 2)
        assertEquals(listOf("m6"), controller.state.value.messages.map { it.id })
        assertFalse(controller.state.value.hasOlder)

        repo.receiveManyElsewhere(id, (1..5).map { number ->
            Message("m$number", "guest", "Message $number", Timestamp(number.toLong(), 0))
        })
        assertEquals(listOf("m5", "m6"), controller.state.value.messages.map { it.id })
        assertTrue(controller.state.value.hasOlder)

        controller.onLoadOlder()
        assertEquals(listOf("m3", "m4", "m5", "m6"), controller.state.value.messages.map { it.id })
        controller.onLoadOlder()
        assertEquals((1..6).map { "m$it" }, controller.state.value.messages.map { it.id })
    }

    @Test fun `failed older page can be retried without losing messages`() {
        val repo = repository(pageSize = 2)
        (1..3).forEach { number ->
            repo.receiveElsewhere(id, Message("m$number", "guest", "Message $number", Timestamp(number.toLong(), 0)))
        }
        val controller = ConversationController(id, repo, pageSize = 2)
        repo.failOlderLoads = true
        controller.onLoadOlder()
        assertTrue(controller.state.value.olderLoadFailed)
        assertEquals(2, controller.state.value.messages.size)

        repo.failOlderLoads = false
        controller.onLoadOlder()
        assertFalse(controller.state.value.olderLoadFailed)
        assertEquals(3, controller.state.value.messages.size)
    }

    @Test fun `pending server timestamp stays after earlier messages`() {
        val repo = repository()
        repo.receiveElsewhere(id, Message("earlier", "guest", "Earlier", Timestamp(5, 0)))
        repo.receiveElsewhere(id, Message("pending", "owner", "Sending", Timestamp(0, 0)))

        val controller = ConversationController(id, repo)
        assertEquals(listOf("earlier", "pending"), controller.state.value.messages.map { it.id })
    }
}
