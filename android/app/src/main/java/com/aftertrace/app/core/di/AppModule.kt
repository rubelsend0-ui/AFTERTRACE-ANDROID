package com.aftertrace.app.core.di

import android.content.Context
import androidx.room.Room
import com.aftertrace.app.data.ai.AiProviderFactory
import com.aftertrace.app.data.local.AftertraceDatabase
import com.aftertrace.app.data.local.dao.CollectionDao
import com.aftertrace.app.data.local.dao.MemoryDao
import com.aftertrace.app.data.local.dao.RecentSearchDao
import com.aftertrace.app.data.local.dao.SyncQueueDao
import com.aftertrace.app.data.local.dao.TagDao
import com.aftertrace.app.data.remote.AftertraceApi
import com.aftertrace.app.data.remote.AuthInterceptor
import com.aftertrace.app.data.remote.BaseUrlInterceptor
import com.aftertrace.app.data.remote.TokenAuthenticator
import com.aftertrace.app.data.security.SecureStore
import com.aftertrace.app.data.security.VaultCipher
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import okhttp3.MediaType.Companion.toMediaType
import java.util.concurrent.TimeUnit

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
        coerceInputValues = true
    }

    @Provides
    fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.IO

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AftertraceDatabase =
        Room.databaseBuilder(context, AftertraceDatabase::class.java, AftertraceDatabase.NAME)
            .fallbackToDestructiveMigrationOnDowngrade()
            .build()

    @Provides fun provideMemoryDao(db: AftertraceDatabase): MemoryDao = db.memoryDao()
    @Provides fun provideTagDao(db: AftertraceDatabase): TagDao = db.tagDao()
    @Provides fun provideCollectionDao(db: AftertraceDatabase): CollectionDao = db.collectionDao()
    @Provides fun provideSyncQueueDao(db: AftertraceDatabase): SyncQueueDao = db.syncQueueDao()
    @Provides fun provideRecentSearchDao(db: AftertraceDatabase): RecentSearchDao = db.recentSearchDao()

    @Provides
    @Singleton
    fun provideSecureStore(@ApplicationContext context: Context): SecureStore = SecureStore(context)

    @Provides
    @Singleton
    fun provideVaultCipher(secureStore: SecureStore): VaultCipher = VaultCipher(secureStore)

    @Provides
    @Singleton
    fun provideAiProviderFactory(secureStore: SecureStore, json: Json): AiProviderFactory =
        AiProviderFactory(secureStore, json)

    @Provides
    @Singleton
    fun provideOkHttpClient(
        authInterceptor: AuthInterceptor,
        tokenAuthenticator: TokenAuthenticator,
        baseUrlInterceptor: BaseUrlInterceptor,
    ): OkHttpClient {
        val logging = HttpLoggingInterceptor().apply {
            // Bodies may contain personal content, so only metadata is logged,
            // and only in debug builds.
            level = if (com.aftertrace.app.BuildConfig.DEBUG) {
                HttpLoggingInterceptor.Level.BASIC
            } else {
                HttpLoggingInterceptor.Level.NONE
            }
            redactHeader("Authorization")
        }
        return OkHttpClient.Builder()
            .addInterceptor(baseUrlInterceptor)
            .addInterceptor(authInterceptor)
            .authenticator(tokenAuthenticator)
            .addInterceptor(logging)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    @Provides
    @Singleton
    fun provideRetrofit(client: OkHttpClient, json: Json): Retrofit =
        Retrofit.Builder()
            .baseUrl(com.aftertrace.app.data.remote.ServerConfig.PLACEHOLDER)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()

    @Provides
    @Singleton
    fun provideApi(retrofit: Retrofit): AftertraceApi = retrofit.create(AftertraceApi::class.java)
}
