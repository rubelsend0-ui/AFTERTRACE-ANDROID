"""AI layer: a provider abstraction with a remote (OpenAI-compatible) backend and
a fully local fallback so that every AI feature keeps working offline, without a
key, or when the provider is rate limited.

Nothing here is a stub: the local engine implements extractive summarisation,
keyword extraction, rule+keyword categorisation and hashed bag-of-words cosine
similarity, which is what powers semantic search and the connection engine when
no remote model is configured.
"""
from __future__ import annotations

import asyncio
import json
import math
import re
from dataclasses import dataclass
from typing import Iterable, Protocol, Sequence

import httpx

from app.core.config import settings

STOPWORDS = {
    "the", "a", "an", "and", "or", "but", "if", "then", "than", "that", "this", "these",
    "those", "of", "to", "in", "on", "for", "with", "as", "at", "by", "from", "is", "are",
    "was", "were", "be", "been", "being", "it", "its", "i", "you", "we", "they", "he", "she",
    "his", "her", "their", "our", "my", "me", "not", "no", "do", "does", "did", "have", "has",
    "had", "will", "would", "can", "could", "should", "about", "into", "over", "after", "before",
    "so", "such", "very", "just", "also", "how", "what", "which", "who", "when", "where", "why",
}

CATEGORY_RULES: dict[str, tuple[str, ...]] = {
    "Artificial Intelligence": (
        "ai", "llm", "gpt", "neural", "machine learning", "transformer", "embedding",
        "prompt", "inference", "diffusion", "agent", "rag", "model",
    ),
    "Engineering": (
        "api", "kotlin", "python", "database", "kubernetes", "docker", "architecture",
        "backend", "frontend", "compiler", "latency", "cache", "distributed", "sql",
    ),
    "Design": (
        "design", "typography", "figma", "ux", "ui", "layout", "colour", "color",
        "prototype", "animation", "brand", "grid",
    ),
    "Business": (
        "revenue", "startup", "market", "funding", "growth", "pricing", "customer",
        "strategy", "profit", "investor", "saas", "churn",
    ),
    "Science": (
        "research", "study", "physics", "biology", "climate", "quantum", "experiment",
        "paper", "hypothesis", "space", "isro", "nasa",
    ),
    "Health": (
        "health", "fitness", "sleep", "nutrition", "workout", "mental", "medical",
        "doctor", "diet", "exercise",
    ),
    "Finance": (
        "stock", "invest", "mutual fund", "tax", "budget", "savings", "portfolio",
        "nifty", "sensex", "crypto", "interest rate",
    ),
    "Learning": (
        "tutorial", "course", "guide", "learn", "lesson", "explained", "documentation",
        "cheatsheet", "roadmap", "notes",
    ),
    "Entertainment": (
        "movie", "film", "series", "music", "album", "trailer", "game", "podcast",
        "book", "review",
    ),
}

VECTOR_DIM = 256


class AIProviderError(RuntimeError):
    """Raised by a provider; the engine then falls back to the local engine."""


@dataclass(slots=True)
class Summary:
    summary: str
    keywords: list[str]
    provider: str


@dataclass(slots=True)
class Categorisation:
    category: str
    confidence: float
    tags: list[str]
    provider: str


class AIProvider(Protocol):
    name: str

    async def summarize(self, text: str, max_words: int) -> Summary: ...
    async def categorize(self, title: str, text: str) -> Categorisation: ...
    async def embed(self, text: str) -> list[float]: ...


# --------------------------------------------------------------------------
# Shared text utilities
# --------------------------------------------------------------------------
_WORD_RE = re.compile(r"[a-zA-Z][a-zA-Z0-9'\-]{1,}")
_SENTENCE_RE = re.compile(r"(?<=[.!?])\s+")


def tokenize(text: str) -> list[str]:
    return [w.lower() for w in _WORD_RE.findall(text or "")]


