package com.momentum.coach.ui

import android.content.Intent
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.momentum.coach.data.firebase.FirebaseConnectionState
import com.momentum.coach.data.firebase.MomentumFirebaseProvider
import com.momentum.coach.data.repository.HealthDataRepository
import com.momentum.coach.data.repository.NutritionRepository
import com.momentum.coach.data.repository.TrainingPlanRepository
import com.momentum.coach.data.repository.UserProfileRepository
import com.momentum.coach.domain.model.CoachChatMessage
import com.momentum.coach.domain.model.DailyCalorieBudgetSummary
import com.momentum.coach.domain.model.GroceryCategory
import com.momentum.coach.domain.model.HealthDashboardSummary
import com.momentum.coach.domain.model.HealthPermissionState
import com.momentum.coach.domain.model.HouseholdFoodPreferences
import com.momentum.coach.domain.model.LoggedMealEntry
import com.momentum.coach.domain.model.TrainingEnvironment
import com.momentum.coach.domain.model.TrajectorySummary
import com.momentum.coach.domain.model.UserProfile
import com.momentum.coach.domain.model.WeeklyMealPlan
import com.momentum.coach.domain.model.WeeklyTrainingPlan
import com.momentum.coach.domain.model.WorkoutDay
import com.momentum.coach.domain.usecase.CalorieBudgetUseCase
import com.momentum.coach.domain.usecase.MilestoneCalculator
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MomentumUiState(
    val isLoading: Boolean = true,
    val profile: UserProfile = UserProfile(),
    val trajectory: TrajectorySummary = MilestoneCalculator.computeTrajectory(UserProfile()),
    val healthSummary: HealthDashboardSummary = HealthDashboardSummary(),
    val healthPermissions: HealthPermissionState = HealthPermissionState(),
    val firebaseState: FirebaseConnectionState = FirebaseConnectionState(),
    val activePlan: WeeklyTrainingPlan? = null,
    val activeGuidedWorkoutDay: WorkoutDay? = null,
    val chatMessages: List<CoachChatMessage> = emptyList(),
    val streamingCoachReply: String? = null,
    val householdFoodPreferences: HouseholdFoodPreferences = HouseholdFoodPreferences(),
    val weeklyMealPlan: WeeklyMealPlan? = null,
    val loggedMeals: List<LoggedMealEntry> = emptyList(),
    val calorieBudget: DailyCalorieBudgetSummary = CalorieBudgetUseCase.computeDailyBudget(
        profile = UserProfile(),
        health = HealthDashboardSummary(),
        trajectory = MilestoneCalculator.computeTrajectory(UserProfile()),
        loggedMeals = emptyList(),
    ),
    val isCloudGeminiAvailable: Boolean = false,
    val isSyncingCloud: Boolean = false,
    val isSyncingHealth: Boolean = false,
    val isGeneratingPlan: Boolean = false,
    val isGeneratingMealPlan: Boolean = false,
    val isAdaptingDayIndex: Int? = null,
    val isCoachTyping: Boolean = false,
)

private data class ActivityFlags(
    val syncingCloud: Boolean = false,
    val syncingHealth: Boolean = false,
    val generatingPlan: Boolean = false,
    val generatingMealPlan: Boolean = false,
    val adaptingDayIndex: Int? = null,
    val coachTyping: Boolean = false,
    val activeGuidedWorkoutDay: WorkoutDay? = null,
)

private data class PlanAndChatBundle(
    val activePlan: WeeklyTrainingPlan? = null,
    val chatMessages: List<CoachChatMessage> = emptyList(),
    val streamingReply: String? = null,
)

private data class NutritionBundle(
    val householdPrefs: HouseholdFoodPreferences = HouseholdFoodPreferences(),
    val weeklyMealPlan: WeeklyMealPlan? = null,
    val loggedMeals: List<LoggedMealEntry> = emptyList(),
)

