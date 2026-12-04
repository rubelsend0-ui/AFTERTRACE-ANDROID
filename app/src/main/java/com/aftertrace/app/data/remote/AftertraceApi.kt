package com.aftertrace.app.data.remote

import com.aftertrace.app.data.remote.dto.*
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/** REST contract. Base URL is injected at runtime by [BaseUrlInterceptor]. */
interface AftertraceApi {

    @POST("api/v1/auth/register")
    suspend fun register(@Body body: RegisterRequest): Response<TokenPairDto>

    @POST("api/v1/auth/login")
    suspend fun login(@Body body: LoginRequest): Response<TokenPairDto>

    @POST("api/v1/auth/refresh")
    suspend fun refresh(@Body body: RefreshRequest): Response<TokenPairDto>

    @POST("api/v1/auth/logout")
    suspend fun logout(@Body body: LogoutRequest): Response<Unit>

    @GET("api/v1/auth/me")
    suspend fun me(): Response<UserDto>

    @GET("api/v1/memories")
    suspend fun memories(
        @Query("limit") limit: Int = 30,
        @Query("offset") offset: Int = 0,
        @Query("category") category: String? = null,
        @Query("include_private") includePrivate: Boolean = false,
    ): Response<MemoryListDto>

    @POST("api/v1/memories")
    suspend fun createMemory(@Body body: MemoryCreateDto): Response<MemoryDto>

    @PATCH("api/v1/memories/{id}")
    suspend fun updateMemory(@Path("id") id: String, @Body body: MemoryUpdateDto): Response<MemoryDto>

    @DELETE("api/v1/memories/{id}")
    suspend fun deleteMemory(@Path("id") id: String, @Query("hard") hard: Boolean = false): Response<Unit>

    @POST("api/v1/search")
    suspend fun search(@Body body: SearchRequestDto): Response<SearchResponseDto>

    @GET("api/v1/search/suggestions")
    suspend fun suggestions(@Query("q") prefix: String): Response<List<String>>

    @POST("api/v1/sync/push")
    suspend fun push(@Body body: SyncPushRequestDto): Response<SyncPushResponseDto>

    @GET("api/v1/sync/pull")
    suspend fun pull(
        @Query("since") since: String? = null,
        @Query("limit") limit: Int = 100,
    ): Response<SyncPullResponseDto>

    @POST("api/v1/ai/summarize")
    suspend fun summarize(@Body body: SummarizeRequestDto): Response<SummarizeResponseDto>

    @POST("api/v1/ai/categorize")
    suspend fun categorize(@Body body: CategorizeRequestDto): Response<CategorizeResponseDto>

    @GET("api/v1/ai/status")
    suspend fun aiStatus(): Response<AiStatusDto>

    @GET("api/v1/settings")
    suspend fun settings(): Response<SettingsDto>

    @PATCH("api/v1/settings")
    suspend fun updateSettings(@Body body: SettingsDto): Response<SettingsDto>

    @GET("api/v1/settings/ai")
    suspend fun aiConfig(): Response<AiConfigDto>

    @PATCH("api/v1/settings/ai")
    suspend fun updateAiConfig(@Body body: AiConfigUpdateDto): Response<Unit>

    @GET("api/v1/account/export")
    suspend fun export(): Response<okhttp3.ResponseBody>

    @DELETE("api/v1/account")
    suspend fun deleteAccount(@Body body: DeleteAccountDto): Response<Unit>

    @GET("health")
    suspend fun health(): Response<Unit>
}
