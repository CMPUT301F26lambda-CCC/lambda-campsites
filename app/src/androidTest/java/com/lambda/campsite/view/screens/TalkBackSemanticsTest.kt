/*
 * Purpose: checks the TalkBack semantics added for the accessibility stories
 * (US 04.02.01, 04.05.01, 04.10.01): a campsite card is one stop that says
 * whether it's selected, and an unread inbox row offers Mark as read.
 *
 * Outstanding issues: These check the semantics tree only. Hearing what
 * TalkBack actually says still needs a phone with TalkBack on.
 *
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code, helped
 * Sashreek Addanki write this file on November 28, 2026. It helped with the
 * test cases and the Kotlin code. Sashreek Addanki reviewed it.
 */
package com.lambda.campsite.view.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.platform.app.InstrumentationRegistry
import com.google.firebase.Timestamp
import com.lambda.campsite.R
import com.lambda.campsite.controller.NotificationUiState
import com.lambda.campsite.model.Notification
import com.lambda.campsite.model.NotificationType
import com.lambda.campsite.view.components.CampsiteSummaryCard
import com.lambda.campsite.view.theme.LambdaCampsiteTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test

/** Reads the semantics TalkBack uses, without TalkBack itself. */
class TalkBackSemanticsTest {

    @get:Rule val compose = createComposeRule()

    private fun text(id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    @Test
    fun aCampsiteCardIsOneStopWithItsNameAndLocation() {
        compose.setContent { LambdaCampsiteTheme {
            CampsiteSummaryCard("Pine Ridge", "Banff, AB", 4, 4.5, 2, onDetails = {})
        } }

        // Only the card holds the name, so TalkBack can't stop on it alone.
        compose.onAllNodes(hasText("Pine Ridge")).assertCountEquals(1)
        compose.onNode(hasText("Pine Ridge") and hasText("Banff, AB") and hasClickAction())
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Selected))
    }

    @Test
    fun campsiteChoicesSayWhichOneIsSelected() {
        compose.setContent { LambdaCampsiteTheme { Column {
            CampsiteSummaryCard("Pine Ridge", "Banff, AB", 4, null, 0, onDetails = {}, onSelect = {}, selected = true)
            CampsiteSummaryCard("Cedar Point", "Jasper, AB", 2, null, 0, onDetails = {}, onSelect = {}, selected = false)
        } } }

        compose.onNode(hasText("Pine Ridge") and hasClickAction()).assertIsSelected()
        compose.onNode(hasText("Cedar Point") and hasClickAction()).assertIsNotSelected()
    }

    @Test
    fun anUnreadNoticeOffersMarkAsReadAndAReadOneDoesnt() {
        val unread = Notification("win", "demo", NotificationType.WIN, "Won demo lottery", "Choose your stay", Timestamp.now())
        val read = Notification("lose", "demo", NotificationType.LOSE, "Not selected", "Thanks", Timestamp(1000, 0), read = true)
        val marked = mutableListOf<String>()
        compose.setContent { LambdaCampsiteTheme {
            InboxContent(NotificationUiState(notifications = listOf(unread, read), isLoading = false),
                onOpen = {}, onRetry = {}, onRetryRead = {}, onDismissError = {}, onBackToInbox = {},
                onBack = {}, onBrowse = {}, onMarkRead = { marked += it })
        } }

        val actions = compose.onNodeWithText(unread.title, substring = true)
            .fetchSemanticsNode().config.getOrNull(SemanticsActions.CustomActions)
        val markRead = actions?.firstOrNull { it.label == text(R.string.flow8_mark_read) }
        assertNotNull(markRead)
        compose.runOnUiThread { markRead!!.action() }

        compose.runOnIdle { assertEquals(listOf("win"), marked) }
        compose.onNodeWithText(read.title, substring = true)
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.CustomActions))
    }
}
