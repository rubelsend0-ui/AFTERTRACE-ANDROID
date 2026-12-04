package com.aftertrace.app.core.di

import com.aftertrace.app.data.repository.AuthRepositoryImpl
import com.aftertrace.app.data.repository.CollectionRepositoryImpl
import com.aftertrace.app.data.repository.MemoryRepositoryImpl
import com.aftertrace.app.data.repository.SearchRepositoryImpl
import com.aftertrace.app.data.repository.SettingsRepositoryImpl
import com.aftertrace.app.data.repository.SyncRepositoryImpl
import com.aftertrace.app.data.repository.TagRepositoryImpl
import com.aftertrace.app.domain.repository.AuthRepository
import com.aftertrace.app.domain.repository.CollectionRepository
import com.aftertrace.app.domain.repository.MemoryRepository
import com.aftertrace.app.domain.repository.SearchRepository
import com.aftertrace.app.domain.repository.SettingsRepository
import com.aftertrace.app.domain.repository.SyncRepository
import com.aftertrace.app.domain.repository.TagRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Binds every repository interface to its single production implementation. */
@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    abstract fun bindMemoryRepository(impl: MemoryRepositoryImpl): MemoryRepository

    @Binds
    abstract fun bindSearchRepository(impl: SearchRepositoryImpl): SearchRepository

    @Binds
    abstract fun bindCollectionRepository(impl: CollectionRepositoryImpl): CollectionRepository

    @Binds
    abstract fun bindTagRepository(impl: TagRepositoryImpl): TagRepository

    @Binds
    abstract fun bindAuthRepository(impl: AuthRepositoryImpl): AuthRepository

    @Binds
    abstract fun bindSettingsRepository(impl: SettingsRepositoryImpl): SettingsRepository

    @Binds
    abstract fun bindSyncRepository(impl: SyncRepositoryImpl): SyncRepository
}
