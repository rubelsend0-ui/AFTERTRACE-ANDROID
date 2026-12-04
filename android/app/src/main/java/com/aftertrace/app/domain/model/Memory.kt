package com.aftertrace.app.domain.model

import com.aftertrace.app.core.util.UrlUtils

/** What kind of thing was saved. Drives the icon, the preview and the extractor. */
enum class ContentType(val apiValue: String, val label: String) {
    LINK("link", "Link"),
    VIDEO("video", "Video"),
    SOCIAL("social", "Social"),
    IMAGE("image", "Image"),
    PDF("pdf", "PDF"),
    DOCUMENT("document", "Document"),
    NOTE("note", "Note"),
    SCREENSHOT("screenshot", "Screenshot");

    companion object {
        fun fromApi(value: String?): ContentType =
            entries.firstOrNull { it.apiValue == value } ?: LINK

        fun infer(url: String?, hasAttachment: Boolean, isImage: Boolean): ContentType = when {
            isImage -> IMAGE
            hasAttachment -> DOCUMENT
            UrlUtils.isVideo(url) -> VIDEO
            UrlUtils.isSocial(url) -> SOCIAL
            UrlUtils.isPdf(url) -> PDF
            url != null -> LINK
            else -> NOTE
        }
    }
}

/**
 * The domain representation of a saved memory. UI and use cases only ever see
 * this type; Room entities and network DTOs stay in the data layer.
 */
data class Memory(
    val id: String,
    val clientId: String,
    val serverId: String? = null,
    val title: String,
    val description: String = "",
    val url: String? = null,
    val domain: String? = null,
    val contentType: ContentType = ContentType.LINK,
    val previewImageUrl: String? = null,
    val contentText: String = "",
    val category: String = "Uncategorised",
    val summary: String = "",
    val tags: List<String> = emptyList(),
    val collectionId: String? = null,
    val isPrivate: Boolean = false,
    val isFavorite: Boolean = false,
    val isDeleted: Boolean = false,
    val localUri: String? = null,
    val version: Int = 1,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncedAt: Long? = null,
) {
    /** Text the AI layer is allowed to read. */
    val analysableText: String
        get() = listOf(title, description, contentText).filter { it.isNotBlank() }.joinToString("\n\n")

    val displayTitle: String
        get() = title.ifBlank { domain ?: contentText.take(60).ifBlank { "Untitled memory" } }

    val displaySubtitle: String
        get() = summary.ifBlank { description }.ifBlank { contentText }
}

/** A memory before it is persisted. */
data class MemoryDraft(
    val url: String? = null,
    val title: String = "",
    val description: String = "",
    val contentText: String = "",
    val contentType: ContentType = ContentType.LINK,
    val tags: List<String> = emptyList(),
    val collectionId: String? = null,
    val isPrivate: Boolean = false,
    val localUri: String? = null,
    val previewImageUrl: String? = null,
    val category: String = "Uncategorised",
)

data class Collection(
    val id: String,
    val name: String,
    val description: String = "",
    val color: String = "#7C6BFF",
    val icon: String = "folder",
    val isPrivate: Boolean = false,
    val memoryCount: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
)

data class Tag(val name: String, val count: Int = 0)

/** Result of an AI analysis pass over one memory. */
data class MemoryInsight(
    val summary: String,
    val category: String,
    val tags: List<String>,
    val confidence: Float = 0f,
    val provider: String,
)

data class Connection(val memory: Memory, val score: Float, val sharedTerms: List<String> = emptyList())

data class SearchQuery(
    val text: String = "",
    val tags: List<String> = emptyList(),
    val category: String? = null,
    val domain: String? = null,
    val contentType: ContentType? = null,
    val from: Long? = null,
    val to: Long? = null,
    val semantic: Boolean = false,
)

data class SearchHit(val memory: Memory, val score: Float, val reason: String = "")
