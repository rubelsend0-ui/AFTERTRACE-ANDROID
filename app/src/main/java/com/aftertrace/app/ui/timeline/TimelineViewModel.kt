package com.aftertrace.app.ui.timeline

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aftertrace.app.core.util.TimeUtils
import com.aftertrace.app.domain.model.Memory
import com.aftertrace.app.domain.repository.MemoryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TimelineSection(val bucket: TimeUtils.Bucket, val items: List<Memory>)

data class TimelineUiState(
    val sections: List<TimelineSection> = emptyList(),
    val loading: Boolean = true,
    val loadingMore: Boolean = false,
    val endReached: Boolean = false,
    val error: String? = null,
    val filterDays: Long? = null,
)

/**
 * Cursor paging over `createdAt`. The cursor is the oldest timestamp already
 * loaded, which keeps paging stable even when new memories arrive while the user
 * is scrolling (an offset would shift and duplicate rows).
 */
@HiltViewModel
class TimelineViewModel @Inject constructor(
    private val memoryRepository: MemoryRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(TimelineUiState())
    val state: StateFlow<TimelineUiState> = _state.asStateFlow()

    private var cursor: Long = Long.MAX_VALUE
    private val pageSize = 30

    init {
        reload()
    }

    fun reload() {
        cursor = Long.MAX_VALUE
        _state.update { it.copy(loading = true, error = null, endReached = false) }
        viewModelScope.launch {
            runCatching { memoryRepository.timelinePage(cursor, pageSize) }
                .onSuccess { page -> applyPage(page, reset = true) }
                .onFailure { error -> _state.update { it.copy(loading = false, error = error.message) } }
        }
    }

    fun loadMore() {
        val current = _state.value
        if (current.loading || current.loadingMore || current.endReached) return
        _state.update { it.copy(loadingMore = true) }
        viewModelScope.launch {
            runCatching { memoryRepository.timelinePage(cursor, pageSize) }
                .onSuccess { page -> applyPage(page, reset = false) }
                .onFailure { error -> _state.update { it.copy(loadingMore = false, error = error.message) } }
        }
    }

    fun setFilter(days: Long?) {
        _state.update { it.copy(filterDays = days) }
        reload()
    }

    private fun applyPage(page: List<Memory>, reset: Boolean) {
        val merged = if (reset) page else _state.value.sections.flatMap { it.items } + page
        if (page.isNotEmpty()) cursor = page.minOf { it.createdAt }
        val filtered = _state.value.filterDays?.let { days ->
            val cutoff = System.currentTimeMillis() - days * 86_400_000L
            merged.filter { it.createdAt >= cutoff }
        } ?: merged

        val sections = filtered
            .groupBy { TimeUtils.bucketOf(it.createdAt) }
            .toList()
            .sortedBy { TimeUtils.Bucket.entries.indexOf(it.first) }
            .map { (bucket, items) -> TimelineSection(bucket, items.sortedByDescending { it.createdAt }) }

        _state.update {
            it.copy(
                sections = sections,
                loading = false,
                loadingMore = false,
                endReached = page.size < pageSize,
            )
        }
    }
}
