package com.aftertrace.app

import com.aftertrace.app.core.util.TimeUtils
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class TimeUtilsTest {

    private val zone = ZoneId.of("Asia/Kolkata")
    private val now = ZonedDateTime.of(2026, 3, 15, 18, 0, 0, 0, zone).toInstant().toEpochMilli()

    private fun daysAgo(days: Long, hour: Int = 12): Long =
        ZonedDateTime.of(2026, 3, 15, hour, 0, 0, 0, zone).minusDays(days).toInstant().toEpochMilli()

    @Test
    fun `buckets follow calendar days not elapsed hours`() {
        assertEquals(TimeUtils.Bucket.TODAY, TimeUtils.bucketOf(daysAgo(0, 9), now, zone))
        assertEquals(TimeUtils.Bucket.YESTERDAY, TimeUtils.bucketOf(daysAgo(1), now, zone))
        assertEquals(TimeUtils.Bucket.THIS_WEEK, TimeUtils.bucketOf(daysAgo(4), now, zone))
    }

    @Test
    fun `same month but older than a week is this month`() {
        assertEquals(TimeUtils.Bucket.THIS_MONTH, TimeUtils.bucketOf(daysAgo(10), now, zone))
    }

    @Test
    fun `previous months are earlier`() {
        assertEquals(TimeUtils.Bucket.EARLIER, TimeUtils.bucketOf(daysAgo(60), now, zone))
    }

    @Test
    fun `grouping keeps bucket order`() {
        val items = listOf(daysAgo(60), daysAgo(0), daysAgo(2), daysAgo(1))
        val grouped = TimeUtils.groupByBucket(items, now, zone)
        assertEquals(
            listOf(TimeUtils.Bucket.TODAY, TimeUtils.Bucket.YESTERDAY, TimeUtils.Bucket.THIS_WEEK, TimeUtils.Bucket.EARLIER),
            grouped.map { it.first },
        )
        assertEquals(1, grouped.first { it.first == TimeUtils.Bucket.TODAY }.second.size)
    }

    @Test
    fun `relative labels`() {
        assertEquals("Just now", TimeUtils.relative(now - 20_000, now, zone))
        assertEquals("5m ago", TimeUtils.relative(now - 5 * 60_000, now, zone))
        assertEquals("3h ago", TimeUtils.relative(now - 3 * 3_600_000, now, zone))
        assertEquals("2d ago", TimeUtils.relative(now - 2 * 86_400_000, now, zone))
    }
}
