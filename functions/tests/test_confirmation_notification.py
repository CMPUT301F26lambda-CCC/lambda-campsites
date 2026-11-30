# Purpose: Exercises Flow 21 receipts and duplicate/failure handling (#201, #56).
# Outstanding issues: Deployed FCM delivery is not exercised by emulator tests.
# AI use: GPT-6 through Codex assisted Lalith Valluru with these tests.
#
# Claude Opus 5.5 (Anthropic), used through Claude Code, also helped
# Sashreek Addanki check the stay dates as written out, like Jul 2, 2027, on November 30, 2026. Sashreek Addanki
# reviewed it.
from types import SimpleNamespace
from datetime import datetime, timedelta, timezone
import pytest
from google.api_core.exceptions import ServiceUnavailable
import main
from enable_confirmation_recovery import enable_confirmation_recovery

START = datetime(2026, 11, 28, tzinfo=timezone.utc)


@pytest.fixture(autouse=True)
def enabled_recovery(db):
    db.document('confirmationRecovery/config').set({'startedAt': START})


def receipt():
    return {'guestId': 'guest', 'campsiteName': 'Pine Lake', 'checkIn': '2027-07-02',
            'checkOut': '2027-07-04', 'status': 'CONFIRMED', 'createdAt': START + timedelta(seconds=1)}


def test_confirmation_contains_booking_details_and_is_created_once(db):
    db.document('profiles/guest').set({'notificationsOn': False})
    for _ in range(2):
        main.create_confirmation_notification(db, 'reservation-full-id', receipt())
    notices = list(db.collection('notifications').stream())
    assert len(notices) == 1
    data = notices[0].to_dict()
    assert data['recipientId'] == 'guest'
    assert data['type'] == 'RESERVATION_CONFIRMED'
    assert data['title'] == 'Reservation confirmed'
    assert all(value in data['body'] for value in ('Pine Lake', 'Stay: Jul 2, 2027 to Jul 4, 2027.', 'RESERVAT', 'reservation-full-id'))
    assert data['read'] is False and data['sentAt'] is not None
    assert main.push_for_notification(db, data) is None


@pytest.mark.parametrize('data', [None, {}, {'status': 'CANCELLED'}, {'status': 'REJECTED'}, {'status': 'CONFIRMED'}])
def test_non_bookings_do_not_create_receipts(db, data):
    main.create_confirmation_notification(db, 'invalid', data)
    assert list(db.collection('notifications').stream()) == []


def test_delayed_duplicate_keeps_original_receipt_even_if_current_reservation_changed(db):
    main.create_confirmation_notification(db, 'booking', receipt())
    db.document('reservations/booking').set({**receipt(), 'status': 'CANCELLED'})
    main.create_confirmation_notification(db, 'booking', {**receipt(), 'campsiteName': 'Changed name'})
    notice = next(db.collection('notifications').stream()).to_dict()
    assert 'Pine Lake' in notice['body'] and 'Changed name' not in notice['body']


def test_confirmation_uses_existing_push_delivery_when_enabled(db, monkeypatch):
    db.document('profiles/guest').set({'notificationsOn': True, 'pushToken': 'local-fake-token'})
    main.create_confirmation_notification(db, 'booking', receipt())
    notice = next(db.collection('notifications').stream()).to_dict()
    sent = []
    monkeypatch.setattr(main.messaging, 'send', lambda message: sent.append(message))
    main.deliver_push(db, notice)
    assert len(sent) == 1
    assert sent[0].notification.title == 'Reservation confirmed'
    assert 'Pine Lake' in sent[0].notification.body


def test_trigger_uses_created_snapshot_and_handles_missing_event(admin_db):
    """Exercise the real Admin SDK entry point, without replacing firestore.client()."""
    main.notify_confirmed_reservation.__wrapped__(SimpleNamespace(data=None))
    main.notify_confirmed_reservation.__wrapped__(SimpleNamespace(
        data=SimpleNamespace(to_dict=receipt), params={'reservationId': 'booking'}))
    assert len(list(admin_db.collection('notifications').stream())) == 1


def test_transient_write_failure_is_retried_without_duplicate(db, monkeypatch):
    from google.cloud.firestore_v1.document import DocumentReference
    original = DocumentReference.create
    attempts = []
    def flaky(ref, data, *args, **kwargs):
        if ref.parent.id == 'notifications':
            attempts.append(ref.id)
            if len(attempts) == 1:
                # The write succeeds but its acknowledgement is lost.
                original(ref, data, *args, **kwargs)
                raise ServiceUnavailable('lost acknowledgement')
        return original(ref, data, *args, **kwargs)
    monkeypatch.setattr(DocumentReference, 'create', flaky)
    monkeypatch.setattr(main, 'sleep', lambda _: None)
    main.create_confirmation_notification(db, 'booking', receipt())
    assert len(attempts) == 2
    assert len(list(db.collection('notifications').stream())) == 1


