/*
 * Purpose: a small Google map with a pin at a campsite's saved location, for
 * the owner's and the entrant's campsite details and the campsite form
 * (US 02.01.02, 02.01.04, 01.01.05).
 *
 * Outstanding issues:
 * - Without MAPS_API_KEY in local.properties, like on CI, the map draws grey
 *   with only the pin.
 *
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code, helped
 * Sashreek Addanki write this file on November 29, 2026. It helped with the
 * Maps Compose code, lite mode and the TalkBack description. Sashreek
 * Addanki reviewed it.
 */
package com.lambda.campsite.view.components

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import com.google.android.gms.maps.GoogleMapOptions
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberUpdatedMarkerState
import com.lambda.campsite.R
import com.lambda.campsite.model.PlaceLocation

/** How far in the small maps show, close enough to see the roads around a campsite. */
private const val PREVIEW_ZOOM = 11f

/**
 * A still Google map centred on [latitude], [longitude], with a pin there.
 *
 * It uses lite mode, which draws the map as an image: cheap inside a
 * scrolling screen, and it ignores gestures, so scrolling the page never
 * pans the map. TalkBack reads it as one image naming the place and its
 * coordinates.
 *
 * @param latitude the campsite's latitude.
 * @param longitude the campsite's longitude.
 * @param placeName what the pin is, like the campsite's name.
 * @param modifier the map's size and shape.
 */
@Composable
fun CampsiteMap(latitude: Double, longitude: Double, placeName: String, modifier: Modifier = Modifier) {
    val point = LatLng(latitude, longitude)
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(point, PREVIEW_ZOOM)
    }
    // The campsite's location can change while it's shown, like after the
    // owner picks a new one.
    LaunchedEffect(latitude, longitude) {
        cameraPositionState.position = CameraPosition.fromLatLngZoom(point, PREVIEW_ZOOM)
    }
    val description = stringResource(R.string.campsite_map_description, placeName,
        PlaceLocation.coordinatesLabel(latitude, longitude))
    // The map is an Android view, whose description Compose can't see, so a
    // Compose node around it carries the description as one image.
    Box(modifier.semantics { contentDescription = description; role = Role.Image }) {
        GoogleMap(
            modifier = Modifier.matchParentSize(),
            cameraPositionState = cameraPositionState,
            contentDescription = description,
            googleMapOptionsFactory = { GoogleMapOptions().liteMode(true) },
            uiSettings = MapUiSettings(
                compassEnabled = false,
                mapToolbarEnabled = false,
                myLocationButtonEnabled = false,
                rotationGesturesEnabled = false,
                scrollGesturesEnabled = false,
                tiltGesturesEnabled = false,
                zoomControlsEnabled = false,
                zoomGesturesEnabled = false,
            ),
            // In lite mode a tap opens the Google Maps app unless the map
            // handles it, which would leave our app mid-screen.
            onMapClick = {},
        ) {
            Marker(state = rememberUpdatedMarkerState(position = point), title = placeName)
        }
    }
}
