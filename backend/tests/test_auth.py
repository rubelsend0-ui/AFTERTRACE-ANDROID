"""Authentication, token rotation and session lifecycle."""
from __future__ import annotations

from tests.conftest import API, PASSWORD


def test_register_returns_tokens_and_never_the_hash(client):
    response = client.post(
        f"{API}/auth/register",
        json={"email": "new@example.com", "password": PASSWORD, "display_name": "New"},
    )
    assert response.status_code == 201
    body = response.json()
    assert body["access_token"] and body["refresh_token"]
    assert body["user"]["email"] == "new@example.com"
    assert "password" not in str(body).lower().replace("password_hash", "")


def test_register_rejects_duplicate_email(client, account):
    response = client.post(
        f"{API}/auth/register",
        json={"email": account["email"], "password": PASSWORD},
    )
    assert response.status_code == 409


def test_register_rejects_weak_password(client):
    for weak in ["short1", "onlyletters", "1234567890"]:
        response = client.post(
            f"{API}/auth/register", json={"email": f"w-{weak}@example.com", "password": weak}
        )
        assert response.status_code == 422, weak


def test_login_success_and_failure_are_indistinguishable(client, account):
    ok = client.post(f"{API}/auth/login", json={"email": account["email"], "password": PASSWORD})
    assert ok.status_code == 200

    wrong_password = client.post(f"{API}/auth/login", json={"email": account["email"], "password": "WrongPass1"})
    unknown_user = client.post(f"{API}/auth/login", json={"email": "ghost@example.com", "password": "WrongPass1"})
    assert wrong_password.status_code == unknown_user.status_code == 401
    assert wrong_password.json()["detail"] == unknown_user.json()["detail"]


def test_refresh_rotates_and_detects_replay(client, account):
    first = client.post(f"{API}/auth/refresh", json={"refresh_token": account["refresh"]})
    assert first.status_code == 200
    rotated = first.json()["refresh_token"]
    assert rotated != account["refresh"]

    replay = client.post(f"{API}/auth/refresh", json={"refresh_token": account["refresh"]})
    assert replay.status_code == 401

    # Replay revokes the whole family, including the rotated token.
    after = client.post(f"{API}/auth/refresh", json={"refresh_token": rotated})
    assert after.status_code == 401


def test_protected_route_requires_token(client):
    assert client.get(f"{API}/memories").status_code == 401
    assert client.get(f"{API}/memories", headers={"Authorization": "Bearer nonsense"}).status_code == 401


def test_logout_revokes_refresh_token(client, account):
    response = client.post(
        f"{API}/auth/logout", json={"refresh_token": account["refresh"]}, headers=account["headers"]
    )
    assert response.status_code == 204
    assert client.post(f"{API}/auth/refresh", json={"refresh_token": account["refresh"]}).status_code == 401


def test_change_password_invalidates_sessions(client, account):
    response = client.post(
        f"{API}/auth/change-password",
        json={"current_password": PASSWORD, "new_password": "BrandNewPass9"},
        headers=account["headers"],
    )
    assert response.status_code == 204
    assert client.post(f"{API}/auth/refresh", json={"refresh_token": account["refresh"]}).status_code == 401
    assert client.post(
        f"{API}/auth/login", json={"email": account["email"], "password": "BrandNewPass9"}
    ).status_code == 200


def test_sessions_can_be_listed_and_revoked(client, account):
    listed = client.get(f"{API}/auth/sessions", headers=account["headers"])
    assert listed.status_code == 200
    sessions = listed.json()
    assert len(sessions) >= 1
    session_id = sessions[0]["id"]
    assert client.delete(f"{API}/auth/sessions/{session_id}", headers=account["headers"]).status_code == 204
    assert client.post(f"{API}/auth/refresh", json={"refresh_token": account["refresh"]}).status_code == 401
