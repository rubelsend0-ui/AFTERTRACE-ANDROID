"""Registration, login, refresh-token rotation and session management."""
from __future__ import annotations

import uuid
from datetime import timedelta

from fastapi import APIRouter, HTTPException, Request, status
from sqlalchemy.orm import Session

from app.core.config import settings
from app.core.security import (
    create_access_token,
    digest_refresh_token,
    hash_password,
    new_refresh_token,
    utcnow,
    verify_password,
)
from app.deps import CurrentUser, DbSession, enforce_rate_limit
from app.models import RefreshToken, User, UserSettings
from app.schemas import (
    ChangePasswordRequest,
    LoginRequest,
    LogoutRequest,
    RefreshRequest,
    RegisterRequest,
    TokenPair,
    UserOut,
    UserUpdate,
)
from app.services.memory_service import as_utc

router = APIRouter(prefix="/auth", tags=["auth"])

GENERIC_LOGIN_ERROR = "Invalid email or password"


def _issue_tokens(db: Session, user: User, device_label: str = "") -> TokenPair:
    access_token, expires_at = create_access_token(user.id)
    refresh_raw = new_refresh_token()
    db.add(
        RefreshToken(
            id=str(uuid.uuid4()),
            user_id=user.id,
            token_hash=digest_refresh_token(refresh_raw),
            expires_at=utcnow() + timedelta(days=settings.refresh_token_days),
            device_label=(device_label or "")[:120],
        )
    )
    db.commit()
    return TokenPair(
        access_token=access_token,
        refresh_token=refresh_raw,
        expires_at=expires_at,
        user=UserOut.model_validate(user),
    )


@router.post("/register", response_model=TokenPair, status_code=status.HTTP_201_CREATED)
def register(payload: RegisterRequest, request: Request, db: DbSession) -> TokenPair:
    enforce_rate_limit(request, bucket="register", limit=5, window=3600)
    email = payload.email.lower()
    if db.query(User).filter(User.email == email).first() is not None:
        # Same shape as a validation error, but we still refuse to disclose more.
        raise HTTPException(status_code=status.HTTP_409_CONFLICT, detail="An account with this email already exists")

    user = User(
        id=str(uuid.uuid4()),
        email=email,
        password_hash=hash_password(payload.password),
        display_name=payload.display_name or email.split("@")[0][:120],
    )
    db.add(user)
    db.flush()
    db.add(UserSettings(user_id=user.id))
    db.commit()
    return _issue_tokens(db, user, request.headers.get("user-agent", ""))


@router.post("/login", response_model=TokenPair)
def login(payload: LoginRequest, request: Request, db: DbSession) -> TokenPair:
    email = payload.email.lower()
    # Two buckets: one per IP, one per account, so neither vector is unlimited.
    enforce_rate_limit(
        request,
        bucket=f"login-ip-{email}",
        limit=settings.login_rate_limit,
        window=settings.login_rate_window_seconds,
    )
    enforce_rate_limit(request, bucket="login-ip", limit=40, window=settings.login_rate_window_seconds)

    user = db.query(User).filter(User.email == email).one_or_none()
    if user is None or not verify_password(payload.password, user.password_hash):
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED, detail=GENERIC_LOGIN_ERROR)
    if not user.is_active:
        raise HTTPException(status_code=status.HTTP_403_FORBIDDEN, detail="Account disabled")
    return _issue_tokens(db, user, payload.device_label)


@router.post("/refresh", response_model=TokenPair)
def refresh(payload: RefreshRequest, request: Request, db: DbSession) -> TokenPair:
    enforce_rate_limit(request, bucket="refresh", limit=60, window=300)
    token_hash = digest_refresh_token(payload.refresh_token)
    stored = db.query(RefreshToken).filter(RefreshToken.token_hash == token_hash).one_or_none()
    if stored is None:
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED, detail="Invalid refresh token")

    if stored.revoked:
        # Replay of a rotated token: assume compromise and kill every session.
        db.query(RefreshToken).filter(
            RefreshToken.user_id == stored.user_id, RefreshToken.revoked.is_(False)
        ).update({"revoked": True})
        db.commit()
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED, detail="Session revoked, please sign in again")

    if as_utc(stored.expires_at) <= utcnow():
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED, detail="Session expired, please sign in again")

    user = db.get(User, stored.user_id)
    if user is None or not user.is_active:
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED, detail="Account unavailable")

    access_token, expires_at = create_access_token(user.id)
    new_raw = new_refresh_token()
    replacement = RefreshToken(
        id=str(uuid.uuid4()),
        user_id=user.id,
        token_hash=digest_refresh_token(new_raw),
        expires_at=utcnow() + timedelta(days=settings.refresh_token_days),
        device_label=stored.device_label,
    )
    db.add(replacement)
    stored.revoked = True
    stored.replaced_by = replacement.id
    db.commit()
    return TokenPair(
        access_token=access_token,
        refresh_token=new_raw,
        expires_at=expires_at,
        user=UserOut.model_validate(user),
    )


@router.post("/logout", status_code=status.HTTP_204_NO_CONTENT)
def logout(payload: LogoutRequest, db: DbSession, user: CurrentUser) -> None:
    query = db.query(RefreshToken).filter(RefreshToken.user_id == user.id, RefreshToken.revoked.is_(False))
    if payload.all_devices:
        query.update({"revoked": True})
    else:
        query.filter(RefreshToken.token_hash == digest_refresh_token(payload.refresh_token)).update(
            {"revoked": True}
        )
    db.commit()


@router.get("/me", response_model=UserOut)
def me(user: CurrentUser) -> UserOut:
    return UserOut.model_validate(user)


@router.patch("/me", response_model=UserOut)
def update_me(payload: UserUpdate, db: DbSession, user: CurrentUser) -> UserOut:
    if payload.display_name is not None:
        user.display_name = payload.display_name
    db.commit()
    db.refresh(user)
    return UserOut.model_validate(user)


@router.post("/change-password", status_code=status.HTTP_204_NO_CONTENT)
def change_password(payload: ChangePasswordRequest, db: DbSession, user: CurrentUser) -> None:
    if not verify_password(payload.current_password, user.password_hash):
        raise HTTPException(status_code=status.HTTP_400_BAD_REQUEST, detail="Current password is incorrect")
    user.password_hash = hash_password(payload.new_password)
    db.query(RefreshToken).filter(
        RefreshToken.user_id == user.id, RefreshToken.revoked.is_(False)
    ).update({"revoked": True})
    db.commit()


@router.get("/sessions")
def list_sessions(db: DbSession, user: CurrentUser) -> list[dict]:
    rows = (
        db.query(RefreshToken)
        .filter(RefreshToken.user_id == user.id, RefreshToken.revoked.is_(False))
        .order_by(RefreshToken.created_at.desc())
        .limit(50)
        .all()
    )
    return [
        {
            "id": row.id,
            "device_label": row.device_label,
            "created_at": as_utc(row.created_at).isoformat(),
            "expires_at": as_utc(row.expires_at).isoformat(),
        }
        for row in rows
    ]


@router.delete("/sessions/{session_id}", status_code=status.HTTP_204_NO_CONTENT)
def revoke_session(session_id: str, db: DbSession, user: CurrentUser) -> None:
    updated = (
        db.query(RefreshToken)
        .filter(RefreshToken.id == session_id, RefreshToken.user_id == user.id)
        .update({"revoked": True})
    )
    if not updated:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Session not found")
    db.commit()
