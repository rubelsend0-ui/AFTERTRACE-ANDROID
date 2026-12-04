package com.aftertrace.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aftertrace.app.domain.model.Memory
import com.aftertrace.app.ui.components.EmptyState
import com.aftertrace.app.ui.components.GlassSurface
import com.aftertrace.app.ui.components.MemoryCard
import com.aftertrace.app.ui.components.MetaPill
import com.aftertrace.app.ui.components.SectionHeader
import com.aftertrace.app.ui.components.TagChip
import com.aftertrace.app.ui.theme.LocalAftertraceColors

@Composable
fun HomeScreen(
    onOpenMemory: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onCapture: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val muted = LocalAftertraceColors.current.muted

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("home_screen"),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 20.dp, end = 20.dp, top = 12.dp, bottom = 120.dp,
        ),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "AFTERTRACE",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = greeting(),
                        style = MaterialTheme.typography.displayMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
                IconButton(onClick = onOpenSettings, modifier = Modifier.testTag("open_settings")) {
                    Icon(Icons.Outlined.Settings, contentDescription = "Settings", tint = muted)
                }
            }
        }

        item {
            Spacer(Modifier.height(20.dp))
            GlassSurface(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = "${state.total} ${if (state.total == 1) "memory" else "memories"} kept",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Everything you save stays searchable, even offline.",
                        style = MaterialTheme.typography.bodySmall,
                        color = muted,
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.6f))
                            .clickable(onClick = onOpenSearch)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.Search, contentDescription = null, tint = muted, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Search or ask a question",
                            style = MaterialTheme.typography.bodyMedium,
                            color = muted,
                        )
                    }
                    if (state.pendingSync > 0) {
                        Spacer(Modifier.height(12.dp))
                        MetaPill(
                            icon = Icons.Outlined.CloudOff,
                            text = "${state.pendingSync} waiting to sync",
                            tint = LocalAftertraceColors.current.accentAmber,
                        )
                    }
                }
            }
        }

        if (state.categories.isNotEmpty()) {
            item {
                Spacer(Modifier.height(28.dp))
                SectionHeader(title = "Your shelves")
                Spacer(Modifier.height(12.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.categories) { (category, count) ->
                        TagChip(text = "$category · $count")
                    }
                }
            }
        }

        if (state.gems.isNotEmpty()) {
            item {
                Spacer(Modifier.height(28.dp))
                SectionHeader(title = "Forgotten gems", action = "Rediscover")
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Saved a while ago, never revisited.",
                    style = MaterialTheme.typography.bodySmall,
                    color = muted,
                )
            }
            items(state.gems, key = { it.id }) { memory ->
                MemoryCard(
                    memory = memory,
                    onClick = { onOpenMemory(memory.id) },
                    compact = true,
                )
            }
        }

        item {
            Spacer(Modifier.height(28.dp))
            SectionHeader(title = "Recent")
            Spacer(Modifier.height(4.dp))
        }

        if (state.recent.isEmpty() && !state.loading) {
            item {
                EmptyState(
                    icon = Icons.Outlined.AutoAwesome,
                    title = "Your memory starts here",
                    body = "Save a link, a screenshot or a thought. AFTERTRACE keeps it findable.",
                    actionLabel = "Capture something",
                    onAction = onCapture,
                )
            }
        } else {
            items(state.recent, key = { it.id }) { memory ->
                MemoryRow(memory = memory, onClick = { onOpenMemory(memory.id) })
            }
        }
    }
}

@Composable
private fun MemoryRow(memory: Memory, onClick: () -> Unit) {
    MemoryCard(
        memory = memory,
        onClick = onClick,
        onToggleFavourite = null,
    )
}

private fun greeting(): String {
    val hour = java.time.LocalTime.now().hour
    return when {
        hour < 5 -> "Still awake"
        hour < 12 -> "Good morning"
        hour < 17 -> "Good afternoon"
        hour < 22 -> "Good evening"
        else -> "Good night"
    }
}
