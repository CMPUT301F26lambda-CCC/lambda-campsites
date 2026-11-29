/*
 * AI use: Gemini 3.8 Flash (Google DeepMind) helped write this file in November 2026.
 * It helped with the interactive stylized map canvas, draggable pin gesture handling,
 * search suggestions dropdown, string resources and KDoc. Raghav Sethi reviewed,
 * tested, and committed it.
 *
 * The status bar icon styling was added in November 2026 with GLM 5.3 Flash
 * (Z.ai), through OpenCode, at Raghav Sethi's request.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
 * Addanki move the map's TalkBack labels into strings.xml (#74), on November
 * 28, 2026. Sashreek Addanki reviewed it.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, also helped
 * Sashreek Addanki replace the drawn map with a real Google map: tapping it
 * moves the pin, searching looks up addresses, and picking a result moves
 * the map there (US 02.01.02), and wait for the map to load before moving
 * it, on November 29, 2026. Sashreek Addanki reviewed it.
 */
package com.lambda.campsite.view.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberUpdatedMarkerState
import com.lambda.campsite.R
import com.lambda.campsite.controller.MapLocationController
import com.lambda.campsite.view.theme.StatusBarIconStyle
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** How far in the picker starts and zooms to a picked place: a town and the roads around it. */
private const val PICKER_ZOOM = 10f

/**
 * Map location picker screen (US 02.01.02).
 *
 * Shows a Google map with the campsite's pin. The owner taps the map to move
 * the pin there, or searches for an address, town or park and picks a
 * result, which moves the map and the pin to it.
 *
 * @param controller the [MapLocationController] managing coordinates and search.
 * @param onClose invoked when closing or cancelling the picker.
 * @param onLocationConfirmed invoked with (latitude, longitude, locationName) when chosen.
 * @param modifier optional layout modifier.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapLocationScreen(
    controller: MapLocationController,
    onClose: () -> Unit,
    onLocationConfirmed: (latitude: Double, longitude: Double, name: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by controller.state.collectAsStateWithLifecycle()
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(LatLng(state.latitude, state.longitude), PICKER_ZOOM)
    }
    // The camera can only move once Google Maps has started.
    var mapLoaded by remember { mutableStateOf(false) }
    // Picking a search result moves the map to it. Tapping doesn't, since the
    // owner is already looking at that spot.
    LaunchedEffect(state.cameraMoves, mapLoaded) {
        if (mapLoaded && state.cameraMoves > 0) {
            cameraPositionState.animate(
                CameraUpdateFactory.newLatLngZoom(LatLng(state.latitude, state.longitude), PICKER_ZOOM))
        }
    }

    // The dark green app bar runs under the clock, so the clock draws white.
    StatusBarIconStyle(darkIcons = false)

    Scaffold(
        modifier = modifier,
        containerColor = CampGreenLight,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(R.string.set_map_location_title),
                        modifier = Modifier.semantics { heading() },
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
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
        Box(
            Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            GoogleMap(
                modifier = Modifier.fillMaxSize(),
                cameraPositionState = cameraPositionState,
                contentDescription = stringResource(R.string.map_picker_description),
                uiSettings = MapUiSettings(mapToolbarEnabled = false, zoomControlsEnabled = false,
                    myLocationButtonEnabled = false),
                // Keeps the Google logo and the pin clear of the search bar and
                // the bottom card.
                contentPadding = PaddingValues(top = 88.dp, bottom = 200.dp),
                onMapClick = { point -> controller.onMapTapped(point.latitude, point.longitude) },
                onMapLoaded = { mapLoaded = true },
            ) {
                Marker(
                    state = rememberUpdatedMarkerState(position = LatLng(state.latitude, state.longitude)),
                    title = state.pinLocationName,
                    contentDescription = stringResource(R.string.map_location_pin),
                )
            }

            // Top Search Bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .align(Alignment.TopCenter),
            ) {
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = controller::onQueryChange,
                    placeholder = { Text(stringResource(R.string.search_location_placeholder)) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        Row {
                            if (state.searchQuery.isNotEmpty()) {
                                IconButton(onClick = { controller.onQueryChange("") }) {
                                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.entrant_campsite_clear_search))
                                }
                            }
                            IconButton(onClick = controller::onSearch, enabled = state.searchQuery.isNotBlank()) {
                                Icon(Icons.Default.Search, contentDescription = stringResource(R.string.map_search_button))
                            }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { controller.onSearch() }),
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
                    state.isSearching -> SearchNote(stringResource(R.string.map_searching), showProgress = true)
                    state.noResults -> SearchNote(stringResource(R.string.map_no_results))
                    // Search suggestions dropdown
                    state.suggestions.isNotEmpty() && state.searchQuery.isNotEmpty() -> Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                    ) {
                        LazyColumn(modifier = Modifier.heightIn(max = 240.dp)) {
                            items(state.suggestions) { place ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clickable { controller.onPlaceSelected(place) }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Default.LocationOn, contentDescription = null, tint = CampGreenDark, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Text(place.name, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Confirmation Card
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .align(Alignment.BottomCenter),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = CampGreenField),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                ) {
                    Text(
                        text = stringResource(R.string.pin_location_heading),
                        style = MaterialTheme.typography.labelSmall,
                        color = CampGreenDark,
                        modifier = Modifier.semantics { heading() },
                    )
                    Spacer(Modifier.height(4.dp))
                    // Read out when the pin moves, so TalkBack users hear where it is.
                    Text(
                        text = state.pinLocationName,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.drag_map_hint),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = {
                            onLocationConfirmed(state.latitude, state.longitude, state.pinLocationName)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CampGreenDark),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.use_this_location_button))
                    }
                }
            }
        }
    }
}

/** A line under the search bar while searching, or when nothing was found. */
@Composable
private fun SearchNote(text: String, showProgress: Boolean = false) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (showProgress) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = CampGreenDark)
            Text(text, style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
    }
}
