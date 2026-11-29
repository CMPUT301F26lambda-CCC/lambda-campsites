// Flow 23 (#203): GPT-6 through Codex assisted Lalith Valluru with preserving roles during owner acquisition.
/*
 * Purpose: the Firestore version of ProfileRepository. It keeps this device's
 * profile at `profiles/{uid}` and is the model layer's only link to that
 * document.
 *
 * Outstanding issues:
 * - On a first launch, creating the profile replaces the whole document. If
 *   it wipes an in-flight push token update, MainActivity requests the
 *   current token again when the loaded profile has no token.
 * - The linked-data cleanup runs in a Cloud Function after deletion, so it
 *   may finish after the app has shown the new-user screen.
 *
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code, helped write
 * this file in October 2026. It helped with the Kotlin code, the Flow and
 * snapshot listener setup, syntax and KDoc. It also helped move the wait for
 * sign-in into AuthFlows.kt. Sashreek Addanki reviewed it and committed it.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, also helped
 * Sashreek Addanki add savePushToken, on November 1, 2026. Sashreek Addanki
 * reviewed it.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, also helped
 * Sashreek Addanki make savePushToken an update, so it can't create a
 * profile holding only the token, on November 2, 2026. Sashreek Addanki
 * reviewed it.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, also helped
 * Sashreek Addanki add allProfiles for the admin screens, on November 28,
 * 2026. Sashreek Addanki reviewed it.
 *
 * Flow 24 (#44): GLM 5.3 Flash (Z.ai), through OpenCode, helped Raghav Sethi
 * add the single-profile listener for US 03.05.01; human review is pending.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
 * Addanki clear the pending deletion when the rules refuse a removed or
 * banned profile's delete (#217), on November 29, 2026. Sashreek Addanki
 * reviewed it.
 */
package com.lambda.campsite.model.repository

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.QuerySnapshot
import com.lambda.campsite.model.Profile
import com.lambda.campsite.model.CampsitePreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.tasks.await
import com.google.firebase.firestore.FirebaseFirestoreException

/**
 * Keeps this device's profile in Firestore at `profiles/{uid}`, where `uid` is
 * the install's Firebase Auth user ID (US 01.09.01). [ProfileFields] decides
 * how the profile is stored.
 *
 * The first time the app opens on a device there's no profile yet, so this
 * creates an entrant profile with an empty name and email. The profile stories
 * fill those in later.
 *
 * This is the one to copy when writing another Firestore repository.
 *
 * @param auth gives the signed-in user's ID. `LambdaApplication` signs in when
 *   the app starts.
 * @param firestore the database.
 * @param context stores a pending deletion across app restarts.
 */
