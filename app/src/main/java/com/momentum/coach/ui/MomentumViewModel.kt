package com.momentum.coach.ui

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.momentum.coach.data.firebase.FirebaseConnectionState
import com.momentum.coach.data.firebase.MomentumFirebaseProvider
import com.momentum.coach.data.repository.HealthDataRepository
import com.momentum.coach.data.repository.TrainingPlanRepository
import com.momentum.coach.data.repository.UserProfileRepository
import com.momentum.coach.domain.model.CoachChatMessage
import com.momentum.coach.domain.model.HealthDashboardSummary
import com.momentum.coach.domain.model.HealthPermissionState
import com.momentum.coach.domain.model.TrainingEnvironment
import com.momentum.coach.domain.model.TrajectorySummary
import com.momentum.coach.domain.model.UserProfile
import com.momentum.coach.domain.model.WeeklyTrainingPlan
import com.momentum.coach.domain.usecase.MilestoneCalculator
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
    val chatMessages: List<CoachChatMessage> = emptyList(),
    val streamingCoachReply: String? = null,
    val isCloudGeminiAvailable: Boolean = false,
    val isSyncingCloud: Boolean = false,
    val isSyncingHealth: Boolean = false,
    val isGeneratingPlan: Boolean = false,
    val isAdaptingDayIndex: Int? = null,
    val isCoachTyping: Boolean = false,
)

private data class ActivityFlags(
    val syncingCloud: Boolean = false,
    val syncingHealth: Boolean = false,
    val generatingPlan: Boolean = false,
    val adaptingDayIndex: Int? = null,
    val coachTyping: Boolean = false,
)

private data class PlanAndChatBundle(
    val activePlan: WeeklyTrainingPlan? = null,
    val chatMessages: List<CoachChatMessage> = emptyList(),
    val streamingReply: String? = null,
)

class MomentumViewModel(
    private val userProfileRepository: UserProfileRepository,
    private val healthDataRepository: HealthDataRepository,
    private val trainingPlanRepository: TrainingPlanRepository,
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

    private val healthBundle = combine(
        healthDataRepository.healthSummary,
        healthDataRepository.permissionState,
    ) { summary, perms ->
        summary to perms
    }

    val uiState: StateFlow<MomentumUiState> = combine(
        userProfileRepository.userProfile,
        healthBundle,
        firebaseProvider.state,
        planAndChat,
        flags,
    ) { profile, (healthSummary, healthPerms), firebase, aiBundle, act ->
        MomentumUiState(
            isLoading = false,
            profile = profile,
            trajectory = MilestoneCalculator.computeTrajectory(profile),
            healthSummary = healthSummary,
            healthPermissions = healthPerms,
            firebaseState = firebase,
            activePlan = aiBundle.activePlan,
            chatMessages = aiBundle.chatMessages,
            streamingCoachReply = aiBundle.streamingReply,
            isCloudGeminiAvailable = trainingPlanRepository.isCloudGeminiAvailable,
            isSyncingCloud = act.syncingCloud,
            isSyncingHealth = act.syncingHealth,
            isGeneratingPlan = act.generatingPlan,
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
            // Automatically create Week 1 adaptive plan right after onboarding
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

    fun generateWeeklyPlan(advanceWeek: Boolean = false, overrideProfile: UserProfile? = null) {
        viewModelScope.launch {
            flags.value = flags.value.copy(generatingPlan = true)
            try {
                val current = uiState.value
                val profile = overrideProfile ?: current.profile
                val trajectory = MilestoneCalculator.computeTrajectory(profile)
                trainingPlanRepository.generateWeeklyPlan(
                    profile = profile,
                    health = current.healthSummary,
                    trajectory = trajectory,
                    advanceWeek = advanceWeek,
                )
            } finally {
                flags.value = flags.value.copy(generatingPlan = false)
            }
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
            firebaseProvider: MomentumFirebaseProvider,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return MomentumViewModel(
                    userProfileRepository = userProfileRepository,
                    healthDataRepository = healthDataRepository,
                    trainingPlanRepository = trainingPlanRepository,
                    firebaseProvider = firebaseProvider,
                ) as T
            }
        }
    }
}
