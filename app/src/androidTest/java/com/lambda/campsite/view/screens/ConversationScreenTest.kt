/*
 * Purpose: Checks Flow 20 conversation, retry and reservation entry actions in Compose.
 * Outstanding issues: None known.
 */
package com.lambda.campsite.view.screens

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.google.firebase.Timestamp
import com.lambda.campsite.R
import com.lambda.campsite.controller.ConversationUiState
import com.lambda.campsite.controller.EntrantReservationsUiState
import com.lambda.campsite.controller.OwnerReservationsUiState
import com.lambda.campsite.model.Message
import com.lambda.campsite.model.Reservation
import com.lambda.campsite.view.theme.LambdaCampsiteTheme
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Screen tests for owner messaging (02.12.01) and entrant replies (01.14.01). */
class ConversationScreenTest {
    @get:Rule val compose = createComposeRule()
    private fun text(id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)
    private val stay = Reservation("booking-1", "guest", "Jordan Lee", "owner", "site",
        "Aspen Hollow Campsite", "lottery", LocalDate.of(2027, 5, 15), LocalDate.of(2027, 5, 18),
        2, Timestamp.now(), Timestamp.now())

    @Test fun ownerCanWriteAndSeeEntrantReplyInTheSameConversation() {
        val state = mutableStateOf(ConversationUiState(isLoading = false,
            messages = listOf(Message("incoming", "guest", "Can we arrive after 7 PM?", Timestamp.now()))))
        var sent = ""
        compose.setContent { LambdaCampsiteTheme {
            ConversationContent(stay, "owner", "Sam Carter", state.value, {},
                onDraftChanged = { state.value = state.value.copy(draft = it) },
                onSend = { sent = state.value.draft }, onLoadOlder = {}, onRetry = {})
        } }

        compose.onAllNodesWithText("Jordan Lee")[0].assertIsDisplayed()
        compose.onNodeWithText("Can we arrive after 7 PM?").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).performTextInput("Yes, before 8 PM")
        compose.onNodeWithContentDescription(text(R.string.flow20_send)).performClick()
        compose.runOnIdle { assertEquals("Yes, before 8 PM", sent) }
    }

    @Test fun entrantSeesOwnerNameAndCanRetryAnUnsentMessage() {
        val state = mutableStateOf(ConversationUiState(isLoading = false,
            messages = listOf(Message("from-owner", "owner", "Gate code is in your details.", Timestamp.now())),
            draft = "Thanks for the update", sendFailed = true))
        var attempts = 0
        compose.setContent { LambdaCampsiteTheme {
            ConversationContent(stay, "guest", "Sam Carter", state.value, {},
                onDraftChanged = { state.value = state.value.copy(draft = it, sendFailed = false) },
                onSend = { attempts++ }, onLoadOlder = {}, onRetry = {})
        } }

        compose.onAllNodesWithText("Sam Carter")[0].assertIsDisplayed()
        compose.onNodeWithText("Gate code is in your details.").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.flow20_send_failed)).performClick()
        compose.runOnIdle { assertEquals(1, attempts) }
    }

    @Test fun bothReservationDetailsScreensOpenTheirConversation() {
        var ownerOpens = 0
        compose.setContent { LambdaCampsiteTheme {
            OwnerReservationDetailsScreen(stay,
                OwnerReservationsUiState(reservations = listOf(stay), isLoading = false),
                onBack = {}, onRejectRequested = {}, onRejectDismissed = {},
                onRejectConfirmed = {}, onRejectResultShown = {}, onMessage = { ownerOpens++ })
        } }
        compose.onNodeWithText(text(R.string.flow20_message_guest)).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, ownerOpens) }
    }

    @Test fun entrantReservationDetailsOpensConversation() {
        var entrantOpens = 0
        compose.setContent { LambdaCampsiteTheme {
            EntrantReservationDetailsContent(stay.id,
                EntrantReservationsUiState(reservations = listOf(stay), isLoading = false),
                location = null, onCancelRequested = {}, onCancelDismissed = {},
                onCancelConfirmed = {}, onBack = {}, onMessage = { entrantOpens++ })
        } }
        compose.onNodeWithText(text(R.string.flow20_message_owner)).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, entrantOpens) }
    }
}
