package com.momentum.coach

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.momentum.coach.domain.usecase.CalorieBudgetUseCase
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
                    nutritionRepository = container.nutritionRepository,
                    firebaseProvider = container.firebaseProvider,
                ),
            )
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            val healthPermissionLauncher = rememberLauncherForActivityResult(
                contract = PermissionController.createRequestPermissionResultContract(),
            ) { _ ->
                viewModel.refreshHealthAndSync()
            }

            val notificationPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission(),
            ) { _ ->
                // CoachingReminderWorker checks granted status automatically on next run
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
                    onRequestNotificationPermission = {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    },
                    onGeneratePlan = { advanceWeek, unavailableDays, sessionsPerWeek, weekNote ->
                        viewModel.generateWeeklyPlan(
                            advanceWeek = advanceWeek,
                            unavailableDays = unavailableDays,
                            sessionsPerWeekOverride = sessionsPerWeek,
                            weekNote = weekNote,
                        )
                    },
                    onSwapWorkoutDays = viewModel::swapWorkoutDays,
                    onOpenExternalUrl = { url ->
                        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                    },
                    onAdaptDay = viewModel::adaptWorkoutDay,
                    onMarkDayCompleted = viewModel::markDayCompleted,
                    onStartGuidedWorkout = viewModel::startGuidedWorkout,
                    onCancelGuidedWorkout = viewModel::cancelGuidedWorkout,
                    onFinishGuidedWorkout = viewModel::finishGuidedWorkout,
                    onSendCoachMessage = viewModel::sendCoachMessage,
                    onClearCoachChat = viewModel::clearCoachChat,
                    onGenerateMealPlan = viewModel::generateWeeklyMealPlan,
                    onSaveHouseholdPrefs = viewModel::saveHouseholdFoodPreferences,
                    onToggleGroceryItem = viewModel::toggleGroceryItem,
                    onAddCustomGroceryItem = viewModel::addCustomGroceryItem,
                    onUncheckAllGrocery = viewModel::uncheckAllGroceryItems,
                    onLogMeal = viewModel::logMeal,
                    onDeleteLoggedMeal = viewModel::deleteLoggedMeal,
                    onOpenMaxiSearch = { query ->
                        val url = CalorieBudgetUseCase.buildMaxiSearchUrl(query)
                        runCatching {
                            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        }
                    },
                    onOpenPcExpressApp = {
                        val launchIntent = packageManager.getLaunchIntentForPackage("pc.express.grocery.pickup")
                            ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://www.maxi.ca/fr"))
                        runCatching { startActivity(launchIntent) }
                    },
                    onShareGroceryList = { formattedList ->
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "Liste d'épicerie Maxi — Momentum")
                            putExtra(Intent.EXTRA_TEXT, formattedList)
                        }
                        runCatching {
                            startActivity(Intent.createChooser(shareIntent, "Partager la liste d'épicerie"))
                        }
                    },
                )
            }
        }
    }
}
