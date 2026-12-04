package com.aftertrace.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Local source of truth. The app is offline-first: every read is served from this
 * table, and the network is only used to reconcile with the server.
 *
 * `clientId` is generated on the device and never changes, which makes pushes
 * idempotent. `serverId` is filled in after the first successful sync.
 */
@Entity(
    tableName = "memories",
    indices = [
        Index("createdAt"),
        Index("updatedAt"),
        Index("domain"),
        Index("category"),
        Index("collectionId"),
        Index(value = ["contentHash"]),
        Index(value = ["isPrivate"]),
    ],
)
data class MemoryEntity(
    @PrimaryKey val id: String,
    val clientId: String,
    val serverId: String? = null,
    val title: String = "",
    val description: String = "",
    val url: String? = null,
    val domain: String? = null,
    val contentType: String = "link",
    val previewImageUrl: String? = null,
    val contentText: String = "",
    val category: String = "Uncategorised",
    val summary: String = "",
    val tags: List<String> = emptyList(),
    val collectionId: String? = null,
    val isPrivate: Boolean = false,
    val isFavorite: Boolean = false,
    val isDeleted: Boolean = false,
    @ColumnInfo(name = "localUri") val localUri: String? = null,
    val contentHash: String = "",
    val version: Int = 1,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val serverUpdatedAt: Long = 0L,
    val syncedAt: Long? = null,
    val pendingSync: Boolean = true,
)

/**
 * Full-text index over the columns a person would search. Room keeps it in sync
 * with `memories` through generated triggers, so search works with no network.
 */
@Fts4(contentEntity = MemoryEntity::class)
@Entity(tableName = "memory_fts")
data class MemoryFtsEntity(
    val title: String,
    val description: String,
    val contentText: String,
    val category: String,
)
