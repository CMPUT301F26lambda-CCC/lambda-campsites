/*
 * Purpose: own lottery wins and their booked/declined history for the Flow 9 entry point.
 * Feature owner: Lalith Valluru. Last updated: 2026-11-03.
 * Outstanding issues: general reservation lists remain Flow 10 (#127).
 * AI use: OpenAI GPT-6 (OpenAI), through Codex, assisted with live loading and KDoc; human review pending.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
 * Addanki split the wins into ready to book and past wins, and look up each
 * win's campsite photo, on November 30, 2026. Sashreek Addanki reviewed it.
 */
package com.lambda.campsite.controller

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.lambda.campsite.LambdaApplication
import com.lambda.campsite.model.*
import com.lambda.campsite.model.repository.CampsiteRepository
import com.lambda.campsite.model.repository.ImageRepository
import com.lambda.campsite.model.repository.LotteryRepository
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

/** A signed-in user's win and its lottery, which may have been removed. */
data class WinnerOffer(val entry: LotteryEntry, val lottery: Lottery?)

/**
 * Live win history, with separate loading/error/empty states.
 *
 * @property photoUrls each campsite's photo download URL, by campsite ID.
 */
data class WinnerOffersUiState(
    val offers: List<WinnerOffer> = emptyList(),
    val loading: Boolean = true,
    val failed: Boolean = false,
    val photoUrls: Map<String, String> = emptyMap(),
) {
    /** Wins still to book, earliest stay first. */
    val ready: List<WinnerOffer>
        get() = offers.filter { it.entry.status == EntryStatus.WON }
            .sortedBy { it.lottery?.stayStart ?: LocalDate.MAX }

    /** Booked and declined wins, newest first. */
    val history: List<WinnerOffer>
        get() = offers.filter { it.entry.status != EntryStatus.WON }

    /** The photo of the first campsite in [offer]'s lottery, once it has loaded. */
    fun photoUrl(offer: WinnerOffer): String? =
        offer.lottery?.campsiteIds?.firstOrNull()?.let(photoUrls::get)
}

/** Loads only this entrant's wins; it never reads an owner's private waiting list. */
@OptIn(ExperimentalCoroutinesApi::class)
class WinnerOffersController(
    private val repository: LotteryRepository,
    campsites: CampsiteRepository? = null,
    images: ImageRepository? = null,
) : ViewModel() {
    private val mutableState = MutableStateFlow(WinnerOffersUiState())
    /** Live offers consumed by the Reservations tab's booking entry point. */
    val state = mutableState.asStateFlow()
    private var listener: Job? = null
    private val photos = CampsitePhotoLoader(viewModelScope, campsites, images) { campsiteId, url ->
        mutableState.update {
            it.copy(photoUrls = if (url == null) it.photoUrls - campsiteId else it.photoUrls + (campsiteId to url))
        }
    }
    init { onRetry() }
    /** Restarts the listener after a failure without mutating an entry. */
    fun onRetry() {
        listener?.cancel()
        mutableState.update { WinnerOffersUiState(photoUrls = it.photoUrls) }
        listener = viewModelScope.launch {
            repository.myEntries().flatMapLatest { all ->
                val wins = all.filter { it.status in setOf(EntryStatus.WON, EntryStatus.BOOKED, EntryStatus.DECLINED) }
                    .sortedByDescending { it.joinedAt }
                if (wins.isEmpty()) flowOf(emptyList()) else combine(wins.map { entry ->
                    repository.lottery(entry.lotteryId).map { WinnerOffer(entry, it) }
                }) { it.toList() }
            }.catch { failure ->
                if (failure is CancellationException) throw failure
                mutableState.update { WinnerOffersUiState(loading = false, failed = true, photoUrls = it.photoUrls) }
            }.collect { offers ->
                mutableState.update { it.copy(offers = offers, loading = false, failed = false) }
                photos.load(offers.mapNotNull { it.lottery?.campsiteIds?.firstOrNull() })
            }
        }
    }
    companion object {
        /** Injects the existing lottery repository. */
        val Factory = viewModelFactory { initializer {
            val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as LambdaApplication
            WinnerOffersController(app.container.lotteryRepository, app.container.campsiteRepository,
                app.container.imageRepository)
        } }
    }
}
