/*
 * Purpose: Tests the admin's profile details and its retry.
 * Outstanding issues: None known.
 * AI use: GLM 5.3 Flash (Z.ai), through OpenCode, helped Raghav Sethi write
 * this Flow 24 details controller test; human review is pending.
 */
package com.lambda.campsite.controller

import com.lambda.campsite.model.Image
import com.lambda.campsite.model.Profile
import com.lambda.campsite.model.Role
import com.lambda.campsite.model.repository.FakeImageRepository
import com.lambda.campsite.model.repository.FakeProfileRepository
import com.lambda.campsite.model.repository.ProfileRepository
import com.lambda.campsite.testutil.MainDispatcherRule
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Controller tests for the admin profile details feeding US 03.05.01. */
class AdminProfileDetailsControllerTest {
    @get:Rule val dispatcher = MainDispatcherRule()

    private val owner = Profile("device-2", "Avery Stone", "avery@example.com",
        phone = "780-555-0143", roles = setOf(Role.ENTRANT, Role.OWNER))

    @Test fun `loads the profile live`() {
        val repository = FakeProfileRepository(owner)
        val control = AdminProfileDetailsController("device-2", repository, FakeImageRepository())

        assertEquals(owner, control.state.value.profile)
        assertFalse(control.state.value.isLoading)
        assertFalse(control.state.value.loadFailed)
    }

    @Test fun `a profile change arrives from the listener`() {
        val repository = FakeProfileRepository(owner)
        val control = AdminProfileDetailsController("device-2", repository, FakeImageRepository())

        repository.changeElsewhere(owner.copy(phone = null, ownerBanned = true))
        val state = control.state.value
        assertEquals("Avery Stone", state.profile?.name)
        assertNull(state.profile?.phone)
        assertTrue(state.profile?.ownerBanned == true)
    }

    @Test fun `a missing profile says so`() {
        val repository = FakeProfileRepository(owner)
        val control = AdminProfileDetailsController("device-9", repository, FakeImageRepository())

        assertNull(control.state.value.profile)
        assertFalse(control.state.value.loadFailed)
        assertFalse(control.state.value.isLoading)
    }

    @Test fun `the photo address arrives for a profile with a photo`() {
        val repository = FakeProfileRepository(owner)
        val images = FakeImageRepository(myUserId = "device-2")
        val imageId = "photo-1"
        val withPhoto = owner.copy(imageId = imageId)
        repository.changeElsewhere(withPhoto)
        images.changeElsewhere(Image(id = imageId, ownerId = "device-2"))

        val control = AdminProfileDetailsController("device-2", repository, images)
        assertEquals("fake://images/photo-1.jpg", control.state.value.photoUrl)

        // Replacing the photo points the details screen at the new file.
        val newId = "photo-2"
        images.changeElsewhere(Image(id = newId, ownerId = "device-2"))
        repository.changeElsewhere(withPhoto.copy(imageId = newId))
        assertEquals("fake://images/photo-2.jpg", control.state.value.photoUrl)
    }

    @Test fun `a load failure is reported and a retry recovers`() {
        val base = FakeProfileRepository(owner)
        var failing = true
        val repository = object : ProfileRepository by base {
            override fun profile(deviceId: String): Flow<Profile?> = flow {
                if (failing) throw IOException("Read refused")
                base.profile(deviceId).collect { emit(it) }
            }
        }
        val control = AdminProfileDetailsController("device-2", repository, FakeImageRepository())
        assertTrue(control.state.value.loadFailed)
        assertNull(control.state.value.profile)

        failing = false
        control.onRetry()
        assertEquals(owner, control.state.value.profile)
        assertFalse(control.state.value.loadFailed)
    }
}
