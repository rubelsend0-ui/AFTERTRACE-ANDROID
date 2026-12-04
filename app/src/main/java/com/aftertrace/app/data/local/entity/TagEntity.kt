package com.aftertrace.app.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "tags", indices = [Index(value = ["name"], unique = true)])
data class TagEntity(
    @PrimaryKey val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    val lastUsedAt: Long = System.currentTimeMillis(),
)

/** Many-to-many link between memories and tags. */
@Entity(
    tableName = "memory_tags",
    primaryKeys = ["memoryId", "tagName"],
    indices = [Index("tagName"), Index("memoryId")],
)
data class MemoryTagCrossRef(
    val memoryId: String,
    val tagName: String,
)
