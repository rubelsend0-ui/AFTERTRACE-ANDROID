"""AI endpoints: summaries, categorisation, semantic search, connections and
forgotten gems. All of them fall back to the local engine, so they never fail
just because a provider key is missing or the provider is rate limited."""
from __future__ import annotations

from datetime import timedelta

from fastapi import APIRouter, HTTPException, Query, status
from sqlalchemy import select
from sqlalchemy.orm import selectinload

from app.deps import CurrentUser, DbSession, get_owned_memory
from app.models import Memory, User, utcnow
from app.schemas import (
    AIStatus,
    CategorizeRequest,
    CategorizeResponse,
    ConnectionItem,
    ConnectionsResponse,
    MemoryOut,
    SearchRequest,
    SemanticSearchRequest,
    ScoredMemory,
    SearchResponse,
    SummarizeRequest,
    SummarizeResponse,
)
from app.services import search_service
from app.services.ai import content_terms, engine
from app.services.crypto import decrypt_secret
from app.services.memory_service import as_utc, serialize

router = APIRouter(prefix="/ai", tags=["ai"])


def _credentials(db: DbSession, user: User) -> dict:
    key = None
    if user.ai_key_ciphertext:
        try:
            key = decrypt_secret(user.ai_key_ciphertext)
        except Exception:  # pragma: no cover - rotated secret
            key = None
    return {"api_key": key, "base_url": user.ai_base_url, "model": user.ai_model}


@router.get("/status", response_model=AIStatus)
def ai_status(db: DbSession, user: CurrentUser) -> AIStatus:
    info = engine.status(**_credentials(db, user))
    return AIStatus(**info)


def _memory_text(memory: Memory) -> str:
    parts = [memory.title, memory.description, memory.content_text]
    return "\n\n".join(part for part in parts if part)


@router.post("/summarize", response_model=SummarizeResponse)
async def summarize(payload: SummarizeRequest, db: DbSession, user: CurrentUser) -> SummarizeResponse:
    creds = _credentials(db, user)
    text = payload.text
    memory: Memory | None = None
    if payload.memory_id:
        memory = get_owned_memory(payload.memory_id, db, user)
        text = text or _memory_text(memory)
    if not text.strip():
        raise HTTPException(status_code=status.HTTP_400_BAD_REQUEST, detail="Nothing to summarise")
    result = await engine.summarize(text, payload.max_words, **creds)
    if memory is not None and result.summary:
        memory.summary = result.summary
        memory.version += 1
        memory.server_updated_at = utcnow()
        db.commit()
    return SummarizeResponse(summary=result.summary, keywords=result.keywords, provider=result.provider)


@router.post("/categorize", response_model=CategorizeResponse)
async def categorize(payload: CategorizeRequest, db: DbSession, user: CurrentUser) -> CategorizeResponse:
    creds = _credentials(db, user)
    title, text = payload.title, payload.text
    memory: Memory | None = None
    if payload.memory_id:
        memory = get_owned_memory(payload.memory_id, db, user)
        title, text = memory.title, _memory_text(memory)
    if not (title or text).strip():
        raise HTTPException(status_code=status.HTTP_400_BAD_REQUEST, detail="Nothing to classify")
    result = await engine.categorize(title, text, **creds)
    if memory is not None:
        memory.category = result.category
        memory.ai_tags = result.tags
        memory.version += 1
        memory.server_updated_at = utcnow()
        db.commit()
    return CategorizeResponse(
        category=result.category, confidence=result.confidence, tags=result.tags, provider=result.provider
    )


@router.post("/search", response_model=SearchResponse)
async def semantic_search(payload: SemanticSearchRequest, db: DbSession, user: CurrentUser) -> SearchResponse:
    ranked, total = await search_service.search(db, user, payload)
    return SearchResponse(
        items=[
            ScoredMemory(memory=MemoryOut.model_validate(item.memory), score=item.score, reason=item.reason)
            for item in ranked
        ],
        total=total,
        mode="semantic",
        took_ms=0,
    )


@router.get("/connections/{memory_id}", response_model=ConnectionsResponse)
async def connections(
    memory_id: str, db: DbSession, user: CurrentUser, limit: int = Query(6, ge=1, le=20)
) -> ConnectionsResponse:
    anchor = get_owned_memory(memory_id, db, user)
    creds = _credentials(db, user)
    rows = list(
        db.execute(
            select(Memory)
            .where(
                Memory.user_id == user.id,
                Memory.id != anchor.id,
                Memory.is_deleted.is_(False),
                Memory.is_private.is_(anchor.is_private) | Memory.is_private.is_(False),
            )
            .options(selectinload(Memory.tags))
            .limit(300)
        ).scalars()
    )
    if not rows:
        return ConnectionsResponse(items=[], provider="local-heuristic")

    anchor_text = _memory_text(anchor)
    scores = await engine.rank(anchor_text, [_memory_text(row) for row in rows], api_key=creds["api_key"], base_url=creds["base_url"])
    anchor_terms = set(content_terms(anchor_text))
    items: list[ConnectionItem] = []
    for row, score in zip(rows, scores):
        if score <= 0.02:
            continue
        shared = sorted(anchor_terms & set(content_terms(_memory_text(row))))[:5]
        items.append(ConnectionItem(memory=serialize(row), score=round(score, 4), shared_terms=shared))
    items.sort(key=lambda item: item.score, reverse=True)
    provider = "remote-openai-compatible" if creds["api_key"] else "local-heuristic"
    return ConnectionsResponse(items=items[:limit], provider=provider)


@router.get("/forgotten-gems", response_model=ConnectionsResponse)
def forgotten_gems(
    db: DbSession,
    user: CurrentUser,
    older_than_days: int = Query(45, ge=0, le=3650),
    limit: int = Query(8, ge=1, le=30),
) -> ConnectionsResponse:
    """Older saves the user never revisited, ranked by richness of content."""
    cutoff = utcnow() - timedelta(days=older_than_days)
    rows = list(
        db.execute(
            select(Memory)
            .where(
                Memory.user_id == user.id,
                Memory.is_deleted.is_(False),
                Memory.is_private.is_(False),
                Memory.created_at <= cutoff,
            )
            .options(selectinload(Memory.tags))
            .order_by(Memory.is_favorite.desc(), Memory.created_at.asc())
            .limit(200)
        ).scalars()
    )
    scored: list[ConnectionItem] = []
    for row in rows:
        text_length = len(_memory_text(row))
        richness = min(1.0, text_length / 4000)
        favourite = 0.15 if row.is_favorite else 0.0
        age_days = max(1, (utcnow() - as_utc(row.created_at)).days)
        age_bonus = min(0.35, age_days / 365)
        score = round(richness * 0.6 + favourite + age_bonus, 4)
        scored.append(ConnectionItem(memory=serialize(row), score=score, shared_terms=[t.name for t in row.tags][:3]))
    scored.sort(key=lambda item: item.score, reverse=True)
    return ConnectionsResponse(items=scored[:limit], provider="local-heuristic")
