package com.aftertrace.app.core.util

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/** Timeline grouping and relative timestamps. All arithmetic is in the device zone. */
object TimeUtils {

    enum class Bucket(val label: String) {
        TODAY("Today"),
        YESTERDAY("Yesterday"),
        THIS_WEEK("This week"),
        THIS_MONTH("This month"),
        EARLIER("Earlier"),
    }

    private val dayFormatter = DateTimeFormatter.ofPattern("d MMM")
    private val fullFormatter = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm")

    fun bucketOf(epochMillis: Long, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): Bucket {
        val date = Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return when {
            date == today -> Bucket.TODAY
            date == today.minusDays(1) -> Bucket.YESTERDAY
            ChronoUnit.DAYS.between(date, today) <= 7 -> Bucket.THIS_WEEK
            date.year == today.year && date.month == today.month -> Bucket.THIS_MONTH
            else -> Bucket.EARLIER
        }
    }

    /** Groups descending-sorted timestamps into ordered buckets. */
    fun groupByBucket(
        items: List<Long>,
        now: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<Pair<Bucket, List<Long>>> {
        val order = Bucket.entries
        return items
            .groupBy { bucketOf(it, now, zone) }
            .toList()
            .sortedBy { order.indexOf(it.first) }
    }

    fun relative(epochMillis: Long, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): String {
        val minutes = ChronoUnit.MINUTES.between(
            Instant.ofEpochMilli(epochMillis),
            Instant.ofEpochMilli(now),
        )
        return when {
            minutes < 1 -> "Just now"
            minutes < 60 -> "${minutes}m ago"
            minutes < 60 * 24 -> "${minutes / 60}h ago"
            minutes < 60 * 24 * 7 -> "${minutes / (60 * 24)}d ago"
            else -> Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate().format(dayFormatter)
        }
    }

    fun full(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(epochMillis).atZone(zone).format(fullFormatter)

    fun startOfDay(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Long =
        Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli()

    fun daysAgo(days: Long, now: Long = System.currentTimeMillis()): Long =
        now - days * 24L * 60L * 60L * 1000L

    fun today(zone: ZoneId = ZoneId.systemDefault()): LocalDate = LocalDate.now(zone)
}
