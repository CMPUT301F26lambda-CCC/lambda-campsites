# Feature owner: Lalith Valluru. Last updated: 2026-11-03 (Flow 8).
# OpenAI GPT-6 (OpenAI), through Codex, assisted with source lottery IDs in draw notices; human review pending.

# Flow 5: Lalith Valluru, 2026-11-03. OpenAI GPT-6 (OpenAI), through Codex, assisted
# with draw metadata/edge-case coverage; human review pending.
# Last updated: 2026-11-03 (Flow 12).
# Purpose: the app's Cloud Functions, the server side of the design in
# docs/architecture.md section 4. They do the work the app can't be
# trusted to do itself, like drawing lotteries and sending pushes. They run
# with the Admin SDK, which skips the security rules, so each one checks
# what it needs on its own.
#
# Outstanding issues:
# - Flow 12: contact callable deployment and shared-project verification remain pending (#129).
# - The clean-up triggers (#113) run once per change. Python Firestore
#   triggers have no retry option, so if one fails partway, whatever is left
#   stays until it's run again by hand. Every step is safe to run twice.
# - "Upcoming" in the clean-up means the stay hasn't ended by today's date
#   in UTC, the same day boundary the rules use for cancelling.
# - send_push only clears a token when FCM says it's unregistered. Any
#   other send error, like FCM being down, fails the function and that
#   push is lost. Retrying could send the same push twice, and the in-app
#   notification is there either way.
# - send_push only runs for notifications. Messages get a trigger with #112.
# - A lottery the draw can't finish is logged and left OPEN instead of
#   being marked failed. That way nothing about it changes until someone
#   reads the log and fixes its document, and the next run tries again.
# - Notice dates are read in Alberta time, where every campsite is. On a
#   phone in another time zone, the lottery screen can show a last day to
#   join one day off from the notice.
#
# AI use: Claude Opus 5.5 (Anthropic), used through Claude Code, helped write
# this file in October 2026, starting from the file `firebase init` creates.
# It helped with the comments and the Python syntax. Sashreek Addanki reviewed
# it and committed it.
#
# drawLotteries and sendPush were coded by Aarush Bhat with the assistance of
# Claude Sonnet 5 (Anthropic), through Claude Code, in November 2026,
# following docs/architecture.md section 4. Aarush Bhat reviewed and
# committed them.
#
# Claude Opus 5.5 (Anthropic), used through Claude Code, also helped
# Sashreek Addanki make the draw skip a lottery it can't draw instead of
# stopping, recheck inside the draw transaction that registration has
# closed, tidy the imports and spacing a merge left doubled, and clear a
# push token FCM says is stale, on November 1, 2026. Sashreek Addanki
# reviewed them.
# Flow 12 feature owner: Lalith Valluru. OpenAI GPT-6 (OpenAI), through Codex,
# assisted with owner_waiting_list_contacts, its contact projection and validation.
# Human review pending.
# Issue #151: GPT-6 (OpenAI), through Codex, assisted me with the callable's
# Admin SDK client setup; emulator clients stay in test fixtures.
# Issue #35: GPT-6 (OpenAI), through Codex, assisted with the owner-rejection
# notification trigger, transient write retries, and regression tests. Human review is pending.
#
# Claude Opus 5.5 (Anthropic), used through Claude Code, also helped
# Sashreek Addanki write clean_up_campsite, clean_up_profile and
# clean_up_image, and move the notice retry into _create_notice_once so they
# share it, on November 27, 2026 (#113). Sashreek Addanki reviewed them.
# It also helped Sashreek Addanki make clean_up_campsite rebuild a shared
# lottery's ownerIds, on November 28, 2026. Sashreek Addanki reviewed it.
# Flow 27 (#195, #196): GLM 5.3 Flash (Z.ai), through OpenCode, helped Raghav
# Sethi write update_rating_stats, its deletion handling and its emulator
# tests, in November 2026. Human review is pending.
# Issue #194: DeepSeek V4.1 Flash Free (DeepSeek), through OpenCode, helped let every
# owner of a multi-owner lottery use its waiting-list callables; human review pending.
#
# Claude Opus 5.5 (Anthropic), used through Claude Code, also helped
# Sashreek Addanki add draw_lottery_now, which lets an owner close
# registration and draw at once, and share the draw between it and
# draw_lotteries, on November 29, 2026. Sashreek Addanki reviewed it.
#
# Claude Opus 5.5 (Anthropic), used through Claude Code, also helped
# Sashreek Addanki write notice dates like "Sep 17, 2027" instead of ISO
# text, show a lottery's last day to join instead of the instant it closes,
# and leave the long reservation ID out of pushes, on November 30, 2026.
# Sashreek Addanki reviewed it.
"""Cloud Functions for Lambda Campsite.

docs/architecture.md section 4 lists every function: drawLotteries,
draw_lottery_now, sendPush, updateRatingStats, cleanUpCampsite,
cleanUpProfile and cleanUpImage. Each one gets added here by its own issue.
"""

import random
import re
from uuid import UUID
from hashlib import sha256
from datetime import date, datetime, timedelta, timezone
from time import sleep
from zoneinfo import ZoneInfo

from firebase_admin import firestore, initialize_app, messaging, storage
from firebase_functions import firestore_fn, logger, scheduler_fn, https_fn
from firebase_functions.options import set_global_options
from google.api_core.exceptions import (
    Aborted, AlreadyExists, DeadlineExceeded, InternalServerError, NotFound,
    ServiceUnavailable, TooManyRequests,
)
from google.cloud.firestore_v1.base_query import FieldFilter

# At most 10 copies of each function run at once, so a bug or a burst of
# requests can't start hundreds of them and run up a bill.
set_global_options(max_instances=10)

initialize_app()

# A push shows its text exactly as written, so notices spell dates out the
# way the app does, like "Sep 17, 2027", instead of leaving ISO text for the
# phone. Times are read in Alberta time, where every campsite is.
NOTICE_ZONE = ZoneInfo("America/Edmonton")


