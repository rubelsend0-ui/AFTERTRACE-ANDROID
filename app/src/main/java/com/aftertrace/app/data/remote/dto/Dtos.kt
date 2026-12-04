package com.aftertrace.app.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class RegisterRequest(
    val email: String,
    val password: String,
    @SerialName("display_name") val displayName: String = "",
)

@Serializable
data class LoginRequest(
    val email: String,
    val password: String,
    @SerialName("device_label") val deviceLabel: String = "Android",
)

@Serializable
data class RefreshRequest(@SerialName("refresh_token") val refreshToken: String)

@Serializable
data class LogoutRequest(
    @SerialName("refresh_token") val refreshToken: String,
    @SerialName("all_devices") val allDevices: Boolean = false,
)

@Serializable
data class UserDto(
    val id: String,
    val email: String,
    @SerialName("display_name") val displayName: String = "",
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("is_active") val isActive: Boolean = true,
)

@Serializable
data class TokenPairDto(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String,
    @SerialName("token_type") val tokenType: String = "bearer",
    @SerialName("expires_at") val expiresAt: String = "",
    val user: UserDto,
)

@Serializable
data class TagDto(val id: String = "", val name: String)

@Serializable
data class MemoryDto(
    val id: String,
    @SerialName("client_id") val clientId: String,
    val title: String = "",
    val description: String = "",
    val url: String? = null,
    val domain: String? = null,
    @SerialName("content_type") val contentType: String = "link",
    @SerialName("preview_image_url") val previewImageUrl: String? = null,
    @SerialName("content_text") val contentText: String = "",
    val category: String = "Uncategorised",
    val summary: String = "",
    @SerialName("ai_tags") val aiTags: List<String> = emptyList(),
    @SerialName("collection_id") val collectionId: String? = null,
    @SerialName("is_private") val isPrivate: Boolean = false,
    @SerialName("is_favorite") val isFavorite: Boolean = false,
    @SerialName("is_deleted") val isDeleted: Boolean = false,
    val version: Int = 1,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
    val tags: List<TagDto> = emptyList(),
)

@Serializable
data class MemoryCreateDto(
    val title: String = "",
    val description: String = "",
    val url: String? = null,
    @SerialName("content_text") val contentText: String = "",
    @SerialName("content_type") val contentType: String = "link",
    @SerialName("preview_image_url") val previewImageUrl: String? = null,
    val category: String = "Uncategorised",
    val summary: String = "",
    @SerialName("collection_id") val collectionId: String? = null,
    @SerialName("is_private") val isPrivate: Boolean = false,
    @SerialName("is_favorite") val isFavorite: Boolean = false,
    val tags: List<String> = emptyList(),
    @SerialName("client_id") val clientId: String? = null,
)

@Serializable
data class MemoryUpdateDto(
    val title: String? = null,
    val description: String? = null,
    @SerialName("content_text") val contentText: String? = null,
    val category: String? = null,
    val summary: String? = null,
    @SerialName("collection_id") val collectionId: String? = null,
    @SerialName("is_private") val isPrivate: Boolean? = null,
    @SerialName("is_favorite") val isFavorite: Boolean? = null,
    @SerialName("is_deleted") val isDeleted: Boolean? = null,
    val tags: List<String>? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
)

@Serializable
data class MemoryListDto(
    val items: List<MemoryDto> = emptyList(),
    val total: Int = 0,
    val limit: Int = 0,
    val offset: Int = 0,
    @SerialName("next_offset") val nextOffset: Int? = null,
)

@Serializable
data class SearchRequestDto(
    val query: String = "",
    val mode: String = "keyword",
    val tags: List<String> = emptyList(),
    val category: String? = null,
    val domain: String? = null,
    @SerialName("content_type") val contentType: String? = null,
    @SerialName("date_from") val dateFrom: String? = null,
    @SerialName("date_to") val dateTo: String? = null,
    @SerialName("include_private") val includePrivate: Boolean = false,
    val limit: Int = 30,
    val offset: Int = 0,
)

@Serializable
data class ScoredMemoryDto(val memory: MemoryDto, val score: Float = 0f, val reason: String = "")

