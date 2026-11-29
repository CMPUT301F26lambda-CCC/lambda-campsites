/*
 * Purpose: Tests rating eligibility, replacement, failure recovery and date refresh.
 * Outstanding issues: None known.
 */
package com.lambda.campsite.controller

import com.google.firebase.Timestamp
import com.lambda.campsite.model.Reservation
import com.lambda.campsite.model.ReservationStatus
import com.lambda.campsite.model.repository.FakeCampsiteRatingRepository
import com.lambda.campsite.model.repository.FakeReservationRepository
import com.lambda.campsite.testutil.MainDispatcherRule
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Controller tests for the remaining Flow 17 rating story. */
class CampsiteRatingControllerTest {
    @get:Rule val dispatcher = MainDispatcherRule()
    private val checkout = LocalDate.of(2027, 7, 5)

    private fun stay(status: ReservationStatus = ReservationStatus.CONFIRMED,
        campsiteId: String = "site-1") = Reservation(
        id = "stay-1", guestId = "entrant-1", guestName = "Jordan Lee",
        ownerId = "owner-1", campsiteId = campsiteId, campsiteName = "Aspen Hollow",
        lotteryId = "lottery-1", checkIn = checkout.minusDays(3), checkOut = checkout,
        guests = 2, rulesAgreedAt = Timestamp(1, 0), createdAt = Timestamp(1, 0),
        status = status,
    )

    private fun controller(stays: List<Reservation>, ratings: FakeCampsiteRatingRepository,
        today: () -> LocalDate = { checkout }) = CampsiteRatingController("site-1", ratings,
        FakeReservationRepository(myUserId = "entrant-1", initial = stays), today)

    private fun ratingCount(ratings: FakeCampsiteRatingRepository): Int = runBlocking {
        ratings.ratings("site-1").first().size
    }

    @Test fun `completed stay can rate and rating again replaces its stars`() {
        val ratings = FakeCampsiteRatingRepository()
        val control = controller(listOf(stay()), ratings)
        assertEquals("stay-1", control.state.value.eligibleReservationId)

        control.onRateRequested(4)
        assertEquals(4, control.state.value.selectedStars)
        control.onSubmit()
        assertTrue(control.state.value.saved)
        assertFalse(control.state.value.sheetOpen)
        assertEquals(4, control.state.value.myRating?.stars)

        control.onRateRequested()
        assertEquals(4, control.state.value.selectedStars)
        control.onStarsSelected(5)
        control.onSubmit()
        assertEquals(5, control.state.value.myRating?.stars)
        assertEquals(1, ratingCount(ratings))
    }

    @Test fun `future cancelled and other campsite stays cannot rate`() {
        for ((stays, date) in listOf(
            listOf(stay()) to checkout.minusDays(1),
            listOf(stay(status = ReservationStatus.CANCELLED)) to checkout,
            listOf(stay(campsiteId = "site-2")) to checkout,
            emptyList<Reservation>() to checkout,
        )) {
            val ratings = FakeCampsiteRatingRepository()
            val control = controller(stays, ratings) { date }
            assertNull(control.state.value.eligibleReservationId)
            control.onRateRequested(5)
            control.onSubmit()
            assertFalse(control.state.value.sheetOpen)
            assertEquals(0, ratingCount(ratings))
        }
    }

    @Test fun `failed rating stays in sheet and retry saves once`() {
        val ratings = FakeCampsiteRatingRepository().apply { failWrites = true }
        val control = controller(listOf(stay()), ratings)
        control.onRateRequested(3)
        control.onSubmit()
        assertTrue(control.state.value.sheetOpen)
        assertTrue(control.state.value.saveFailed)
        assertEquals(3, control.state.value.selectedStars)

        ratings.failWrites = false
        control.onSubmit()
        assertFalse(control.state.value.saveFailed)
        assertEquals(3, control.state.value.myRating?.stars)
        assertEquals(1, ratingCount(ratings))
    }

    @Test fun `rating needs one to five selected stars`() {
        val ratings = FakeCampsiteRatingRepository()
        val control = controller(listOf(stay()), ratings)
        control.onRateRequested()
        control.onSubmit()
        assertEquals(0, ratingCount(ratings))
        assertTrue(control.state.value.sheetOpen)

        control.onStarsSelected(6)
        assertEquals(0, control.state.value.selectedStars)
        control.onStarsSelected(1)
        control.onStarsSelected(0)
        assertEquals(1, control.state.value.selectedStars)
        control.onSubmit()
        assertEquals(1, control.state.value.myRating?.stars)
    }

    @Test fun `returning after checkout refreshes eligibility`() {
        var today = checkout.minusDays(1)
        val control = controller(listOf(stay()), FakeCampsiteRatingRepository()) { today }
        assertNull(control.state.value.eligibleReservationId)
        today = checkout
        control.onResume()
        assertEquals("stay-1", control.state.value.eligibleReservationId)
    }

    @Test fun `losing the completed stay closes the rating sheet`() {
        val ratings = FakeCampsiteRatingRepository()
        val reservations = FakeReservationRepository(myUserId = "entrant-1",
            initial = listOf(stay()))
        val control = CampsiteRatingController("site-1", ratings, reservations) { checkout }
        control.onRateRequested(4)
        assertTrue(control.state.value.sheetOpen)

        reservations.changeElsewhere(stay(status = ReservationStatus.CANCELLED))

        assertNull(control.state.value.eligibleReservationId)
        assertFalse(control.state.value.sheetOpen)
        control.onSubmit()
        assertEquals(0, ratingCount(ratings))
    }
}
