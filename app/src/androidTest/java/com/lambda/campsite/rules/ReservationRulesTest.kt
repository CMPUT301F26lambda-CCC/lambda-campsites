/*
 * Purpose: tests the Firestore security rules for reservations against the
 * emulator (US 01.04.02, 01.04.03, 01.06.01, 01.07.01, 02.06.01, 02.07.01,
 * 02.08.01): who can read one, which queries are allowed, and booking,
 * cancelling, rejecting and declining.
 *
 * Outstanding issues: None known.
 *
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code, helped
 * Sashreek Addanki write these tests on November 2, 2026, following
 * CampsiteRulesTest. It helped with the test cases and the Kotlin syntax.
 * Sashreek Addanki reviewed them.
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
import com.lambda.campsite.model.EntryStatus
import com.lambda.campsite.model.Lottery
import com.lambda.campsite.model.LotteryEntry
import com.lambda.campsite.model.LotteryStatus
import com.lambda.campsite.model.Profile
import com.lambda.campsite.model.Reservation
import com.lambda.campsite.model.ReservationStatus
import com.lambda.campsite.model.Role
import com.lambda.campsite.model.repository.AvailabilityFields
import com.lambda.campsite.model.repository.CampsiteFields
import com.lambda.campsite.model.repository.LotteryEntryFields
import com.lambda.campsite.model.repository.LotteryFields
import com.lambda.campsite.model.repository.ProfileFields
import com.lambda.campsite.model.repository.ReservationFields
import com.lambda.campsite.testutil.FirestoreEmulator
import com.lambda.campsite.testutil.awaitSignIn
import com.lambda.campsite.testutil.firestoreErrorFrom
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Tests the security rules for `reservations/{reservationId}` (US 01.04.02,
 * 01.06.01, 02.06.01, 02.07.01), and the calendar and entry rules that go
 * with booking.
 *
 * The first tests check that normal use is allowed, so the rules aren't just
 * denying everything. The rest each try one thing a modified app might do and
 * expect a permission error.
 *
 * Runs against the Firebase emulators. See `docs/testing.md`.
 */
@RunWith(AndroidJUnit4::class)
class ReservationRulesTest {

    private val firestore = Firebase.firestore
    private val reservations = firestore.collection("reservations")
    private val calendar = firestore.document("campsites/campsite-1/availability/calendar")
    private lateinit var uid: String

    @Before
    fun setUp() {
        FirestoreEmulator.clear()
        uid = runBlocking { awaitSignIn() }
        // A winner, a campsite with a July season, and the drawn lottery they won.
        FirestoreEmulator.setIgnoringRules(
            "profiles/$uid",
            ProfileFields.toMap(Profile(deviceId = uid, name = "Jordan Lee", email = "")),
        )
        FirestoreEmulator.setIgnoringRules(
            "campsites/campsite-1",
            CampsiteFields.toMap(
                Campsite(id = "campsite-1", ownerId = "owner-1", name = "Moose Lake Campsite", location = "AB", maxOccupancy = 4),
            ),
        )
        FirestoreEmulator.setIgnoringRules("lotteries/lottery-1", LotteryFields.toMap(lottery()))
        setUpCalendar(bookedNights = emptyList())
        setUpEntry(EntryStatus.WON)
    }

    @Test
    fun guestCanReadTheirReservation() {
        setUpReservation("mine", guestId = uid)

        val error = firestoreErrorFrom { reservations.document("mine").get(Source.SERVER).await() }

        assertNull(error)
    }

    @Test
    fun adminCanReadSomeoneElsesReservation() {
        FirestoreEmulator.setIgnoringRules(
            "profiles/$uid",
            ProfileFields.toMap(Profile(deviceId = uid, name = "Jordan Lee", email = "", roles = setOf(Role.ENTRANT, Role.ADMIN))),
        )
        setUpReservation("theirs", guestId = "someone-else", ownerId = "another-owner")

        val error = firestoreErrorFrom { reservations.document("theirs").get(Source.SERVER).await() }

        assertNull(error)
    }

