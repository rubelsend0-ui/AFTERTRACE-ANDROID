"""Search endpoints: keyword, semantic, filters, suggestions."""
from __future__ import annotations

import time

from fastapi import APIRouter, Query
from sqlalchemy import select

from app.deps import CurrentUser, DbSession
from app.models import RecentSearch, User
from app.schemas import MemoryOut, ScoredMemory, SearchRequest, SearchResponse
from app.services import search_service

router = APIRouter(prefix="/search", tags=["search"])


def _record(db, user: User, query: str, mode: str) -> None:
    cleaned = query.strip()[:400]
    if not cleaned:
        return
    existing = db.execute(
        select(RecentSearch).where(RecentSearch.user_id == user.id, RecentSearch.query == cleaned)
    ).scalar_one_or_none()
    if existing is not None:
        db.delete(existing)
    db.add(RecentSearch(user_id=user.id, query=cleaned, mode=mode))
    db.flush()
    # Keep the recent list bounded per user.
    stale = list(
        db.execute(
            select(RecentSearch)
            .where(RecentSearch.user_id == user.id)
            .order_by(RecentSearch.created_at.desc())
            .offset(30)
        ).scalars()
    )
    for row in stale:
        db.delete(row)
    db.commit()


@router.post("", response_model=SearchResponse)
async def search(payload: SearchRequest, db: DbSession, user: CurrentUser) -> SearchResponse:
    started = time.perf_counter()
    ranked, total = await search_service.search(db, user, payload)
    took_ms = int((time.perf_counter() - started) * 1000)
    if payload.query.strip():
        _record(db, user, payload.query, payload.mode)
    return SearchResponse(
        items=[
            ScoredMemory(memory=MemoryOut.model_validate(item.memory), score=item.score, reason=item.reason)
            for item in ranked
        ],
        total=total,
        mode=payload.mode,
        took_ms=took_ms,
    )


@router.get("/suggestions", response_model=list[str])
def suggestions(db: DbSession, user: CurrentUser, q: str = Query("", max_length=120)) -> list[str]:
    if len(q.strip()) < 2:
        return []
    return search_service.suggestions(db, user, q.strip())


@router.get("/recent", response_model=list[str])
def recent(db: DbSession, user: CurrentUser, limit: int = Query(10, ge=1, le=30)) -> list[str]:
    rows = db.execute(
        select(RecentSearch.query)
        .where(RecentSearch.user_id == user.id)
        .order_by(RecentSearch.created_at.desc())
        .limit(limit)
    ).scalars()
    return [row for row in rows]


@router.delete("/recent", status_code=204)
def clear_recent(db: DbSession, user: CurrentUser) -> None:
    db.query(RecentSearch).filter(RecentSearch.user_id == user.id).delete()
    db.commit()


@router.get("/facets")
def facets(db: DbSession, user: CurrentUser) -> dict:
    from sqlalchemy import func

    from app.models import Memory

    categories = dict(
        db.execute(
            select(Memory.category, func.count(Memory.id))
            .where(Memory.user_id == user.id, Memory.is_deleted.is_(False))
            .group_by(Memory.category)
        ).all()
    )
    domains = dict(
        db.execute(
            select(Memory.domain, func.count(Memory.id))
            .where(Memory.user_id == user.id, Memory.is_deleted.is_(False), Memory.domain.isnot(None))
            .group_by(Memory.domain)
            .order_by(func.count(Memory.id).desc())
            .limit(25)
        ).all()
    )
    return {"categories": categories, "domains": domains}
