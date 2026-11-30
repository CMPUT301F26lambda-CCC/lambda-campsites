/*
 * Purpose: checks how the campsite page offers its open lotteries: one
 * button for one lottery, and one card of rows for more than one, with the
 * rest behind "Show all" past three (US 01.01.06, 02.04.02).
 *
 * Outstanding issues: None known.
 *
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code, helped
 * Sashreek Addanki write these tests on November 30, 2026. Sashreek Addanki
 * reviewed them.
 */
package com.lambda.campsite.view.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.google.firebase.Timestamp
import com.lambda.campsite.R
import com.lambda.campsite.controller.LotteryController
import com.lambda.campsite.model.Lottery
import com.lambda.campsite.model.repository.FakeLotteryRepository
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class CampsiteLotteryLinksTest {
    @get:Rule val compose = createComposeRule()

    private val now = Timestamp(1_800_000_000, 0)
    private val opened = mutableListOf<String>()

    private fun lottery(number: Int) = Lottery(
        id = "lottery-$number", ownerId = "owner-1", name = "Lake lottery $number", campsiteIds = listOf("site-1"),
        registrationOpens = Timestamp(now.seconds - 86_400, 0),
        registrationCloses = Timestamp(now.seconds + number * 86_400L, 0),
        stayStart = LocalDate.of(2027, 7, 1), stayEnd = LocalDate.of(2027, 8, 31))

    private fun show(count: Int) {
        val controller = LotteryController("site-1",
            FakeLotteryRepository(initial = (1..count).map(::lottery)) { now }) { now }
        compose.setContent { CampsiteLotteryLinks(controller) { opened += it } }
    }

    private fun text(id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    @Test fun oneLotteryKeepsItsJoinButton() {
        show(1)
        compose.onNodeWithText(text(R.string.entrant_campsite_join_active)).performClick()
        compose.runOnIdle { assertEquals(listOf("lottery-1"), opened) }
    }

    @Test fun twoLotteriesAreRowsInOneCard() {
        show(2)
        compose.onNodeWithText("2 lotteries are open here. Pick one to join.").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.entrant_campsite_join_active)).assertDoesNotExist()
        compose.onNodeWithText("Lake lottery 2").performClick()
        compose.runOnIdle { assertEquals(listOf("lottery-2"), opened) }
    }

    @Test fun pastThreeTheRestWaitBehindShowAll() {
        show(5)
        compose.onNodeWithText("Lake lottery 3").assertIsDisplayed()
        compose.onNodeWithText("Lake lottery 4").assertDoesNotExist()
        compose.onNodeWithText("Show all 5 lotteries").performClick()
        compose.onNodeWithText("Lake lottery 5").assertIsDisplayed()
    }
}
