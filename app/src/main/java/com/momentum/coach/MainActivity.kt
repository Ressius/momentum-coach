package com.momentum.coach

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.momentum.coach.ui.MomentumApp
import com.momentum.coach.ui.MomentumViewModel
import com.momentum.coach.ui.theme.MomentumTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = (application as MomentumApplication).container

        setContent {
            val viewModel: MomentumViewModel = viewModel(
                factory = MomentumViewModel.factory(
                    userProfileRepository = container.userProfileRepository,
                    firebaseProvider = container.firebaseProvider,
                ),
            )
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            MomentumTheme(useDynamicColor = uiState.profile.useDynamicColor) {
                MomentumApp(
                    uiState = uiState,
                    onUpdateProfile = viewModel::saveProfile,
                    onCompleteOnboarding = viewModel::completeOnboarding,
                    onResetOnboarding = viewModel::resetOnboarding,
                    onTriggerCloudSync = viewModel::syncCloud,
                )
            }
        }
    }
}
