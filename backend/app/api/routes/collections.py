"""Collections (folders) owned by the current user."""
from __future__ import annotations

import uuid

from fastapi import APIRouter, HTTPException, status
from sqlalchemy import func, select
from sqlalchemy.orm import Session

from app.deps import CurrentUser, DbSession, get_owned_memory
from app.models import Collection, Memory, User
from app.schemas import CollectionCreate, CollectionOut

router = APIRouter(prefix="/collections", tags=["collections"])


def _with_counts(db: Session, user: User) -> list[CollectionOut]:
    counts = dict(
        db.execute(
            select(Memory.collection_id, func.count(Memory.id))
            .where(Memory.user_id == user.id, Memory.is_deleted.is_(False))
            .group_by(Memory.collection_id)
        ).all()
    )
    rows = db.execute(
        select(Collection).where(Collection.user_id == user.id).order_by(Collection.created_at.desc())
    ).scalars()
    output: list[CollectionOut] = []
    for row in rows:
        item = CollectionOut.model_validate(row)
        item.memory_count = counts.get(row.id, 0)
        output.append(item)
    return output


def _owned(db: Session, user: User, collection_id: str) -> Collection:
    collection = db.execute(
        select(Collection).where(Collection.id == collection_id, Collection.user_id == user.id)
    ).scalar_one_or_none()
    if collection is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Collection not found")
    return collection


@router.get("", response_model=list[CollectionOut])
def list_collections(db: DbSession, user: CurrentUser) -> list[CollectionOut]:
    return _with_counts(db, user)


@router.post("", response_model=CollectionOut, status_code=status.HTTP_201_CREATED)
def create_collection(payload: CollectionCreate, db: DbSession, user: CurrentUser) -> CollectionOut:
    exists = db.execute(
        select(Collection).where(Collection.user_id == user.id, Collection.name == payload.name)
    ).scalar_one_or_none()
    if exists is not None:
        raise HTTPException(status_code=status.HTTP_409_CONFLICT, detail="A collection with this name exists")
    collection = Collection(
        id=str(uuid.uuid4()),
        user_id=user.id,
        name=payload.name,
        description=payload.description,
        color=payload.color,
        icon=payload.icon,
        is_private=payload.is_private,
    )
    db.add(collection)
    db.commit()
    db.refresh(collection)
    return CollectionOut.model_validate(collection)


@router.patch("/{collection_id}", response_model=CollectionOut)
def update_collection(
    collection_id: str, payload: CollectionCreate, db: DbSession, user: CurrentUser
) -> CollectionOut:
    collection = _owned(db, user, collection_id)
    collection.name = payload.name
    collection.description = payload.description
    collection.color = payload.color
    collection.icon = payload.icon
    collection.is_private = payload.is_private
    db.commit()
    db.refresh(collection)
    return CollectionOut.model_validate(collection)


@router.post("/{collection_id}/memories/{memory_id}", response_model=CollectionOut)
def add_memory(collection_id: str, memory_id: str, db: DbSession, user: CurrentUser) -> CollectionOut:
    collection = _owned(db, user, collection_id)
    memory = get_owned_memory(memory_id, db, user)
    memory.collection_id = collection.id
    memory.version += 1
    db.commit()
    db.refresh(collection)
    item = CollectionOut.model_validate(collection)
    item.memory_count = db.execute(
        select(func.count(Memory.id)).where(
            Memory.collection_id == collection.id, Memory.is_deleted.is_(False)
        )
    ).scalar_one()
    return item


@router.delete("/{collection_id}", status_code=status.HTTP_204_NO_CONTENT)
def delete_collection(collection_id: str, db: DbSession, user: CurrentUser) -> None:
    collection = _owned(db, user, collection_id)
    db.execute(
        Memory.__table__.update().where(Memory.collection_id == collection.id).values(collection_id=None)
    )
    db.delete(collection)
    db.commit()
