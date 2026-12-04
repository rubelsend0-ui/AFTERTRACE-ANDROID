package com.aftertrace.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aftertrace.app.domain.model.Memory
import com.aftertrace.app.domain.repository.MemoryRepository
import com.aftertrace.app.domain.repository.SyncRepository
import com.aftertrace.app.domain.usecase.ForgottenGemsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val total: Int = 0,
    val recent: List<Memory> = emptyList(),
    val gems: List<Memory> = emptyList(),
    val categories: List<Pair<String, Int>> = emptyList(),
    val pendingSync: Int = 0,
    val loading: Boolean = true,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    memoryRepository: MemoryRepository,
    syncRepository: SyncRepository,
    private val forgottenGems: ForgottenGemsUseCase,
) : ViewModel() {

    private val gems = MutableStateFlow<List<Memory>>(emptyList())

    val state: StateFlow<HomeUiState> = combine(
        memoryRepository.observeTotal(),
        memoryRepository.observeRecent(30),
        memoryRepository.observeCategoryCounts(),
        syncRepository.observePendingCount(),
        gems,
    ) { total, recent, categories, pending, gemList ->
        HomeUiState(
            total = total,
            recent = recent,
            gems = gemList,
            categories = categories.take(6),
            pendingSync = pending,
            loading = false,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    init {
        viewModelScope.launch {
            gems.value = forgottenGems(olderThanDays = 30, limit = 5)
        }
    }
}
