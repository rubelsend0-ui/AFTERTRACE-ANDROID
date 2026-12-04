package com.aftertrace.app.data.local

import androidx.room.TypeConverter
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Room converters for the few non-primitive columns. */
class Converters {

    private val json = Json { ignoreUnknownKeys = true }

    @TypeConverter
    fun tagsToJson(tags: List<String>?): String =
        runCatching { json.encodeToString(tags ?: emptyList()) }.getOrDefault("[]")

    @TypeConverter
    fun jsonToTags(value: String?): List<String> =
        if (value.isNullOrBlank()) emptyList()
        else runCatching { json.decodeFromString<List<String>>(value) }.getOrDefault(emptyList())
}
