package com.aftertrace.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.aftertrace.app.data.local.dao.CollectionDao
import com.aftertrace.app.data.local.dao.MemoryDao
import com.aftertrace.app.data.local.dao.RecentSearchDao
import com.aftertrace.app.data.local.dao.SyncQueueDao
import com.aftertrace.app.data.local.dao.TagDao
import com.aftertrace.app.data.local.dao.VaultDao
import com.aftertrace.app.data.local.entity.CollectionEntity
import com.aftertrace.app.data.local.entity.MemoryEntity
import com.aftertrace.app.data.local.entity.MemoryFtsEntity
import com.aftertrace.app.data.local.entity.MemoryTagCrossRef
import com.aftertrace.app.data.local.entity.RecentSearchEntity
import com.aftertrace.app.data.local.entity.SyncQueueEntity
import com.aftertrace.app.data.local.entity.TagEntity
import com.aftertrace.app.data.local.entity.VaultEventEntity

/**
 * Single Room database.
 *
 * Privacy note: private ("vault") memories are stored here with their sensitive
 * fields encrypted at the field level by [com.aftertrace.app.data.security.VaultCipher]
 * — the database file itself is not transparently encrypted (that would require
 * SQLCipher). Vault rows are additionally excluded from every query unless the
 * vault session is unlocked.
 */
@Database(
    entities = [
        MemoryEntity::class,
        MemoryFtsEntity::class,
        TagEntity::class,
        MemoryTagCrossRef::class,
        CollectionEntity::class,
        SyncQueueEntity::class,
        RecentSearchEntity::class,
        VaultEventEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AftertraceDatabase : RoomDatabase() {

    abstract fun memoryDao(): MemoryDao
    abstract fun tagDao(): TagDao
    abstract fun collectionDao(): CollectionDao
    abstract fun syncQueueDao(): SyncQueueDao
    abstract fun recentSearchDao(): RecentSearchDao
    abstract fun vaultDao(): VaultDao

    companion object {
        const val NAME = "aftertrace.db"
    }
}
