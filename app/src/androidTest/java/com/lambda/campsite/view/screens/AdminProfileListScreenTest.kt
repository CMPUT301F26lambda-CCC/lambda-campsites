/*
 * Purpose: Checks the admin's profile list in Compose: rows with their roles,
 * the empty state and the failure retry (US 03.05.01).
 * Outstanding issues: None known.
 * AI use: GLM 5.3 Flash (Z.ai), through OpenCode, helped Raghav Sethi write
 * these Flow 24 UI tests, following AdminCampsiteListScreenTest; human review
 * is pending.
 */
package com.lambda.campsite.view.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.lambda.campsite.R
import com.lambda.campsite.model.Profile
import com.lambda.campsite.model.Role
import com.lambda.campsite.view.theme.LambdaCampsiteTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Verifies the admin profile list (US 03.05.01). */
class AdminProfileListScreenTest {
    @get:Rule val compose = createComposeRule()
    private fun text(id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    @Test fun rowsShowTheirRolesAndOpenTheDetailsScreen() {
        val entrant = Profile("device-1", "Jordan Lee", "jordan@example.com")
        val owner = Profile("device-2", "Avery Stone", "avery@example.com",
            roles = setOf(Role.ENTRANT, Role.OWNER))
        var opened: Profile? = null
        compose.setContent { LambdaCampsiteTheme {
            AdminProfileListContent(listOf(entrant, owner), isLoading = false,
                loadFailed = false, onProfileClick = { opened = it }, onRetry = {})
        } }

        compose.onNodeWithText(text(R.string.admin_profile_list_title)).assertIsDisplayed()
        compose.onNodeWithText("Jordan Lee").assertIsDisplayed()
        compose.onNodeWithText("Avery Stone").assertIsDisplayed()
        // Roles are part of each row, so an owner row names both roles.
        compose.onNodeWithText(text(R.string.role_owner), substring = true).assertIsDisplayed()
        compose.onNodeWithText("Avery Stone").performClick()
        compose.runOnIdle { assertEquals("device-2", opened?.deviceId) }
    }

    @Test fun anEmptyListSaysSo() {
        compose.setContent { LambdaCampsiteTheme {
            AdminProfileListContent(emptyList(), isLoading = false, loadFailed = false,
                onProfileClick = {}, onRetry = {})
        } }
        compose.onNodeWithText(text(R.string.admin_profile_list_empty)).assertIsDisplayed()
    }

    @Test fun aFailedListOffersRetry() {
        compose.setContent { LambdaCampsiteTheme {
            AdminProfileListContent(emptyList(), isLoading = false, loadFailed = true,
                onProfileClick = {}, onRetry = {})
        } }
        compose.onNodeWithText(text(R.string.admin_profile_list_load_failed))
            .assertIsDisplayed()
        compose.onNodeWithText(text(R.string.owner_retry)).assertIsDisplayed()
    }
}
