/* Purpose: Verifies real confirmation CSV picker, file write, and failed-save retry (#201, #56).
 * Outstanding issues: None known for the local export path.
 * AI use: GPT-6 through Codex assisted Lalith Valluru with these instrumented tests. */
package com.lambda.campsite.view.screens

import android.app.Activity
import android.app.Instrumentation.ActivityResult
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.VerificationModes.times
import androidx.test.espresso.intent.matcher.IntentMatchers.*
import androidx.test.platform.app.InstrumentationRegistry
import com.google.firebase.Timestamp
import com.lambda.campsite.R
import com.lambda.campsite.controller.EntrantReservationsController
import com.lambda.campsite.model.Reservation
import com.lambda.campsite.model.ReservationStatus
import com.lambda.campsite.model.confirmationCsv
import com.lambda.campsite.model.repository.FakeReservationRepository
import com.lambda.campsite.view.theme.LambdaCampsiteTheme
import org.hamcrest.Matchers.allOf
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class Flow21ConfirmationExportTest {
    @get:Rule val compose = createComposeRule()
    private val today = LocalDate.of(2027, 7, 5)
    private val stay = Reservation("full-booking-id", "guest", "Guest", "owner", "site",
        "Pine, \"North\"", "lottery", today.plusDays(1), today.plusDays(3), 2, Timestamp.now(), Timestamp.now())
    private val picker = allOf(hasAction(Intent.ACTION_CREATE_DOCUMENT), hasType("text/csv"))
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun text(id: Int) = context.getString(id)
    private fun show(reservation: Reservation = stay) {
        val controller = EntrantReservationsController(FakeReservationRepository(
            myUserId = stay.guestId, initial = listOf(reservation))) { today }
        compose.setContent { LambdaCampsiteTheme {
            EntrantReservationDetailsScreen(stay.id, controller, null, {})
        } }
    }

    @Test fun confirmationPickerWritesAReadableSpreadsheetReceipt() {
        val uri = Uri.parse("content://com.lambda.campsite.test.flow21receipt/receipt.csv")
        Intents.init()
        try {
            Intents.intending(picker).respondWith(ActivityResult(Activity.RESULT_OK, Intent().setData(uri)))
            show()
            compose.onNodeWithText(text(R.string.reservation_csv_download)).performScrollTo().performClick()
            Intents.intended(allOf(picker, hasExtra(Intent.EXTRA_TITLE, "reservation-${stay.number}.csv")))
            compose.waitUntil(5_000) { compose.onAllNodesWithText(text(R.string.reservation_csv_saved)).fetchSemanticsNodes().isNotEmpty() }
            val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
            assertEquals(stay.confirmationCsv(), bytes.toString(Charsets.UTF_8))
        } finally { Intents.release() }
    }

    @Test fun failedConfirmationSaveShowsErrorAndCanRetrySuccessfully() {
        val missing = Uri.parse("content://com.lambda.campsite.test.unavailable/receipt.csv")
        Intents.init()
        try {
            Intents.intending(picker).respondWith(ActivityResult(Activity.RESULT_OK, Intent().setData(missing)))
            show()
            val button = compose.onNodeWithText(text(R.string.reservation_csv_download))
            button.performScrollTo().performClick()
            compose.waitUntil(5_000) { compose.onAllNodesWithText(text(R.string.reservation_csv_failed)).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText(text(R.string.reservation_csv_failed)).assertIsDisplayed()
            val uri = Uri.parse("content://com.lambda.campsite.test.flow21receipt/receipt.csv")
            Intents.intending(picker).respondWith(ActivityResult(Activity.RESULT_OK, Intent().setData(uri)))
            button.performClick()
            Intents.intended(picker, times(2))
            compose.waitUntil(10_000) { compose.onAllNodesWithText(text(R.string.reservation_csv_saved)).fetchSemanticsNodes().isNotEmpty() }
            assertEquals(stay.confirmationCsv(), context.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() })
        } finally { Intents.release() }
    }

    @Test fun cancellingPickerAllowsAnotherAttemptWithoutError() {
        Intents.init()
        try {
            Intents.intending(picker).respondWith(ActivityResult(Activity.RESULT_CANCELED, null))
            show()
            val button = compose.onNodeWithText(text(R.string.reservation_csv_download))
            button.performScrollTo().performClick()
            compose.waitForIdle()
            button.assertIsEnabled().performClick()
            Intents.intended(picker, times(2))
            compose.onNodeWithText(text(R.string.reservation_csv_failed)).assertDoesNotExist()
        } finally { Intents.release() }
    }

    @Test fun rejectedReservationHasNoConfirmationDownload() {
        show(stay.copy(status = ReservationStatus.REJECTED))
        compose.onNodeWithText(text(R.string.reservation_csv_download)).assertDoesNotExist()
    }
}
