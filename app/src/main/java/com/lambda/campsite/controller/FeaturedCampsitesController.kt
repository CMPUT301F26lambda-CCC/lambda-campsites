/*
 * Purpose: keeps the entrant Home carousel current with profiles, campsites and calendars (Flow 29).
 * Outstanding issues: None known.
 */
package com.lambda.campsite.controller

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.lambda.campsite.LambdaApplication
import com.lambda.campsite.model.Availability
import com.lambda.campsite.model.Campsite
import com.lambda.campsite.model.FeaturedCampsites
import com.lambda.campsite.model.repository.CampsiteRepository
import com.lambda.campsite.model.repository.ImageRepository
import com.lambda.campsite.model.repository.LotteryRepository
import com.lambda.campsite.model.repository.ProfileRepository
import com.lambda.campsite.model.repository.ReservationRepository
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Featured cards and their loaded photo links for the Home screen. */
data class FeaturedCampsitesUiState(
    val campsites: List<Campsite> = emptyList(),
    val photoUrls: Map<String, String> = emptyMap(),
    val failedPhotoIds: Set<String> = emptySet(),
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
)

/** Watches published campsites and recomputes suggestions when preferences or activity change. */
@OptIn(ExperimentalCoroutinesApi::class)
class FeaturedCampsitesController(
    private val campsites: CampsiteRepository,
    private val profiles: ProfileRepository,
    private val reservations: ReservationRepository,
    private val lotteries: LotteryRepository,
    private val images: ImageRepository,
    private val today: () -> LocalDate = { LocalDate.now() },
) : ViewModel() {
    private val mutableState = MutableStateFlow(FeaturedCampsitesUiState())
    /** Live carousel content. */
    val state: StateFlow<FeaturedCampsitesUiState> = mutableState.asStateFlow()
    private var listener: Job? = null
    private var photoJob: Job? = null
    private val photoCache = mutableMapOf<String, String>()

    init { observe() }

    /** Restarts the source listeners after a load failure. */
    fun onRetry() = observe()

    private fun observe() {
        listener?.cancel()
        photoJob?.cancel()
        mutableState.update { it.copy(isLoading = true, loadFailed = false) }
        listener = viewModelScope.launch {
            val availableCampsites = campsites.publishedCampsites().flatMapLatest { sites ->
                if (sites.isEmpty()) flowOf(emptyList<Pair<Campsite, Availability?>>())
                else combine(sites.map { site ->
                    campsites.availability(site.id).map { calendar -> site to calendar }
                }) { it.toList() }
            }
            val joinedCampsites = lotteries.myEntries().mapLatest { entries ->
                entries.flatMap { entry ->
                    try { lotteries.lottery(entry.lotteryId).first()?.campsiteIds.orEmpty() }
                    catch (failure: CancellationException) { throw failure }
                    catch (_: Exception) { emptyList() }
                }.toSet()
            }
            combine(availableCampsites, profiles.currentProfile(), reservations.myReservations(), joinedCampsites) {
                    available, profile, stays, joined ->
                val sites = available.map { it.first }
                val calendars = available.associate { it.first.id to it.second }
                val activity = stays.map { it.campsiteId }.toSet() + joined
                FeaturedCampsites.choose(sites, calendars, profile.campsitePreferences, activity, today())
            }.catch { failure ->
                if (failure is CancellationException) throw failure
                mutableState.update { it.copy(isLoading = false, loadFailed = true) }
            }.collect { chosen ->
                mutableState.update { it.copy(campsites = chosen, isLoading = false, loadFailed = false) }
                loadPhotos(chosen)
            }
        }
    }

    private fun loadPhotos(chosen: List<Campsite>) {
        photoJob?.cancel()
        val imageIds = chosen.mapNotNull { it.imageId }.toSet()
        mutableState.update { it.copy(failedPhotoIds = it.failedPhotoIds.intersect(imageIds)) }
        photoJob = viewModelScope.launch {
            imageIds.forEach { imageId ->
                if (photoCache.containsKey(imageId)) return@forEach
                val url = try { images.downloadUrl(imageId) }
                    catch (failure: CancellationException) { throw failure }
                    catch (_: Exception) { null }
                if (url == null) {
                    mutableState.update { it.copy(failedPhotoIds = it.failedPhotoIds + imageId) }
                } else {
                    photoCache[imageId] = url
                    mutableState.update { it.copy(photoUrls = it.photoUrls + (imageId to url),
                        failedPhotoIds = it.failedPhotoIds - imageId) }
                }
            }
        }
    }

    companion object {
        /** Supplies the repositories shared with the rest of the app. */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as LambdaApplication
                val sources = app.container
                FeaturedCampsitesController(sources.campsiteRepository, sources.profileRepository,
                    sources.reservationRepository, sources.lotteryRepository, sources.imageRepository)
            }
        }
    }
}
