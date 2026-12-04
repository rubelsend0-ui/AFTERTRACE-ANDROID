"""Pydantic v2 request/response schemas with strict validation."""
from __future__ import annotations

import re
from datetime import datetime
from typing import Annotated, Literal

from pydantic import (
    BaseModel,
    ConfigDict,
    EmailStr,
    Field,
    field_validator,
    model_validator,
)

from app.core.sanitize import clean_text, normalise_url

ContentType = Literal["link", "video", "social", "image", "pdf", "document", "note", "screenshot"]
Theme = Literal["system", "light", "dark"]

PASSWORD_MIN = 10


def _validate_password(value: str) -> str:
    if len(value) < PASSWORD_MIN:
        raise ValueError(f"Password must be at least {PASSWORD_MIN} characters")
    if len(value) > 128:
        raise ValueError("Password must be at most 128 characters")
    if value.lower() in {"password123", "12345678910", "qwertyuiop1"}:
        raise ValueError("Password is too common")
    if not re.search(r"[A-Za-z]", value) or not re.search(r"\d", value):
        raise ValueError("Password must contain at least one letter and one number")
    return value


class ORMModel(BaseModel):
    model_config = ConfigDict(from_attributes=True)


# --------------------------------------------------------------------------
# Auth
# --------------------------------------------------------------------------
class RegisterRequest(BaseModel):
    email: EmailStr
    password: Annotated[str, Field(min_length=PASSWORD_MIN, max_length=128)]
    display_name: Annotated[str, Field(default="", max_length=120)]

    _pw = field_validator("password")(_validate_password)

    @field_validator("display_name")
    @classmethod
    def _clean_name(cls, value: str) -> str:
        return clean_text(value, max_length=120)


class LoginRequest(BaseModel):
    email: EmailStr
    password: Annotated[str, Field(min_length=1, max_length=128)]
    device_label: Annotated[str, Field(default="", max_length=120)] = ""


class RefreshRequest(BaseModel):
    refresh_token: Annotated[str, Field(min_length=20, max_length=200)]


class LogoutRequest(BaseModel):
    refresh_token: Annotated[str, Field(min_length=20, max_length=200)]
    all_devices: bool = False


class TokenPair(BaseModel):
    access_token: str
    refresh_token: str
    token_type: str = "bearer"
    expires_at: datetime
    user: "UserOut"


class UserOut(ORMModel):
    id: str
    email: EmailStr
    display_name: str
    created_at: datetime
    is_active: bool


class UserUpdate(BaseModel):
    display_name: Annotated[str | None, Field(default=None, max_length=120)]

    @field_validator("display_name")
    @classmethod
    def _clean(cls, value: str | None) -> str | None:
        return clean_text(value, max_length=120) if value is not None else None


class ChangePasswordRequest(BaseModel):
    current_password: Annotated[str, Field(min_length=1, max_length=128)]
    new_password: Annotated[str, Field(min_length=PASSWORD_MIN, max_length=128)]

    _pw = field_validator("new_password")(_validate_password)


# --------------------------------------------------------------------------
# Memories
# --------------------------------------------------------------------------
class MemoryBase(BaseModel):
    title: Annotated[str, Field(default="", max_length=500)]
    description: Annotated[str, Field(default="", max_length=5000)]
    url: Annotated[str | None, Field(default=None, max_length=2048)]
    content_text: Annotated[str, Field(default="", max_length=200_000)]
    content_type: ContentType = "link"
    preview_image_url: Annotated[str | None, Field(default=None, max_length=2048)]
    category: Annotated[str, Field(default="Uncategorised", max_length=60)]
    summary: Annotated[str, Field(default="", max_length=4000)]
    collection_id: str | None = None
    is_private: bool = False
    is_favorite: bool = False

    @field_validator("title", "description", "category")
    @classmethod
    def _clean(cls, value: str) -> str:
        return clean_text(value)

    @field_validator("content_text", "summary")
    @classmethod
    def _clean_long(cls, value: str) -> str:
        return clean_text(value)

    @field_validator("url")
    @classmethod
    def _url(cls, value: str | None) -> str | None:
        return normalise_url(value)

    @field_validator("preview_image_url")
    @classmethod
    def _preview(cls, value: str | None) -> str | None:
        return normalise_url(value)

    @model_validator(mode="after")
    def _require_content(self):
        if not (self.url or self.content_text.strip() or self.title.strip()):
            raise ValueError("A memory needs a URL, a title or some text")
        return self


