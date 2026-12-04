"""Tag listing and management."""
from __future__ import annotations

import uuid

from fastapi import APIRouter, HTTPException, status
from sqlalchemy import func, select

from app.deps import CurrentUser, DbSession
from app.models import Memory, Tag, memory_tags
from app.schemas import TagCreate, TagWithCount

router = APIRouter(prefix="/tags", tags=["tags"])


@router.get("", response_model=list[TagWithCount])
def list_tags(db: DbSession, user: CurrentUser) -> list[TagWithCount]:
    rows = db.execute(
        select(Tag.name, func.count(memory_tags.c.memory_id))
        .outerjoin(memory_tags, memory_tags.c.tag_id == Tag.id)
        .outerjoin(Memory, (Memory.id == memory_tags.c.memory_id) & (Memory.is_deleted.is_(False)))
        .where(Tag.user_id == user.id)
        .group_by(Tag.id, Tag.name)
        .order_by(func.count(memory_tags.c.memory_id).desc(), Tag.name)
        .limit(500)
    ).all()
    return [TagWithCount(id="", name=name, memory_count=count) for name, count in rows]


@router.post("", response_model=TagWithCount, status_code=status.HTTP_201_CREATED)
def create_tag(payload: TagCreate, db: DbSession, user: CurrentUser) -> TagWithCount:
    existing = db.execute(
        select(Tag).where(Tag.user_id == user.id, Tag.name == payload.name)
    ).scalar_one_or_none()
    if existing is not None:
        return TagWithCount(id=existing.id, name=existing.name, memory_count=0)
    tag = Tag(id=str(uuid.uuid4()), user_id=user.id, name=payload.name)
    db.add(tag)
    db.commit()
    return TagWithCount(id=tag.id, name=tag.name, memory_count=0)


@router.delete("/{tag_id}", status_code=status.HTTP_204_NO_CONTENT)
def delete_tag(tag_id: str, db: DbSession, user: CurrentUser) -> None:
    tag = db.execute(select(Tag).where(Tag.id == tag_id, Tag.user_id == user.id)).scalar_one_or_none()
    if tag is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Tag not found")
    db.delete(tag)
    db.commit()