def _notice_date(value) -> str:
    """`value` as a date like "Sep 17, 2027".

    `value` is a date, an ISO date string like the ones reservations store,
    or a datetime with a time zone, which is read in Alberta time. Anything
    else comes back as plain text, so a bad value never stops a notice.
    """
    if isinstance(value, datetime):
        value = value.astimezone(NOTICE_ZONE).date()
    elif isinstance(value, str):
        try:
            value = date.fromisoformat(value)
        except ValueError:
            return value
    if not isinstance(value, date):
        return str(value)
    return f"{value:%b} {value.day}, {value.year}"


# Flow 12 feature owner: Lalith Valluru. OpenAI GPT-6 through Codex assisted
# with authenticated contact projection and validation. Human review pending.
@https_fn.on_call()
def owner_waiting_list_contacts(request: https_fn.CallableRequest) -> dict:
    """US 02.09.01: return only contacts for an active owner's lottery entries."""
    if request.auth is None:
        raise https_fn.HttpsError(https_fn.FunctionsErrorCode.UNAUTHENTICATED, "Sign in first.")
    return waiting_list_contacts(firestore.client(), request.auth.uid, request.data)


def waiting_list_contacts(db, uid, data):
    """Validate ownership and membership before exposing a minimal contact projection.

    Direct profile reads remain private under firestore.rules. IDs are bounded to
    100 per request; the app batches larger lists. No contact data is logged.
    """
    def valid_id(value):
        return isinstance(value, str) and 0 < len(value) <= 1500 and "/" not in value and value not in (".", "..")

    if not isinstance(data, dict) or not valid_id(data.get("lotteryId")):
        raise https_fn.HttpsError(https_fn.FunctionsErrorCode.INVALID_ARGUMENT, "A lottery ID is required.")
    ids = data.get("entrantIds")
    if not isinstance(ids, list) or len(ids) > 100 or not all(valid_id(value) for value in ids):
        raise https_fn.HttpsError(https_fn.FunctionsErrorCode.INVALID_ARGUMENT, "Request up to 100 entrant IDs.")
    return _waiting_list_contacts_transaction(db.transaction(), db, uid, data["lotteryId"], list(dict.fromkeys(ids)))


def _is_lottery_owner(lottery, uid):
    """Whether `uid` runs this lottery (US 02.04.08).

    Lotteries saved before multi-owner support only have `ownerId`, so a
    missing or empty `ownerIds` falls back to that field.
    """
    owners = lottery.get("ownerIds")
    if isinstance(owners, list) and owners:
        return uid in owners
    return lottery.get("ownerId") == uid


@firestore.transactional
def _waiting_list_contacts_transaction(transaction, db, uid, lottery_id, ids):
    """Read authorization and projections together; retries recheck ownership/membership."""
    owner = db.document(f"profiles/{uid}").get(transaction=transaction).to_dict() or {}
    lottery_ref = db.document(f"lotteries/{lottery_id}")
    lottery = lottery_ref.get(transaction=transaction).to_dict() or {}
    if ("OWNER" not in owner.get("roles", []) or owner.get("ownerBanned", False)
            or owner.get("removed", False) or not _is_lottery_owner(lottery, uid)):
        raise https_fn.HttpsError(https_fn.FunctionsErrorCode.PERMISSION_DENIED, "This waiting list is not available to you.")
    result = []
    for entrant_id in ids:
        entry = lottery_ref.collection("entries").document(entrant_id).get(transaction=transaction)
        if not entry.exists:
            continue
        profile = db.document(f"profiles/{entrant_id}").get(transaction=transaction).to_dict() or {}
        if profile.get("removed", False):
            profile = {}
        def text(field):
            value = profile.get(field)
            return value.strip() if isinstance(value, str) and value.strip() else None
        result.append({"entrantId": entrant_id, "name": text("name") or "",
                       "email": text("email"), "phone": text("phone")})
    return {"contacts": result}


# Issues #37 and #38: Lalith Valluru. GPT-6 through Codex assisted with
# authenticated sending, deduplication and storing a private history record.
@https_fn.on_call()
def send_waiting_list_notification(request: https_fn.CallableRequest) -> dict:
    """Send one owner's message to the selected lottery's current waiting list."""
    if request.auth is None:
        raise https_fn.HttpsError(https_fn.FunctionsErrorCode.UNAUTHENTICATED, "Sign in first.")
    return send_waiting_list_message(firestore.client(), request.auth.uid, request.data)


def send_waiting_list_message(db, uid, data):
    """Validate the message before starting its Firestore transaction."""
    invalid = https_fn.FunctionsErrorCode.INVALID_ARGUMENT
    if not isinstance(data, dict):
        raise https_fn.HttpsError(invalid, "A lottery and message are required.")
    lottery_id, message, request_id = (data.get(key) for key in ("lotteryId", "message", "requestId"))
    if (not isinstance(lottery_id, str) or not lottery_id or "/" in lottery_id
            or lottery_id in (".", "..") or len(lottery_id.encode("utf-8")) > 1500):
        raise https_fn.HttpsError(invalid, "Invalid lottery ID.")
    if not isinstance(message, str) or not 1 <= len(message.strip()) <= 500:
        raise https_fn.HttpsError(invalid, "Enter a message of 1 to 500 characters.")
    try:
        request_id = str(UUID(request_id))
    except (AttributeError, ValueError, TypeError):
        raise https_fn.HttpsError(invalid, "Invalid send request ID.")
    history = db.document(f"profiles/{uid}/sentNotifications/{request_id}")
    lottery = db.document(f"lotteries/{lottery_id}")
    message = message.strip()
    _capture_waiting_list(db.transaction(), db, uid, lottery, history, message)
    while True:
        count = _send_waiting_list_batch(db.transaction(), db, uid, lottery, history, message)
        if count is not None:
            return {"recipientCount": count}


