/*
 * Purpose: tests FirestoreProfileRepository against the Firestore emulator
 * (US 01.09.01, 01.10.01, 03.05.01): creating, saving and reading back a
 * profile, saving the push token on its own, and an admin listing every
 * profile.
 *
 * Outstanding issues: None known for profile-deletion recovery.
 *
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code, helped write
 * these tests in October 2026. It helped with the test cases, the coroutines
 * code and the Kotlin syntax. Sashreek Addanki reviewed them, ran them and
 * committed them.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, also helped
 * Sashreek Addanki add the push token tests, on November 1, 2026, and change
 * the one for a token saved before the profile exists, on November 2, 2026.
 * Sashreek Addanki reviewed them.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, also helped
 * Sashreek Addanki add the allProfiles tests, on November 28, 2026. Sashreek
 * Addanki reviewed them.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, also helped
 * Sashreek Addanki add the tests for a removed or banned profile's refused
 * delete (#217), on November 29, 2026. Sashreek Addanki reviewed them.
 */
package com.lambda.campsite.model.repository

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.firestore
import com.lambda.campsite.model.Profile
import com.lambda.campsite.model.CampsitePreferences
import com.lambda.campsite.model.Role
import com.lambda.campsite.testutil.FirestoreEmulator
import com.lambda.campsite.testutil.firestoreErrorFrom
import com.lambda.campsite.testutil.signInAsNewUser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Tests [FirestoreProfileRepository] against the Firestore emulator
 * (US 01.09.01). Each test signs in as a new user, so nothing from another
 * test is left in the phone's cache.
 *
 * Runs against the Firebase emulators. See `docs/testing.md`.
 */
@RunWith(AndroidJUnit4::class)
class FirestoreProfileRepositoryTest {

    private val firestore = Firebase.firestore
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val repository = FirestoreProfileRepository(Firebase.auth, firestore, context)
    private lateinit var uid: String

    @Before
    fun setUp() {
        FirestoreEmulator.clear()
        context.getSharedPreferences("profile_deletion", android.content.Context.MODE_PRIVATE)
            .edit().clear().commit()
        uid = runBlocking { signInAsNewUser() }
    }

    @Test
    fun firstLaunchCreatesAnEntrantProfile() {
        val profile = firstProfile { true }

        assertEquals(Profile(deviceId = uid, name = "", email = ""), profile)
        assertEquals(profile, profileOnServer())
    }

    @Test
    fun savedProfileReadsBackFromTheServer() {
        val created = firstProfile { true }
        val changed = created.copy(name = "Alex Kim", email = "alex@example.com").becomeOwner()

        runBlocking { withTimeout(TIMEOUT_MS) { repository.save(changed) } }

        assertEquals(changed, profileOnServer())
        assertEquals(changed, firstProfile { it == changed })
    }

    @Test
    fun emulatorSetupAcceptsNestedCampsitePreferences() {
        val choices = CampsitePreferences(locations = listOf("Banff"), typicalGuests = 2,
            minPrice = 40.0, maxPrice = 120.0, amenities = listOf("Showers"))
        val profile = Profile(deviceId = uid, name = "Guest", email = "guest@example.com",
            campsitePreferences = choices)

        FirestoreEmulator.setIgnoringRules("profiles/$uid", ProfileFields.toMap(profile))

        assertEquals(profile, profileOnServer())
    }

    @Test
    fun changeMadeElsewhereArrivesThroughTheFlow() {
        val created = firstProfile { true }
        val banned = created.copy(roles = setOf(Role.ENTRANT), ownerBanned = true)

        // Like an admin banning the owner role from another phone.
        FirestoreEmulator.setIgnoringRules("profiles/$uid", ProfileFields.toMap(banned))

        assertEquals(banned, firstProfile { it.ownerBanned })
    }

