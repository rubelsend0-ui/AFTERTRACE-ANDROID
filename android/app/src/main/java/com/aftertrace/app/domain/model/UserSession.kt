package com.aftertrace.app.domain.model

data class UserSession(
    val userId: String,
    val email: String,
    val displayName: String,
    val accessToken: String,
    val refreshToken: String,
    val expiresAtEpochSeconds: Long,
) {
    val isExpired: Boolean
        get() = System.currentTimeMillis() / 1000 > expiresAtEpochSeconds - 30
}

data class AppSettings(
    val theme: Theme = Theme.SYSTEM,
    val dynamicColor: Boolean = false,
    val serverUrl: String = "",
    val aiBaseUrl: String = "",
    val aiModel: String = "",
    val syncEnabled: Boolean = true,
    val syncWifiOnly: Boolean = false,
    val biometricEnabled: Boolean = false,
    val vaultAutoLockSeconds: Int = 60,
    val aiCategorisation: Boolean = true,
    val aiSummaries: Boolean = true,
    val analyticsOptIn: Boolean = false,
)

enum class Theme { SYSTEM, LIGHT, DARK }
