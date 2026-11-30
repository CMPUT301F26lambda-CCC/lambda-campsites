/*
 * Purpose: the Home "Lotteries" list. It shows every lottery an entrant can
 * join right now with the campsites in it, and narrows the list to one
 * campsite's lotteries, or to lotteries with more than one campsite
 * (US 01.01.06, 02.04.02).
 *
 * Outstanding issues: None known.
 *
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code, helped
 * Sashreek Addanki write this file on November 30, 2026. Sashreek Addanki
 * reviewed it.
 */
package com.lambda.campsite.controller

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.google.firebase.Timestamp
import com.lambda.campsite.LambdaApplication
import com.lambda.campsite.model.Campsite
import com.lambda.campsite.model.Lottery
import com.lambda.campsite.model.repository.CampsiteRepository
import com.lambda.campsite.model.repository.LotteryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * One lottery in the list.
 *
 * @property lottery the lottery.
 * @property campsites the published campsites in it, in the lottery's order.
 */
data class OpenLotteryItem(val lottery: Lottery, val campsites: List<Campsite>)

/**
 * State for the Home "Lotteries" list.
 *
 * @property items every lottery not drawn yet that has a published campsite,
 * whose registration closes soonest first.
 * @property campsiteId the campsite the entrant picked, or `null` for any. A
 * campsite with no lottery open any more stops narrowing the list.
 * @property multiCampsiteOnly whether only lotteries with more than one
 * campsite are shown.
 * @property observedAt when the list last checked which registrations are open.
 * @property isLoading whether the first lotteries are still loading.
 * @property loadFailed whether the lotteries couldn't be loaded.
 */
data class OpenLotteriesUiState(
    val items: List<OpenLotteryItem> = emptyList(),
    val campsiteId: String? = null,
    val multiCampsiteOnly: Boolean = false,
    val observedAt: Timestamp = Timestamp.now(),
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
) {
    /** The lotteries an entrant can join now. */
    private val joinable: List<OpenLotteryItem>
        get() = items.filter { it.lottery.isRegistrationOpen(observedAt) }

    /** Every campsite in a lottery the entrant can join now, by name, for the campsite picker. */
    val campsiteChoices: List<Campsite>
        get() = joinable.flatMap { it.campsites }.distinctBy { it.id }.sortedBy { it.name.lowercase() }

    /** The picked campsite, or `null` for any campsite. */
    val selectedCampsite: Campsite?
        get() = campsiteChoices.firstOrNull { it.id == campsiteId }

    /** Whether the entrant has narrowed the list. */
    val isFiltered: Boolean get() = selectedCampsite != null || multiCampsiteOnly

    /** The lotteries shown, after the campsite and "more than one campsite" choices. */
    val visible: List<OpenLotteryItem>
        get() {
            val picked = selectedCampsite?.id
            return joinable.filter { item ->
                (picked == null || item.campsites.any { it.id == picked }) &&
                    (!multiCampsiteOnly || item.campsites.size > 1)
            }
        }

    /**
     * The campsite to open [item] under: the picked one if it's in the
     * lottery, or else the lottery's first campsite.
     */
    fun campsiteToOpen(item: OpenLotteryItem): String =
        item.campsites.firstOrNull { it.id == selectedCampsite?.id }?.id ?: item.campsites.first().id
}

/**
 * Loads the lotteries that haven't been drawn and the published campsites,
 * and keeps both live.
 *
 * @param lotteries reads the lotteries not drawn yet.
 * @param campsites reads the published campsites, for their names.
 * @param now the current time, which decides whose registration is open.
 */
class OpenLotteriesController(
    private val lotteries: LotteryRepository,
    private val campsites: CampsiteRepository,
    private val now: () -> Timestamp = Timestamp::now,
) : ViewModel() {
    private val mutableState = MutableStateFlow(OpenLotteriesUiState(observedAt = now()))

    /** State read by the Lotteries sheet. */
    val state: StateFlow<OpenLotteriesUiState> = mutableState.asStateFlow()
    private var listener: Job? = null

    init { observe() }

    /** Shows only the lotteries that include the campsite with [campsiteId], or every lottery for `null`. */
    fun onCampsiteSelected(campsiteId: String?) {
        mutableState.update { it.copy(campsiteId = campsiteId) }
    }

    /** Shows only lotteries with more than one campsite while [on] is `true`. */
    fun onMultiCampsiteOnlyChange(on: Boolean) {
        mutableState.update { it.copy(multiCampsiteOnly = on) }
    }

    /** Checks again whose registration is open, like when the sheet opens. */
    fun onRefreshTime() {
        mutableState.update { it.copy(observedAt = now()) }
    }

    /** Starts loading again after a failure. */
    fun onRetry() = observe()

    private fun observe() {
        listener?.cancel()
        mutableState.update { it.copy(isLoading = true, loadFailed = false, observedAt = now()) }
        listener = viewModelScope.launch {
            combine(lotteries.openLotteries(), campsites.publishedCampsites()) { open, published ->
                val byId = published.associateBy { it.id }
                open.mapNotNull { lottery ->
                    val sites = lottery.campsiteIds.mapNotNull(byId::get)
                    if (sites.isEmpty()) null else OpenLotteryItem(lottery, sites)
                }.sortedWith(compareBy<OpenLotteryItem> { it.lottery.registrationCloses }
                    .thenBy { it.lottery.name.lowercase() })
            }
                .catch { failure ->
                    if (failure is CancellationException) throw failure
                    mutableState.update { it.copy(isLoading = false, loadFailed = true) }
                }
                .collect { items ->
                    mutableState.update { it.copy(items = items, isLoading = false, loadFailed = false) }
                }
        }
    }

    companion object {
        /** Builds the controller from the app's repositories. */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as LambdaApplication
                OpenLotteriesController(app.container.lotteryRepository, app.container.campsiteRepository)
            }
        }
    }
}