def _owned_waiting_list_lottery(transaction, db, uid, lottery_ref):
    """Check that the caller can still send messages for this lottery."""
    owner = db.document(f"profiles/{uid}").get(transaction=transaction).to_dict() or {}
    lottery = lottery_ref.get(transaction=transaction).to_dict() or {}
    if ("OWNER" not in owner.get("roles", []) or owner.get("ownerBanned", False)
            or owner.get("removed", False) or not _is_lottery_owner(lottery, uid)):
        raise https_fn.HttpsError(https_fn.FunctionsErrorCode.PERMISSION_DENIED, "This lottery is unavailable.")

    return lottery


WAITING_LIST_BATCH_SIZE = 200


@firestore.transactional
def _capture_waiting_list(transaction, db, uid, lottery_ref, history_ref, message):
    """Save the full audience atomically before any recipient is notified."""
    lottery = _owned_waiting_list_lottery(transaction, db, uid, lottery_ref)
    previous = history_ref.get(transaction=transaction).to_dict()
    if previous is not None:
        if previous["lotteryId"] != lottery_ref.id or previous["message"] != message:
            raise https_fn.HttpsError(https_fn.FunctionsErrorCode.ALREADY_EXISTS, "This request has already been used.")
        return

    waiting = (lottery_ref.collection("entries")
               .where(filter=FieldFilter("status", "==", "WAITING")).order_by("__name__"))
    recipient_ids = [entry.id for entry in waiting.stream(transaction=transaction)]
    if not recipient_ids:
        raise https_fn.HttpsError(https_fn.FunctionsErrorCode.FAILED_PRECONDITION, "No entrants to notify.")
    total = len(recipient_ids)
    for offset in range(0, total, WAITING_LIST_BATCH_SIZE):
        page = history_ref.collection("audience").document(str(offset))
        transaction.create(page, {"ids": recipient_ids[offset:offset + WAITING_LIST_BATCH_SIZE]})
    transaction.create(history_ref, {
        "lotteryId": lottery_ref.id, "lotteryName": lottery.get("name") or lottery_ref.id,
        "message": message, "sentAt": firestore.SERVER_TIMESTAMP,
        "recipientCount": 0, "complete": False, "audienceSize": total,
    })


@firestore.transactional
def _send_waiting_list_batch(transaction, db, uid, lottery_ref, history_ref, message):
    """Commit notifications and advance the saved audience cursor together."""
    _owned_waiting_list_lottery(transaction, db, uid, lottery_ref)
    previous = history_ref.get(transaction=transaction).to_dict()
    if previous is not None:
        if previous["lotteryId"] != lottery_ref.id or previous["message"] != message:
            raise https_fn.HttpsError(https_fn.FunctionsErrorCode.ALREADY_EXISTS, "This request has already been used.")
        if "recipientIds" in previous:
            return len(previous["recipientIds"])
        if previous["complete"]:
            return previous["recipientCount"]

    if previous is None or "audienceSize" not in previous:
        raise https_fn.HttpsError(https_fn.FunctionsErrorCode.FAILED_PRECONDITION,
                                 "The original recipient list is unavailable.")
    offset = previous["recipientCount"]
    page = history_ref.collection("audience").document(str(offset))
    selected = page.get(transaction=transaction).get("ids")
    profiles = {doc.id: doc.to_dict() or {} for doc in db.get_all(
        [db.document(f"profiles/{entrant_id}") for entrant_id in selected], transaction=transaction
    )}
    lottery_name = previous["lotteryName"]
    for entrant_id in selected:
        profile = profiles.get(entrant_id, {})
        name = profile.get("name")
        name = name.strip()[:200] if isinstance(name, str) and not profile.get("removed") else ""
        transaction.create(history_ref.collection("recipients").document(entrant_id), {"name": name})
        notification_id = sha256(f"{uid}/{history_ref.id}/{entrant_id}".encode()).hexdigest()
        transaction.create(db.collection("notifications").document(notification_id), {
            "recipientId": entrant_id,
            "type": "WAITING_LIST_MESSAGE",
            "title": lottery_name,
            "body": message,
            "lotteryId": lottery_ref.id,
            "sentAt": firestore.SERVER_TIMESTAMP,
            "read": False,
        })

    count = offset + len(selected)
    complete = count == previous["audienceSize"]
    transaction.update(history_ref, {"recipientCount": count, "complete": complete})
    transaction.delete(page)
    return count if complete else None


@scheduler_fn.on_schedule(schedule="every 5 minutes")
def draw_lotteries(event: scheduler_fn.ScheduledEvent) -> None:
    """Draws every lottery whose registration has closed (US 02.04.06, 02.05.01)."""
    draw_due_lotteries(firestore.client(), datetime.now(timezone.utc))


def draw_due_lotteries(db, now):
    """The query and loop `draw_lotteries` runs on its schedule.

    Split out so tests can call it directly, with a `now` of their own,
    instead of waiting for the schedule to fire.
    """
    due = (
        db.collection("lotteries")
        .where(filter=FieldFilter("status", "==", "OPEN"))
        .where(filter=FieldFilter("registrationCloses", "<=", now))
    )
    for snapshot in due.stream():
        # One lottery that can't be drawn mustn't stop the rest. Results come
        # in registrationCloses order, so the same broken lottery would come
        # first on every run and block every lottery that closes after it.
        # It stays OPEN, so the log says which one to look at.
        try:
            _draw_lottery(db, snapshot.reference, now)
        except Exception as error:
            logger.error(f"Couldn't draw lottery {snapshot.id}: {error!r}")


def _draw_lottery(db, lottery_ref, now):
    _draw_in_transaction(db.transaction(), db, lottery_ref, now)


@firestore.transactional
def _draw_in_transaction(transaction, db, lottery_ref, now):
    lottery = lottery_ref.get(transaction=transaction).to_dict()
    # Drawn by an earlier run already: the schedule can fire more than once
    # for the same lottery before a draw finishes.
    if lottery is None or lottery.get("status") != "OPEN":
        return
    # The owner can still move registrationCloses while the lottery is OPEN,
    # so registration may have reopened since the query found it.
    if lottery["registrationCloses"] > now:
        return
    _draw_open_lottery(transaction, db, lottery_ref, lottery, now)


# Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
# Addanki write draw_lottery_now, and keep a closing time that has already
# passed, on November 29, 2026. Sashreek Addanki reviewed it.
@https_fn.on_call()
def draw_lottery_now(request: https_fn.CallableRequest) -> dict:
    """Closes one lottery's registration now and draws it straight away (US 02.05.01).

    The scheduled draw waits up to 5 minutes after registration closes. This
    lets an owner end registration early and see the results at once.
    """
    if request.auth is None:
        raise https_fn.HttpsError(https_fn.FunctionsErrorCode.UNAUTHENTICATED, "Sign in first.")
    return draw_lottery_for_owner(firestore.client(), request.auth.uid, request.data,
                                  datetime.now(timezone.utc))


def draw_lottery_for_owner(db, uid, data, now):
    """What draw_lottery_now runs, split out so tests can pass their own `now`.

    Only an active owner of the lottery can draw it, and only while it's OPEN
    and its registration has opened. A registration still open closes at
    `now`, then the draw runs exactly as the scheduled one does, in the same
    transaction.
    Returns how many entrants won out of how many were waiting.
    """
    lottery_id = data.get("lotteryId") if isinstance(data, dict) else None
    if not isinstance(lottery_id, str) or not 0 < len(lottery_id) <= 1500 or "/" in lottery_id:
        raise https_fn.HttpsError(https_fn.FunctionsErrorCode.INVALID_ARGUMENT, "A lottery ID is required.")
    lottery_ref = db.document(f"lotteries/{lottery_id}")
    _draw_now_in_transaction(db.transaction(), db, uid, lottery_ref, now)
    drawn = lottery_ref.get().to_dict() or {}
    return {"winners": drawn.get("drawnWinnerCount", 0), "entries": drawn.get("drawnEntryCount", 0)}


@firestore.transactional
def _draw_now_in_transaction(transaction, db, uid, lottery_ref, now):
    """Checks the owner and the lottery, then draws it, all in one transaction."""
    owner = db.document(f"profiles/{uid}").get(transaction=transaction).to_dict() or {}
    lottery = lottery_ref.get(transaction=transaction).to_dict()
    if lottery is None:
        raise https_fn.HttpsError(https_fn.FunctionsErrorCode.NOT_FOUND, "There's no such lottery.")
    if ("OWNER" not in owner.get("roles", []) or owner.get("ownerBanned", False)
            or owner.get("removed", False) or not _is_lottery_owner(lottery, uid)):
        raise https_fn.HttpsError(https_fn.FunctionsErrorCode.PERMISSION_DENIED,
                                  "Only this lottery's owners can draw it.")
    if lottery.get("status") != "OPEN":
        raise https_fn.HttpsError(https_fn.FunctionsErrorCode.FAILED_PRECONDITION,
                                  "This lottery has already been drawn or has ended.")
    if lottery["registrationOpens"] > now:
        raise https_fn.HttpsError(https_fn.FunctionsErrorCode.FAILED_PRECONDITION,
                                  "Registration hasn't opened yet.")
    _draw_open_lottery(transaction, db, lottery_ref, lottery, now, close_registration=True)


def _draw_open_lottery(transaction, db, lottery_ref, lottery, now, close_registration=False):
    """Picks the winners of an OPEN lottery whose checks have passed.

    Shared by the scheduled draw and draw_lottery_now. It does every read
    before any write, as a Firestore transaction needs. With
    `close_registration`, a registration still open closes at `now`, so the
    lottery shows when the owner ended it; one already closed keeps its time.
    """
    waiting = (
        lottery_ref.collection("entries")
        .where(filter=FieldFilter("status", "==", "WAITING"))
        .get(transaction=transaction)
    )
    # Read public campsite labels before any transaction writes; retain a draw-time snapshot.
    campsite_names = []
    for campsite_id in lottery.get("campsiteIds", []):
        campsite = db.collection("campsites").document(campsite_id).get(transaction=transaction).to_dict() or {}
        if isinstance(campsite.get("name"), str) and campsite["name"].strip():
            campsite_names.append(campsite["name"].strip())
    winners = random.sample(waiting, k=min(lottery["numberOfWinners"], len(waiting)))
    winner_ids = {entry.id for entry in winners}
    # An owner closing registration early ends it now, and the notices say so.
    # A registration that already closed keeps its own closing time, so
    # nothing reports a later one.
    closes = min(now, lottery["registrationCloses"]) if close_registration else lottery["registrationCloses"]

    for entry in waiting:
        won = entry.id in winner_ids
        transaction.update(entry.reference, {"status": "WON" if won else "NOT_SELECTED"})
        notification = db.collection("notifications").document()
        transaction.set(notification, _lottery_notification(entry.get("entrantId"), lottery["name"], won,
            lottery_ref.id, campsite_names or lottery.get("campsiteIds", []), lottery["registrationOpens"], closes))

    drawn = {
        "status": "DRAWN", "drawnAt": firestore.SERVER_TIMESTAMP,
        "drawnWinnerCount": len(winner_ids), "drawnEntryCount": len(waiting),
        "drawnCampsiteNames": campsite_names,
    }
    if closes != lottery["registrationCloses"]:
        drawn["registrationCloses"] = closes
    transaction.update(lottery_ref, drawn)


def _lottery_notification(recipient_id, lottery_name, won, lottery_id, campsite_names, registration_opens, registration_closes):
    """A WIN or LOSE notice with a stable source lottery ID for booking handoff."""
    if won:
        title = "You won the lottery"
        body = f"You won the lottery for {lottery_name}."
        notification_type = "WIN"
    else:
        title = "You weren't selected"
        body = f"You weren't selected in the lottery for {lottery_name}."
        notification_type = "LOSE"
    # Keep public campsite labels and the registration period readable even after a lottery is removed.
    # Registration closes at the start of the day after its last day, so the
    # notice ends on the day before, the last day anyone could join.
    last_day = registration_closes - timedelta(microseconds=1)
    body += (f" Campsites: {', '.join(campsite_names)}."
             f" Registration: {_notice_date(registration_opens)} to {_notice_date(last_day)}.")
    return {
        "recipientId": recipient_id,
        "lotteryId": lottery_id,
        "type": notification_type,
        "title": title,
        "body": body,
        "sentAt": firestore.SERVER_TIMESTAMP,
        "read": False,
    }


