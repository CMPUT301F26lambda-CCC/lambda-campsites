/*
 * Purpose: checks the nearby map's content in Compose (WOW factor: map
 * view): the list of nearby campsites under the map, the radius chips, the
 * message when the location isn't available, and a tapped pin's card.
 *
 * Outstanding issues: These draw the content from a state. The permission
 * request and the phone's location are covered by NearbyMapControllerTest.
 *
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code, helped
 * Sashreek Addanki write this file on November 29, 2026. It helped with the
 * test cases and the Kotlin code. Sashreek Addanki reviewed it.
 */
package com.lambda.campsite.view.screens

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.lambda.campsite.R
import com.lambda.campsite.controller.NearbyMapUiState
import com.lambda.campsite.model.Campsite
import com.lambda.campsite.model.NearbyCampsite
import com.lambda.campsite.model.PlaceLocation
import com.lambda.campsite.view.theme.LambdaCampsiteTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class NearbyMapContentTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private val bigLake = Campsite("st-albert", "owner", "Big Lake", "St. Albert, AB",
        latitude = 53.6305, longitude = -113.6256)
    private val elkIsland = Campsite("elk", "owner", "Elk Island", "Elk Island, AB",
        latitude = 53.6000, longitude = -112.8667)
    private val found = NearbyMapUiState(
        center = PlaceLocation("", 53.5461, -113.4938), centerIsDevice = true, isLoading = false,
        results = listOf(NearbyCampsite(bigLake, 12.4), NearbyCampsite(elkIsland, 42.0)),
    )

    private fun show(state: NearbyMapUiState, onCampsiteClick: (String) -> Unit = {}, onRadiusSelected: (Int) -> Unit = {}) {
        compose.setContent { LambdaCampsiteTheme {
            NearbyMapContent(state, onBack = {}, onUseMyLocation = {}, onRadiusSelected = onRadiusSelected,
                onQueryChange = {}, onSearch = {}, onPlaceSelected = {}, onCampsiteSelected = {},
                onCampsiteClick = onCampsiteClick, onRetry = {})
        } }
    }

    @Test fun nearbyCampsitesAreListedWithTheirDistanceAndOpenTheirPage() {
        val opened = mutableListOf<String>()
        show(found, onCampsiteClick = { opened += it })

        compose.onNodeWithText(context.resources.getQuantityString(R.plurals.nearby_count_here, 2, 2, 50))
            .assertIsDisplayed()
        compose.onNodeWithText("12.4 km away · St. Albert, AB", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Elk Island").performClick()

        compose.runOnIdle { assertEquals(listOf("elk"), opened) }
    }

    @Test fun theRadiusChipsSayWhichIsSelectedAndChangeIt() {
        val picked = mutableListOf<Int>()
        show(found, onRadiusSelected = { picked += it })

        compose.onNodeWithText(context.getString(R.string.nearby_radius_km, 50)).assertIsSelected()
        compose.onNodeWithText(context.getString(R.string.nearby_radius_km, 25)).performClick()

        compose.runOnIdle { assertEquals(listOf(25), picked) }
    }

    @Test fun withoutTheLocationItAsksForAPlace() {
        show(NearbyMapUiState(isLoading = false, locationUnavailable = true))

        compose.onNodeWithText(context.getString(R.string.nearby_location_unavailable)).assertIsDisplayed()
    }

    @Test fun aTappedPinShowsACardThatOpensTheCampsite() {
        val opened = mutableListOf<String>()
        val state = mutableStateOf(found.copy(selectedId = "st-albert"))
        show(state.value, onCampsiteClick = { opened += it })

        compose.onNodeWithText(context.getString(R.string.nearby_view_details)).performClick()

        compose.runOnIdle { assertEquals(listOf("st-albert"), opened) }
    }
}
