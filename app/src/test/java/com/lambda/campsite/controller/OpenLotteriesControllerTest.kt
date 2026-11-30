/*
 * Purpose: tests the Home Lotteries list: only lotteries open to join, with
 * their published campsites, soonest close first, narrowed to one campsite
 * or to lotteries with more than one campsite, and retry after a failure
 * (US 01.01.06, 02.04.02).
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
import com.lambda.campsite.model.Lottery
import com.lambda.campsite.model.LotteryStatus
import com.lambda.campsite.model.repository.FakeCampsiteRepository
import com.lambda.campsite.model.repository.FakeLotteryRepository
import com.lambda.campsite.model.repository.LotteryRepository
import com.lambda.campsite.testutil.MainDispatcherRule
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class OpenLotteriesControllerTest {
    @get:Rule val dispatcher = MainDispatcherRule()

    private val now = Timestamp(1_800_000_000, 0)
    private fun daysFromNow(days: Long) = Timestamp(now.seconds + days * 86_400, 0)

    private val wabamun = Campsite("wabamun", "owner-1", "Wabamun Lake", "Alberta")
    private val miquelon = Campsite("miquelon", "owner-1", "Miquelon Lake", "Alberta")
    private val hidden = Campsite("hidden", "owner-1", "Draft site", "Alberta", published = false)

    private fun lottery(id: String, sites: List<String>, closesIn: Long, opensIn: Long = -3,
        status: LotteryStatus = LotteryStatus.OPEN) = Lottery(
        id = id, ownerId = "owner-1", name = "Lottery $id", campsiteIds = sites,
        registrationOpens = daysFromNow(opensIn), registrationCloses = daysFromNow(closesIn),
        stayStart = LocalDate.of(2027, 7, 1), stayEnd = LocalDate.of(2027, 8, 31), status = status)

    private val all = listOf(
        lottery("both", listOf("wabamun", "miquelon"), closesIn = 9),
        lottery("wabamun-only", listOf("wabamun"), closesIn = 2),
        lottery("miquelon-only", listOf("miquelon", "hidden"), closesIn = 5),
        lottery("not-yet", listOf("wabamun"), closesIn = 20, opensIn = 4),
        lottery("drawn", listOf("miquelon"), closesIn = -1, status = LotteryStatus.DRAWN),
        lottery("draft-only", listOf("hidden"), closesIn = 6),
    )

    private fun controller(lotteries: LotteryRepository = FakeLotteryRepository(initial = all)) =
        OpenLotteriesController(lotteries, FakeCampsiteRepository(initial = listOf(wabamun, miquelon, hidden))) { now }

    @Test fun `lists lotteries open to join with their published campsites, soonest close first`() {
        val state = controller().state.value

        assertFalse(state.isLoading)
        assertEquals(listOf("wabamun-only", "miquelon-only", "both"), state.visible.map { it.lottery.id })
        assertEquals(listOf("Miquelon Lake"), state.visible[1].campsites.map { it.name })
        assertEquals(listOf("Miquelon Lake", "Wabamun Lake"), state.campsiteChoices.map { it.name })
    }

    @Test fun `picking a campsite shows only its lotteries and opens them under it`() {
        val control = controller()
        control.onCampsiteSelected("miquelon")
        val state = control.state.value

        assertEquals(listOf("miquelon-only", "both"), state.visible.map { it.lottery.id })
        assertEquals("miquelon", state.campsiteToOpen(state.visible.last()))
        assertTrue(state.isFiltered)

        control.onCampsiteSelected(null)
        assertEquals(3, control.state.value.visible.size)
        assertEquals("wabamun", control.state.value.campsiteToOpen(control.state.value.visible.last()))
    }

    @Test fun `more than one campsite leaves out single-campsite lotteries`() {
        val control = controller()
        control.onMultiCampsiteOnlyChange(true)

        assertEquals(listOf("both"), control.state.value.visible.map { it.lottery.id })
    }

    @Test fun `a picked campsite with nothing open stops narrowing the list`() {
        val control = controller()
        control.onCampsiteSelected("hidden")

        assertNull(control.state.value.selectedCampsite)
        assertFalse(control.state.value.isFiltered)
        assertEquals(3, control.state.value.visible.size)
    }

    @Test fun `a failed load shows the error and retry loads again`() {
        val base = FakeLotteryRepository(initial = all)
        var failing = true
        val lotteries = object : LotteryRepository by base {
            override fun openLotteries(): Flow<List<Lottery>> =
                if (failing) flow { throw IOException("offline") } else base.openLotteries()
        }
        val control = controller(lotteries)
        assertTrue(control.state.value.loadFailed)

        failing = false
        control.onRetry()
        assertFalse(control.state.value.loadFailed)
        assertEquals(3, control.state.value.visible.size)
    }
}
