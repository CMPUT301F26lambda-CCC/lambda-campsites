/*
 * Purpose: Checks the admin message log screen's rows, empty/error states
 * and search filter (US 03.12.01, #50).
 * Outstanding issues: None known.
 * AI use: Claude Sonnet 5 (Anthropic), used through Claude Code, helped
 * write these tests in November 2026, following AdminCampsiteListScreenTest's
 * pattern.
 */
package com.lambda.campsite.view.screens

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import com.google.firebase.Timestamp
import com.lambda.campsite.R
import com.lambda.campsite.controller.MessageLogRow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AdminMessageLogScreenTest {
    @get:Rule val compose = createComposeRule()
    private fun text(id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    private val row = MessageLogRow(
        id = "res-1/m1", senderName = "Alex Kim", recipientName = "Jordan Lee",
        text = "What time should we arrive?", sentAt = Timestamp(1_800_000_000, 0),
    )

    @Test fun rowShowsSenderRecipientAndText() {
        compose.setContent {
            AdminMessageLogScreen(rows = listOf(row), query = "", onQueryChanged = {})
        }

        compose.onNodeWithText("Alex Kim", substring = true).assertExists()
        compose.onNodeWithText("Jordan Lee", substring = true).assertExists()
        compose.onNodeWithText("What time should we arrive?").assertExists()
    }

    @Test fun emptyStateShowsWhenThereAreNoMessages() {
        compose.setContent {
            AdminMessageLogScreen(rows = emptyList(), query = "", onQueryChanged = {})
        }

        compose.onNodeWithText(text(R.string.admin_message_log_empty)).assertExists()
    }

    @Test fun typingInTheSearchBoxInvokesTheCallback() {
        var queried: String? = null
        compose.setContent {
            AdminMessageLogScreen(rows = listOf(row), query = "", onQueryChanged = { queried = it })
        }

        compose.onNodeWithText(text(R.string.admin_message_log_search_label)).performTextInput("Jordan")
        compose.runOnIdle { assertEquals("Jordan", queried) }
    }

    @Test fun loadFailureShowsAnError() {
        compose.setContent {
            AdminMessageLogScreen(rows = emptyList(), query = "", onQueryChanged = {}, loadFailed = true)
        }

        compose.onNodeWithText(text(R.string.admin_message_log_load_failed)).assertExists()
    }
}
