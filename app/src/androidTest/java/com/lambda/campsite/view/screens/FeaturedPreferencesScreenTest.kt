/*
 * Purpose: checks the entrant's Flow 29 preference save, clear and skip actions.
 * Outstanding issues: None known.
 */
package com.lambda.campsite.view.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.lambda.campsite.controller.ProfileController
import com.lambda.campsite.model.CampsitePreferences
import com.lambda.campsite.model.Profile
import com.lambda.campsite.testutil.ScreenFakeProfile
import com.lambda.campsite.view.theme.LambdaCampsiteTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Intent tests for setting, clearing and skipping the saved carousel choices. */
class FeaturedPreferencesScreenTest {
    @get:Rule val compose = createComposeRule()
    private val initial = Profile("guest", "Guest", "guest@example.com")

    @Test fun savesAndClearsChoices() {
        val repository = ScreenFakeProfile(initial)
        val controller = ProfileController(repository)
        var backCount = 0
        compose.setContent { LambdaCampsiteTheme {
            FeaturedPreferencesScreen(controller) { backCount++ }
        } }
        compose.waitUntil(5000) { controller.state.value.profile != null }

        compose.onNodeWithText("Preferred locations").performTextInput("Banff")
        compose.onNodeWithText("Save preferences").performClick()
        compose.waitUntil(5000) { backCount == 1 }
        assertEquals(listOf("Banff"), controller.state.value.profile?.campsitePreferences?.locations)

        compose.onNodeWithText("Clear preferences").performClick()
        compose.waitUntil(5000) { backCount == 2 }
        assertEquals(CampsitePreferences(), controller.state.value.profile?.campsitePreferences)
    }

    @Test fun skipLeavesChoicesUntouched() {
        val choices = CampsitePreferences(locations = listOf("Jasper"))
        val controller = ProfileController(ScreenFakeProfile(initial.copy(campsitePreferences = choices)))
        var backCount = 0
        compose.setContent { LambdaCampsiteTheme {
            FeaturedPreferencesScreen(controller) { backCount++ }
        } }
        compose.waitUntil(5000) { controller.state.value.profile != null }

        compose.onNodeWithText("Skip for now").assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertEquals(1, backCount)
            assertEquals(choices, controller.state.value.profile?.campsitePreferences)
        }
    }
}
