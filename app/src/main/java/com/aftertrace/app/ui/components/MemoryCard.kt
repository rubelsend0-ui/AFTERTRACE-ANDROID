package com.aftertrace.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.aftertrace.app.core.util.TimeUtils
import com.aftertrace.app.domain.model.ContentType
import com.aftertrace.app.domain.model.Memory
import com.aftertrace.app.ui.theme.LocalAftertraceColors

/**
 * The primary object of the app. Layout is deliberately asymmetric: an optional
 * preview strip on the left, text on the right, metadata as a mono line at the
 * bottom. No drop shadows, no stacked rounded rectangles.
 */
@Composable
fun MemoryCard(
    memory: Memory,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onToggleFavourite: (() -> Unit)? = null,
    compact: Boolean = false,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 4.dp),
    ) {
        PreviewThumb(memory)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (memory.isPrivate) {
                    Icon(
                        Icons.Outlined.Lock,
                        contentDescription = "Private memory",
                        tint = LocalAftertraceColors.current.accentAmber,
                        modifier = Modifier.size(12.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                }
                Text(
                    text = memory.displayTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = if (compact) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (onToggleFavourite != null) {
                    IconButton(onClick = onToggleFavourite, modifier = Modifier.size(28.dp)) {
                        Icon(
                            imageVector = if (memory.isFavorite) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                            contentDescription = if (memory.isFavorite) "Remove bookmark" else "Bookmark",
                            tint = if (memory.isFavorite) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                LocalAftertraceColors.current.muted
                            },
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
            val subtitle = memory.displaySubtitle
            if (subtitle.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalAftertraceColors.current.muted,
                    maxLines = if (compact) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MetaPill(iconFor(memory.contentType), labelFor(memory))
                Text(
                    text = TimeUtils.relative(memory.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalAftertraceColors.current.muted,
                )
                if (memory.tags.isNotEmpty()) {
                    Text(
                        text = "#" + memory.tags.first(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewThumb(memory: Memory) {
    val size = 56.dp
    val hasImage = !memory.previewImageUrl.isNullOrBlank() && !memory.isPrivate
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (hasImage) {
            AsyncImage(
                model = memory.previewImageUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size),
            )
        } else {
            Icon(
                imageVector = iconFor(memory.contentType),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

fun iconFor(type: ContentType): ImageVector = when (type) {
    ContentType.LINK -> Icons.Outlined.Link
    ContentType.VIDEO -> Icons.Outlined.SmartDisplay
    ContentType.SOCIAL -> Icons.Outlined.Language
    ContentType.IMAGE, ContentType.SCREENSHOT -> Icons.Outlined.Image
    ContentType.PDF -> Icons.Outlined.PictureAsPdf
    ContentType.DOCUMENT -> Icons.Outlined.Description
    ContentType.NOTE -> Icons.Outlined.StickyNote2
}

private fun labelFor(memory: Memory): String = when {
    memory.isPrivate -> "Vault"
    memory.domain != null -> memory.domain!!
    else -> memory.contentType.label
}
