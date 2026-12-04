"""Memory CRUD. Every query is scoped to the authenticated user."""
from __future__ import annotations

import uuid
from datetime import datetime

from fastapi import APIRouter, HTTPException, Query, status
from sqlalchemy import func, select
from sqlalchemy.orm import selectinload

from app.core.sanitize import content_fingerprint
from app.deps import CurrentUser, DbSession, get_owned_memory
from app.models import Memory, utcnow
from app.schemas import MemoryCreate, MemoryList, MemoryOut, MemoryUpdate
from app.services.memory_service import (
    apply_payload,
    assign_collection,
    find_duplicate,
    get_or_create_tags,
    memory_counts,
    serialize,
    as_utc,
)

router = APIRouter(prefix="/memories", tags=["memories"])


@router.get("", response_model=MemoryList)
def list_memories(
    db: DbSession,
    user: CurrentUser,
    limit: int = Query(30, ge=1, le=100),
    offset: int = Query(0, ge=0),
    category: str | None = None,
    domain: str | None = None,
    content_type: str | None = None,
    collection_id: str | None = None,
    favorite: bool | None = None,
    include_private: bool = False,
    include_deleted: bool = False,
    date_from: datetime | None = None,
    date_to: datetime | None = None,
) -> MemoryList:
    stmt = (
        select(Memory)
        .where(Memory.user_id == user.id)
        .options(selectinload(Memory.tags))
        .order_by(Memory.created_at.desc())
    )
    if not include_deleted:
        stmt = stmt.where(Memory.is_deleted.is_(False))
    if not include_private:
        stmt = stmt.where(Memory.is_private.is_(False))
    if category:
        stmt = stmt.where(Memory.category == category)
    if domain:
        stmt = stmt.where(Memory.domain == domain.lower())
    if content_type:
        stmt = stmt.where(Memory.content_type == content_type)
    if collection_id:
        stmt = stmt.where(Memory.collection_id == collection_id)
    if favorite is not None:
        stmt = stmt.where(Memory.is_favorite.is_(favorite))
    if date_from:
        stmt = stmt.where(Memory.created_at >= date_from)
    if date_to:
        stmt = stmt.where(Memory.created_at <= date_to)

    total = db.execute(select(func.count()).select_from(stmt.subquery())).scalar_one()
    rows = list(db.execute(stmt.limit(limit).offset(offset)).scalars().unique())
    return MemoryList(
        items=[serialize(m) for m in rows],
        total=total,
        limit=limit,
        offset=offset,
        next_offset=offset + limit if offset + limit < total else None,
    )


@router.post("", response_model=MemoryOut, status_code=status.HTTP_201_CREATED)
def create_memory(payload: MemoryCreate, db: DbSession, user: CurrentUser) -> MemoryOut:
    duplicate = find_duplicate(db, user, payload)
    if duplicate is not None:
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail={"message": "This memory is already saved", "memory_id": duplicate.id},
        )
    memory = Memory(
        id=str(uuid.uuid4()),
        user_id=user.id,
        client_id=payload.client_id or str(uuid.uuid4()),
    )
    apply_payload(memory, payload)
    try:
        assign_collection(db, user, memory, payload.collection_id)
    except ValueError as exc:
        raise HTTPException(status_code=status.HTTP_400_BAD_REQUEST, detail=str(exc)) from exc
    memory.tags = get_or_create_tags(db, user, payload.tags)
    db.add(memory)
    db.commit()
    db.refresh(memory)
    return serialize(memory)


@router.get("/stats")
def stats(db: DbSession, user: CurrentUser) -> dict:
    counts = memory_counts(db, user)
    by_category = dict(
        db.execute(
            select(Memory.category, func.count(Memory.id))
            .where(Memory.user_id == user.id, Memory.is_deleted.is_(False))
            .group_by(Memory.category)
        ).all()
    )
    by_type = dict(
        db.execute(
            select(Memory.content_type, func.count(Memory.id))
            .where(Memory.user_id == user.id, Memory.is_deleted.is_(False))
            .group_by(Memory.content_type)
        ).all()
    )
    return {**counts, "by_category": by_category, "by_type": by_type}


@router.get("/{memory_id}", response_model=MemoryOut)
def get_memory(memory_id: str, db: DbSession, user: CurrentUser) -> MemoryOut:
    return serialize(get_owned_memory(memory_id, db, user))


@router.patch("/{memory_id}", response_model=MemoryOut)
def update_memory(memory_id: str, payload: MemoryUpdate, db: DbSession, user: CurrentUser) -> MemoryOut:
    memory = get_owned_memory(memory_id, db, user)

    if payload.updated_at is not None and as_utc(payload.updated_at) < as_utc(memory.updated_at):
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail={"message": "Stale write rejected", "server_updated_at": as_utc(memory.updated_at).isoformat()},
        )

    for field in ("title", "description", "content_text", "category", "summary", "is_private", "is_favorite", "is_deleted"):
        value = getattr(payload, field)
        if value is not None:
            setattr(memory, field, value)
    if payload.collection_id is not None or "collection_id" in payload.model_fields_set:
        try:
            assign_collection(db, user, memory, payload.collection_id)
        except ValueError as exc:
            raise HTTPException(status_code=status.HTTP_400_BAD_REQUEST, detail=str(exc)) from exc
    if payload.tags is not None:
        memory.tags = get_or_create_tags(db, user, payload.tags)

    memory.content_hash = content_fingerprint(memory.url, memory.title, (memory.content_text or "")[:2000])
    memory.version += 1
    memory.updated_at = payload.updated_at or utcnow()
    memory.server_updated_at = utcnow()
    db.commit()
    db.refresh(memory)
    return serialize(memory)


@router.post("/{memory_id}/favorite", response_model=MemoryOut)
def toggle_favorite(memory_id: str, db: DbSession, user: CurrentUser) -> MemoryOut:
    memory = get_owned_memory(memory_id, db, user)
    memory.is_favorite = not memory.is_favorite
    memory.version += 1
    db.commit()
    db.refresh(memory)
    return serialize(memory)


@router.post("/{memory_id}/restore", response_model=MemoryOut)
def restore_memory(memory_id: str, db: DbSession, user: CurrentUser) -> MemoryOut:
    memory = get_owned_memory(memory_id, db, user)
    memory.is_deleted = False
    memory.version += 1
    db.commit()
    db.refresh(memory)
    return serialize(memory)


@router.delete("/{memory_id}", status_code=status.HTTP_204_NO_CONTENT)
def delete_memory(memory_id: str, db: DbSession, user: CurrentUser, hard: bool = False) -> None:
    memory = get_owned_memory(memory_id, db, user)
    if hard:
        db.delete(memory)
    else:
        # Soft delete keeps the tombstone so other devices can sync the removal.
        memory.is_deleted = True
        memory.version += 1
    db.commit()
