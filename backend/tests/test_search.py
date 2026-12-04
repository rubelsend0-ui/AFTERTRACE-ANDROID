"""Search: keyword ranking, filters, semantic mode, suggestions, history."""
from __future__ import annotations

from tests.conftest import API, make_memory


def _seed(client, headers):
    make_memory(client, headers, title="AI business models", description="How AI startups price", url="https://ai.example.com/business", content_text="AI business models and pricing strategy for startups", category="Business")
    make_memory(client, headers, title="Kotlin coroutine internals", description="Deep dive", url="https://dev.example.com/kotlin", content_text="Kotlin coroutines suspend functions dispatchers", category="Engineering")
    make_memory(client, headers, title="Typography basics", description="Type scales", url="https://design.example.com/type", content_text="Typography rhythm and scale", category="Design")


def test_keyword_search_ranks_title_matches_first(client, account):
    _seed(client, account["headers"])
    body = client.post(f"{API}/search", json={"query": "kotlin coroutines"}, headers=account["headers"]).json()
    assert body["total"] >= 1
    assert body["items"][0]["memory"]["title"] == "Kotlin coroutine internals"
    assert body["items"][0]["score"] > 0


def test_empty_query_returns_recent_filtered_items(client, account):
    _seed(client, account["headers"])
    body = client.post(f"{API}/search", json={"query": ""}, headers=account["headers"]).json()
    assert body["total"] == 3


def test_filters_category_domain_and_type(client, account):
    _seed(client, account["headers"])
    design = client.post(f"{API}/search", json={"category": "Design"}, headers=account["headers"]).json()
    assert design["total"] == 1
    domain = client.post(f"{API}/search", json={"domain": "dev.example.com"}, headers=account["headers"]).json()
    assert domain["total"] == 1
    typed = client.post(f"{API}/search", json={"content_type": "link"}, headers=account["headers"]).json()
    assert typed["total"] == 3


def test_tag_filter(client, account):
    make_memory(client, account["headers"], title="Tagged", url="https://t.example.com/1", tags=["android", "kotlin"])
    make_memory(client, account["headers"], title="Untagged", url="https://t.example.com/2")
    body = client.post(f"{API}/search", json={"tags": ["kotlin"]}, headers=account["headers"]).json()
    assert body["total"] == 1
    assert body["items"][0]["memory"]["title"] == "Tagged"


def test_semantic_search_finds_related_concepts(client, account):
    _seed(client, account["headers"])
    body = client.post(
        f"{API}/search",
        json={"query": "artificial intelligence startup pricing", "mode": "semantic"},
        headers=account["headers"],
    ).json()
    assert body["mode"] == "semantic"
    assert body["total"] >= 1
    assert body["items"][0]["memory"]["title"] == "AI business models"


def test_recent_searches_and_suggestions(client, account):
    _seed(client, account["headers"])
    client.post(f"{API}/search", json={"query": "typography"}, headers=account["headers"])
    recent = client.get(f"{API}/search/recent", headers=account["headers"]).json()
    assert recent[0] == "typography"

    suggestions = client.get(f"{API}/search/suggestions", headers=account["headers"], params={"q": "typo"}).json()
    assert any("Typography" in item for item in suggestions)

    assert client.delete(f"{API}/search/recent", headers=account["headers"]).status_code == 204
    assert client.get(f"{API}/search/recent", headers=account["headers"]).json() == []


def test_facets(client, account):
    _seed(client, account["headers"])
    facets = client.get(f"{API}/search/facets", headers=account["headers"]).json()
    assert facets["categories"]["Design"] == 1
    assert "ai.example.com" in facets["domains"]
