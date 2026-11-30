/*
 * Purpose: the entrant's nearby map (WOW factor: map view). It shows the
 * published campsites within a chosen radius of the phone's location, or of
 * a town the entrant searches for, as pins on a Google map and as a list,
 * nearest first. Tapping a pin or a row opens that campsite.
 *
 * Outstanding issues: None known.
 *
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code, helped
 * Sashreek Addanki write this file on November 29, 2026, following
 * MapLocationScreen. It helped with the Maps Compose code, the location
 * permission request, the TalkBack semantics and KDoc. Sashreek Addanki
 * reviewed it. On November 30, 2026 it helped add each campsite's photo to
 * the selected card and the list.
 */
package com.lambda.campsite.view.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.Circle
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberUpdatedMarkerState
import com.lambda.campsite.R
import com.lambda.campsite.controller.NearbyMapController
import com.lambda.campsite.controller.NearbyMapUiState
import com.lambda.campsite.model.NearbyCampsite
import com.lambda.campsite.model.NearbyCampsites
import com.lambda.campsite.model.PlaceLocation
import com.lambda.campsite.view.components.CampsiteThumbnail
import com.lambda.campsite.view.theme.StatusBarIconStyle
import java.util.Locale
import kotlin.math.log2
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.PaddingValues

/** Where the map starts before it knows the centre: Alberta, where the campsites are. */
private val ALBERTA = LatLng(53.5, -114.5)

private val LOCATION_PERMISSIONS = arrayOf(
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION,
)

/**
 * The nearby map, with the location permission request (WOW factor: map view).
 *
 * It asks for the location permission when it opens, unless the app already
 * has it. If the entrant says no, they search for a town instead.
 *
 * @param controller the nearby map's state.
 * @param onBack returns to Home.
 * @param onCampsiteClick opens the campsite with this ID.
 */
@Composable
fun NearbyMapScreen(controller: NearbyMapController, onBack: () -> Unit, onCampsiteClick: (String) -> Unit) {
    val state by controller.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val askForLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        results -> controller.onLocationPermissionResult(results.values.any { it })
    }
    // Only when the screen first opens. Coming back to it keeps its place.
    LaunchedEffect(Unit) {
        if (state.center == null && !state.isLocating) {
            if (hasLocationPermission(context)) controller.onUseMyLocation()
            else askForLocation.launch(LOCATION_PERMISSIONS)
        }
    }
    NearbyMapContent(
        state = state,
        onBack = onBack,
        onUseMyLocation = {
            if (hasLocationPermission(context)) controller.onUseMyLocation()
            else askForLocation.launch(LOCATION_PERMISSIONS)
        },
        onRadiusSelected = controller::onRadiusSelected,
        onQueryChange = controller::onQueryChange,
        onSearch = controller::onSearch,
        onPlaceSelected = controller::onPlaceSelected,
        onCampsiteSelected = controller::onCampsiteSelected,
        onCampsiteClick = onCampsiteClick,
        onRetry = controller::onRetry,
    )
}

private fun hasLocationPermission(context: Context): Boolean = LOCATION_PERMISSIONS.any {
    ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
}