class FirestoreProfileRepository(
    private val auth: FirebaseAuth,
    firestore: FirebaseFirestore,
    context: Context,
) : ProfileRepository {

    private val profiles = firestore.collection(COLLECTION)
    private val deletionPreferences = context.getSharedPreferences(DELETION_PREFERENCES, Context.MODE_PRIVATE)
    private val pendingDeletionId: String?
        get() = deletionPreferences.getString(PENDING_DELETION_ID, null)

    /**
     * Sends the profile once sign-in has finished and the profile has loaded,
     * then again every time it changes, on this phone or anywhere else, like
     * when an admin bans the owner role. Creates the profile first if this
     * device doesn't have one yet.
     *
     * Offline, it sends the copy saved on the phone. On a first launch with no
     * connection, it waits until the phone is back online.
     *
     * Deleting a profile (US 01.08.01) has to sign the user out too, or this
     * creates a new empty profile straight away.
     *
     * The flow ends with a `FirebaseFirestoreException` if Firestore refuses
     * to send the profile.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    override fun currentProfile(): Flow<Profile> =
        auth.userIdChanges().flatMapLatest { uid ->
            if (uid == null) return@flatMapLatest emptyFlow()
            // INCLUDE also sends a snapshot when only its source changes, so we
            // hear when the server confirms there's no profile.
            profiles.document(uid).liveSnapshots(MetadataChanges.INCLUDE).mapNotNull { snapshot ->
                when {
                    // The delete may still be queued if the app restarted offline.
                    pendingDeletionId == uid -> null
                    snapshot.exists() -> ProfileFields.fromMap(uid, snapshot.data.orEmpty())
                    // The phone's copy can be empty just because it hasn't loaded
                    // yet, so only create the profile when the server says so.
                    !snapshot.metadata.isFromCache -> {
                        save(Profile(deviceId = uid, name = "", email = ""))
                        null
                    }
                    else -> null
                }
            }
        }.distinctUntilChanged()

    /**
     * Sends every profile, sorted by name ignoring case, then again whenever
     * one changes. Only admins may list every profile, so for anyone else the
     * rules refuse the query and the flow ends with a
     * `FirebaseFirestoreException` (PERMISSION_DENIED).
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    override fun allProfiles(): Flow<List<Profile>> =
        auth.signedInUserId().flatMapLatest {
            profiles.liveSnapshots().map { snapshot ->
                snapshot.documents
                    .map { ProfileFields.fromMap(it.id, it.data.orEmpty()) }
                    .sortedBy { it.name.lowercase() }
            }
        }

    /**
     * Saves [profile] to `profiles/{deviceId}`, replacing what's there. Returns
     * once the server accepts it. Offline, the phone keeps the change and this
     * waits until the connection comes back.
     *
     * @throws com.google.firebase.firestore.FirebaseFirestoreException if the
     *   server refuses the write, for example when `firestore.rules` doesn't
     *   allow the change.
     */
    override suspend fun save(profile: Profile) {
        check(pendingDeletionId != profile.deviceId) { "This profile is being deleted." }
        profiles.document(profile.deviceId).set(ProfileFields.toMap(profile)).await()
    }

    /** Atomically adds Owner without overwriting Admin or concurrent profile edits (#203). */
    override suspend fun addOwnerRole() {
        val uid = auth.signedInUserId().first()
        check(pendingDeletionId != uid) { "This profile is being deleted." }
        // update refuses missing profiles; rules still enforce owner bans and removal.
        profiles.document(uid).update(ProfileFields.ROLES, FieldValue.arrayUnion("OWNER")).await()
    }

    /** Saves featured choices without replacing other profile fields. */
    override suspend fun saveCampsitePreferences(preferences: CampsitePreferences) {
        require(preferences.isValid()) { "Invalid campsite preferences." }
        val uid = auth.signedInUserId().first()
        check(pendingDeletionId != uid) { "This profile is being deleted." }
        profiles.document(uid).update(ProfileFields.CAMPSITE_PREFERENCES,
            ProfileFields.preferencesToMap(preferences)).await()
    }

    /**
     * Offline, it sends the copy saved on the phone. A profile the phone has
     * never loaded sends nothing until the phone is back online.
     */
    override fun profile(deviceId: String): Flow<Profile?> =
        auth.signedInUserId().flatMapLatest {
            profiles.document(deviceId).liveSnapshots(MetadataChanges.INCLUDE).transform { snapshot ->
                when {
                    snapshot.exists() -> emit(ProfileFields.fromMap(deviceId, snapshot.data.orEmpty()))
                    // The phone's copy can be empty just because it hasn't loaded
                    // yet, so only report "no such profile" when the server says so.
                    !snapshot.metadata.isFromCache -> emit(null)
                }
            }
        }.distinctUntilChanged()

    /** Marks another user's profile for cleanup without deleting its account guard. */
    override suspend fun removeProfile(deviceId: String) {
        val adminId = auth.signedInUserId().first()
        require(deviceId.isNotBlank() && deviceId != adminId) { "Choose another profile to remove." }
        profiles.document(deviceId).update(ProfileFields.REMOVED, true).await()
    }

    /** Sets the permanent owner ban and removes Owner in one Firestore update. */
    override suspend fun banOwner(deviceId: String) {
        val adminId = auth.signedInUserId().first()
        require(deviceId.isNotBlank() && deviceId != adminId) { "Choose another owner to remove." }
        profiles.document(deviceId).update(mapOf(
            ProfileFields.OWNER_BANNED to true,
            ProfileFields.ROLES to FieldValue.arrayRemove("OWNER"),
        )).await()
    }

    /**
     * Saves [token] in the `pushToken` field of `profiles/{uid}`, changing
     * only that field (US 01.10.01). A profile change made at the same
     * moment, like the user saving their name, stays.
     *
     * It's an update, so it never creates the profile. Firebase can hand out
     * the token before the first launch creates the profile, and a profile
     * created here would hold nothing but the token, which [currentProfile]
     * would then never fill in. In that case this throws, and `MainActivity`
     * saves the token through `ProfileController.onPushTokenAvailable` once
     * the profile exists.
     *
     * Waits for sign-in first. Returns once the server accepts the token.
     * Offline, it waits until the connection comes back, like [save].
     *
     * @throws com.google.firebase.firestore.FirebaseFirestoreException if the
     *   profile doesn't exist yet, which the rules refuse as PERMISSION_DENIED,
     *   or if the server refuses the write for another reason.
     */
    override suspend fun savePushToken(token: String) {
        val uid = auth.signedInUserId().first()
        check(pendingDeletionId != uid) { "This profile is being deleted." }
        profiles.document(uid).update(ProfileFields.PUSH_TOKEN, token).await()
    }

    /** Finishes an interrupted deletion before the controller loads a profile. */
    override suspend fun resumePendingDeletion() {
        val pendingUid = pendingDeletionId ?: return
        val currentUid = auth.currentUser?.uid ?: auth.signedInUserId().first()
        if (currentUid == pendingUid) {
            try {
                finishDeletion(pendingUid)
            } catch (error: FirebaseFirestoreException) {
                // A removed or banned profile can't be deleted (#217). The
                // marker is cleared by now, so the profile loads as usual.
                if (error.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) throw error
            }
        } else {
            // The old delete was acknowledged before sign-out. A new sign-in
            // completed after the app was interrupted, so the marker is stale.
            clearPendingDeletion()
        }
    }

    /** Deletes the current profile before signing out, then signs in as a new user. */
    override suspend fun deleteCurrentProfile() {
        val uid = auth.signedInUserId().first()
        // commit() finishes before the delete is queued, so a process restart
        // cannot forget which profile must not be recreated.
        check(deletionPreferences.edit().putString(PENDING_DELETION_ID, uid).commit()) {
            "Could not save the pending profile deletion."
        }
        finishDeletion(uid)
    }

    private suspend fun finishDeletion(uid: String) {
        // Repeating a delete is safe if the first attempt was queued offline
        // or succeeded just before the app was interrupted.
        try {
            profiles.document(uid).delete().await()
        } catch (error: FirebaseFirestoreException) {
            // The rules refuse it once the profile is removed or its owner
            // role is banned (#217). The profile stays, so it isn't being
            // deleted any more, or every launch would retry and fail.
            if (error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) clearPendingDeletion()
            throw error
        }
        auth.signOut()
        try {
            auth.signInAnonymously().await()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            throw ProfileSignInException(error)
        }
        clearPendingDeletion()
    }

    private fun clearPendingDeletion() {
        check(deletionPreferences.edit().remove(PENDING_DELETION_ID).commit()) {
            "Could not clear the pending profile deletion."
        }
    }

    private companion object {
        const val COLLECTION = "profiles"
        const val PENDING_DELETION_ID = "pending_uid"
        const val DELETION_PREFERENCES = "profile_deletion"
    }
}