    @Test
    fun ownerCanReadAReservationAtTheirCampsite() {
        setUpReservation("atMine", ownerId = uid)

        val error = firestoreErrorFrom { reservations.document("atMine").get(Source.SERVER).await() }

        assertNull(error)
    }

    @Test
    fun userCanLookUpAReservationThatDoesntExist() {
        val error = firestoreErrorFrom { reservations.document("no-such-reservation").get(Source.SERVER).await() }

        assertNull(error)
    }

    @Test
    fun guestCanQueryTheirReservations() {
        setUpReservation("mine", guestId = uid)

        val error = firestoreErrorFrom {
            reservations.whereEqualTo(ReservationFields.GUEST_ID, uid).get(Source.SERVER).await()
        }

        assertNull(error)
    }

    @Test
    fun ownerCanQueryTheReservationsAtOneOfTheirCampsites() {
        setUpReservation("atMine", ownerId = uid)

        val error = firestoreErrorFrom {
            reservations
                .whereEqualTo(ReservationFields.CAMPSITE_ID, "campsite-1")
                .whereEqualTo(ReservationFields.OWNER_ID, uid)
                .get(Source.SERVER)
                .await()
        }

        assertNull(error)
    }

    @Test
    fun userCantReadSomeoneElsesReservation() {
        setUpReservation("theirs")

        val error = firestoreErrorFrom { reservations.document("theirs").get(Source.SERVER).await() }

        assertPermissionDenied(error)
    }

    @Test
    fun campsiteQueryWithoutTheOwnerFilterIsRefused() {
        setUpReservation("atMine", ownerId = uid)

        val error = firestoreErrorFrom {
            reservations.whereEqualTo(ReservationFields.CAMPSITE_ID, "campsite-1").get(Source.SERVER).await()
        }

        assertPermissionDenied(error)
    }

    @Test
    fun winnerCanBookAStay() {
        assertNull(book())
    }

    @Test
    fun bookingWithoutTakingTheNightsIsRefused() {
        assertPermissionDenied(book(takeNights = false))
    }

    @Test
    fun bookingWithoutUsingTheWinIsRefused() {
        assertPermissionDenied(book(useWin = false))
    }

    @Test
    fun bookingANightThatsAlreadyBookedIsRefused() {
        setUpCalendar(bookedNights = listOf("2027-07-03"))

        assertPermissionDenied(book(bookedBefore = listOf("2027-07-03")))
    }

    @Test
    fun takingFewerNightsThanTheStayIsRefused() {
        assertPermissionDenied(book(newNights = listOf("2027-07-02")))
    }

    @Test
    fun bookingWithoutAWinIsRefused() {
        setUpEntry(EntryStatus.WAITING)

        assertPermissionDenied(book())
    }

    @Test
    fun bookingForSomeoneElseIsRefused() {
        assertPermissionDenied(book(stay = stay().copy(guestId = "someone-else")))
    }

    @Test
    fun bookingMoreGuestsThanTheCampsiteHoldsIsRefused() {
        assertPermissionDenied(book(stay = stay().copy(guests = 5)))
    }

    @Test
    fun takingNightsWithoutAReservationIsRefused() {
        val error = firestoreErrorFrom {
            calendar.update(
                mapOf(
                    AvailabilityFields.BOOKED_NIGHTS to listOf("2027-07-02"),
                    AvailabilityFields.LAST_RESERVATION_ID to "made-up",
                ),
            ).await()
        }

        assertPermissionDenied(error)
    }

    @Test
    fun guestCanCancelTheirStay() {
        setUpBookedStay(guestId = uid)

        assertNull(change("stay", "CANCELLED"))
    }

    @Test
    fun ownerCanRejectAStayAtTheirCampsite() {
        FirestoreEmulator.setIgnoringRules(
            "profiles/$uid",
            ProfileFields.toMap(Profile(deviceId = uid, name = "Jordan Lee", email = "").becomeOwner()),
        )
        setUpBookedStay(ownerId = uid)

        assertNull(change("stay", "REJECTED"))
    }

    @Test
    fun cancellingWithoutFreeingTheNightsIsRefused() {
        setUpBookedStay(guestId = uid)

        assertPermissionDenied(change("stay", "CANCELLED", freeNights = false))
    }

