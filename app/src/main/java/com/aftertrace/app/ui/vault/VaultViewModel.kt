package com.aftertrace.app.ui.vault

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aftertrace.app.data.security.SecureStore
import com.aftertrace.app.data.security.VaultSession
import com.aftertrace.app.domain.model.Memory
import com.aftertrace.app.domain.repository.MemoryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class VaultUiState(
    val unlocked: Boolean = false,
    val items: List<Memory> = emptyList(),
    val error: String? = null,
    val hasPin: Boolean = false,
    val pinEntry: String = "",
    val creatingPin: Boolean = false,
    val autoLockSeconds: Int = 60,
)

@HiltViewModel
class VaultViewModel @Inject constructor(
    private val memoryRepository: MemoryRepository,
    private val vaultSession: VaultSession,
    private val secureStore: SecureStore,
) : ViewModel() {

    private val _state = MutableStateFlow(VaultUiState(hasPin = secureStore.hasPin))
    val state: StateFlow<VaultUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            memoryRepository.observePrivate().collect { items ->
                _state.update { it.copy(items = items) }
            }
        }
        _state.update { it.copy(unlocked = vaultSession.isUnlocked()) }
    }

    fun unlockWithSuccess() {
        vaultSession.unlock(_state.value.autoLockSeconds)
        _state.update { it.copy(unlocked = true, error = null) }
    }

    fun lock() {
        vaultSession.lock()
        _state.update { it.copy(unlocked = false) }
    }

    fun onPinChange(pin: String) {
        _state.update { it.copy(pinEntry = pin.filter { it.isDigit() }.take(6), error = null) }
    }

    /**
     * PIN is stored as PBKDF2-style iterated SHA-256 over a random salt. It is a
     * fallback for when biometrics are unavailable, not the primary factor.
     */
    fun submitPin() {
        val pin = _state.value.pinEntry
        if (pin.length < 4) {
            _state.update { it.copy(error = "PIN must be at least 4 digits") }
            return
        }
        val storedHash = secureStore.pinHash
        val salt = secureStore.pinSalt
        if (storedHash == null || salt == null) {
            // First use: create the PIN.
            val newSalt = ByteArray(16).also { SecureRandom().nextBytes(it) }
            val encodedSalt = Base64.getEncoder().encodeToString(newSalt)
            secureStore.savePinHash(hashPin(pin, encodedSalt), encodedSalt)
            _state.update { it.copy(hasPin = true, pinEntry = "", creatingPin = false) }
            unlockWithSuccess()
            return
        }
        if (hashPin(pin, salt) == storedHash) {
            _state.update { it.copy(pinEntry = "") }
            unlockWithSuccess()
        } else {
            _state.update { it.copy(error = "That PIN is not right", pinEntry = "") }
        }
    }

    fun beginPinCreation() {
        _state.update { it.copy(creatingPin = true, pinEntry = "", error = null) }
    }

    fun clearError() {
        _state.update { it.copy(error = null) }
    }

    fun deleteMemory(id: String) {
        viewModelScope.launch { memoryRepository.delete(id) }
    }

    private fun hashPin(pin: String, salt: String): String {
        var digest = (pin + salt).toByteArray()
        repeat(10_000) {
            digest = MessageDigest.getInstance("SHA-256").digest(digest)
        }
        return Base64.getEncoder().encodeToString(digest)
    }
}
