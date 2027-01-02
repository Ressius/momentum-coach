package com.momentum.coach.data.repository

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.momentum.coach.data.ai.GeminiCoachService
import com.momentum.coach.data.firebase.MomentumFirebaseProvider
import com.momentum.coach.domain.model.CoachChatMessage
import com.momentum.coach.domain.model.HealthDashboardSummary
import com.momentum.coach.domain.model.TrainingEnvironment
import com.momentum.coach.domain.model.TrajectorySummary
import com.momentum.coach.domain.model.UserProfile
import com.momentum.coach.domain.model.WeeklyTrainingPlan
import java.util.UUID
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

private val Context.planStore: DataStore<Preferences> by preferencesDataStore(
    name = "momentum_plan_store",
)

/**
 * Offline-first repository for the adaptive weekly training plan and Gemini coach chat history.
 * Persists immediately to local Jetpack DataStore and mirrors plans to Cloud Firestore.
 */
class TrainingPlanRepository(
    private val context: Context,
    private val geminiCoachService: GeminiCoachService,
    private val firebaseProvider: MomentumFirebaseProvider,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val _streamingAssistantText = MutableStateFlow<String?>(null)
    val streamingAssistantText: StateFlow<String?> = _streamingAssistantText.asStateFlow()

    val isCloudGeminiAvailable: Boolean
        get() = geminiCoachService.isCloudGeminiAvailable

    val activePlan: Flow<WeeklyTrainingPlan?> = context.planStore.data
        .catch { emit(androidx.datastore.preferences.core.emptyPreferences()) }
        .map { prefs ->
            val raw = prefs[ACTIVE_PLAN_JSON_KEY]
            if (raw.isNullOrBlank()) {
                null
            } else {
                runCatching { json.decodeFromString<WeeklyTrainingPlan>(raw) }.getOrNull()
            }
        }

    val chatMessages: Flow<List<CoachChatMessage>> = context.planStore.data
        .catch { emit(androidx.datastore.preferences.core.emptyPreferences()) }
        .map { prefs ->
            val raw = prefs[CHAT_HISTORY_JSON_KEY]
            if (raw.isNullOrBlank()) {
                emptyList()
            } else {
                runCatching { json.decodeFromString<List<CoachChatMessage>>(raw) }.getOrDefault(emptyList())
            }
        }

    suspend fun generateWeeklyPlan(
        profile: UserProfile,
        health: HealthDashboardSummary,
        trajectory: TrajectorySummary,
        advanceWeek: Boolean = false,
        weekNote: String = "",
    ): WeeklyTrainingPlan {
        val current = activePlan.first()
        val nextWeekNumber = when {
            current == null -> 1
            advanceWeek -> current.weekNumber + 1
            else -> current.weekNumber
        }

        val generated = geminiCoachService.generateWeeklyPlan(
            profile = profile,
            health = health,
            trajectory = trajectory,
            weekNumber = nextWeekNumber,
            previousPlan = current,
            weekNote = weekNote,
        )

        savePlan(generated)
        return generated
    }

    suspend fun swapWorkoutDays(fromDayIndex: Int, toDayIndex: Int): WeeklyTrainingPlan? {
        val current = activePlan.first() ?: return null
        val updated = com.momentum.coach.domain.usecase.WorkoutScheduleUseCase.swapDays(
            plan = current,
            fromDayIndex = fromDayIndex,
            toDayIndex = toDayIndex,
        )
        savePlan(updated)
        return updated
    }

    suspend fun adaptDay(
        dayIndex: Int,
        targetEnvironment: TrainingEnvironment,
        targetDurationMinutes: Int,
        reason: String,
        profile: UserProfile,
        health: HealthDashboardSummary,
        trajectory: TrajectorySummary,
    ): WeeklyTrainingPlan? {
        val current = activePlan.first() ?: return null
        val targetDay = current.days.find { it.dayIndex == dayIndex } ?: return current

        val adaptedDay = geminiCoachService.adaptSingleWorkout(
            originalDay = targetDay,
            targetEnvironment = targetEnvironment,
            targetDurationMinutes = targetDurationMinutes,
            userReason = reason,
            profile = profile,
            health = health,
            trajectory = trajectory,
        )

        val updatedPlan = current.copy(
            days = current.days.map { day ->
                if (day.dayIndex == dayIndex) adaptedDay else day
            },
        )
        savePlan(updatedPlan)
        return updatedPlan
    }

    suspend fun markDayCompleted(dayIndex: Int, rpe: Int, notes: String = "") {
        val current = activePlan.first() ?: return
        val updatedPlan = current.copy(
            days = current.days.map { day ->
                if (day.dayIndex == dayIndex) {
                    day.copy(
                        isCompleted = true,
                        completedRpe = rpe.coerceIn(1, 10),
                        completionNotes = notes.takeIf { it.isNotBlank() },
                        completedAtEpochMillis = System.currentTimeMillis(),
                    )
                } else {
                    day
                }
            },
        )
        savePlan(updatedPlan)
    }

    suspend fun sendCoachMessage(
        userText: String,
        profile: UserProfile,
        health: HealthDashboardSummary,
        trajectory: TrajectorySummary,
    ) {
        val cleanText = userText.trim()
        if (cleanText.isEmpty()) return

        val existingHistory = chatMessages.first()
        val userMessage = CoachChatMessage(
            id = "u_${UUID.randomUUID().toString().take(8)}",
            isFromUser = true,
            text = cleanText,
        )
        saveChatHistory(existingHistory + userMessage)

        val plan = activePlan.first()
        _streamingAssistantText.value = ""
        var finalReply = ""

        try {
            geminiCoachService.streamCoachReply(
                userMessage = cleanText,
                history = existingHistory,
                profile = profile,
                health = health,
                trajectory = trajectory,
                activePlan = plan,
            ).collect { partial ->
                finalReply = partial
                _streamingAssistantText.value = partial
            }
        } finally {
            _streamingAssistantText.value = null
        }

        if (finalReply.isNotBlank()) {
            val assistantMsg = CoachChatMessage(
                id = "a_${UUID.randomUUID().toString().take(8)}",
                isFromUser = false,
                text = finalReply,
            )
            val updatedHistory = (chatMessages.first() + assistantMsg).takeLast(40)
            saveChatHistory(updatedHistory)
        }
    }

    suspend fun clearChatHistory() {
        saveChatHistory(emptyList())
    }

    suspend fun syncPlanFromCloudIfMissing() {
        val local = activePlan.first()
        if (local != null) return
        val db = firebaseProvider.firestore ?: return
        val uid = firebaseProvider.ensureSignedIn() ?: return

        try {
            val doc = db.collection("users")
                .document(uid)
                .collection("plans")
                .document("active")
                .get()
                .await()
            val payload = doc.getString("payloadJson") ?: return
            val remotePlan = runCatching { json.decodeFromString<WeeklyTrainingPlan>(payload) }.getOrNull()
                ?: return
            context.planStore.edit { prefs ->
                prefs[ACTIVE_PLAN_JSON_KEY] = json.encodeToString(remotePlan)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Cloud plan pull skipped", e)
        }
    }

    private suspend fun savePlan(plan: WeeklyTrainingPlan) {
        val serialized = json.encodeToString(plan)
        context.planStore.edit { prefs ->
            prefs[ACTIVE_PLAN_JSON_KEY] = serialized
        }
        mirrorPlanToFirestore(plan, serialized)
    }

    private suspend fun saveChatHistory(messages: List<CoachChatMessage>) {
        context.planStore.edit { prefs ->
            prefs[CHAT_HISTORY_JSON_KEY] = json.encodeToString(messages)
        }
    }

    private suspend fun mirrorPlanToFirestore(plan: WeeklyTrainingPlan, serializedJson: String) {
        val db = firebaseProvider.firestore ?: return
        val uid = firebaseProvider.ensureSignedIn() ?: return

        try {
            val payload = mapOf(
                "id" to plan.id,
                "weekNumber" to plan.weekNumber,
                "weekStartIso" to plan.weekStartIso,
                "themeTitle" to plan.themeTitle,
                "generatedBy" to plan.generatedBy,
                "generatedAtEpochMillis" to plan.generatedAtEpochMillis,
                "payloadJson" to serializedJson,
            )
            db.collection("users").document(uid)
                .collection("plans").document("active")
                .set(payload)
                .await()
            db.collection("users").document(uid)
                .collection("plans").document(plan.id)
                .set(payload)
                .await()
        } catch (e: Exception) {
            Log.w(TAG, "Firestore plan mirror deferred/offline", e)
        }
    }

    companion object {
        private const val TAG = "TrainingPlanRepository"
        private val ACTIVE_PLAN_JSON_KEY = stringPreferencesKey("active_weekly_plan_json")
        private val CHAT_HISTORY_JSON_KEY = stringPreferencesKey("coach_chat_history_json")
    }
}
