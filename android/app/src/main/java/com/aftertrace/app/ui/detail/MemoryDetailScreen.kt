package com.aftertrace.app.ui.detail

import android.content.Intent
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
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aftertrace.app.core.util.TimeUtils
import com.aftertrace.app.ui.components.ErrorBanner
import com.aftertrace.app.ui.components.GlassSurface
import com.aftertrace.app.ui.components.MemoryCard
import com.aftertrace.app.ui.components.SectionHeader
import com.aftertrace.app.ui.components.TagChip
import com.aftertrace.app.ui.theme.LocalAftertraceColors

@Composable
fun MemoryDetailScreen(
    memoryId: String,
    onBack: () -> Unit,
    viewModel: MemoryDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val muted = LocalAftertraceColors.current.muted
    val memory = state.memory

    LaunchedEffect(memoryId) { viewModel.load(memoryId) }
    LaunchedEffect(state.deleted) { if (state.deleted) onBack() }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("memory_detail"),
        contentPadding = PaddingValues(bottom = 40.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onBackground)
                }
                Row {
                    IconButton(onClick = viewModel::toggleFavourite) {
                        Icon(
                            imageVector = if (memory?.isFavorite == true) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                            contentDescription = "Bookmark",
                            tint = if (memory?.isFavorite == true) MaterialTheme.colorScheme.primary else muted,
                        )
                    }
                    IconButton(onClick = viewModel::delete) {
                        Icon(Icons.Outlined.Delete, contentDescription = "Delete", tint = muted)
                    }
                }
            }
        }

        if (state.loading) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(60.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, strokeWidth = 2.dp)
                }
            }
        }

        state.error?.let { message ->
            item {
                Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                    ErrorBanner(message = message)
                }
            }
        }

        if (memory != null) {
            item {
                Column(modifier = Modifier.padding(horizontal = 22.dp)) {
                    Text(
                        text = memory.displayTitle,
                        style = MaterialTheme.typography.displayMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = memory.domain ?: memory.contentType.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = TimeUtils.full(memory.createdAt),
                            style = MaterialTheme.typography.labelMedium,
                            color = muted,
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (memory.url != null) {
                            TextButton(onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, memory.url.toUri()))
                                }
                            }) {
                                Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Open")
                            }
                        }
                        TextButton(onClick = {
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, memory.url ?: memory.displayTitle)
                            }
                            context.startActivity(Intent.createChooser(share, "Share memory"))
                        }) {
                            Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Share")
                        }
                        TextButton(onClick = viewModel::summarise) {
                            Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Summarise")
                        }
                        if (memory.url != null) {
                            TextButton(onClick = viewModel::refreshMetadata) {
                                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }
            }

            if (memory.summary.isNotBlank()) {
                item {
                    Spacer(Modifier.height(10.dp))
                    GlassSurface(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                        borderColor = LocalAftertraceColors.current.accentMint.copy(alpha = 0.5f),
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Text(
                                text = "SUMMARY",
                                style = MaterialTheme.typography.labelLarge,
                                color = LocalAftertraceColors.current.accentMint,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = memory.summary,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                    }
                }
            }

            if (memory.contentText.isNotBlank()) {
                item {
                    Spacer(Modifier.height(20.dp))
                    Column(modifier = Modifier.padding(horizontal = 22.dp)) {
                        SectionHeader(title = "Notes")
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = memory.contentText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (memory.tags.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(20.dp))
                    Column(modifier = Modifier.padding(horizontal = 22.dp)) {
                        SectionHeader(title = "Tags")
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            memory.tags.take(6).forEach { tag -> TagChip(text = "#$tag") }
                        }
                    }
                }
            }

            item {
                Spacer(Modifier.height(20.dp))
                Column(modifier = Modifier.padding(horizontal = 22.dp)) {
                    SectionHeader(title = "Category")
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = memory.category,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }

            if (state.connections.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(26.dp))
                    Column(modifier = Modifier.padding(horizontal = 22.dp)) {
                        SectionHeader(title = "Connected memories")
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Found by comparing meaning, on this device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = muted,
                        )
                    }
                }
                items(state.connections, key = { it.memory.id }) { connection ->
                    Column(modifier = Modifier.padding(horizontal = 18.dp)) {
                        MemoryCard(memory = connection.memory, onClick = { viewModel.load(connection.memory.id) }, compact = true)
                        if (connection.sharedTerms.isNotEmpty()) {
                            Text(
                                text = "shared: " + connection.sharedTerms.joinToString(", "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(start = 74.dp, bottom = 6.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
