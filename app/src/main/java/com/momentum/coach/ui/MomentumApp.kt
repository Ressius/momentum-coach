package com.momentum.coach.ui

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.momentum.coach.domain.model.GroceryCategory
import com.momentum.coach.domain.model.HouseholdFoodPreferences
import com.momentum.coach.domain.model.TrainingEnvironment
import com.momentum.coach.domain.model.UserProfile
import com.momentum.coach.domain.model.WorkoutDay
import com.momentum.coach.ui.chat.CoachChatScreen
import com.momentum.coach.ui.dashboard.HomeScreen
import com.momentum.coach.ui.nutrition.NutritionScreen
import com.momentum.coach.ui.onboarding.OnboardingScreen
import com.momentum.coach.ui.plan.WeeklyPlanScreen
import com.momentum.coach.ui.settings.SettingsScreen
import com.momentum.coach.ui.theme.MomentumBorder
import com.momentum.coach.ui.theme.MomentumSurface
import com.momentum.coach.ui.theme.MomentumTextSecondary
import com.momentum.coach.ui.theme.MomentumTurquoise
import com.momentum.coach.ui.workout.ActiveWorkoutScreen

private data class NavDestination(
    val label: String,
    val icon: ImageVector,
)

@Composable
fun MomentumApp(
    uiState: MomentumUiState,
    onUpdateProfile: (UserProfile) -> Unit,
    onRecordManualWeight: (Double) -> Unit,
    onCompleteOnboarding: (UserProfile) -> Unit,
    onResetOnboarding: () -> Unit,
    onTriggerCloudSync: () -> Unit,
    onRequestHealthPermissions: (Boolean) -> Unit,
    onSyncHealthNow: () -> Unit,
    onOpenHealthConnectSettings: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onGeneratePlan: (advanceWeek: Boolean, unavailableDays: Set<Int>, sessionsPerWeek: Int, weekNote: String) -> Unit,
    onSwapWorkoutDays: (fromDayIndex: Int, toDayIndex: Int) -> Unit,
    onOpenExternalUrl: (String) -> Unit,
    onAdaptDay: (Int, TrainingEnvironment, Int, String) -> Unit,
    onMarkDayCompleted: (Int, Int, String) -> Unit,
    onStartGuidedWorkout: (WorkoutDay) -> Unit,
    onCancelGuidedWorkout: () -> Unit,
    onFinishGuidedWorkout: (Int, Long, Int, String, Boolean) -> Unit,
    onSendCoachMessage: (String) -> Unit,
    onClearCoachChat: () -> Unit,
    onGenerateMealPlan: () -> Unit,
    onSaveHouseholdPrefs: (HouseholdFoodPreferences) -> Unit,
    onToggleGroceryItem: (String) -> Unit,
    onAddCustomGroceryItem: (String, String, GroceryCategory) -> Unit,
    onUncheckAllGrocery: () -> Unit,
    onLogMeal: (String, Int, Int) -> Unit,
    onDeleteLoggedMeal: (String) -> Unit,
    onOpenMaxiSearch: (String) -> Unit,
    onOpenPcExpressApp: () -> Unit,
    onShareGroceryList: (String) -> Unit,
) {
    if (uiState.isLoading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    if (!uiState.profile.onboardingCompleted) {
        OnboardingScreen(
            initialProfile = uiState.profile,
            onFinish = onCompleteOnboarding,
        )
        return
    }

    // Full-screen guided workout mode takes priority while training
    uiState.activeGuidedWorkoutDay?.let { activeDay ->
        ActiveWorkoutScreen(
            workoutDay = activeDay,
            hasWriteExercisePermission = uiState.healthPermissions.hasWriteExercisePermission,
            onCancel = onCancelGuidedWorkout,
            onFinishWorkout = onFinishGuidedWorkout,
            onOpenExerciseVideo = onOpenExternalUrl,
        )
        return
    }

    val destinations = listOf(
        NavDestination("Accueil", Icons.Default.Dashboard),
        NavDestination("Plan", Icons.Default.CalendarMonth),
        NavDestination("Repas", Icons.Default.Restaurant),
        NavDestination("Coach", Icons.Default.AutoAwesome),
        NavDestination("Réglages", Icons.Default.Tune),
    )

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    Scaffold(
        bottomBar = {
            Column {
                HorizontalDivider(thickness = 1.dp, color = MomentumBorder.copy(alpha = 0.7f))
                NavigationBar(
                    containerColor = MomentumSurface,
                    tonalElevation = 0.dp,
                ) {
                    destinations.forEachIndexed { index, item ->
                        NavigationBarItem(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index },
                            icon = { Icon(item.icon, contentDescription = item.label) },
                            label = { Text(item.label, maxLines = 1) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MomentumTurquoise,
                                selectedTextColor = MomentumTurquoise,
                                indicatorColor = MomentumTurquoise.copy(alpha = 0.16f),
                                unselectedIconColor = MomentumTextSecondary,
                                unselectedTextColor = MomentumTextSecondary,
                            ),
                        )
                    }
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Crossfade(
            targetState = selectedTab,
            label = "momentum_tab_transition",
        ) { tab ->
            when (tab) {
                0 -> HomeScreen(
                    uiState = uiState,
                    onRecordManualWeight = onRecordManualWeight,
                    onRequestHealthPermissions = { onRequestHealthPermissions(false) },
                    onSyncHealthNow = onSyncHealthNow,
                    onStartGuidedWorkout = onStartGuidedWorkout,
                    onOpenPlan = { selectedTab = 1 },
                    onOpenNutrition = { selectedTab = 2 },
                    onOpenCoach = { selectedTab = 3 },
                    onOpenSettings = { selectedTab = 4 },
                    modifier = Modifier.padding(innerPadding),
                )
                1 -> WeeklyPlanScreen(
                    uiState = uiState,
                    onGeneratePlan = onGeneratePlan,
                    onSwapWorkoutDays = onSwapWorkoutDays,
                    onAdaptDay = onAdaptDay,
                    onMarkDayCompleted = onMarkDayCompleted,
                    onStartGuidedWorkout = onStartGuidedWorkout,
                    onOpenExerciseVideo = onOpenExternalUrl,
                    modifier = Modifier.padding(innerPadding),
                )
                2 -> NutritionScreen(
                    uiState = uiState,
                    onGenerateMealPlan = onGenerateMealPlan,
                    onSaveHouseholdPrefs = onSaveHouseholdPrefs,
                    onToggleGroceryItem = onToggleGroceryItem,
                    onAddCustomGroceryItem = onAddCustomGroceryItem,
                    onUncheckAllGrocery = onUncheckAllGrocery,
                    onLogMeal = onLogMeal,
                    onDeleteLoggedMeal = onDeleteLoggedMeal,
                    onOpenMaxiSearch = onOpenMaxiSearch,
                    onOpenPcExpressApp = onOpenPcExpressApp,
                    onShareGroceryList = onShareGroceryList,
                    modifier = Modifier.padding(innerPadding),
                )
                3 -> CoachChatScreen(
                    uiState = uiState,
                    onSendMessage = onSendCoachMessage,
                    onClearChat = onClearCoachChat,
                    modifier = Modifier.padding(innerPadding),
                )
                else -> SettingsScreen(
                    uiState = uiState,
                    onUpdateProfile = onUpdateProfile,
                    onResetOnboarding = onResetOnboarding,
                    onTriggerCloudSync = onTriggerCloudSync,
                    onRequestHealthPermissions = onRequestHealthPermissions,
                    onSyncHealthNow = onSyncHealthNow,
                    onOpenHealthConnectSettings = onOpenHealthConnectSettings,
                    onRequestNotificationPermission = onRequestNotificationPermission,
                    modifier = Modifier.padding(innerPadding),
                )
            }
        }
    }
}
