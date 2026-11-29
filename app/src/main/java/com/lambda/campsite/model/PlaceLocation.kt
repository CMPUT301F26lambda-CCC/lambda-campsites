/*
 * Purpose: a named point on the map, for the campsite location picker
 * (US 02.01.02): a search result, a preset park, or the place the owner
 * tapped.
 *
 * Outstanding issues: None known.
 *
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code, helped
 * Sashreek Addanki move PlaceLocation here from MapLocationController, so
 * the model layer's place search can return it, and add coordinatesLabel,
 * on November 29, 2026. Sashreek Addanki reviewed it. PlaceLocation itself
 * was written by Raghav Sethi with Gemini 3.8 Flash (Google DeepMind) in
 * November 2026.
 */
package com.lambda.campsite.model

import java.util.Locale
import kotlin.math.abs

/**
 * A named point on the map.
 *
 * @property name a readable name, like a park, an address or a town.
 * @property latitude its latitude, in degrees.
 * @property longitude its longitude, in degrees.
 */
data class PlaceLocation(
    val name: String,
    val latitude: Double,
    val longitude: Double,
) {
    companion object {
        /**
         * The point written as coordinates, like "51.4968° N, 115.9281° W",
         * for a point with no better name.
         */
        fun coordinatesLabel(latitude: Double, longitude: Double): String =
            String.format(Locale.US, "%.4f° %s, %.4f° %s",
                abs(latitude), if (latitude >= 0) "N" else "S",
                abs(longitude), if (longitude >= 0) "E" else "W")
    }
}
