# Purpose: Exercises Flow 21 receipts and duplicate/failure handling (#201, #56).
# Outstanding issues: Deployed FCM delivery is not exercised by emulator tests.
# AI use: GPT-6 through Codex assisted Lalith Valluru with these tests.
from types import SimpleNamespace
import pytest
from google.api_core.exceptions import ServiceUnavailable
import main


def receipt():
    return {'guestId': 'guest', 'campsiteName': 'Pine Lake', 'checkIn': '2027-07-02',
            'checkOut': '2027-07-04', 'status': 'CONFIRMED'}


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
    assert all(value in data['body'] for value in ('Pine Lake', '2027-07-02', '2027-07-04', 'RESERVAT', 'reservation-full-id'))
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


def test_trigger_uses_created_snapshot_and_handles_missing_event(db, monkeypatch):
    monkeypatch.setattr(main.firestore, 'client', lambda: db)
    main.notify_confirmed_reservation.__wrapped__(SimpleNamespace(data=None))
    main.notify_confirmed_reservation.__wrapped__(SimpleNamespace(
        data=SimpleNamespace(to_dict=receipt), params={'reservationId': 'booking'}))
    assert len(list(db.collection('notifications').stream())) == 1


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


def test_persistent_failure_is_reported_and_later_retry_can_complete(db, monkeypatch):
    from google.cloud.firestore_v1.document import DocumentReference
    original = DocumentReference.create
    def unavailable(*args, **kwargs):
        raise ServiceUnavailable('offline')
    monkeypatch.setattr(DocumentReference, 'create', unavailable)
    monkeypatch.setattr(main, 'sleep', lambda _: None)
    with pytest.raises(ServiceUnavailable):
        main.create_confirmation_notification(db, 'booking', receipt())
    monkeypatch.setattr(DocumentReference, 'create', original)
    main.create_confirmation_notification(db, 'booking', receipt())
    assert len(list(db.collection('notifications').stream())) == 1
