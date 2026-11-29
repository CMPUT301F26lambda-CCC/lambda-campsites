/*
 * AI use: Gemini 3.8 Flash (Google DeepMind) helped write these tests in November 2026.
 * It helped with test cases for searching places, pin dragging, coordinate updates
 * and controller factory. Raghav Sethi reviewed, ran, and committed them.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
 * Addanki replace the drag test with tests for tapping the map, naming the
 * tapped point and the address search, on November 29, 2026. Sashreek
 * Addanki reviewed them.
 */
package com.lambda.campsite.controller

import com.lambda.campsite.testutil.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import com.lambda.campsite.model.PlaceLocation
import com.lambda.campsite.model.repository.PlaceSearchRepository
import java.io.IOException
import org.junit.Assert.assertFalse

/** Tests for [MapLocationController]: search and pin position adjustments (US 02.01.02). */
class MapLocationControllerTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `initial state defaults to Elk Island if no coordinates provided`() {
        val controller = MapLocationController()
        val state = controller.state.value

        assertEquals(53.6000, state.latitude, 0.001)
        assertEquals(-112.8667, state.longitude, 0.001)
        assertEquals("Elk Island National Park, AB", state.pinLocationName)
    }

    @Test
    fun `searching query filters suggestions`() {
        val controller = MapLocationController()

        controller.onQueryChange("Jasper")
        val suggestions = controller.state.value.suggestions

        assertEquals(1, suggestions.size)
        assertEquals("Jasper National Park, AB", suggestions.first().name)
    }

    @Test
    fun `selecting place updates pinned coordinates and name`() {
        val controller = MapLocationController()
        val place = PlaceLocation("Banff National Park, AB", 51.4968, -115.9281)

        controller.onPlaceSelected(place)

        val state = controller.state.value
        assertEquals(51.4968, state.latitude, 0.0001)
        assertEquals(-115.9281, state.longitude, 0.0001)
        assertEquals("Banff National Park, AB", state.pinLocationName)
    }

    @Test
    fun `tapping the map moves the pin and names it by its coordinates`() {
        val controller = MapLocationController(50.0, -110.0, "Test Place")

        controller.onMapTapped(51.5, -116.25)

        val state = controller.state.value
        assertEquals(51.5, state.latitude, 0.0001)
        assertEquals(-116.25, state.longitude, 0.0001)
        assertEquals("51.5000° N, 116.2500° W", state.pinLocationName)
        assertEquals(0, state.cameraMoves)
    }

    @Test
    fun `a tapped point is named by its address once one is found`() {
        val controller = MapLocationController(places = FakePlaces(name = "Lake Louise, AB"))

        controller.onMapTapped(51.42, -116.18)

        assertEquals("Lake Louise, AB", controller.state.value.pinLocationName)
    }

    @Test
    fun `searching looks the address up and lists its results first`() {
        val lakeLouise = PlaceLocation("Lake Louise, AB", 51.42, -116.18)
        val places = FakePlaces(results = listOf(lakeLouise))
        val controller = MapLocationController(places = places)

        controller.onQueryChange("Lake Louise")
        controller.onSearch()

        val state = controller.state.value
        assertEquals(listOf("Lake Louise"), places.queries)
        assertEquals(listOf(lakeLouise), state.suggestions)
        assertFalse(state.isSearching)
        assertFalse(state.noResults)
    }

    @Test
    fun `a search that finds nothing says so`() {
        val controller = MapLocationController(places = FakePlaces())

        controller.onQueryChange("Nowhere in particular")
        controller.onSearch()

        assertTrue(controller.state.value.noResults)
        assertTrue(controller.state.value.suggestions.isEmpty())
    }

    @Test
    fun `a failed search still offers the matching parks`() {
        val controller = MapLocationController(places = FakePlaces(fails = true))

        controller.onQueryChange("Banff")
        controller.onSearch()

        assertEquals(listOf("Banff National Park, AB"), controller.state.value.suggestions.map { it.name })
        assertFalse(controller.state.value.noResults)
    }

    @Test
    fun `picking a result moves the map to it`() {
        val controller = MapLocationController()

        controller.onPlaceSelected(PlaceLocation("Canmore, AB", 51.0890, -115.3597))

        assertEquals(1, controller.state.value.cameraMoves)
    }

    @Test
    fun `a saved location without a name is labelled by its coordinates`() {
        val controller = MapLocationController(49.05, -113.91)

        assertEquals("49.0500° N, 113.9100° W", controller.state.value.pinLocationName)
    }

    /** A [PlaceSearchRepository] that answers from memory, or fails like an offline phone. */
    private class FakePlaces(
        private val results: List<PlaceLocation> = emptyList(),
        private val name: String? = null,
        private val fails: Boolean = false,
    ) : PlaceSearchRepository {
        val queries = mutableListOf<String>()

        override suspend fun search(query: String, limit: Int): List<PlaceLocation> {
            queries += query
            if (fails) throw IOException("Offline")
            return results
        }

        override suspend fun nameFor(latitude: Double, longitude: Double): String? {
            if (fails) throw IOException("Offline")
            return name
        }
    }
}
