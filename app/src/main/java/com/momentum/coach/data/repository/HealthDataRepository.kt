package com.momentum.coach.data.repository

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.momentum.coach.data.firebase.MomentumFirebaseProvider
import com.momentum.coach.data.health.HealthConnectManager
import com.momentum.coach.domain.model.HealthDashboardSummary
import com.momentum.coach.domain.model.HealthPermissionState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.healthCacheDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "momentum_health_cache",
)

/**
 * Offline-first repository combining Health Connect live telemetry, local DataStore cache,
 * Cloud Firestore mirroring, and automatic smart-scale weight propagation to UserProfile.
 */
class HealthDataRepository(
    private val context: Context,
    val healthConnectManager: HealthConnectManager,
    private val userProfileRepository: UserProfileRepository,
    private val firebaseProvider: MomentumFirebaseProvider,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val _permissionState = MutableStateFlow(HealthPermissionState())
    val permissionState: StateFlow<HealthPermissionState> = _permissionState.asStateFlow()

    val healthSummary: Flow<HealthDashboardSummary> = context.healthCacheDataStore.data
        .catch { emit(androidx.datastore.preferences.core.emptyPreferences()) }
        .map { prefs ->
            val raw = prefs[HEALTH_SUMMARY_JSON_KEY]
            if (raw.isNullOrBlank()) {
                HealthDashboardSummary()
            } else {
                runCatching { json.decodeFromString<HealthDashboardSummary>(raw) }
                    .getOrDefault(HealthDashboardSummary())
            }
        }

    suspend fun refreshPermissionState(): HealthPermissionState {
        val state = healthConnectManager.getPermissionState()
        _permissionState.value = state
        return state
    }

    suspend fun syncFromHealthConnect(): HealthDashboardSummary? {
        val permState = refreshPermissionState()
        if (!permState.hasCorePermissions) return null

        val fresh = healthConnectManager.readDashboardSummary(daysBack = 21L) ?: return null
        val serialized = json.encodeToString(fresh)

        context.healthCacheDataStore.edit { prefs ->
            prefs[HEALTH_SUMMARY_JSON_KEY] = serialized
        }

        // Propagate latest smart-scale weight automatically into UserProfile
        fresh.latestWeightLbs?.let { scaleWeight ->
            val currentProfile = userProfileRepository.userProfile.first()
            if (kotlin.math.abs(currentProfile.currentWeightLbs - scaleWeight) >= 0.05) {
                userProfileRepository.saveProfile(
                    currentProfile.copy(currentWeightLbs = scaleWeight),
                )
            }
        }

        mirrorToFirestore(fresh, serialized)
        return fresh
    }

    suspend fun recordManualWeight(weightLbs: Double) {
        val currentProfile = userProfileRepository.userProfile.first()
        userProfileRepository.saveProfile(currentProfile.copy(currentWeightLbs = weightLbs))

        // Write to Health Connect when permission is granted, then refresh summary
        val written = healthConnectManager.writeWeight(weightLbs)
        if (written) {
            syncFromHealthConnect()
        }
    }

    private suspend fun mirrorToFirestore(summary: HealthDashboardSummary, serializedJson: String) {
        val db = firebaseProvider.firestore ?: return
        val uid = firebaseProvider.ensureSignedIn() ?: return

        try {
            val summaryDoc = mapOf(
                "latestWeightLbs" to summary.latestWeightLbs,
                "rolling7DayWeightLbs" to summary.rolling7DayWeightLbs,
                "weeklyWeightTrendLbs" to summary.weeklyWeightTrendLbs,
                "todaySteps" to summary.todaySteps,
                "avg7DaySteps" to summary.avg7DaySteps,
                "todayTotalCaloriesKcal" to summary.todayTotalCaloriesKcal,
                "avg7DayTotalCaloriesKcal" to summary.avg7DayTotalCaloriesKcal,
                "lastNightSleepMinutes" to summary.lastNightSleepMinutes,
                "latestRestingHeartRateBpm" to summary.latestRestingHeartRateBpm,
                "recoveryScore" to summary.recoveryScore,
                "recoveryStatus" to summary.recoveryStatus.name,
                "weeklyWorkoutsCompleted" to summary.weeklyWorkoutsCompleted,
                "lastSyncEpochMillis" to summary.lastSyncEpochMillis,
                "payloadJson" to serializedJson,
            )

            db.collection("users")
                .document(uid)
                .collection("health")
                .document("summary")
                .set(summaryDoc)
                .await()

            // Mirror the last 7 daily snapshots for longitudinal trend backup
            summary.dailyHistory.take(7).forEach { day ->
                db.collection("users")
                    .document(uid)
                    .collection("health_daily")
                    .document(day.dateIso)
                    .set(
                        mapOf(
                            "dateIso" to day.dateIso,
                            "weightLbs" to day.weightLbs,
                            "steps" to day.steps,
                            "activeCaloriesKcal" to day.activeCaloriesKcal,
                            "totalCaloriesKcal" to day.totalCaloriesKcal,
                            "restingHeartRateBpm" to day.restingHeartRateBpm,
                            "sleepDurationMinutes" to day.sleepDurationMinutes,
                            "exerciseMinutes" to day.exerciseMinutes,
                            "exerciseSessionsCount" to day.exerciseSessionsCount,
                        ),
                    )
                    .await()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Firestore health mirror deferred/offline", e)
        }
    }

    companion object {
        private const val TAG = "HealthDataRepository"
        private val HEALTH_SUMMARY_JSON_KEY = stringPreferencesKey("health_summary_json")
    }
}
