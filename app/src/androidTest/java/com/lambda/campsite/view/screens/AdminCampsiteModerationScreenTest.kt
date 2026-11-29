/*
 * Purpose: Checks the admin's moderation screen in Compose: the rating and
 * review rows, the confirmation dialog and the failure retry.
 * Outstanding issues: None known.
 * AI use: GLM 5.3 Flash (Z.ai), through OpenCode, helped Raghav Sethi write
 * these Flow 27 UI tests, following CampsiteReviewsTest; human review is
 * pending.
 * Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
 * Addanki make the review removal test open the confirmation through
 * pendingRemoval, like the controller does, on November 28, 2026. Sashreek
 * Addanki reviewed it.
 */
package com.lambda.campsite.view.screens

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.test.platform.app.InstrumentationRegistry
import com.google.firebase.Timestamp
import com.lambda.campsite.R
import com.lambda.campsite.controller.AdminCampsiteModerationUiState
import com.lambda.campsite.controller.ModerationItemId
import com.lambda.campsite.model.Campsite
import com.lambda.campsite.model.CampsiteReview
import com.lambda.campsite.model.Rating
import com.lambda.campsite.view.theme.LambdaCampsiteTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Verifies the moderation screen's rows, confirm dialog and retry (US 03.09.01, 03.10.01). */
class AdminCampsiteModerationScreenTest {
    @get:Rule val compose = createComposeRule()
    private fun text(id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    private val campsite = Campsite("site-1", "owner-1", "Moose Lake Campsite", "Alberta",
        ratingCount = 2, ratingSum = 7)

    private fun state() = AdminCampsiteModerationUiState(
        campsite = campsite, isLoading = false,
        ratings = listOf(Rating("entrant-1", "stay-1", 2, Timestamp(1000, 0))),
        reviews = listOf(CampsiteReview("entrant-1", "stay-1",
            "Rude note left at the site.", Timestamp(1000, 0))))

    @Test fun ratingsAndReviewsShowTheirRemoveActions() {
        var requested: ModerationItemId? = null
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        compose.setContent { LambdaCampsiteTheme {
            AdminCampsiteModerationContent(state(),
                onRetry = {}, onRemoveRequested = { requested = it },
                onRemovalConfirmed = {}, onRemovalDismissed = {}, onRemovalRetry = {},
                onBack = {})
        } }

        compose.onNodeWithText("Moose Lake Campsite").assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.admin_moderation_stars_format, 2))
            .assertIsDisplayed()
        compose.onNodeWithText("Rude note left at the site.").assertIsDisplayed()
        compose.onAllNodesWithText(text(R.string.admin_moderation_remove))[0]
            .performClick()
        compose.runOnIdle { assertEquals(ModerationItemId(true, "entrant-1"), requested) }
    }

    @Test fun confirmingTheDialogAsksToRemoveAndReportsTheChoice() {
        var confirmed = false
        var dismissed = false
        val state = mutableStateOf(state())
        compose.setContent { LambdaCampsiteTheme {
            AdminCampsiteModerationContent(state.value,
                onRetry = {},
                onRemoveRequested = { item ->
                    state.value = state.value.copy(pendingRemoval = item) },
                onRemovalConfirmed = { confirmed = true },
                onRemovalDismissed = { dismissed = true },
                onRemovalRetry = {}, onBack = {})
        } }

        compose.onAllNodesWithText(text(R.string.admin_moderation_remove))[0].performClick()
        compose.onNodeWithText(text(R.string.admin_moderation_remove_rating_title))
            .assertIsDisplayed()
        compose.onNodeWithText(text(R.string.admin_moderation_confirm_remove)).performClick()
        compose.runOnIdle {
            assertEquals(true, confirmed)
            assertEquals(false, dismissed)
        }
    }

    @Test fun aFailedRemovalOffersARetry() {
        compose.setContent { LambdaCampsiteTheme {
            AdminCampsiteModerationContent(state().copy(
                removalFailed = ModerationItemId(true, "entrant-1")),
                onRetry = {}, onRemoveRequested = {}, onRemovalConfirmed = {},
                onRemovalDismissed = {}, onRemovalRetry = {}, onBack = {})
        } }

        compose.onNodeWithText(text(R.string.admin_moderation_removal_failed))
            .assertIsDisplayed()
        compose.onNodeWithText(text(R.string.owner_retry)).assertIsDisplayed()
    }

    @Test fun aRemovedReviewIsAnnouncedAndVanishesFromTheList() {
        val state = mutableStateOf(state())
        compose.setContent { LambdaCampsiteTheme {
            AdminCampsiteModerationContent(state.value,
                onRetry = {},
                // Like the controller: a tap asks for confirmation first.
                onRemoveRequested = { item ->
                    state.value = state.value.copy(pendingRemoval = item) },
                // The repository write lands; the live listener drops the row.
                onRemovalConfirmed = {
                    state.value = state.value.copy(
                        pendingRemoval = null, removed = ModerationItemId(false, "entrant-1"),
                        reviews = emptyList()) },
                onRemovalDismissed = {}, onRemovalRetry = {}, onBack = {})
        } }

        compose.onAllNodesWithText(text(R.string.admin_moderation_remove))[1].performClick()
        compose.onNodeWithText(text(R.string.admin_moderation_remove_review_title))
            .assertIsDisplayed()
        compose.onNodeWithText(text(R.string.admin_moderation_confirm_remove)).performClick()

        compose.onNodeWithText(text(R.string.admin_moderation_review_removed))
            .assertIsDisplayed()
        compose.onNodeWithText("Rude note left at the site.").assertDoesNotExist()
    }

    @Test fun removeCampsiteButtonOpensTheConfirmDialog() {
        var clicked = false
        compose.setContent { LambdaCampsiteTheme {
            AdminCampsiteModerationContent(state(),
                onRetry = {}, onRemoveRequested = {}, onRemovalConfirmed = {},
                onRemovalDismissed = {}, onRemovalRetry = {}, onBack = {},
                onRemoveCampsiteClicked = { clicked = true })
        } }

        compose.onNodeWithText(text(R.string.admin_remove_campsite_button)).performClick()
        compose.runOnIdle { assertEquals(true, clicked) }
    }

    @Test fun confirmDialogWarnsWhenThereIsAnActiveLotteryOrReservation() {
        compose.setContent { LambdaCampsiteTheme {
            AdminCampsiteModerationContent(state().copy(
                confirmingCampsiteRemoval = true, hasActiveLottery = true),
                onRetry = {}, onRemoveRequested = {}, onRemovalConfirmed = {},
                onRemovalDismissed = {}, onRemovalRetry = {}, onBack = {})
        } }

        compose.onNodeWithText(text(R.string.admin_remove_warning_active)).assertIsDisplayed()
    }

    @Test fun confirmDialogHasNoWarningWithoutAnActiveLotteryOrReservation() {
        compose.setContent { LambdaCampsiteTheme {
            AdminCampsiteModerationContent(state().copy(confirmingCampsiteRemoval = true),
                onRetry = {}, onRemoveRequested = {}, onRemovalConfirmed = {},
                onRemovalDismissed = {}, onRemovalRetry = {}, onBack = {})
        } }

        compose.onNodeWithText(text(R.string.admin_remove_warning_active)).assertDoesNotExist()
    }

    @Test fun confirmingCampsiteRemovalInvokesTheCallback() {
        var confirmed = false
        compose.setContent { LambdaCampsiteTheme {
            AdminCampsiteModerationContent(state().copy(confirmingCampsiteRemoval = true),
                onRetry = {}, onRemoveRequested = {}, onRemovalConfirmed = {},
                onRemovalDismissed = {}, onRemovalRetry = {}, onBack = {},
                onRemoveCampsiteConfirmed = { confirmed = true })
        } }

        compose.onNodeWithText(text(R.string.admin_moderation_confirm_remove)).performClick()
        compose.runOnIdle { assertEquals(true, confirmed) }
    }

    @Test fun aFailedCampsiteRemovalShowsAnError() {
        compose.setContent { LambdaCampsiteTheme {
            AdminCampsiteModerationContent(state().copy(campsiteRemovalFailed = true),
                onRetry = {}, onRemoveRequested = {}, onRemovalConfirmed = {},
                onRemovalDismissed = {}, onRemovalRetry = {}, onBack = {})
        } }

        compose.onNodeWithText(text(R.string.admin_remove_failed)).assertIsDisplayed()
    }
}