    @Test
    fun freeingOnlySomeOfTheNightsIsRefused() {
        setUpBookedStay(guestId = uid)

        assertPermissionDenied(change("stay", "CANCELLED", nightsLeft = listOf("2027-07-03")))
    }

    @Test
    fun cancellingSomeoneElsesStayIsRefused() {
        setUpBookedStay()

        assertPermissionDenied(change("stay", "CANCELLED"))
    }

    @Test
    fun guestCantRejectTheirOwnStay() {
        setUpBookedStay(guestId = uid)

        assertPermissionDenied(change("stay", "REJECTED"))
    }

    @Test
    fun cancellingAStayThatsAlreadyCancelledIsRefused() {
        setUpBookedStay(guestId = uid, status = ReservationStatus.CANCELLED)

        assertPermissionDenied(change("stay", "CANCELLED"))
    }

    @Test
    fun cancellingAStayThatsOverIsRefused() {
        setUpReservation("stay", guestId = uid, checkIn = "2020-07-02", checkOut = "2020-07-04")
        setUpCalendar(bookedNights = listOf("2020-07-02", "2020-07-03"))

        assertPermissionDenied(change("stay", "CANCELLED"))
    }

    @Test
    fun winnerCanDeclineTheirWin() {
        assertNull(decline())
    }

    @Test
    fun decliningWithoutAWinIsRefused() {
        setUpEntry(EntryStatus.WAITING)

        assertPermissionDenied(decline())
    }

    @Test
    fun decliningSomeoneElsesWinIsRefused() {
        setUpEntry(EntryStatus.WON, entrantId = "someone-else")

        assertPermissionDenied(decline(entrantId = "someone-else"))
    }

    @Test
    fun decliningCantChangeAnythingElseOnTheEntry() {
        assertPermissionDenied(decline(alsoSet = mapOf(LotteryEntryFields.RESERVATION_ID to "made-up")))
    }