    @Test
    fun savingSomeoneElsesProfileThrows() {
        val someoneElse = Profile(deviceId = "someone-else", name = "Sam", email = "sam@example.com")

        val error = firestoreErrorFrom { repository.save(someoneElse) }

        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, error?.code)
    }

    @Test
    fun savingThePushTokenKeepsTheRestOfTheProfile() {
        val named = firstProfile { true }.copy(name = "Alex Kim", email = "alex@example.com")
        runBlocking { withTimeout(TIMEOUT_MS) { repository.save(named) } }

        runBlocking { withTimeout(TIMEOUT_MS) { repository.savePushToken("token-1") } }

        assertEquals(named.copy(pushToken = "token-1"), profileOnServer())
    }

    @Test
    fun savingThePushTokenBeforeTheProfileExistsDoesntCreateIt() {
        // Firebase can hand out the token before the first launch creates the
        // profile. A profile created by the token save would hold only the
        // token, and the profile rules would refuse every save after it.
        val error = firestoreErrorFrom { repository.savePushToken("token-1") }

        // The rules refuse an update to a profile that doesn't exist, before
        // Firestore gets as far as NOT_FOUND. Either way nothing is created.
        assertNotNull(error)
        assertEquals(Profile(deviceId = uid, name = "", email = ""), firstProfile { true })
    }

    @Test
    fun deletingProfileStartsNewUserWithoutRecreatingOldDocument() {
        val oldUid = uid
        firstProfile { true }

        runBlocking { withTimeout(TIMEOUT_MS) { repository.deleteCurrentProfile() } }
        val newProfile = firstProfile { it.deviceId != oldUid }

        assertNotEquals(oldUid, newProfile.deviceId)
        assertEquals("", newProfile.name)
        assertEquals(null, newProfile.policyVersionAgreed)
        assertFalse(FirestoreEmulator.existsIgnoringRules("profiles/$oldUid"))
    }

    @Test
    fun interruptedOfflineDeletionResumesWithoutRecreatingTheOldProfile() {
        val oldUid = uid
        firstProfile { true }
        val preferences = context.getSharedPreferences("profile_deletion", android.content.Context.MODE_PRIVATE)

        runBlocking {
            firestore.disableNetwork().await()
            try {
                // Simulate a process ending while Firestore has queued the delete.
                val interrupted = launch(Dispatchers.Default) { repository.deleteCurrentProfile() }
                withTimeout(TIMEOUT_MS) {
                    while (preferences.getString("pending_uid", null) != oldUid) delay(10)
                }
                interrupted.cancelAndJoin()

                val reopened = FirestoreProfileRepository(Firebase.auth, firestore, context)
                val firstVisibleProfile = async(Dispatchers.Default) { reopened.currentProfile().first() }
                val recovery = async(Dispatchers.Default) { reopened.resumePendingDeletion() }
                firestore.enableNetwork().await()
                withTimeout(TIMEOUT_MS) { recovery.await() }
                val newProfile = withTimeout(TIMEOUT_MS) { firstVisibleProfile.await() }

                assertNotEquals(oldUid, newProfile.deviceId)
                assertNull(preferences.getString("pending_uid", null))
            } finally {
                firestore.enableNetwork().await()
            }
        }
        assertFalse(FirestoreEmulator.existsIgnoringRules("profiles/$oldUid"))
    }

    @Test
    fun anAdminGetsEveryProfileSortedByName() {
        FirestoreEmulator.setIgnoringRules("profiles/$uid", ProfileFields.toMap(
            Profile(deviceId = uid, name = "Ada Admin", email = "", roles = setOf(Role.ENTRANT, Role.ADMIN))))
        FirestoreEmulator.setIgnoringRules("profiles/zed",
            ProfileFields.toMap(Profile(deviceId = "zed", name = "Zed Owner", email = "")))
        FirestoreEmulator.setIgnoringRules("profiles/bea",
            ProfileFields.toMap(Profile(deviceId = "bea", name = "bea entrant", email = "")))
        val expected = listOf("Ada Admin", "bea entrant", "Zed Owner")

        // The phone's cache can still hold profiles from earlier tests, so
        // wait for the server's list.
        val all = runBlocking {
            withTimeout(TIMEOUT_MS) { repository.allProfiles().first { list -> list.map { it.name } == expected } }
        }

        assertEquals(listOf(uid, "bea", "zed"), all.map { it.deviceId })
    }

    @Test
    fun anEntrantCantListEveryProfile() {
        firstProfile { true }

        // Collect until the flow ends, since the phone's cache can send a
        // list first and the server's refusal after it.
        val error = firestoreErrorFrom { repository.allProfiles().collect { } }

        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, error?.code)
    }

    @Test
    fun adminCanRemoveAnotherProfileWithoutDeletingItsGuard() {
        FirestoreEmulator.setIgnoringRules("profiles/$uid", ProfileFields.toMap(
            Profile(uid, "Ada Admin", "", roles = setOf(Role.ENTRANT, Role.ADMIN))))
        val target = Profile("target", "Avery Stone", "avery@example.com")
        FirestoreEmulator.setIgnoringRules("profiles/target", ProfileFields.toMap(target))

        runBlocking { withTimeout(TIMEOUT_MS) { repository.removeProfile("target") } }

        val saved = runBlocking {
            firestore.document("profiles/target").get(Source.SERVER).await()
        }
        assertEquals(true, saved.getBoolean(ProfileFields.REMOVED))
        assertEquals(true, FirestoreEmulator.existsIgnoringRules("profiles/target"))
    }

    @Test
    fun adminBanRemovesOnlyTheOwnerRoleAndKeepsEntrantAccess() {
        FirestoreEmulator.setIgnoringRules("profiles/$uid", ProfileFields.toMap(
            Profile(uid, "Ada Admin", "", roles = setOf(Role.ENTRANT, Role.ADMIN))))
        val target = Profile("target", "Avery Stone", "avery@example.com",
            roles = setOf(Role.ENTRANT, Role.OWNER))
        FirestoreEmulator.setIgnoringRules("profiles/target", ProfileFields.toMap(target))

        runBlocking { withTimeout(TIMEOUT_MS) { repository.banOwner("target") } }

        val saved = runBlocking {
            firestore.document("profiles/target").get(Source.SERVER).await()
        }
        assertEquals(true, saved.getBoolean(ProfileFields.OWNER_BANNED))
        assertEquals(listOf("ENTRANT"), saved.get(ProfileFields.ROLES))
        assertEquals("Avery Stone", saved.getString(ProfileFields.NAME))
    }

    /** The first profile from [FirestoreProfileRepository.currentProfile] that matches [predicate]. */
    @Test
    fun aBannedOwnersRefusedDeleteKeepsTheProfileLoading() {
        val banned = Profile(deviceId = uid, name = "Sam Lee", email = "sam@example.com", ownerBanned = true)
        FirestoreEmulator.setIgnoringRules("profiles/$uid", ProfileFields.toMap(banned))

        val error = firestoreErrorFrom { repository.deleteCurrentProfile() }

        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, error?.code)
        // The pending deletion was cleared, so the profile still loads.
        assertEquals(banned, firstProfile { it.ownerBanned })
    }

    @Test
    fun aRefusedDeleteLeftPendingDoesntBlockTheNextLaunch() {
        val removed = Profile(deviceId = uid, name = "", email = "", removed = true)
        FirestoreEmulator.setIgnoringRules("profiles/$uid", ProfileFields.toMap(removed))
        // Like an app that was closed after a refused delete, before this fix.
        context.getSharedPreferences("profile_deletion", android.content.Context.MODE_PRIVATE)
            .edit().putString("pending_uid", uid).commit()

        runBlocking { withTimeout(TIMEOUT_MS) { repository.resumePendingDeletion() } }

        assertEquals(removed, firstProfile { it.removed })
    }

    private fun firstProfile(predicate: (Profile) -> Boolean): Profile = runBlocking {
        withTimeout(TIMEOUT_MS) { repository.currentProfile().first(predicate) }
    }

    /** The profile as the server has it, skipping the phone's cache. */
    private fun profileOnServer(): Profile = runBlocking {
        val snapshot = firestore.document("profiles/$uid").get(Source.SERVER).await()
        ProfileFields.fromMap(uid, snapshot.data.orEmpty())
    }

    private companion object {
        const val TIMEOUT_MS = 10_000L
    }
}
