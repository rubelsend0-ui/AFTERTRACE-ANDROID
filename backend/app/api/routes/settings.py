"""User settings and per-user AI provider configuration."""
from __future__ import annotations

from fastapi import APIRouter, status
from sqlalchemy import select

from app.deps import CurrentUser, DbSession
from app.models import UserSettings
from app.schemas import AIConfigUpdate, SettingsOut, SettingsUpdate
from app.services.ai import engine
from app.services.crypto import encrypt_secret, mask_secret

router = APIRouter(prefix="/settings", tags=["settings"])


def _settings_for(db: DbSession, user) -> UserSettings:
    row = db.execute(select(UserSettings).where(UserSettings.user_id == user.id)).scalar_one_or_none()
    if row is None:
        row = UserSettings(user_id=user.id)
        db.add(row)
        db.commit()
        db.refresh(row)
    return row


@router.get("", response_model=SettingsOut)
def get_settings(db: DbSession, user: CurrentUser) -> SettingsOut:
    return SettingsOut.model_validate(_settings_for(db, user))


@router.patch("", response_model=SettingsOut)
def update_settings(payload: SettingsUpdate, db: DbSession, user: CurrentUser) -> SettingsOut:
    row = _settings_for(db, user)
    for field, value in payload.model_dump(exclude_unset=True).items():
        if value is not None:
            setattr(row, field, value)
    db.commit()
    db.refresh(row)
    return SettingsOut.model_validate(row)


@router.get("/ai")
def get_ai_config(db: DbSession, user: CurrentUser) -> dict:
    from app.services.crypto import decrypt_secret

    key = ""
    if user.ai_key_ciphertext:
        try:
            key = decrypt_secret(user.ai_key_ciphertext)
        except Exception:  # pragma: no cover
            key = ""
    return {
        "base_url": user.ai_base_url or "",
        "model": user.ai_model or "",
        "api_key_masked": mask_secret(key),
        "has_key": bool(key),
        "status": engine.status(api_key=key or None, base_url=user.ai_base_url, model=user.ai_model),
    }


@router.patch("/ai")
def update_ai_config(payload: AIConfigUpdate, db: DbSession, user: CurrentUser) -> dict:
    if payload.base_url is not None:
        user.ai_base_url = payload.base_url
    if payload.model is not None:
        user.ai_model = payload.model
    if payload.clear_key:
        user.ai_key_ciphertext = None
    elif payload.api_key:
        user.ai_key_ciphertext = encrypt_secret(payload.api_key)
    db.commit()
    return {"status": "updated", "has_key": bool(user.ai_key_ciphertext)}


@router.delete("/ai", status_code=status.HTTP_204_NO_CONTENT)
def clear_ai_config(db: DbSession, user: CurrentUser) -> None:
    user.ai_key_ciphertext = None
    user.ai_base_url = None
    user.ai_model = None
    db.commit()
