/*
 * Purpose: Builds spreadsheet-safe reservation confirmation CSV files for Flow 21 (#201, #56).
 * Outstanding issues: None known.
 * AI use: GPT-6 (OpenAI), through Codex, assisted Lalith Valluru with implementation and tests.
 */
package com.lambda.campsite.model

/** A confirmed reservation's receipt, using full IDs and ISO dates for spreadsheet imports. */
fun Reservation.confirmationCsv(): String? {
    if (status != ReservationStatus.CONFIRMED) return null
    val values = listOf(id, campsiteName, checkIn.toString(), checkOut.toString(), guests.toString())
    val row = values.joinToString(",") { value ->
        // Quoting alone doesn't prevent a spreadsheet interpreting user-provided names as formulas.
        val safe = if (value.trimStart().firstOrNull() in listOf('=', '+', '-', '@') ||
            value.firstOrNull() in listOf('\t', '\r', '\n')) "'" + value else value
        "\"" + safe.replace("\"", "\"\"") + "\""
    }
    return "reservation_id,campsite,check_in,check_out,guests\r\n$row\r\n"
}
