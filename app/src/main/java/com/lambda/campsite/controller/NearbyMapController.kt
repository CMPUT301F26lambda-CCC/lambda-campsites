/*
 * Purpose: the nearby map's state (WOW factor: map view). It centres on the
 * phone's location, or a town the entrant searches for, and lists the
 * published campsites within the chosen radius, nearest first.
 *
 * Outstanding issues: None known.
 *
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code, helped
 * Sashreek Addanki write this file on November 29, 2026, following
 * MapLocationController. It helped with the Kotlin code, the state and KDoc.
 * Sashreek Addanki reviewed it. On November 30, 2026 it helped add each
 * campsite's photo.
 */
package com.lambda.campsite.controller

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.lambda.campsite.LambdaApplication
import com.lambda.campsite.model.Campsite
import com.lambda.campsite.model.NearbyCampsite
import com.lambda.campsite.model.NearbyCampsites
import com.lambda.campsite.model.PlaceLocation
import com.lambda.campsite.model.repository.CampsiteRepository
import com.lambda.campsite.model.repository.DeviceLocationRepository
import com.lambda.campsite.model.repository.ImageRepository
import com.lambda.campsite.model.repository.PlaceSearchRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * What the nearby map shows.
 *
 * @property center the point the radius is measured from, or `null` until
 *   the phone's location or a searched place is known.
 * @property centerIsDevice `true` when [center] is the phone's location.
 * @property radiusKm the chosen radius, one of [NearbyCampsites.RADII_KM].
 * @property results the published campsites within [radiusKm] of [center], nearest first.
 * @property isLoading `true` until the campsites first load.
 * @property loadFailed `true` if the campsites couldn't load.
 * @property isLocating `true` while the phone's location is being found.
 * @property locationUnavailable `true` if the location permission was
 *   refused or the location couldn't be found, so the entrant searches instead.
 * @property searchQuery the text in the place search box.
 * @property suggestions the places the last search found.
 * @property isSearching `true` while the place search runs.
 * @property noResults `true` when the last place search found nothing.
 * @property selectedId the campsite whose pin was tapped, or `null`.
 * @property cameraMoves goes up each time the map should move to show the
 *   centre and radius.
 * @property photoUrls each campsite photo's download URL, by image ID.
 */
data class NearbyMapUiState(
    val center: PlaceLocation? = null,
    val centerIsDevice: Boolean = false,
    val radiusKm: Int = NearbyCampsites.DEFAULT_RADIUS_KM,
    val results: List<NearbyCampsite> = emptyList(),
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val isLocating: Boolean = false,
    val locationUnavailable: Boolean = false,
    val searchQuery: String = "",
    val suggestions: List<PlaceLocation> = emptyList(),
    val isSearching: Boolean = false,
    val noResults: Boolean = false,
    val selectedId: String? = null,
    val cameraMoves: Int = 0,
    val photoUrls: Map<String, String> = emptyMap(),
) {
    /** [campsite]'s photo URL, once it has loaded. */
    fun photoUrl(campsite: Campsite): String? = campsite.imageId?.let(photoUrls::get)

    /** The campsite whose pin was tapped, if it's still within the radius. */
    val selected: NearbyCampsite? get() = results.firstOrNull { it.campsite.id == selectedId }
}

/**
 * Shows the entrant the published campsites within a radius of where they
 * are, or of a place they search for, on a map and in a list (WOW factor:
 * map view). The list and the map update live as campsites change.
 *
 * @param campsiteRepository where the published campsites come from.
 * @param deviceLocation finds the phone's location.
 * @param places looks up the towns and addresses the entrant searches for,
 *   or `null` to offer only the phone's location.
 * @param images looks up campsite photos, or `null` to show none.
 */
