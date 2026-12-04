"""Password hashing, JWT issuing/verification and token helpers.

Design notes
------------
* Passwords are hashed with bcrypt (cost 12). The plaintext is never stored or logged.
* Access tokens are short lived JWTs carrying ``sub`` (user id), ``jti`` and ``typ``.
* Refresh tokens are random 48-byte urlsafe strings. Only their SHA-256 digest is
  persisted, so a database leak cannot be replayed. Every refresh rotates the
  token and revokes the previous one (detects replay of a stolen token).
"""
from __future__ import annotations

import hashlib
import hmac
import secrets
from datetime import datetime, timedelta, timezone
from typing import Any

import bcrypt
from jose import JWTError, jwt

from app.core.config import settings

ACCESS_TOKEN_TYPE = "access"
BCRYPT_ROUNDS = 12


class TokenError(Exception):
    """Raised when a token is missing, malformed, expired or of the wrong type."""


# --------------------------------------------------------------------------
# Passwords
# --------------------------------------------------------------------------
def _prepare(password: str) -> bytes:
    """bcrypt only reads the first 72 bytes; truncate explicitly and consistently."""
    return password.encode("utf-8")[:72]


def hash_password(password: str) -> str:
    return bcrypt.hashpw(_prepare(password), bcrypt.gensalt(BCRYPT_ROUNDS)).decode()


def verify_password(password: str, password_hash: str) -> bool:
    try:
        return bcrypt.checkpw(_prepare(password), password_hash.encode("utf-8"))
    except (ValueError, TypeError):
        return False


# --------------------------------------------------------------------------
# JWT access tokens
# --------------------------------------------------------------------------
def _now() -> datetime:
    return datetime.now(timezone.utc)


def create_access_token(user_id: str, session_id: str | None = None) -> tuple[str, datetime]:
    issued = _now()
    expires = issued + timedelta(minutes=settings.access_token_minutes)
    payload: dict[str, Any] = {
        "sub": user_id,
        "typ": ACCESS_TOKEN_TYPE,
        "iss": settings.jwt_issuer,
        "iat": int(issued.timestamp()),
        "exp": int(expires.timestamp()),
        "jti": secrets.token_hex(8),
    }
    if session_id:
        payload["sid"] = session_id
    token = jwt.encode(payload, settings.secret_key, algorithm=settings.jwt_algorithm)
    return token, expires


def decode_access_token(token: str) -> dict[str, Any]:
    try:
        payload = jwt.decode(
            token,
            settings.secret_key,
            algorithms=[settings.jwt_algorithm],
            issuer=settings.jwt_issuer,
            options={"require_exp": True, "require_sub": True},
        )
    except JWTError as exc:
        raise TokenError("Invalid or expired token") from exc
    if payload.get("typ") != ACCESS_TOKEN_TYPE:
        raise TokenError("Wrong token type")
    return payload


# --------------------------------------------------------------------------
# Refresh tokens
# --------------------------------------------------------------------------
def new_refresh_token() -> str:
    return secrets.token_urlsafe(48)


def digest_refresh_token(token: str) -> str:
    return hashlib.sha256(token.encode("utf-8")).hexdigest()


def constant_time_equals(a: str, b: str) -> bool:
    return hmac.compare_digest(a, b)


def utcnow() -> datetime:
    return _now()
