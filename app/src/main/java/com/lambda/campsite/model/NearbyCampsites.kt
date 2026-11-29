/*
 * Purpose: finds the published campsites within a chosen radius of a point,
 * nearest first, for the nearby map (WOW factor: map view). It's plain model
 * logic with no state, like CampsiteSearch and MatchScore, so it's unit
 * tested without Android.
 *
 * Outstanding issues: Distances are straight lines, not driving distances.
 *
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code, helped
 * Sashreek Addanki write this file on November 29, 2026. It helped with the
 * haversine distance, the Kotlin code and KDoc. Sashreek Addanki reviewed it.
 */
package com.lambda.campsite.model

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A campsite and how far it is from the map's centre.
 *
 * @property campsite the campsite.
 * @property distanceKm its straight-line distance from the centre, in kilometres.
 */
data class NearbyCampsite(val campsite: Campsite, val distanceKm: Double)

/** Finds campsites near a point (WOW factor: map view). */
object NearbyCampsites {

    /** The radii the entrant can pick, in kilometres. */
    val RADII_KM = listOf(10, 25, 50, 100)

    /** The radius the map starts with, in kilometres. */
    const val DEFAULT_RADIUS_KM = 50

    private const val EARTH_RADIUS_KM = 6371.0

    /**
     * The published campsites with a map pin within [radiusKm] of [center],
     * nearest first. Campsites the same distance away keep their order.
     */
    fun within(campsites: List<Campsite>, center: PlaceLocation, radiusKm: Int): List<NearbyCampsite> =
        campsites.mapNotNull { campsite ->
            val latitude = campsite.latitude
            val longitude = campsite.longitude
            if (!campsite.published || latitude == null || longitude == null) return@mapNotNull null
            val distance = distanceKm(center.latitude, center.longitude, latitude, longitude)
            if (distance <= radiusKm) NearbyCampsite(campsite, distance) else null
        }.sortedBy { it.distanceKm }

    /** The straight-line distance between two points on the Earth, in kilometres (the haversine formula). */
    fun distanceKm(latitude1: Double, longitude1: Double, latitude2: Double, longitude2: Double): Double {
        val dLatitude = Math.toRadians(latitude2 - latitude1)
        val dLongitude = Math.toRadians(longitude2 - longitude1)
        val a = sin(dLatitude / 2).pow(2) +
            cos(Math.toRadians(latitude1)) * cos(Math.toRadians(latitude2)) * sin(dLongitude / 2).pow(2)
        return 2 * EARTH_RADIUS_KM * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }
}