    private fun assertPermissionDenied(error: FirebaseFirestoreException?) {
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, error?.code)
    }

    /** Puts a reservation at `reservations/[id]`, skipping the rules. */
    private fun setUpReservation(
        id: String,
        guestId: String = "someone-else",
        ownerId: String = "another-owner",
        status: ReservationStatus = ReservationStatus.CONFIRMED,
        checkIn: String = "2027-07-02",
        checkOut: String = "2027-07-04",
    ) {
        val reservation = Reservation(
            id = id,
            guestId = guestId,
            guestName = "Jordan Lee",
            ownerId = ownerId,
            campsiteId = "campsite-1",
            campsiteName = "Moose Lake Campsite",
            lotteryId = "lottery-1",
            checkIn = LocalDate.parse(checkIn),
            checkOut = LocalDate.parse(checkOut),
            guests = 2,
            rulesAgreedAt = Timestamp(1_810_000_000, 0),
            createdAt = Timestamp(1_810_000_000, 0),
            status = status,
        )
        FirestoreEmulator.setIgnoringRules("reservations/$id", ReservationFields.toMap(reservation))
    }

    /** The stay the booking tests book: July 2 to 4 at campsite-1, with this user's win in lottery-1. */
    private fun stay() = Reservation(
        id = "booked",
        guestId = uid,
        guestName = "Jordan Lee",
        ownerId = "owner-1",
        campsiteId = "campsite-1",
        campsiteName = "Moose Lake Campsite",
        lotteryId = "lottery-1",
        checkIn = LocalDate.parse("2027-07-02"),
        checkOut = LocalDate.parse("2027-07-04"),
        guests = 2,
        rulesAgreedAt = Timestamp(0, 0),
        createdAt = Timestamp(0, 0),
    )

    /**
     * Books [stay] as one batch, the way the app's transaction writes it:
     * the reservation, the calendar with [newNights] added to [bookedBefore],
     * and the entry set to BOOKED. [takeNights] and [useWin] leave out the
     * calendar or the entry, so a test can break one part at a time.
     */
    private fun book(
        stay: Reservation = stay(),
        newNights: List<String> = listOf("2027-07-02", "2027-07-03"),
        bookedBefore: List<String> = emptyList(),
        takeNights: Boolean = true,
        useWin: Boolean = true,
    ): FirebaseFirestoreException? = firestoreErrorFrom {
        val batch = firestore.batch()
        batch.set(reservations.document(stay.id), ReservationFields.newReservationFields(stay))
        if (takeNights) {
            batch.update(
                calendar,
                mapOf(
                    AvailabilityFields.BOOKED_NIGHTS to (bookedBefore + newNights).distinct().sorted(),
                    AvailabilityFields.LAST_RESERVATION_ID to stay.id,
                ),
            )
        }
        if (useWin) {
            batch.update(
                firestore.document("lotteries/lottery-1/entries/$uid"),
                mapOf(LotteryEntryFields.STATUS to "BOOKED", LotteryEntryFields.RESERVATION_ID to stay.id),
            )
        }
        batch.commit().await()
    }

    /** A stay "stay" for July 2 to 4, with both nights held in the calendar. */
    private fun setUpBookedStay(
        guestId: String = "someone-else",
        ownerId: String = "another-owner",
        status: ReservationStatus = ReservationStatus.CONFIRMED,
    ) {
        setUpReservation("stay", guestId = guestId, ownerId = ownerId, status = status)
        setUpCalendar(bookedNights = listOf("2027-07-02", "2027-07-03"))
    }

    /**
     * Sets the reservation [id] to [status] as one batch, the way the app's
     * transaction writes it, leaving [nightsLeft] in the calendar.
     * [freeNights] leaves the calendar out, so a test can break that part.
     */
    private fun change(
        id: String,
        status: String,
        nightsLeft: List<String> = emptyList(),
        freeNights: Boolean = true,
    ): FirebaseFirestoreException? = firestoreErrorFrom {
        val batch = firestore.batch()
        batch.update(
            reservations.document(id),
            mapOf(ReservationFields.STATUS to status, ReservationFields.CANCELLED_AT to FieldValue.serverTimestamp()),
        )
        if (freeNights) {
            batch.update(
                calendar,
                mapOf(AvailabilityFields.BOOKED_NIGHTS to nightsLeft, AvailabilityFields.LAST_RESERVATION_ID to id),
            )
        }
        batch.commit().await()
    }

    /** Sets [entrantId]'s entry in lottery-1 to DECLINED, plus any fields in [alsoSet]. */
    private fun decline(
        entrantId: String = uid,
        alsoSet: Map<String, Any> = emptyMap(),
    ): FirebaseFirestoreException? = firestoreErrorFrom {
        firestore.document("lotteries/lottery-1/entries/$entrantId")
            .update(mapOf(LotteryEntryFields.STATUS to "DECLINED") + alsoSet)
            .await()
    }

    /** A drawn lottery for campsite-1 whose winners can stay between July 1 and 31. */
    private fun lottery() = Lottery(
        id = "lottery-1",
        ownerId = "owner-1",
        name = "Moose Lake, July 2027",
        campsiteIds = listOf("campsite-1"),
        registrationOpens = Timestamp(1_800_000_000, 0),
        registrationCloses = Timestamp(1_801_000_000, 0),
        stayStart = LocalDate.parse("2027-07-01"),
        stayEnd = LocalDate.parse("2027-07-31"),
        status = LotteryStatus.DRAWN,
    )

    private fun setUpCalendar(bookedNights: List<String>) {
        FirestoreEmulator.setIgnoringRules(
            "campsites/campsite-1/availability/calendar",
            mapOf("seasonStart" to "2027-06-01", "seasonEnd" to "2027-09-01", "bookedNights" to bookedNights),
        )
    }

    private fun setUpEntry(status: EntryStatus, entrantId: String = uid) {
        FirestoreEmulator.setIgnoringRules(
            "lotteries/lottery-1/entries/$entrantId",
            LotteryEntryFields.toMap(
                LotteryEntry(lotteryId = "lottery-1", entrantId = entrantId, joinedAt = Timestamp(1_800_500_000, 0), status = status),
            ),
        )
    }
}
