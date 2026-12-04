"""Application configuration.

Every value is overridable through an environment variable so that no secret
ever needs to live in the repository. See backend/.env.example.
"""
from __future__ import annotations

from functools import lru_cache
from typing import List

from pydantic import Field, field_validator
from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(
        env_file=".env", env_file_encoding="utf-8", extra="ignore"
    )

    # --- Core -------------------------------------------------------------
    app_name: str = "AFTERTRACE"
    env: str = Field(default="development", alias="AFTERTRACE_ENV")
    secret_key: str = Field(
        default="dev-only-insecure-key-change-me",
        alias="AFTERTRACE_SECRET_KEY",
    )
    api_prefix: str = "/api/v1"

    # --- Database ---------------------------------------------------------
    database_url: str = Field(
        default="sqlite:///./aftertrace.db", alias="DATABASE_URL"
    )
    db_pool_size: int = 5
    db_max_overflow: int = 10

    # --- Tokens -----------------------------------------------------------
    access_token_minutes: int = Field(default=30, alias="AFTERTRACE_ACCESS_TOKEN_MINUTES")
    refresh_token_days: int = Field(default=30, alias="AFTERTRACE_REFRESH_TOKEN_DAYS")
    jwt_algorithm: str = "HS256"
    jwt_issuer: str = "aftertrace"

    # --- CORS -------------------------------------------------------------
    cors_origins: List[str] = Field(default_factory=list, alias="AFTERTRACE_CORS_ORIGINS")

    # --- Rate limiting ----------------------------------------------------
    redis_url: str | None = Field(default=None, alias="REDIS_URL")
    login_rate_limit: int = 10           # attempts per window per IP+email
    login_rate_window_seconds: int = 300
    global_rate_limit: int = 240         # requests per window per IP
    global_rate_window_seconds: int = 60

    # --- AI provider ------------------------------------------------------
    ai_api_key: str | None = Field(default=None, alias="AI_API_KEY")
    ai_base_url: str = Field(default="https://api.openai.com/v1", alias="AI_BASE_URL")
    ai_model: str = Field(default="gpt-4o-mini", alias="AI_MODEL")
    ai_timeout_seconds: float = Field(default=20.0, alias="AI_TIMEOUT_SECONDS")

    # --- Uploads ----------------------------------------------------------
    max_upload_mb: int = Field(default=25, alias="AFTERTRACE_MAX_UPLOAD_MB")
    upload_dir: str = Field(default="/tmp/aftertrace-uploads", alias="AFTERTRACE_UPLOAD_DIR")
    allowed_upload_types: List[str] = Field(
        default_factory=lambda: [
            "image/jpeg",
            "image/png",
            "image/webp",
            "image/heic",
            "application/pdf",
            "text/plain",
        ]
    )

    @field_validator("cors_origins", mode="before")
    @classmethod
    def _split_origins(cls, value):
        if isinstance(value, str):
            return [item.strip() for item in value.split(",") if item.strip()]
        return value or []

    @property
    def is_production(self) -> bool:
        return self.env.lower() in {"production", "prod"}

    @property
    def ai_enabled(self) -> bool:
        return bool(self.ai_api_key)


@lru_cache
def get_settings() -> Settings:
    return Settings()


settings = get_settings()
