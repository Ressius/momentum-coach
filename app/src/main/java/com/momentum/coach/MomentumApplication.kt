package com.momentum.coach

import android.app.Application
import com.momentum.coach.data.ai.GeminiCoachService
import com.momentum.coach.data.firebase.MomentumFirebaseProvider
import com.momentum.coach.data.health.HealthConnectManager
import com.momentum.coach.data.repository.HealthDataRepository
import com.momentum.coach.data.repository.NutritionRepository
import com.momentum.coach.data.repository.TrainingPlanRepository
import com.momentum.coach.data.repository.UserProfileRepository
import com.momentum.coach.worker.CoachingReminderWorker
import com.momentum.coach.worker.HealthSyncWorker

class AppContainer(application: Application) {
    val firebaseProvider: MomentumFirebaseProvider = MomentumFirebaseProvider(application).apply {
        initializeIfConfigured()
    }

    val userProfileRepository: UserProfileRepository = UserProfileRepository(
        context = application,
        firebaseProvider = firebaseProvider,
    )

    val healthConnectManager: HealthConnectManager = HealthConnectManager(application)

    val healthDataRepository: HealthDataRepository = HealthDataRepository(
        context = application,
        healthConnectManager = healthConnectManager,
        userProfileRepository = userProfileRepository,
        firebaseProvider = firebaseProvider,
    )

    val geminiCoachService: GeminiCoachService = GeminiCoachService(
        firebaseProvider = firebaseProvider,
    )

    val trainingPlanRepository: TrainingPlanRepository = TrainingPlanRepository(
        context = application,
        geminiCoachService = geminiCoachService,
        firebaseProvider = firebaseProvider,
    )

    val nutritionRepository: NutritionRepository = NutritionRepository(
        context = application,
        geminiCoachService = geminiCoachService,
        firebaseProvider = firebaseProvider,
    )
}

class MomentumApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        HealthSyncWorker.schedulePeriodicSync(this)
        CoachingReminderWorker.schedulePeriodicReminders(this)
    }
}
