package com.aftertrace.app.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aftertrace.app.domain.model.Connection
import com.aftertrace.app.domain.model.Memory
import com.aftertrace.app.domain.repository.MemoryRepository
import com.aftertrace.app.domain.usecase.FindConnectionsUseCase
import com.aftertrace.app.domain.usecase.SummariseMemoryUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DetailUiState(
    val memory: Memory? = null,
    val connections: List<Connection> = emptyList(),
    val loading: Boolean = true,
    val busy: Boolean = false,
    val error: String? = null,
    val message: String? = null,
    val deleted: Boolean = false,
)

@HiltViewModel
class MemoryDetailViewModel @Inject constructor(
    private val memoryRepository: MemoryRepository,
    private val findConnections: FindConnectionsUseCase,
    private val summariseMemory: SummariseMemoryUseCase,
) : ViewModel() {

    private val _state = MutableStateFlow(DetailUiState())
    val state: StateFlow<DetailUiState> = _state.asStateFlow()

    fun load(memoryId: String) {
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            val memory = memoryRepository.get(memoryId)
            if (memory == null) {
                _state.update { it.copy(loading = false, error = "That memory could not be found") }
                return@launch
            }
            _state.update { it.copy(memory = memory, loading = false) }
            val connections = runCatching { findConnections(memoryId) }.getOrDefault(emptyList())
            _state.update { it.copy(connections = connections) }
        }
    }

    fun toggleFavourite() {
        val memory = _state.value.memory ?: return
        viewModelScope.launch {
            memoryRepository.setFavourite(memory.id, !memory.isFavorite)
            _state.update { it.copy(memory = memory.copy(isFavorite = !memory.isFavorite)) }
        }
    }

    fun summarise() {
        val memory = _state.value.memory ?: return
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            summariseMemory(memory.id).fold(
                onSuccess = { insight ->
                    _state.update { current ->
                        current.copy(
                            busy = false,
                            memory = current.memory?.copy(
                                summary = insight.summary,
                                category = insight.category,
                                tags = (current.memory.tags + insight.tags).distinct(),
                            ),
                            message = "Summary ready · ${insight.provider}",
                        )
                    }
                },
                onFailure = { error ->
                    _state.update { it.copy(busy = false, error = error.message ?: "Could not summarise") }
                },
            )
        }
    }

    fun refreshMetadata() {
        val memory = _state.value.memory ?: return
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            memoryRepository.refreshMetadata(memory.id).fold(
                onSuccess = {
                    val updated = memoryRepository.get(memory.id)
                    _state.update { it.copy(busy = false, memory = updated, message = "Preview updated") }
                },
                onFailure = { error ->
                    _state.update { it.copy(busy = false, error = error.message ?: "Could not refresh") }
                },
            )
        }
    }

    fun delete() {
        val memory = _state.value.memory ?: return
        viewModelScope.launch {
            memoryRepository.delete(memory.id)
            _state.update { it.copy(deleted = true) }
        }
    }

    fun restore() {
        val memory = _state.value.memory ?: return
        viewModelScope.launch {
            memoryRepository.restore(memory.id)
            _state.update { it.copy(memory = memory.copy(isDeleted = false)) }
        }
    }

    fun consumeMessage() {
        _state.update { it.copy(message = null) }
    }
}
