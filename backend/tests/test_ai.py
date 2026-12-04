"""AI features work with the local engine (no key required) and never 500."""
from __future__ import annotations

from tests.conftest import API, make_memory


def test_status_reports_local_provider(client, account):
    status = client.get(f"{API}/ai/status", headers=account["headers"]).json()
    assert status["remote"] is False
    assert status["provider"] == "local-heuristic"


def test_summarize_text_and_persist_on_memory(client, account):
    memory = make_memory(
        client,
        account["headers"],
        title="Coroutines",
        url="https://ai.example.com/coroutines",
        content_text=(
            "Kotlin coroutines make asynchronous code readable. Structured concurrency prevents "
            "leaked jobs. Coroutines are cheap and cancellable. Teams adopt coroutines widely."
        ),
    )
    response = client.post(
        f"{API}/ai/summarize", json={"memory_id": memory["id"], "max_words": 25}, headers=account["headers"]
    )
    assert response.status_code == 200
    body = response.json()
    assert body["summary"] and body["provider"] == "local-heuristic"
    stored = client.get(f"{API}/memories/{memory['id']}", headers=account["headers"]).json()
    assert stored["summary"] == body["summary"]


def test_summarize_requires_content(client, account):
    assert client.post(f"{API}/ai/summarize", json={"text": "  "}, headers=account["headers"]).status_code == 400


def test_categorize_picks_relevant_category(client, account):
    response = client.post(
        f"{API}/ai/categorize",
        json={"title": "RAG pipeline", "text": "We use an LLM, embeddings and vector retrieval."},
        headers=account["headers"],
    ).json()
    assert response["category"] == "Artificial Intelligence"
    assert response["confidence"] > 0.2
    assert response["tags"]


def test_connections_and_gems(client, account):
    anchor = make_memory(
        client, account["headers"], title="Kotlin coroutines", url="https://c.example.com/1",
        content_text="Kotlin coroutines and structured concurrency"
    )
    make_memory(
        client, account["headers"], title="Kotlin flows", url="https://c.example.com/2",
        content_text="Kotlin coroutines power flows and channels"
    )
    make_memory(client, account["headers"], title="Gardening", url="https://c.example.com/3", content_text="Soil and compost")

    related = client.get(f"{API}/ai/connections/{anchor['id']}", headers=account["headers"]).json()
    assert related["items"]
    assert related["items"][0]["memory"]["title"] == "Kotlin flows"
    assert related["items"][0]["shared_terms"]

    gems = client.get(
        f"{API}/ai/forgotten-gems", headers=account["headers"], params={"older_than_days": 0}
    ).json()
    assert isinstance(gems["items"], list)


def test_semantic_endpoint_matches_keyword_engine(client, account):
    make_memory(client, account["headers"], title="Vector databases", url="https://v.example.com/1", content_text="Vector similarity search with embeddings")
    body = client.post(
        f"{API}/ai/search", json={"query": "embedding similarity search"}, headers=account["headers"]
    ).json()
    assert body["mode"] == "semantic"
    assert body["total"] >= 1
