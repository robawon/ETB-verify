package com.example.data.local

import android.content.Context

/**
 * Stores explicit user consent for optional Cloud AI banknote screening fallback.
 * Defaults to disabled until the user explicitly opts in.
 */
class CloudVisionPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    fun isCloudVisionEnabled(): Boolean = prefs.getBoolean(KEY_ENABLED, false)

    fun hasAnsweredConsent(): Boolean = prefs.getBoolean(KEY_ANSWERED, false)

    fun setCloudVisionEnabled(enabled: Boolean) {
        prefs.edit()
            .putBoolean(KEY_ENABLED, enabled)
            .putBoolean(KEY_ANSWERED, true)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "etb_cloud_vision_prefs"
        private const val KEY_ENABLED = "cloud_vision_enabled"
        private const val KEY_ANSWERED = "cloud_vision_consent_answered"
    }
}
