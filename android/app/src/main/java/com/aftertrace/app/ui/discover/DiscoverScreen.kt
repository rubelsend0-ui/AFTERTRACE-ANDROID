package com.aftertrace.app.ui.discover

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aftertrace.app.ui.components.EmptyState
import com.aftertrace.app.ui.components.GlassSurface
import com.aftertrace.app.ui.components.MemoryCard
import com.aftertrace.app.ui.components.SectionHeader
import com.aftertrace.app.ui.theme.LocalAftertraceColors

/**
 * Discover is the "what should I revisit" surface: how the library is shaped,
 * which categories are growing, and the saves worth another look.
 */
@Composable
fun DiscoverScreen(
    onOpenMemory: (String) -> Unit,
    viewModel: DiscoverViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val muted = LocalAftertraceColors.current.muted

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 120.dp),
    ) {
        item {
            Text("Discover", style = MaterialTheme.typography.displayMedium, color = MaterialTheme.colorScheme.onBackground)
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (state.remoteAi) {
                    "Connected to ${state.provider}"
                } else {
                    "On-device intelligence · ${state.provider}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = muted,
            )
        }

        item {
            Spacer(Modifier.height(20.dp))
            GlassSurface(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.size(14.dp))
                    Column {
                        Text(
                            text = "${state.categories.size} categories, ${state.domains.size} sources",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = "Categorised automatically as you save.",
                            style = MaterialTheme.typography.bodySmall,
                            color = muted,
                        )
                    }
                }
            }
        }

        if (state.categories.isNotEmpty()) {
            item {
                Spacer(Modifier.height(26.dp))
                SectionHeader(title = "Categories")
            }
            items(state.categories) { (category, count) ->
                BarRow(label = category, count = count, max = state.categories.maxOfOrNull { it.second } ?: 1)
            }
        }

        if (state.gems.isNotEmpty()) {
            item {
                Spacer(Modifier.height(26.dp))
                SectionHeader(title = "Worth another look")
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Older saves with real substance.",
                    style = MaterialTheme.typography.bodySmall,
                    color = muted,
                )
            }
            items(state.gems, key = { it.id }) { memory ->
                MemoryCard(memory = memory, onClick = { onOpenMemory(memory.id) }, compact = true)
            }
        }

        if (state.domains.isNotEmpty()) {
            item {
                Spacer(Modifier.height(26.dp))
                SectionHeader(title = "Where it comes from")
            }
            items(state.domains.take(8)) { (domain, count) ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = domain,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(text = "$count", style = MaterialTheme.typography.labelMedium, color = muted)
                }
            }
        }

        if (state.categories.isEmpty() && state.gems.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Outlined.AutoAwesome,
                    title = "Nothing to discover yet",
                    body = "Save a few things and this page fills itself in: categories, sources, and the memories you have not opened in a while.",
                )
            }
        }
    }
}

@Composable
private fun BarRow(label: String, count: Int, max: Int) {
    val fraction = if (max <= 0) 0f else (count.toFloat() / max).coerceIn(0.05f, 1f)
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground)
            Text("$count", style = MaterialTheme.typography.labelMedium, color = LocalAftertraceColors.current.muted)
        }
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)),
            )
        }
    }
}
