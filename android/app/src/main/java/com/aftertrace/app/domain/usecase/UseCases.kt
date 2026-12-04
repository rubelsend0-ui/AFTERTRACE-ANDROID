package com.aftertrace.app.domain.usecase

import com.aftertrace.app.data.ai.TextFeatures
import com.aftertrace.app.domain.model.Connection
import com.aftertrace.app.domain.model.Memory
import com.aftertrace.app.domain.model.MemoryDraft
import com.aftertrace.app.domain.model.MemoryInsight
import com.aftertrace.app.domain.model.SearchHit
import com.aftertrace.app.domain.model.SearchQuery
import com.aftertrace.app.domain.repository.MemoryRepository
import com.aftertrace.app.domain.repository.SearchRepository
import com.aftertrace.app.domain.repository.SyncRepository
import javax.inject.Inject

/** Capture a memory, rejecting empty input before it reaches the database. */
class CaptureMemoryUseCase @Inject constructor(
    private val repository: MemoryRepository,
) {
    suspend operator fun invoke(draft: MemoryDraft): Result<Memory> {
        if (draft.url.isNullOrBlank() && draft.contentText.isBlank() && draft.title.isBlank() && draft.localUri == null) {
            return Result.failure(IllegalArgumentException("Nothing to save yet"))
        }
        return repository.capture(draft)
    }
}

class SearchMemoriesUseCase @Inject constructor(
    private val repository: SearchRepository,
) {
    suspend operator fun invoke(query: SearchQuery): List<SearchHit> {
        if (query.text.isBlank() && query.tags.isEmpty() && query.category == null &&
            query.domain == null && query.contentType == null && query.from == null && query.to == null
        ) {
            return emptyList()
        }
        return repository.search(query)
    }
}

class SummariseMemoryUseCase @Inject constructor(
    private val repository: MemoryRepository,
) {
    suspend operator fun invoke(memoryId: String): Result<MemoryInsight> = repository.insightsFor(memoryId)
}

class FindConnectionsUseCase @Inject constructor(
    private val repository: MemoryRepository,
) {
    suspend operator fun invoke(memoryId: String, limit: Int = 6): List<Connection> =
        repository.connections(memoryId, limit)
}

class ForgottenGemsUseCase @Inject constructor(
    private val repository: MemoryRepository,
) {
    suspend operator fun invoke(olderThanDays: Long = 45, limit: Int = 8): List<Memory> =
        repository.forgottenGems(olderThanDays, limit)
}

class SyncNowUseCase @Inject constructor(
    private val repository: SyncRepository,
) {
    suspend operator fun invoke() = repository.syncNow()
}

/**
 * Turns a share intent into a draft. Kept pure and unit-testable: the same
 * function is used by the share receiver, the capture sheet and the tests.
 */
object ShareDraftBuilder {

    fun fromSharedText(text: String?, subject: String? = null): MemoryDraft {
        val body = text?.trim().orEmpty()
        val url = com.aftertrace.app.core.util.UrlUtils.firstUrlIn(body)
        val title = subject?.trim().orEmpty()
        return MemoryDraft(
            url = url,
            title = title.ifBlank { if (url == null) body.take(80) else "" },
            contentText = if (url == null) body else body.replace(url, "").trim(),
            contentType = com.aftertrace.app.domain.model.ContentType.infer(url, false, false),
        )
    }

    fun fromSharedImage(uri: String?, caption: String? = null): MemoryDraft = MemoryDraft(
        localUri = uri,
        title = caption?.trim().orEmpty().ifBlank { "Shared image" },
        contentType = com.aftertrace.app.domain.model.ContentType.IMAGE,
    )

    fun fromSharedPdf(uri: String?, name: String? = null): MemoryDraft = MemoryDraft(
        localUri = uri,
        title = name?.trim().orEmpty().ifBlank { "Shared document" },
        contentType = com.aftertrace.app.domain.model.ContentType.PDF,
    )

    /** Suggests tags from the content so the user can accept them with one tap. */
    fun suggestTags(text: String, limit: Int = 5): List<String> =
        TextFeatures.contentTerms(text)
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .map { it.key }
            .distinct()
            .take(limit)
}
