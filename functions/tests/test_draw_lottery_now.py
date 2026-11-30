# Purpose: tests for the draw_lottery_now callable (US 02.05.01), which lets
# an owner close a lottery's registration and draw it at once instead of
# waiting for the 5-minute schedule. They call draw_lottery_for_owner
# against the Firestore emulator with a `now` of their own, and the
# decorated callable once through its HTTP entry point.
#
# Outstanding issues:
# - Winners are random, so the tests check how many won, not who.
#
# AI use: Claude Opus 5.5 (Anthropic), used through Claude Code, helped
# Sashreek Addanki write these tests on November 29, 2026, following
# test_draw_lotteries.py and test_waiting_list_contacts.py. It helped with
# the test cases and the Python code. Sashreek Addanki reviewed them.
#
# Claude Opus 5.5 (Anthropic), used through Claude Code, also helped
# Sashreek Addanki check the notices' last day to join instead of ISO times, on November 30, 2026. Sashreek Addanki
# reviewed it.
"""Tests for draw_lottery_now, against the Firestore emulator (US 02.05.01)."""

from datetime import datetime, timedelta, timezone

import pytest
from flask import Flask, request
from firebase_functions import https_fn

import main


def test_an_owner_draws_their_open_lottery_straight_away(db):
    now = datetime.now(timezone.utc)
    _seed_owner(db, "owner-1")
    lottery_ref = _create_lottery(db, number_of_winners=2, registration_closes=now + timedelta(days=3))
    _create_entries(lottery_ref, ["alice", "bob", "carol", "dave"])

    result = main.draw_lottery_for_owner(db, "owner-1", {"lotteryId": lottery_ref.id}, now)

    assert result == {"winners": 2, "entries": 4}
    lottery = lottery_ref.get().to_dict()
    assert lottery["status"] == "DRAWN"
    # Registration ends when the owner drew, not on its old closing date.
    assert abs(lottery["registrationCloses"].timestamp() - now.timestamp()) < 0.001
    assert sorted(_entry_statuses(lottery_ref).values()) == ["NOT_SELECTED", "NOT_SELECTED", "WON", "WON"]
    notifications = _notifications(db)
    assert len(notifications) == 4
    assert sum(1 for n in notifications if n["type"] == "WIN") == 2
    # The owner drew today, so today is the last day anyone could join.
    assert all(f"to {_last_day(now)}." in n["body"] for n in notifications)
    assert not any(now.isoformat() in n["body"] for n in notifications)


def test_an_already_closed_registration_keeps_its_closing_time(db):
    # The schedule hasn't drawn it yet, so the button is still there.
    now = datetime.now(timezone.utc)
    closed = now - timedelta(days=2)
    _seed_owner(db, "owner-1")
    lottery_ref = _create_lottery(db, number_of_winners=1, registration_closes=closed)
    _create_entries(lottery_ref, ["alice", "bob"])

    main.draw_lottery_for_owner(db, "owner-1", {"lotteryId": lottery_ref.id}, now)

    lottery = lottery_ref.get().to_dict()
    assert lottery["status"] == "DRAWN"
    assert abs(lottery["registrationCloses"].timestamp() - closed.timestamp()) < 0.001
    notifications = _notifications(db)
    assert all(f"to {_last_day(closed)}." in n["body"] for n in notifications)
    assert not any(f"to {_last_day(now)}." in n["body"] for n in notifications)


def test_a_co_owner_can_draw_a_shared_lottery(db):
    now = datetime.now(timezone.utc)
    _seed_owner(db, "co-owner")
    lottery_ref = _create_lottery(db, number_of_winners=1, registration_closes=now + timedelta(days=3),
                                  owner_ids=["owner-1", "co-owner"])
    _create_entries(lottery_ref, ["alice"])

    main.draw_lottery_for_owner(db, "co-owner", {"lotteryId": lottery_ref.id}, now)

    assert lottery_ref.get().get("status") == "DRAWN"


@pytest.mark.parametrize("profile", [
    {"roles": ["ENTRANT", "OWNER"]},
    {"roles": ["ENTRANT"]},
    {"roles": ["ENTRANT", "OWNER"], "ownerBanned": True},
    {"roles": ["ENTRANT", "OWNER"], "removed": True},
])
def test_only_an_active_owner_of_the_lottery_can_draw_it(db, profile):
    now = datetime.now(timezone.utc)
    # The first case is an active owner of some other lottery.
    caller = "stranger" if profile == {"roles": ["ENTRANT", "OWNER"]} else "owner-1"
    db.document(f"profiles/{caller}").set(profile)
    lottery_ref = _create_lottery(db, number_of_winners=1, registration_closes=now + timedelta(days=3))
    _create_entries(lottery_ref, ["alice"])

    with pytest.raises(https_fn.HttpsError) as error:
        main.draw_lottery_for_owner(db, caller, {"lotteryId": lottery_ref.id}, now)

    assert error.value.code == https_fn.FunctionsErrorCode.PERMISSION_DENIED
    assert lottery_ref.get().get("status") == "OPEN"
    assert _notifications(db) == []


