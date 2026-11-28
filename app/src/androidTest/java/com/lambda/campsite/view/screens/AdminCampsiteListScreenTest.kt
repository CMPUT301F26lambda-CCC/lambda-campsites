/*
 * Purpose: Checks the admin's campsite list in Compose: rows with their
 * published state, the empty state and the failure retry.
 * Outstanding issues: None known.
 * AI use: GLM 5.3 Flash (Z.ai), through OpenCode, helped Raghav Sethi write
 * these Flow 27 UI tests, following OwnerCampsiteListScreen's tests; human
 * review is pending.
 */
package com.lambda.campsite.view.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.lambda.campsite.R
import com.lambda.campsite.model.Campsite
import com.lambda.campsite.view.theme.LambdaCampsiteTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Verifies the admin campsite list feeding the moderation screen (US 03.09.01, 03.10.01). */
class AdminCampsiteListScreenTest {
    @get:Rule val compose = createComposeRule()
    private fun text(id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    @Test fun rowsShowTheirPublishedStateAndOpenTheModerationScreen() {
        val published = Campsite("site-1", "owner-1", "Moose Lake Campsite", "Alberta")
        val unpublished = Campsite("site-2", "owner-2", "Hidden Pines", "Alberta",
            published = false)
        var opened: Campsite? = null
        compose.setContent { LambdaCampsiteTheme {
            AdminCampsiteListContent(listOf(published, unpublished), isLoading = false,
                loadFailed = false,
                onCampsiteClick = { opened = it }, onRetry = {})
        } }

        compose.onNodeWithText(text(R.string.admin_campsite_list_title)).assertIsDisplayed()
        compose.onNodeWithText("Moose Lake Campsite").assertIsDisplayed()
        compose.onNodeWithText("Hidden Pines").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.admin_campsite_unpublished)).assertIsDisplayed()
        compose.onNodeWithText("Hidden Pines").performClick()
        compose.runOnIdle { assertEquals("site-2", opened?.id) }
    }

    @Test fun emptyAndFailedListsShowTheirOwnStates() {
        compose.setContent { LambdaCampsiteTheme {
            AdminCampsiteListContent(emptyList(), isLoading = false, loadFailed = false,
                onCampsiteClick = {}, onRetry = {})
        } }
        compose.onNodeWithText(text(R.string.admin_campsite_list_empty)).assertIsDisplayed()

        compose.setContent { LambdaCampsiteTheme {
            AdminCampsiteListContent(emptyList(), isLoading = false, loadFailed = true,
                onCampsiteClick = {}, onRetry = {})
        } }
        compose.onNodeWithText(text(R.string.admin_campsite_list_load_failed))
            .assertIsDisplayed()
        compose.onNodeWithText(text(R.string.owner_retry)).assertIsDisplayed()
    }
}
