"""Keyword and semantic search.

Keyword mode ranks rows with a weighted term-overlap score computed in SQL for the
candidate set (so it scales with an index on ``user_id``) and refined in Python.
Semantic mode embeds the query and every candidate, then ranks by cosine
similarity; with no remote embedding provider it uses the deterministic hashed
bag-of-words vector, so the feature still works offline.
"""
from __future__ import annotations

import re
from dataclasses import dataclass

from sqlalchemy import or_, select
from sqlalchemy.orm import Session, selectinload

from app.models import Memory, User
from app.schemas import SearchRequest
from app.services.ai import content_terms, engine

_FIELD_WEIGHTS = {"title": 3.0, "description": 1.4, "content_text": 1.0, "domain": 1.8, "category": 1.2, "url": 1.0}


@dataclass(slots=True)
class RankedMemory:
    memory: Memory
    score: float
    reason: str


def _candidates(db: Session, user: User, request: SearchRequest) -> list[Memory]:
    stmt = (
        select(Memory)
        .where(Memory.user_id == user.id, Memory.is_deleted.is_(False))
        .options(selectinload(Memory.tags))
        .limit(500)
    )
    if not request.include_private:
        stmt = stmt.where(Memory.is_private.is_(False))
    if request.category:
        stmt = stmt.where(Memory.category == request.category)
    if request.domain:
        stmt = stmt.where(Memory.domain == request.domain.lower())
    if request.content_type:
        stmt = stmt.where(Memory.content_type == request.content_type)
    if request.date_from:
        stmt = stmt.where(Memory.created_at >= request.date_from)
    if request.date_to:
        stmt = stmt.where(Memory.created_at <= request.date_to)
    if request.tags:
        from app.models import Tag

        stmt = stmt.join(Memory.tags).where(Tag.name.in_([t.lower() for t in request.tags]))
    terms = content_terms(request.query)
    if request.mode == "keyword" and terms:
        pattern_clauses = []
        for term in terms[:8]:
            like = f"%{term}%"
            pattern_clauses.append(Memory.title.ilike(like))
            pattern_clauses.append(Memory.content_text.ilike(like))
            pattern_clauses.append(Memory.description.ilike(like))
        stmt = stmt.where(or_(*pattern_clauses))
    return list(db.execute(stmt).scalars().unique())


def keyword_score(memory: Memory, query: str) -> tuple[float, str]:
    terms = content_terms(query)
    if not terms:
        return (0.0, "")
    haystacks = {
        "title": (memory.title or "").lower(),
        "description": (memory.description or "").lower(),
        "content_text": (memory.content_text or "").lower(),
        "domain": (memory.domain or "").lower(),
        "category": (memory.category or "").lower(),
        "url": (memory.url or "").lower(),
    }
    tag_text = " ".join(tag.name for tag in memory.tags).lower()
    haystacks["title"] = f"{haystacks['title']} {tag_text}"
    score = 0.0
    matched: list[str] = []
    for term in terms:
        best = 0.0
        for field, weight in _FIELD_WEIGHTS.items():
            if term in haystacks[field]:
                best = max(best, weight)
        if best:
            score += best
            matched.append(term)
    if not matched:
        return (0.0, "")
    coverage = len(matched) / len(terms)
    phrase_bonus = 1.5 if query.lower().strip() in haystacks["title"] else 0.0
    recency = 0.0
    if memory.created_at is not None:
        from app.services.memory_service import as_utc
        from datetime import datetime, timezone

        age_days = (datetime.now(timezone.utc) - as_utc(memory.created_at)).days
        if age_days <= 7:
            recency = 0.2
        elif age_days <= 30:
            recency = 0.1
    return (round(score * coverage + phrase_bonus + recency, 4), f"matched {', '.join(matched[:4])}")


async def search(db: Session, user: User, request: SearchRequest) -> tuple[list[RankedMemory], int]:
    candidates = _candidates(db, user, request)
    if request.mode == "semantic" and request.query.strip():
        docs = [
            f"{m.title}\n{m.description}\n{(m.content_text or '')[:1500]}\n{m.category}"
            for m in candidates
        ]
        scores = await engine.rank(request.query, docs)
        ranked = [
            RankedMemory(memory=m, score=round(s, 4), reason="semantic similarity")
            for m, s in zip(candidates, scores)
            if s > 0.01
        ]
    elif request.query.strip():
        ranked = []
        for memory in candidates:
            score, reason = keyword_score(memory, request.query)
            if score > 0:
                ranked.append(RankedMemory(memory=memory, score=score, reason=reason))
    else:
        ranked = [RankedMemory(memory=m, score=1.0, reason="filter match") for m in candidates]

    ranked.sort(key=lambda r: (r.score, r.memory.created_at or 0), reverse=True)
    total = len(ranked)
    window = ranked[request.offset : request.offset + request.limit]
    return window, total


def suggestions(db: Session, user: User, prefix: str, limit: int = 8) -> list[str]:
    pattern = f"%{prefix.lower()}%"
    titles = db.execute(
        select(Memory.title)
        .where(
            Memory.user_id == user.id,
            Memory.is_deleted.is_(False),
            Memory.is_private.is_(False),
            Memory.title.ilike(pattern),
        )
        .order_by(Memory.created_at.desc())
        .limit(limit)
    ).scalars()
    results: list[str] = []
    for title in titles:
        cleaned = re.sub(r"\s+", " ", title or "").strip()
        if cleaned and cleaned not in results:
            results.append(cleaned)
    return results
