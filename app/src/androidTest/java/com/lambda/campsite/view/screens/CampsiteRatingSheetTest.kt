/*
 * Purpose: Checks the entrant rating action and sheet in Compose.
 * Outstanding issues: None known.
 */
package com.lambda.campsite.view.screens

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.lambda.campsite.R
import com.lambda.campsite.controller.CampsiteRatingUiState
import com.lambda.campsite.view.theme.LambdaCampsiteTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Main UI path for rating a campsite after a completed stay (US 01.13.01). */
class CampsiteRatingSheetTest {
    @get:Rule val compose = createComposeRule()
    private fun text(id: Int, vararg args: Any) =
        InstrumentationRegistry.getInstrumentation().targetContext.getString(id, *args)

    @Test fun completedGuestCanSelectAndSubmitStars() {
        val state = mutableStateOf(CampsiteRatingUiState(
            eligibleReservationId = "stay-1", isLoading = false))
        var submitted = false
        compose.setContent { LambdaCampsiteTheme {
            CampsiteRatingSection(state.value,
                onRateRequested = { state.value = state.value.copy(sheetOpen = true, selectedStars = it) },
                onRetry = {})
            CampsiteRatingSheet("Moose Lake", state.value,
                onStarsSelected = { state.value = state.value.copy(selectedStars = it) },
                onDismiss = { state.value = state.value.copy(sheetOpen = false) },
                onSubmit = { submitted = true })
        } }

        compose.onNodeWithContentDescription(text(R.string.campsite_rating_star_choice, 4)).performClick()
        compose.onNodeWithText(text(R.string.campsite_rating_sheet_title, "Moose Lake")).assertIsDisplayed()
        compose.onAllNodesWithContentDescription(text(R.string.campsite_rating_star_choice, 5))[1]
            .performClick()
        compose.onNodeWithText(text(R.string.campsite_rating_selected, 5)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.campsite_rating_submit)).performClick()
        compose.runOnIdle {
            assertEquals(5, state.value.selectedStars)
            assertEquals(true, submitted)
        }
    }

    @Test fun guestWithoutCompletedStayCannotOpenRatingSheet() {
        compose.setContent { LambdaCampsiteTheme {
            CampsiteRatingSection(CampsiteRatingUiState(isLoading = false),
                onRateRequested = {}, onRetry = {})
        } }

        compose.onNodeWithText(text(R.string.campsite_rating_completed_stay)).assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.campsite_rating_star_choice, 1))
            .assertDoesNotExist()
    }
}
