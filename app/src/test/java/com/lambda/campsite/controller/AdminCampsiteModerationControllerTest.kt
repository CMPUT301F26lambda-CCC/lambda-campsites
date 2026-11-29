/*
 * Purpose: Tests the admin's rating and review removal and its failure recovery.
 * Outstanding issues: None known.
 * AI use: GLM 5.3 Flash (Z.ai), through OpenCode, helped Raghav Sethi write
 * these Flow 27 controller tests with the fakes, as in the testing guide;
 * human review is pending.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
 * Addanki add the tests for a failed warning load and for the confirmation
 * staying open during removal (#41), on November 28, 2026. Sashreek Addanki
 * reviewed them.
 */
package com.lambda.campsite.controller

import com.google.firebase.Timestamp
import com.lambda.campsite.model.Campsite
import com.lambda.campsite.model.CampsiteReview
import com.lambda.campsite.model.Lottery
import com.lambda.campsite.model.LotteryStatus
import com.lambda.campsite.model.Rating
import com.lambda.campsite.model.Reservation
import com.lambda.campsite.model.ReservationStatus
import com.lambda.campsite.model.repository.CampsiteRepository
import com.lambda.campsite.model.repository.FakeCampsiteRatingRepository
import com.lambda.campsite.model.repository.FakeCampsiteRepository
import com.lambda.campsite.model.repository.FakeCampsiteReviewRepository
import com.lambda.campsite.model.repository.FakeLotteryRepository
import com.lambda.campsite.model.repository.FakeReservationRepository
import com.lambda.campsite.testutil.MainDispatcherRule
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import com.lambda.campsite.model.repository.ReservationRepository
import kotlinx.coroutines.CompletableDeferred

/** Controller tests for US 03.09.01 and US 03.10.01 with fake repositories. */
class AdminCampsiteModerationControllerTest {
    @get:Rule val dispatcher = MainDispatcherRule()

    private val campsite = Campsite("site-1", "owner-1", "Moose Lake Campsite", "Alberta",
        ratingCount = 2, ratingSum = 8)

    private fun rating(raterId: String, stars: Int = 5, ratedAt: Timestamp = Timestamp(1, 0)) =
        Rating(raterId, "stay-1", stars, ratedAt)

    private fun review(reviewerId: String, text: String = "Rude note left at the site.",
        postedAt: Timestamp = Timestamp(1, 0)) =
        CampsiteReview(reviewerId, "stay-1", text, postedAt)

    private fun controller(
        campsites: CampsiteRepository = FakeCampsiteRepository(initial = listOf(campsite)),
        ratings: FakeCampsiteRatingRepository = FakeCampsiteRatingRepository(),
        reviews: FakeCampsiteReviewRepository = FakeCampsiteReviewRepository(),
        lotteries: FakeLotteryRepository = FakeLotteryRepository(),
        reservations: ReservationRepository = FakeReservationRepository(),
    ): AdminCampsiteModerationController {
        ratings.changeElsewhere("site-1", rating("entrant-1", 3, Timestamp(1, 0)))
        ratings.changeElsewhere("site-1", rating("entrant-2", 5, Timestamp(2, 0)))
        reviews.changeElsewhere("site-1", review("entrant-1", postedAt = Timestamp(1, 0)))
        reviews.changeElsewhere("site-1", review("entrant-2", "Loved the fire pit.", Timestamp(2, 0)))
        return AdminCampsiteModerationController("site-1", campsites, ratings, reviews, lotteries, reservations)
    }

    private fun lottery(status: LotteryStatus) = Lottery(
        id = "lot-1", ownerId = "owner-1", name = "Moose Lake Lottery", campsiteIds = listOf("site-1"),
        registrationOpens = Timestamp(0, 0), registrationCloses = Timestamp(0, 0),
        stayStart = LocalDate.of(2027, 7, 1), stayEnd = LocalDate.of(2027, 7, 5),
        numberOfWinners = 1, status = status,
    )

    private fun reservation(checkOut: LocalDate, status: ReservationStatus = ReservationStatus.CONFIRMED) = Reservation(
        id = "res-1", guestId = "guest-1", guestName = "Jordan Lee", ownerId = "owner-1",
        campsiteId = "site-1", campsiteName = "Moose Lake Campsite", lotteryId = "lot-1",
        checkIn = checkOut.minusDays(3), checkOut = checkOut, guests = 2,
        rulesAgreedAt = Timestamp(1, 0), createdAt = Timestamp(1, 0), status = status,
    )

