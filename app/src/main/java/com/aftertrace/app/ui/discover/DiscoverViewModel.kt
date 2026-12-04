package com.aftertrace.app.ui.discover

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aftertrace.app.data.ai.AiService
import com.aftertrace.app.domain.model.Memory
import com.aftertrace.app.domain.repository.MemoryRepository
import com.aftertrace.app.domain.usecase.ForgottenGemsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DiscoverUiState(
    val categories: List<Pair<String, Int>> = emptyList(),
    val domains: List<Pair<String, Int>> = emptyList(),
    val types: List<Pair<String, Int>> = emptyList(),
    val gems: List<Memory> = emptyList(),
    val provider: String = "",
    val remoteAi: Boolean = false,
    val loading: Boolean = true,
)

@HiltViewModel
class DiscoverViewModel @Inject constructor(
    memoryRepository: MemoryRepository,
    private val forgottenGems: ForgottenGemsUseCase,
    private val aiService: AiService,
) : ViewModel() {

    private val gems = MutableStateFlow<List<Memory>>(emptyList())

    val state: StateFlow<DiscoverUiState> = combine(
        memoryRepository.observeCategoryCounts(),
        memoryRepository.observeDomainCounts(),
        memoryRepository.observeTypeCounts(),
        gems,
    ) { categories, domains, types, gemList ->
        DiscoverUiState(
            categories = categories,
            domains = domains,
            types = types,
            gems = gemList,
            provider = aiService.activeProviderName,
            remoteAi = aiService.isRemote,
            loading = false,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DiscoverUiState())

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            gems.value = forgottenGems(olderThanDays = 14, limit = 12)
        }
    }
}
