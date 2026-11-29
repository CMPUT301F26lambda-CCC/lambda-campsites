/*
 * Purpose: checks AdminNotificationLogController (US 03.08.01, Flow 26).
 * 1. The log lists every notification, to every recipient, newest first.
 * 2. A notification sent while the log is open appears straight away.
 * 3. Searching by the recipient's name only shows their notifications.
 * 4. When the notifications can't load, the log says so, and retry loads them.
 *
 * Outstanding issues: none
 */
/*
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code in November
 * 2026, helped Harmanjoth Kaur with the syntax of the test cases and the KDoc.
 * Harmanjoth Kaur chose the test cases, reviewed and committed them.
 */
package com.lambda.campsite.controller

import com.google.firebase.Timestamp
import com.lambda.campsite.model.Notification
import com.lambda.campsite.model.NotificationType
import com.lambda.campsite.model.repository.FakeNotificationRepository
import com.lambda.campsite.model.repository.NotificationRepository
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
import com.lambda.campsite.model.Profile
import com.lambda.campsite.model.repository.FakeProfileRepository

/** Tests the admin's live notification log and its recipient search. */
class AdminNotificationLogControllerTest {
    @get:Rule val dispatcher = MainDispatcherRule()
    private val win = Notification("win", "entrant-jordan", NotificationType.WIN,
        "You won!", "You won the Pine Ridge summer lottery.", Timestamp(2000, 0))
    private val lose = Notification("lose", "entrant-jordan", NotificationType.LOSE,
        "Not selected", "Thanks for entering.", Timestamp(1000, 0))
    private val removed = Notification("removed", "owner-sam", NotificationType.CAMPSITE_REMOVED,
        "Campsite removed", "An admin removed Aspen Hollow.", Timestamp(3000, 0))
    private val admin = Profile(deviceId = "admin-1", name = "Admin", email = "admin@example.com")
    private fun people() = FakeProfileRepository(admin).apply {
        otherProfiles.value = listOf(
            Profile(deviceId = "entrant-jordan", name = "Jordan Lee", email = "jordan@example.com"),
            Profile(deviceId = "owner-sam", name = "Sam Carter", email = "sam@example.com"),
        )
    }

    private fun AdminNotificationLogController.ids() = state.value.notifications.map { it.id }

    @Test fun `the log lists every recipient's notifications newest first`() {
        val control = AdminNotificationLogController(FakeNotificationRepository(initial = listOf(win, lose, removed)), people())

        assertEquals(listOf("removed", "win", "lose"), control.ids())
        assertFalse(control.state.value.isLoading)
    }

    @Test fun `a notification sent while the log is open appears straight away`() {
        val repository = FakeNotificationRepository(initial = listOf(lose))
        val control = AdminNotificationLogController(repository, people())

        repository.changeElsewhere(win)

        assertEquals(listOf("win", "lose"), control.ids())
    }

    @Test fun `searching by recipient shows only theirs, and clearing shows them all`() {
        val control = AdminNotificationLogController(FakeNotificationRepository(initial = listOf(win, lose, removed)), people())

        control.onQueryChanged("CARTER")
        assertEquals(listOf("removed", "win", "lose"), control.ids())

        control.onSearch()
        assertEquals(listOf("removed"), control.ids())
        assertEquals("Sam Carter", control.state.value.names["owner-sam"])

        control.onQueryChanged("taylor")
        control.onSearch()
        assertTrue(control.ids().isEmpty())

        control.onClearSearch()
        assertEquals(listOf("removed", "win", "lose"), control.ids())
        assertEquals("", control.state.value.query)
    }

    @Test fun `a failed load says so, and retry loads the notifications`() {
        val loads = MutableStateFlow(false)
        val base = FakeNotificationRepository(initial = listOf(win))
        val repository = object : NotificationRepository by base {
            override fun allNotifications(): Flow<List<Notification>> =
                if (loads.value) base.allNotifications() else flow { throw IOException("Offline") }
        }
        val control = AdminNotificationLogController(repository, people())

        assertTrue(control.state.value.loadFailed)
        assertFalse(control.state.value.isLoading)

        loads.value = true
        control.onRetry()

        assertFalse(control.state.value.loadFailed)
        assertEquals(listOf("win"), control.ids())
    }
}
