/*
 * Purpose: checks the owner lottery details screen's "Close registration and
 * draw now" button in Compose (US 02.05.01): it asks first, draws, and says
 * the winners were picked, and it only shows once registration has opened.
 *
 * Outstanding issues: These use a fake draw. The draw_lottery_now function
 * itself is tested in functions/tests/test_draw_lottery_now.py.
 *
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code, helped
 * Sashreek Addanki write this file on November 29, 2026. It helped with the
 * test cases and the Kotlin code. Sashreek Addanki reviewed it.
 */
package com.lambda.campsite.view.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import com.google.firebase.Timestamp
import com.lambda.campsite.R
import com.lambda.campsite.controller.OwnerLotteryDetailsController
import com.lambda.campsite.model.Campsite
import com.lambda.campsite.model.Lottery
import com.lambda.campsite.model.LotteryStatus
import com.lambda.campsite.model.repository.LotteryDrawRepository
import com.lambda.campsite.testutil.ScreenFakeCampsites
import com.lambda.campsite.testutil.ScreenFakeLotteries
import com.lambda.campsite.view.theme.LambdaCampsiteTheme
import java.time.LocalDate
import java.util.Date
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** The owner's draw now button, its confirmation and its announcement. */
class OwnerLotteryDrawNowTest {

    @get:Rule val compose = createComposeRule()

    private fun text(id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    private val day = 24 * 60 * 60 * 1000L
    private val campsite = Campsite("c1", "user-1", "Moose Lake Campsite", "Alberta")
    private val lottery = Lottery(
        id = "lot-1", ownerId = "user-1", name = "Moose Lake summer lottery", campsiteIds = listOf("c1"),
        registrationOpens = Timestamp(Date(System.currentTimeMillis() - day)),
        registrationCloses = Timestamp(Date(System.currentTimeMillis() + 3 * day)),
        stayStart = LocalDate.now().plusDays(30), stayEnd = LocalDate.now().plusDays(33),
    )

    private fun show(controller: OwnerLotteryDetailsController) {
        compose.setContent { LambdaCampsiteTheme {
            OwnerLotteryDetailsScreen(controller, onBack = {}, onEditClick = {}, onWaitingListClick = {},
                onMessageWaitingListClick = {}, onSentMessagesClick = {}, onResultsClick = {})
        } }
    }

    @Test
    fun drawNowAsksFirstThenDrawsAndSaysSo() {
        val lotteries = ScreenFakeLotteries(initial = listOf(lottery))
        var draws = 0
        // Like the server: the draw marks the lottery DRAWN.
        val draw = LotteryDrawRepository { draws++; lotteries.save(lottery.copy(status = LotteryStatus.DRAWN)) }
        show(OwnerLotteryDetailsController(lottery.id, lotteries, ScreenFakeCampsites(listOf(campsite)), draw))

        compose.onNodeWithText(text(R.string.action_draw_now)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.draw_now_title)).assertIsDisplayed()
        compose.runOnIdle { assertEquals(0, draws) }
        compose.onNodeWithText(text(R.string.draw_now_confirm)).performClick()

        compose.onNodeWithText(text(R.string.lottery_drawn_now)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.action_draw_now)).assertDoesNotExist()
        compose.runOnIdle { assertEquals(1, draws) }
    }

    @Test
    fun cancellingTheConfirmationDrawsNothing() {
        var draws = 0
        show(OwnerLotteryDetailsController(lottery.id, ScreenFakeLotteries(initial = listOf(lottery)),
            ScreenFakeCampsites(listOf(campsite)), LotteryDrawRepository { draws++ }))

        compose.onNodeWithText(text(R.string.action_draw_now)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.action_cancel)).performClick()

        compose.onNodeWithText(text(R.string.draw_now_title)).assertDoesNotExist()
        compose.runOnIdle { assertEquals(0, draws) }
    }

    @Test
    fun thereIsNoDrawNowBeforeRegistrationOpens() {
        val notOpenYet = lottery.copy(registrationOpens = Timestamp(Date(System.currentTimeMillis() + day)))
        show(OwnerLotteryDetailsController(notOpenYet.id, ScreenFakeLotteries(initial = listOf(notOpenYet)),
            ScreenFakeCampsites(listOf(campsite)), LotteryDrawRepository { }))

        compose.onNodeWithText(text(R.string.action_edit_lottery)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.action_draw_now)).assertDoesNotExist()
    }
}
