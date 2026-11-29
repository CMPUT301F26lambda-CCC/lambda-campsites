/*
 * Purpose: Tests the admin's all-profiles list and its retry.
 * Outstanding issues: None known.
 * AI use: GLM 5.3 Flash (Z.ai), through OpenCode, helped Raghav Sethi write
 * this Flow 24 list controller test, following AdminCampsiteListControllerTest;
 * human review is pending.
 */
package com.lambda.campsite.controller

import com.lambda.campsite.model.Profile
import com.lambda.campsite.model.Role
import com.lambda.campsite.model.repository.FakeProfileRepository
import com.lambda.campsite.model.repository.ProfileRepository
import com.lambda.campsite.testutil.MainDispatcherRule
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Controller tests for the admin profile list feeding US 03.05.01. */
class AdminProfileListControllerTest {
    @get:Rule val dispatcher = MainDispatcherRule()

    private val entrant = Profile("device-1", "Jordan Lee", "jordan@example.com")
    private val owner = Profile("device-2", "Avery Stone", "avery@example.com",
        roles = setOf(Role.ENTRANT, Role.OWNER))
    private val admin = Profile("device-3", "Sam Rhee", "sam@example.com",
        roles = setOf(Role.ENTRANT, Role.ADMIN))

    @Test fun `lists every profile live`() {
        val repository = FakeProfileRepository(entrant)
        repository.changeDirectoryElsewhere(listOf(entrant, owner))
        val control = AdminProfileListController(repository)

        // Sorted by name: Avery Stone, then Jordan Lee.
        assertEquals(listOf(owner.deviceId, entrant.deviceId),
            control.state.value.profiles.map { it.deviceId })
        assertFalse(control.state.value.isLoading)

        // A new profile arrives from the live listener on its own (US 03.05.01).
        repository.changeDirectoryElsewhere(listOf(entrant, owner, admin))
        assertEquals(listOf(owner.deviceId, entrant.deviceId, admin.deviceId),
            control.state.value.profiles.map { it.deviceId })
    }

    @Test fun `sorts the list by name so it holds still`() {
        val repository = FakeProfileRepository(admin)
        repository.changeDirectoryElsewhere(listOf(admin, entrant, owner))
        val control = AdminProfileListController(repository)

        assertEquals(listOf("Avery Stone", "Jordan Lee", "Sam Rhee"),
            control.state.value.profiles.map { it.name })
    }

    @Test fun `a load failure is reported and a retry recovers`() {
        val base = FakeProfileRepository(entrant)
        var failing = true
        val repository = object : ProfileRepository by base {
            override fun allProfiles(): Flow<List<Profile>> = flow {
                if (failing) throw IOException("Read refused")
                base.allProfiles().collect { emit(it) }
            }
        }
        val control = AdminProfileListController(repository)
        assertTrue(control.state.value.loadFailed)
        assertTrue(control.state.value.profiles.isEmpty())

        failing = false
        control.onRetry()
        assertEquals(listOf(entrant), control.state.value.profiles)
        assertFalse(control.state.value.loadFailed)
    }
}
