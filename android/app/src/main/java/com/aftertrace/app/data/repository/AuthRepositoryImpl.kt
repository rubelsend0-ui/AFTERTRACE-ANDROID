package com.aftertrace.app.data.repository

import com.aftertrace.app.core.common.AppFailure
import com.aftertrace.app.data.remote.AftertraceApi
import com.aftertrace.app.data.remote.dto.DeleteAccountDto
import com.aftertrace.app.data.remote.dto.LoginRequest
import com.aftertrace.app.data.remote.dto.LogoutRequest
import com.aftertrace.app.data.remote.dto.RefreshRequest
import com.aftertrace.app.data.remote.dto.RegisterRequest
import com.aftertrace.app.data.remote.dto.TokenPairDto
import com.aftertrace.app.data.security.SecureStore
import com.aftertrace.app.domain.model.UserSession
import com.aftertrace.app.domain.repository.AuthRepository
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import retrofit2.Response

@Singleton
class AuthRepositoryImpl @Inject constructor(
    private val api: AftertraceApi,
    private val secureStore: SecureStore,
    private val io: CoroutineDispatcher,
) : AuthRepository {

    private val _session = MutableStateFlow(currentSession())
    override val session: Flow<UserSession?> = _session.asStateFlow()

    override suspend fun register(email: String, password: String, displayName: String): Result<UserSession> =
        withContext(io) {
            call { api.register(RegisterRequest(email.trim().lowercase(), password, displayName.trim())) }
        }

    override suspend fun login(email: String, password: String): Result<UserSession> = withContext(io) {
        call { api.login(LoginRequest(email.trim().lowercase(), password)) }
    }

    override suspend fun refreshSession(): Result<UserSession> = withContext(io) {
        val refresh = secureStore.refreshToken
            ?: return@withContext Result.failure(AppFailure.Unauthorised())
        call { api.refresh(RefreshRequest(refresh)) }
    }

    override suspend fun logout(allDevices: Boolean) = withContext(io) {
        val refresh = secureStore.refreshToken
        if (refresh != null) {
            runCatching { api.logout(LogoutRequest(refresh, allDevices)) }
        }
        secureStore.clearSession()
        _session.value = null
    }

    override suspend fun deleteAccount(password: String): Result<Unit> = withContext(io) {
        runCatching {
            val response = api.deleteAccount(DeleteAccountDto(password = password, confirm = "DELETE"))
            if (!response.isSuccessful) throw mapError(response)
            secureStore.wipe()
            _session.value = null
        }
    }

    override suspend fun exportData(): Result<String> = withContext(io) {
        runCatching {
            val response = api.export()
            val body = response.body()
            if (!response.isSuccessful || body == null) throw mapError(response)
            body.string()
        }
    }

    private fun call(block: suspend () -> Response<TokenPairDto>): Result<UserSession> = runCatching {
        val response = block()
        val body = response.body()
        if (!response.isSuccessful || body == null) throw mapError(response)
        persist(body)
    }.recoverCatching { error ->
        throw when (error) {
            is UnknownHostException, is SocketTimeoutException, is IOException -> AppFailure.Network()
            else -> error
        }
    }

    private fun persist(dto: TokenPairDto): UserSession {
        secureStore.saveSession(
            access = dto.accessToken,
            refresh = dto.refreshToken,
            expiresAt = dto.expiresAt,
            userId = dto.user.id,
            email = dto.user.email,
            displayName = dto.user.displayName,
        )
        val session = UserSession(
            userId = dto.user.id,
            email = dto.user.email,
            displayName = dto.user.displayName,
            accessToken = dto.accessToken,
            refreshToken = dto.refreshToken,
            expiresAtEpochSeconds = runCatching { Instant.parse(dto.expiresAt).epochSecond }
                .getOrDefault(System.currentTimeMillis() / 1000 + 1800),
        )
        _session.value = session
        return session
    }

    private fun currentSession(): UserSession? {
        if (!secureStore.hasSession) return null
        return UserSession(
            userId = secureStore.userId.orEmpty(),
            email = secureStore.email.orEmpty(),
            displayName = secureStore.displayName.orEmpty(),
            accessToken = secureStore.accessToken.orEmpty(),
            refreshToken = secureStore.refreshToken.orEmpty(),
            expiresAtEpochSeconds = 0,
        )
    }

    private fun mapError(response: Response<*>): AppFailure = when (response.code()) {
        401, 403 -> AppFailure.Unauthorised()
        409 -> AppFailure.InvalidInput("An account with this email already exists.")
        422 -> AppFailure.InvalidInput("Check your email and password (10+ characters, letters and numbers).")
        429 -> AppFailure.InvalidInput("Too many attempts. Try again in a few minutes.")
        else -> AppFailure.Server(response.code())
    }
}