# Flow 21 (#201, #56): GPT-6 through Codex assisted Lalith Valluru with
# confirmation notices, scheduled recovery and emulator regression tests. Deployment remains required.
@firestore_fn.on_document_created(document="reservations/{reservationId}")
def notify_confirmed_reservation(event: firestore_fn.Event) -> None:
    """Create the guest's receipt after the booking transaction commits."""
    if event.data is None:
        return
    create_confirmation_notification(firestore.client(), event.params["reservationId"],
                                     event.data.to_dict())


def create_confirmation_notification(db, reservation_id, reservation):
    """Persist one receipt per booking, independent of the guest's push preference.

    Use event data so delayed or duplicate events cannot change the original receipt.
    The shared writer retries transient failures and a deterministic ID makes retries safe.
    Existing send_push handles FCM and notification opt-out; the inbox copy remains available.
    """
    if not reservation or reservation.get("status") != "CONFIRMED":
        return
    guest_id = reservation.get("guestId")
    if not guest_id:
        return
    campsite = reservation.get("campsiteName") or "your campsite"
    number = reservation_id[:8].upper()
    _create_notice_once(db, sha256(f"reservation-confirmed/{reservation_id}".encode()).hexdigest(), {
        "recipientId": guest_id,
        "type": "RESERVATION_CONFIRMED",
        "title": "Reservation confirmed",
        "body": (f"Your reservation at {campsite} is confirmed. "
                 f"Stay: {_notice_date(reservation.get('checkIn'))} to {_notice_date(reservation.get('checkOut'))}. "
                 f"Reservation number: {number}. Reservation ID: {reservation_id}."),
        "sentAt": firestore.SERVER_TIMESTAMP,
        "read": False,
    })


@scheduler_fn.on_schedule(schedule="every 5 minutes")
def recover_reservation_confirmations(event: scheduler_fn.ScheduledEvent) -> None:
    """Recover missing booking receipts even if the creation trigger exhausted its retries."""
    recover_confirmation_notifications(firestore.client())


def recover_confirmation_notifications(db, page_size=200):
    """Reconcile a bounded page of durable booking records against their inbox receipts.

    Reservations are the durable source: client rules only create CONFIRMED bookings,
    retain their original receipt fields, and do not allow deleting them. A later
    cancellation/rejection must not hide an earlier booking whose trigger failed.
    A fixed server-only rollout timestamp excludes all bookings predating the feature.
    It must be initialized before deploying either confirmation function; never derive
    it from the current run's clock, since that would lose bookings during an outage.
    Server-only cursor state bounds each scheduled run and cycles through all bookings.
    Advance it only after the entire page succeeds, so an outage retries the same page.
    The deterministic notice ID preserves existing notices, including their read state.
    """
    config = db.document("confirmationRecovery/config").get().to_dict() or {}
    started_at = config.get("startedAt")
    if not isinstance(started_at, datetime):
        raise ValueError("Initialize confirmationRecovery/config.startedAt before deploying confirmation functions")
    cursor_ref = db.document("confirmationRecovery/state")
    cursor = (cursor_ref.get().to_dict() or {}).get("lastReservationId")
    query = db.collection("reservations").order_by("__name__").limit(page_size)
    if cursor:
        query = query.start_after({"__name__": db.collection("reservations").document(cursor)})
    bookings = list(query.stream())
    for booking in bookings:
        data = booking.to_dict() or {}
        created_at = data.get("createdAt")
        # Legacy/malformed records without the server booking timestamp are
        # deliberately not backfilled as fresh confirmations.
        if not isinstance(created_at, datetime) or created_at < started_at:
            continue
        if data.get("status") not in ("CONFIRMED", "CANCELLED", "REJECTED"):
            continue
        # These are terminal states of an originally confirmed booking; its
        # campsite, guest and stay dates remain the immutable receipt data.
        create_confirmation_notification(db, booking.id, {**data, "status": "CONFIRMED"})
    cursor_ref.set({"lastReservationId": bookings[-1].id if len(bookings) == page_size else None})


@firestore_fn.on_document_updated(document="reservations/{reservationId}")
def notify_rejected_reservation(event: firestore_fn.Event) -> None:
    """Notify the entrant once when an owner rejects a confirmed reservation."""
    if event.data is None:
        return
    before = event.data.before.to_dict() if event.data.before else None
    after = event.data.after.to_dict() if event.data.after else None
    create_rejection_notification(firestore.client(), event.params["reservationId"], before, after)


def create_rejection_notification(db, reservation_id, before, after):
    """Create one inbox notice for a CONFIRMED-to-REJECTED change.

    A stable document ID prevents duplicate notices if Firestore delivers the
    event more than once or a write succeeds but its response is lost. The
    Python Firestore trigger has no delivery retry option, so retry transient
    write errors here and raise if all attempts fail.
    """
    if not before or not after or before.get("status") != "CONFIRMED" or after.get("status") != "REJECTED":
        return
    guest_id = after.get("guestId")
    if not guest_id or guest_id != before.get("guestId"):
        return
    campsite = after.get("campsiteName") or "your campsite"
    notification_id = sha256(f"reservation-rejected/{reservation_id}".encode()).hexdigest()
    notice = {
        "recipientId": guest_id,
        "type": "RESERVATION_REJECTED",
        "title": "Reservation rejected",
        "body": f"Your reservation at {campsite} was rejected. Your booked dates have been released.",
        "sentAt": firestore.SERVER_TIMESTAMP,
        "read": False,
    }
    _create_notice_once(db, notification_id, notice)


