package com.aftertrace.app.data.repository

import com.aftertrace.app.data.local.entity.CollectionEntity
import com.aftertrace.app.data.local.entity.MemoryEntity
import com.aftertrace.app.data.remote.dto.MemoryDto
import com.aftertrace.app.data.remote.dto.SyncItemDto
import com.aftertrace.app.data.security.VaultCipher
import com.aftertrace.app.data.security.VaultSession
import com.aftertrace.app.domain.model.Collection
import com.aftertrace.app.domain.model.ContentType
import com.aftertrace.app.domain.model.Memory
import java.security.MessageDigest
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Entity ↔ domain ↔ DTO conversion.
 *
 * Private memories are stored encrypted field-by-field. When the vault is locked
 * the mapper returns a redacted memory, so even a UI bug cannot render private
 * text before the user has authenticated.
 */
@Singleton
class MemoryMapper @Inject constructor(
    private val vaultCipher: VaultCipher,
    private val vaultSession: VaultSession,
) {

    fun toDomain(entity: MemoryEntity): Memory {
        val locked = entity.isPrivate && !vaultSession.isUnlocked()
        return Memory(
            id = entity.id,
            clientId = entity.clientId,
            serverId = entity.serverId,
            title = if (locked) "Locked memory" else open(entity.title),
            description = if (locked) "" else open(entity.description),
            url = if (locked) null else entity.url,
            domain = entity.domain,
            contentType = ContentType.fromApi(entity.contentType),
            previewImageUrl = if (locked) null else entity.previewImageUrl,
            contentText = if (locked) "" else open(entity.contentText),
            category = if (locked) "Private" else entity.category,
            summary = if (locked) "" else open(entity.summary),
            tags = entity.tags,
            collectionId = entity.collectionId,
            isPrivate = entity.isPrivate,
            isFavorite = entity.isFavorite,
            isDeleted = entity.isDeleted,
            localUri = if (locked) null else entity.localUri,
            version = entity.version,
            createdAt = entity.createdAt,
            updatedAt = entity.updatedAt,
            syncedAt = entity.syncedAt,
        )
    }

    fun toEntity(
        memory: Memory,
        pendingSync: Boolean = true,
    ): MemoryEntity {
        val seal = memory.isPrivate
        return MemoryEntity(
            id = memory.id,
            clientId = memory.clientId,
            serverId = memory.serverId,
            title = if (seal) vaultCipher.seal(memory.title) else memory.title,
            description = if (seal) vaultCipher.seal(memory.description) else memory.description,
            url = memory.url,
            domain = memory.domain,
            contentType = memory.contentType.apiValue,
            previewImageUrl = memory.previewImageUrl,
            contentText = if (seal) vaultCipher.seal(memory.contentText) else memory.contentText,
            category = memory.category,
            summary = if (seal) vaultCipher.seal(memory.summary) else memory.summary,
            tags = memory.tags,
            collectionId = memory.collectionId,
            isPrivate = memory.isPrivate,
            isFavorite = memory.isFavorite,
            isDeleted = memory.isDeleted,
            localUri = memory.localUri,
            contentHash = contentHash(memory),
            version = memory.version,
            createdAt = memory.createdAt,
            updatedAt = memory.updatedAt,
            pendingSync = pendingSync,
        )
    }

    fun fromDto(dto: MemoryDto, existing: MemoryEntity? = null): MemoryEntity = MemoryEntity(
        id = existing?.id ?: dto.clientId.ifBlank { dto.id },
        clientId = dto.clientId.ifBlank { existing?.clientId ?: dto.id },
        serverId = dto.id,
        title = dto.title,
        description = dto.description,
        url = dto.url,
        domain = dto.domain,
        contentType = dto.contentType,
        previewImageUrl = dto.previewImageUrl,
        contentText = dto.contentText,
        category = dto.category,
        summary = dto.summary,
        tags = (dto.tags.map { it.name } + dto.aiTags).distinct(),
        collectionId = dto.collectionId,
        isPrivate = dto.isPrivate,
        isFavorite = dto.isFavorite,
        isDeleted = dto.isDeleted,
        contentHash = contentHash(dto.url, dto.title, dto.contentText),
        version = dto.version,
        createdAt = parseTime(dto.createdAt) ?: existing?.createdAt ?: System.currentTimeMillis(),
        updatedAt = parseTime(dto.updatedAt) ?: existing?.updatedAt ?: System.currentTimeMillis(),
        serverUpdatedAt = parseTime(dto.updatedAt) ?: System.currentTimeMillis(),
        syncedAt = System.currentTimeMillis(),
        pendingSync = false,
    )

    fun toSyncItem(entity: MemoryEntity): SyncItemDto = SyncItemDto(
        clientId = entity.clientId,
        title = open(entity.title),
        description = open(entity.description),
        url = entity.url,
        contentText = open(entity.contentText),
        contentType = entity.contentType,
        previewImageUrl = entity.previewImageUrl,
        category = entity.category,
        summary = open(entity.summary),
        collectionId = entity.collectionId,
        isPrivate = entity.isPrivate,
        isFavorite = entity.isFavorite,
        isDeleted = entity.isDeleted,
        createdAt = Instant.ofEpochMilli(entity.createdAt).toString(),
        updatedAt = Instant.ofEpochMilli(entity.updatedAt).toString(),
        tags = entity.tags,
    )

    fun toDomain(entity: CollectionEntity, memoryCount: Int = 0): Collection = Collection(
        id = entity.id,
        name = entity.name,
        description = entity.description,
        color = entity.color,
        icon = entity.icon,
        isPrivate = entity.isPrivate,
        memoryCount = memoryCount,
        createdAt = entity.createdAt,
    )

    private fun open(value: String): String =
        if (vaultCipher.isEncrypted(value)) runCatching { vaultCipher.open(value) }.getOrDefault("") else value

    private fun parseTime(value: String): Long? = runCatching { Instant.parse(value).toEpochMilli() }
        .recoverCatching { java.time.OffsetDateTime.parse(value).toInstant().toEpochMilli() }
        .getOrNull()

    companion object {
        /** Used for duplicate detection; identical content hashes to the same value. */
        fun contentHash(url: String?, title: String?, text: String?): String {
            val payload = listOf(url, title, text?.take(2000)).joinToString("\u0000") { it.orEmpty().trim().lowercase() }
            val digest = MessageDigest.getInstance("SHA-256").digest(payload.toByteArray())
            return digest.joinToString("") { "%02x".format(it) }
        }

        fun contentHash(memory: Memory): String =
            contentHash(memory.url, memory.title, memory.contentText)
    }
}
