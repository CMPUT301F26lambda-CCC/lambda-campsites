/*
 * Purpose: Tests profile removal and owner bans from the admin details page.
 * Outstanding issues: None known.
 */
package com.lambda.campsite.controller

import com.lambda.campsite.model.Campsite
import com.lambda.campsite.model.Profile
import com.lambda.campsite.model.Role
import com.lambda.campsite.model.repository.FakeCampsiteRepository
import com.lambda.campsite.model.repository.FakeImageRepository
import com.lambda.campsite.model.repository.FakeProfileRepository
import com.lambda.campsite.testutil.MainDispatcherRule
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Controller tests for US 03.02.01 and US 03.07.01. */
class AdminProfileModerationControllerTest {
    @get:Rule val dispatcher = MainDispatcherRule()
    private val admin = Profile("admin", "Ada Admin", "ada@example.com",
        roles = setOf(Role.ENTRANT, Role.ADMIN))
    private val owner = Profile("owner", "Avery Stone", "avery@example.com",
        roles = setOf(Role.ENTRANT, Role.OWNER))

    private fun setup(): Triple<AdminProfileDetailsController, FakeProfileRepository,
        FakeCampsiteRepository> {
        val profiles = FakeProfileRepository(admin)
        profiles.changeDirectoryElsewhere(listOf(admin, owner))
        val campsites = FakeCampsiteRepository(initial = listOf(
            Campsite("one", "owner", "Aspen", "Alberta"),
            Campsite("two", "owner", "Birch", "Alberta"),
            Campsite("draft", "owner", "Cedar", "Alberta", published = false),
            Campsite("other", "someone-else", "Maple", "Alberta"),
        ))
        val control = AdminProfileDetailsController("owner", profiles,
            FakeImageRepository(), campsites)
        return Triple(control, profiles, campsites)
    }

    @Test fun `removal warns about published campsites then hides the profile from the list`() {
        val (control, profiles, _) = setup()
        assertEquals(2, control.state.value.activeCampsiteCount)
        control.onRemoveProfileRequested()
        assertEquals(AdminProfileAction.REMOVE_PROFILE, control.state.value.pendingAction)
        control.onActionConfirmed()

        assertTrue(control.state.value.profile?.removed == true)
        assertEquals(AdminProfileAction.REMOVE_PROFILE, control.state.value.completedAction)
        assertNull(control.state.value.pendingAction)
        val list = AdminProfileListController(profiles)
        assertFalse(list.state.value.profiles.any { it.deviceId == owner.deviceId })
    }

    @Test fun `owner ban removes owner role but leaves entrant access`() {
        val (control, _, _) = setup()
        control.onBanOwnerRequested()
        control.onActionConfirmed()

        val changed = control.state.value.profile!!
        assertTrue(changed.ownerBanned)
        assertFalse(changed.hasRole(Role.OWNER))
        assertTrue(changed.hasRole(Role.ENTRANT))
        assertEquals(AdminProfileAction.BAN_OWNER, control.state.value.completedAction)
        control.onBanOwnerRequested()
        assertNull(control.state.value.pendingAction)
    }

    @Test fun `failed moderation stays in the dialog for retry`() {
        val (control, profiles, _) = setup()
        profiles.failSaves = true
        control.onRemoveProfileRequested()
        control.onActionConfirmed()
        assertTrue(control.state.value.actionFailed)
        assertFalse(control.state.value.isSaving)
        assertEquals(AdminProfileAction.REMOVE_PROFILE, control.state.value.pendingAction)
        assertFalse(control.state.value.profile!!.removed)

        profiles.failSaves = false
        control.onActionConfirmed()
        assertFalse(control.state.value.actionFailed)
        assertTrue(control.state.value.profile!!.removed)
    }

    @Test fun `an admin cannot moderate their own profile`() {
        val profiles = FakeProfileRepository(admin)
        val control = AdminProfileDetailsController("admin", profiles,
            FakeImageRepository(), FakeCampsiteRepository())
        assertTrue(control.state.value.isCurrentUser)
        control.onRemoveProfileRequested()
        assertNull(control.state.value.pendingAction)
        control.onBanOwnerRequested()
        assertNull(control.state.value.pendingAction)
    }

    @Test fun `cancelled confirmation does not write`() {
        val (control, profiles, _) = setup()
        control.onRemoveProfileRequested()
        control.onActionDismissed()
        control.onActionConfirmed()
        assertNull(control.state.value.pendingAction)
        assertFalse(runBlocking { profiles.profile(owner.deviceId).first() }!!.removed)
    }
}
