/*
 * AI use: Gemini 3.8 Flash (Google DeepMind) helped write this file in November 2026.
 * It helped with the map pin coordinate state, location search with preset parks,
 * drag-to-move offset updates, syntax and KDoc. Raghav Sethi reviewed, tested,
 * and committed it.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
 * Addanki switch the picker to a real map: address and place search through
 * PlaceSearchRepository, tapping the map to move the pin, and naming the
 * tapped point, on November 29, 2026. Sashreek Addanki reviewed it.
 */

 /**
 * Purpose: Manages the campsite location selected through search or the map pin.
 * Feature owner: Raghav Sethi
 * Outstanding issues: None
 */

package com.lambda.campsite.controller

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.lambda.campsite.LambdaApplication
import com.lambda.campsite.model.PlaceLocation
import com.lambda.campsite.model.repository.PlaceSearchRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * State for the map location picker screen (US 02.01.02).
 *
 * @property searchQuery text typed into the location search bar.
 * @property latitude current latitude of the pinned location.
 * @property longitude current longitude of the pinned location.
 * @property pinLocationName human-readable label for the pin: the place
 *   picked, the tapped point's address, or its coordinates.
 * @property suggestions places matching [searchQuery]: the preset parks
 *   while typing, plus the address search's results once it runs.
 * @property isSearching `true` while the address search runs.
 * @property noResults `true` when the last search found nothing.
 * @property cameraMoves goes up each time a picked place should move the map
 *   to it. Tapping the map doesn't move it, since the owner is already there.
 */
data class MapLocationUiState(
    val searchQuery: String = "",
    val latitude: Double = 53.6000,
    val longitude: Double = -112.8667,
    val pinLocationName: String = "Elk Island National Park, AB",
    val suggestions: List<PlaceLocation> = emptyList(),
    val isSearching: Boolean = false,
    val noResults: Boolean = false,
    val cameraMoves: Int = 0,
)

/**
 * Controller for setting campsite map coordinates (US 02.01.02).
 *
 * The owner searches for an address, town or park, or taps a point on the
 * map, and the picker saves that point's latitude and longitude.
 *
 * @param initialLat the campsite's saved latitude, if it has one.
 * @param initialLng the campsite's saved longitude, if it has one.
 * @param initialName the saved location's name, if it has one.
 * @param places looks up addresses and names tapped points, or `null` to
 *   offer only the preset parks.
 */
class MapLocationController(
    initialLat: Double? = null,
    initialLng: Double? = null,
    initialName: String? = null,
    private val places: PlaceSearchRepository? = null,
) : ViewModel() {

    // Quick picks that work offline too, shown before anything is typed.
    private val defaultPlaces = listOf(
        PlaceLocation("Elk Island National Park, AB", 53.6000, -112.8667),
        PlaceLocation("Jasper National Park, AB", 52.8734, -118.0814),
        PlaceLocation("Banff National Park, AB", 51.4968, -115.9281),
        PlaceLocation("Hinton – Grande Cache, AB", 53.4116, -117.5739),
        PlaceLocation("Canmore, AB", 51.0890, -115.3597),
        PlaceLocation("Peter Lougheed Provincial Park, AB", 50.6860, -115.1430),
        PlaceLocation("Waterton Lakes National Park, AB", 49.0520, -113.9100),
    )

    private val _state = MutableStateFlow(
        MapLocationUiState(
            latitude = initialLat ?: 53.6000,
            longitude = initialLng ?: -112.8667,
            pinLocationName = initialName
                ?: if (initialLat != null && initialLng != null) PlaceLocation.coordinatesLabel(initialLat, initialLng)
                else "Elk Island National Park, AB",
            suggestions = defaultPlaces,
        )
    )

    /** The current UI state of the map location screen. */
    val state: StateFlow<MapLocationUiState> = _state.asStateFlow()

    private var search: Job? = null
    private var naming: Job? = null

    /** Updates the search text and filters the preset parks while typing. */
    fun onQueryChange(query: String) {
        search?.cancel()
        _state.update {
            it.copy(searchQuery = query, suggestions = presetsMatching(query), isSearching = false, noResults = false)
        }
    }

    /**
     * Looks the typed text up as an address, town or park (US 02.01.02).
     * Its results come first, then any preset parks that match.
     */
    fun onSearch() {
        val repository = places ?: return
        val query = _state.value.searchQuery.trim()
        if (query.isEmpty()) return
        search?.cancel()
        _state.update { it.copy(isSearching = true, noResults = false) }
        search = viewModelScope.launch {
            val found = try {
                repository.search(query)
            } catch (failure: CancellationException) {
                throw failure
            } catch (_: Exception) {
                emptyList()
            }
            _state.update { current ->
                // The owner may have typed something else since.
                if (current.searchQuery.trim() != query) current
                else {
                    val all = (found + presetsMatching(query)).distinctBy { it.name }
                    current.copy(isSearching = false, suggestions = all, noResults = all.isEmpty())
                }
            }
        }
    }

    /** Pins a place from the search results and moves the map to it. */
    fun onPlaceSelected(place: PlaceLocation) {
        search?.cancel()
        naming?.cancel()
        _state.update {
            it.copy(
                searchQuery = place.name,
                latitude = place.latitude,
                longitude = place.longitude,
                pinLocationName = place.name,
                suggestions = emptyList(),
                isSearching = false,
                noResults = false,
                cameraMoves = it.cameraMoves + 1,
            )
        }
    }

    /**
     * Moves the pin to the point the owner tapped. It's named by its
     * coordinates straight away, then by its address once one is found.
     */
    fun onMapTapped(latitude: Double, longitude: Double) {
        naming?.cancel()
        _state.update {
            it.copy(
                latitude = latitude,
                longitude = longitude,
                pinLocationName = PlaceLocation.coordinatesLabel(latitude, longitude),
                suggestions = emptyList(),
            )
        }
        val repository = places ?: return
        naming = viewModelScope.launch {
            val name = try {
                repository.nameFor(latitude, longitude)
            } catch (failure: CancellationException) {
                throw failure
            } catch (_: Exception) {
                null
            }
            if (name != null) {
                _state.update {
                    if (it.latitude == latitude && it.longitude == longitude) it.copy(pinLocationName = name) else it
                }
            }
        }
    }

    private fun presetsMatching(query: String): List<PlaceLocation> =
        if (query.isBlank()) defaultPlaces else defaultPlaces.filter { it.name.contains(query.trim(), ignoreCase = true) }

    companion object {
        /** Creates a [MapLocationController] with optional initial coordinates and the app's place search. */
        fun createFactory(lat: Double? = null, lng: Double? = null, name: String? = null): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    val application = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                        as LambdaApplication
                    MapLocationController(lat, lng, name, application.container.placeSearchRepository)
                }
            }
    }
}