SYNONYMS = {
    "artificial": "ai",
    "intelligence": "ai",
    "ml": "ai",
    "llm": "ai",
    "gpt": "ai",
    "a.i": "ai",
    "startups": "startup",
    "companies": "company",
    "websites": "website",
    "articles": "article",
    "papers": "paper",
    "videos": "video",
    "documents": "document",
    "javascript": "js",
}


def stem(term: str) -> str:
    """Deliberately small Porter-ish stemmer: enough to match plurals and
    gerunds, which is where naive bag-of-words retrieval usually fails."""
    if len(term) <= 4:
        return term
    for suffix, replacement in (("ies", "y"), ("sses", "ss"), ("ing", ""), ("edly", ""), ("ed", ""), ("es", ""), ("s", "")):
        if term.endswith(suffix) and len(term) - len(suffix) >= 3:
            return term[: -len(suffix)] + replacement
    return term


def content_terms(text: str) -> list[str]:
    folded = re.sub(r"\bartificial intelligence\b", "ai", (text or "").lower())
    folded = re.sub(r"\bmachine learning\b", "ai", folded)
    terms: list[str] = []
    for word in tokenize(folded):
        if word in STOPWORDS or len(word) <= 2:
            continue
        term = SYNONYMS.get(word, word)
        terms.append(stem(term))
    return terms


def split_sentences(text: str) -> list[str]:
    normalised = re.sub(r"\s+", " ", (text or "").strip())
    if not normalised:
        return []
    return [s.strip() for s in _SENTENCE_RE.split(normalised) if s.strip()]


def hashed_vector(text: str, dim: int = VECTOR_DIM) -> list[float]:
    """Deterministic hashed bag-of-words vector (no network, no model download)."""
    vector = [0.0] * dim
    for term in content_terms(text):
        index = hash_term(term) % dim
        vector[index] += 1.0
        # bigram-ish signal: pair with the following term handled by the caller
    norm = math.sqrt(sum(v * v for v in vector))
    if norm == 0:
        return vector
    return [v / norm for v in vector]


def hash_term(term: str) -> int:
    # FNV-1a: stable across processes (unlike hash()).
    h = 2166136261
    for ch in term.encode("utf-8"):
        h ^= ch
        h = (h * 16777619) & 0xFFFFFFFF
    return h


def cosine(a: Sequence[float], b: Sequence[float]) -> float:
    if not a or not b or len(a) != len(b):
        return 0.0
    dot = sum(x * y for x, y in zip(a, b))
    na = math.sqrt(sum(x * x for x in a))
    nb = math.sqrt(sum(y * y for y in b))
    if na == 0 or nb == 0:
        return 0.0
    return max(0.0, min(1.0, dot / (na * nb)))


# --------------------------------------------------------------------------
# Local provider (always available)
# --------------------------------------------------------------------------
class LocalProvider:
    name = "local-heuristic"

    async def summarize(self, text: str, max_words: int = 90) -> Summary:
        sentences = split_sentences(text)
        if not sentences:
            return Summary(summary="", keywords=[], provider=self.name)

        frequencies: dict[str, int] = {}
        for term in content_terms(text):
            frequencies[term] = frequencies.get(term, 0) + 1
        if not frequencies:
            return Summary(summary=" ".join(sentences)[:600], keywords=[], provider=self.name)

        peak = max(frequencies.values())
        scored: list[tuple[float, int, str]] = []
        for index, sentence in enumerate(sentences[:120]):
            terms = content_terms(sentence)
            if not terms:
                continue
            density = sum(frequencies.get(t, 0) for t in terms) / (len(terms) * peak)
            position_bonus = 1.0 if index == 0 else (0.25 if index < 3 else 0.0)
            length_penalty = 0.7 if len(terms) < 4 else 1.0
            scored.append((density * length_penalty + position_bonus, index, sentence))

        scored.sort(key=lambda item: item[0], reverse=True)
        chosen: list[tuple[int, str]] = []
        word_budget = max_words
        for _score, index, sentence in scored:
            words = sentence.split()
            if len(words) > word_budget and chosen:
                continue
            chosen.append((index, sentence))
            word_budget -= len(words)
            if word_budget <= 8:
                break
        chosen.sort(key=lambda item: item[0])
        summary = " ".join(sentence for _i, sentence in chosen).strip()
        if len(summary.split()) > max_words:
            summary = " ".join(summary.split()[:max_words]).rstrip(",;:") + "\u2026"

        keywords = [term for term, _count in sorted(frequencies.items(), key=lambda kv: -kv[1])[:8]]
        return Summary(summary=summary, keywords=keywords, provider=self.name)

    async def categorize(self, title: str, text: str) -> Categorisation:
        haystack = f"{title} {title} {text[:4000]}".lower()
        best_category, best_hits = "Uncategorised", 0
        for category, needles in CATEGORY_RULES.items():
            hits = sum(haystack.count(needle) for needle in needles)
            if hits > best_hits:
                best_category, best_hits = category, hits
        total_terms = max(1, len(content_terms(haystack)))
        confidence = min(0.98, 0.35 + best_hits / (total_terms * 0.9 + 1)) if best_hits else 0.15
        frequencies: dict[str, int] = {}
        for term in content_terms(haystack):
            frequencies[term] = frequencies.get(term, 0) + 1
        tags = [t for t, _ in sorted(frequencies.items(), key=lambda kv: -kv[1])[:5]]
        return Categorisation(
            category=best_category,
            confidence=round(confidence, 2),
            tags=tags,
            provider=self.name,
        )

    async def embed(self, text: str) -> list[float]:
        return hashed_vector(text)


