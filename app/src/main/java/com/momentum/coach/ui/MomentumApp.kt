package com.momentum.coach.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.momentum.coach.domain.model.UserProfile
import com.momentum.coach.ui.dashboard.HomeScreen
import com.momentum.coach.ui.onboarding.OnboardingScreen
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
                onOpenSettings = { selectedTab = 3 },
                modifier = Modifier.padding(innerPadding),
            )
            1 -> UpcomingPhaseScreen(
                icon = Icons.Default.CalendarMonth,
                title = "Plan adaptatif hebdomadaire",
                description = "Arrive en Phase 3 : Gemini utilisera tes vraies données Health Connect (poids lissé 7j, sommeil, FC repos et séances montre) pour créer et ajuster ton programme semaine par semaine.",
                modifier = Modifier.padding(innerPadding),
            )
            2 -> UpcomingPhaseScreen(
                icon = Icons.Default.AutoAwesome,
                title = "Coach Gemini",
                description = "Arrive en Phase 3 : discute en direct avec Gemini pour adapter la séance du jour selon ton score de récupération (${uiState.healthSummary.recoveryScore}/100), ton lieu et ton temps disponible.",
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

@Composable
private fun UpcomingPhaseScreen(
    icon: ImageVector,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 16.dp, bottom = 10.dp),
        )
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
