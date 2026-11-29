/*
 * Purpose: finds where the phone is, for the nearby map (WOW factor: map
 * view). It's the model layer's only link to the phone's location.
 *
 * Outstanding issues:
 * - The emulator reports Mountain View, California, unless its location is
 *   set, for example with `adb emu geo fix -113.49 53.54` for Edmonton.
 *
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code, helped
 * Sashreek Addanki write this file on November 29, 2026. It helped with the
 * fused location calls, the permission check and KDoc. Sashreek Addanki
 * reviewed it.
 */
package com.lambda.campsite.model.repository

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.lambda.campsite.model.PlaceLocation
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/** Finds the phone's location. Controllers depend on this interface, so tests can use a fake. */
fun interface DeviceLocationRepository {
    /**
     * Where the phone is now, with a blank name, or `null` if the location
     * permission isn't granted or the location can't be found in time.
     */
    suspend fun currentLocation(): PlaceLocation?
}

/**
 * The [DeviceLocationRepository] the app uses, through Google Play services'
 * fused location provider.
 *
 * @param context any context; the application's is enough.
 */
class FusedDeviceLocationRepository(private val context: Context) : DeviceLocationRepository {

    // The permission is checked first, which lint can't see through.
    @SuppressLint("MissingPermission")
    override suspend fun currentLocation(): PlaceLocation? {
        val granted = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            .any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
        if (!granted) return null
        val client = LocationServices.getFusedLocationProviderClient(context)
        // One fresh, accurate fix, or the last known one if it doesn't come in
        // time. High accuracy uses GPS, so a 10 km radius is about where the
        // phone really is, and it's a single fix, so it costs little battery.
        val location = withTimeoutOrNull(LOCATE_TIMEOUT_MS) {
            runCatching { client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null).await() }
                .getOrNull()
        } ?: runCatching { client.lastLocation.await() }.getOrNull()
        return location?.let { PlaceLocation("", it.latitude, it.longitude) }
    }

    private companion object {
        const val LOCATE_TIMEOUT_MS = 10_000L
    }
}