def _create_notice_once(db, notification_id, notice):
    """Creates one notice under a stable ID, retrying brief write failures.

    The stable ID means a trigger Firestore delivers twice, or a write whose
    response was lost, still leaves one notice. Python Firestore triggers
    have no retry option, so this retries transient errors itself and
    raises if every attempt fails.
    """
    notification_ref = db.collection("notifications").document(notification_id)
    transient_errors = (Aborted, DeadlineExceeded, InternalServerError, ServiceUnavailable, TooManyRequests)
    max_attempts = 3
    for attempt in range(max_attempts):
        try:
            notification_ref.create(notice)
            return
        except AlreadyExists:
            return
        except transient_errors:
            if attempt == max_attempts - 1:
                raise
            sleep(2 ** attempt)


@firestore_fn.on_document_written(document="campsites/{campsiteId}/ratings/{raterId}")
def update_rating_stats(event: firestore_fn.Event) -> None:
    """Keeps a campsite's ratingCount and ratingSum current (US 01.13.01, 03.09.01).

    Runs whenever a rating is created, changed or removed. The campsite's
    average rating comes from those two totals, so a rating an admin removes
    stops counting as soon as this runs. Recomputing both totals from the
    ratings subcollection inside a transaction makes the function safe to run
    twice: Firebase can deliver the same trigger more than once, and a repeat
    finds the totals already right and writes nothing.
    """
    update_campsite_rating_stats(firestore.client(), event.params["campsiteId"])


def update_campsite_rating_stats(db, campsite_id):
    """The recompute `update_rating_stats` runs for one campsite.

    Split out so tests can call it directly, without building an event.
    """
    _apply_rating_stats(db.transaction(), db, campsite_id)


@firestore.transactional
def _apply_rating_stats(transaction, db, campsite_id):
    """Recounts the campsite's ratings and saves the totals, if they changed."""
    campsite_ref = db.collection("campsites").document(campsite_id)
    campsite = campsite_ref.get(transaction=transaction).to_dict()
    if campsite is None:
        # The campsite is already gone, so there are no totals to update.
        return
    count = 0
    total = 0
    for rating in campsite_ref.collection("ratings").stream(transaction=transaction):
        stars = (rating.to_dict() or {}).get("stars")
        # The rules only accept 1 to 5, but a doc written by hand could hold
        # anything, and one bad value mustn't poison the whole average.
        if isinstance(stars, int) and 1 <= stars <= 5:
            count += 1
            total += stars
    if campsite.get("ratingCount", 0) == count and campsite.get("ratingSum", 0) == total:
        # A repeated trigger, or a write that didn't change the stars.
        return
    transaction.update(campsite_ref, {"ratingCount": count, "ratingSum": total})


@firestore_fn.on_document_created(document="notifications/{notificationId}")
def send_push(event: firestore_fn.Event) -> None:
    """Sends a push for a new notification, through FCM (US 01.10.01).

    Only notifications trigger this so far. A trigger for new messages
    arrives with #112, once that story defines how a message is stored.
    """
    if event.data is None:
        return
    deliver_push(firestore.client(), event.data.to_dict())


def deliver_push(db, notification):
    """Sends the push for `notification`, if there is one to send.

    If FCM says the recipient's token isn't registered anymore, because the
    app was uninstalled or its data cleared, the token is cleared from the
    profile, so later notifications skip the push instead of failing the
    same way. Split out from send_push so tests can run it with FCM's send
    replaced.
    """
    message = push_for_notification(db, notification)
    if message is None:
        return
    try:
        messaging.send(message)
    except messaging.UnregisteredError:
        profile_ref = db.collection("profiles").document(notification["recipientId"])
        _clear_stale_token(db.transaction(), profile_ref, message.token)


@firestore.transactional
def _clear_stale_token(transaction, profile_ref, stale_token):
    profile = profile_ref.get(transaction=transaction).to_dict()
    # The phone may have saved a new token since the push was built. Only
    # the token FCM rejected gets cleared.
    if profile is not None and profile.get("pushToken") == stale_token:
        transaction.update(profile_ref, {"pushToken": None})


def push_for_notification(db, notification):
    """The FCM message to send for `notification`, or `None` to skip it.

    Split out so tests can check what would be sent without calling FCM,
    which the Firebase emulators don't cover.
    """
    profile = db.collection("profiles").document(notification["recipientId"]).get().to_dict()
    if profile is None or not profile.get("notificationsOn", True) or not profile.get("pushToken"):
        return None
    # Message.token is deprecated in favour of Message.fid, the Firebase
    # Installation ID. The Android side still saves an FCM token, since
    # FirebaseMessagingService's own token callback has the same move
    # pending with no FID-based replacement shipped yet, so both sides stay
    # on the token they actually share.
    return messaging.Message(
        token=profile["pushToken"],
        notification=messaging.Notification(title=notification["title"],
                                            body=_push_body(notification["body"])),
    )


# The full reservation ID stays in the stored notice, where the app hides
# it, but it means nothing on a lock screen. The short reservation number
# before it is what a guest quotes.
_RESERVATION_ID = re.compile(r"\s*Reservation ID: [^\s.]+\.?")


def _push_body(body):
    """The text a push shows for a notice `body`, without its full reservation ID."""
    return _RESERVATION_ID.sub("", body).strip()


# Clean-up (#113). Firestore never deletes a document's subcollections, or
# anything that points at it, so these triggers do it when an admin removes a
# campsite, profile or photo, or someone deletes their own profile
# (US 01.08.01, 03.01.01, 03.02.01, 03.03.01, 03.07.01). Each one is safe to
# run twice.


@firestore_fn.on_document_deleted(document="campsites/{campsiteId}")
def clean_up_campsite(event: firestore_fn.Event) -> None:
    """Runs clean_up_deleted_campsite when a campsite is deleted (US 03.01.01)."""
    if event.data is None:
        return
    clean_up_deleted_campsite(firestore.client(), event.params["campsiteId"],
                              event.data.to_dict() or {}, _today())