# --------------------------------------------------------------------------
# Remote provider (OpenAI-compatible chat + embeddings)
# --------------------------------------------------------------------------
class RemoteProvider:
    name = "remote-openai-compatible"

    def __init__(self, api_key: str, base_url: str, model: str) -> None:
        self._api_key = api_key
        self._base_url = base_url.rstrip("/")
        self._model = model

    def _headers(self) -> dict[str, str]:
        return {"Authorization": f"Bearer {self._api_key}", "Content-Type": "application/json"}

    async def _chat(self, system: str, user: str, *, retries: int = 2) -> str:
        payload = {
            "model": self._model,
            "temperature": 0.2,
            "messages": [
                {"role": "system", "content": system},
                {"role": "user", "content": user[:12000]},
            ],
        }
        delay = 0.5
        async with httpx.AsyncClient(timeout=settings.ai_timeout_seconds) as client:
            for attempt in range(retries + 1):
                try:
                    response = await client.post(
                        f"{self._base_url}/chat/completions", json=payload, headers=self._headers()
                    )
                except httpx.HTTPError as exc:
                    if attempt == retries:
                        raise AIProviderError(f"network error: {exc.__class__.__name__}") from exc
                    await asyncio.sleep(delay)
                    delay *= 2
                    continue
                if response.status_code == 429 or response.status_code >= 500:
                    if attempt == retries:
                        raise AIProviderError(f"provider unavailable ({response.status_code})")
                    retry_after = float(response.headers.get("retry-after", delay))
                    await asyncio.sleep(min(retry_after, 5.0))
                    delay *= 2
                    continue
                if response.status_code >= 400:
                    raise AIProviderError(f"provider rejected request ({response.status_code})")
                data = response.json()
                try:
                    return data["choices"][0]["message"]["content"]
                except (KeyError, IndexError, TypeError) as exc:
                    raise AIProviderError("malformed provider response") from exc
        raise AIProviderError("provider unavailable")

    async def summarize(self, text: str, max_words: int = 90) -> Summary:
        raw = await self._chat(
            "You summarise saved web content. Reply with JSON only: "
            '{"summary": string, "keywords": string[]}. '
            f"Keep the summary under {max_words} words.",
            text,
        )
        parsed = _loads_json(raw)
        summary = str(parsed.get("summary", "")).strip()
        keywords = [str(k) for k in parsed.get("keywords", [])][:10]
        if not summary:
            raise AIProviderError("empty summary")
        return Summary(summary=summary, keywords=keywords, provider=self.name)

    async def categorize(self, title: str, text: str) -> Categorisation:
        taxonomy = ", ".join(list(CATEGORY_RULES) + ["Uncategorised"])
        raw = await self._chat(
            "Classify the saved item. Reply with JSON only: "
            '{"category": string, "confidence": number, "tags": string[]}. '
            f"Choose exactly one category from: {taxonomy}.",
            f"Title: {title}\n\nContent:\n{text}",
        )
        parsed = _loads_json(raw)
        category = str(parsed.get("category", "Uncategorised"))
        if category not in taxonomy.split(", "):
            category = "Uncategorised"
        try:
            confidence = float(parsed.get("confidence", 0.6))
        except (TypeError, ValueError):
            confidence = 0.6
        tags = [str(t).lower() for t in parsed.get("tags", [])][:8]
        return Categorisation(
            category=category,
            confidence=max(0.0, min(1.0, confidence)),
            tags=tags,
            provider=self.name,
        )

    async def embed(self, text: str) -> list[float]:
        raise AIProviderError("embeddings are not configured for this provider")


