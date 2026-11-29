/*
 * Purpose: lets an entrant set, edit, clear or skip featured campsite choices (Flow 29).
 * Outstanding issues: None known.
 */
package com.lambda.campsite.view.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lambda.campsite.R
import com.lambda.campsite.controller.ProfileController
import com.lambda.campsite.controller.ProfileError
import com.lambda.campsite.model.CampsitePreferences
import com.lambda.campsite.view.theme.StatusBarIconStyle
import com.lambda.campsite.view.theme.CampOnSurface
import com.lambda.campsite.view.theme.ForestGreen
import com.lambda.campsite.view.theme.Mint

/** Profile-linked form for the carousel choices. Skip returns without saving. */
@Composable
fun FeaturedPreferencesScreen(controller: ProfileController, onBack: () -> Unit) {
    val state by controller.state.collectAsStateWithLifecycle()
    val profile = state.profile
    val saved = profile?.campsitePreferences ?: CampsitePreferences()
    var locations by rememberSaveable(profile?.deviceId) { mutableStateOf(saved.locations.joinToString(", ")) }
    var guests by rememberSaveable(profile?.deviceId) { mutableStateOf(saved.typicalGuests?.toString().orEmpty()) }
    var minimum by rememberSaveable(profile?.deviceId) { mutableStateOf(saved.minPrice?.toString().orEmpty()) }
    var maximum by rememberSaveable(profile?.deviceId) { mutableStateOf(saved.maxPrice?.toString().orEmpty()) }
    var amenities by rememberSaveable(profile?.deviceId) { mutableStateOf(saved.amenities.joinToString(", ")) }
    var invalid by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { controller.onErrorShown() }

    fun choices(): CampsitePreferences? {
        val guestCount = guests.trim().takeIf { it.isNotEmpty() }?.toIntOrNull()
        val low = minimum.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()
        val high = maximum.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()
        if ((guests.isNotBlank() && guestCount == null) ||
            (minimum.isNotBlank() && low == null) || (maximum.isNotBlank() && high == null)) return null
        fun entries(text: String): List<String> = text.split(',').map { it.trim() }
            .filter { it.isNotEmpty() }.distinctBy { it.lowercase() }
        return CampsitePreferences(entries(locations), guestCount, low, high, entries(amenities))
            .takeIf { it.isValid() }
    }

    StatusBarIconStyle(darkIcons = false)
    Column(Modifier.fillMaxSize().background(ForestGreen)) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 4.dp, end = 24.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, enabled = !state.isSavingPreferences) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back), tint = Color.White)
            }
            Text(stringResource(R.string.featured_preferences_title), color = Color.White,
                style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
        }
        Column(Modifier.fillMaxSize().background(Mint, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.featured_preferences_intro), color = CampOnSurface,
                style = MaterialTheme.typography.bodyMedium)
            OutlinedTextField(value = locations, onValueChange = { locations = it; invalid = false },
                label = { Text(stringResource(R.string.featured_locations)) },
                supportingText = { Text(stringResource(R.string.featured_locations_hint)) },
                enabled = !state.isSavingPreferences, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = guests, onValueChange = { guests = it; invalid = false },
                label = { Text(stringResource(R.string.featured_guests)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                enabled = !state.isSavingPreferences, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(value = minimum, onValueChange = { minimum = it; invalid = false },
                    label = { Text(stringResource(R.string.featured_min_price)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    enabled = !state.isSavingPreferences, modifier = Modifier.weight(1f), singleLine = true)
                OutlinedTextField(value = maximum, onValueChange = { maximum = it; invalid = false },
                    label = { Text(stringResource(R.string.featured_max_price)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    enabled = !state.isSavingPreferences, modifier = Modifier.weight(1f), singleLine = true)
            }
            OutlinedTextField(value = amenities, onValueChange = { amenities = it; invalid = false },
                label = { Text(stringResource(R.string.featured_amenities)) },
                supportingText = { Text(stringResource(R.string.featured_amenities_hint)) },
                enabled = !state.isSavingPreferences, modifier = Modifier.fillMaxWidth())
            if (invalid) Text(stringResource(R.string.featured_invalid),
                color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            if (state.error == ProfileError.SAVE_FAILED) Text(stringResource(R.string.featured_save_failed),
                color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            Button(onClick = {
                val preferences = choices()
                if (preferences == null) invalid = true
                else controller.onSaveCampsitePreferences(preferences, onBack)
            }, enabled = profile != null && !state.isSavingPreferences, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                if (state.isSavingPreferences) CircularProgressIndicator(strokeWidth = 2.dp)
                else Text(stringResource(R.string.featured_save))
            }
            OutlinedButton(onClick = { controller.onSaveCampsitePreferences(CampsitePreferences(), onBack) },
                enabled = profile != null && !state.isSavingPreferences, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Text(stringResource(R.string.featured_clear))
            }
            TextButton(onClick = onBack, enabled = !state.isSavingPreferences,
                modifier = Modifier.fillMaxWidth().height(48.dp)) { Text(stringResource(R.string.featured_skip)) }
            Spacer(Modifier.height(8.dp))
        }
    }
}
