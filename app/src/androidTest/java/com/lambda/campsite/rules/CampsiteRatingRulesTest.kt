/*
 * Purpose: Checks that only an entrant with a completed stay can rate a
 * campsite from 1 to 5 stars, that signed-in users can read the ratings, and
 * that only an admin can remove one (US 01.13.01, 03.09.01).
 * Outstanding issues: None known.
 * AI use: GLM 5.3 Flash (Z.ai), through OpenCode, helped Raghav Sethi write
 * these Flow 27 emulator tests, following CampsiteReviewRulesTest; human
 * review is pending.
 * Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
 * Addanki fix the admin removal test's expected count, on November 28, 2026.
 * Sashreek Addanki reviewed it.
 */
package com.lambda.campsite.rules

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.firestore
import com.lambda.campsite.model.Campsite
import com.lambda.campsite.model.Profile
import com.lambda.campsite.model.Reservation
import com.lambda.campsite.model.ReservationStatus
import com.lambda.campsite.model.repository.CampsiteFields
import com.lambda.campsite.model.repository.ProfileFields
import com.lambda.campsite.model.repository.RatingFields
import com.lambda.campsite.model.repository.ReservationFields
import com.lambda.campsite.testutil.FirestoreEmulator
import com.lambda.campsite.testutil.awaitSignIn
import com.lambda.campsite.testutil.firestoreErrorFrom
import com.lambda.campsite.testutil.signInAsNewUser
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Exercises the rating rules against the Firebase emulator (US 01.13.01, 03.09.01). */
@RunWith(AndroidJUnit4::class)
class CampsiteRatingRulesTest {
    private val ratings = Firebase.firestore.collection("campsites").document("site-1")
        .collection("ratings")
    private lateinit var uid: String

    @Before
    fun setUp() {
        FirestoreEmulator.clear()
        uid = runBlocking { awaitSignIn() }
        FirestoreEmulator.setIgnoringRules("profiles/$uid",
            ProfileFields.toMap(Profile(deviceId = uid, name = "Jordan Lee", email = "")))
        FirestoreEmulator.setIgnoringRules("campsites/site-1", CampsiteFields.toMap(
            Campsite("site-1", "owner-1", "Moose Lake Campsite", "Alberta")))
    }

    @Test
    fun completedGuestCanRateReplaceAndOthersCanRead() {
        stay("past", uid, "site-1", LocalDate.now().minusDays(2))

        val first = firestoreErrorFrom { ratings.document(uid).set(stars("past", 4)).await() }
        val second = firestoreErrorFrom { ratings.document(uid).set(stars("past", 5)).await() }
        assertNull(first)
        assertNull(second)
        val document = runBlocking { ratings.document(uid).get(Source.SERVER).await() }
        assertEquals(5L, document.getLong(RatingFields.STARS))

        // Someone else signed in can read the ratings but can't overwrite them.
        runBlocking { signInAsNewUser() }
        assertNull(firestoreErrorFrom { ratings.get(Source.SERVER).await() })
        assertDenied { ratings.document(uid).set(stars("past", 1)).await() }
    }

    @Test
    fun futureOrCancelledStayCannotBeRated() {
        stay("future", uid, "site-1", LocalDate.now().plusDays(5))
        stay("cancelled", uid, "site-1", LocalDate.now().minusDays(2),
            ReservationStatus.CANCELLED)

        assertDenied { ratings.document(uid).set(stars("future", 4)).await() }
        assertDenied { ratings.document(uid).set(stars("cancelled", 4)).await() }
    }

    @Test
    fun anotherGuestsStayOrAnotherCampsiteCannotBeUsed() {
        stay("theirs", "someone-else", "site-1", LocalDate.now().minusDays(2))
        stay("other-site", uid, "site-2", LocalDate.now().minusDays(2))

        assertDenied { ratings.document(uid).set(stars("theirs", 4)).await() }
        assertDenied { ratings.document(uid).set(stars("other-site", 4)).await() }
    }

    @Test
    fun starsOutsideOneToFiveAreRefused() {
        stay("past", uid, "site-1", LocalDate.now().minusDays(2))

        assertDenied { ratings.document(uid).set(stars("past", 0)).await() }
        assertDenied { ratings.document(uid).set(stars("past", 6)).await() }
        assertDenied { ratings.document(uid).set(mapOf("reservationId" to "past",
            "stars" to 4.5, "ratedAt" to FieldValue.serverTimestamp())).await() }
    }