def _loads_json(raw: str) -> dict:
    cleaned = raw.strip()
    if cleaned.startswith("```"):
        cleaned = re.sub(r"^```[a-zA-Z]*\n?", "", cleaned).rstrip("`").strip()
    try:
        value = json.loads(cleaned)
    except json.JSONDecodeError:
        match = re.search(r"\{.*\}", cleaned, re.S)
        if not match:
            raise AIProviderError("provider did not return JSON")
        try:
            value = json.loads(match.group(0))
        except json.JSONDecodeError as exc:
            raise AIProviderError("provider returned invalid JSON") from exc
    if not isinstance(value, dict):
        raise AIProviderError("provider returned unexpected JSON")
    return value


# --------------------------------------------------------------------------
# Engine
# --------------------------------------------------------------------------
class AIEngine:
    """Chooses a provider per request and always has a working fallback."""

    def __init__(self) -> None:
        self._local = LocalProvider()

    def _remote(self, api_key: str | None, base_url: str | None, model: str | None) -> RemoteProvider | None:
        key = api_key or settings.ai_api_key
        if not key:
            return None
        return RemoteProvider(
            api_key=key,
            base_url=base_url or settings.ai_base_url,
            model=model or settings.ai_model,
        )

    def status(self, api_key: str | None = None, base_url: str | None = None, model: str | None = None) -> dict:
        remote = self._remote(api_key, base_url, model)
        return {
            "provider": remote.name if remote else self._local.name,
            "model": (model or settings.ai_model) if remote else "hashed-bow-v1",
            "remote": remote is not None,
            "base_url": (base_url or settings.ai_base_url) if remote else None,
        }

    async def summarize(
        self, text: str, max_words: int = 90, *, api_key: str | None = None,
        base_url: str | None = None, model: str | None = None,
    ) -> Summary:
        remote = self._remote(api_key, base_url, model)
        if remote is not None:
            try:
                return await remote.summarize(text, max_words)
            except AIProviderError:
                pass
        return await self._local.summarize(text, max_words)

    async def categorize(
        self, title: str, text: str, *, api_key: str | None = None,
        base_url: str | None = None, model: str | None = None,
    ) -> Categorisation:
        remote = self._remote(api_key, base_url, model)
        if remote is not None:
            try:
                return await remote.categorize(title, text)
            except AIProviderError:
                pass
        return await self._local.categorize(title, text)

    async def embed(self, text: str, *, api_key: str | None = None, base_url: str | None = None) -> list[float]:
        remote = self._remote(api_key, base_url, None)
        if remote is not None:
            try:
                return await remote.embed(text)
            except AIProviderError:
                pass
        return await self._local.embed(text)

    async def rank(
        self, query: str, documents: Iterable[str], *, api_key: str | None = None, base_url: str | None = None
    ) -> list[float]:
        query_vector = await self.embed(query, api_key=api_key, base_url=base_url)
        scores: list[float] = []
        for document in documents:
            scores.append(cosine(query_vector, await self.embed(document, api_key=api_key, base_url=base_url)))
        return scores


engine = AIEngine()
