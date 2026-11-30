/*
 * Purpose: the date and time formats every screen shows, like "Dec 14, 2026"
 * and "Dec 1, 2026, 4:39 AM", so one phone never mixes styles. A locale's
 * own medium style varies: an English (Singapore) phone shows "14-Dec-2026",
 * which looked out of place next to the app's "Dec 14" dates.
 *
 * Outstanding issues: the app's text is English only, so the month names
 * follow the phone's language but the order doesn't change.
 *
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code, helped
 * Sashreek Addanki write this file on November 30, 2026. Sashreek Addanki
 * reviewed it.
 */
package com.lambda.campsite.view.components

import java.time.format.DateTimeFormatter
import java.util.Locale

/** The app's date formats. */
object AppDates {
    /** A date, like "Dec 14, 2026". */
    val medium: DateTimeFormatter
        get() = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault())

    /** A date and time, like "Dec 1, 2026, 4:39 AM". */
    val mediumDateTime: DateTimeFormatter
        get() = DateTimeFormatter.ofPattern("MMM d, yyyy, h:mm a", Locale.getDefault())
}
