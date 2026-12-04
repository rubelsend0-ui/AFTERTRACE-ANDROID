"""AFTERTRACE FastAPI application factory."""
from __future__ import annotations

import logging
import time
from contextlib import asynccontextmanager

from fastapi import FastAPI, Request, status
from fastapi.exceptions import RequestValidationError
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import JSONResponse
from sqlalchemy import text
from starlette.exceptions import HTTPException as StarletteHTTPException

from app.api.routes import account, ai, auth, collections, memories, search, settings as settings_routes, sync, tags, uploads
from app.core.config import settings
from app.core.database import Base, engine
from app.core.rate_limit import limiter
from app.schemas import HealthResponse
from app.services.ai import engine as ai_engine

logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s %(levelname)s %(name)s %(message)s",
)
logger = logging.getLogger("aftertrace")

VERSION = "1.0.0"

API_DESCRIPTION = """
**AFTERTRACE** — the Internet never forgets, your app should.

Offline-first memory capture with semantic search, a connection engine and an
encrypted private vault. All endpoints require a bearer access token except
registration, login and refresh.
"""


@asynccontextmanager
async def lifespan(_app: FastAPI):
    if settings.database_url.startswith("sqlite") or not settings.is_production:
        Base.metadata.create_all(bind=engine)
    logger.info(
        "AFTERTRACE API %s starting (env=%s, ai=%s)",
        VERSION, settings.env, ai_engine.status()["provider"],
    )
    yield


def create_app() -> FastAPI:
    app = FastAPI(
        lifespan=lifespan,
        title="AFTERTRACE API",
        version=VERSION,
        description=API_DESCRIPTION,
        docs_url="/docs" if not settings.is_production else None,
        redoc_url=None,
        openapi_url="/openapi.json" if not settings.is_production else None,
    )

    if settings.cors_origins:
        app.add_middleware(
            CORSMiddleware,
            allow_origins=settings.cors_origins,
            allow_credentials=False,
            allow_methods=["GET", "POST", "PATCH", "DELETE", "OPTIONS"],
            allow_headers=["Authorization", "Content-Type"],
            max_age=600,
        )

    @app.middleware("http")
    async def hardening_middleware(request: Request, call_next):
        started = time.perf_counter()
        if request.url.path not in {"/health", "/ready"}:
            client = request.client.host if request.client else "unknown"
            if not limiter.hit(f"global:{client}", settings.global_rate_limit, settings.global_rate_window_seconds):
                return JSONResponse(
                    status_code=status.HTTP_429_TOO_MANY_REQUESTS,
                    content={"detail": "Too many requests. Please slow down."},
                    headers={"Retry-After": str(settings.global_rate_window_seconds)},
                )
        response = await call_next(request)
        response.headers["X-Content-Type-Options"] = "nosniff"
        response.headers["X-Frame-Options"] = "DENY"
        response.headers["Referrer-Policy"] = "no-referrer"
        response.headers["Cache-Control"] = "no-store"
        if settings.is_production:
            response.headers["Strict-Transport-Security"] = "max-age=31536000; includeSubDomains"
        elapsed_ms = (time.perf_counter() - started) * 1000
        # Only method, path and timing are logged — never bodies, tokens or emails.
        logger.info("%s %s %s %.1fms", request.method, request.url.path, response.status_code, elapsed_ms)
        return response

    @app.exception_handler(StarletteHTTPException)
    async def http_exception_handler(_request: Request, exc: StarletteHTTPException):
        return JSONResponse(status_code=exc.status_code, content={"detail": exc.detail}, headers=exc.headers)

    @app.exception_handler(RequestValidationError)
    async def validation_handler(_request: Request, exc: RequestValidationError):
        return JSONResponse(
            status_code=status.HTTP_422_UNPROCESSABLE_ENTITY,
            content={"detail": "Invalid input", "errors": [
                {"field": ".".join(str(p) for p in err.get("loc", [])), "message": err.get("msg", "invalid")}
                for err in exc.errors()[:20]
            ]},
        )

    @app.exception_handler(Exception)
    async def unhandled_handler(_request: Request, exc: Exception):  # pragma: no cover
        logger.exception("Unhandled error: %s", exc.__class__.__name__)
        # Never leak stack traces or driver messages to clients.
        return JSONResponse(status_code=500, content={"detail": "Something went wrong"})

    prefix = settings.api_prefix
    for module in (auth, memories, collections, tags, search, sync, ai, settings_routes, account, uploads):
        app.include_router(module.router, prefix=prefix)

    @app.get("/health", response_model=HealthResponse, tags=["system"])
    def health() -> HealthResponse:
        database = "ok"
        try:
            with engine.connect() as connection:
                connection.execute(text("SELECT 1"))
        except Exception:  # pragma: no cover
            database = "unavailable"
        info = ai_engine.status()
        return HealthResponse(
            status="ok" if database == "ok" else "degraded",
            version=VERSION,
            database=database,
            ai_provider=info["provider"],
        )

    @app.get("/ready", tags=["system"])
    def ready() -> dict:
        return {"ready": True}

    return app


app = create_app()
