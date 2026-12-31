package com.momentum.coach.domain.model

import kotlinx.serialization.Serializable

enum class HealthConnectAvailability(val label: String) {
    AVAILABLE("Health Connect disponible"),
    UPDATE_REQUIRED("Mise à jour Health Connect requise"),
    UNAVAILABLE("Health Connect indisponible sur cet appareil"),
}

data class HealthPermissionState(
    val availability: HealthConnectAvailability = HealthConnectAvailability.AVAILABLE,
    val grantedCount: Int = 0,
    val requiredCount: Int = 0,
    val hasCorePermissions: Boolean = false,
    val hasWriteWeightPermission: Boolean = false,
    val hasWriteExercisePermission: Boolean = false,
    val hasBackgroundReadPermission: Boolean = false,
    val isBackgroundReadSupported: Boolean = false,
)

@Serializable
enum class RecoveryStatus(val label: String, val guidance: String) {
    OPTIMAL(
        label = "Récupération optimale",
        guidance = "Bonne énergie — idéal pour progresser en charge ou en intensité.",
    ),
    MODERATE(
        label = "Récupération modérée",
        guidance = "Reste sur le volume prévu sans forcer jusqu'à l'échec.",
    ),
    LOW(
        label = "Fatigue détectée",
        guidance = "Privilégie faible impact, marche zone 2 ou mobilité aujourd'hui.",
    ),
}

@Serializable
data class WeightSample(
    val epochMillis: Long,
    val dateIso: String,
    val weightLbs: Double,
    val sourcePackage: String = "",
)

@Serializable
data class ExerciseLogSummary(
    val id: String,
    val title: String,
    val exerciseTypeName: String,
    val startEpochMillis: Long,
    val endEpochMillis: Long,
    val durationMinutes: Int,
    val sourcePackage: String,
    val isFromMomentum: Boolean,
)

@Serializable
data class DailyHealthSnapshot(
    val dateIso: String,
    val weightLbs: Double? = null,
    val steps: Long = 0L,
    val activeCaloriesKcal: Int = 0,
    val totalCaloriesKcal: Int = 0,
    val restingHeartRateBpm: Long? = null,
    val averageHeartRateBpm: Long? = null,
    val sleepDurationMinutes: Long = 0L,
    val exerciseMinutes: Int = 0,
    val exerciseSessionsCount: Int = 0,
)

@Serializable
data class HealthDashboardSummary(
    val latestWeightLbs: Double? = null,
    val latestWeightSource: String? = null,
    val latestWeightDateIso: String? = null,
    val rolling7DayWeightLbs: Double? = null,
    val previous7DayWeightLbs: Double? = null,
    val weeklyWeightTrendLbs: Double? = null,
    val todaySteps: Long = 0L,
    val avg7DaySteps: Long = 0L,
    val todayActiveCaloriesKcal: Int = 0,
    val todayTotalCaloriesKcal: Int = 0,
    val avg7DayTotalCaloriesKcal: Int = 0,
    val lastNightSleepMinutes: Long = 0L,
    val avg7DaySleepMinutes: Long = 0L,
    val latestRestingHeartRateBpm: Long? = null,
    val recoveryScore: Int = 75,
    val recoveryStatus: RecoveryStatus = RecoveryStatus.OPTIMAL,
    val weeklyWorkoutsCompleted: Int = 0,
    val recentSessions: List<ExerciseLogSummary> = emptyList(),
    val dailyHistory: List<DailyHealthSnapshot> = emptyList(),
    val weightHistory: List<WeightSample> = emptyList(),
    val lastSyncEpochMillis: Long? = null,
)
