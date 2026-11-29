/*
 * Purpose: checks Flow 29 ranking and the upcoming availability rule.
 * Outstanding issues: None known.
 */
package com.lambda.campsite.model

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit tests for the campsite choices shown on entrant Home. */
class FeaturedCampsitesTest {
    private val today = LocalDate.of(2026, 12, 1)
    private val open = Availability(today, today.plusDays(3))
    private fun site(id: String, location: String = "Jasper", published: Boolean = true,
        ratingCount: Int = 0, ratingSum: Int = 0): Campsite = Campsite(
        id = id, ownerId = "owner", name = id, location = location,
        maxOccupancy = 4, pricePerNight = 70.0, amenities = listOf("Showers"),
        ratingCount = ratingCount, ratingSum = ratingSum, published = published,
    )

    @Test fun `only published sites with a future free night appear`() {
        val sites = listOf(site("open"), site("hidden", published = false),
            site("full"), site("expired"), site("no-season"))
        val calendars = mapOf(
            "open" to open,
            "hidden" to open,
            "full" to open.copy(bookedNights = setOf(today, today.plusDays(1), today.plusDays(2))),
            "expired" to Availability(today.minusDays(2), today),
        )

        assertEquals(listOf("open"), FeaturedCampsites.choose(sites, calendars,
            CampsitePreferences(), emptySet(), today).map { it.id })
    }

    @Test fun `saved choices and activity rank matching sites first`() {
        val familiar = site("familiar", location = "Banff")
        val popular = site("popular", ratingCount = 4, ratingSum = 20)
        val preferences = CampsitePreferences(locations = listOf("Banff"),
            typicalGuests = 3, minPrice = 50.0, maxPrice = 100.0, amenities = listOf("Showers"))

        assertEquals("familiar", FeaturedCampsites.choose(listOf(popular, familiar),
            mapOf("popular" to open, "familiar" to open), preferences,
            setOf("familiar"), today).first().id)
    }

    @Test fun `new entrant sees the most popular eligible site first`() {
        val popular = site("popular", ratingCount = 5, ratingSum = 25)
        val unrated = site("unrated")

        assertEquals("popular", FeaturedCampsites.choose(listOf(unrated, popular),
            mapOf("popular" to open, "unrated" to open), CampsitePreferences(),
            emptySet(), today).first().id)
    }

    @Test fun `preferences reject impossible values`() {
        assertTrue(CampsitePreferences().isValid())
        assertFalse(CampsitePreferences(typicalGuests = 0).isValid())
        assertFalse(CampsitePreferences(minPrice = 90.0, maxPrice = 50.0).isValid())
        assertFalse(CampsitePreferences(locations = List(6) { "Place $it" }).isValid())
    }
}
