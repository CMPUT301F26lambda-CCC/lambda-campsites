/* Purpose: Verify Flow 23 role switching and moderation preservation (#203, #49).
 * Outstanding issues: None known for these controller cases.
 * AI use: GPT-6 through Codex assisted Lalith Valluru with these tests. */
package com.lambda.campsite.controller

import com.lambda.campsite.model.Profile
import com.lambda.campsite.model.Role
import com.lambda.campsite.model.repository.FakeProfileRepository
import com.lambda.campsite.testutil.MainDispatcherRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class AdminRoleSwitchTest {
    @get:Rule val dispatcher = MainDispatcherRule()
    private val admin = Profile("admin", "Admin", "admin@example.com",
        roles = setOf(Role.ENTRANT, Role.ADMIN))

    @Test fun `switching held roles never writes or removes admin`() {
        val original = admin.copy(roles = Role.entries.toSet())
        val repository = FakeProfileRepository(original)
        val controller = ProfileController(repository)
        repeat(3) {
            listOf(Role.ADMIN, Role.OWNER, Role.ENTRANT).forEach { role ->
                controller.onRoleSelected(role)
                assertEquals(role, controller.state.value.activeRole)
                assertEquals(original, controller.state.value.profile)
            }
        }
        assertTrue(repository.saved.isEmpty())
    }

    @Test fun `admin can become owner and return to moderation with the same profile`() {
        val repository = FakeProfileRepository(admin)
        val controller = ProfileController(repository)
        controller.onRoleSelected(Role.OWNER)
        assertEquals(Role.OWNER, controller.state.value.activeRole)
        assertEquals(Role.entries.toSet(), repository.saved.single().roles)
        controller.onRoleSelected(Role.ADMIN)
        assertEquals(Role.ADMIN, controller.state.value.activeRole)
        assertEquals(admin.deviceId, controller.state.value.profile!!.deviceId)
    }

    @Test fun `owner registration failure retains admin access`() {
        val repository = FakeProfileRepository(admin).apply { failSaves = true }
        val controller = ProfileController(repository)
        controller.onRoleSelected(Role.ADMIN)
        controller.onRoleSelected(Role.OWNER)
        assertEquals(ProfileError.SAVE_FAILED, controller.state.value.error)
        assertEquals(Role.ADMIN, controller.state.value.activeRole)
        assertEquals(admin, controller.state.value.profile)
    }

    @Test fun `ordinary user cannot select admin or gain it through owner registration`() {
        val repository = FakeProfileRepository(admin.copy(roles = setOf(Role.ENTRANT)))
        val controller = ProfileController(repository)
        controller.onRoleSelected(Role.ADMIN)
        assertEquals(ProfileError.ROLE_NOT_HELD, controller.state.value.error)
        assertTrue(repository.saved.isEmpty())
        controller.onRoleSelected(Role.OWNER)
        assertFalse(controller.state.value.profile!!.hasRole(Role.ADMIN))
    }

    @Test fun `missing entrant role does not trigger owner registration`() {
        val repository = FakeProfileRepository(admin.copy(roles = setOf(Role.ADMIN)))
        val controller = ProfileController(repository)
        controller.onRoleSelected(Role.ENTRANT)
        assertEquals(ProfileError.ROLE_NOT_HELD, controller.state.value.error)
        assertTrue(repository.saved.isEmpty())
    }

    @Test fun `owner ban is respected even if the stored roles still include owner`() {
        val repository = FakeProfileRepository(admin.copy(roles = Role.entries.toSet(), ownerBanned = true))
        val controller = ProfileController(repository)
        controller.onRoleSelected(Role.ADMIN)
        controller.onRoleSelected(Role.OWNER)
        assertEquals(Role.ADMIN, controller.state.value.activeRole)
        assertEquals(ProfileError.OWNER_BANNED, controller.state.value.error)
        assertTrue(repository.saved.isEmpty())
    }

    @Test fun `live owner ban leaves owner mode without taking away admin`() {
        val original = admin.copy(roles = Role.entries.toSet())
        val repository = FakeProfileRepository(original)
        val controller = ProfileController(repository)
        controller.onRoleSelected(Role.OWNER)
        repository.changeElsewhere(original.copy(ownerBanned = true))
        assertEquals(Role.ENTRANT, controller.state.value.activeRole)
        controller.onRoleSelected(Role.ADMIN)
        assertEquals(Role.ADMIN, controller.state.value.activeRole)
    }

    @Test fun `revoking admin while active removes access but retains owner`() {
        val original = admin.copy(roles = Role.entries.toSet())
        val repository = FakeProfileRepository(original)
        val controller = ProfileController(repository)
        controller.onRoleSelected(Role.ADMIN)
        repository.changeElsewhere(original.copy(roles = setOf(Role.ENTRANT, Role.OWNER)))
        assertEquals(Role.ENTRANT, controller.state.value.activeRole)
        controller.onRoleSelected(Role.ADMIN)
        assertEquals(ProfileError.ROLE_NOT_HELD, controller.state.value.error)
        controller.onRoleSelected(Role.OWNER)
        assertEquals(Role.OWNER, controller.state.value.activeRole)
    }
}
