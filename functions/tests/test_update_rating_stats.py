# Purpose: tests for the update_rating_stats Cloud Function (US 01.13.01,
# 03.09.01). They call update_campsite_rating_stats against the Firestore
# emulator after seeding ratings, so they don't need to fire the trigger.
#
# Outstanding issues: None known.
#
# AI use: GLM 5.3 Flash (Z.ai), through OpenCode, helped Raghav Sethi write
# these Flow 27 emulator tests, following test_rejected_reservation_notification;
# human review is pending.
"""Tests for update_rating_stats, against the Firestore emulator.

Run with the Firebase emulators started (`firebase emulators:start`) and,
inside `functions`, `venv/Scripts/pytest` (or `venv/bin/pytest` on Linux
and macOS). See docs/testing.md.
"""

from types import SimpleNamespace

import main


def campsite(db, count=0, total=0):
    db.collection("campsites").document("site-1").set(
        {"name": "Moose Lake Campsite", "ratingCount": count, "ratingSum": total})


def rating(db, rater_id, stars):
    db.collection("campsites").document("site-1").collection("ratings").document(
        rater_id).set({"reservationId": "stay-1", "stars": stars})


def totals(db):
    return db.collection("campsites").document("site-1").get().to_dict()


def test_a_new_rating_counts_toward_the_average(db):
    campsite(db)
    rating(db, "entrant-1", 4)
    rating(db, "entrant-2", 5)

    main.update_campsite_rating_stats(db, "site-1")

    saved = totals(db)
    assert saved["ratingCount"] == 2
    assert saved["ratingSum"] == 9


def test_a_changed_rating_uses_the_new_stars(db):
    campsite(db)
    rating(db, "entrant-1", 2)
    rating(db, "entrant-2", 5)
    main.update_campsite_rating_stats(db, "site-1")

    db.collection("campsites").document("site-1").collection("ratings").document(
        "entrant-1").set({"reservationId": "stay-1", "stars": 4})
    main.update_campsite_rating_stats(db, "site-1")

    saved = totals(db)
    assert saved["ratingCount"] == 2
    assert saved["ratingSum"] == 9


def test_a_removed_rating_stops_counting(db):
    campsite(db)
    rating(db, "entrant-1", 4)
    rating(db, "entrant-2", 5)
    main.update_campsite_rating_stats(db, "site-1")

    db.collection("campsites").document("site-1").collection("ratings").document(
        "entrant-1").delete()
    main.update_campsite_rating_stats(db, "site-1")

    saved = totals(db)
    assert saved["ratingCount"] == 1
    assert saved["ratingSum"] == 5


def test_removing_the_last_rating_empties_the_totals(db):
    campsite(db, count=1, total=4)
    rating(db, "entrant-1", 4)
    main.update_campsite_rating_stats(db, "site-1")

    db.collection("campsites").document("site-1").collection("ratings").document(
        "entrant-1").delete()
    main.update_campsite_rating_stats(db, "site-1")

    saved = totals(db)
    assert saved["ratingCount"] == 0
    assert saved["ratingSum"] == 0


def test_stars_outside_one_to_five_are_ignored(db):
    campsite(db)
    rating(db, "entrant-1", 4)
    db.collection("campsites").document("site-1").collection("ratings").document(
        "sloppy").set({"reservationId": "stay-1", "stars": 99})

    main.update_campsite_rating_stats(db, "site-1")

    saved = totals(db)
    assert saved["ratingCount"] == 1
    assert saved["ratingSum"] == 4


def test_a_missing_campsite_is_skipped(db):
    db.collection("campsites").document("gone").collection("ratings").document(
        "entrant-1").set({"reservationId": "stay-1", "stars": 4})

    main.update_campsite_rating_stats(db, "gone")

    assert db.collection("campsites").document("gone").get().exists is False


def test_repeated_delivery_writes_the_same_totals(db):
    campsite(db)
    rating(db, "entrant-1", 4)
    main.update_campsite_rating_stats(db, "site-1")
    main.update_campsite_rating_stats(db, "site-1")

    saved = totals(db)
    assert saved["ratingCount"] == 1
    assert saved["ratingSum"] == 4


def test_trigger_entry_point_reads_the_campsite_from_the_event(admin_db):
    campsite(admin_db)
    rating(admin_db, "entrant-1", 4)
    event = SimpleNamespace(params={"campsiteId": "site-1", "raterId": "entrant-1"})

    main.update_rating_stats.__wrapped__(event)

    saved = totals(admin_db)
    assert saved["ratingCount"] == 1
    assert saved["ratingSum"] == 4
