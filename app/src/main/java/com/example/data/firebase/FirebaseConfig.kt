package com.example.data.firebase

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings

/**
 * Configures Firebase App Check and Firestore offline persistent cache for the
 * user's own Firebase Spark project (`(default)` database).
 *
 * Gracefully no-ops if google-services.json has not been added yet so offline
 * banknote scanning continues to work without crashing.
 */
object FirebaseConfig {
    private const val TAG = "ETBFirebaseConfig"
    private var configured = false

    fun isConfigured(context: Context): Boolean =
        runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)

    @Synchronized
    fun configure(context: Context): Boolean {
        if (configured) return true
        val appContext = context.applicationContext
        val apps = runCatching {
            FirebaseApp.getApps(appContext).ifEmpty {
                listOfNotNull(FirebaseApp.initializeApp(appContext))
            }
        }.getOrElse { e ->
            Log.w(TAG, "Firebase not configured yet (add google-services.json to enable backend).", e)
            return false
        }

        if (apps.isEmpty()) {
            Log.i(TAG, "FirebaseApp unavailable — running in offline-only mode.")
            return false
        }

        // Configure App Check: Debug provider in debug builds, Play Integrity in release builds.
        runCatching {
            val appCheck = FirebaseAppCheck.getInstance()
            val factory = if (BuildConfig.DEBUG) {
                DebugAppCheckProviderFactory.getInstance()
            } else {
                PlayIntegrityAppCheckProviderFactory.getInstance()
            }
            appCheck.installAppCheckProviderFactory(factory)
            if (BuildConfig.DEBUG) {
                // Triggers DebugAppCheckProvider to print the debug secret in Logcat on launch.
                appCheck.getAppCheckToken(false)
                    .addOnSuccessListener { Log.d(TAG, "App Check debug token acquired.") }
                    .addOnFailureListener { e -> Log.w(TAG, "App Check debug token fetch failed", e) }
            }
        }.onFailure { e ->
            Log.w(TAG, "App Check installation failed", e)
        }

        // Enable persistent offline cache on the (default) Firestore database (Spark plan).
        runCatching {
            val db = FirebaseFirestore.getInstance()
            val settings = FirebaseFirestoreSettings.Builder()
                .setLocalCacheSettings(PersistentCacheSettings.newBuilder().build())
                .build()
            db.firestoreSettings = settings
        }.onFailure { e ->
            Log.w(TAG, "Firestore persistent cache settings could not be applied", e)
        }

        configured = true
        return true
    }

    fun firestoreOrNull(context: Context): FirebaseFirestore? {
        if (!isConfigured(context)) return null
        return runCatching { FirebaseFirestore.getInstance() }.getOrNull()
    }
}
