package com.momentum.coach.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.momentum.coach.MainActivity
import com.momentum.coach.MomentumApplication
import com.momentum.coach.R
import com.momentum.coach.domain.usecase.ReminderDecisionUseCase
import com.momentum.coach.domain.usecase.ReminderType
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first

/**
 * Lightweight periodic worker checking whether a non-intrusive coaching reminder
 * (Sunday evening weekly review or incomplete active workout day nudge) should be posted.
 */
class CoachingReminderWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? MomentumApplication ?: return Result.failure()

        val hasNotificationPermission = ContextCompat.checkSelfPermission(
            applicationContext,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasNotificationPermission) {
            return Result.success()
        }

        return try {
            val profile = app.container.userProfileRepository.userProfile.first()
            val activePlan = app.container.trainingPlanRepository.activePlan.first()
            val prefs = applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val now = LocalDateTime.now()
            val todayIso = now.toLocalDate().toString()

            val reminder = ReminderDecisionUseCase.evaluate(
                profile = profile,
                activePlan = activePlan,
                now = now,
                lastWeeklyReviewDateIso = prefs.getString(KEY_LAST_WEEKLY_REVIEW, null),
                lastDailyWorkoutDateIso = prefs.getString(KEY_LAST_DAILY_WORKOUT, null),
            ) ?: return Result.success()

            ensureChannel(applicationContext)
            postNotification(applicationContext, reminder.notificationId, reminder.title, reminder.body)

            val editor = prefs.edit()
            when (reminder.type) {
                ReminderType.WEEKLY_REVIEW -> editor.putString(KEY_LAST_WEEKLY_REVIEW, todayIso)
                ReminderType.DAILY_WORKOUT -> editor.putString(KEY_LAST_DAILY_WORKOUT, todayIso)
            }
            editor.apply()

            Log.i(TAG, "Posted coaching reminder: ${reminder.type}")
            Result.success()
        } catch (e: Exception) {
            Log.w(TAG, "CoachingReminderWorker failed", e)
            Result.success()
        }
    }

    private fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Rappels Coach Momentum",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Bilan hebdomadaire du dimanche soir et rappels doux de séance"
        }
        manager.createNotificationChannel(channel)
    }

    private fun postNotification(
        context: Context,
        notificationId: Int,
        title: String,
        body: String,
    ) {
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(notificationId, notification)
    }

    companion object {
        private const val TAG = "CoachingReminderWorker"
        private const val UNIQUE_WORK_NAME = "momentum_coaching_reminders"
        private const val CHANNEL_ID = "momentum_coaching_reminders"
        private const val PREFS_NAME = "momentum_reminder_state"
        private const val KEY_LAST_WEEKLY_REVIEW = "last_weekly_review_date"
        private const val KEY_LAST_DAILY_WORKOUT = "last_daily_workout_date"

        fun schedulePeriodicReminders(context: Context) {
            val request = PeriodicWorkRequestBuilder<CoachingReminderWorker>(
                repeatInterval = 3,
                repeatIntervalTimeUnit = TimeUnit.HOURS,
            ).build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
    }
}
