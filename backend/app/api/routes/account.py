"""Account export and deletion (GDPR-style data rights)."""
from __future__ import annotations

from fastapi import APIRouter, HTTPException, status
from sqlalchemy import select
from sqlalchemy.orm import selectinload

from app.core.security import verify_password
from app.deps import CurrentUser, DbSession
from app.models import Collection, Memory, Tag, UserSettings, utcnow
from app.schemas import (
    CollectionOut,
    DeleteAccountRequest,
    ExportResponse,
    MemoryOut,
    SettingsOut,
    TagWithCount,
    UserOut,
)

router = APIRouter(prefix="/account", tags=["account"])


@router.get("/export", response_model=ExportResponse)
def export_data(db: DbSession, user: CurrentUser) -> ExportResponse:
    memories = list(
        db.execute(
            select(Memory)
            .where(Memory.user_id == user.id)
            .options(selectinload(Memory.tags))
            .order_by(Memory.created_at.desc())
        ).scalars()
    )
    collections = list(
        db.execute(select(Collection).where(Collection.user_id == user.id)).scalars()
    )
    tags = list(db.execute(select(Tag).where(Tag.user_id == user.id)).scalars())
    settings_row = db.execute(
        select(UserSettings).where(UserSettings.user_id == user.id)
    ).scalar_one_or_none()
    return ExportResponse(
        generated_at=utcnow(),
        user=UserOut.model_validate(user),
        settings=SettingsOut.model_validate(settings_row) if settings_row else SettingsOut(),
        collections=[CollectionOut.model_validate(c) for c in collections],
        tags=[TagWithCount(id=t.id, name=t.name) for t in tags],
        memories=[MemoryOut.model_validate(m) for m in memories],
    )


@router.delete("", status_code=status.HTTP_204_NO_CONTENT)
def delete_account(payload: DeleteAccountRequest, db: DbSession, user: CurrentUser) -> None:
    if not verify_password(payload.password, user.password_hash):
        raise HTTPException(status_code=status.HTTP_400_BAD_REQUEST, detail="Password is incorrect")
    # Cascades remove memories, tags, collections, tokens and settings.
    db.delete(user)
    db.commit()
