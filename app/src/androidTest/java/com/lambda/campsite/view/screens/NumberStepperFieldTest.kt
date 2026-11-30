/*
 * Purpose: checks that an owner can type a number into the owner forms'
 * number fields, as well as step it with - and + (US 02.01.01, 02.04.05,
 * 02.04.07).
 *
 * Outstanding issues: None known.
 *
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code, helped
 * Sashreek Addanki write these tests on November 30, 2026. Sashreek Addanki
 * reviewed them.
 */
package com.lambda.campsite.view.screens

import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.lambda.campsite.view.components.NumberStepperField
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class NumberStepperFieldTest {
    @get:Rule val compose = createComposeRule()

    private var value by mutableIntStateOf(5)

    /** A field whose "controller" keeps the number between 1 and 100, like the winners field. */
    private fun show() {
        compose.setContent {
            NumberStepperField(label = "Number of winners", value = value,
                onValueChange = { value = it.coerceIn(1, 100) },
                decreaseLabel = "Fewer winners", increaseLabel = "More winners")
        }
    }

    @Test fun typingANumberSetsIt() {
        show()
        compose.onNodeWithText("Number of winners").performTextReplacement("42")
        compose.runOnIdle { assertEquals(42, value) }
    }

    @Test fun lettersAreLeftOut() {
        show()
        compose.onNodeWithText("Number of winners").performTextReplacement("4a2")
        compose.runOnIdle { assertEquals(42, value) }
        compose.onNodeWithText("Number of winners").assertTextContains("42")
    }

    @Test fun aNumberOverTheLimitShowsTheLimitOnceDone() {
        show()
        compose.onNodeWithText("Number of winners").performTextReplacement("150")
        compose.runOnIdle { assertEquals(100, value) }
        compose.onNodeWithText("Number of winners").performImeAction()
        compose.onNodeWithText("Number of winners").assertTextContains("100")
    }

    @Test fun typingPastAMinimumKeepsTheDigits() {
        compose.setContent {
            NumberStepperField(label = "Waiting-list capacity", value = value,
                onValueChange = { value = it.coerceIn(12, 1000) },
                decreaseLabel = "Lower", increaseLabel = "Raise")
        }
        compose.onNodeWithText("Waiting-list capacity").performTextReplacement("")
        compose.onNodeWithText("Waiting-list capacity").performTextInput("3")
        compose.onNodeWithText("Waiting-list capacity").performTextInput("0")
        compose.runOnIdle { assertEquals(30, value) }
    }

    @Test fun minusAndPlusStillStepByOne() {
        show()
        compose.onNodeWithContentDescription("More winners").performClick()
        compose.onNodeWithContentDescription("More winners").performClick()
        compose.onNodeWithContentDescription("Fewer winners").performClick()
        compose.runOnIdle { assertEquals(6, value) }
        compose.onNodeWithText("Number of winners").assertTextContains("6")
    }
}
