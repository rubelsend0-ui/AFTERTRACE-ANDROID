"""Memory CRUD, duplicate detection, filtering and soft delete."""
from __future__ import annotations

from tests.conftest import API, make_memory


def test_create_extracts_domain_and_fingerprint(client, account):
    memory = make_memory(client, account["headers"], url="https://www.example.com/post?id=1")
    assert memory["domain"] == "example.com"
    assert memory["version"] == 1
    assert memory["content_type"] == "link"


def test_duplicate_content_is_rejected(client, account):
    payload = {"title": "Same", "url": "https://example.com/dup", "content_text": "identical body"}
    assert client.post(f"{API}/memories", json=payload, headers=account["headers"]).status_code == 201
    duplicate = client.post(f"{API}/memories", json=payload, headers=account["headers"])
    assert duplicate.status_code == 409
    assert duplicate.json()["detail"]["memory_id"]


def test_memory_requires_some_content(client, account):
    response = client.post(f"{API}/memories", json={"title": "   "}, headers=account["headers"])
    assert response.status_code == 422


def test_list_filters_and_pagination(client, account):
    make_memory(client, account["headers"], title="Alpha", category="Design", url="https://a.example.com/1")
    make_memory(client, account["headers"], title="Beta", category="Engineering", url="https://b.example.com/2")
    make_memory(client, account["headers"], title="Gamma", category="Design", url="https://c.example.com/3")

    listing = client.get(f"{API}/memories", headers=account["headers"], params={"limit": 2})
    body = listing.json()
    assert body["total"] == 3 and len(body["items"]) == 2 and body["next_offset"] == 2

    design = client.get(f"{API}/memories", headers=account["headers"], params={"category": "Design"}).json()
    assert design["total"] == 2

    by_domain = client.get(f"{API}/memories", headers=account["headers"], params={"domain": "b.example.com"}).json()
    assert by_domain["total"] == 1


def test_update_increments_version_and_tags(client, account):
    memory = make_memory(client, account["headers"])
    response = client.patch(
        f"{API}/memories/{memory['id']}",
        json={"title": "Renamed", "tags": ["design", "Typography", "design"]},
        headers=account["headers"],
    )
    assert response.status_code == 200
    body = response.json()
    assert body["title"] == "Renamed"
    assert body["version"] == 2
    assert sorted(tag["name"] for tag in body["tags"]) == ["design", "typography"]


def test_soft_delete_then_restore(client, account):
    memory = make_memory(client, account["headers"])
    assert client.delete(f"{API}/memories/{memory['id']}", headers=account["headers"]).status_code == 204
    assert client.get(f"{API}/memories/{memory['id']}", headers=account["headers"]).json()["is_deleted"] is True
    listed = client.get(f"{API}/memories", headers=account["headers"]).json()
    assert listed["total"] == 0

    restored = client.post(f"{API}/memories/{memory['id']}/restore", headers=account["headers"])
    assert restored.json()["is_deleted"] is False
    assert client.get(f"{API}/memories", headers=account["headers"]).json()["total"] == 1


def test_private_memories_are_hidden_by_default(client, account):
    make_memory(client, account["headers"], title="Secret", url="https://secret.example.com/x", is_private=True)
    assert client.get(f"{API}/memories", headers=account["headers"]).json()["total"] == 0
    hidden = client.get(f"{API}/memories", headers=account["headers"], params={"include_private": True}).json()
    assert hidden["total"] == 1


def test_stats_and_favorites(client, account):
    memory = make_memory(client, account["headers"])
    client.post(f"{API}/memories/{memory['id']}/favorite", headers=account["headers"])
    stats = client.get(f"{API}/memories/stats", headers=account["headers"]).json()
    assert stats["total"] == 1 and stats["favorites"] == 1
    assert stats["by_category"]["Design"] == 1


def test_stale_write_is_rejected(client, account):
    memory = make_memory(client, account["headers"])
    response = client.patch(
        f"{API}/memories/{memory['id']}",
        json={"title": "Old edit", "updated_at": "2000-01-01T00:00:00Z"},
        headers=account["headers"],
    )
    assert response.status_code == 409
