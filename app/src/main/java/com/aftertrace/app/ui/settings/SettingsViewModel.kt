package com.aftertrace.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aftertrace.app.data.ai.AiService
import com.aftertrace.app.data.security.BiometricGate
import com.aftertrace.app.domain.model.AppSettings
import com.aftertrace.app.domain.model.Theme
import com.aftertrace.app.domain.model.UserSession
import com.aftertrace.app.domain.repository.AuthRepository
import com.aftertrace.app.domain.repository.SettingsRepository
import com.aftertrace.app.domain.repository.SyncRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val session: UserSession? = null,
    val email: String = "",
    val password: String = "",
    val aiKeyInput: String = "",
    val aiBaseUrl: String = "",
    val aiModel: String = "",
    val hasAiKey: Boolean = false,
    val busy: Boolean = false,
    val message: String? = null,
    val error: String? = null,
    val lastSync: String = "",
    val providerName: String = "",
    val pendingSync: Int = 0,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val authRepository: AuthRepository,
    private val syncRepository: SyncRepository,
    private val aiService: AiService,
) : ViewModel() {

    private val _state = MutableStateFlow(SettingsUiState())
    val state: StateFlow<SettingsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            settingsRepository.settings.collect { settings ->
                _state.update {
                    it.copy(
                        settings = settings,
                        aiBaseUrl = settings.aiBaseUrl.ifBlank { AiService.DEFAULT_BASE_URL },
                        aiModel = settings.aiModel.ifBlank { AiService.DEFAULT_MODEL },
                        providerName = aiService.activeProviderName,
                    )
                }
            }
        }
        viewModelScope.launch {
            authRepository.session.collect { session ->
                _state.update { it.copy(session = session) }
            }
        }
        viewModelScope.launch {
            syncRepository.observePendingCount().collect { pending ->
                _state.update { it.copy(pendingSync = pending) }
            }
        }
    }

    fun setTheme(theme: Theme) = launch { settingsRepository.setTheme(theme) }

    fun toggleDynamicColor() = launch {
        settingsRepository.setDynamicColor(!_state.value.settings.dynamicColor)
    }

    fun toggleSync() = launch {
        settingsRepository.setSyncEnabled(!_state.value.settings.syncEnabled)
    }

    fun toggleWifiOnly() = launch {
        settingsRepository.setSyncWifiOnly(!_state.value.settings.syncWifiOnly)
    }

    fun toggleBiometric() = launch {
        settingsRepository.setBiometricEnabled(!_state.value.settings.biometricEnabled)
    }

    fun setAutoLock(seconds: Int) = launch { settingsRepository.setVaultAutoLock(seconds) }

    fun onServerUrlChange(value: String) {
        _state.update { it.copy(settings = it.settings.copy(serverUrl = value)) }
    }

    fun saveServerUrl() = launch {
        settingsRepository.setServerUrl(_state.value.settings.serverUrl)
        _state.update { it.copy(message = "Server address saved") }
    }

    fun onAiKeyChange(value: String) {
        _state.update { it.copy(aiKeyInput = value) }
    }

    fun onAiBaseUrlChange(value: String) {
        _state.update { it.copy(aiBaseUrl = value) }
    }

    fun onAiModelChange(value: String) {
        _state.update { it.copy(aiModel = value) }
    }

    fun saveAiConfig() = launch {
        settingsRepository.setAiConfig(_state.value.aiBaseUrl, _state.value.aiModel, _state.value.aiKeyInput)
        _state.update {
            it.copy(
                message = "AI provider saved",
                aiKeyInput = "",
                hasAiKey = it.aiKeyInput.isNotBlank() || it.hasAiKey,
                providerName = aiService.activeProviderName,
            )
        }
    }

    fun clearAiKey() = launch {
        settingsRepository.clearAiKey()
        _state.update { it.copy(hasAiKey = false, message = "AI provider cleared — using on-device engine") }
    }

    fun onEmailChange(value: String) {
        _state.update { it.copy(email = value, error = null) }
    }

    fun onPasswordChange(value: String) {
        _state.update { it.copy(password = value, error = null) }
    }

    fun signIn() = launch {
        _state.update { it.copy(busy = true, error = null) }
        authRepository.login(_state.value.email, _state.value.password).fold(
            onSuccess = {
                _state.update { s ->
                    s.copy(busy = false, password = "", message = "Signed in as ${it.email}")
                }
            },
            onFailure = { error ->
                _state.update { it.copy(busy = false, error = error.message) }
            },
        )
    }

    fun register() = launch {
        _state.update { it.copy(busy = true, error = null) }
        authRepository.register(_state.value.email, _state.value.password, "").fold(
            onSuccess = {
                _state.update { s -> s.copy(busy = false, password = "", message = "Account created") }
            },
            onFailure = { error -> _state.update { it.copy(busy = false, error = error.message) } },
        )
    }

    fun signOut() = launch {
        authRepository.logout(allDevices = false)
        _state.update { it.copy(message = "Signed out. Local memories are untouched.") }
    }

    fun syncNow() = launch {
        _state.update { it.copy(busy = true) }
        syncRepository.syncNow().fold(
            onSuccess = { report ->
                _state.update {
                    it.copy(
                        busy = false,
                        message = "Synced · ${report.pushed} up, ${report.pulled} down",
                    )
                }
            },
            onFailure = { error -> _state.update { it.copy(busy = false, error = error.message) } },
        )
    }

    fun exportData() = launch {
        _state.update { it.copy(busy = true) }
        authRepository.exportData().fold(
            onSuccess = { payload ->
                _state.update {
                    it.copy(busy = false, message = "Export ready (${payload.length / 1024} KB of JSON)")
                }
            },
            onFailure = { error -> _state.update { it.copy(busy = false, error = error.message) } },
        )
    }

    fun deleteAccount(password: String) = launch {
        _state.update { it.copy(busy = true) }
        authRepository.deleteAccount(password).fold(
            onSuccess = {
                settingsRepository.clearAllLocalData()
                _state.update { it.copy(busy = false, session = null, message = "Account deleted") }
            },
            onFailure = { error -> _state.update { it.copy(busy = false, error = error.message) } },
        )
    }

    fun consumeMessage() {
        _state.update { it.copy(message = null, error = null) }
    }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch {
            runCatching { block() }
        }
    }
}
