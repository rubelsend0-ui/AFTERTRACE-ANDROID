"""Offline-first synchronisation.

Conflict policy: last-write-wins on ``updated_at`` with the *server* winning ties.
The client always receives the authoritative row back, so a device never ends up
with data the server rejected. Deletions are propagated as tombstones (soft
deletes) so a removal on one device is not undone by another device's stale copy.
"""
from __future__ import annotations

import uuid
from datetime import datetime, timedelta

from fastapi import APIRouter, HTTPException, Query, status
from sqlalchemy import select
from sqlalchemy.orm import selectinload

from app.deps import CurrentUser, DbSession
from app.models import Memory, utcnow
from app.schemas import (
    SyncConflict,
    SyncPullResponse,
    SyncPushRequest,
    SyncPushResponse,
)
from app.services.memory_service import (
    apply_payload,
    as_utc,
    assign_collection,
    find_duplicate,
    get_or_create_tags,
    serialize,
)

router = APIRouter(prefix="/sync", tags=["sync"])


def _pulled(db, user, since: datetime | None, limit: int) -> tuple[list, list[str], bool]:
    stmt = (
        select(Memory)
        .where(Memory.user_id == user.id)
        .options(selectinload(Memory.tags))
        .order_by(Memory.server_updated_at.asc())
        .limit(limit + 1)
    )
    if since is not None:
        stmt = stmt.where(Memory.server_updated_at > as_utc(since))
    rows = list(db.execute(stmt).scalars().unique())
    has_more = len(rows) > limit
    rows = rows[:limit]
    items = [serialize(row) for row in rows if not row.is_deleted]
    tombstones = [row.client_id for row in rows if row.is_deleted]
    return items, tombstones, has_more


@router.post("/push", response_model=SyncPushResponse)
def push(payload: SyncPushRequest, db: DbSession, user: CurrentUser) -> SyncPushResponse:
    accepted: list[str] = []
    conflicts: list[SyncConflict] = []
    duplicates: list[str] = []
    now = utcnow()

    for item in payload.items:
        existing = db.execute(
            select(Memory)
            .where(Memory.user_id == user.id, Memory.client_id == item.client_id)
            .options(selectinload(Memory.tags))
        ).scalar_one_or_none()

        if existing is None:
            duplicate = find_duplicate(db, user, item)
            if duplicate is not None and not item.is_deleted:
                duplicates.append(item.client_id)
                continue
            memory = Memory(
                id=str(uuid.uuid4()),
                user_id=user.id,
                client_id=item.client_id,
                created_at=as_utc(item.created_at),
                updated_at=as_utc(item.updated_at),
                server_updated_at=now,
            )
            apply_payload(memory, item)
            memory.is_deleted = item.is_deleted
            try:
                assign_collection(db, user, memory, item.collection_id)
            except ValueError:
                memory.collection_id = None
            memory.tags = get_or_create_tags(db, user, item.tags)
            db.add(memory)
            accepted.append(item.client_id)
            continue

        if as_utc(item.updated_at) <= as_utc(existing.updated_at):
            conflicts.append(
                SyncConflict(
                    client_id=item.client_id,
                    resolution="server_wins",
                    server=serialize(existing),
                )
            )
            continue

        apply_payload(existing, item)
        existing.is_deleted = item.is_deleted
        existing.updated_at = as_utc(item.updated_at)
        existing.server_updated_at = now
        existing.version += 1
        try:
            assign_collection(db, user, existing, item.collection_id)
        except ValueError:
            pass
        if item.tags:
            existing.tags = get_or_create_tags(db, user, item.tags)
        accepted.append(item.client_id)

    db.commit()
    pulled, tombstones, _has_more = _pulled(db, user, payload.since, 200)
    return SyncPushResponse(
        accepted=accepted,
        conflicts=conflicts,
        duplicates=duplicates,
        server_time=now,
        pulled=pulled,
        tombstones=tombstones,
    )


@router.get("/pull", response_model=SyncPullResponse)
def pull(
    db: DbSession,
    user: CurrentUser,
    since: datetime | None = Query(None),
    limit: int = Query(100, ge=1, le=500),
) -> SyncPullResponse:
    items, tombstones, has_more = _pulled(db, user, since, limit)
    return SyncPullResponse(
        items=items, tombstones=tombstones, server_time=utcnow(), has_more=has_more
    )


@router.post("/full-resync", status_code=status.HTTP_202_ACCEPTED)
def full_resync(db: DbSession, user: CurrentUser) -> dict:
    """Mark every row as needing a push so a fresh device can rebuild state."""
    db.query(Memory).filter(Memory.user_id == user.id).update(
        {"server_updated_at": utcnow() - timedelta(seconds=1)}
    )
    db.commit()
    return {"status": "queued"}
