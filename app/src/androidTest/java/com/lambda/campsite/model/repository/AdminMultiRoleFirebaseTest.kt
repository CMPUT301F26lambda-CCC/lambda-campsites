/* Purpose: Verify one admin identity can own, enter, book and moderate (#203, #49).
 * Outstanding issues: No production services are exercised.
 * AI use: GPT-6 through Codex assisted Lalith Valluru with these local emulator tests. */
package com.lambda.campsite.model.repository

import androidx.test.platform.app.InstrumentationRegistry
import androidx.lifecycle.ViewModelStore
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.firestore
import com.lambda.campsite.controller.ProfileController
import com.lambda.campsite.controller.ProfileError
import com.lambda.campsite.model.*
import com.lambda.campsite.testutil.FirestoreEmulator
import com.lambda.campsite.testutil.signInAsNewUser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class AdminMultiRoleFirebaseTest {
    private val db get() = Firebase.firestore
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var uid: String

    @Before fun seed() {
        check(db.firestoreSettings.host == "10.0.2.2:8080")
        FirestoreEmulator.clear()
        uid = runBlocking { withTimeout(15_000) { signInAsNewUser() } }
        FirestoreEmulator.setIgnoringRules("profiles/$uid", ProfileFields.toMap(
            Profile(uid, "Multi Role Admin", "admin@example.com", roles = setOf(Role.ENTRANT, Role.ADMIN))))
        FirestoreEmulator.setIgnoringRules("profiles/other", ProfileFields.toMap(
            Profile("other", "Other Owner", "private@example.com", roles = setOf(Role.ENTRANT, Role.OWNER))))
    }

    @Test fun oneProfileRegistersAndManagesCampsiteJoinsAndBooksThenModerates() = runBlocking {
        withTimeout(60_000) {
            val repository = FirestoreProfileRepository(Firebase.auth, db, context)
            val store = ViewModelStore()
            val controller = withContext(Dispatchers.Main) {
                ProfileController(repository).also { store.put("profile", it) }
            }
            try {
                controller.state.first { it.profile != null }
                withContext(Dispatchers.Main) { controller.onRoleSelected(Role.OWNER) }
                controller.state.first { it.activeRole == Role.OWNER }
                val campsites = FirestoreCampsiteRepository(Firebase.auth, db)
                val own = Campsite("admin-owned", uid, "Admin's Camp", "Fictional AB",
                    maxOccupancy = 4, ownerName = "Multi Role Admin")
                campsites.save(own)
                campsites.save(own.copy(name = "Updated Admin Camp"))
                assertEquals("Updated Admin Camp", campsites.myCampsites().first { it.isNotEmpty() }.single().name)

                val other = Campsite("other-site", "other", "Entrant Demo Camp", "Fictional AB", maxOccupancy = 4,
                    ownerName = "Other Owner")
                FirestoreEmulator.setIgnoringRules("campsites/${other.id}", CampsiteFields.toMap(other))
                val start = LocalDate.now().plusMonths(1)
                val lottery = Lottery("other-lottery", "other", listOf("other"), "Demo Lottery", listOf(other.id),
                    Timestamp(Instant.now().minusSeconds(3600)), Timestamp(Instant.now().plusSeconds(3600)),
                    start, start.plusDays(10), numberOfWinners = 1, capacity = 10)
                FirestoreEmulator.setIgnoringRules("lotteries/${lottery.id}",
                    LotteryFields.toMap(lottery) + ("entryCount" to 0))
                FirestoreEmulator.setIgnoringRules("campsites/${other.id}/availability/calendar", mapOf(
                    "seasonStart" to start.toString(), "seasonEnd" to start.plusDays(30).toString(),
                    "bookedNights" to emptyList<String>()))

                withContext(Dispatchers.Main) { controller.onRoleSelected(Role.ENTRANT) }
                assertTrue(campsites.publishedCampsites().first { it.any { c -> c.id == other.id } }.any { it.id == other.id })
                val lotteries = FirestoreLotteryRepository(Firebase.auth, db)
                lotteries.join(lottery.id)
                assertEquals(EntryStatus.WAITING, lotteries.myEntries().first { it.isNotEmpty() }.single().status)
                lotteries.leave(lottery.id)
                lotteries.join(lottery.id)
                // The scheduled draw is outside Flow 23: seed its resulting win locally.
                FirestoreEmulator.setIgnoringRules("lotteries/${lottery.id}",
                    LotteryFields.toMap(lottery.copy(status = LotteryStatus.DRAWN)) + ("entryCount" to 1))
                FirestoreEmulator.setIgnoringRules("lotteries/${lottery.id}/entries/$uid",
                    LotteryEntryFields.toMap(LotteryEntry(lottery.id, uid, Timestamp.now(), status = EntryStatus.WON)))
                val reservations = FirestoreReservationRepository(Firebase.auth, db)
                val reservationId = reservations.book(lottery.id, other.id, start, start.plusDays(2), 2)
                assertEquals(uid, reservations.myReservations().first { it.any { r -> r.id == reservationId } }
                    .first { it.id == reservationId }.guestId)

                withContext(Dispatchers.Main) { controller.onRoleSelected(Role.ADMIN) }
                assertTrue(repository.allProfiles().first { it.any { p -> p.deviceId == "other" } }.any { it.deviceId == "other" })
                // Actual client delete is allowed by admin rules, regardless of the preceding modes.
                campsites.delete(other.id)
                assertFalse(FirestoreEmulator.existsIgnoringRules("campsites/${other.id}"))
                assertEquals(uid, Firebase.auth.currentUser!!.uid)
                val persisted = db.document("profiles/$uid").get(Source.SERVER).await()
                assertEquals(Role.entries.map { it.name }.toSet(), (persisted.get("roles") as List<*>).toSet())
                assertTrue(FirestoreProfileRepository(Firebase.auth, db, context).currentProfile().first().hasRole(Role.ADMIN))
            } finally { withContext(Dispatchers.Main) { store.clear() } }
        }
    }

    @Test fun ordinaryProfileCannotAcquireAdminThroughRoleSelectionOrDirectWrite() = runBlocking {
        withTimeout(30_000) {
            FirestoreEmulator.setIgnoringRules("profiles/$uid", ProfileFields.toMap(Profile(uid, "Entrant", "guest@example.com")))
            val repository = FirestoreProfileRepository(Firebase.auth, db, context)
            val store = ViewModelStore()
            val controller = withContext(Dispatchers.Main) {
                ProfileController(repository).also { store.put("profile", it) }
            }
            try {
                controller.state.first { it.profile != null }
                withContext(Dispatchers.Main) { controller.onRoleSelected(Role.ADMIN) }
                assertEquals(ProfileError.ROLE_NOT_HELD, controller.state.value.error)
                val error = com.lambda.campsite.testutil.firestoreErrorFrom {
                    db.document("profiles/$uid").update("roles", listOf("ENTRANT", "ADMIN")).await()
                }
                assertEquals(com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED, error?.code)
                // A rejected Firestore write is first applied optimistically in the local cache.
                // Wait for its rollback before inspecting the listening controller.
                controller.state.first { it.profile?.hasRole(Role.ADMIN) == false }
                val stored = db.document("profiles/$uid").get(Source.SERVER).await()
                assertFalse((stored.get("roles") as List<*>).contains("ADMIN"))
            } finally { withContext(Dispatchers.Main) { store.clear() } }
        }
    }

    @Test fun ownerAcquisitionKeepsAdminGrantedAfterACachedProfileWasRead() = runBlocking {
        withTimeout(30_000) {
            val repository = FirestoreProfileRepository(Firebase.auth, db, context)
            FirestoreEmulator.setIgnoringRules("profiles/$uid", ProfileFields.toMap(Profile(uid, "Before", "guest@example.com")))
            val cached = repository.currentProfile().first { it.name == "Before" }
            assertFalse(cached.hasRole(Role.ADMIN))
            FirestoreEmulator.setIgnoringRules("profiles/$uid", ProfileFields.toMap(
                cached.copy(name = "Edited elsewhere", roles = setOf(Role.ENTRANT, Role.ADMIN))))
            repository.addOwnerRole()
            repository.addOwnerRole() // Retrying the grant must be idempotent.
            val stored = db.document("profiles/$uid").get(Source.SERVER).await()
            assertEquals("Edited elsewhere", stored.getString("name"))
            assertEquals(Role.entries.map { it.name }.toSet(), (stored.get("roles") as List<*>).toSet())
        }
    }

    @Test fun ownerAcquisitionCannotOverrideABanOrRecreateAMissingProfile() = runBlocking {
        withTimeout(30_000) {
            val repository = FirestoreProfileRepository(Firebase.auth, db, context)
            FirestoreEmulator.setIgnoringRules("profiles/$uid", ProfileFields.toMap(
                Profile(uid, "Banned Admin", "admin@example.com", roles = setOf(Role.ENTRANT, Role.ADMIN), ownerBanned = true)))
            val banned = com.lambda.campsite.testutil.firestoreErrorFrom { repository.addOwnerRole() }
            assertEquals(com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED, banned?.code)
            FirestoreEmulator.deleteIgnoringRules("profiles/$uid")
            val missing = com.lambda.campsite.testutil.firestoreErrorFrom { repository.addOwnerRole() }
            assertNotNull(missing)
            assertFalse(FirestoreEmulator.existsIgnoringRules("profiles/$uid"))
        }
    }
}
