/*
 * Purpose: Loads the entrant's rating and saves stars after a completed stay.
 * Outstanding issues: None known.
 */
package com.lambda.campsite.controller

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.lambda.campsite.LambdaApplication
import com.lambda.campsite.model.Rating
import com.lambda.campsite.model.Reservation
import com.lambda.campsite.model.repository.CampsiteRatingRepository
import com.lambda.campsite.model.repository.ReservationRepository
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Rating form and eligibility for one campsite. */
data class CampsiteRatingUiState(
    val myRating: Rating? = null,
    val eligibleReservationId: String? = null,
    val selectedStars: Int = 0,
    val sheetOpen: Boolean = false,
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val isSaving: Boolean = false,
    val saveFailed: Boolean = false,
    val saved: Boolean = false,
)

/** Handles US 01.13.01 using the existing rating and reservation repositories. */
class CampsiteRatingController(
    private val campsiteId: String,
    private val ratingRepository: CampsiteRatingRepository,
    private val reservationRepository: ReservationRepository,
    private val today: () -> LocalDate = LocalDate::now,
) : ViewModel() {
    private val mutableState = MutableStateFlow(CampsiteRatingUiState())
    /** State shown by the rating section and sheet. */
    val state: StateFlow<CampsiteRatingUiState> = mutableState.asStateFlow()
    private var listener: Job? = null
    private var reservations = emptyList<Reservation>()

    init { observe() }

    /** Rechecks completed-stay eligibility after returning to the app. */
    fun onResume() {
        val reservationId = completedStay()?.id
        mutableState.update { it.copy(eligibleReservationId = reservationId,
            sheetOpen = it.sheetOpen && reservationId != null) }
    }

    /** Opens the rating sheet with the existing stars or the star tapped. */
    fun onRateRequested(stars: Int = 0) {
        mutableState.update { current ->
            if (current.eligibleReservationId == null || current.isLoading || current.isSaving) current
            else current.copy(sheetOpen = true,
                selectedStars = if (stars in 1..5) stars else current.myRating?.stars ?: 0,
                saveFailed = false, saved = false)
        }
    }

    /** Selects one to five stars in the sheet. */
    fun onStarsSelected(stars: Int) {
        if (stars !in 1..5) return
        mutableState.update { if (it.isSaving) it else it.copy(selectedStars = stars, saveFailed = false) }
    }

    /** Closes the sheet without writing a rating. */
    fun onDismiss() {
        mutableState.update { if (it.isSaving) it else it.copy(sheetOpen = false, saveFailed = false) }
    }

    /** Saves or replaces this entrant's rating; a failed write can be retried. */
    fun onSubmit() {
        val current = mutableState.value
        val reservationId = current.eligibleReservationId ?: return
        if (!current.sheetOpen || current.isSaving || current.selectedStars !in 1..5) return
        mutableState.update { it.copy(isSaving = true, saveFailed = false) }
        viewModelScope.launch {
            try {
                ratingRepository.rate(campsiteId, reservationId, current.selectedStars)
                mutableState.update { it.copy(isSaving = false, sheetOpen = false, saved = true) }
            } catch (failure: CancellationException) {
                throw failure
            } catch (_: Exception) {
                mutableState.update { it.copy(isSaving = false, saveFailed = true) }
            }
        }
    }

    /** Restarts both listeners after a read failure. */
    fun onRetry() = observe()

    private fun completedStay(): Reservation? = reservations
        .filter { it.campsiteId == campsiteId && it.isCompleted(today()) }
        .maxByOrNull { it.checkOut }

    private fun observe() {
        listener?.cancel()
        mutableState.update { it.copy(isLoading = true, loadFailed = false) }
        listener = viewModelScope.launch {
            combine(ratingRepository.myRating(campsiteId), reservationRepository.myReservations()) {
                    rating, stays -> rating to stays
                }
                .catch { failure ->
                    if (failure is CancellationException) throw failure
                    mutableState.update { it.copy(isLoading = false, loadFailed = true) }
                }
                .collect { (rating, stays) ->
                    reservations = stays
                    val reservationId = completedStay()?.id
                    mutableState.update { it.copy(myRating = rating,
                        eligibleReservationId = reservationId,
                        sheetOpen = it.sheetOpen && reservationId != null,
                        isLoading = false, loadFailed = false) }
                }
        }
    }

    companion object {
        /** Supplies the repositories for one campsite details route. */
        fun createFactory(campsiteId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as LambdaApplication
                CampsiteRatingController(campsiteId,
                    app.container.campsiteRatingRepository, app.container.reservationRepository)
            }
        }
    }
}
