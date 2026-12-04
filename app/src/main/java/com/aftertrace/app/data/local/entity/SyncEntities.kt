package com.aftertrace.app.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Durable retry queue: survives process death and network loss. */
@Entity(tableName = "sync_queue", indices = [Index("createdAt"), Index("entityId")])
data class SyncQueueEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val entityType: String,      // "memory" | "collection" | "settings"
    val entityId: String,
    val operation: String,       // "upsert" | "delete"
    val attempts: Int = 0,
    val lastError: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val nextAttemptAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "recent_searches", indices = [Index(value = ["query"], unique = true)])
data class RecentSearchEntity(
    @PrimaryKey val query: String,
    val mode: String = "keyword",
    val usedAt: Long = System.currentTimeMillis(),
)

/** Vault audit trail: proves when the vault was unlocked, never what was inside. */
@Entity(tableName = "vault_events")
data class VaultEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val event: String,           // "unlocked" | "locked" | "pin_changed" | "biometric_failed"
    val at: Long = System.currentTimeMillis(),
)
