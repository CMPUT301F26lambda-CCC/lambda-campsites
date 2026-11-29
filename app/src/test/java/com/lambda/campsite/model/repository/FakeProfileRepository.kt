/*
 * Purpose: a ProfileRepository for unit tests. It keeps the profile in
 * memory, so controller tests run without Firebase, and can be told to fail
 * like an offline phone.
 *
 * Outstanding issues: None known.
 *
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code, helped write
 * this file in October 2026. It helped with the Kotlin code, syntax and KDoc.
 * It also helped add failLoads when the profile moved to Firestore. Sashreek
 * Addanki reviewed it and committed it.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, also helped
 * Sashreek Addanki add savePushToken, on November 1, 2026. Sashreek Addanki
 * reviewed it.
 *
 * Flow 24 (#44): GLM 5.3 Flash (Z.ai), through OpenCode, helped Raghav Sethi
 * add the profile directory behind allProfiles() and profile(); human review
 * is pending.
 */
package com.lambda.campsite.model.repository

import com.lambda.campsite.model.Profile
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * A [ProfileRepository] for unit tests. It keeps the profile in memory, records
 * every save, and can be told to fail like an offline phone would.
 *
 * It also keeps a directory of profiles for the admin browse screens, which
 * starts holding [initial] and can be changed with [changeDirectoryElsewhere].
 *
 * @param initial the profile to start with.
 */
class FakeProfileRepository(initial: Profile) : ProfileRepository {

    private val stored = MutableStateFlow(initial)
    private val directory = MutableStateFlow(listOf(initial))

    /** Every profile passed to [save], in order. */
    val saved = mutableListOf<Profile>()

    /** Every token passed to [savePushToken], in order. */
    val savedPushTokens = mutableListOf<String>()

    /** When `true`, [save] and [savePushToken] throw as if the phone were offline. */
    var failSaves = false

    /** When `true`, [currentProfile] fails as if Firestore refused to send the profile. */
    var failLoads = false

    /** When `true`, [allProfiles] and [profile] fail as if Firestore refused the read. */
    var failDirectoryLoads = false

    override fun currentProfile(): Flow<Profile> = flow {
        if (failLoads) throw IOException("Can't load")
        emitAll(stored)
    }

    override fun allProfiles(): Flow<List<Profile>> = flow {
        if (failDirectoryLoads) throw IOException("Can't load the profiles")
        emitAll(directory)
    }

    override fun profile(deviceId: String): Flow<Profile?> =
        allProfiles().map { profiles -> profiles.firstOrNull { it.deviceId == deviceId } }

    override suspend fun save(profile: Profile) {
        if (failSaves) throw IOException("Offline")
        saved += profile
        stored.value = profile
    }

    override suspend fun savePushToken(token: String) {
        if (failSaves) throw IOException("Offline")
        savedPushTokens += token
        stored.value = stored.value.copy(pushToken = token)
    }

    /** Changes the stored profile without a save, like an admin editing it elsewhere. */
    fun changeElsewhere(profile: Profile) {
        stored.value = profile
        directory.update { current ->
            current.filterNot { it.deviceId == profile.deviceId } + profile
        }
    }

    /** Replaces the profile directory without a save, like profiles changing elsewhere. */
    fun changeDirectoryElsewhere(profiles: List<Profile>) {
        directory.value = profiles
    }
}