def test_exhausted_trigger_retries_are_recovered_by_scheduled_entry_point(admin_db, monkeypatch):
    from google.cloud.firestore_v1.document import DocumentReference
    original = DocumentReference.create
    admin_db.document('reservations/booking').set(receipt())
    attempts = []
    def unavailable(*args, **kwargs):
        attempts.append(1)
        raise ServiceUnavailable('offline')
    monkeypatch.setattr(DocumentReference, 'create', unavailable)
    monkeypatch.setattr(main, 'sleep', lambda _: None)
    with pytest.raises(ServiceUnavailable):
        main.notify_confirmed_reservation.__wrapped__(SimpleNamespace(
            data=SimpleNamespace(to_dict=receipt), params={'reservationId': 'booking'}))
    assert len(attempts) == 3
    assert list(admin_db.collection('notifications').stream()) == []
    monkeypatch.setattr(DocumentReference, 'create', original)
    # No trigger/helper replay: this is the independently scheduled production entry point.
    main.recover_reservation_confirmations.__wrapped__(None)
    notices = list(admin_db.collection('notifications').stream())
    assert len(notices) == 1
    notices[0].reference.update({'read': True})
    main.recover_reservation_confirmations.__wrapped__(None)
    main.notify_confirmed_reservation.__wrapped__(SimpleNamespace(
        data=SimpleNamespace(to_dict=receipt), params={'reservationId': 'booking'}))
    assert len(list(admin_db.collection('notifications').stream())) == 1
    assert notices[0].reference.get().to_dict()['read'] is True


def test_recovery_survives_an_outage_and_a_later_cancellation(admin_db, monkeypatch):
    from google.cloud.firestore_v1.document import DocumentReference
    original = DocumentReference.create
    admin_db.document('reservations/booking').set({**receipt(), 'status': 'CANCELLED'})
    monkeypatch.setattr(main, 'sleep', lambda _: None)
    def unavailable(*args, **kwargs):
        raise ServiceUnavailable('still offline')
    monkeypatch.setattr(DocumentReference, 'create', unavailable)
    with pytest.raises(ServiceUnavailable):
        main.recover_reservation_confirmations.__wrapped__(None)
    assert not admin_db.document('confirmationRecovery/state').get().exists
    monkeypatch.setattr(DocumentReference, 'create', original)
    main.recover_reservation_confirmations.__wrapped__(None)
    [notice] = list(admin_db.collection('notifications').stream())
    assert notice.to_dict()['type'] == 'RESERVATION_CONFIRMED'
    assert 'Jul 2, 2027' in notice.to_dict()['body']


def test_recovery_pages_durably_and_returns_to_earlier_new_bookings(db):
    for key in ('b', 'c', 'd'):
        db.document(f'reservations/{key}').set(receipt())
    main.recover_confirmation_notifications(db, page_size=2)
    assert db.document('confirmationRecovery/state').get().to_dict()['lastReservationId'] == 'c'
    # Simulate another scheduled invocation with its cursor loaded from Firestore.
    db.document('reservations/a').set(receipt())
    main.recover_confirmation_notifications(db, page_size=2)
    assert db.document('confirmationRecovery/state').get().to_dict()['lastReservationId'] is None
    main.recover_confirmation_notifications(db, page_size=2)
    assert len(list(db.collection('notifications').stream())) == 4


def test_partially_processed_recovery_page_retries_without_skipping_or_duplicating(db, monkeypatch):
    from google.cloud.firestore_v1.document import DocumentReference
    original = DocumentReference.create
    db.document('reservations/a').set(receipt())
    db.document('reservations/b').set(receipt())
    attempts = []
    def fail_after_first(ref, data, *args, **kwargs):
        if ref.parent.id == 'notifications':
            attempts.append(ref.id)
            if len(attempts) > 1:
                raise ServiceUnavailable('interrupted page')
        return original(ref, data, *args, **kwargs)
    monkeypatch.setattr(DocumentReference, 'create', fail_after_first)
    monkeypatch.setattr(main, 'sleep', lambda _: None)
    with pytest.raises(ServiceUnavailable):
        main.recover_confirmation_notifications(db, page_size=2)
    assert not db.document('confirmationRecovery/state').get().exists
    assert len(list(db.collection('notifications').stream())) == 1
    monkeypatch.setattr(DocumentReference, 'create', original)
    main.recover_confirmation_notifications(db, page_size=2)
    assert len(list(db.collection('notifications').stream())) == 2


@pytest.mark.parametrize('status', ['CONFIRMED', 'CANCELLED', 'REJECTED'])
def test_rollout_excludes_historical_bookings_in_every_terminal_state(admin_db, status):
    admin_db.document('reservations/old').set({**receipt(), 'status': status,
        'createdAt': START - timedelta(microseconds=1)})
    admin_db.document('reservations/new').set(receipt())
    main.recover_reservation_confirmations.__wrapped__(None)
    notices = list(admin_db.collection('notifications').stream())
    assert len(notices) == 1
    assert 'Reservation ID: new.' in notices[0].to_dict()['body']


def test_rollout_boundary_is_inclusive_and_does_not_move_with_repeated_runs(db):
    db.document('reservations/at-start').set({**receipt(), 'createdAt': START})
    main.recover_confirmation_notifications(db)
    main.recover_confirmation_notifications(db)
    assert len(list(db.collection('notifications').stream())) == 1
    assert db.document('confirmationRecovery/config').get().to_dict()['startedAt'] == START


def test_recovery_does_not_invent_confirmations_without_a_rollout_boundary(db):
    db.document('confirmationRecovery/config').delete()
    db.document('reservations/booking').set(receipt())
    with pytest.raises(ValueError, match='Initialize'):
        main.recover_confirmation_notifications(db)
    assert list(db.collection('notifications').stream()) == []


def test_recovery_skips_legacy_records_without_a_booking_timestamp(db):
    legacy = receipt()
    del legacy['createdAt']
    db.document('reservations/legacy').set(legacy)
    main.recover_confirmation_notifications(db)
    assert list(db.collection('notifications').stream()) == []


def test_rollout_setup_uses_server_time_once_and_preserves_it_on_reruns(db):
    db.document('confirmationRecovery/config').delete()
    first = enable_confirmation_recovery(db)
    assert isinstance(first, datetime)
    assert enable_confirmation_recovery(db) == first
    assert db.document('confirmationRecovery/config').get().to_dict()['startedAt'] == first
