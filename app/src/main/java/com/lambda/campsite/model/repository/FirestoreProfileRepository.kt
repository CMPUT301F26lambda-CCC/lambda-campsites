/*
 * Purpose: the Firestore version of ProfileRepository. It keeps this device's
 * profile at `profiles/{uid}` and is the model layer's only link to that
 * document.
 *
 * Outstanding issues:
 * - On a first launch, creating the profile replaces the whole document. If
 *   the push token is saved in the same moment, the create can wipe it.
 *   ProfileController.onPushTokenAvailable saves it again on every app
 *   start, which puts it back.
 * - Deleting a profile (US 01.08.01) has to sign the user out too, or
 *   currentProfile creates a new empty profile straight away. That story
 *   isn't built yet.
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
 * Flow 24 (#44): GLM 5.3 Flash (Z.ai), through OpenCode, helped Raghav Sethi
 * add the admins' all-profiles query and the single-profile listener for
 * US 03.05.01; human review is pending.
 */
package com.lambda.campsite.model.repository

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.QuerySnapshot
import com.lambda.campsite.model.Profile
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.tasks.await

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
 */
class FirestoreProfileRepository(
    private val auth: FirebaseAuth,
    firestore: FirebaseFirestore,
) : ProfileRepository {

    private val profiles = firestore.collection(COLLECTION)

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
        auth.signedInUserId().flatMapLatest { uid ->
            // INCLUDE also sends a snapshot when only its source changes, so we
            // hear when the server confirms there's no profile.
            profiles.document(uid).liveSnapshots(MetadataChanges.INCLUDE).mapNotNull { snapshot ->
                when {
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
     * Saves [profile] to `profiles/{deviceId}`, replacing what's there. Returns
     * once the server accepts it. Offline, the phone keeps the change and this
     * waits until the connection comes back.
     *
     * @throws com.google.firebase.firestore.FirebaseFirestoreException if the
     *   server refuses the write, for example when `firestore.rules` doesn't
     *   allow the change.
     */
    override suspend fun save(profile: Profile) {
        profiles.document(profile.deviceId).set(ProfileFields.toMap(profile)).await()
    }

    // Only admins may read every profile, so only the admin profile browse
    // screens call this. The unfiltered query is refused for everyone else.
    override fun allProfiles(): Flow<List<Profile>> =
        auth.signedInUserId().flatMapLatest {
            profiles.liveSnapshots().map { it.toProfiles() }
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

    private fun QuerySnapshot.toProfiles(): List<Profile> =
        documents.map { ProfileFields.fromMap(it.id, it.data.orEmpty()) }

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
        profiles.document(uid).update(ProfileFields.PUSH_TOKEN, token).await()
    }

    private companion object {
        const val COLLECTION = "profiles"
    }
}
