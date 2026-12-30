package com.momentum.coach.data.repository

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.momentum.coach.data.firebase.MomentumFirebaseProvider
import com.momentum.coach.domain.model.UserProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.momentumDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "momentum_profile_store",
)

/**
 * Offline-first repository for UserProfile.
 * Persists immediately to local Jetpack DataStore and mirrors updates to Cloud Firestore
 * whenever Firebase is configured and authenticated.
 */
class UserProfileRepository(
    private val context: Context,
    private val firebaseProvider: MomentumFirebaseProvider,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    val userProfile: Flow<UserProfile> = context.momentumDataStore.data
        .catch { emit(androidx.datastore.preferences.core.emptyPreferences()) }
        .map { prefs ->
            val raw = prefs[PROFILE_JSON_KEY]
            if (raw.isNullOrBlank()) {
                UserProfile()
            } else {
                runCatching { json.decodeFromString<UserProfile>(raw) }
                    .getOrDefault(UserProfile())
            }
        }

    suspend fun saveProfile(profile: UserProfile) {
        val stamped = profile.copy(updatedAtEpochMillis = System.currentTimeMillis())
        val serialized = json.encodeToString(stamped)

        context.momentumDataStore.edit { prefs ->
            prefs[PROFILE_JSON_KEY] = serialized
        }

        syncToFirestore(stamped, serialized)
    }

    suspend fun syncFromCloudIfNewer() {
        val db = firebaseProvider.firestore ?: return
        val uid = firebaseProvider.ensureSignedIn() ?: return

        try {
            val snapshot = db.collection("users")
                .document(uid)
                .collection("profile")
                .document("main")
                .get()
                .await()

            val remoteJson = snapshot.getString("payloadJson") ?: return
            val remoteProfile = runCatching { json.decodeFromString<UserProfile>(remoteJson) }.getOrNull()
                ?: return
            val localProfile = userProfile.first()

            if (remoteProfile.updatedAtEpochMillis > localProfile.updatedAtEpochMillis) {
                context.momentumDataStore.edit { prefs ->
                    prefs[PROFILE_JSON_KEY] = remoteJson
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Cloud profile pull skipped (offline or rules not yet configured)", e)
        }
    }

    private suspend fun syncToFirestore(profile: UserProfile, serializedJson: String) {
        val db = firebaseProvider.firestore ?: return
        val uid = firebaseProvider.ensureSignedIn() ?: return

        try {
            val docData = mapOf(
                "displayName" to profile.displayName,
                "startWeightLbs" to profile.startWeightLbs,
                "currentWeightLbs" to profile.currentWeightLbs,
                "heightInches" to profile.heightInches,
                "targetYear" to profile.targetYear,
                "weeklyLossRateLbs" to profile.weeklyLossRateLbs,
                "sessionsPerWeek" to profile.sessionsPerWeek,
                "sessionDurationMinutes" to profile.sessionDurationMinutes,
                "updatedAtEpochMillis" to profile.updatedAtEpochMillis,
                "payloadJson" to serializedJson,
            )

            db.collection("users")
                .document(uid)
                .collection("profile")
                .document("main")
                .set(docData)
                .await()
        } catch (e: Exception) {
            Log.w(TAG, "Firestore profile sync queued/deferred", e)
        }
    }

    companion object {
        private const val TAG = "UserProfileRepository"
        private val PROFILE_JSON_KEY = stringPreferencesKey("user_profile_json")
    }
}
