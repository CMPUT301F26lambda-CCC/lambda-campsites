/*
 * Purpose: tests the lottery wins list: wins to book first by stay, past
 * wins after, other entries left out, and each win's campsite photo
 * (US 01.04.01, 01.04.02).
 *
 * Outstanding issues: None known.
 *
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code, helped
 * Sashreek Addanki write these tests on November 30, 2026. Sashreek Addanki
 * reviewed them.
 */
package com.lambda.campsite.controller

import com.google.firebase.Timestamp
import com.lambda.campsite.model.Campsite
import com.lambda.campsite.model.EntryStatus
import com.lambda.campsite.model.Image
import com.lambda.campsite.model.Lottery
import com.lambda.campsite.model.LotteryEntry
import com.lambda.campsite.model.LotteryStatus
import com.lambda.campsite.model.repository.FakeCampsiteRepository
import com.lambda.campsite.model.repository.FakeImageRepository
import com.lambda.campsite.model.repository.FakeLotteryRepository
import com.lambda.campsite.testutil.MainDispatcherRule
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class WinnerOffersControllerTest {
    @get:Rule val dispatcher = MainDispatcherRule()

    private val me = "entrant-1"

    private fun lottery(id: String, site: String, stayStart: LocalDate) = Lottery(
        id = id, ownerId = "owner-1", name = "Lottery $id", campsiteIds = listOf(site),
        registrationOpens = Timestamp(1_700_000_000, 0), registrationCloses = Timestamp(1_700_100_000, 0),
        stayStart = stayStart, stayEnd = stayStart.plusDays(30), status = LotteryStatus.DRAWN)

    private fun entry(lotteryId: String, status: EntryStatus, joined: Long) =
        LotteryEntry(lotteryId, me, Timestamp(joined, 0), status)

    private val lotteries = listOf(
        lottery("summer", "lake", LocalDate.of(2027, 7, 1)),
        lottery("spring", "lake", LocalDate.of(2027, 5, 1)),
        lottery("booked", "hills", LocalDate.of(2027, 6, 1)),
        lottery("declined", "hills", LocalDate.of(2027, 6, 1)),
        lottery("lost", "hills", LocalDate.of(2027, 6, 1)),
    )

    private val entries = listOf(
        entry("summer", EntryStatus.WON, 10),
        entry("spring", EntryStatus.WON, 20),
        entry("booked", EntryStatus.BOOKED, 30),
        entry("declined", EntryStatus.DECLINED, 40),
        entry("lost", EntryStatus.NOT_SELECTED, 50),
    )

    @Test fun `wins to book come first by stay, then past wins newest first`() {
        val state = WinnerOffersController(FakeLotteryRepository(me, lotteries, entries)).state.value

        assertFalse(state.loading)
        assertEquals(listOf("spring", "summer"), state.ready.map { it.entry.lotteryId })
        assertEquals(listOf("declined", "booked"), state.history.map { it.entry.lotteryId })
    }

    @Test fun `each win gets its first campsite's photo`() {
        val campsites = FakeCampsiteRepository(initial = listOf(
            Campsite("lake", "owner-1", "Lake", "Alberta", imageId = "photo-lake"),
            Campsite("hills", "owner-1", "Hills", "Alberta")))
        val images = FakeImageRepository(initial = listOf(Image("photo-lake", "owner-1")))
        val state = WinnerOffersController(FakeLotteryRepository(me, lotteries, entries), campsites, images).state.value

        assertEquals("fake://images/photo-lake.jpg", state.photoUrl(state.ready.first()))
        assertNull(state.photoUrl(state.history.first()))
    }
}