    @Test fun `loads the campsite its ratings and its reviews`() {
        val state = controller().state.value
        assertEquals(campsite, state.campsite)
        assertEquals(listOf("entrant-2", "entrant-1"),
            state.ratings.map { it.raterId })
        assertEquals(listOf("entrant-2", "entrant-1"),
            state.reviews.map { it.reviewerId })
        assertFalse(state.isLoading)
        assertFalse(state.loadFailed)
    }

    @Test fun `confirming removes the rating from the live list`() {
        val ratings = FakeCampsiteRatingRepository()
        val control = controller(ratings = ratings)
        control.onRemoveRequested(ModerationItemId(isRating = true, id = "entrant-1"))
        assertEquals("entrant-1", control.state.value.pendingRemoval?.id)
        control.onRemovalConfirmed()

        assertNull(control.state.value.removing)
        assertNull(control.state.value.pendingRemoval)
        assertEquals(ModerationItemId(true, "entrant-1"), control.state.value.removed)
        assertEquals(listOf("entrant-2"), control.state.value.ratings.map { it.raterId })
        assertEquals(listOf("site-1" to "entrant-1"), ratings.removed)
    }

    @Test fun `confirming removes the review from the live list`() {
        val reviews = FakeCampsiteReviewRepository()
        val control = controller(reviews = reviews)
        control.onRemoveRequested(ModerationItemId(isRating = false, id = "entrant-2"))
        control.onRemovalConfirmed()

        assertEquals(ModerationItemId(false, "entrant-2"), control.state.value.removed)
        assertEquals(listOf("entrant-1"), control.state.value.reviews.map { it.reviewerId })
        assertEquals(listOf("site-1" to "entrant-2"), reviews.removed)
    }

    @Test fun `dismissing the confirmation removes nothing`() {
        val ratings = FakeCampsiteRatingRepository()
        val control = controller(ratings = ratings)
        control.onRemoveRequested(ModerationItemId(isRating = true, id = "entrant-1"))
        control.onRemovalDismissed()

        assertNull(control.state.value.pendingRemoval)
        assertEquals(2, control.state.value.ratings.size)
        assertTrue(ratings.removed.isEmpty())
    }

    @Test fun `a failed removal is reported and a retry removes it`() {
        val ratings = FakeCampsiteRatingRepository()
        val control = controller(ratings = ratings)
        ratings.failWrites = true
        control.onRemoveRequested(ModerationItemId(isRating = true, id = "entrant-1"))
        control.onRemovalConfirmed()
        assertEquals(ModerationItemId(true, "entrant-1"), control.state.value.removalFailed)
        assertEquals(2, control.state.value.ratings.size)

        ratings.failWrites = false
        control.onRemovalRetry()
        assertNull(control.state.value.removalFailed)
        assertEquals(listOf("entrant-2"), control.state.value.ratings.map { it.raterId })
    }

    @Test fun `removing one kind keeps the other with the same author ID`() {
        val control = controller()
        control.onRemoveRequested(ModerationItemId(isRating = true, id = "entrant-1"))
        control.onRemovalConfirmed()

        assertEquals(listOf("entrant-2"), control.state.value.ratings.map { it.raterId })
        assertEquals(listOf("entrant-2", "entrant-1"), control.state.value.reviews.map { it.reviewerId })
    }

    @Test fun `a load failure is reported and a retry recovers`() {
        val base = FakeCampsiteRepository(initial = listOf(campsite))
        var failing = true
        val campsites = object : CampsiteRepository by base {
            override fun campsite(id: String): Flow<Campsite?> = flow {
                if (failing) throw IOException("Read refused")
                base.campsite(id).collect { emit(it) }
            }
        }
        val control = controller(campsites = campsites)
        assertTrue(control.state.value.loadFailed)
        assertNull(control.state.value.campsite)

        failing = false
        control.onRetry()
        assertFalse(control.state.value.loadFailed)
        assertEquals(campsite.name, control.state.value.campsite?.name)
    }

    @Test fun `a changed average arrives from the campsite listener`() {
        val campsites = FakeCampsiteRepository(initial = listOf(campsite))
        val control = controller(campsites = campsites)
        assertEquals(4.0, control.state.value.campsite?.averageRating)

        // The server-side updateRatingStats write lands like any other change.
        campsites.changeElsewhere(campsite.copy(ratingCount = 1, ratingSum = 5))
        assertEquals(5.0, control.state.value.campsite?.averageRating)
    }

