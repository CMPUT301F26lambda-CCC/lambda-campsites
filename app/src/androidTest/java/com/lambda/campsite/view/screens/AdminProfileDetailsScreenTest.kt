/*
 * Purpose: Checks the admin's profile details screen in Compose: the contact
 * rows, roles and status, the failure retry and the missing-profile state
 * (US 03.05.01).
 * Outstanding issues: None known.
 * AI use: GLM 5.3 Flash (Z.ai), through OpenCode, helped Raghav Sethi write
 * these Flow 24 UI tests, following AdminCampsiteModerationScreenTest; human
 * review is pending.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
 * Addanki fix the failed-load test, which left isLoading on, and match the
 * banned status inside its line (#45), on November 29, 2026. Sashreek
 * Addanki reviewed it.
 */
package com.lambda.campsite.view.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.lambda.campsite.R
import com.lambda.campsite.controller.AdminProfileDetailsUiState
import com.lambda.campsite.model.Profile
import com.lambda.campsite.model.Role
import com.lambda.campsite.view.theme.LambdaCampsiteTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Verifies the admin profile details screen (US 03.05.01). */
class AdminProfileDetailsScreenTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private fun text(id: Int) = context.getString(id)

    private val owner = Profile("device-2", "Avery Stone", "avery@example.com",
        phone = "780-555-0143", roles = setOf(Role.ENTRANT, Role.OWNER),
        policyVersionAgreed = 2)

    private fun state() = AdminProfileDetailsUiState(profile = owner, isLoading = false)

    @Test fun detailsShowThePersonsContactRowsAndStatus() {
        compose.setContent { LambdaCampsiteTheme {
            AdminProfileDetailsContent(state(), onRetry = {}, onBack = {})
        } }

        compose.onNodeWithText("Avery Stone").assertIsDisplayed()
        compose.onNodeWithText("avery@example.com").assertIsDisplayed()
        compose.onNodeWithText("780-555-0143").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.role_owner), substring = true).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.admin_profile_details_status_active))
            .assertIsDisplayed()
        compose.onNodeWithText(context.getString(
            R.string.admin_profile_details_policy_format, 2)).assertIsDisplayed()
    }

    @Test fun aRemovedOrBannedOwnerShowsItsStatus() {
        compose.setContent { LambdaCampsiteTheme {
            AdminProfileDetailsContent(
                state().copy(profile = owner.copy(ownerBanned = true)),
                onRetry = {}, onBack = {})
        } }
        // The status line reads "Active · Owner banned".
        compose.onNodeWithText(text(R.string.admin_profile_details_owner_banned), substring = true)
            .assertIsDisplayed()
    }

    @Test fun aFailedLoadOffersRetry() {
        var retried = false
        compose.setContent { LambdaCampsiteTheme {
            AdminProfileDetailsContent(AdminProfileDetailsUiState(isLoading = false, loadFailed = true),
                onRetry = { retried = true }, onBack = {})
        } }
        compose.onNodeWithText(text(R.string.admin_profile_details_load_failed))
            .assertIsDisplayed()
        compose.onNodeWithText(text(R.string.owner_retry)).assertIsDisplayed()
            .performClick()
        compose.runOnIdle { assertEquals(true, retried) }
    }

    @Test fun aMissingProfileSaysSo() {
        compose.setContent { LambdaCampsiteTheme {
            AdminProfileDetailsContent(AdminProfileDetailsUiState(profile = null,
                isLoading = false), onRetry = {}, onBack = {})
        } }
        compose.onNodeWithText(text(R.string.admin_profile_details_no_such_profile))
            .assertIsDisplayed()
    }
}
