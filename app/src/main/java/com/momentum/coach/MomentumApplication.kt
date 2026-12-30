package com.momentum.coach

import android.app.Application
import com.momentum.coach.data.firebase.MomentumFirebaseProvider
import com.momentum.coach.data.health.HealthConnectManager
import com.momentum.coach.data.repository.HealthDataRepository
import com.momentum.coach.data.repository.UserProfileRepository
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
}

class MomentumApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        HealthSyncWorker.schedulePeriodicSync(this)
    }
}