@Serializable
data class SearchResponseDto(
    val items: List<ScoredMemoryDto> = emptyList(),
    val total: Int = 0,
    val mode: String = "keyword",
    @SerialName("took_ms") val tookMs: Int = 0,
)

@Serializable
data class SyncItemDto(
    @SerialName("client_id") val clientId: String,
    val title: String = "",
    val description: String = "",
    val url: String? = null,
    @SerialName("content_text") val contentText: String = "",
    @SerialName("content_type") val contentType: String = "link",
    @SerialName("preview_image_url") val previewImageUrl: String? = null,
    val category: String = "Uncategorised",
    val summary: String = "",
    @SerialName("collection_id") val collectionId: String? = null,
    @SerialName("is_private") val isPrivate: Boolean = false,
    @SerialName("is_favorite") val isFavorite: Boolean = false,
    @SerialName("is_deleted") val isDeleted: Boolean = false,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    val tags: List<String> = emptyList(),
)

@Serializable
data class SyncPushRequestDto(
    val items: List<SyncItemDto> = emptyList(),
    val since: String? = null,
    @SerialName("device_id") val deviceId: String = "",
)

@Serializable
data class SyncConflictDto(
    @SerialName("client_id") val clientId: String,
    val resolution: String = "server_wins",
    val server: MemoryDto? = null,
)

@Serializable
data class SyncPushResponseDto(
    val accepted: List<String> = emptyList(),
    val conflicts: List<SyncConflictDto> = emptyList(),
    val duplicates: List<String> = emptyList(),
    @SerialName("server_time") val serverTime: String = "",
    val pulled: List<MemoryDto> = emptyList(),
    val tombstones: List<String> = emptyList(),
)

@Serializable
data class SyncPullResponseDto(
    val items: List<MemoryDto> = emptyList(),
    val tombstones: List<String> = emptyList(),
    @SerialName("server_time") val serverTime: String = "",
    @SerialName("has_more") val hasMore: Boolean = false,
)

@Serializable
data class SummarizeRequestDto(
    @SerialName("memory_id") val memoryId: String? = null,
    val text: String = "",
    @SerialName("max_words") val maxWords: Int = 90,
)

@Serializable
data class SummarizeResponseDto(
    val summary: String = "",
    val keywords: List<String> = emptyList(),
    val provider: String = "",
)

@Serializable
data class CategorizeRequestDto(
    @SerialName("memory_id") val memoryId: String? = null,
    val title: String = "",
    val text: String = "",
)

@Serializable
data class CategorizeResponseDto(
    val category: String = "",
    val confidence: Float = 0f,
    val tags: List<String> = emptyList(),
    val provider: String = "",
)

@Serializable
data class AiStatusDto(
    val provider: String = "",
    val model: String = "",
    val remote: Boolean = false,
    @SerialName("base_url") val baseUrl: String? = null,
)

@Serializable
data class SettingsDto(
    val theme: String = "system",
    @SerialName("dynamic_color") val dynamicColor: Boolean = false,
    @SerialName("sync_enabled") val syncEnabled: Boolean = true,
    @SerialName("sync_wifi_only") val syncWifiOnly: Boolean = false,
    @SerialName("biometric_enabled") val biometricEnabled: Boolean = false,
    @SerialName("vault_auto_lock_seconds") val vaultAutoLockSeconds: Int = 60,
    @SerialName("ai_categorisation") val aiCategorisation: Boolean = true,
    @SerialName("ai_summaries") val aiSummaries: Boolean = true,
    @SerialName("analytics_opt_in") val analyticsOptIn: Boolean = false,
)

@Serializable
data class AiConfigDto(
    @SerialName("base_url") val baseUrl: String = "",
    val model: String = "",
    @SerialName("api_key_masked") val apiKeyMasked: String = "",
    @SerialName("has_key") val hasKey: Boolean = false,
)

@Serializable
data class AiConfigUpdateDto(
    @SerialName("base_url") val baseUrl: String? = null,
    val model: String? = null,
    @SerialName("api_key") val apiKey: String? = null,
    @SerialName("clear_key") val clearKey: Boolean = false,
)

@Serializable
data class DeleteAccountDto(val password: String, val confirm: String = "DELETE")

@Serializable
data class ApiErrorDto(val detail: String? = null)
