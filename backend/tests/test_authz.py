"""Cross-tenant authorization: a user must never touch another user's data."""
from __future__ import annotations

from tests.conftest import API, make_memory


def test_memory_is_invisible_to_other_users(client, account, other_account):
    memory = make_memory(client, account["headers"])
    for method, path, kwargs in [
        ("get", f"{API}/memories/{memory['id']}", {}),
        ("patch", f"{API}/memories/{memory['id']}", {"json": {"title": "hacked"}}),
        ("delete", f"{API}/memories/{memory['id']}", {}),
    ]:
        response = getattr(client, method)(path, headers=other_account["headers"], **kwargs)
        assert response.status_code == 404, (method, response.text)


def test_listing_only_returns_own_rows(client, account, other_account):
    make_memory(client, account["headers"], title="Mine", url="https://mine.example.com/a")
    make_memory(client, other_account["headers"], title="Theirs", url="https://theirs.example.com/b")
    mine = client.get(f"{API}/memories", headers=account["headers"]).json()
    assert mine["total"] == 1 and mine["items"][0]["title"] == "Mine"


def test_cannot_use_foreign_collection(client, account, other_account):
    created = client.post(
        f"{API}/collections", json={"name": "Theirs"}, headers=other_account["headers"]
    ).json()
    response = client.post(
        f"{API}/memories",
        json={"title": "Sneaky", "url": "https://x.example.com/1", "collection_id": created["id"]},
        headers=account["headers"],
    )
    assert response.status_code == 400


def test_export_only_contains_own_memories(client, account, other_account):
    make_memory(client, account["headers"], title="Mine only", url="https://only.example.com/x")
    export = client.get(f"{API}/account/export", headers=account["headers"]).json()
    assert [m["title"] for m in export["memories"]] == ["Mine only"]


def test_search_never_crosses_users(client, account, other_account):
    make_memory(client, account["headers"], title="Kotlin coroutines", url="https://k.example.com/1")
    make_memory(client, other_account["headers"], title="Kotlin coroutines", url="https://k.example.com/2")
    result = client.post(
        f"{API}/search", json={"query": "kotlin coroutines"}, headers=account["headers"]
    ).json()
    assert result["total"] == 1
