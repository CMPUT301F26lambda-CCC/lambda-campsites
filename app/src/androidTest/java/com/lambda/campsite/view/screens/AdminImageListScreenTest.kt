/*
 * Purpose: Checks the admin's image list in Compose: rows with the campsite
 * or profile using each image, the confirmation dialog, the failure retry and
 * the empty state (US 03.06.01).
 * Outstanding issues: None known.
 * AI use: GLM 5.3 Flash (Z.ai), through OpenCode, helped Raghav Sethi write
 * these Flow 24 UI tests, following AdminCampsiteModerationScreenTest; human
 * review is pending.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
 * Addanki fix the failed-load test, which left isLoading on (#46), on
 * November 29, 2026. Sashreek Addanki reviewed it.
 */
package com.lambda.campsite.view.screens

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.lambda.campsite.R
import com.lambda.campsite.controller.AdminImageListUiState
import com.lambda.campsite.controller.ImageOwnerInfo
import com.lambda.campsite.controller.ImageOwnerKind
import com.lambda.campsite.model.Image
import com.lambda.campsite.view.theme.LambdaCampsiteTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

/** Verifies the admin image list (US 03.06.01). */
class AdminImageListScreenTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private fun text(id: Int) = context.getString(id)

    private fun state() = AdminImageListUiState(
        images = listOf(Image("image-1", "owner-1"), Image("image-2", "device-1")),
        owners = mapOf(
            "image-1" to ImageOwnerInfo(ImageOwnerKind.CAMPSITE, "Moose Lake Campsite", "owner-1"),
            "image-2" to ImageOwnerInfo(ImageOwnerKind.PROFILE, "Jordan Lee", "device-1"),
        ),
        urls = mapOf("image-1" to "fake://images/image-1.jpg"),
        isLoading = false,
    )

    @Test fun rowsShowWhichCampsiteOrProfileUsesEachImage() {
        var requested: String? = null
        compose.setContent { LambdaCampsiteTheme {
            AdminImageListContent(state(),
                onRetry = {}, onRemoveRequested = { requested = it },
                onRemovalConfirmed = {}, onRemovalDismissed = {}, onRemovalRetry = {})
        } }

        compose.onNodeWithText(text(R.string.admin_image_list_title)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(
            R.string.admin_image_campsite_format, "Moose Lake Campsite")).assertIsDisplayed()
        compose.onNodeWithText(context.getString(
            R.string.admin_image_profile_format, "Jordan Lee")).assertIsDisplayed()
        compose.onAllNodesWithText(text(R.string.admin_image_remove))[0].performClick()
        compose.runOnIdle { assertEquals("image-1", requested) }
    }

    @Test fun anImageInUseNowhereSaysSo() {
        compose.setContent { LambdaCampsiteTheme {
            AdminImageListContent(state().copy(
                images = listOf(Image("image-3", "owner-1")),
                owners = mapOf("image-3" to ImageOwnerInfo(ImageOwnerKind.UNUSED, null, "owner-1")),
                urls = emptyMap()),
                onRetry = {}, onRemoveRequested = {}, onRemovalConfirmed = {},
                onRemovalDismissed = {}, onRemovalRetry = {})
        } }
        compose.onNodeWithText(text(R.string.admin_image_unused)).assertIsDisplayed()
    }

    @Test fun confirmingTheDialogAsksToRemoveAndReportsTheChoice() {
        var confirmed = false
        var dismissed = false
        val state = mutableStateOf(state())
        compose.setContent { LambdaCampsiteTheme {
            AdminImageListContent(state.value,
                onRetry = {},
                onRemoveRequested = { id ->
                    state.value = state.value.copy(pendingRemoval = id) },
                onRemovalConfirmed = {
                    // Like the controller: the write lands and the live
                    // listener drops the row.
                    state.value = state.value.copy(
                        pendingRemoval = null, removed = "image-1",
                        images = state.value.images.filterNot { it.id == "image-1" })
                    confirmed = true
                },
                onRemovalDismissed = { dismissed = true }, onRemovalRetry = {})
        } }

        compose.onAllNodesWithText(text(R.string.admin_image_remove))[0].performClick()
        compose.onNodeWithText(text(R.string.admin_image_remove_title)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.admin_image_confirm_remove)).performClick()
        compose.runOnIdle {
            assertEquals(true, confirmed)
            assertEquals(false, dismissed)
        }
        compose.onNodeWithText(text(R.string.admin_image_removed)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(
            R.string.admin_image_campsite_format, "Moose Lake Campsite"))
            .assertDoesNotExist()
    }

    @Test fun aFailedRemovalOffersARetry() {
        var retried = false
        compose.setContent { LambdaCampsiteTheme {
            AdminImageListContent(state().copy(removalFailed = "image-1"),
                onRetry = {}, onRemoveRequested = {}, onRemovalConfirmed = {},
                onRemovalDismissed = {}, onRemovalRetry = { retried = true })
        } }
        compose.onNodeWithText(text(R.string.admin_image_removal_failed)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.owner_retry)).assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(true, retried) }
    }

    @Test fun anEmptyListSaysSo() {
        compose.setContent { LambdaCampsiteTheme {
            AdminImageListContent(AdminImageListUiState(isLoading = false),
                onRetry = {}, onRemoveRequested = {}, onRemovalConfirmed = {},
                onRemovalDismissed = {}, onRemovalRetry = {})
        } }
        compose.onNodeWithText(text(R.string.admin_image_list_empty)).assertIsDisplayed()
    }

    @Test fun removingTheLastImageStillShowsSuccess() {
        compose.setContent { LambdaCampsiteTheme {
            AdminImageListContent(AdminImageListUiState(
                isLoading = false, removed = "image-1"),
                onRetry = {}, onRemoveRequested = {}, onRemovalConfirmed = {},
                onRemovalDismissed = {}, onRemovalRetry = {})
        } }

        compose.onNodeWithText(text(R.string.admin_image_removed)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.admin_image_list_empty)).assertIsDisplayed()
    }

    @Test fun aFailedListOffersRetry() {
        var retried = false
        compose.setContent { LambdaCampsiteTheme {
            AdminImageListContent(AdminImageListUiState(isLoading = false, loadFailed = true),
                onRetry = { retried = true }, onRemoveRequested = {}, onRemovalConfirmed = {},
                onRemovalDismissed = {}, onRemovalRetry = {})
        } }
        compose.onNodeWithText(text(R.string.admin_image_list_load_failed)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.owner_retry)).assertIsDisplayed()
        compose.runOnIdle { assertFalse(retried) }
    }
}
