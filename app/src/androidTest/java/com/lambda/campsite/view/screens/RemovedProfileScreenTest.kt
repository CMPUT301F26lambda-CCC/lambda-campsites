/*
 * Purpose: Verifies that a removed account sees an access block instead of app navigation.
 * Outstanding issues: None known.
 */
package com.lambda.campsite.view.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.test.platform.app.InstrumentationRegistry
import com.lambda.campsite.R
import com.lambda.campsite.controller.ProfileController
import com.lambda.campsite.model.Profile
import com.lambda.campsite.testutil.ScreenFakeProfile
import com.lambda.campsite.view.LambdaCampsiteApp
import com.lambda.campsite.view.theme.LambdaCampsiteTheme
import org.junit.Rule
import org.junit.Test

/** UI regression for the removed-account gate in Flow 25. */
class RemovedProfileScreenTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun removedAccountCannotOpenTheNormalApp() {
        val removed = Profile("old-user", "Alex", "alex@example.com", removed = true)
        val controller = ProfileController(ScreenFakeProfile(removed))
        compose.setContent { LambdaCampsiteTheme { LambdaCampsiteApp(controller) } }

        compose.onNodeWithText(context.getString(R.string.removed_profile_title))
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Heading, Unit))
        compose.onNodeWithText(context.getString(R.string.removed_profile_message))
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion,
                LiveRegionMode.Polite))
        compose.onNodeWithText(context.getString(R.string.tab_reservations)).assertDoesNotExist()
    }
}
