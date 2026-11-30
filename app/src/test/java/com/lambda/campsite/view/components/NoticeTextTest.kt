/*
 * Purpose: tests that notice text shows readable dates and leaves out the
 * reservation's internal ID (US 01.03.01, 01.03.02).
 *
 * Outstanding issues: None known.
 *
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code, helped
 * Sashreek Addanki write these tests on November 30, 2026. Sashreek Addanki
 * reviewed them.
 */
package com.lambda.campsite.view.components

import java.time.ZoneId
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class NoticeTextTest {
    private val edmonton = ZoneId.of("America/Edmonton")

    private fun readable(body: String) = NoticeText.readable(body, edmonton, Locale.CANADA)

    @Test fun `ISO date-times become dates in the phone's time zone`() {
        assertEquals(
            "You won the lottery for Wabamun. Registration: Nov 27, 2026 to Nov 30, 2026.",
            readable("You won the lottery for Wabamun. " +
                "Registration: 2026-11-27T07:00:00+00:00 to 2026-11-30T18:21:38.452614+00:00."))
    }

    @Test fun `a time just after midnight UTC is still the day before in Edmonton`() {
        assertEquals("Closed Nov 30, 2026.", readable("Closed 2026-12-01T03:00:00Z."))
    }

    @Test fun `stay dates read as dates and the reservation ID is left out`() {
        assertEquals(
            "Your reservation at Miquelon Lake Campground is confirmed. Stay: Sep 3, 2027 to Sep 6, 2027. " +
                "Reservation number: NOJKMCR7.",
            readable("Your reservation at Miquelon Lake Campground is confirmed. Stay: 2027-09-03 to 2027-09-06. " +
                "Reservation number: NOJKMCR7. Reservation ID: nOjKMcR7BxHoNTOtbE44."))
    }

    @Test fun `an instant reads as a date and time in the phone's time zone`() {
        assertEquals("Nov 30, 2026, 11:22 AM",
            NoticeText.dateTime(java.time.Instant.parse("2026-11-30T18:22:24Z"), edmonton, Locale.US))
    }

    @Test fun `a range names the year once when both dates share it`() {
        val sep2 = java.time.LocalDate.of(2027, 9, 2)
        assertEquals("Sep 2 – Sep 7, 2027", NoticeText.dateRange(sep2, sep2.plusDays(5), Locale.US))
        assertEquals("Dec 28, 2026 – Jan 2, 2027", NoticeText.dateRange(sep2.minusMonths(9).withDayOfMonth(28), sep2.withMonth(1).withDayOfMonth(2), Locale.US))
    }

    @Test fun `text without dates stays as it is`() {
        val body = "Thanks for entering! Winners pick their nights first come, first served."
        assertEquals(body, readable(body))
    }
}