def clean_up_deleted_campsite(db, campsite_id, campsite, today):
    """Removes everything that belongs to, or depends on, a deleted campsite.

    - Deletes its subcollections: the availability calendar, and its ratings
      once #111 adds them.
    - Deletes its photo's document, which runs clean_up_image for the file.
    - Takes it out of its OPEN and DRAWN lotteries. A lottery it was the only
      campsite of is ENDED.
    - Cancels its reservations that haven't ended yet.
    - Sends one CAMPSITE_REMOVED notice to its owner, each affected guest and
      each entrant still waiting or holding a win they haven't booked.

    `campsite` is the deleted document's data and `today` is a yyyy-MM-dd
    date. Returns the IDs of everyone it notified.
    """
    campsite_ref = db.collection("campsites").document(campsite_id)
    for subcollection in campsite_ref.collections():
        db.recursive_delete(subcollection)
    if campsite.get("imageId"):
        db.collection("images").document(campsite["imageId"]).delete()

    notices = _campsite_removal_notices(db, campsite_id, campsite, today)

    for lottery_snapshot in db.collection("lotteries").where(
            filter=FieldFilter("campsiteIds", "array_contains", campsite_id)).stream():
        _drop_campsite_from_lottery(db.transaction(), db, lottery_snapshot.reference, campsite_id)

    for reservation in db.collection("reservations").where(
            filter=FieldFilter("campsiteId", "==", campsite_id)).stream():
        data = reservation.to_dict() or {}
        if data.get("status") != "CONFIRMED" or data.get("checkOut", "") <= today:
            continue
        reservation.reference.update({"status": "CANCELLED", "cancelledAt": firestore.SERVER_TIMESTAMP})

    for recipient_id, body in notices.items():
        _create_notice_once(db, sha256(f"campsite-removed/{campsite_id}/{recipient_id}".encode()).hexdigest(), {
            "recipientId": recipient_id,
            "type": "CAMPSITE_REMOVED",
            "title": "Campsite removed",
            "body": body,
            "sentAt": firestore.SERVER_TIMESTAMP,
            "read": False,
        })
    return sorted(notices)


def _campsite_removal_notices(db, campsite_id, campsite, today):
    """The durable record of who to notify that a campsite was removed, and why.

    Computed from the lottery and reservation state before clean-up changes
    it, then persisted under the campsite's own ID. A run resumed after an
    earlier one's notifications failed reads the persisted record instead of
    recomputing it, since by then the lottery and reservation data that
    would normally answer "who was affected" has already been changed by
    that earlier run's own clean-up.
    """
    record_ref = db.document(f"campsiteRemovals/{campsite_id}")
    existing = record_ref.get().to_dict()
    if existing is not None:
        return existing.get("notices", {})

    name = campsite.get("name") or "A campsite"
    # One notice per person. A guest's reservation beats a lottery, which
    # beats being the owner, so each person gets the reason that matters most.
    notices = {}
    owner_id = campsite.get("ownerId")
    if owner_id:
        notices[owner_id] = f"An admin removed your campsite {name}. Its upcoming reservations were cancelled."

    lotteries = db.collection("lotteries").where(
        filter=FieldFilter("campsiteIds", "array_contains", campsite_id)).stream()
    for lottery_snapshot in lotteries:
        lottery = lottery_snapshot.to_dict() or {}
        if lottery.get("status") not in ("OPEN", "DRAWN"):
            continue
        lottery_name = lottery.get("name") or "a lottery"
        if len(lottery.get("campsiteIds", [])) <= 1:
            body = f"{name} was removed, so {lottery_name} has ended."
        else:
            body = f"{name} was removed from {lottery_name}. Its other campsites are still in the lottery."
        for entry in lottery_snapshot.reference.collection("entries").stream():
            if (entry.to_dict() or {}).get("status") in ("WAITING", "WON"):
                notices[entry.id] = body

    reservations = db.collection("reservations").where(
        filter=FieldFilter("campsiteId", "==", campsite_id)).stream()
    for reservation in reservations:
        data = reservation.to_dict() or {}
        if data.get("status") != "CONFIRMED" or data.get("checkOut", "") <= today:
            continue
        if data.get("guestId"):
            notices[data["guestId"]] = (f"{name} was removed by an admin, so your reservation from "
                                        f"{_notice_date(data.get('checkIn'))} to {_notice_date(data.get('checkOut'))} "
                                        f"was cancelled.")

    record_ref.set({"notices": notices})
    return notices


@firestore.transactional
def _drop_campsite_from_lottery(transaction, db, lottery_ref, campsite_id):
    """Takes a removed campsite out of an OPEN or DRAWN lottery.

    A lottery left with no campsites is ENDED, since nobody can win or book
    anything in it. A shared lottery's ownerIds (US 02.04.08) is rebuilt from
    its creator and the remaining campsites' owners, so the removed
    campsite's owner leaves it unless they own another campsite in it, and
    the rules still accept the next edit. Returns the lottery as it was
    before the change, or None if it didn't need one: it already ended, or
    the campsite is already out.
    """
    lottery = lottery_ref.get(transaction=transaction).to_dict() or {}
    campsite_ids = lottery.get("campsiteIds", [])
    if lottery.get("status") not in ("OPEN", "DRAWN") or campsite_id not in campsite_ids:
        return None
    remaining = [other for other in campsite_ids if other != campsite_id]
    changes = {"campsiteIds": remaining}
    if "ownerIds" in lottery:
        owners = [lottery.get("ownerId")]
        for other in remaining:
            other_campsite = db.document(f"campsites/{other}").get(transaction=transaction).to_dict() or {}
            owners.append(other_campsite.get("ownerId"))
        changes["ownerIds"] = list(dict.fromkeys(owner for owner in owners if owner))
    if not remaining:
        changes["status"] = "ENDED"
    transaction.update(lottery_ref, changes)
    return lottery


@firestore_fn.on_document_written(document="profiles/{uid}")
def clean_up_profile(event: firestore_fn.Event) -> None:
    """Runs clean_up_profile_data when a profile is deleted (US 01.08.01), or an
    admin removes it (US 03.02.01) or bans its owner (US 03.07.01)."""
    if event.data is None:
        return
    before = _snapshot_data(event.data.before)
    after = _snapshot_data(event.data.after)
    reason = profile_cleanup_reason(before, after)
    if reason is not None:
        clean_up_profile_data(firestore.client(), event.params["uid"], before, _today(), reason)


