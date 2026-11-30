/*
 * Purpose: Tests the admin's all-images list: the campsite/profile lookup,
 * the photo addresses, and the removal with its failure recovery.
 * Outstanding issues: None known.
 * AI use: GLM 5.3 Flash (Z.ai), through OpenCode, helped Raghav Sethi write
 * this Flow 24 image list controller test, following
 * AdminCampsiteModerationControllerTest; human review is pending.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
 * Addanki add the uploader name test on November 30, 2026. Sashreek Addanki
 * reviewed it.
 */
package com.lambda.campsite.controller

import com.lambda.campsite.model.Campsite
import com.lambda.campsite.model.Image
import com.lambda.campsite.model.Profile
import com.lambda.campsite.model.Role
import com.lambda.campsite.model.repository.FakeCampsiteRepository
import com.lambda.campsite.model.repository.FakeImageRepository
import com.lambda.campsite.model.repository.FakeProfileRepository
import com.lambda.campsite.model.repository.ImageRepository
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

/** Controller tests for the admin image list feeding US 03.06.01. */
class AdminImageListControllerTest {
    @get:Rule val dispatcher = MainDispatcherRule()

    private val campsitePhoto = Image("image-1", "owner-1")
    private val profilePhoto = Image("image-2", "device-1")
    private val replacedPhoto = Image("image-3", "owner-1")

    private val campsite = Campsite("site-1", "owner-1", "Moose Lake Campsite", "Alberta",
        imageId = campsitePhoto.id)
    private val person = Profile("device-1", "Jordan Lee", "jordan@example.com",
        imageId = profilePhoto.id)

    private fun controller(
        images: ImageRepository = FakeImageRepository(
            initial = listOf(campsitePhoto, profilePhoto, replacedPhoto)),
        campsites: FakeCampsiteRepository = FakeCampsiteRepository(initial = listOf(campsite)),
        profiles: FakeProfileRepository = FakeProfileRepository(person),
    ) = AdminImageListController(images, campsites, profiles)

    @Test fun `names the person who uploaded each image, not the campsite`() {
        val owned = campsite.copy(ownerName = "Avery Stone")
        val state = controller(campsites = FakeCampsiteRepository(initial = listOf(owned))).state.value

        assertEquals("Avery Stone", state.owners["image-1"]?.uploaderName)
        assertEquals("Jordan Lee", state.owners["image-2"]?.uploaderName)
    }

    @Test fun `labels each image with the campsite or profile using it`() {
        val state = controller().state.value

        assertEquals(3, state.images.size)
        assertFalse(state.isLoading)
        assertEquals(ImageOwnerKind.CAMPSITE, state.owners["image-1"]?.kind)
        assertEquals("Moose Lake Campsite", state.owners["image-1"]?.name)
        assertEquals(ImageOwnerKind.PROFILE, state.owners["image-2"]?.kind)
        assertEquals("Jordan Lee", state.owners["image-2"]?.name)
        // A replaced photo no owner points at any more (US 03.06.01).
        assertEquals(ImageOwnerKind.UNUSED, state.owners["image-3"]?.kind)
    }

    @Test fun `the list stays current as images are uploaded or removed elsewhere`() {
        val images = FakeImageRepository(initial = listOf(campsitePhoto))
        val campsites = FakeCampsiteRepository(initial = listOf(campsite))
        val control = controller(images, campsites)
        assertEquals(listOf("image-1"), control.state.value.images.map { it.id })

        images.changeElsewhere(Image("image-4", "device-1"))
        assertEquals(listOf("image-1", "image-4"),
            control.state.value.images.map { it.id })

        // Once the campsite drops the photo, its label follows the owners.
        campsites.changeElsewhere(campsite.copy(imageId = null))
        assertEquals(ImageOwnerKind.UNUSED, control.state.value.owners["image-1"]?.kind)
    }

    @Test fun `rows get their photo address from Storage`() {
        val state = controller().state.value

        assertEquals("fake://images/image-1.jpg", state.urls["image-1"])
        assertEquals("fake://images/image-2.jpg", state.urls["image-2"])
        assertEquals("fake://images/image-3.jpg", state.urls["image-3"])
    }

    @Test fun `a missing photo address leaves a placeholder`() {
        val images = FakeImageRepository(initial = listOf(Image("ghost-1", "owner-1")))
        images.missingFiles += "ghost-1"
        val state = controller(images = images).state.value

        assertNull(state.urls["ghost-1"])
        assertEquals(ImageOwnerKind.UNUSED, state.owners["ghost-1"]?.kind)
    }

    @Test fun `confirming removes the image`() {
        val images = FakeImageRepository(initial = listOf(campsitePhoto))
        val control = controller(images = images)
        control.onRemoveRequested("image-1")
        assertEquals("image-1", control.state.value.pendingRemoval)
        control.onRemovalConfirmed()

        assertNull(control.state.value.removing)
        assertNull(control.state.value.pendingRemoval)
        assertEquals("image-1", control.state.value.removed)
        assertEquals(listOf("image-1"), images.removed)
        assertTrue(control.state.value.images.isEmpty())
    }

    @Test fun `dismissing the confirmation removes nothing`() {
        val images = FakeImageRepository(initial = listOf(campsitePhoto))
        val control = controller(images = images)
        control.onRemoveRequested("image-1")
        control.onRemovalDismissed()

        assertNull(control.state.value.pendingRemoval)
        assertTrue(images.removed.isEmpty())
        assertEquals(1, control.state.value.images.size)
    }

    @Test fun `a failed removal is reported and a retry removes it`() {
        val images = FakeImageRepository(initial = listOf(campsitePhoto))
        images.failRemovals = true
        val control = controller(images = images)
        control.onRemoveRequested("image-1")
        control.onRemovalConfirmed()
        assertEquals("image-1", control.state.value.removalFailed)
        assertEquals(1, control.state.value.images.size)

        images.failRemovals = false
        control.onRemovalRetry()
        assertNull(control.state.value.removalFailed)
        assertEquals(listOf("image-1"), images.removed)
        assertTrue(control.state.value.images.isEmpty())
    }

    @Test fun `a load failure is reported and a retry recovers`() {
        val base = FakeImageRepository(initial = listOf(campsitePhoto))
        var failing = true
        val images = object : ImageRepository by base {
            override fun allImages(): Flow<List<Image>> = flow {
                if (failing) throw IOException("Read refused")
                base.allImages().collect { emit(it) }
            }
        }
        val control = controller(images = images)
        assertTrue(control.state.value.loadFailed)
        assertTrue(control.state.value.images.isEmpty())

        failing = false
        control.onRetry()
        assertEquals(listOf(campsitePhoto), control.state.value.images)
        assertFalse(control.state.value.loadFailed)
    }

    @Test fun `an owner taken off a campsite leaves the label to the profile`() {
        val other = Profile("device-2", "Avery Stone", "avery@example.com",
            roles = setOf(Role.ENTRANT, Role.OWNER), imageId = campsitePhoto.id)
        val campsites = FakeCampsiteRepository(initial = listOf(campsite.copy(imageId = null)))
        val profiles = FakeProfileRepository(other)
        val state = controller(campsites = campsites, profiles = profiles).state.value

        assertEquals(ImageOwnerKind.PROFILE, state.owners["image-1"]?.kind)
        assertEquals("Avery Stone", state.owners["image-1"]?.name)
    }
}
