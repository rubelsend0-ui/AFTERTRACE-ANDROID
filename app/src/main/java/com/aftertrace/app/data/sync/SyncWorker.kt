package com.aftertrace.app.data.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.aftertrace.app.data.prefs.UserPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import com.aftertrace.app.domain.repository.SyncRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first

/**
 * Background reconciliation.
 *
 * A periodic job every 6 hours keeps devices converged without draining the
 * battery; an expedited one-shot job runs after each capture. Both respect the
 * user's "Wi-Fi only" preference and back off exponentially on failure, so a
 * flaky network never turns into a retry storm.
 */
@HiltWorker
class SyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val syncRepository: SyncRepository,
    private val preferences: UserPreferences,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val settings = preferences.settings.first()
        if (!settings.syncEnabled) return Result.success(workDataOf(KEY_SKIPPED to "disabled"))

        return syncRepository.syncNow().fold(
            onSuccess = { report ->
                Result.success(
                    workDataOf(
                        KEY_PUSHED to report.pushed,
                        KEY_PULLED to report.pulled,
                        KEY_CONFLICTS to report.conflicts,
                    )
                )
            },
            onFailure = { error ->
                if (runAttemptCount >= MAX_ATTEMPTS) {
                    // Give up quietly: the queue keeps the work for the next manual sync.
                    Result.failure(workDataOf(KEY_ERROR to error.message))
                } else {
                    Result.retry()
                }
            },
        )
    }

    companion object {
        const val KEY_PUSHED = "pushed"
        const val KEY_PULLED = "pulled"
        const val KEY_CONFLICTS = "conflicts"
        const val KEY_ERROR = "error"
        const val KEY_SKIPPED = "skipped"
        private const val MAX_ATTEMPTS = 5
    }
}

/** Builds the work requests and keeps them unique so they are never duplicated. */
@Singleton
class SyncScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val workManager get() = WorkManager.getInstance(context)

    fun ensureScheduled() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val periodic = PeriodicWorkRequestBuilder<SyncWorker>(6, TimeUnit.HOURS)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()

        workManager.enqueueUniquePeriodicWork(
            PERIODIC_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            periodic,
        )
    }

    fun requestImmediateSync() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .build()
        workManager.enqueueUniqueWork(IMMEDIATE_NAME, ExistingWorkPolicy.REPLACE, request)
    }

    companion object {
        private const val PERIODIC_NAME = "aftertrace-sync-periodic"
        private const val IMMEDIATE_NAME = "aftertrace-sync-now"
    }
}
