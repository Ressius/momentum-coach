package com.momentum.coach.data.health

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.Mass
import com.momentum.coach.domain.model.DailyHealthSnapshot
import com.momentum.coach.domain.model.ExerciseLogSummary
import com.momentum.coach.domain.model.HealthConnectAvailability
import com.momentum.coach.domain.model.HealthDashboardSummary
import com.momentum.coach.domain.model.HealthPermissionState
import com.momentum.coach.domain.model.WeightSample
import com.momentum.coach.domain.usecase.ComputeHealthSummaryUseCase
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Period
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.roundToInt

/**
 * Full Health Connect SDK 1.1.0 wrapper for Pixel 10 (Android 16).
 * Reads Pixel Watch / Fitbit telemetry and smart scale weigh-ins, and writes
 * completed guided workouts or manual weights back to Health Connect.
 */
class HealthConnectManager(private val context: Context) {

    val corePermissions: Set<String> = setOf(
        HealthPermission.getReadPermission(WeightRecord::class),
        HealthPermission.getWritePermission(WeightRecord::class),
        HealthPermission.getReadPermission(StepsRecord::class),
        HealthPermission.getReadPermission(HeartRateRecord::class),
        HealthPermission.getReadPermission(RestingHeartRateRecord::class),
        HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class),
        HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class),
        HealthPermission.getReadPermission(SleepSessionRecord::class),
        HealthPermission.getReadPermission(ExerciseSessionRecord::class),
        HealthPermission.getWritePermission(ExerciseSessionRecord::class),
    )

    val backgroundReadPermission: String = HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND

    fun checkAvailability(): HealthConnectAvailability {
        return when (HealthConnectClient.getSdkStatus(context)) {
            HealthConnectClient.SDK_AVAILABLE -> HealthConnectAvailability.AVAILABLE
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthConnectAvailability.UPDATE_REQUIRED
            else -> HealthConnectAvailability.UNAVAILABLE
        }
    }

    private fun getClientOrNull(): HealthConnectClient? {
        return if (checkAvailability() == HealthConnectAvailability.AVAILABLE) {
            HealthConnectClient.getOrCreate(context)
        } else {
            null
        }
    }

    suspend fun getPermissionState(): HealthPermissionState {
        val availability = checkAvailability()
        if (availability != HealthConnectAvailability.AVAILABLE) {
            return HealthPermissionState(
                availability = availability,
                requiredCount = corePermissions.size,
            )
        }

        val client = getClientOrNull() ?: return HealthPermissionState(availability = availability)
        val granted = runCatching {
            client.permissionController.getGrantedPermissions()
        }.getOrDefault(emptySet())

        val isBgSupported = runCatching {
            client.features.getFeatureStatus(
                HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND,
            ) == HealthConnectFeatures.FEATURE_STATUS_AVAILABLE
        }.getOrDefault(false)

        val readWeightGranted = HealthPermission.getReadPermission(WeightRecord::class) in granted
        val readStepsGranted = HealthPermission.getReadPermission(StepsRecord::class) in granted
        val coreGrantedCount = corePermissions.count { it in granted }

        return HealthPermissionState(
            availability = availability,
            grantedCount = coreGrantedCount,
            requiredCount = corePermissions.size,
            hasCorePermissions = readWeightGranted || readStepsGranted || coreGrantedCount >= 3,
            hasWriteWeightPermission = HealthPermission.getWritePermission(WeightRecord::class) in granted,
            hasWriteExercisePermission = HealthPermission.getWritePermission(ExerciseSessionRecord::class) in granted,
            hasBackgroundReadPermission = backgroundReadPermission in granted,
            isBackgroundReadSupported = isBgSupported,
        )
    }

    fun getPermissionsToRequest(includeBackground: Boolean = false): Set<String> {
        return if (includeBackground) {
            corePermissions + backgroundReadPermission
        } else {
            corePermissions
        }
    }

    fun createSettingsIntent(): Intent {
        return Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    /**
     * Reads the last [daysBack] days of health data from Health Connect, tolerating partial
     * permission grants gracefully so any granted metric syncs without failing others.
     */
    suspend fun readDashboardSummary(daysBack: Long = 21L): HealthDashboardSummary? {
        val client = getClientOrNull() ?: return null
        val granted = runCatching {
            client.permissionController.getGrantedPermissions()
        }.getOrDefault(emptySet())

        if (granted.isEmpty()) return null

        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val startDate = today.minusDays(daysBack - 1)
        val startInstant = startDate.atStartOfDay(zone).toInstant()
        val endInstant = Instant.now()
        val startLocalDateTime = startDate.atStartOfDay()
        val endLocalDateTime = LocalDateTime.now(zone).plusSeconds(1)

        // 1. Weights (smart scale + manual — read up to 90 days for longitudinal 2027 charts)
        val weightStartInstant = today.minusDays(89).atStartOfDay(zone).toInstant()
        val weightSamples = if (HealthPermission.getReadPermission(WeightRecord::class) in granted) {
            runCatching {
                client.readRecords(
                    ReadRecordsRequest(
                        recordType = WeightRecord::class,
                        timeRangeFilter = TimeRangeFilter.between(weightStartInstant, endInstant),
                    ),
                ).records.map { rec ->
                    val epoch = rec.time.toEpochMilli()
                    WeightSample(
                        epochMillis = epoch,
                        dateIso = ComputeHealthSummaryUseCase.epochToLocalDateIso(epoch, zone),
                        weightLbs = (rec.weight.inPounds * 10.0).roundToInt() / 10.0,
                        sourcePackage = rec.metadata.dataOrigin.packageName,
                    )
                }
            }.onFailure { Log.w(TAG, "Failed reading WeightRecord", it) }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        // 2. Daily aggregated steps & calories via aggregateGroupByPeriod (auto-deduplicated by Health Connect!)
        val stepsByDate = mutableMapOf<String, Long>()
        val activeCalByDate = mutableMapOf<String, Int>()
        val totalCalByDate = mutableMapOf<String, Int>()

        val metricsToAggregate = buildSet {
            if (HealthPermission.getReadPermission(StepsRecord::class) in granted) {
                add(StepsRecord.COUNT_TOTAL)
            }
            if (HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class) in granted) {
                add(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)
            }
            if (HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class) in granted) {
                add(TotalCaloriesBurnedRecord.ENERGY_TOTAL)
            }
        }

        if (metricsToAggregate.isNotEmpty()) {
            runCatching {
                val buckets = client.aggregateGroupByPeriod(
                    AggregateGroupByPeriodRequest(
                        metrics = metricsToAggregate,
                        timeRangeFilter = TimeRangeFilter.between(startLocalDateTime, endLocalDateTime),
                        timeRangeSlicer = Period.ofDays(1),
                    ),
                )
                for (bucket in buckets) {
                    val dateIso = bucket.startTime.toLocalDate().toString()
                    bucket.result[StepsRecord.COUNT_TOTAL]?.let { stepsByDate[dateIso] = it }
                    bucket.result[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.let {
                        activeCalByDate[dateIso] = it.inKilocalories.roundToInt()
                    }
                    bucket.result[TotalCaloriesBurnedRecord.ENERGY_TOTAL]?.let {
                        totalCalByDate[dateIso] = it.inKilocalories.roundToInt()
                    }
                }
            }.onFailure { Log.w(TAG, "Failed aggregating daily steps/calories", it) }
        }

        // 3. Resting Heart Rate
        val rhrByDate = mutableMapOf<String, Long>()
        if (HealthPermission.getReadPermission(RestingHeartRateRecord::class) in granted) {
            runCatching {
                client.readRecords(
                    ReadRecordsRequest(
                        recordType = RestingHeartRateRecord::class,
                        timeRangeFilter = TimeRangeFilter.between(startInstant, endInstant),
                    ),
                ).records.forEach { rec ->
                    val dateIso = ComputeHealthSummaryUseCase.epochToLocalDateIso(
                        rec.time.toEpochMilli(),
                        zone,
                    )
                    rhrByDate[dateIso] = rec.beatsPerMinute
                }
            }.onFailure { Log.w(TAG, "Failed reading RestingHeartRateRecord", it) }
        }

        // 4. Average Heart Rate per day
        val avgHrByDate = mutableMapOf<String, Long>()
        if (HealthPermission.getReadPermission(HeartRateRecord::class) in granted) {
            runCatching {
                val hrRecords = client.readRecords(
                    ReadRecordsRequest(
                        recordType = HeartRateRecord::class,
                        timeRangeFilter = TimeRangeFilter.between(
                            today.minusDays(13).atStartOfDay(zone).toInstant(),
                            endInstant,
                        ),
                    ),
                ).records
                hrRecords
                    .flatMap { it.samples }
                    .groupBy { sample ->
                        ComputeHealthSummaryUseCase.epochToLocalDateIso(sample.time.toEpochMilli(), zone)
                    }
                    .forEach { (dateIso, samples) ->
                        if (samples.isNotEmpty()) {
                            avgHrByDate[dateIso] = samples.map { it.beatsPerMinute }.average().toLong()
                        }
                    }
            }.onFailure { Log.w(TAG, "Failed reading HeartRateRecord", it) }
        }

        // 5. Sleep sessions (attributed to the wake-up date)
        val sleepMinutesByDate = mutableMapOf<String, Long>()
        if (HealthPermission.getReadPermission(SleepSessionRecord::class) in granted) {
            runCatching {
                client.readRecords(
                    ReadRecordsRequest(
                        recordType = SleepSessionRecord::class,
                        timeRangeFilter = TimeRangeFilter.between(startInstant, endInstant),
                    ),
                ).records.forEach { rec ->
                    val wakeDateIso = ComputeHealthSummaryUseCase.epochToLocalDateIso(
                        rec.endTime.toEpochMilli(),
                        zone,
                    )
                    val mins = Duration.between(rec.startTime, rec.endTime).toMinutes().coerceAtLeast(0L)
                    sleepMinutesByDate[wakeDateIso] = (sleepMinutesByDate[wakeDateIso] ?: 0L) + mins
                }
            }.onFailure { Log.w(TAG, "Failed reading SleepSessionRecord", it) }
        }

        // 6. Exercise sessions (Fitbit / Pixel Watch / Momentum)
        val rawSessions = if (HealthPermission.getReadPermission(ExerciseSessionRecord::class) in granted) {
            runCatching {
                client.readRecords(
                    ReadRecordsRequest(
                        recordType = ExerciseSessionRecord::class,
                        timeRangeFilter = TimeRangeFilter.between(startInstant, endInstant),
                    ),
                ).records.map { rec ->
                    val durationMins = Duration.between(rec.startTime, rec.endTime)
                        .toMinutes()
                        .toInt()
                        .coerceAtLeast(1)
                    val pkg = rec.metadata.dataOrigin.packageName
                    ExerciseLogSummary(
                        id = rec.metadata.id,
                        title = rec.title?.takeIf { it.isNotBlank() }
                            ?: exerciseTypeLabel(rec.exerciseType),
                        exerciseTypeName = exerciseTypeLabel(rec.exerciseType),
                        startEpochMillis = rec.startTime.toEpochMilli(),
                        endEpochMillis = rec.endTime.toEpochMilli(),
                        durationMinutes = durationMins,
                        sourcePackage = pkg,
                        isFromMomentum = pkg == context.packageName,
                    )
                }
            }.onFailure { Log.w(TAG, "Failed reading ExerciseSessionRecord", it) }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        val dedupedSessions = ComputeHealthSummaryUseCase.deduplicateSessions(rawSessions)
        val sessionsByDate = dedupedSessions.groupBy {
            ComputeHealthSummaryUseCase.epochToLocalDateIso(it.startEpochMillis, zone)
        }
        val latestWeightByDate = weightSamples
            .groupBy { it.dateIso }
            .mapValues { (_, list) -> list.maxBy { it.epochMillis }.weightLbs }

        val dailySnapshots = (0L until daysBack).map { offset ->
            val dateIso = today.minusDays(offset).toString()
            val daySessions = sessionsByDate[dateIso].orEmpty()
            DailyHealthSnapshot(
                dateIso = dateIso,
                weightLbs = latestWeightByDate[dateIso],
                steps = stepsByDate[dateIso] ?: 0L,
                activeCaloriesKcal = activeCalByDate[dateIso] ?: 0,
                totalCaloriesKcal = totalCalByDate[dateIso] ?: 0,
                restingHeartRateBpm = rhrByDate[dateIso],
                averageHeartRateBpm = avgHrByDate[dateIso],
                sleepDurationMinutes = sleepMinutesByDate[dateIso] ?: 0L,
                exerciseMinutes = daySessions.sumOf { it.durationMinutes },
                exerciseSessionsCount = daySessions.size,
            )
        }

        return ComputeHealthSummaryUseCase.computeSummary(
            weightSamples = weightSamples,
            dailySnapshots = dailySnapshots,
            rawSessions = rawSessions,
            referenceDate = today,
            syncedAtEpochMillis = System.currentTimeMillis(),
            zoneId = zone,
        )
    }

    suspend fun writeWeight(weightLbs: Double, at: ZonedDateTime = ZonedDateTime.now()): Boolean {
        val client = getClientOrNull() ?: return false
        return runCatching {
            val granted = client.permissionController.getGrantedPermissions()
            if (HealthPermission.getWritePermission(WeightRecord::class) !in granted) {
                return false
            }
            val record = WeightRecord(
                time = at.toInstant(),
                zoneOffset = at.offset,
                weight = Mass.pounds(weightLbs),
                metadata = Metadata.manualEntry(),
            )
            client.insertRecords(listOf(record))
            true
        }.onFailure { Log.w(TAG, "Failed writing WeightRecord to Health Connect", it) }
            .getOrDefault(false)
    }

    suspend fun writeExerciseSession(
        title: String,
        exerciseType: Int = ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING,
        start: ZonedDateTime,
        end: ZonedDateTime,
        notes: String? = null,
    ): Boolean {
        val client = getClientOrNull() ?: return false
        return runCatching {
            val granted = client.permissionController.getGrantedPermissions()
            if (HealthPermission.getWritePermission(ExerciseSessionRecord::class) !in granted) {
                return false
            }
            val record = ExerciseSessionRecord(
                startTime = start.toInstant(),
                startZoneOffset = start.offset,
                endTime = end.toInstant(),
                endZoneOffset = end.offset,
                metadata = Metadata.manualEntry(),
                exerciseType = exerciseType,
                title = title,
                notes = notes,
            )
            client.insertRecords(listOf(record))
            true
        }.onFailure { Log.w(TAG, "Failed writing ExerciseSessionRecord to Health Connect", it) }
            .getOrDefault(false)
    }

    private fun exerciseTypeLabel(type: Int): String = when (type) {
        ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> "Marche"
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING -> "Course"
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL -> "Tapis roulant"
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING -> "Vélo"
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY -> "Vélo stationnaire"
        ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING -> "Musculation"
        ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING -> "Haltères / Charges"
        ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING -> "HIIT"
        ExerciseSessionRecord.EXERCISE_TYPE_HIKING -> "Randonnée"
        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL,
        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER -> "Natation"
        ExerciseSessionRecord.EXERCISE_TYPE_ELLIPTICAL -> "Elliptique"
        ExerciseSessionRecord.EXERCISE_TYPE_ROWING_MACHINE -> "Rameur"
        ExerciseSessionRecord.EXERCISE_TYPE_YOGA -> "Yoga / Mobilité"
        ExerciseSessionRecord.EXERCISE_TYPE_CALISTHENICS -> "Poids du corps"
        else -> "Entraînement"
    }

    companion object {
        private const val TAG = "HealthConnectManager"
    }
}
