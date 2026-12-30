package com.momentum.coach

import android.app.Application
import com.momentum.coach.data.firebase.MomentumFirebaseProvider
import com.momentum.coach.data.repository.UserProfileRepository

class AppContainer(application: Application) {
    val firebaseProvider: MomentumFirebaseProvider = MomentumFirebaseProvider(application).apply {
        initializeIfConfigured()
    }

    val userProfileRepository: UserProfileRepository = UserProfileRepository(
        context = application,
        firebaseProvider = firebaseProvider,
    )
}

class MomentumApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
