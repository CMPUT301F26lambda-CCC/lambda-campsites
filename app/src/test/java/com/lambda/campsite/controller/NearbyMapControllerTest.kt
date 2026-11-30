/*
 * Purpose: unit tests for NearbyMapController (WOW factor: map view): using
 * the phone's location, falling back to a searched place, changing the
 * radius, live campsite changes and the tapped pin.
 *
 * Outstanding issues: None known.
 *
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code, helped
 * Sashreek Addanki write these tests on November 29, 2026. It helped with
 * the test cases and the Kotlin code. Sashreek Addanki reviewed them. On
 * November 30, 2026 it helped add the campsite photo test.
 */
package com.lambda.campsite.controller

import com.lambda.campsite.model.Campsite
import com.lambda.campsite.model.PlaceLocation
import com.lambda.campsite.model.repository.DeviceLocationRepository
import com.lambda.campsite.model.repository.FakeCampsiteRepository
import com.lambda.campsite.model.repository.PlaceSearchRepository
import com.lambda.campsite.testutil.MainDispatcherRule
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class NearbyMapControllerTest {
    @get:Rule val dispatcher = MainDispatcherRule()

    private val edmonton = PlaceLocation("", 53.5461, -113.4938)
    private val stAlbert = Campsite("st-albert", "owner", "Big Lake", "St. Albert, AB",
        latitude = 53.6305, longitude = -113.6256)
    private val elkIsland = Campsite("elk", "owner", "Elk Island", "Elk Island, AB",
        latitude = 53.6000, longitude = -112.8667)
    private val jasper = Campsite("jasper", "owner", "Whistlers", "Jasper, AB",
        latitude = 52.8734, longitude = -118.0814)

    private fun controller(
        campsites: FakeCampsiteRepository = FakeCampsiteRepository(initial = listOf(stAlbert, elkIsland, jasper)),
        here: PlaceLocation? = edmonton,
        places: PlaceSearchRepository? = null,
    ) = NearbyMapController(campsites, DeviceLocationRepository { here }, places)

    @Test fun `the phone's location lists the campsites within the default radius, nearest first`() {
        val control = controller()

        control.onLocationPermissionResult(granted = true)

        val state = control.state.value
        assertEquals(edmonton, state.center)
        assertTrue(state.centerIsDevice)
        assertEquals(50, state.radiusKm)
        assertEquals(listOf("st-albert", "elk"), state.results.map { it.campsite.id })
        assertEquals(1, state.cameraMoves)
    }

    @Test fun `each nearby campsite gets its photo URL`() {
        val withPhoto = stAlbert.copy(imageId = "photo-big-lake")
        val images = com.lambda.campsite.model.repository.FakeImageRepository(
            initial = listOf(com.lambda.campsite.model.Image("photo-big-lake", "owner")))
        val control = NearbyMapController(FakeCampsiteRepository(initial = listOf(withPhoto, elkIsland, jasper)),
            DeviceLocationRepository { edmonton }, null, images)

        control.onLocationPermissionResult(granted = true)

        assertEquals("fake://images/photo-big-lake.jpg", control.state.value.photoUrl(withPhoto))
        assertNull(control.state.value.photoUrl(elkIsland))
    }

    @Test fun `refusing the location asks for a place instead`() {
        val control = controller()

        control.onLocationPermissionResult(granted = false)

        assertTrue(control.state.value.locationUnavailable)
        assertNull(control.state.value.center)
        assertTrue(control.state.value.results.isEmpty())
    }

    @Test fun `a location that can't be found also asks for a place`() {
        val control = controller(here = null)

        control.onUseMyLocation()

        assertTrue(control.state.value.locationUnavailable)
        assertFalse(control.state.value.isLocating)
    }

    @Test fun `a searched place becomes the centre`() {
        val jasperTown = PlaceLocation("Jasper, AB", 52.8737, -118.0814)
        val control = controller(places = FakePlaces(listOf(jasperTown)))
        control.onLocationPermissionResult(granted = false)

        control.onQueryChange("Jasper")
        control.onSearch()
        control.onPlaceSelected(control.state.value.suggestions.single())

        val state = control.state.value
        assertEquals(jasperTown, state.center)
        assertFalse(state.centerIsDevice)
        assertFalse(state.locationUnavailable)
        assertEquals(listOf("jasper"), state.results.map { it.campsite.id })
    }

    @Test fun `a search that finds nothing says so`() {
        val control = controller(places = FakePlaces(emptyList()))

        control.onQueryChange("Nowhere")
        control.onSearch()

        assertTrue(control.state.value.noResults)
    }

    @Test fun `changing the radius changes the list and moves the map`() {
        val control = controller()
        control.onUseMyLocation()

        control.onRadiusSelected(25)

        assertEquals(listOf("st-albert"), control.state.value.results.map { it.campsite.id })
        assertEquals(2, control.state.value.cameraMoves)
    }

    @Test fun `a radius that isn't offered is ignored`() {
        val control = controller()

        control.onRadiusSelected(7)

        assertEquals(50, control.state.value.radiusKm)
    }

    @Test fun `a new campsite nearby appears straight away`() {
        val campsites = FakeCampsiteRepository(initial = listOf(jasper))
        val control = controller(campsites = campsites)
        control.onUseMyLocation()
        assertTrue(control.state.value.results.isEmpty())

        campsites.changeElsewhere(stAlbert)

        assertEquals(listOf("st-albert"), control.state.value.results.map { it.campsite.id })
    }

    @Test fun `a tapped pin's card goes when the campsite leaves the radius`() {
        val control = controller()
        control.onUseMyLocation()
        control.onCampsiteSelected("elk")
        assertEquals("elk", control.state.value.selected?.campsite?.id)

        control.onRadiusSelected(25)

        assertNull(control.state.value.selected)
    }

    /** A [PlaceSearchRepository] that answers from memory. */
    private class FakePlaces(private val results: List<PlaceLocation>, private val fails: Boolean = false) :
        PlaceSearchRepository {
        override suspend fun search(query: String, limit: Int): List<PlaceLocation> {
            if (fails) throw IOException("Offline")
            return results
        }

        override suspend fun nameFor(latitude: Double, longitude: Double): String? = null
    }
}
