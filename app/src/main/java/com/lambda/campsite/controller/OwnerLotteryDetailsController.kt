/*
 * AI use: GLM 5.3 Flash (Z.ai) helped write this file in November 2026, through
 * OpenCode, at Raghav Sethi's request. It helped with the ViewModel setup,
 * combining the lottery, campsite and waiting-list flows, error handling,
 * syntax and KDoc, following the OwnerCampsiteDetailsController shape.
 * Raghav Sethi reviewed, tested, and committed it.
 * Issue #194: DeepSeek V4.1 Flash Free (DeepSeek), through OpenCode, helped load a
 * lottery's campsites by ID so a co-owner sees every covered campsite; human review pending.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
 * Addanki add closing registration and drawing now, keep the screen's own
 * state when the listeners send new data, and close the confirmation once
 * the lottery is drawn some other way, on November 29, 2026. Sashreek
 * Addanki reviewed it. On November 30, 2026 it helped add each campsite's
 * photo.
 */
package com.lambda.campsite.controller

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.lambda.campsite.LambdaApplication
import com.lambda.campsite.model.Campsite
import com.lambda.campsite.model.Lottery
import com.lambda.campsite.model.LotteryEntry
import com.lambda.campsite.model.repository.CampsiteRepository
import com.lambda.campsite.model.repository.ImageRepository
import com.lambda.campsite.model.repository.LotteryRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.lambda.campsite.model.LotteryStatus
import com.lambda.campsite.model.repository.LotteryDrawRepository
import kotlinx.coroutines.CancellationException

/** Why loading the lottery details failed. */
enum class LotteryDetailsError {
    /** There's no lottery with this ID, or the app can't read it. */
    LOTTERY_NOT_FOUND,

    /** The lottery couldn't be loaded, for example because the phone is offline. */
    LOAD_FAILED,
}

/**
 * State for the owner's lottery details screen (US 02.04.06).
 *
 * @property lottery the lottery, or `null` while loading and when no lottery
 *   with the screen's ID exists.
 * @property campsites the lottery's campsites, so the screen can show names.
 * @property waitingListCount the entrants on the waiting list (US 02.09.01).
 * @property isLoading `true` while the lottery is still loading.
 * @property error why the last load failed, or `null` if loading succeeded.
 * @property confirmingDraw `true` while the "close registration and draw
 *   now" confirmation is open (US 02.05.01).
 * @property isDrawing `true` while the server is drawing the lottery.
 * @property drawFailed `true` if the last draw now failed and can be tried again.
 * @property drawnNow `true` once this screen's draw now has finished, for the
 *   announcement.
 * @property photoUrls each campsite photo's download URL, by image ID.
 */
data class OwnerLotteryDetailsUiState(
    val lottery: Lottery? = null,
    val campsites: List<Campsite> = emptyList(),
    val waitingList: List<LotteryEntry> = emptyList(),
    val isLoading: Boolean = true,
    val error: LotteryDetailsError? = null,
    val confirmingDraw: Boolean = false,
    val isDrawing: Boolean = false,
    val drawFailed: Boolean = false,
    val drawnNow: Boolean = false,
    val photoUrls: Map<String, String> = emptyMap(),
) {
    /** [campsite]'s photo URL, once it has loaded. */
    fun photoUrl(campsite: Campsite): String? = campsite.imageId?.let(photoUrls::get)
}

