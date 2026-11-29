/*
 * Purpose: checks live Flow 29 carousel changes from profile and calendar updates.
 * Outstanding issues: None known.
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
import com.lambda.campsite.testutil.MainDispatcherRule
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
}
