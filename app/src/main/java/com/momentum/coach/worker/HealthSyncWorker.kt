package com.momentum.coach.worker

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.momentum.coach.MomentumApplication
import java.util.concurrent.TimeUnit

/**
 * Periodic background worker that synchronizes Health Connect metrics (smart scale weight,
 * Pixel Watch / Fitbit steps, sleep, resting HR, calories, sessions) into local cache
 * and Cloud Firestore when background read permission is granted.
 */
class HealthSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? MomentumApplication ?: return Result.failure()
        val healthRepo = app.container.healthDataRepository

        return try {
            val permissions = healthRepo.refreshPermissionState()
            if (!permissions.hasCorePermissions || !permissions.hasBackgroundReadPermission) {
                Log.i(TAG, "Background Health Connect sync skipped: permission not yet granted")
                return Result.success()
            }

            healthRepo.syncFromHealthConnect()
            Log.i(TAG, "Background Health Connect sync completed")
            Result.success()
        } catch (e: Exception) {
            Log.w(TAG, "Background Health Connect sync failed; will retry", e)
            Result.retry()
        }
    }

    companion object {
        private const val TAG = "HealthSyncWorker"
        private const val UNIQUE_WORK_NAME = "momentum_periodic_health_sync"

        fun schedulePeriodicSync(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiresBatteryNotLow(true)
                .build()

            val request = PeriodicWorkRequestBuilder<HealthSyncWorker>(
                repeatInterval = 6,
                repeatIntervalTimeUnit = TimeUnit.HOURS,
            )
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
    }
}
