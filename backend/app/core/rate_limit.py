"""Fixed-window rate limiting with an optional Redis backend.

The limiter is intentionally dependency-light: if ``REDIS_URL`` is configured the
counter is shared across workers, otherwise it degrades to an in-process counter
which is correct for a single worker and best-effort for several.
"""
from __future__ import annotations

import time
from collections import defaultdict, deque
from threading import Lock

from app.core.config import settings

try:  # pragma: no cover - exercised only when redis is installed & reachable
    import redis  # type: ignore
except Exception:  # pragma: no cover
    redis = None


class RateLimiter:
    def __init__(self) -> None:
        self._hits: dict[str, deque[float]] = defaultdict(deque)
        self._lock = Lock()
        self._client = None
        if settings.redis_url and redis is not None:
            try:
                self._client = redis.Redis.from_url(
                    settings.redis_url, decode_responses=True, socket_timeout=1.0
                )
                self._client.ping()
            except Exception:  # pragma: no cover
                self._client = None

    def hit(self, key: str, limit: int, window_seconds: int) -> bool:
        """Record one attempt. Returns False when the limit is exceeded."""
        if self._client is not None:  # pragma: no cover
            try:
                bucket = f"rl:{key}:{int(time.time()) // window_seconds}"
                pipe = self._client.pipeline()
                pipe.incr(bucket)
                pipe.expire(bucket, window_seconds)
                count = pipe.execute()[0]
                return int(count) <= limit
            except Exception:
                pass  # fall through to the in-process limiter

        now = time.monotonic()
        with self._lock:
            bucket_q = self._hits[key]
            cutoff = now - window_seconds
            while bucket_q and bucket_q[0] < cutoff:
                bucket_q.popleft()
            if len(bucket_q) >= limit:
                return False
            bucket_q.append(now)
            return True

    def reset(self, key: str | None = None) -> None:
        with self._lock:
            if key is None:
                self._hits.clear()
            else:
                self._hits.pop(key, None)


limiter = RateLimiter()