    @Test
    fun guestCannotRateAsSomeoneElseOrForgeTheTimestamp() {
        stay("past", uid, "site-1", LocalDate.now().minusDays(2))

        assertDenied { ratings.document("someone-else").set(stars("past", 4)).await() }
        assertDenied { ratings.document(uid).set(mapOf("reservationId" to "past",
            "stars" to 4, "ratedAt" to Timestamp.now())).await() }
        assertDenied { ratings.document(uid).set(mapOf("reservationId" to "past",
            "stars" to 4, "ratedAt" to FieldValue.serverTimestamp(),
            "note" to "extra")).await() }
    }

    @Test
    fun ratingAfterCampsiteDeletionIsRejected() {
        stay("past", uid, "site-1", LocalDate.now().minusDays(2))
        FirestoreEmulator.deleteIgnoringRules("campsites/site-1")

        assertDenied { ratings.document(uid).set(stars("past", 4)).await() }
    }

    @Test
    fun adminCanRemoveARatingAndAViolatingRatingStopsBeingReadable() {
        stay("past", uid, "site-1", LocalDate.now().minusDays(2))
        FirestoreEmulator.setIgnoringRules("campsites/site-1/ratings/someone-else",
            mapOf("reservationId" to "past", "stars" to 2, "ratedAt" to Timestamp.now()))

        makeMeAdmin()
        assertNull(firestoreErrorFrom { ratings.document("someone-else").delete().await() })
        assertEquals(0, runBlocking { ratings.get(Source.SERVER).await().size() })
    }

    @Test
    fun nonAdminCannotRemoveARating() {
        stay("past", uid, "site-1", LocalDate.now().minusDays(2))
        FirestoreEmulator.setIgnoringRules("campsites/site-1/ratings/someone-else",
            mapOf("reservationId" to "past", "stars" to 2, "ratedAt" to Timestamp.now()))

        assertDenied { ratings.document("someone-else").delete().await() }
    }

    @Test
    fun removedAdminCannotRemoveARating() {
        stay("past", uid, "site-1", LocalDate.now().minusDays(2))
        FirestoreEmulator.setIgnoringRules("campsites/site-1/ratings/someone-else",
            mapOf("reservationId" to "past", "stars" to 2, "ratedAt" to Timestamp.now()))

        makeMeAdmin(removed = true)
        assertDenied { ratings.document("someone-else").delete().await() }
    }

    @Test
    fun adminCanReadAnUnpublishedCampsitesRatings() {
        FirestoreEmulator.setIgnoringRules("campsites/site-1", CampsiteFields.toMap(
            Campsite("site-1", "owner-1", "Moose Lake Campsite", "Alberta",
                published = false)))
        FirestoreEmulator.setIgnoringRules("campsites/site-1/ratings/someone-else",
            mapOf("reservationId" to "past", "stars" to 2, "ratedAt" to Timestamp.now()))

        makeMeAdmin()
        assertNull(firestoreErrorFrom { ratings.get(Source.SERVER).await() })
    }

    private fun stars(reservationId: String, value: Int) = mapOf(
        "reservationId" to reservationId, "stars" to value,
        "ratedAt" to FieldValue.serverTimestamp())

    private fun stay(id: String, guestId: String, campsiteId: String, checkOut: LocalDate,
        status: ReservationStatus = ReservationStatus.CONFIRMED) {
        val reservation = Reservation(id, guestId, "Jordan Lee", "owner-1", campsiteId,
            "Moose Lake Campsite", "lottery-1", checkOut.minusDays(2), checkOut, 2,
            Timestamp.now(), Timestamp.now(), status)
        FirestoreEmulator.setIgnoringRules("reservations/$id", ReservationFields.toMap(reservation))
    }

    private fun makeMeAdmin(removed: Boolean = false) {
        FirestoreEmulator.setIgnoringRules("profiles/$uid", mapOf(
            "name" to "Ada Admin", "roles" to listOf("ENTRANT", "ADMIN"),
            "removed" to removed))
    }

    private fun assertDenied(block: suspend () -> Unit) {
        val error = firestoreErrorFrom(block)
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, error?.code)
    }
}