    @Test fun `hasActiveLottery is true when an open lottery covers the campsite`() {
        val control = controller(lotteries = FakeLotteryRepository(initial = listOf(lottery(LotteryStatus.OPEN))))
        assertTrue(control.state.value.hasActiveLottery)
    }

    @Test fun `hasActiveLottery is false once the lottery is drawn`() {
        val control = controller(lotteries = FakeLotteryRepository(initial = listOf(lottery(LotteryStatus.DRAWN))))
        assertFalse(control.state.value.hasActiveLottery)
    }

    @Test fun `hasActiveReservation is true when a reservation hasnt checked out`() {
        val control = controller(reservations = FakeReservationRepository(
            initial = listOf(reservation(checkOut = LocalDate.now().plusDays(5))),
        ))
        assertTrue(control.state.value.hasActiveReservation)
    }

    @Test fun `hasActiveReservation is false once the stay is over`() {
        val control = controller(reservations = FakeReservationRepository(
            initial = listOf(reservation(checkOut = LocalDate.now().minusDays(1))),
        ))
        assertFalse(control.state.value.hasActiveReservation)
    }

    @Test fun `removing the campsite deletes it and reports success`() {
        val campsites = FakeCampsiteRepository(initial = listOf(campsite))
        val control = controller(campsites = campsites)
        control.onRemoveCampsiteClicked()
        assertTrue(control.state.value.confirmingCampsiteRemoval)

        control.onRemoveCampsiteConfirmed()

        assertFalse(control.state.value.removingCampsite)
        assertTrue(control.state.value.campsiteRemoved)
        assertFalse(control.state.value.confirmingCampsiteRemoval)
    }

    @Test fun `removal proceeds even with an active lottery or reservation`() {
        val campsites = FakeCampsiteRepository(initial = listOf(campsite))
        val control = controller(
            campsites = campsites,
            lotteries = FakeLotteryRepository(initial = listOf(lottery(LotteryStatus.OPEN))),
        )
        control.onRemoveCampsiteClicked()
        control.onRemoveCampsiteConfirmed()

        assertTrue(control.state.value.campsiteRemoved)
    }

    @Test fun `dismissing the campsite removal confirmation removes nothing`() {
        val campsites = FakeCampsiteRepository(initial = listOf(campsite))
        val control = controller(campsites = campsites)
        control.onRemoveCampsiteClicked()
        control.onRemoveCampsiteDismissed()

        assertFalse(control.state.value.confirmingCampsiteRemoval)
        assertFalse(control.state.value.campsiteRemoved)
    }

    @Test fun `a failed warning load still shows the ratings and reviews`() {
        val offline = object : ReservationRepository by FakeReservationRepository() {
            override fun reservationsFor(campsiteId: String): Flow<List<Reservation>> =
                flow { throw IOException("Offline") }
        }
        val control = controller(reservations = offline)
        assertFalse(control.state.value.loadFailed)
        assertEquals(2, control.state.value.ratings.size)
        assertEquals(2, control.state.value.reviews.size)
        assertFalse(control.state.value.hasActiveReservation)
    }

    @Test fun `the confirmation stays open until the removal finishes`() {
        val base = FakeCampsiteRepository(initial = listOf(campsite))
        val gate = CompletableDeferred<Unit>()
        val slow = object : CampsiteRepository by base {
            override suspend fun delete(id: String) { gate.await(); base.delete(id) }
        }
        val control = controller(campsites = slow)
        control.onRemoveCampsiteClicked()
        control.onRemoveCampsiteConfirmed()

        assertTrue(control.state.value.confirmingCampsiteRemoval)
        assertTrue(control.state.value.removingCampsite)

        gate.complete(Unit)
        assertFalse(control.state.value.confirmingCampsiteRemoval)
        assertTrue(control.state.value.campsiteRemoved)
    }

    @Test fun `a failed campsite removal is reported`() {
        val campsites = FakeCampsiteRepository(initial = listOf(campsite))
        campsites.failSaves = true
        val control = controller(campsites = campsites)
        control.onRemoveCampsiteClicked()
        control.onRemoveCampsiteConfirmed()

        assertFalse(control.state.value.removingCampsite)
        assertFalse(control.state.value.campsiteRemoved)
        assertTrue(control.state.value.campsiteRemovalFailed)
    }
}