class MomentumViewModel(
    private val userProfileRepository: UserProfileRepository,
    private val healthDataRepository: HealthDataRepository,
    private val trainingPlanRepository: TrainingPlanRepository,
    private val nutritionRepository: NutritionRepository,
    private val firebaseProvider: MomentumFirebaseProvider,
) : ViewModel() {

    private val flags = MutableStateFlow(ActivityFlags())

    private val planAndChat = combine(
        trainingPlanRepository.activePlan,
        trainingPlanRepository.chatMessages,
        trainingPlanRepository.streamingAssistantText,
    ) { plan, chat, streaming ->
        PlanAndChatBundle(plan, chat, streaming)
    }

    private val nutritionBundle = combine(
        nutritionRepository.householdPreferences,
        nutritionRepository.weeklyMealPlan,
        nutritionRepository.loggedMeals,
    ) { prefs, mealPlan, logs ->
        NutritionBundle(prefs, mealPlan, logs)
    }

    private val healthAndFirebase = combine(
        healthDataRepository.healthSummary,
        healthDataRepository.permissionState,
        firebaseProvider.state,
    ) { summary, perms, fb ->
        Triple(summary, perms, fb)
    }

    val uiState: StateFlow<MomentumUiState> = combine(
        userProfileRepository.userProfile,
        healthAndFirebase,
        planAndChat,
        nutritionBundle,
        flags,
    ) { profile, (healthSummary, healthPerms, firebase), aiBundle, nutri, act ->
        val trajectory = MilestoneCalculator.computeTrajectory(profile)
        val calorieBudget = CalorieBudgetUseCase.computeDailyBudget(
            profile = profile,
            health = healthSummary,
            trajectory = trajectory,
            loggedMeals = nutri.loggedMeals,
        )
        MomentumUiState(
            isLoading = false,
            profile = profile,
            trajectory = trajectory,
            healthSummary = healthSummary,
            healthPermissions = healthPerms,
            firebaseState = firebase,
            activePlan = aiBundle.activePlan,
            activeGuidedWorkoutDay = act.activeGuidedWorkoutDay,
            chatMessages = aiBundle.chatMessages,
            streamingCoachReply = aiBundle.streamingReply,
            householdFoodPreferences = nutri.householdPrefs,
            weeklyMealPlan = nutri.weeklyMealPlan,
            loggedMeals = nutri.loggedMeals,
            calorieBudget = calorieBudget,
            isCloudGeminiAvailable = trainingPlanRepository.isCloudGeminiAvailable,
            isSyncingCloud = act.syncingCloud,
            isSyncingHealth = act.syncingHealth,
            isGeneratingPlan = act.generatingPlan,
            isGeneratingMealPlan = act.generatingMealPlan,
            isAdaptingDayIndex = act.adaptingDayIndex,
            isCoachTyping = act.coachTyping,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MomentumUiState(),
    )

    init {
        syncCloud()
        refreshHealthAndSync()
    }

    fun saveProfile(updated: UserProfile) {
        viewModelScope.launch {
            userProfileRepository.saveProfile(updated)
        }
    }

    fun recordManualWeight(weightLbs: Double) {
        viewModelScope.launch {
            flags.value = flags.value.copy(syncingHealth = true)
            try {
                healthDataRepository.recordManualWeight(weightLbs)
            } finally {
                flags.value = flags.value.copy(syncingHealth = false)
            }
        }
    }

    fun completeOnboarding(configuredProfile: UserProfile) {
        viewModelScope.launch {
            val completed = configuredProfile.copy(onboardingCompleted = true)
            userProfileRepository.saveProfile(completed)
            generateWeeklyPlan(advanceWeek = false, overrideProfile = completed)
        }
    }

    fun resetOnboarding() {
        viewModelScope.launch {
            val current = uiState.value.profile
            userProfileRepository.saveProfile(current.copy(onboardingCompleted = false))
        }
    }

    fun syncCloud() {
        viewModelScope.launch {
            flags.value = flags.value.copy(syncingCloud = true)
            try {
                userProfileRepository.syncFromCloudIfNewer()
                trainingPlanRepository.syncPlanFromCloudIfMissing()
            } finally {
                flags.value = flags.value.copy(syncingCloud = false)
            }
        }
    }

    fun refreshHealthAndSync() {
        viewModelScope.launch {
            flags.value = flags.value.copy(syncingHealth = true)
            try {
                val perms = healthDataRepository.refreshPermissionState()
                if (perms.hasCorePermissions) {
                    healthDataRepository.syncFromHealthConnect()
                }
            } finally {
                flags.value = flags.value.copy(syncingHealth = false)
            }
        }
    }

    // --- Training Plans & Guided Workouts ---

    fun generateWeeklyPlan(
        advanceWeek: Boolean = false,
        overrideProfile: UserProfile? = null,
        unavailableDays: Set<Int>? = null,
        sessionsPerWeekOverride: Int? = null,
        weekNote: String = "",
    ) {
        viewModelScope.launch {
            flags.value = flags.value.copy(generatingPlan = true)
            try {
                val current = uiState.value
                val baseProfile = overrideProfile ?: current.profile
                val updatedProfile = baseProfile.copy(
                    unavailableDayIndices = unavailableDays ?: baseProfile.unavailableDayIndices,
                    sessionsPerWeek = sessionsPerWeekOverride ?: baseProfile.sessionsPerWeek,
                )
                if (updatedProfile != baseProfile) {
                    userProfileRepository.saveProfile(updatedProfile)
                }
                val trajectory = MilestoneCalculator.computeTrajectory(updatedProfile)
                trainingPlanRepository.generateWeeklyPlan(
                    profile = updatedProfile,
                    health = current.healthSummary,
                    trajectory = trajectory,
                    advanceWeek = advanceWeek,
                    weekNote = weekNote,
                )
            } finally {
                flags.value = flags.value.copy(generatingPlan = false)
            }
        }
    }

    fun swapWorkoutDays(fromDayIndex: Int, toDayIndex: Int) {
        viewModelScope.launch {
            trainingPlanRepository.swapWorkoutDays(fromDayIndex, toDayIndex)
        }
    }

    fun adaptWorkoutDay(
        dayIndex: Int,
        targetEnvironment: TrainingEnvironment,
        targetDurationMinutes: Int,
        reason: String,
    ) {
        viewModelScope.launch {
            flags.value = flags.value.copy(adaptingDayIndex = dayIndex)
            try {
                val current = uiState.value
                trainingPlanRepository.adaptDay(
                    dayIndex = dayIndex,
                    targetEnvironment = targetEnvironment,
                    targetDurationMinutes = targetDurationMinutes,
                    reason = reason,
                    profile = current.profile,
                    health = current.healthSummary,
                    trajectory = current.trajectory,
                )
            } finally {
                flags.value = flags.value.copy(adaptingDayIndex = null)
            }
        }
    }

    fun markDayCompleted(dayIndex: Int, rpe: Int, notes: String = "") {
        viewModelScope.launch {
            trainingPlanRepository.markDayCompleted(dayIndex, rpe, notes)
        }
    }

    fun startGuidedWorkout(day: WorkoutDay) {
        flags.value = flags.value.copy(activeGuidedWorkoutDay = day)
    }

    fun cancelGuidedWorkout() {
        flags.value = flags.value.copy(activeGuidedWorkoutDay = null)
    }

    fun finishGuidedWorkout(
        dayIndex: Int,
        durationSeconds: Long,
        rpe: Int,
        notes: String,
        exportToHealthConnect: Boolean,
    ) {
        val activeDay = flags.value.activeGuidedWorkoutDay
        flags.value = flags.value.copy(activeGuidedWorkoutDay = null)

        viewModelScope.launch {
            trainingPlanRepository.markDayCompleted(dayIndex, rpe, notes)
            if (exportToHealthConnect && activeDay != null) {
                val end = ZonedDateTime.now()
                val start = end.minusSeconds(durationSeconds.coerceAtLeast(60L))
                val exerciseType = when (activeDay.environment) {
                    TrainingEnvironment.OUTDOOR -> ExerciseSessionRecord.EXERCISE_TYPE_WALKING
                    else -> ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING
                }
                val written = healthDataRepository.healthConnectManager.writeExerciseSession(
                    title = activeDay.title,
                    exerciseType = exerciseType,
                    start = start,
                    end = end,
                    notes = "Momentum • RPE $rpe/10" + if (notes.isNotBlank()) " • $notes" else "",
                )
                if (written) {
                    healthDataRepository.syncFromHealthConnect()
                }
            }
        }
    }

    // --- Coach Chat ---

    fun sendCoachMessage(message: String) {
        viewModelScope.launch {
            flags.value = flags.value.copy(coachTyping = true)
            try {
                val current = uiState.value
                trainingPlanRepository.sendCoachMessage(
                    userText = message,
                    profile = current.profile,
                    health = current.healthSummary,
                    trajectory = current.trajectory,
                )
            } finally {
                flags.value = flags.value.copy(coachTyping = false)
            }
        }
    }

    fun clearCoachChat() {
        viewModelScope.launch {
            trainingPlanRepository.clearChatHistory()
        }
    }

    // --- Nutrition, 2-Person Meal Plan & Maxi Grocery List ---

    fun saveHouseholdFoodPreferences(prefs: HouseholdFoodPreferences) {
        viewModelScope.launch {
            nutritionRepository.saveHouseholdPreferences(prefs)
        }
    }

    fun generateWeeklyMealPlan() {
        viewModelScope.launch {
            flags.value = flags.value.copy(generatingMealPlan = true)
            try {
                val current = uiState.value
                nutritionRepository.generateWeeklyMealPlan(
                    profile = current.profile,
                    budget = current.calorieBudget,
                    prefs = current.householdFoodPreferences,
                )
            } finally {
                flags.value = flags.value.copy(generatingMealPlan = false)
            }
        }
    }

    fun toggleGroceryItem(itemId: String) {
        viewModelScope.launch {
            nutritionRepository.toggleGroceryItem(itemId)
        }
    }

    fun addCustomGroceryItem(name: String, quantity: String, category: GroceryCategory) {
        viewModelScope.launch {
            nutritionRepository.addCustomGroceryItem(name, quantity, category)
        }
    }

    fun uncheckAllGroceryItems() {
        viewModelScope.launch {
            nutritionRepository.uncheckAllGroceryItems()
        }
    }

    fun logMeal(label: String, caloriesKcal: Int, proteinGrams: Int) {
        viewModelScope.launch {
            nutritionRepository.logMealEntry(label, caloriesKcal, proteinGrams)
        }
    }

    fun deleteLoggedMeal(entryId: String) {
        viewModelScope.launch {
            nutritionRepository.deleteMealEntry(entryId)
        }
    }

    fun getHealthPermissionsToRequest(includeBackground: Boolean = false): Set<String> {
        return healthDataRepository.healthConnectManager.getPermissionsToRequest(includeBackground)
    }

    fun createHealthConnectSettingsIntent(): Intent {
        return healthDataRepository.healthConnectManager.createSettingsIntent()
    }

    companion object {
        fun factory(
            userProfileRepository: UserProfileRepository,
            healthDataRepository: HealthDataRepository,
            trainingPlanRepository: TrainingPlanRepository,
            nutritionRepository: NutritionRepository,
            firebaseProvider: MomentumFirebaseProvider,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return MomentumViewModel(
                    userProfileRepository = userProfileRepository,
                    healthDataRepository = healthDataRepository,
                    trainingPlanRepository = trainingPlanRepository,
                    nutritionRepository = nutritionRepository,
                    firebaseProvider = firebaseProvider,
                ) as T
            }
        }
    }
}
