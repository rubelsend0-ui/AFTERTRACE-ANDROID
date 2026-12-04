package com.aftertrace.app.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aftertrace.app.domain.model.ContentType
import com.aftertrace.app.domain.model.SearchHit
import com.aftertrace.app.domain.model.SearchQuery
import com.aftertrace.app.domain.repository.SearchRepository
import com.aftertrace.app.domain.usecase.SearchMemoriesUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    val semantic: Boolean = false,
    val hits: List<SearchHit> = emptyList(),
    val recent: List<String> = emptyList(),
    val suggestions: List<String> = emptyList(),
    val category: String? = null,
    val contentType: ContentType? = null,
    val onlyFavourites: Boolean = false,
    val searching: Boolean = false,
    val hasSearched: Boolean = false,
    val error: String? = null,
)

/**
 * Search is debounced at 250 ms and cancellable, so typing never queues up
 * queries. A new keystroke cancels the previous job outright.
 */
@HiltViewModel
class SearchViewModel @Inject constructor(
    private val searchMemories: SearchMemoriesUseCase,
    private val searchRepository: SearchRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(SearchUiState())
    val state: StateFlow<SearchUiState> = _state.asStateFlow()

    private var searchJob: Job? = null

    init {
        viewModelScope.launch {
            searchRepository.observeRecentSearches().collect { recent ->
                _state.update { it.copy(recent = recent) }
            }
        }
    }

    fun onQueryChange(query: String) {
        _state.update { it.copy(query = query) }
        searchJob?.cancel()
        if (query.length >= 2) {
            searchJob = viewModelScope.launch {
                delay(250)
                _state.update { it.copy(suggestions = searchRepository.suggestions(query)) }
            }
        } else {
            _state.update { it.copy(suggestions = emptyList()) }
        }
        if (query.isBlank()) {
            _state.update { it.copy(hits = emptyList(), hasSearched = false) }
        }
    }

    fun toggleSemantic() {
        _state.update { it.copy(semantic = !it.semantic) }
        if (_state.value.query.isNotBlank()) submit()
    }

    fun setCategory(category: String?) {
        _state.update { it.copy(category = category) }
        if (_state.value.query.isNotBlank() || category != null) submit()
    }

    fun setContentType(type: ContentType?) {
        _state.update { it.copy(contentType = type) }
        submit()
    }

    fun submit() {
        val current = _state.value
        if (current.query.isBlank() && current.category == null && current.contentType == null) return
        searchJob?.cancel()
        _state.update { it.copy(searching = true, error = null, suggestions = emptyList()) }
        searchJob = viewModelScope.launch {
            runCatching {
                searchMemories(
                    SearchQuery(
                        text = current.query,
                        semantic = current.semantic,
                        category = current.category,
                        contentType = current.contentType,
                    )
                )
            }.onSuccess { hits ->
                _state.update { it.copy(hits = hits, searching = false, hasSearched = true) }
                if (current.query.isNotBlank()) {
                    searchRepository.rememberSearch(current.query, current.semantic)
                }
            }.onFailure { error ->
                _state.update {
                    it.copy(searching = false, hasSearched = true, error = error.message ?: "Search failed")
                }
            }
        }
    }

    fun clearHistory() {
        viewModelScope.launch { searchRepository.clearHistory() }
    }
}
