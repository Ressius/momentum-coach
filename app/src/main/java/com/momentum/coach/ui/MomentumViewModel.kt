package com.momentum.coach.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.momentum.coach.data.firebase.FirebaseConnectionState
import com.momentum.coach.data.firebase.MomentumFirebaseProvider
import com.momentum.coach.data.repository.UserProfileRepository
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
    val firebaseState: FirebaseConnectionState = FirebaseConnectionState(),
    val isSyncing: Boolean = false,
)

class MomentumViewModel(
    private val userProfileRepository: UserProfileRepository,
    private val firebaseProvider: MomentumFirebaseProvider,
) : ViewModel() {

    private val isSyncing = MutableStateFlow(false)

    val uiState: StateFlow<MomentumUiState> = combine(
        userProfileRepository.userProfile,
        firebaseProvider.state,
        isSyncing,
    ) { profile, firebase, syncing ->
        MomentumUiState(
            isLoading = false,
            profile = profile,
            trajectory = MilestoneCalculator.computeTrajectory(profile),
            firebaseState = firebase,
            isSyncing = syncing,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MomentumUiState(),
    )

    init {
        syncCloud()
    }

    fun saveProfile(updated: UserProfile) {
        viewModelScope.launch {
            userProfileRepository.saveProfile(updated)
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
            isSyncing.value = true
            try {
                userProfileRepository.syncFromCloudIfNewer()
            } finally {
                isSyncing.value = false
            }
        }
    }

    companion object {
        fun factory(
            userProfileRepository: UserProfileRepository,
            firebaseProvider: MomentumFirebaseProvider,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return MomentumViewModel(
                    userProfileRepository = userProfileRepository,
                    firebaseProvider = firebaseProvider,
                ) as T
            }
        }
    }
}
