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
 * Flow 24 (#44): GLM 5.3 Flash (Z.ai), through OpenCode, helped Raghav Sethi
 * add allProfiles() and profile() for the admin's profile browse screens
 * (US 03.05.01); human review is pending.
 */
package com.lambda.campsite.model.repository

import com.lambda.campsite.model.Profile
import kotlinx.coroutines.flow.Flow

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
     * Every profile in the app, in no particular order, sent again whenever one
     * changes (US 03.05.01). The security rules refuse this query for everyone
     * but admins, so only the admin profile browse screens call it.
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
     * Saves [profile], replacing the stored one.
     *
     * @throws Exception if the profile can't be saved, for example when the phone is offline.
     */
    suspend fun save(profile: Profile)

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
}
