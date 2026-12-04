"""Symmetric encryption for secrets stored at rest (per-user AI API keys).

AES-256-GCM with a key derived from ``AFTERTRACE_SECRET_KEY`` via HKDF-SHA256.
Rotating the app secret invalidates stored keys, which is the intended
behaviour: users simply re-enter their provider key.
"""
from __future__ import annotations

import base64
import os

from cryptography.hazmat.primitives import hashes
from cryptography.hazmat.primitives.ciphers.aead import AESGCM
from cryptography.hazmat.primitives.kdf.hkdf import HKDF

from app.core.config import settings

_INFO = b"aftertrace/user-ai-key/v1"


def _key() -> bytes:
    return HKDF(
        algorithm=hashes.SHA256(), length=32, salt=b"aftertrace-static-salt", info=_INFO
    ).derive(settings.secret_key.encode("utf-8"))


def encrypt_secret(plaintext: str) -> str:
    nonce = os.urandom(12)
    ciphertext = AESGCM(_key()).encrypt(nonce, plaintext.encode("utf-8"), _INFO)
    return base64.urlsafe_b64encode(nonce + ciphertext).decode("ascii")


def decrypt_secret(payload: str) -> str:
    raw = base64.urlsafe_b64decode(payload.encode("ascii"))
    nonce, ciphertext = raw[:12], raw[12:]
    return AESGCM(_key()).decrypt(nonce, ciphertext, _INFO).decode("utf-8")


def mask_secret(secret: str | None) -> str:
    if not secret:
        return ""
    if len(secret) <= 8:
        return "*" * len(secret)
    return f"{secret[:3]}...{secret[-4:]}"