/**
 * Controller for viewing one lottery's details for its owner (US 02.04.06).
 *
 * It listens to the lottery, the campsites in it and its waiting list, and
 * publishes everything in [state]. Only one of the lottery's owners can read
 * the waiting list, so the screen is for them (US 02.04.06, 02.04.08,
 * 02.09.01).
 *
 * @param lotteryId the document ID of the lottery to show.
 * @param lotteryRepository where the lottery and waiting list load from.
 * @param campsiteRepository where each campsite's name comes from.
 * @param drawRepository closes registration and draws the lottery now, or
 *   `null` where drawing now isn't offered.
 * @param images looks up the campsites' photos, or `null` to show none.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class OwnerLotteryDetailsController(
    private val lotteryId: String,
    private val lotteryRepository: LotteryRepository,
    private val campsiteRepository: CampsiteRepository,
    private val drawRepository: LotteryDrawRepository? = null,
    images: ImageRepository? = null,
) : ViewModel() {

    private val _state = MutableStateFlow(OwnerLotteryDetailsUiState())

    /** The current UI state. The screen reads it with `collectAsStateWithLifecycle()`. */
    val state: StateFlow<OwnerLotteryDetailsUiState> = _state.asStateFlow()

    private val photos = PhotoUrlLoader(viewModelScope, images) { imageId, url ->
        _state.update { it.copy(photoUrls = it.photoUrls + (imageId to url)) }
    }

    init {
        viewModelScope.launch {
            combine(
                // A lottery covers at most five campsites, so listening to each
                // one by ID is cheap and works for a co-owner's campsite too.
                lotteryRepository.lottery(lotteryId).flatMapLatest { lottery ->
                    val campsiteFlows = lottery?.campsiteIds.orEmpty().map(campsiteRepository::campsite)
                    val campsites = if (campsiteFlows.isEmpty()) {
                        flowOf(emptyList())
                    } else {
                        combine(campsiteFlows) { found -> found.filterNotNull() }
                    }
                    campsites.map { lottery to it }
                },
                lotteryRepository.waitingList(lotteryId),
            ) { (lottery, campsites), waitingList ->
                Triple(lottery, campsites, waitingList)
            }.catch {
                _state.update { it.copy(isLoading = false, error = LotteryDetailsError.LOAD_FAILED) }
            }.collect { (lottery, campsites, waitingList) ->
                // Only the loaded data changes, so a new waiting-list entry
                // doesn't close the draw confirmation. A lottery that's no
                // longer open, like one another owner or the schedule just
                // drew, does: drawing it now would only fail.
                _state.update {
                    val stillOpen = lottery?.status == LotteryStatus.OPEN
                    it.copy(
                        lottery = lottery,
                        campsites = campsites,
                        waitingList = waitingList,
                        isLoading = false,
                        error = if (lottery == null) LotteryDetailsError.LOTTERY_NOT_FOUND else null,
                        confirmingDraw = it.confirmingDraw && stillOpen,
                        drawFailed = it.drawFailed && stillOpen,
                    )
                }
                photos.load(campsites)
            }
        }
    }

    /** Clears the load error once the screen has displayed it. */
    fun onErrorShown() {
        _state.update { it.copy(error = null) }
    }

    /**
     * Asks before closing registration and drawing now (US 02.05.01). Only
     * an open lottery can be drawn, and only once its registration has
     * opened, which the server checks too.
     */
    fun onDrawNowRequested() {
        _state.update {
            if (drawRepository == null || it.lottery?.status != LotteryStatus.OPEN || it.isDrawing) it
            else it.copy(confirmingDraw = true, drawFailed = false)
        }
    }

    /** Closes the confirmation without drawing. */
    fun onDrawNowDismissed() {
        _state.update { if (it.isDrawing) it else it.copy(confirmingDraw = false, drawFailed = false) }
    }

    /**
     * Closes registration and draws the lottery on the server. The
     * confirmation stays open, with progress, until it finishes. The lottery
     * listener then shows it DRAWN, with its results.
     */
    fun onDrawNowConfirmed() {
        val repository = drawRepository ?: return
        val current = _state.value
        if (!current.confirmingDraw || current.isDrawing || current.lottery?.status != LotteryStatus.OPEN) return
        _state.update { it.copy(isDrawing = true, drawFailed = false) }
        viewModelScope.launch {
            try {
                repository.drawNow(lotteryId)
                _state.update { it.copy(isDrawing = false, confirmingDraw = false, drawnNow = true) }
            } catch (failure: CancellationException) {
                throw failure
            } catch (_: Exception) {
                // If the lottery was drawn some other way meanwhile, the
                // confirmation has already closed and there's nothing to report.
                _state.update { it.copy(isDrawing = false, drawFailed = it.lottery?.status == LotteryStatus.OPEN) }
            }
        }
    }

    companion object {
        /** Factory creating [OwnerLotteryDetailsController] for [lotteryId]. */
        fun createFactory(lotteryId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                    as LambdaApplication
                OwnerLotteryDetailsController(
                    lotteryId,
                    application.container.lotteryRepository,
                    application.container.campsiteRepository,
                    application.container.lotteryDrawRepository,
                    application.container.imageRepository,
                )
            }
        }
    }
}
