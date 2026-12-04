package com.aftertrace.app.data.security

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * In-memory vault unlock state.
 *
 * Nothing about the unlocked state is persisted: killing the app (or the
 * auto-lock timer firing) locks the vault again. The key itself stays in the
 * Keystore; this only gates the UI and the query paths.
 */
@Singleton
class VaultSession @Inject constructor() {

    private val _unlocked = MutableStateFlow(false)
    val unlocked: StateFlow<Boolean> = _unlocked.asStateFlow()

    private var unlockedAt: Long = 0L

    fun unlock(ttlSeconds: Int) {
        _unlocked.value = true
        unlockedAt = System.currentTimeMillis()
        ttlMillis = ttlSeconds * 1000L
    }

    fun lock() {
        _unlocked.value = false
        unlockedAt = 0L
    }

    /** Called on every vault read; locks automatically once the TTL has passed. */
    fun touch(): Boolean {
        if (!_unlocked.value) return false
        if (ttlMillis > 0 && System.currentTimeMillis() - unlockedAt > ttlMillis) {
            lock()
            return false
        }
        unlockedAt = System.currentTimeMillis()
        return true
    }

    fun isUnlocked(): Boolean = touch()

    private var ttlMillis: Long = 60_000L
}
