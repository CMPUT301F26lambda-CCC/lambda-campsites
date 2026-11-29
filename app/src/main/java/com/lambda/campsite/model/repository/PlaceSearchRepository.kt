/*
 * Purpose: finds places by name or address, and names a point on the map,
 * for the campsite location picker (US 02.01.02). It uses Android's
 * Geocoder, which is free, instead of the paid Places API.
 *
 * Outstanding issues:
 * - Geocoder needs a network connection and Google Play services. Without
 *   them, search finds nothing and a tapped point keeps its coordinates as
 *   its name.
 *
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code, helped
 * Sashreek Addanki write this file on November 29, 2026. It helped with the
 * Kotlin code, the Geocoder calls for old and new Android versions, and
 * KDoc. Sashreek Addanki reviewed it.
 */
package com.lambda.campsite.model.repository

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import com.lambda.campsite.model.PlaceLocation
import java.util.Locale
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/**
 * Looks places up for the map location picker. Controllers depend on this
 * interface, so their tests can use a fake instead of the network.
 */
interface PlaceSearchRepository {

    /**
     * Up to [limit] places matching [query], an address, town or park, best
     * match first. Empty if nothing matches or the lookup fails.
     */
    suspend fun search(query: String, limit: Int = 5): List<PlaceLocation>

    /** A readable name for the point, like an address or town, or `null` if none is found. */
    suspend fun nameFor(latitude: Double, longitude: Double): String?
}

/**
 * The [PlaceSearchRepository] the app uses, backed by Android's [Geocoder].
 *
 * @param context any context; the application's is enough.
 */
class GeocoderPlaceSearchRepository(private val context: Context) : PlaceSearchRepository {

    override suspend fun search(query: String, limit: Int): List<PlaceLocation> {
        if (query.isBlank() || !Geocoder.isPresent()) return emptyList()
        return lookUp(
            newer = { geocoder, listener -> geocoder.getFromLocationName(query, limit, listener) },
            older = { geocoder -> @Suppress("DEPRECATION") geocoder.getFromLocationName(query, limit) },
        ).map { PlaceLocation(it.label(), it.latitude, it.longitude) }
    }

    override suspend fun nameFor(latitude: Double, longitude: Double): String? {
        if (!Geocoder.isPresent()) return null
        return lookUp(
            newer = { geocoder, listener -> geocoder.getFromLocation(latitude, longitude, 1, listener) },
            older = { geocoder -> @Suppress("DEPRECATION") geocoder.getFromLocation(latitude, longitude, 1) },
        ).firstOrNull()?.label()
    }

    // Android 13 added a Geocoder API with a listener. Older versions only
    // have the blocking one, so it runs off the main thread. Either way a
    // failure gives an empty list, since search and naming are only helpers.
    private suspend fun lookUp(
        newer: (Geocoder, Geocoder.GeocodeListener) -> Unit,
        older: (Geocoder) -> List<Address>?,
    ): List<Address> {
        val geocoder = Geocoder(context, Locale.getDefault())
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            suspendCancellableCoroutine { continuation ->
                newer(geocoder, object : Geocoder.GeocodeListener {
                    override fun onGeocode(addresses: MutableList<Address>) {
                        if (continuation.isActive) continuation.resume(addresses)
                    }

                    override fun onError(errorMessage: String?) {
                        if (continuation.isActive) continuation.resume(emptyList())
                    }
                })
            }
        } else {
            withContext(Dispatchers.IO) { runCatching { older(geocoder) }.getOrNull().orEmpty() }
        }
    }

    // The full address line when Geocoder has one, else the place's own name
    // with its town and province.
    private fun Address.label(): String =
        getAddressLine(0)?.takeIf { it.isNotBlank() }
            ?: listOfNotNull(featureName, locality, adminArea).distinct().joinToString(", ")
                .ifBlank { PlaceLocation.coordinatesLabel(latitude, longitude) }
}
