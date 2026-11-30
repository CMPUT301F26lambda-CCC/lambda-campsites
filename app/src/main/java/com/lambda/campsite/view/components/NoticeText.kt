/*
 * Purpose: makes a notice's text read like a person wrote it. The Cloud
 * Functions write dates as ISO strings, like 2026-11-30T18:22:24+00:00 or
 * 2027-09-03, and add the reservation's full document ID. The inbox shows
 * the dates as "Nov 30, 2026" in the phone's time zone and leaves the ID
 * out (US 01.03.01, 01.03.02). It also formats the dates and ranges an
 * opened notice shows.
 *
 * Outstanding issues: the push notification itself still shows the raw
 * text, since the Cloud Functions write it.
 *
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code, helped
 * Sashreek Addanki write this file on November 30, 2026, and show a
 * registration's last day rather than the midnight after it the same day.
 * Sashreek Addanki reviewed it.
 */
package com.lambda.campsite.view.components

import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Rewrites a notice's stored text for reading. */
object NoticeText {
    private const val ISO_DATE_TIME = """\d{4}-\d{2}-\d{2}T\d{2}:\d{2}(?::\d{2}(?:\.\d+)?)?(?:Z|[+-]\d{2}:\d{2})"""
    private val dateTime = Regex(ISO_DATE_TIME)
    // A lottery's registration closes at the start of the day after its last
    // day, so the end of "Registration: … to …" is read as the moment before.
    private val registration = Regex("""Registration: ($ISO_DATE_TIME) to ($ISO_DATE_TIME)""")
    private val date = Regex("""\b\d{4}-\d{2}-\d{2}\b""")
    private val reservationId = Regex("""\s*Reservation ID: [^\s.]+\.?""")

    /**
     * [body] with each ISO date and time as a date like "Nov 30, 2026" in
     * [zone], and without "Reservation ID: …". The short reservation number
     * stays. Text that isn't a date is left as it is.
     */
    fun readable(body: String, zone: ZoneId = ZoneId.systemDefault(), locale: Locale = Locale.getDefault()): String {
        val format = DateTimeFormatter.ofPattern("MMM d, yyyy", locale)
        fun day(iso: String, before: Boolean = false): String? = runCatching {
            val moment = OffsetDateTime.parse(iso).let { if (before) it.minusNanos(1) else it }
            moment.atZoneSameInstant(zone).toLocalDate().format(format)
        }.getOrNull()
        return body
            .replace(reservationId, "")
            .replace(registration) { match ->
                val (opens, closes) = match.destructured
                val first = day(opens) ?: return@replace match.value
                val last = day(closes, before = true) ?: return@replace match.value
                "Registration: $first to $last"
            }
            .replace(dateTime) { match ->
                runCatching { OffsetDateTime.parse(match.value).atZoneSameInstant(zone).toLocalDate().format(format) }
                    .getOrDefault(match.value)
            }
            .replace(date) { match -> runCatching { LocalDate.parse(match.value).format(format) }.getOrDefault(match.value) }
            .trim()
    }

    /** [instant] as a date and time, like "Dec 1, 2026, 2:22 AM", in [zone]. */
    fun dateTime(instant: Instant, zone: ZoneId = ZoneId.systemDefault(), locale: Locale = Locale.getDefault()): String =
        DateTimeFormatter.ofPattern("MMM d, yyyy, h:mm a", locale).format(instant.atZone(zone))

    /** A date range like "Sep 2 – Sep 7, 2027", with the year once when both dates share it. */
    fun dateRange(start: LocalDate, end: LocalDate, locale: Locale = Locale.getDefault()): String {
        val left = start.format(DateTimeFormatter.ofPattern(if (start.year == end.year) "MMM d" else "MMM d, yyyy", locale))
        val right = end.format(DateTimeFormatter.ofPattern("MMM d, yyyy", locale))
        return "$left – $right"
    }
}