def _snapshot_data(snapshot):
    """A snapshot's fields, or None if it's missing or the document doesn't exist."""
    return snapshot.to_dict() if snapshot is not None and snapshot.exists else None


def profile_cleanup_reason(before, after):
    """Why a write to a profile needs clean-up: "deleted", "removed", "banned" or None.

    Only the change into one of those states counts, so later writes to an
    already removed or banned profile, like clearing its details, don't run
    the clean-up again.
    """
    if before is None:
        return None
    if after is None:
        return "deleted"
    if after.get("removed", False) and not before.get("removed", False):
        return "removed"
    if after.get("ownerBanned", False) and not before.get("ownerBanned", False):
        return "banned"
    return None


def clean_up_profile_data(db, uid, profile, today, reason):
    """Removes what a deleted, removed or banned profile leaves behind.

    For a deleted or removed profile:
    - takes the person off every OPEN lottery's waiting list, and declines
      any win they haven't booked;
    - cancels their reservations that haven't ended and frees those nights;
    - deletes their photo's document, which runs clean_up_image.
    For all three, it deletes their campsites, which runs clean_up_campsite
    for each (US 03.07.01). A removed profile also loses its name, email,
    phone, push token and photo, so only its roles and `removed` are left,
    and the app can't recreate it.

    `profile` is the profile's data before the change, `today` a yyyy-MM-dd
    date and `reason` what profile_cleanup_reason returned.
    """
    if reason in ("deleted", "removed"):
        entries = db.collection_group("entries").where(filter=FieldFilter("entrantId", "==", uid)).stream()
        for entry in entries:
            _leave_lottery(db.transaction(), entry.reference.parent.parent, entry.reference)

        reservations = db.collection("reservations").where(filter=FieldFilter("guestId", "==", uid)).stream()
        for reservation in reservations:
            data = reservation.to_dict() or {}
            if data.get("status") != "CONFIRMED" or data.get("checkOut", "") <= today:
                continue
            calendar_ref = db.document(f"campsites/{data.get('campsiteId')}/availability/calendar")
            _cancel_reservation_if_confirmed(db.transaction(), reservation.reference, calendar_ref, today)

        if profile.get("imageId"):
            db.collection("images").document(profile["imageId"]).delete()

    for campsite in db.collection("campsites").where(filter=FieldFilter("ownerId", "==", uid)).stream():
        campsite.reference.delete()

    if reason == "removed":
        try:
            db.collection("profiles").document(uid).update({
                "name": "", "email": "", "phone": None, "pushToken": None, "imageId": None,
            })
        except NotFound:
            pass  # Deleted since it was removed, so there's nothing left to clear.


@firestore.transactional
def _cancel_reservation_if_confirmed(transaction, reservation_ref, calendar_ref, today):
    """Cancels one reservation and frees its nights, rechecking its status first.

    Reads and writes inside the same transaction, so a cancellation racing a
    fresh booking on the same nights can't release nights the new booking
    now holds: if the reservation isn't CONFIRMED by the time this commits,
    it's left alone.
    """
    reservation = reservation_ref.get(transaction=transaction).to_dict()
    if reservation is None or reservation.get("status") != "CONFIRMED" or reservation.get("checkOut", "") <= today:
        return
    nights = _nights(reservation.get("checkIn"), reservation.get("checkOut"))
    calendar = calendar_ref.get(transaction=transaction) if nights else None
    transaction.update(reservation_ref, {"status": "CANCELLED", "cancelledAt": firestore.SERVER_TIMESTAMP})
    if calendar is not None and calendar.exists:
        transaction.update(calendar_ref, {"bookedNights": firestore.ArrayRemove(nights)})


@firestore.transactional
def _leave_lottery(transaction, lottery_ref, entry_ref):
    """Takes a deleted or removed entrant out of one lottery.

    While the lottery is OPEN, the entry is deleted and the waiting list
    shrinks by one, like leaving in the app does. After the draw, a win they
    haven't booked is DECLINED, so nobody books in their name.
    """
    lottery = lottery_ref.get(transaction=transaction).to_dict() or {}
    entry = entry_ref.get(transaction=transaction).to_dict()
    if entry is None:
        return
    if lottery.get("status") == "OPEN" and entry.get("status", "WAITING") == "WAITING":
        transaction.delete(entry_ref)
        transaction.update(lottery_ref, {"entryCount": max(0, int(lottery.get("entryCount", 0)) - 1)})
    elif entry.get("status") == "WON":
        transaction.update(entry_ref, {"status": "DECLINED"})


def _nights(check_in, check_out):
    """The yyyy-MM-dd nights from check-in up to, but not including, check-out."""
    try:
        start, end = date.fromisoformat(check_in), date.fromisoformat(check_out)
    except (TypeError, ValueError):
        return []
    return [(start + timedelta(days=offset)).isoformat() for offset in range((end - start).days)]


def _today():
    """Today's date as yyyy-MM-dd in UTC, the day boundary the rules use too."""
    return datetime.now(timezone.utc).date().isoformat()


@firestore_fn.on_document_deleted(document="images/{imageId}")
def clean_up_image(event: firestore_fn.Event) -> None:
    """Runs clean_up_deleted_image when a photo's document is deleted (US 03.03.01)."""
    clean_up_deleted_image(firestore.client(), event.params["imageId"], _delete_photo_file)


def clean_up_deleted_image(db, image_id, delete_file):
    """Deletes a removed photo's file and clears it from whatever used it.

    The campsite or profile then shows its placeholder (US 03.03.01).
    `delete_file` deletes images/{image_id}.jpg from Storage. The tests pass
    a fake, since the functions tests don't run the Storage emulator.
    """
    delete_file(image_id)
    for collection in ("campsites", "profiles"):
        for document in db.collection(collection).where(filter=FieldFilter("imageId", "==", image_id)).stream():
            document.reference.update({"imageId": None})


def _delete_photo_file(image_id):
    """Deletes images/{image_id}.jpg from the default Storage bucket, if it's there."""
    try:
        storage.bucket().blob(f"images/{image_id}.jpg").delete()
    except NotFound:
        pass