class NearbyMapController(
    private val campsiteRepository: CampsiteRepository,
    private val deviceLocation: DeviceLocationRepository,
    private val places: PlaceSearchRepository? = null,
    images: ImageRepository? = null,
) : ViewModel() {

    private val mutableState = MutableStateFlow(NearbyMapUiState())

    /** The current state. The screen reads it with `collectAsStateWithLifecycle()`. */
    val state: StateFlow<NearbyMapUiState> = mutableState.asStateFlow()

    private var campsites: List<Campsite> = emptyList()
    private var listener: Job? = null
    private var locating: Job? = null
    private var search: Job? = null
    private val photos = PhotoUrlLoader(viewModelScope, images) { imageId, url ->
        mutableState.update { it.copy(photoUrls = it.photoUrls + (imageId to url)) }
    }

    init { observe() }

    /** Starts the campsite listener again after a load failure. */
    fun onRetry() = observe()

    /**
     * Uses the phone's location once the entrant allows it. If they don't,
     * the screen asks them to search for a place instead.
     */
    fun onLocationPermissionResult(granted: Boolean) {
        if (granted) onUseMyLocation()
        else mutableState.update { it.copy(locationUnavailable = true, isLocating = false) }
    }

    /** Centres the map on the phone's location. */
    fun onUseMyLocation() {
        locating?.cancel()
        mutableState.update { it.copy(isLocating = true, locationUnavailable = false) }
        locating = viewModelScope.launch {
            val here = try {
                deviceLocation.currentLocation()
            } catch (failure: CancellationException) {
                throw failure
            } catch (_: Exception) {
                null
            }
            if (here == null) {
                mutableState.update { it.copy(isLocating = false, locationUnavailable = true) }
            } else {
                moveCenter(here, isDevice = true)
            }
        }
    }

    /** Changes the radius, which must be one of [NearbyCampsites.RADII_KM]. */
    fun onRadiusSelected(radiusKm: Int) {
        if (radiusKm !in NearbyCampsites.RADII_KM) return
        mutableState.update { it.copy(radiusKm = radiusKm, cameraMoves = it.cameraMoves + 1) }
        refresh()
    }

    /** Updates the place search box. */
    fun onQueryChange(query: String) {
        search?.cancel()
        mutableState.update { it.copy(searchQuery = query, suggestions = emptyList(), isSearching = false, noResults = false) }
    }

    /** Looks the typed text up as a town or address. */
    fun onSearch() {
        val repository = places ?: return
        val query = mutableState.value.searchQuery.trim()
        if (query.isEmpty()) return
        search?.cancel()
        mutableState.update { it.copy(isSearching = true, noResults = false) }
        search = viewModelScope.launch {
            val found = try {
                repository.search(query)
            } catch (failure: CancellationException) {
                throw failure
            } catch (_: Exception) {
                emptyList()
            }
            mutableState.update {
                if (it.searchQuery.trim() != query) it
                else it.copy(isSearching = false, suggestions = found, noResults = found.isEmpty())
            }
        }
    }

    /** Centres the map on a place from the search results. */
    fun onPlaceSelected(place: PlaceLocation) {
        search?.cancel()
        locating?.cancel()
        mutableState.update { it.copy(searchQuery = place.name, suggestions = emptyList(), isLocating = false) }
        moveCenter(place, isDevice = false)
    }

    /** Shows the card for the campsite whose pin was tapped, or hides it with `null`. */
    fun onCampsiteSelected(campsiteId: String?) {
        mutableState.update { it.copy(selectedId = campsiteId) }
    }

    private fun moveCenter(center: PlaceLocation, isDevice: Boolean) {
        mutableState.update {
            it.copy(center = center, centerIsDevice = isDevice, isLocating = false, locationUnavailable = false,
                selectedId = null, cameraMoves = it.cameraMoves + 1)
        }
        refresh()
    }

    private fun observe() {
        listener?.cancel()
        mutableState.update { it.copy(isLoading = true, loadFailed = false) }
        listener = viewModelScope.launch {
            campsiteRepository.publishedCampsites()
                .catch {
                    if (it is CancellationException) throw it
                    mutableState.update { state -> state.copy(isLoading = false, loadFailed = true) }
                }
                .collect { published ->
                    campsites = published
                    mutableState.update { it.copy(isLoading = false, loadFailed = false) }
                    refresh()
                }
        }
    }

    // Works the list out again from the latest campsites, centre and radius.
    // A tapped campsite that's no longer within the radius loses its card.
    private fun refresh() {
        mutableState.update { current ->
            val center = current.center
            val results = if (center == null) emptyList() else NearbyCampsites.within(campsites, center, current.radiusKm)
            current.copy(results = results,
                selectedId = current.selectedId?.takeIf { id -> results.any { it.campsite.id == id } })
        }
        photos.load(mutableState.value.results.map { it.campsite })
    }

    companion object {
        /** Supplies the app's campsite, location and place search repositories. */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                    as LambdaApplication
                NearbyMapController(
                    application.container.campsiteRepository,
                    application.container.deviceLocationRepository,
                    application.container.placeSearchRepository,
                    application.container.imageRepository,
                )
            }
        }
    }
}
