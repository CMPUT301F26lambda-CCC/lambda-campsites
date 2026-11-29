/*
 * Purpose: checks live Flow 29 carousel changes from profile and calendar updates.
 * Outstanding issues: None known.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
 * Addanki make the photo retry test's image fake delegate to
 * FakeImageRepository, so it builds with the admin image methods (#46), on
 * November 29, 2026. Sashreek Addanki reviewed it.
 */
package com.lambda.campsite.controller

import com.lambda.campsite.model.Availability
import com.lambda.campsite.model.Campsite
import com.lambda.campsite.model.CampsitePreferences
import com.lambda.campsite.model.Profile
import com.lambda.campsite.model.repository.FakeCampsiteRepository
import com.lambda.campsite.model.repository.FakeImageRepository
import com.lambda.campsite.model.repository.FakeLotteryRepository
import com.lambda.campsite.model.repository.FakeProfileRepository
import com.lambda.campsite.model.repository.FakeReservationRepository
import com.lambda.campsite.model.repository.ImageRepository
import com.lambda.campsite.testutil.MainDispatcherRule
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The live Home section responds to edits instead of keeping its first ranking. */
class FeaturedCampsitesControllerTest {
    @get:Rule val dispatcher = MainDispatcherRule()

    @Test fun `profile choices reorder cards and booking the last night removes a site`() = runBlocking {
        val today = LocalDate.of(2026, 12, 1)
        val jasper = Campsite("jasper", "owner", "Jasper", "Jasper", ratingCount = 4, ratingSum = 20)
        val banff = Campsite("banff", "owner", "Banff", "Banff")
        val season = Availability(today, today.plusDays(1))
        val campsites = FakeCampsiteRepository(initial = listOf(jasper, banff),
            initialCalendars = mapOf("jasper" to season, "banff" to season))
        val profiles = FakeProfileRepository(Profile("guest", "Guest", "guest@example.com"))
        val controller = FeaturedCampsitesController(campsites, profiles,
            FakeReservationRepository(), FakeLotteryRepository(), FakeImageRepository()) { today }

        assertEquals(listOf("jasper", "banff"), controller.state.value.campsites.map { it.id })
        profiles.saveCampsitePreferences(CampsitePreferences(locations = listOf("Banff")))
        assertEquals("banff", controller.state.value.campsites.first().id)
        campsites.changeCalendarElsewhere("banff", season.copy(bookedNights = setOf(today)))
        assertEquals(listOf("jasper"), controller.state.value.campsites.map { it.id })
        assertFalse(controller.state.value.isLoading)
    }

    @Test fun `failed photo download can succeed after retry`() {
        val today = LocalDate.of(2026, 12, 1)
        val site = Campsite("aspen", "owner", "Aspen", "Jasper", imageId = "photo-1")
        val campsites = FakeCampsiteRepository(initial = listOf(site),
            initialCalendars = mapOf(site.id to Availability(today, today.plusDays(2))))
        var attempts = 0
        // Delegating to the fake keeps this compiling when ImageRepository
        // gains methods, like allImages() and remove() for the admin.
        val images = object : ImageRepository by FakeImageRepository() {
            override suspend fun downloadUrl(imageId: String): String {
                attempts++
                if (attempts == 1) throw IOException("Offline")
                return "https://example.test/photo.jpg"
            }
        }
        val controller = FeaturedCampsitesController(campsites,
            FakeProfileRepository(Profile("guest", "Guest", "guest@example.com")),
            FakeReservationRepository(), FakeLotteryRepository(), images) { today }

        assertEquals(1, attempts)
        assertTrue("photo-1" in controller.state.value.failedPhotoIds)
        assertFalse(controller.state.value.photoUrls.containsKey("photo-1"))

        controller.onRetry()

        assertEquals(2, attempts)
        assertEquals("https://example.test/photo.jpg", controller.state.value.photoUrls["photo-1"])
        assertFalse("photo-1" in controller.state.value.failedPhotoIds)
    }
}
