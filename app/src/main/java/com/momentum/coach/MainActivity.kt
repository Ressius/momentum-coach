package com.momentum.coach

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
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
                    healthDataRepository = container.healthDataRepository,
                    trainingPlanRepository = container.trainingPlanRepository,
                    firebaseProvider = container.firebaseProvider,
                ),
            )
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            val healthPermissionLauncher = rememberLauncherForActivityResult(
                contract = PermissionController.createRequestPermissionResultContract(),
            ) { _ ->
                viewModel.refreshHealthAndSync()
            }

            LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                viewModel.refreshHealthAndSync()
            }

            MomentumTheme(useDynamicColor = uiState.profile.useDynamicColor) {
                MomentumApp(
                    uiState = uiState,
                    onUpdateProfile = viewModel::saveProfile,
                    onRecordManualWeight = viewModel::recordManualWeight,
                    onCompleteOnboarding = viewModel::completeOnboarding,
                    onResetOnboarding = viewModel::resetOnboarding,
                    onTriggerCloudSync = viewModel::syncCloud,
                    onRequestHealthPermissions = { includeBackground ->
                        healthPermissionLauncher.launch(
                            viewModel.getHealthPermissionsToRequest(includeBackground),
                        )
                    },
                    onSyncHealthNow = viewModel::refreshHealthAndSync,
                    onOpenHealthConnectSettings = {
                        runCatching { startActivity(viewModel.createHealthConnectSettingsIntent()) }
                    },
                    onGeneratePlan = { advanceWeek -> viewModel.generateWeeklyPlan(advanceWeek) },
                    onAdaptDay = viewModel::adaptWorkoutDay,
                    onMarkDayCompleted = viewModel::markDayCompleted,
                    onSendCoachMessage = viewModel::sendCoachMessage,
                    onClearCoachChat = viewModel::clearCoachChat,
                )
            }
        }
    }
}
