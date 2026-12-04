"""Test harness: isolated in-memory database, fresh rate limiter, API client."""
from __future__ import annotations

import os
import uuid

import pytest

os.environ.setdefault("AFTERTRACE_SECRET_KEY", "test-secret-key-not-for-production")
os.environ.setdefault("AFTERTRACE_ENV", "test")
os.environ.setdefault("DATABASE_URL", "sqlite://")
os.environ.setdefault("AFTERTRACE_UPLOAD_DIR", "/tmp/aftertrace-test-uploads")

from fastapi.testclient import TestClient  # noqa: E402

from app.core.database import Base, engine  # noqa: E402
from app.core.rate_limit import limiter  # noqa: E402
from app.main import app  # noqa: E402

API = "/api/v1"
PASSWORD = "Sup3rSecretPass"


@pytest.fixture(autouse=True)
def _fresh_state():
    Base.metadata.drop_all(bind=engine)
    Base.metadata.create_all(bind=engine)
    limiter.reset()
    yield
    Base.metadata.drop_all(bind=engine)


@pytest.fixture()
def client():
    with TestClient(app) as test_client:
        yield test_client


@pytest.fixture()
def account(client):
    """A registered user with an access token."""
    email = f"user-{uuid.uuid4().hex[:8]}@example.com"
    response = client.post(
        f"{API}/auth/register",
        json={"email": email, "password": PASSWORD, "display_name": "Test User"},
    )
    assert response.status_code == 201, response.text
    data = response.json()
    return {
        "email": email,
        "password": PASSWORD,
        "access": data["access_token"],
        "refresh": data["refresh_token"],
        "user_id": data["user"]["id"],
        "headers": {"Authorization": f"Bearer {data['access_token']}"},
    }


@pytest.fixture()
def other_account(client):
    email = f"other-{uuid.uuid4().hex[:8]}@example.com"
    response = client.post(
        f"{API}/auth/register",
        json={"email": email, "password": PASSWORD, "display_name": "Other User"},
    )
    assert response.status_code == 201
    data = response.json()
    return {
        "email": email,
        "password": PASSWORD,
        "access": data["access_token"],
        "refresh": data["refresh_token"],
        "headers": {"Authorization": f"Bearer {data['access_token']}"},
    }


def make_memory(client, headers, **overrides):
    payload = {
        "title": "Designing calm interfaces",
        "description": "Notes on typography and spacing",
        "url": "https://example.com/calm-interfaces",
        "content_text": "Typography, rhythm and restraint make an interface feel calm.",
        "content_type": "link",
        "category": "Design",
    }
    payload.update(overrides)
    response = client.post(f"{API}/memories", json=payload, headers=headers)
    assert response.status_code == 201, response.text
    return response.json()
