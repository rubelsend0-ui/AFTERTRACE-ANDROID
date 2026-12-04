"""Offline-first sync: push/pull, conflict resolution, tombstones, duplicates."""
from __future__ import annotations

from datetime import datetime, timedelta, timezone

from tests.conftest import API


def _iso(delta_minutes: int = 0) -> str:
    return (datetime.now(timezone.utc) + timedelta(minutes=delta_minutes)).isoformat()


def _payload(client_id: str, **overrides) -> dict:
    item = {
        "client_id": client_id,
        "title": "Synced memory",
        "url": f"https://sync.example.com/{client_id}",
        "content_text": "captured offline",
        "content_type": "link",
        "created_at": _iso(-5),
        "updated_at": _iso(-5),
        "tags": ["offline"],
    }
    item.update(overrides)
    return item


def test_push_creates_and_is_idempotent(client, account):
    payload = _payload("c-1")
    first = client.post(f"{API}/sync/push", json={"items": [payload]}, headers=account["headers"]).json()
    assert first["accepted"] == ["c-1"]
    assert len(first["pulled"]) == 1

    # Byte-identical retry (the retry queue re-sends after a timeout): the server
    # row is not older, so it wins instead of creating a duplicate.
    second = client.post(f"{API}/sync/push", json={"items": [payload]}, headers=account["headers"]).json()
    assert second["accepted"] == []
    assert second["conflicts"][0]["resolution"] == "server_wins"
    assert client.get(f"{API}/memories", headers=account["headers"]).json()["total"] == 1


def test_newer_client_write_wins(client, account):
    client.post(f"{API}/sync/push", json={"items": [_payload("c-2")]}, headers=account["headers"])
    update = client.post(
        f"{API}/sync/push",
        json={"items": [_payload("c-2", title="Edited on device", updated_at=_iso(5))]},
        headers=account["headers"],
    ).json()
    assert update["accepted"] == ["c-2"]
    memory = client.get(f"{API}/memories", headers=account["headers"]).json()["items"][0]
    assert memory["title"] == "Edited on device"
    assert memory["version"] == 2


def test_older_client_write_is_rejected(client, account):
    client.post(f"{API}/sync/push", json={"items": [_payload("c-3")]}, headers=account["headers"])
    stale = client.post(
        f"{API}/sync/push",
        json={"items": [_payload("c-3", title="Stale", updated_at=_iso(-120))]},
        headers=account["headers"],
    ).json()
    assert stale["conflicts"][0]["server"]["title"] == "Synced memory"


def test_tombstones_propagate_deletion(client, account):
    created = client.post(
        f"{API}/sync/push", json={"items": [_payload("c-4")]}, headers=account["headers"]
    ).json()
    memory_id = created["pulled"][0]["id"]
    client.delete(f"{API}/memories/{memory_id}", headers=account["headers"])

    pulled = client.get(f"{API}/sync/pull", headers=account["headers"], params={"since": _iso(-1)}).json()
    assert "c-4" in pulled["tombstones"]
    assert pulled["items"] == []


def test_duplicate_content_across_devices_is_flagged(client, account):
    client.post(
        f"{API}/sync/push",
        json={"items": [_payload("device-a", url="https://same.example.com/x", title="Same", content_text="body")]},
        headers=account["headers"],
    )
    response = client.post(
        f"{API}/sync/push",
        json={"items": [_payload("device-b", url="https://same.example.com/x", title="Same", content_text="body")]},
        headers=account["headers"],
    ).json()
    assert response["duplicates"] == ["device-b"]
    assert client.get(f"{API}/memories", headers=account["headers"]).json()["total"] == 1


def test_pull_respects_since_and_limit(client, account):
    client.post(
        f"{API}/sync/push",
        json={"items": [_payload(f"c-{i}", url=f"https://n.example.com/{i}") for i in range(5)]},
        headers=account["headers"],
    )
    page = client.get(f"{API}/sync/pull", headers=account["headers"], params={"limit": 2}).json()
    assert len(page["items"]) == 2 and page["has_more"] is True

    future = client.get(f"{API}/sync/pull", headers=account["headers"], params={"since": _iso(60)}).json()
    assert future["items"] == []


def test_offline_created_items_survive_partial_failures(client, account):
    # One invalid item must not prevent the valid ones from syncing.
    bad = _payload("bad-1", url="javascript:alert(1)")
    good = _payload("good-1")
    response = client.post(f"{API}/sync/push", json={"items": [bad, good]}, headers=account["headers"])
    assert response.status_code == 201 or response.status_code == 200
    stored = client.get(f"{API}/memories", headers=account["headers"]).json()
    assert stored["total"] == 2
    bad_row = [m for m in stored["items"] if m["client_id"] == "bad-1"][0]
    assert bad_row["url"] is None  # unsafe scheme dropped, memory still saved
