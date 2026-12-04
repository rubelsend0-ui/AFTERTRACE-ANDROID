"""Business logic shared by the memory, search, sync and AI routers."""
from __future__ import annotations

import uuid
from datetime import datetime

from sqlalchemy import func, select
from sqlalchemy.orm import Session

from app.core.sanitize import clean_text, content_fingerprint, detect_content_type, domain_of, normalise_url
from app.models import Collection, Memory, Tag, User
from app.schemas import MemoryOut


def get_or_create_tags(db: Session, user: User, names: list[str]) -> list[Tag]:
    cleaned: list[str] = []
    for raw in names:
        name = clean_text(raw, max_length=60).lower().strip(" #")
        if name and name not in cleaned:
            cleaned.append(name)
    if not cleaned:
        return []
    existing = {
        tag.name: tag
        for tag in db.query(Tag).filter(Tag.user_id == user.id, Tag.name.in_(cleaned)).all()
    }
    result: list[Tag] = []
    for name in cleaned[:30]:
        tag = existing.get(name)
        if tag is None:
            tag = Tag(id=str(uuid.uuid4()), user_id=user.id, name=name)
            db.add(tag)
            db.flush()
        result.append(tag)
    return result


def fingerprint_for(payload) -> str:
    return content_fingerprint(payload.url, payload.title, payload.content_text[:2000])


def find_duplicate(db: Session, user: User, payload) -> Memory | None:
    fingerprint = fingerprint_for(payload)
    return (
        db.query(Memory)
        .filter(
            Memory.user_id == user.id,
            Memory.content_hash == fingerprint,
            Memory.is_deleted.is_(False),
        )
        .one_or_none()
    )


def apply_payload(memory: Memory, payload) -> None:
    memory.title = clean_text(payload.title, max_length=500)
    memory.description = clean_text(payload.description, max_length=5000)
    memory.url = normalise_url(payload.url)
    memory.domain = domain_of(memory.url)
    memory.content_type = detect_content_type(memory.url, payload.content_type)
    memory.preview_image_url = normalise_url(payload.preview_image_url)
    memory.content_text = clean_text(payload.content_text)
    memory.category = clean_text(payload.category, max_length=60) or "Uncategorised"
    memory.summary = clean_text(payload.summary, max_length=4000)
    memory.is_private = bool(payload.is_private)
    memory.is_favorite = bool(payload.is_favorite)
    memory.content_hash = content_fingerprint(
        memory.url, memory.title, memory.content_text[:2000]
    )


def assign_collection(db: Session, user: User, memory: Memory, collection_id: str | None) -> None:
    if collection_id is None:
        memory.collection_id = None
        return
    collection = (
        db.query(Collection)
        .filter(Collection.id == collection_id, Collection.user_id == user.id)
        .one_or_none()
    )
    if collection is None:
        raise ValueError("Collection not found")
    memory.collection_id = collection.id


def serialize(memory: Memory) -> MemoryOut:
    return MemoryOut.model_validate(memory)


def memory_counts(db: Session, user: User) -> dict[str, int]:
    base = select(func.count(Memory.id)).where(
        Memory.user_id == user.id, Memory.is_deleted.is_(False)
    )
    total = db.execute(base).scalar_one()
    private = db.execute(base.where(Memory.is_private.is_(True))).scalar_one()
    favorites = db.execute(base.where(Memory.is_favorite.is_(True))).scalar_one()
    return {"total": total, "private": private, "favorites": favorites}


def as_utc(value: datetime | None) -> datetime:
    from datetime import timezone

    if value is None:
        return datetime.now(timezone.utc)
    if value.tzinfo is None:
        return value.replace(tzinfo=timezone.utc)
    return value
