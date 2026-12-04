"""Collections, tags, settings, export and account deletion."""
from __future__ import annotations

from tests.conftest import API, PASSWORD, make_memory


def test_collection_lifecycle(client, account):
    created = client.post(
        f"{API}/collections",
        json={"name": "Research", "color": "#7C6BFF", "is_private": False},
        headers=account["headers"],
    )
    assert created.status_code == 201
    collection = created.json()

    duplicate = client.post(f"{API}/collections", json={"name": "Research"}, headers=account["headers"])
    assert duplicate.status_code == 409

    memory = make_memory(client, account["headers"], url="https://col.example.com/1")
    added = client.post(
        f"{API}/collections/{collection['id']}/memories/{memory['id']}", headers=account["headers"]
    )
    assert added.json()["memory_count"] == 1

    listed = client.get(f"{API}/collections", headers=account["headers"]).json()
    assert listed[0]["memory_count"] == 1

    assert client.delete(f"{API}/collections/{collection['id']}", headers=account["headers"]).status_code == 204
    assert client.get(f"{API}/memories/{memory['id']}", headers=account["headers"]).json()["collection_id"] is None


def test_tags_listing(client, account):
    make_memory(client, account["headers"], url="https://tag.example.com/1", tags=["alpha", "beta"])
    tags = client.get(f"{API}/tags", headers=account["headers"]).json()
    names = {tag["name"] for tag in tags}
    assert {"alpha", "beta"} <= names


def test_settings_defaults_and_update(client, account):
    defaults = client.get(f"{API}/settings", headers=account["headers"]).json()
    assert defaults["theme"] == "system"
    updated = client.patch(
        f"{API}/settings",
        json={"theme": "dark", "vault_auto_lock_seconds": 30, "biometric_enabled": True},
        headers=account["headers"],
    ).json()
    assert updated["theme"] == "dark"
    assert updated["vault_auto_lock_seconds"] == 30

    invalid = client.patch(
        f"{API}/settings", json={"vault_auto_lock_seconds": 5}, headers=account["headers"]
    )
    assert invalid.status_code == 422


def test_export_contains_everything(client, account):
    make_memory(client, account["headers"], url="https://exp.example.com/1", tags=["exported"])
    client.post(f"{API}/collections", json={"name": "Archive"}, headers=account["headers"])
    export = client.get(f"{API}/account/export", headers=account["headers"]).json()
    assert export["user"]["email"] == account["email"]
    assert len(export["memories"]) == 1
    assert export["collections"][0]["name"] == "Archive"
    assert export["tags"]


def test_delete_account_requires_confirmation(client, account):
    wrong = client.request(
        "DELETE", f"{API}/account",
        json={"password": PASSWORD, "confirm": "yes please"},
        headers=account["headers"],
    )
    assert wrong.status_code == 422

    bad_password = client.request(
        "DELETE", f"{API}/account",
        json={"password": "NotThePassword1", "confirm": "DELETE"},
        headers=account["headers"],
    )
    assert bad_password.status_code == 400

    ok = client.request(
        "DELETE", f"{API}/account",
        json={"password": PASSWORD, "confirm": "DELETE"},
        headers=account["headers"],
    )
    assert ok.status_code == 204
    # Account and all its sessions are gone.
    assert client.post(f"{API}/auth/login", json={"email": account["email"], "password": PASSWORD}).status_code == 401
    assert client.get(f"{API}/memories", headers=account["headers"]).status_code == 401
