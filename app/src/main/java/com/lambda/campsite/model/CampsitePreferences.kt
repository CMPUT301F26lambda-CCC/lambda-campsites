/*
 * Purpose: the entrant's saved choices for featured campsites (Flow 29).
 * Outstanding issues: None known.
 */
package com.lambda.campsite.model

/**
 * Optional choices for the featured carousel. Empty choices show popular campsites.
 * @property locations preferred place names, matched against a campsite's location.
 * @property typicalGuests usual party size, or null when the entrant has no preference.
 * @property minPrice lowest preferred nightly price in dollars, or null.
 * @property maxPrice highest preferred nightly price in dollars, or null.
 * @property amenities preferred campsite amenities or tags.
 */
data class CampsitePreferences(
    val locations: List<String> = emptyList(),
    val typicalGuests: Int? = null,
    val minPrice: Double? = null,
    val maxPrice: Double? = null,
    val amenities: List<String> = emptyList(),
) {
    /** Whether no preference has been set or all choices were cleared. */
    fun isEmpty(): Boolean = locations.isEmpty() && typicalGuests == null && minPrice == null &&
        maxPrice == null && amenities.isEmpty()

    /** Checks the same limits that the profile write rules accept. */
    fun isValid(): Boolean = locations.size <= 5 && amenities.size <= 10 &&
        locations.all { it.isNotBlank() && it.length <= 60 } &&
        amenities.all { it.isNotBlank() && it.length <= 40 } &&
        (typicalGuests == null || typicalGuests in 1..50) &&
        (minPrice == null || (minPrice.isFinite() && minPrice in 0.0..10_000.0)) &&
        (maxPrice == null || (maxPrice.isFinite() && maxPrice in 0.0..10_000.0)) &&
        (minPrice == null || maxPrice == null || minPrice <= maxPrice)
}
