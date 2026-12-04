package com.aftertrace.app.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aftertrace.app.domain.model.ContentType
import com.aftertrace.app.ui.components.EmptyState
import com.aftertrace.app.ui.components.ErrorBanner
import com.aftertrace.app.ui.components.MemoryCard
import com.aftertrace.app.ui.components.SearchField
import com.aftertrace.app.ui.components.SectionHeader
import com.aftertrace.app.ui.components.TagChip
import com.aftertrace.app.ui.theme.LocalAftertraceColors

@Composable
fun SearchScreen(
    onOpenMemory: (String) -> Unit,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val muted = LocalAftertraceColors.current.muted

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(24.dp))
        Text("Search", style = MaterialTheme.typography.displayMedium, color = MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.height(14.dp))
        SearchField(
            query = state.query,
            onQueryChange = viewModel::onQueryChange,
            onSearch = viewModel::submit,
            semantic = state.semantic,
            onToggleSemantic = viewModel::toggleSemantic,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (state.semantic) {
                "Semantic: matching meaning, on this device"
            } else {
                "Keyword: matching words, tags and domains"
            },
            style = MaterialTheme.typography.labelSmall,
            color = muted,
        )

        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ContentType.entries.take(5).forEach { type ->
                TagChip(
                    text = type.label,
                    selected = state.contentType == type,
                    onClick = { viewModel.setContentType(if (state.contentType == type) null else type) },
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        if (state.error != null) {
            ErrorBanner(message = state.error!!, onRetry = viewModel::submit)
        }

        when {
            state.searching -> {
                Box(modifier = Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, strokeWidth = 2.dp)
                }
            }

            state.hits.isNotEmpty() -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 120.dp, top = 8.dp),
                ) {
                    item {
                        Text(
                            text = "${state.hits.size} result${if (state.hits.size == 1) "" else "s"}",
                            style = MaterialTheme.typography.labelMedium,
                            color = muted,
                        )
                        Spacer(Modifier.height(4.dp))
                    }
                    items(state.hits, key = { it.memory.id }) { hit ->
                        Column {
                            MemoryCard(
                                memory = hit.memory,
                                onClick = { onOpenMemory(hit.memory.id) },
                                compact = true,
                            )
                            Text(
                                text = "${hit.reason} · score ${"%.2f".format(hit.score)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.75f),
                                modifier = Modifier.padding(start = 74.dp, bottom = 4.dp),
                            )
                        }
                    }
                }
            }

            state.hasSearched -> {
                EmptyState(
                    icon = Icons.Outlined.Search,
                    title = "No matches",
                    body = "Nothing matched that. Try fewer words, or switch on semantic search to match meaning instead of exact text.",
                )
            }

            else -> {
                LazyColumn(contentPadding = PaddingValues(bottom = 120.dp)) {
                    if (state.recent.isNotEmpty()) {
                        item {
                            Spacer(Modifier.height(16.dp))
                            SectionHeader(
                                title = "Recent searches",
                                action = "Clear",
                                onAction = viewModel::clearHistory,
                            )
                        }
                        items(state.recent) { query ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        viewModel.onQueryChange(query)
                                        viewModel.submit()
                                    }
                                    .padding(vertical = 12.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Outlined.History,
                                    contentDescription = null,
                                    tint = muted,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.size(12.dp))
                                Text(query, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground)
                            }
                        }
                    }

                    if (state.suggestions.isNotEmpty()) {
                        item {
                            Spacer(Modifier.height(16.dp))
                            SectionHeader(title = "Suggestions")
                        }
                        items(state.suggestions) { suggestion ->
                            Text(
                                text = suggestion,
                                style = MaterialTheme.typography.bodyMedium,
                                color = muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.onQueryChange(suggestion)
                                        viewModel.submit()
                                    }
                                    .padding(vertical = 12.dp, horizontal = 4.dp),
                            )
                        }
                    }

                    if (state.recent.isEmpty() && state.suggestions.isEmpty()) {
                        item {
                            EmptyState(
                                icon = Icons.Outlined.Search,
                                title = "Search everything you saved",
                                body = "Try “the AI business article from last month”. Keyword search works offline; semantic search matches meaning.",
                            )
                        }
                    }
                }
            }
        }
    }
}
