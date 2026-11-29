/* Purpose: Checks Flow 21 CSV contents and spreadsheet escaping (#201, #56).
 * Outstanding issues: None known.
 * AI use: GPT-6 through Codex assisted Lalith Valluru with these tests. */
package com.lambda.campsite.model

import com.google.firebase.Timestamp
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class ReservationConfirmationExportTest {
    private val stay = Reservation("full-reservation-id", "guest", "Guest", "owner", "site",
        "Pine, \"North\"\nLake", "lottery", LocalDate.of(2027, 7, 2), LocalDate.of(2027, 7, 4),
        2, Timestamp(0, 0), Timestamp(0, 0))

    @Test fun `receipt includes full ID quoted campsite ISO dates and guests`() {
        assertEquals("reservation_id,campsite,check_in,check_out,guests\r\n" +
            "\"full-reservation-id\",\"Pine, \"\"North\"\"\nLake\",\"2027-07-02\",\"2027-07-04\",\"2\"\r\n",
            stay.confirmationCsv())
    }

    @Test fun `user supplied formulas are neutralized in spreadsheet cells`() {
        for (name in listOf("=SUM(1,2)", " +cmd", "-1", "@SUM(1)", "\tformula", "\rname", "\nname")) {
            assertTrue(stay.copy(campsiteName = name).confirmationCsv()!!.contains("\"'${name.replace("\"", "\"\"")}\""))
        }
    }

    @Test fun `cancelled and rejected stays cannot be exported as confirmed`() {
        assertNull(stay.copy(status = ReservationStatus.CANCELLED).confirmationCsv())
        assertNull(stay.copy(status = ReservationStatus.REJECTED).confirmationCsv())
    }
}