/**
 * The nearby map's content, without the permission request, so UI tests can
 * draw it from a state.
 *
 * TalkBack users get everything from the list under the map, since a map
 * can't be explored by touch: each row names the campsite, its distance and
 * its location, and opens it.
 *
 * @param state what to show.
 * @param onBack returns to Home.
 * @param onUseMyLocation centres the map on the phone's location.
 * @param onRadiusSelected changes the radius.
 * @param onQueryChange updates the place search box.
 * @param onSearch looks the typed place up.
 * @param onPlaceSelected centres the map on a found place.
 * @param onCampsiteSelected shows or hides the card for a tapped pin.
 * @param onCampsiteClick opens the campsite with this ID.
 * @param onRetry loads the campsites again after a failure.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NearbyMapContent(
    state: NearbyMapUiState,
    onBack: () -> Unit,
    onUseMyLocation: () -> Unit,
    onRadiusSelected: (Int) -> Unit,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onPlaceSelected: (PlaceLocation) -> Unit,
    onCampsiteSelected: (String?) -> Unit,
    onCampsiteClick: (String) -> Unit,
    onRetry: () -> Unit,
) {
    StatusBarIconStyle(darkIcons = false)
    Scaffold(
        containerColor = CampGreenLight,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.nearby_title), Modifier.semantics { heading() }) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = CampGreenDark,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                ),
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            PlaceSearch(state, onQueryChange, onSearch, onPlaceSelected, onUseMyLocation)
            RadiusChips(state.radiusKm, onRadiusSelected)
            Box(Modifier.fillMaxWidth().height(280.dp)) {
                NearbyGoogleMap(state, onCampsiteSelected)
                state.selected?.let { selected ->
                    SelectedCampsiteCard(selected, state.photoUrl(selected.campsite), onCampsiteClick,
                        Modifier.align(Alignment.BottomCenter))
                }
            }
            NearbyList(state, onCampsiteClick, onUseMyLocation, onRetry, Modifier.weight(1f))
        }
    }
}

@Composable
private fun PlaceSearch(
    state: NearbyMapUiState,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onPlaceSelected: (PlaceLocation) -> Unit,
    onUseMyLocation: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = onQueryChange,
            placeholder = { Text(stringResource(R.string.nearby_search_placeholder)) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                Row {
                    if (state.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.entrant_campsite_clear_search))
                        }
                    }
                    IconButton(onClick = onUseMyLocation) {
                        Icon(Icons.Default.MyLocation, contentDescription = stringResource(R.string.nearby_use_my_location),
                            tint = CampGreenDark)
                    }
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            shape = RoundedCornerShape(24.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Color.White,
                unfocusedContainerColor = Color.White,
                focusedBorderColor = CampGreenDark,
                unfocusedBorderColor = Color.Transparent,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        when {
            state.isSearching -> Text(stringResource(R.string.map_searching), Modifier.padding(top = 6.dp)
                .semantics { liveRegion = LiveRegionMode.Polite })
            state.noResults -> Text(stringResource(R.string.map_no_results), Modifier.padding(top = 6.dp)
                .semantics { liveRegion = LiveRegionMode.Polite })
            state.suggestions.isNotEmpty() -> Card(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
            ) {
                state.suggestions.forEach { place ->
                    Text(place.name, style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { onPlaceSelected(place) }
                            .padding(horizontal = 16.dp, vertical = 12.dp))
                }
            }
        }
    }
}

/** The radius choices, as chips that say which one is selected. */
@Composable
private fun RadiusChips(selectedKm: Int, onRadiusSelected: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.nearby_radius_label), style = MaterialTheme.typography.labelLarge)
        NearbyCampsites.RADII_KM.forEach { km ->
            FilterChip(
                selected = km == selectedKm,
                onClick = { onRadiusSelected(km) },
                label = { Text(stringResource(R.string.nearby_radius_km, km)) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = CampGreenDark,
                    selectedLabelColor = Color.White,
                ),
            )
        }
    }
}

@Composable
private fun NearbyGoogleMap(state: NearbyMapUiState, onCampsiteSelected: (String?) -> Unit) {
    val cameraPositionState = rememberCameraPositionState {
        val center = state.center
        position = if (center != null) CameraPosition.fromLatLngZoom(LatLng(center.latitude, center.longitude), zoomFor(state.radiusKm))
        else CameraPosition.fromLatLngZoom(ALBERTA, 5f)
    }
    // The camera can only move once Google Maps has started.
    var mapLoaded by remember { mutableStateOf(false) }
    // Shows the whole radius whenever the centre or the radius changes.
    LaunchedEffect(state.cameraMoves, mapLoaded) {
        if (!mapLoaded) return@LaunchedEffect
        val center = state.center ?: return@LaunchedEffect
        cameraPositionState.animate(CameraUpdateFactory.newLatLngZoom(
            LatLng(center.latitude, center.longitude), zoomFor(state.radiusKm)))
    }
    val youLabel = stringResource(R.string.nearby_you_are_here)
    GoogleMap(
        modifier = Modifier.fillMaxSize(),
        cameraPositionState = cameraPositionState,
        contentDescription = stringResource(R.string.nearby_map_description),
        uiSettings = MapUiSettings(mapToolbarEnabled = false, zoomControlsEnabled = false, myLocationButtonEnabled = false),
        // Keeps the Google logo clear of a tapped pin's card.
        contentPadding = PaddingValues(bottom = if (state.selected != null) 96.dp else 0.dp),
        onMapClick = { onCampsiteSelected(null) },
        onMapLoaded = { mapLoaded = true },
    ) {
        state.center?.let { center ->
            val point = LatLng(center.latitude, center.longitude)
            Circle(center = point, radius = state.radiusKm * 1000.0, fillColor = CampGreenDark.copy(alpha = 0.12f),
                strokeColor = CampGreenDark, strokeWidth = 4f)
            Marker(
                state = rememberUpdatedMarkerState(position = point),
                title = if (state.centerIsDevice) youLabel else center.name,
                icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE),
            )
        }
        state.results.forEach { nearby ->
            val campsite = nearby.campsite
            val latitude = campsite.latitude ?: return@forEach
            val longitude = campsite.longitude ?: return@forEach
            Marker(
                state = rememberUpdatedMarkerState(position = LatLng(latitude, longitude)),
                title = campsite.name,
                onClick = {
                    onCampsiteSelected(campsite.id)
                    true
                },
            )
        }
    }
}

