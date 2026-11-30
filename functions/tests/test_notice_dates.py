# Purpose: tests for how notices write dates (US 01.03.01, 01.03.02,
# 01.10.01). A push shows a notice's text exactly as written, so dates must
# read like "Sep 17, 2027", and a lottery notice must end its registration
# on the last day anyone could join, in Alberta time.
#
# Outstanding issues: None known.
#
# AI use: Claude Opus 5.5 (Anthropic), used through Claude Code, helped
# Sashreek Addanki write these tests on November 30, 2026. Sashreek Addanki
# reviewed them.
"""Tests for _notice_date and the lottery notice's registration dates.

These don't touch Firestore, but run with the other Cloud Functions tests.
Times are built from Alberta's own rules, so a change to its UTC offset
doesn't break them.
"""

from datetime import date, datetime, timezone

import main


def test_a_stored_stay_date_is_written_out():
    assert main._notice_date("2027-09-17") == "Sep 17, 2027"
    assert main._notice_date(date(2027, 7, 2)) == "Jul 2, 2027"


def test_a_time_is_read_as_the_alberta_date():
    # Late evening in Alberta is already the next day in UTC.
    evening = datetime(2026, 12, 2, 23, 30, tzinfo=main.NOTICE_ZONE).astimezone(timezone.utc)
    assert evening.date() == date(2026, 12, 3)
    assert main._notice_date(evening) == "Dec 2, 2026"


def test_text_that_is_not_a_date_is_left_as_it_is():
    assert main._notice_date("soon") == "soon"
    assert main._notice_date(None) == "None"


def test_registration_ends_on_the_last_day_to_join():
    # Registration closes at the start of the day after its last day.
    opens = datetime(2026, 11, 23, tzinfo=main.NOTICE_ZONE).astimezone(timezone.utc)
    closes = datetime(2026, 12, 3, tzinfo=main.NOTICE_ZONE).astimezone(timezone.utc)

    notice = main._lottery_notification("entrant-1", "Elk Island summer 2027", True, "lottery-1",
                                         ["Sandy Beach"], opens, closes)

    assert notice["body"] == ("You won the lottery for Elk Island summer 2027. Campsites: Sandy Beach. "
                              "Registration: Nov 23, 2026 to Dec 2, 2026.")


def test_an_early_close_ends_registration_that_day():
    opens = datetime(2026, 11, 23, tzinfo=main.NOTICE_ZONE).astimezone(timezone.utc)
    drawn_at = datetime(2026, 11, 30, 14, 5, tzinfo=main.NOTICE_ZONE).astimezone(timezone.utc)

    notice = main._lottery_notification("entrant-1", "Elk Island summer 2027", False, "lottery-1",
                                         ["Sandy Beach"], opens, drawn_at)

    assert notice["body"].endswith("Registration: Nov 23, 2026 to Nov 30, 2026.")