class MemoryCreate(MemoryBase):
    tags: Annotated[list[Annotated[str, Field(max_length=60)]], Field(default_factory=list, max_length=30)]
    client_id: Annotated[str | None, Field(default=None, max_length=64)] = None


class MemoryUpdate(BaseModel):
    title: Annotated[str | None, Field(default=None, max_length=500)] = None
    description: Annotated[str | None, Field(default=None, max_length=5000)] = None
    content_text: Annotated[str | None, Field(default=None, max_length=200_000)] = None
    category: Annotated[str | None, Field(default=None, max_length=60)] = None
    summary: Annotated[str | None, Field(default=None, max_length=4000)] = None
    collection_id: str | None = None
    is_private: bool | None = None
    is_favorite: bool | None = None
    is_deleted: bool | None = None
    tags: Annotated[list[Annotated[str, Field(max_length=60)]] | None, Field(default=None, max_length=30)] = None
    updated_at: datetime | None = None

    @field_validator("title", "description", "category", "summary", "content_text")
    @classmethod
    def _clean(cls, value: str | None) -> str | None:
        return clean_text(value) if value is not None else None


class TagOut(ORMModel):
    id: str
    name: str


class CollectionBrief(ORMModel):
    id: str
    name: str
    color: str


class MemoryOut(ORMModel):
    id: str
    client_id: str
    title: str
    description: str
    url: str | None
    domain: str | None
    content_type: str
    preview_image_url: str | None
    content_text: str
    category: str
    summary: str
    ai_tags: list[str] = Field(default_factory=list)
    collection_id: str | None
    is_private: bool
    is_favorite: bool
    is_deleted: bool
    version: int
    created_at: datetime
    updated_at: datetime
    tags: list[TagOut] = Field(default_factory=list)


class MemoryList(BaseModel):
    items: list[MemoryOut]
    total: int
    limit: int
    offset: int
    next_offset: int | None = None


# --------------------------------------------------------------------------
# Collections & tags
# --------------------------------------------------------------------------
class CollectionCreate(BaseModel):
    name: Annotated[str, Field(min_length=1, max_length=120)]
    description: Annotated[str, Field(default="", max_length=500)] = ""
    color: Annotated[str, Field(default="#7C6BFF", pattern=r"^#[0-9A-Fa-f]{6}([0-9A-Fa-f]{2})?$")] = "#7C6BFF"
    icon: Annotated[str, Field(default="folder", max_length=40)] = "folder"
    is_private: bool = False

    @field_validator("name", "description")
    @classmethod
    def _clean(cls, value: str) -> str:
        return clean_text(value)


class CollectionOut(ORMModel):
    id: str
    name: str
    description: str
    color: str
    icon: str
    is_private: bool
    memory_count: int = 0
    created_at: datetime
    updated_at: datetime


class TagCreate(BaseModel):
    name: Annotated[str, Field(min_length=1, max_length=60)]

    @field_validator("name")
    @classmethod
    def _clean(cls, value: str) -> str:
        return clean_text(value).lower()


class TagWithCount(TagOut):
    memory_count: int = 0


# --------------------------------------------------------------------------
# Search
# --------------------------------------------------------------------------
class SearchRequest(BaseModel):
    query: Annotated[str, Field(default="", max_length=400)] = ""
    mode: Literal["keyword", "semantic"] = "keyword"
    tags: Annotated[list[str], Field(default_factory=list, max_length=20)]
    category: str | None = None
    domain: str | None = None
    content_type: ContentType | None = None
    date_from: datetime | None = None
    date_to: datetime | None = None
    include_private: bool = False
    limit: Annotated[int, Field(default=25, ge=1, le=100)] = 25
    offset: Annotated[int, Field(default=0, ge=0)] = 0


class ScoredMemory(BaseModel):
    memory: MemoryOut
    score: float
    reason: str = ""


class SearchResponse(BaseModel):
    items: list[ScoredMemory]
    total: int
    mode: str
    took_ms: int


# --------------------------------------------------------------------------
# AI
# --------------------------------------------------------------------------
class SummarizeRequest(BaseModel):
    memory_id: str | None = None
    text: Annotated[str, Field(default="", max_length=200_000)] = ""
    max_words: Annotated[int, Field(default=90, ge=20, le=400)] = 90


class SummarizeResponse(BaseModel):
    summary: str
    keywords: list[str] = Field(default_factory=list)
    provider: str


