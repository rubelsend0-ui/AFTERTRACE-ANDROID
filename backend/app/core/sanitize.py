"""Input normalisation and output sanitisation helpers.

Text coming from web pages or other apps can contain markup and control
characters. Everything is stored as plain text and re-escaped on render, so the
API never returns active HTML.
"""
from __future__ import annotations

import hashlib
import html
import re
from urllib.parse import urlparse

_TAG_RE = re.compile(r"<[^>]{0,2000}>")
_CONTROL_RE = re.compile(r"[\x00-\x08\x0b\x0c\x0e-\x1f\x7f]")
_WS_RE = re.compile(r"[ \t\u00a0]{2,}")

ALLOWED_SCHEMES = {"http", "https"}


def clean_text(value: str | None, *, max_length: int | None = None) -> str:
    if not value:
        return ""
    text = _CONTROL_RE.sub("", value)
    text = _TAG_RE.sub(" ", text)
    text = html.unescape(text)
    text = _WS_RE.sub(" ", text)
    text = re.sub(r"\n{3,}", "\n\n", text).strip()
    if max_length is not None and len(text) > max_length:
        text = text[:max_length].rstrip() + "\u2026"
    return text


def normalise_url(value: str | None) -> str | None:
    """Return a safe absolute http(s) URL or ``None``."""
    if not value:
        return None
    candidate = value.strip()
    if not candidate:
        return None
    if "://" not in candidate:
        candidate = "https://" + candidate
    parsed = urlparse(candidate)
    if parsed.scheme.lower() not in ALLOWED_SCHEMES or not parsed.netloc:
        return None
    if "." not in parsed.netloc and parsed.hostname not in {"localhost"}:
        return None
    return candidate[:2048]


def domain_of(url: str | None) -> str | None:
    if not url:
        return None
    host = (urlparse(url).hostname or "").lower()
    if not host:
        return None
    return host[4:] if host.startswith("www.") else host


def content_fingerprint(*parts: str | None) -> str:
    """Stable hash used for duplicate detection across devices."""
    payload = "\u0000".join((part or "").strip().lower() for part in parts)
    return hashlib.sha256(payload.encode("utf-8")).hexdigest()


def detect_content_type(url: str | None, content_type: str | None, has_file: bool = False) -> str:
    if content_type:
        return content_type
    if has_file:
        return "document"
    if not url:
        return "note"
    host = domain_of(url) or ""
    if host in {"youtube.com", "youtu.be", "m.youtube.com"}:
        return "video"
    if host in {"x.com", "twitter.com", "instagram.com", "linkedin.com", "reddit.com", "threads.net", "facebook.com"}:
        return "social"
    if url.lower().endswith(".pdf"):
        return "pdf"
    if any(url.lower().split("?")[0].endswith(ext) for ext in (".png", ".jpg", ".jpeg", ".webp", ".heic")):
        return "image"
    return "link"
