// Flow 23 (#203): GPT-6 through Codex assisted Lalith Valluru with preserving roles during owner acquisition.
/*
 * Purpose: the model layer's interface for loading and saving this device's
 * profile. Controllers depend on it instead of on Firestore (the repository
 * pattern), so unit tests can swap in FakeProfileRepository.
 *
 * Outstanding issues: None known.
 *
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code, helped write
 * this file in October 2026. It helped with the Kotlin code, syntax and KDoc.
 * It also helped update the KDoc when the profile moved to Firestore.
 * Sashreek Addanki reviewed it and committed it.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, also helped
 * Sashreek Addanki add savePushToken, on November 1, 2026, and say it never
 * creates the profile, on November 2, 2026. Sashreek Addanki reviewed it.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, also helped
 * Sashreek Addanki add allProfiles for the admin screens, on November 28,
 * 2026. Sashreek Addanki reviewed it.
 *
 * Flow 24 (#44): GLM 5.3 Flash (Z.ai), through OpenCode, helped Raghav Sethi
 * add profile() for the admin's profile details screen (US 03.05.01); human
 * review is pending.
 */
package com.lambda.campsite.model.repository

import com.lambda.campsite.model.Profile
import com.lambda.campsite.model.CampsitePreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

/** The old profile is gone, but Firebase could not start the replacement session. */
class ProfileSignInException(cause: Throwable) : Exception(cause)

/**
 * Loads and saves the profile for this device, and lists every profile for
 * the admin's browse screens.
 *
 * Controllers depend on this interface, never on a particular version of it.
 * The app uses [FirestoreProfileRepository], and unit tests use a fake.
 */
interface ProfileRepository {

    /**
     * The profile for this device. Sends nothing until it has loaded, then a new
     * value every time the profile changes.
     */
    fun currentProfile(): Flow<Profile>

    /**
     * Every profile, sorted by name, sent again whenever one changes. Admins
     * use it to browse profiles (US 03.05.01) and to show names instead of
     * IDs in the admin logs. The security rules refuse it for everyone but
     * admins, so only the admin screens call it.
     */
    fun allProfiles(): Flow<List<Profile>>

    /**
     * The profile with this [deviceId], sent again whenever it changes
     * (US 03.05.01). Sends `null` if there's no such profile. The security
     * rules let admins read any profile, and everyone their own, so the admin
     * profile details screen calls this.
     */
    fun profile(deviceId: String): Flow<Profile?>

    /**
     * Marks another user's profile as removed (US 03.02.01). The cleanup
     * function clears their personal data and related records. A small
     * tombstone remains so the same account cannot recreate its profile.
     */
    suspend fun removeProfile(deviceId: String)

    /**
     * Removes another user's Owner role and bans them from taking it again
     * (US 03.07.01). The cleanup function removes their campsites.
     */
    suspend fun banOwner(deviceId: String)

    /**
     * Saves [profile], replacing the stored one.
     *
     * @throws Exception if the profile can't be saved, for example when the phone is offline.
     */
    suspend fun save(profile: Profile)

    /** Updates only the featured choices on this device's profile (Flow 29). */
    suspend fun saveCampsitePreferences(preferences: CampsitePreferences) {
        save(currentProfile().first().copy(campsitePreferences = preferences))
    }

    /** Adds Owner while retaining the profile's other roles (Flow 23, #203).
     * Persistent repositories must update only the role field atomically.
     * This default supports the in-memory repositories used in controller/screen tests.
     */
    suspend fun addOwnerRole() { save(currentProfile().first().becomeOwner()) }

    /**
     * Saves [token] as this device's push token, changing only that field, so
     * it can't undo a profile change made at the same moment (US 01.10.01).
     * `sendPush` sends this device's pushes to it. It never creates the
     * profile, so it fails if the profile doesn't exist yet.
     *
     * @throws Exception if the token can't be saved, for example when the
     *   profile doesn't exist yet or the phone is offline.
     */
    suspend fun savePushToken(token: String)

    /** Completes a deletion left pending by a previous app process before loading a profile. */
    suspend fun resumePendingDeletion()

    /**
     * Deletes this user's profile and starts a new anonymous session
     * (US 01.08.01). The cleanup function removes linked data after the
     * profile document is deleted.
     *
     * @throws Exception if the profile could not be deleted.
     */
    suspend fun deleteCurrentProfile()
}
