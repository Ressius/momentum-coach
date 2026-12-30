package com.momentum.coach.data.firebase

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.persistentCacheSettings
import com.momentum.coach.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await

data class FirebaseConnectionState(
    val isConfigured: Boolean = false,
    val isAuthenticated: Boolean = false,
    val userId: String? = null,
    val statusMessage: String = "Mode local (ajoute google-services.json pour activer Firestore & Gemini Cloud)",
)

/**
 * Safely manages Firebase initialization (Auth, offline-first Cloud Firestore, App Check)
 * so Momentum builds and runs cleanly both with and without personal google-services.json.
 */
class MomentumFirebaseProvider(private val context: Context) {

    private val _state = MutableStateFlow(FirebaseConnectionState())
    val state: StateFlow<FirebaseConnectionState> = _state.asStateFlow()

    var firestore: FirebaseFirestore? = null
        private set

    var auth: FirebaseAuth? = null
        private set

    fun initializeIfConfigured() {
        if (!BuildConfig.HAS_FIREBASE_CONFIG) {
            _state.value = FirebaseConnectionState(
                isConfigured = false,
                isAuthenticated = false,
                statusMessage = "Mode local actif — ajoute app/google-services.json pour synchroniser Firestore & Gemini",
            )
            return
        }

        try {
            val app = if (FirebaseApp.getApps(context).isEmpty()) {
                FirebaseApp.initializeApp(context)
            } else {
                FirebaseApp.getInstance()
            }

            if (app == null) {
                _state.value = FirebaseConnectionState(
                    isConfigured = false,
                    statusMessage = "Firebase non initialisé (vérifie google-services.json)",
                )
                return
            }

            // Enforce App Check for Firebase AI Logic & Firestore protection
            val appCheck = FirebaseAppCheck.getInstance()
            if (BuildConfig.DEBUG) {
                appCheck.installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance())
            } else {
                appCheck.installAppCheckProviderFactory(PlayIntegrityAppCheckProviderFactory.getInstance())
            }

            val db = FirebaseFirestore.getInstance()
            db.firestoreSettings = firestoreSettings {
                setLocalCacheSettings(persistentCacheSettings {})
            }
            firestore = db
            auth = FirebaseAuth.getInstance()

            val currentUser = auth?.currentUser
            _state.value = FirebaseConnectionState(
                isConfigured = true,
                isAuthenticated = currentUser != null,
                userId = currentUser?.uid,
                statusMessage = if (currentUser != null) {
                    "Firebase connecté (Firestore hors-ligne + AI Logic prêts)"
                } else {
                    "Firebase prêt — connexion cloud en cours..."
                },
            )
        } catch (e: Exception) {
            Log.w(TAG, "Firebase initialization fallback to local mode", e)
            _state.value = FirebaseConnectionState(
                isConfigured = false,
                isAuthenticated = false,
                statusMessage = "Mode local actif (${e.localizedMessage ?: "Firebase indisponible"})",
            )
        }
    }

    suspend fun ensureSignedIn(): String? {
        val firebaseAuth = auth ?: return null
        firebaseAuth.currentUser?.let { existing ->
            _state.value = _state.value.copy(
                isAuthenticated = true,
                userId = existing.uid,
                statusMessage = "Cloud Firestore synchronisé",
            )
            return existing.uid
        }

        return try {
            val result = firebaseAuth.signInAnonymously().await()
            val uid = result.user?.uid
            _state.value = _state.value.copy(
                isAuthenticated = uid != null,
                userId = uid,
                statusMessage = if (uid != null) {
                    "Cloud Firestore synchronisé"
                } else {
                    "Firebase configuré (session locale)"
                },
            )
            uid
        } catch (e: Exception) {
            Log.w(TAG, "Anonymous Firebase Auth failed; staying in local cache mode", e)
            _state.value = _state.value.copy(
                isAuthenticated = false,
                statusMessage = "Mode hors-ligne (active Anonymous Auth dans Firebase Console)",
            )
            null
        }
    }

    companion object {
        private const val TAG = "MomentumFirebase"
    }
}
