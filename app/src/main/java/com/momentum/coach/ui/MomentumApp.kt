package com.momentum.coach.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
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
import com.momentum.coach.domain.model.TrainingEnvironment
import com.momentum.coach.domain.model.UserProfile
import com.momentum.coach.ui.chat.CoachChatScreen
import com.momentum.coach.ui.dashboard.HomeScreen
import com.momentum.coach.ui.onboarding.OnboardingScreen
import com.momentum.coach.ui.plan.WeeklyPlanScreen
import com.momentum.coach.ui.settings.SettingsScreen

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
    onGeneratePlan: (Boolean) -> Unit,
    onAdaptDay: (Int, TrainingEnvironment, Int, String) -> Unit,
    onMarkDayCompleted: (Int, Int, String) -> Unit,
    onSendCoachMessage: (String) -> Unit,
    onClearCoachChat: () -> Unit,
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

    val destinations = listOf(
        NavDestination("Accueil", Icons.Default.Dashboard),
        NavDestination("Plan", Icons.Default.CalendarMonth),
        NavDestination("Coach IA", Icons.Default.AutoAwesome),
        NavDestination("Réglages", Icons.Default.Tune),
    )

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    Scaffold(
        bottomBar = {
            NavigationBar {
                destinations.forEachIndexed { index, item ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = { Icon(item.icon, contentDescription = item.label) },
                        label = { Text(item.label) },
                    )
                }
            }
        },
    ) { innerPadding ->
        when (selectedTab) {
            0 -> HomeScreen(
                uiState = uiState,
                onRecordManualWeight = onRecordManualWeight,
                onRequestHealthPermissions = { onRequestHealthPermissions(false) },
                onSyncHealthNow = onSyncHealthNow,
                onOpenPlan = { selectedTab = 1 },
                onOpenCoach = { selectedTab = 2 },
                onOpenSettings = { selectedTab = 3 },
                modifier = Modifier.padding(innerPadding),
            )
            1 -> WeeklyPlanScreen(
                uiState = uiState,
                onGeneratePlan = onGeneratePlan,
                onAdaptDay = onAdaptDay,
                onMarkDayCompleted = onMarkDayCompleted,
                modifier = Modifier.padding(innerPadding),
            )
            2 -> CoachChatScreen(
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
                modifier = Modifier.padding(innerPadding),
            )
        }
    }
}
