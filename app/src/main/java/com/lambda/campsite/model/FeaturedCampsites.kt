/*
 * Purpose: chooses available campsites for the entrant Home carousel (Flow 29).
 * Outstanding issues: None known.
 */
package com.lambda.campsite.model

import java.time.LocalDate

/** Scores published sites against saved choices and past reservations or lottery entries. */
object FeaturedCampsites {
    /** Returns up to [limit] campsites with an upcoming free night, best match first. */
    fun choose(
        campsites: List<Campsite>,
        calendars: Map<String, Availability?>,
        preferences: CampsitePreferences,
        activityIds: Set<String>,
        today: LocalDate,
        limit: Int = 6,
    ): List<Campsite> {
        val pastSites = campsites.filter { it.id in activityIds }
        return campsites.filter { site ->
            site.published && hasUpcomingFreeNight(calendars[site.id], today)
        }.sortedWith(compareByDescending<Campsite> { score(it, preferences, activityIds, pastSites) }
            .thenBy { it.name.lowercase() }.thenBy { it.id }).take(limit)
    }

    /** Checks for an unbooked night today or later within the configured season. */
    fun hasUpcomingFreeNight(calendar: Availability?, today: LocalDate): Boolean {
        if (calendar == null) return false
        var night = maxOf(calendar.seasonStart, today)
        while (night.isBefore(calendar.seasonEnd)) {
            if (night !in calendar.bookedNights) return true
            night = night.plusDays(1)
        }
        return false
    }

    private fun score(site: Campsite, preferences: CampsitePreferences,
        activityIds: Set<String>, pastSites: List<Campsite>): Double {
        // Rating count is a simple popularity measure for people with no choices yet.
        var result = (site.averageRating ?: 0.0) * 8 + site.ratingCount.coerceAtMost(30)
        if (preferences.locations.any { site.location.contains(it, ignoreCase = true) }) result += 80
        if (preferences.typicalGuests != null && site.maxOccupancy >= preferences.typicalGuests) result += 12
        val price = site.pricePerNight
        if (price != null && (preferences.minPrice != null || preferences.maxPrice != null) &&
            (preferences.minPrice == null || price >= preferences.minPrice) &&
            (preferences.maxPrice == null || price <= preferences.maxPrice)) result += 18
        val words = (site.amenities + site.tags).map { it.lowercase() }.toSet()
        result += preferences.amenities.count { it.lowercase() in words } * 12
        if (site.id in activityIds) result += 20
        if (pastSites.any { previous -> previous.id != site.id &&
                (previous.location.equals(site.location, ignoreCase = true) ||
                    (previous.tags + previous.amenities).any { it.lowercase() in words }) }) result += 10
        return result
    }
}
