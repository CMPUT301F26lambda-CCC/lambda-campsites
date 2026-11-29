/*
 * Purpose: unit tests for NearbyCampsites (WOW factor: map view): the
 * distance between two points, which campsites fall inside the radius, and
 * their order.
 *
 * Outstanding issues: None known.
 *
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code, helped
 * Sashreek Addanki write these tests on November 29, 2026. It helped with
 * the test cases and the Kotlin code. Sashreek Addanki reviewed them.
 */
package com.lambda.campsite.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NearbyCampsitesTest {
    private val edmonton = PlaceLocation("", 53.5461, -113.4938)
    private val stAlbert = Campsite("st-albert", "owner", "Big Lake", "St. Albert, AB",
        latitude = 53.6305, longitude = -113.6256)
    private val elkIsland = Campsite("elk", "owner", "Elk Island", "Elk Island, AB",
        latitude = 53.6000, longitude = -112.8667)
    private val jasper = Campsite("jasper", "owner", "Whistlers", "Jasper, AB",
        latitude = 52.8734, longitude = -118.0814)

    @Test fun `the distance between Edmonton and Jasper is about 314 km`() {
        val distance = NearbyCampsites.distanceKm(53.5461, -113.4938, 52.8734, -118.0814)
        assertEquals(314.0, distance, 2.0)
    }

    @Test fun `a point is no distance from itself`() {
        assertEquals(0.0, NearbyCampsites.distanceKm(53.5, -113.5, 53.5, -113.5), 0.0001)
    }

    @Test fun `only campsites inside the radius are listed, nearest first`() {
        val nearby = NearbyCampsites.within(listOf(jasper, elkIsland, stAlbert), edmonton, 50)

        assertEquals(listOf("st-albert", "elk"), nearby.map { it.campsite.id })
        assertTrue(nearby[0].distanceKm < nearby[1].distanceKm)
    }

    @Test fun `a bigger radius takes in farther campsites`() {
        assertEquals(1, NearbyCampsites.within(listOf(jasper, elkIsland, stAlbert), edmonton, 25).size)
        assertEquals(2, NearbyCampsites.within(listOf(jasper, elkIsland, stAlbert), edmonton, 100).size)
    }

    @Test fun `unpublished campsites and ones without a pin are left out`() {
        val draft = stAlbert.copy(id = "draft", published = false)
        val noPin = stAlbert.copy(id = "no-pin", latitude = null, longitude = null)

        val nearby = NearbyCampsites.within(listOf(draft, noPin, stAlbert), edmonton, 50)

        assertEquals(listOf("st-albert"), nearby.map { it.campsite.id })
    }
}
