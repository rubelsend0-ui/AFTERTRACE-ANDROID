package com.aftertrace.app.ui.timeline

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aftertrace.app.ui.components.EmptyState
import com.aftertrace.app.ui.components.ErrorBanner
import com.aftertrace.app.ui.components.MemoryCard
import com.aftertrace.app.ui.components.TagChip
import com.aftertrace.app.ui.theme.LocalAftertraceColors
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

/**
 * The timeline draws a vertical rule down the left of each card, so the page
 * reads as a record rather than a list. Buckets are sticky-free on purpose:
 * headers are part of the scroll, which keeps the rhythm honest.
 */
@Composable
fun TimelineScreen(
    onOpenMemory: (String) -> Unit,
    viewModel: TimelineViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val muted = LocalAftertraceColors.current.muted

    LaunchedEffect(listState) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .distinctUntilChanged()
            .filter { index -> index >= listState.layoutInfo.totalItemsCount - 3 }
            .collect { viewModel.loadMore() }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 120.dp),
    ) {
        item {
            Text("Timeline", style = MaterialTheme.typography.displayMedium, color = MaterialTheme.colorScheme.onBackground)
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val filters = listOf(null to "All", 1L to "Today", 7L to "Week", 30L to "Month")
                filters.forEach { (days, label) ->
                    TagChip(
                        text = label,
                        selected = state.filterDays == days,
                        onClick = { viewModel.setFilter(days) },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        state.error?.let { message ->
            item {
                ErrorBanner(message = message, onRetry = { viewModel.reload() })
            }
        }

        if (state.loading) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, strokeWidth = 2.dp)
                }
            }
        }

        if (!state.loading && state.sections.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Outlined.Timeline,
                    title = "Nothing on the timeline yet",
                    body = "Your saves appear here in order, grouped by when you captured them.",
                )
            }
        }

        state.sections.forEach { section ->
            item(key = "header_${section.bucket.name}") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 24.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = section.bucket.label.uppercase(),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.size(10.dp))
                    Box(
                        modifier = Modifier
                            .height(1.dp)
                            .weight(1f)
                            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                    )
                    Spacer(Modifier.size(10.dp))
                    Text(
                        text = "${section.items.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = muted,
                    )
                }
            }
            items(section.items, key = { it.id }) { memory ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .padding(top = 26.dp, end = 12.dp)
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)),
                    )
                    MemoryCard(
                        memory = memory,
                        onClick = { onOpenMemory(memory.id) },
                        modifier = Modifier.weight(1f),
                        compact = true,
                    )
                }
            }
        }

        if (state.loadingMore) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}
