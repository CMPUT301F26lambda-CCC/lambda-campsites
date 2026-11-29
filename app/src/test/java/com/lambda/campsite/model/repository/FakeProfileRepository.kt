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
 * Claude Opus 5.5 (Anthropic), used through Claude Code, also helped
 * Sashreek Addanki add allProfiles and otherProfiles, on November 28, 2026.
 * Sashreek Addanki reviewed it.
 */
package com.lambda.campsite.model.repository

import com.lambda.campsite.model.Profile
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

/**
 * A [ProfileRepository] for unit tests. It keeps the profile in memory, records
 * every save, and can be told to fail like an offline phone would.
 *
 * @param initial the profile to start with.
 */
class FakeProfileRepository(initial: Profile) : ProfileRepository {

    private val stored = MutableStateFlow(initial)

    /** Every profile passed to [save], in order. */
    val saved = mutableListOf<Profile>()

    /** Every token passed to [savePushToken], in order. */
    val savedPushTokens = mutableListOf<String>()

    /** Number of profile deletions requested by the controller. */
    var deleteCalls = 0
        private set

    /** Simulates a deletion that must finish when the app opens again. */
    var pendingDeletion = false

    /** Number of startup recovery checks made by the controller. */
    var resumeCalls = 0
        private set

    /** When true, deletion fails without changing the stored profile. */
    var failDeletes = false

    /** When true, deletion works but starting the next anonymous user fails. */
    var failNewSignIn = false

    /** When `true`, [save] and [savePushToken] throw as if the phone were offline. */
    var failSaves = false

    /** When true, only saving the push token fails. */
    var failPushTokenSaves = false

    /** When `true`, [currentProfile] and [allProfiles] fail as if Firestore refused to send them. */
    var failLoads = false

    /** Everyone else's profiles, which [allProfiles] lists along with this device's. */
    val otherProfiles = MutableStateFlow<List<Profile>>(emptyList())

    override fun currentProfile(): Flow<Profile> = flow {
        if (failLoads) throw IOException("Can't load")
        emitAll(stored)
    }

    override fun allProfiles(): Flow<List<Profile>> = flow {
        if (failLoads) throw IOException("Can't load")
        emitAll(combine(stored, otherProfiles) { mine, others -> (others + mine).sortedBy { it.name.lowercase() } })
    }

    override suspend fun save(profile: Profile) {
        if (failSaves) throw IOException("Offline")
        saved += profile
        stored.value = profile
    }

    override suspend fun savePushToken(token: String) {
        if (failSaves || failPushTokenSaves) throw IOException("Offline")
        savedPushTokens += token
        stored.value = stored.value.copy(pushToken = token)
    }

    override suspend fun resumePendingDeletion() {
        resumeCalls++
        if (pendingDeletion) {
            pendingDeletion = false
            stored.value = Profile(deviceId = "new-user", name = "", email = "")
        }
    }

    override suspend fun deleteCurrentProfile() {
        deleteCalls++
        if (failDeletes) throw IOException("Offline")
        if (failNewSignIn) throw ProfileSignInException(IOException("Sign-in failed"))
        stored.value = Profile(deviceId = "new-user", name = "", email = "")
    }

    /** Changes the stored profile without a save, like an admin editing it elsewhere. */
    fun changeElsewhere(profile: Profile) {
        stored.value = profile
    }
}
