package com.aftertrace.app

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.aftertrace.app.data.local.AftertraceDatabase
import com.aftertrace.app.data.local.dao.MemoryDao
import com.aftertrace.app.data.local.entity.MemoryEntity
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Database tests run against a real in-memory SQLite instance, so the FTS4
 * virtual table and its triggers are exercised for real — a mocked DAO would
 * prove nothing about search.
 */
@RunWith(AndroidJUnit4::class)
class MemoryDaoTest {

    private lateinit var database: AftertraceDatabase
    private lateinit var dao: MemoryDao

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AftertraceDatabase::class.java,
        ).allowMainThreadQueries().build()
        dao = database.memoryDao()
    }

    @After
    fun tearDown() = database.close()

    private fun memory(
        title: String,
        text: String = "",
        url: String? = null,
        isPrivate: Boolean = false,
    ) = MemoryEntity(
        id = UUID.randomUUID().toString(),
        clientId = UUID.randomUUID().toString(),
        title = title,
        contentText = text,
        url = url,
        domain = url?.substringAfter("://")?.substringBefore("/"),
        isPrivate = isPrivate,
    )

    @Test
    fun insertAndReadBack() = runTest {
        val entity = memory("Kotlin coroutines", "structured concurrency")
        dao.upsert(entity)
        val loaded = dao.findById(entity.id)
        assertNotNull(loaded)
        assertEquals("Kotlin coroutines", loaded!!.title)
    }

    @Test
    fun fullTextSearchFindsByBodyAndTitle() = runTest {
        dao.upsert(memory("Typography basics", "rhythm and scale"))
        dao.upsert(memory("Coroutines", "suspend functions and dispatchers"))

        val typography = dao.searchFts("typograph*")
        assertEquals(1, typography.size)
        assertEquals("Typography basics", typography.first().title)

        val body = dao.searchFts("dispatcher*")
        assertEquals(1, body.size)
        assertEquals("Coroutines", body.first().title)
    }

    @Test
    fun fullTextSearchExcludesPrivateAndDeleted() = runTest {
        dao.upsert(memory("Secret plan", "launch the thing", isPrivate = true))
        dao.upsert(memory("Draft", "launch the other thing"))

        val hits = dao.searchFts("launch*")
        assertEquals(1, hits.size)
        assertEquals("Draft", hits.first().title)

        val draft = dao.findByClientId(hits.first().clientId)!!
        dao.softDelete(draft.id)
        assertTrue(dao.searchFts("launch*").isEmpty())
    }

    @Test
    fun softDeleteHidesFromFeedsAndRestoreBringsBack() = runTest {
        val entity = memory("Keep me")
        dao.upsert(entity)
        assertEquals(1, dao.observeRecent().first().size)

        dao.softDelete(entity.id)
        assertTrue(dao.observeRecent().first().isEmpty())
        assertEquals(0, dao.observeTotal().first())

        dao.restore(entity.id)
        assertEquals(1, dao.observeRecent().first().size)
    }

    @Test
    fun duplicateContentHashIsDetectable() = runTest {
        val first = memory("Same", "body").copy(contentHash = "abc123")
        dao.upsert(first)
        assertNotNull(dao.findByContentHash("abc123"))
        assertNull(dao.findByContentHash("other"))
    }

    @Test
    fun pendingSyncQueueDrainsWhenMarkedSynced() = runTest {
        val entity = memory("Pending")
        dao.upsert(entity)
        assertEquals(1, dao.pendingSync().size)

        dao.markSynced(entity.id, System.currentTimeMillis(), "server-1", 2)
        assertTrue(dao.pendingSync().isEmpty())
        assertEquals("server-1", dao.findById(entity.id)!!.serverId)
        assertEquals(2, dao.findById(entity.id)!!.version)
    }

    @Test
    fun timelinePageIsCursorBased() = runTest {
        val now = System.currentTimeMillis()
        repeat(5) { index ->
            dao.upsert(memory("Item $index").copy(createdAt = now - index * 60_000L))
        }
        val firstPage = dao.timelinePage(Long.MAX_VALUE, 2)
        assertEquals(2, firstPage.size)
        val secondPage = dao.timelinePage(firstPage.minOf { it.createdAt }, 2)
        assertEquals(2, secondPage.size)
        assertTrue(firstPage.map { it.id }.intersect(secondPage.map { it.id }.toSet()).isEmpty())
    }

    @Test
    fun categoryCountsAreGrouped() = runTest {
        dao.upsert(memory("A").copy(category = "Design"))
        dao.upsert(memory("B").copy(category = "Design"))
        dao.upsert(memory("C").copy(category = "Engineering"))
        val counts = dao.observeCategoryCounts().first().associate { it.label to it.total }
        assertEquals(2, counts["Design"])
        assertEquals(1, counts["Engineering"])
    }
}
