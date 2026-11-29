/*
 * Purpose: tests FirestoreCampsiteRatingRepository against the Firestore
 * emulator (US 01.13.01, #111): reading this device's own rating, ignoring
 * other people's, and rating again replacing it.
 *
 * Outstanding issues: None known.
 *
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code, helped write
 * this file on November 28, 2026, following CampsiteRatingRulesTest. It helped
 * with the test cases and the Kotlin code. Sashreek Addanki reviewed it.
 */
package com.lambda.campsite.model.repository

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.firestore
import com.lambda.campsite.model.Campsite
import com.lambda.campsite.model.Profile
import com.lambda.campsite.model.Reservation
import com.lambda.campsite.model.ReservationStatus
import com.lambda.campsite.testutil.FirestoreEmulator
import com.lambda.campsite.testutil.awaitSignIn
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Rates a campsite through the real repository, as a signed-in entrant with a
 * completed stay there, and reads the rating back with `myRating`.
 */
@RunWith(AndroidJUnit4::class)
class FirestoreCampsiteRatingRepositoryTest {

    private val repository = FirestoreCampsiteRatingRepository(Firebase.auth, Firebase.firestore)
    private lateinit var uid: String

    @Before
    fun setUp() {
        FirestoreEmulator.clear()
        uid = runBlocking { awaitSignIn() }
        FirestoreEmulator.setIgnoringRules("profiles/$uid",
            ProfileFields.toMap(Profile(deviceId = uid, name = "Jordan Lee", email = "")))
        FirestoreEmulator.setIgnoringRules("campsites/site-1", CampsiteFields.toMap(
            Campsite("site-1", "owner-1", "Moose Lake Campsite", "Alberta")))
        val checkOut = LocalDate.now().minusDays(2)
        FirestoreEmulator.setIgnoringRules("reservations/past", ReservationFields.toMap(
            Reservation("past", uid, "Jordan Lee", "owner-1", "site-1", "Moose Lake Campsite",
                "lottery-1", checkOut.minusDays(2), checkOut, 2, Timestamp.now(), Timestamp.now(),
                ReservationStatus.CONFIRMED)))
    }

    @Test
    fun myRatingIsNullBeforeIRate() = runBlocking {
        // The phone's cache can still hold a rating from an earlier test, so
        // wait for the server to say there's none.
        assertNull(withTimeout(10_000) { repository.myRating("site-1").first { it == null } })
    }

    @Test
    fun myRatingShowsMyStarsAndNotSomeoneElses() = runBlocking {
        FirestoreEmulator.setIgnoringRules("campsites/site-1/ratings/someone-else",
            mapOf("reservationId" to "theirs", "stars" to 1, "ratedAt" to Timestamp.now()))

        repository.rate("site-1", "past", 4)

        val mine = withTimeout(10_000) { repository.myRating("site-1").first { it != null } }
        assertEquals(uid, mine?.raterId)
        assertEquals(4, mine?.stars)
    }

    @Test
    fun ratingAgainReplacesMyStars() = runBlocking {
        repository.rate("site-1", "past", 4)
        repository.rate("site-1", "past", 2)

        val mine = withTimeout(10_000) { repository.myRating("site-1").first { it?.stars == 2 } }
        assertEquals(2, mine?.stars)
    }
}