def test_a_drawn_lottery_isnt_drawn_again(db):
    now = datetime.now(timezone.utc)
    _seed_owner(db, "owner-1")
    lottery_ref = _create_lottery(db, number_of_winners=1, registration_closes=now + timedelta(days=3))
    _create_entries(lottery_ref, ["alice", "bob"])
    main.draw_lottery_for_owner(db, "owner-1", {"lotteryId": lottery_ref.id}, now)
    drawn_once = _entry_statuses(lottery_ref)

    with pytest.raises(https_fn.HttpsError) as error:
        main.draw_lottery_for_owner(db, "owner-1", {"lotteryId": lottery_ref.id}, now)

    assert error.value.code == https_fn.FunctionsErrorCode.FAILED_PRECONDITION
    assert _entry_statuses(lottery_ref) == drawn_once
    assert len(_notifications(db)) == 2


def test_a_lottery_whose_registration_hasnt_opened_isnt_drawn(db):
    now = datetime.now(timezone.utc)
    _seed_owner(db, "owner-1")
    lottery_ref = _create_lottery(db, number_of_winners=1, registration_closes=now + timedelta(days=10),
                                  registration_opens=now + timedelta(days=1))

    with pytest.raises(https_fn.HttpsError) as error:
        main.draw_lottery_for_owner(db, "owner-1", {"lotteryId": lottery_ref.id}, now)

    assert error.value.code == https_fn.FunctionsErrorCode.FAILED_PRECONDITION
    assert lottery_ref.get().get("status") == "OPEN"


@pytest.mark.parametrize("data", [None, {}, {"lotteryId": ""}, {"lotteryId": "a/b"}, {"lotteryId": 5}])
def test_a_missing_or_bad_lottery_id_is_refused(db, data):
    with pytest.raises(https_fn.HttpsError) as error:
        main.draw_lottery_for_owner(db, "owner-1", data, datetime.now(timezone.utc))

    assert error.value.code == https_fn.FunctionsErrorCode.INVALID_ARGUMENT


def test_a_lottery_that_doesnt_exist_is_not_found(db):
    _seed_owner(db, "owner-1")

    with pytest.raises(https_fn.HttpsError) as error:
        main.draw_lottery_for_owner(db, "owner-1", {"lotteryId": "missing"}, datetime.now(timezone.utc))

    assert error.value.code == https_fn.FunctionsErrorCode.NOT_FOUND


def test_the_callable_draws_for_the_signed_in_owner(admin_db, monkeypatch):
    """Runs the decorated callable through its HTTP entry point, stubbing only Auth."""
    now = datetime.now(timezone.utc)
    _seed_owner(admin_db, "owner-1")
    lottery_ref = _create_lottery(admin_db, number_of_winners=1, registration_closes=now + timedelta(days=3))
    _create_entries(lottery_ref, ["alice", "bob"])
    monkeypatch.setattr(https_fn._util, "_on_call_check_auth_token", lambda _: {"uid": "owner-1"})
    app = Flask(__name__)

    with app.test_request_context("/draw_lottery_now", method="POST",
                                  json={"data": {"lotteryId": lottery_ref.id}}):
        response = main.draw_lottery_now(request._get_current_object())

    assert response.status_code == 200
    assert response.get_json() == {"result": {"winners": 1, "entries": 2}}
    assert lottery_ref.get().get("status") == "DRAWN"


def _seed_owner(db, uid):
    db.document(f"profiles/{uid}").set({"roles": ["ENTRANT", "OWNER"], "ownerBanned": False, "removed": False})


def _create_lottery(db, number_of_winners, registration_closes, registration_opens=None, owner_ids=None):
    lottery_ref = db.collection("lotteries").document()
    data = {
        "ownerId": "owner-1",
        "name": "Moose Lake Lottery",
        "campsiteIds": ["campsite-1"],
        "registrationOpens": registration_opens or registration_closes - timedelta(days=7),
        "registrationCloses": registration_closes,
        "stayStart": "2027-07-01",
        "stayEnd": "2027-07-05",
        "numberOfWinners": number_of_winners,
        "status": "OPEN",
        "entryCount": 0,
    }
    if owner_ids is not None:
        data["ownerIds"] = owner_ids
    lottery_ref.set(data)
    return lottery_ref


def _create_entries(lottery_ref, entrant_ids):
    for entrant_id in entrant_ids:
        lottery_ref.collection("entries").document(entrant_id).set(
            {"entrantId": entrant_id, "joinedAt": datetime.now(timezone.utc), "status": "WAITING"}
        )


def _entry_statuses(lottery_ref):
    return {entry.id: entry.get("status") for entry in lottery_ref.collection("entries").stream()}


def _notifications(db):
    return [doc.to_dict() for doc in db.collection("notifications").stream()]


def _last_day(closes):
    """The last day to join a registration that closes at `closes`, as a notice writes it."""
    return main._notice_date(closes - timedelta(microseconds=1))
