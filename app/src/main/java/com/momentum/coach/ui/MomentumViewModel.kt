package com.momentum.coach.ui

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.momentum.coach.data.firebase.FirebaseConnectionState
import com.momentum.coach.data.firebase.MomentumFirebaseProvider
import com.momentum.coach.data.repository.HealthDataRepository
import com.momentum.coach.data.repository.UserProfileRepository
import com.momentum.coach.domain.model.HealthDashboardSummary
import com.momentum.coach.domain.model.HealthPermissionState
import com.momentum.coach.domain.model.TrajectorySummary
import com.momentum.coach.domain.model.UserProfile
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
    val isSyncingCloud: Boolean = false,
    val isSyncingHealth: Boolean = false,
)

class MomentumViewModel(
    private val userProfileRepository: UserProfileRepository,
    private val healthDataRepository: HealthDataRepository,
    private val firebaseProvider: MomentumFirebaseProvider,
) : ViewModel() {

    private val isSyncingCloud = MutableStateFlow(false)
    private val isSyncingHealth = MutableStateFlow(false)

    private val syncFlags = combine(isSyncingCloud, isSyncingHealth) { cloud, health ->
        cloud to health
    }

    val uiState: StateFlow<MomentumUiState> = combine(
        userProfileRepository.userProfile,
        healthDataRepository.healthSummary,
        healthDataRepository.permissionState,
        firebaseProvider.state,
        syncFlags,
    ) { profile, healthSummary, healthPerms, firebase, (cloudSyncing, healthSyncing) ->
        MomentumUiState(
            isLoading = false,
            profile = profile,
            trajectory = MilestoneCalculator.computeTrajectory(profile),
            healthSummary = healthSummary,
            healthPermissions = healthPerms,
            firebaseState = firebase,
            isSyncingCloud = cloudSyncing,
            isSyncingHealth = healthSyncing,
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
            isSyncingHealth.value = true
            try {
                healthDataRepository.recordManualWeight(weightLbs)
            } finally {
                isSyncingHealth.value = false
            }
        }
    }

    fun completeOnboarding(configuredProfile: UserProfile) {
        viewModelScope.launch {
            userProfileRepository.saveProfile(
                configuredProfile.copy(onboardingCompleted = true),
            )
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
            isSyncingCloud.value = true
            try {
                userProfileRepository.syncFromCloudIfNewer()
            } finally {
                isSyncingCloud.value = false
            }
        }
    }

    fun refreshHealthAndSync() {
        viewModelScope.launch {
            isSyncingHealth.value = true
            try {
                val perms = healthDataRepository.refreshPermissionState()
                if (perms.hasCorePermissions) {
                    healthDataRepository.syncFromHealthConnect()
                }
            } finally {
                isSyncingHealth.value = false
            }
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
            firebaseProvider: MomentumFirebaseProvider,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return MomentumViewModel(
                    userProfileRepository = userProfileRepository,
                    healthDataRepository = healthDataRepository,
                    firebaseProvider = firebaseProvider,
                ) as T
            }
        }
    }
}