class CategorizeRequest(BaseModel):
    memory_id: str | None = None
    title: Annotated[str, Field(default="", max_length=500)] = ""
    text: Annotated[str, Field(default="", max_length=50_000)] = ""


class CategorizeResponse(BaseModel):
    category: str
    confidence: float
    tags: list[str] = Field(default_factory=list)
    provider: str


class ConnectionItem(BaseModel):
    memory: MemoryOut
    score: float
    shared_terms: list[str] = Field(default_factory=list)


class ConnectionsResponse(BaseModel):
    items: list[ConnectionItem]
    provider: str


class SemanticSearchRequest(SearchRequest):
    mode: Literal["semantic"] = "semantic"


class AIStatus(BaseModel):
    provider: str
    model: str
    remote: bool
    base_url: str | None = None


# --------------------------------------------------------------------------
# Settings
# --------------------------------------------------------------------------
class SettingsOut(ORMModel):
    theme: Theme = "system"
    dynamic_color: bool = False
    sync_enabled: bool = True
    sync_wifi_only: bool = False
    biometric_enabled: bool = False
    vault_auto_lock_seconds: int = 60
    ai_categorisation: bool = True
    ai_summaries: bool = True
    analytics_opt_in: bool = False


class SettingsUpdate(BaseModel):
    theme: Theme | None = None
    dynamic_color: bool | None = None
    sync_enabled: bool | None = None
    sync_wifi_only: bool | None = None
    biometric_enabled: bool | None = None
    vault_auto_lock_seconds: Annotated[int | None, Field(default=None, ge=15, le=3600)] = None
    ai_categorisation: bool | None = None
    ai_summaries: bool | None = None
    analytics_opt_in: bool | None = None


class AIConfigUpdate(BaseModel):
    """Per-user AI provider override. The key is encrypted before storage."""

    base_url: Annotated[str | None, Field(default=None, max_length=500)] = None
    model: Annotated[str | None, Field(default=None, max_length=120)] = None
    api_key: Annotated[str | None, Field(default=None, max_length=400)] = None
    clear_key: bool = False

    @field_validator("base_url")
    @classmethod
    def _url(cls, value: str | None) -> str | None:
        if value is None:
            return None
        cleaned = normalise_url(value)
        if cleaned is None:
            raise ValueError("base_url must be an absolute http(s) URL")
        return cleaned


# --------------------------------------------------------------------------
# Sync
# --------------------------------------------------------------------------
class SyncMemoryPayload(MemoryBase):
    client_id: Annotated[str, Field(min_length=1, max_length=64)]
    id: str | None = None
    is_deleted: bool = False
    created_at: datetime
    updated_at: datetime
    tags: Annotated[list[Annotated[str, Field(max_length=60)]], Field(default_factory=list, max_length=30)]


class SyncPushRequest(BaseModel):
    items: Annotated[list[SyncMemoryPayload], Field(default_factory=list, max_length=500)]
    since: datetime | None = None
    device_id: Annotated[str, Field(default="", max_length=64)] = ""


class SyncConflict(BaseModel):
    client_id: str
    resolution: Literal["client_wins", "server_wins"]
    server: MemoryOut | None = None


class SyncPushResponse(BaseModel):
    accepted: list[str]
    conflicts: list[SyncConflict]
    duplicates: list[str]
    server_time: datetime
    pulled: list[MemoryOut]
    tombstones: list[str]


class SyncPullResponse(BaseModel):
    items: list[MemoryOut]
    tombstones: list[str]
    server_time: datetime
    has_more: bool


# --------------------------------------------------------------------------
# Account
# --------------------------------------------------------------------------
class DeleteAccountRequest(BaseModel):
    password: Annotated[str, Field(min_length=1, max_length=128)]
    confirm: Annotated[str, Field(min_length=1, max_length=20)]

    @field_validator("confirm")
    @classmethod
    def _confirm(cls, value: str) -> str:
        if value.strip().upper() != "DELETE":
            raise ValueError("Type DELETE to confirm account deletion")
        return value


class ExportResponse(BaseModel):
    generated_at: datetime
    user: UserOut
    settings: SettingsOut
    collections: list[CollectionOut]
    tags: list[TagWithCount]
    memories: list[MemoryOut]


class HealthResponse(BaseModel):
    status: str
    version: str
    database: str
    ai_provider: str


TokenPair.model_rebuild()
