package com.aftertrace.app.core

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.aftertrace.app.data.prefs.UserPreferences
import com.aftertrace.app.data.sync.SyncScheduler
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Application entry point.
 *
 * Responsibilities are deliberately small: build WorkManager (Hilt needs the
 * factory), and warm the two pieces of state that must exist before the first
 * screen renders — the configured server URL and the sync schedule.
 */
@HiltAndroidApp
class AftertraceApplication : Application(), Configuration.Provider {

    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var preferences: UserPreferences
    @Inject lateinit var syncScheduler: SyncScheduler

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .setMinimumLoggingLevel(if (BuildConfigCompat.isDebug) android.util.Log.DEBUG else android.util.Log.WARN)
            .build()

    override fun onCreate() {
        super.onCreate()
        appScope.launch {
            preferences.serverUrl.collect { url ->
                com.aftertrace.app.data.remote.ServerConfig.baseUrl = url
            }
        }
        syncScheduler.ensureScheduled()
    }
}

/** Small indirection so unit tests never touch android.os.Build. */
object BuildConfigCompat {
    val isDebug: Boolean = com.aftertrace.app.BuildConfig.DEBUG
}