/** A zoom that fits the radius on the map, worked out for its 280dp height. */
private fun zoomFor(radiusKm: Int): Float = (log2(13000.0 / radiusKm) - 0.3).toFloat()

@Composable
private fun SelectedCampsiteCard(selected: NearbyCampsite, photoUrl: String?, onCampsiteClick: (String) -> Unit,
    modifier: Modifier) {
    Card(
        modifier = modifier.fillMaxWidth().padding(12.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CampsiteThumbnail(photoUrl)
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                Text(selected.campsite.name, style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.nearby_distance_and_place, distanceLabel(selected.distanceKm),
                    selected.campsite.location), style = MaterialTheme.typography.bodySmall)
            }
            Button(onClick = { onCampsiteClick(selected.campsite.id) },
                colors = ButtonDefaults.buttonColors(containerColor = CampGreenDark)) {
                Text(stringResource(R.string.nearby_view_details))
            }
        }
    }
}

@Composable
private fun NearbyList(
    state: NearbyMapUiState,
    onCampsiteClick: (String) -> Unit,
    onUseMyLocation: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier,
) {
    LazyColumn(modifier.fillMaxWidth()) {
        item {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val summary = when {
                    state.loadFailed -> stringResource(R.string.nearby_load_failed)
                    state.isLocating -> stringResource(R.string.nearby_locating)
                    state.center == null && state.locationUnavailable -> stringResource(R.string.nearby_location_unavailable)
                    state.center == null || state.isLoading -> stringResource(R.string.nearby_locating)
                    state.results.isEmpty() -> stringResource(R.string.nearby_none, state.radiusKm)
                    state.centerIsDevice -> pluralStringResource(R.plurals.nearby_count_here, state.results.size,
                        state.results.size, state.radiusKm)
                    else -> pluralStringResource(R.plurals.nearby_count_place, state.results.size,
                        state.results.size, state.radiusKm, state.center?.name.orEmpty())
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (state.isLocating) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = CampGreenDark)
                    Text(summary, style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite })
                }
                if (state.loadFailed) OutlinedButton(onClick = onRetry) { Text(stringResource(R.string.retry_button)) }
                else if (state.locationUnavailable && state.center == null) OutlinedButton(onClick = onUseMyLocation) {
                    Text(stringResource(R.string.nearby_use_my_location))
                }
            }
        }
        items(state.results, key = { it.campsite.id }) { nearby ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { onCampsiteClick(nearby.campsite.id) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CampsiteThumbnail(state.photoUrl(nearby.campsite), size = 48.dp)
                Column(Modifier.weight(1f)) {
                    Text(nearby.campsite.name, style = MaterialTheme.typography.bodyLarge)
                    Text(stringResource(R.string.nearby_distance_and_place, distanceLabel(nearby.distanceKm),
                        nearby.campsite.location), style = MaterialTheme.typography.bodySmall)
                }
            }
            HorizontalDivider()
        }
    }
}

/** "800 m" under a kilometre, else "12.3 km". */
private fun distanceLabel(distanceKm: Double): String =
    if (distanceKm < 1) String.format(Locale.getDefault(), "%d m", (distanceKm * 1000).toInt())
    else String.format(Locale.getDefault(), "%.1f km", distanceKm)
