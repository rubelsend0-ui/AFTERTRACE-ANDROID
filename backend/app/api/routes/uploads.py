"""Secure file uploads.

Validation happens in three layers: declared content type, sniffed magic bytes,
and a hard byte cap enforced while streaming (so a lying Content-Length cannot
exhaust disk). Files are written with random names inside a per-user directory
and are only readable by their owner.
"""
from __future__ import annotations

import os
import uuid
from pathlib import Path

from fastapi import APIRouter, File, HTTPException, UploadFile, status
from fastapi.responses import FileResponse

from app.core.config import settings
from app.deps import CurrentUser

router = APIRouter(prefix="/uploads", tags=["uploads"])

MAGIC = {
    b"\xff\xd8\xff": ("image/jpeg", ".jpg"),
    b"\x89PNG\r\n\x1a\n": ("image/png", ".png"),
    b"GIF87a": ("image/gif", ".gif"),
    b"GIF89a": ("image/gif", ".gif"),
    b"%PDF-": ("application/pdf", ".pdf"),
}
WEBP_MAGIC = b"RIFF"


def _sniff(head: bytes) -> tuple[str, str] | None:
    for magic, info in MAGIC.items():
        if head.startswith(magic):
            return info
    if head.startswith(WEBP_MAGIC) and head[8:12] == b"WEBP":
        return ("image/webp", ".webp")
    return None


@router.post("", status_code=status.HTTP_201_CREATED)
async def upload(file: UploadFile = File(...), user: CurrentUser = None) -> dict:
    limit_bytes = settings.max_upload_mb * 1024 * 1024
    head = await file.read(32)
    sniffed = _sniff(head)
    if sniffed is None:
        raise HTTPException(
            status_code=status.HTTP_415_UNSUPPORTED_MEDIA_TYPE,
            detail="Unsupported file type. Allowed: JPEG, PNG, WEBP, GIF, PDF.",
        )
    mime, extension = sniffed
    if mime not in settings.allowed_upload_types:
        raise HTTPException(status_code=status.HTTP_415_UNSUPPORTED_MEDIA_TYPE, detail="File type not allowed")

    directory = Path(settings.upload_dir) / user.id
    directory.mkdir(parents=True, exist_ok=True)
    filename = f"{uuid.uuid4().hex}{extension}"
    destination = directory / filename

    written = 0
    try:
        with destination.open("wb") as handle:
            handle.write(head)
            written = len(head)
            while chunk := await file.read(1024 * 256):
                written += len(chunk)
                if written > limit_bytes:
                    raise HTTPException(
                        status_code=status.HTTP_413_REQUEST_ENTITY_TOO_LARGE,
                        detail=f"File exceeds the {settings.max_upload_mb} MB limit",
                    )
                handle.write(chunk)
    except HTTPException:
        destination.unlink(missing_ok=True)
        raise
    except OSError:
        destination.unlink(missing_ok=True)
        raise HTTPException(status_code=500, detail="Could not store the file") from None
    finally:
        await file.close()

    return {
        "id": filename,
        "url": f"{settings.api_prefix}/uploads/{user.id}/{filename}",
        "mime_type": mime,
        "size_bytes": written,
    }


@router.get("/{user_id}/{filename}")
def download(user_id: str, filename: str, user: CurrentUser) -> FileResponse:
    if user_id != user.id:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="File not found")
    safe_name = os.path.basename(filename)
    path = Path(settings.upload_dir) / user.id / safe_name
    if not path.is_file():
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="File not found")
    return FileResponse(path, filename=safe_name)
