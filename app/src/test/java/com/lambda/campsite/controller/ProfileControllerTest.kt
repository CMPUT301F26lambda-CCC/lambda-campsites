/*
 * Purpose: unit tests for ProfileController (US 01.10.01, 03.07.01,
 * 03.11.01). They run against FakeProfileRepository, so they need no
 * Firebase.
 *
 * Outstanding issues: None known.
 *
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code, helped write
 * these tests in October 2026. It helped with the test cases and the JUnit,
 * coroutines and Kotlin syntax. It also helped add the load error test when
 * the profile moved to Firestore. Sashreek Addanki reviewed them, ran them and
 * committed them.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, also helped
 * Sashreek Addanki add the push token tests, on November 1, 2026. Sashreek
 * Addanki reviewed them.
 * AI use: GPT-6 (OpenAI), used through the ChatGPT website, helped write
 * the two first-launch controller tests in November 2026. It helped with
 * structuring the test cases and testing the SAVE_FAILED
 * error when saving the profile fails. Harmanjoth Kaur reviewed and tested
 * the changes.
 */
package com.lambda.campsite.controller

import com.lambda.campsite.model.Profile
import com.lambda.campsite.model.CampsitePreferences
import com.lambda.campsite.model.Role
import com.lambda.campsite.model.repository.FakeProfileRepository
import com.lambda.campsite.testutil.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Tests for [ProfileController]: switching roles, becoming an owner and
 * saving the push token (US 01.10.01, US 03.07.01, US 03.11.01).
 */
class ProfileControllerTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val entrant = Profile(deviceId = "device-1", name = "Jordan Lee", email = "jordan@example.com")
    private val owner = entrant.copy(roles = setOf(Role.ENTRANT, Role.OWNER))

    @Test
    fun `saving and clearing featured choices updates the profile`() {
        val repository = FakeProfileRepository(entrant)
        val controller = ProfileController(repository)
        val choices = CampsitePreferences(locations = listOf("Banff"), typicalGuests = 2)
        var saved = 0

        controller.onSaveCampsitePreferences(choices) { saved++ }
        assertEquals(choices, controller.state.value.profile?.campsitePreferences)
        controller.onSaveCampsitePreferences(CampsitePreferences()) { saved++ }
        assertEquals(CampsitePreferences(), controller.state.value.profile?.campsitePreferences)
        assertEquals(2, saved)
    }

    @Test
    fun `failed featured save leaves the old choices in place`() {
        val repository = FakeProfileRepository(entrant).apply { failSaves = true }
        val controller = ProfileController(repository)
        var saved = false

        controller.onSaveCampsitePreferences(CampsitePreferences(locations = listOf("Jasper"))) { saved = true }

        assertEquals(CampsitePreferences(), controller.state.value.profile?.campsitePreferences)
        assertEquals(ProfileError.SAVE_FAILED, controller.state.value.error)
        assertEquals(false, saved)
    }

    @Test
    fun `state shows the profile from the repository as an entrant`() {
        val controller = ProfileController(FakeProfileRepository(entrant))

        assertEquals(entrant, controller.state.value.profile)
        assertEquals(Role.ENTRANT, controller.state.value.activeRole)
    }

    @Test
    fun `startup finishes a pending deletion before loading a profile`() {
        val repository = FakeProfileRepository(entrant).apply { pendingDeletion = true }

        val controller = ProfileController(repository)

        assertEquals(1, repository.resumeCalls)
        assertEquals("new-user", controller.state.value.profile?.deviceId)
    }

    @Test
    fun `switching to a role the profile holds changes the active role`() {
        val controller = ProfileController(FakeProfileRepository(owner))

        controller.onSwitchRole(Role.OWNER)

        assertEquals(Role.OWNER, controller.state.value.activeRole)
        assertNull(controller.state.value.error)
    }

    @Test
    fun `switching to a role the profile lacks shows an error and keeps the role`() {
        val controller = ProfileController(FakeProfileRepository(entrant))

        controller.onSwitchRole(Role.ADMIN)

        assertEquals(Role.ENTRANT, controller.state.value.activeRole)
        assertEquals(ProfileError.ROLE_NOT_HELD, controller.state.value.error)
    }

    @Test
    fun `becoming an owner saves the role and switches to owner`() {
        val repository = FakeProfileRepository(entrant)
        val controller = ProfileController(repository)

        controller.onBecomeOwner()

        assertTrue(repository.saved.last().hasRole(Role.OWNER))
        assertEquals(Role.OWNER, controller.state.value.activeRole)
        assertTrue(controller.state.value.profile!!.hasRole(Role.OWNER))
    }

    @Test
    fun `a banned profile can't become an owner`() {
        val repository = FakeProfileRepository(entrant.copy(ownerBanned = true))
        val controller = ProfileController(repository)

        controller.onBecomeOwner()

        assertEquals(ProfileError.OWNER_BANNED, controller.state.value.error)
        assertTrue(repository.saved.isEmpty())
        assertEquals(Role.ENTRANT, controller.state.value.activeRole)
    }

    @Test
    fun `a removed profile cannot switch roles or write its old profile`() {
        val removed = owner.copy(removed = true)
        val repository = FakeProfileRepository(removed)
        val controller = ProfileController(repository)

        controller.onSwitchRole(Role.OWNER)
        controller.onRoleSelected(Role.OWNER)
        controller.onBecomeOwner()
        controller.onSaveProfile("New name", removed.email, "")
        controller.onPushTokenAvailable("new-token")

        assertEquals(Role.ENTRANT, controller.state.value.activeRole)
        assertTrue(repository.saved.isEmpty())
        assertTrue(repository.savedPushTokens.isEmpty())
    }

    @Test
    fun `a failed save shows an error and stays an entrant`() {
        val repository = FakeProfileRepository(entrant).apply { failSaves = true }
        val controller = ProfileController(repository)

        controller.onBecomeOwner()

        assertEquals(ProfileError.SAVE_FAILED, controller.state.value.error)
        assertEquals(Role.ENTRANT, controller.state.value.activeRole)
    }

    @Test
    fun `losing the active role goes back to entrant`() {
        val repository = FakeProfileRepository(owner)
        val controller = ProfileController(repository)
        controller.onSwitchRole(Role.OWNER)

        repository.changeElsewhere(owner.copy(roles = setOf(Role.ENTRANT), ownerBanned = true))

        assertEquals(Role.ENTRANT, controller.state.value.activeRole)
    }

    @Test
    fun `a profile that fails to load shows an error`() {
        val repository = FakeProfileRepository(entrant).apply { failLoads = true }

        val controller = ProfileController(repository)

        assertNull(controller.state.value.profile)
        assertEquals(ProfileError.LOAD_FAILED, controller.state.value.error)
    }

    @Test
    fun `a push token the profile doesn't have yet is saved`() {
        val repository = FakeProfileRepository(entrant)
        val controller = ProfileController(repository)

        controller.onPushTokenAvailable("token-1")

        assertEquals(listOf("token-1"), repository.savedPushTokens)
    }

    @Test
    fun `a push token the profile already has isn't saved again`() {
        val repository = FakeProfileRepository(entrant.copy(pushToken = "token-1"))
        val controller = ProfileController(repository)

        controller.onPushTokenAvailable("token-1")

        assertTrue(repository.savedPushTokens.isEmpty())
    }

    @Test
    fun `the current push token is saved again for the new profile after deletion`() {
        val repository = FakeProfileRepository(entrant.copy(pushToken = "token-1"))
        val controller = ProfileController(repository)
        controller.onPushTokenAvailable("token-1", entrant.deviceId)

        controller.onDeleteProfile()
        controller.onPushTokenAvailable("token-1", "new-user")

        assertEquals("new-user", controller.state.value.profile?.deviceId)
        assertEquals(listOf("token-1"), repository.savedPushTokens)
        assertEquals("token-1", controller.state.value.profile?.pushToken)
    }

    @Test
    fun `a delayed token result for the deleted UID does not update the new profile`() {
        val repository = FakeProfileRepository(entrant)
        val controller = ProfileController(repository)
        controller.onDeleteProfile()

        controller.onPushTokenAvailable("old-token", entrant.deviceId)

        assertTrue(repository.savedPushTokens.isEmpty())
    }

    @Test
    fun `onboarding keeps the token if its separate update has not completed`() {
        val repository = FakeProfileRepository(entrant).apply { failPushTokenSaves = true }
        val controller = ProfileController(repository)
        controller.onPushTokenAvailable("token-1", entrant.deviceId)
        repository.failPushTokenSaves = false

        controller.onFinishFirstLaunch("Alex Smith")

        assertEquals("token-1", repository.saved.last().pushToken)
    }

    @Test
    fun `a failed push token save shows no error`() {
        val repository = FakeProfileRepository(entrant).apply { failSaves = true }
        val controller = ProfileController(repository)

        controller.onPushTokenAvailable("token-1")

        assertNull(controller.state.value.error)
    }

    @Test
    fun `onErrorShown clears the error`() {
        val controller = ProfileController(FakeProfileRepository(entrant))
        controller.onSwitchRole(Role.ADMIN)

        controller.onErrorShown()

        assertNull(controller.state.value.error)
    }

    @Test
    fun `finishing first launch saves the name and policy version`() {
        val repository = FakeProfileRepository(entrant)
        val controller = ProfileController(repository)

        controller.onFinishFirstLaunch("  Alex Smith  ")

        assertEquals("Alex Smith", repository.saved.last().name)
        assertEquals(1, repository.saved.last().policyVersionAgreed)
    }

    @Test
    fun `finishing first launch shows SAVE_FAILED when the save fails`() {
        val repository = FakeProfileRepository(entrant).apply {
            failSaves = true
        }
        val controller = ProfileController(repository)

        controller.onFinishFirstLaunch("Alex Smith")

        assertEquals(
            ProfileError.SAVE_FAILED,
            controller.state.value.error
        )
    }

    @Test
    fun `deleting a profile starts a new user profile`() {
        val repository = FakeProfileRepository(entrant)
        val controller = ProfileController(repository)

        controller.onDeleteProfile()

        assertEquals(1, repository.deleteCalls)
        assertEquals("new-user", controller.state.value.profile?.deviceId)
        assertNull(controller.state.value.profile?.policyVersionAgreed)
        assertNull(controller.state.value.error)
        assertTrue(!controller.state.value.isDeleting)
    }

    @Test
    fun `a failed deletion keeps the current profile and shows an error`() {
        val repository = FakeProfileRepository(entrant).apply { failDeletes = true }
        val controller = ProfileController(repository)

        controller.onDeleteProfile()

        assertEquals(1, repository.deleteCalls)
        assertEquals(entrant, controller.state.value.profile)
        assertEquals(ProfileError.DELETE_FAILED, controller.state.value.error)
        assertTrue(!controller.state.value.isDeleting)
    }

    @Test
    fun `a new sign-in failure after deletion clears the old profile`() {
        val repository = FakeProfileRepository(entrant).apply { failNewSignIn = true }
        val controller = ProfileController(repository)

        controller.onDeleteProfile()

        assertEquals(1, repository.deleteCalls)
        assertNull(controller.state.value.profile)
        assertEquals(ProfileError.LOAD_FAILED, controller.state.value.error)
    }
}
