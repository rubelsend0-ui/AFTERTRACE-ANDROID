"""Security behaviours: sanitisation, validation, rate limits, headers."""
from __future__ import annotations

from tests.conftest import API, PASSWORD, make_memory


def test_html_is_stripped_from_stored_content(client, account):
    memory = make_memory(
        client,
        account["headers"],
        title="<script>alert('xss')</script>Real title",
        content_text="<img src=x onerror=alert(1)>Body text",
        url="https://xss.example.com/a",
    )
    assert "<script>" not in memory["title"]
    assert "onerror" not in memory["content_text"] or "<img" not in memory["content_text"]
    assert "Real title" in memory["title"]


def test_unsafe_url_scheme_is_dropped(client, account):
    memory = make_memory(
        client, account["headers"], url="javascript:alert(1)", title="JS url", content_text="body"
    )
    assert memory["url"] is None


def test_oversized_fields_are_rejected(client, account):
    response = client.post(
        f"{API}/memories",
        json={"title": "x" * 600, "content_text": "body"},
        headers=account["headers"],
    )
    assert response.status_code == 422


def test_login_rate_limit_blocks_brute_force(client, account):
    statuses = [
        client.post(f"{API}/auth/login", json={"email": account["email"], "password": "WrongPass1"}).status_code
        for _ in range(12)
    ]
    assert 429 in statuses


def test_security_headers_present(client):
    response = client.get("/health")
    assert response.headers["X-Content-Type-Options"] == "nosniff"
    assert response.headers["X-Frame-Options"] == "DENY"
    assert response.headers["Cache-Control"] == "no-store"


def test_sql_metacharacters_are_treated_as_text(client, account):
    make_memory(client, account["headers"], title="Robert'); DROP TABLE memories;--", url="https://sql.example.com/1")
    result = client.post(
        f"{API}/search", json={"query": "'; DROP TABLE memories;--"}, headers=account["headers"]
    )
    assert result.status_code == 200
    # Table still exists and the row is intact.
    assert client.get(f"{API}/memories", headers=account["headers"]).json()["total"] == 1


def test_invalid_ai_base_url_rejected(client, account):
    response = client.patch(
        f"{API}/settings/ai", json={"base_url": "ftp://evil.example.com"}, headers=account["headers"]
    )
    assert response.status_code == 422


def test_user_ai_key_is_never_returned(client, account):
    client.patch(
        f"{API}/settings/ai",
        json={"api_key": "sk-secret-value-123456", "model": "gpt-4o-mini"},
        headers=account["headers"],
    )
    body = client.get(f"{API}/settings/ai", headers=account["headers"]).json()
    assert "sk-secret-value-123456" not in str(body)
    assert body["has_key"] is True
    assert body["api_key_masked"].startswith("sk-")


def test_upload_rejects_wrong_mime(client, account):
    response = client.post(
        f"{API}/uploads",
        files={"file": ("evil.png", b"<html>not an image</html>", "image/png")},
        headers=account["headers"],
    )
    assert response.status_code == 415


def test_upload_accepts_real_png_and_is_owner_scoped(client, account, other_account):
    png = bytes.fromhex("89504e470d0a1a0a") + b"\x00" * 64
    created = client.post(
        f"{API}/uploads", files={"file": ("ok.png", png, "image/png")}, headers=account["headers"]
    )
    assert created.status_code == 201
    path = created.json()["url"]
    assert client.get(path, headers=account["headers"]).status_code == 200
    assert client.get(path, headers=other_account["headers"]).status_code == 404
