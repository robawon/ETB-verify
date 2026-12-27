package com.example.data.local

import android.content.Context
import android.content.SharedPreferences

private const val PREFS_FILE_NAME = "payment_settings"
private const val KEY_MY_CBE_ACCOUNT_SUFFIX = "myCbeAccountSuffix"
private const val KEY_USUALLY_RECEIVER = "usuallyReceiver"

/**
 * SharedPreferences store for payment receipt check preferences.
 * Saves ONLY the last 8 digits of the user's CBE account — never the full account number.
 */
class PaymentSettingsStore(private val prefs: SharedPreferences) {

    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(PREFS_FILE_NAME, Context.MODE_PRIVATE)
    )

    /**
     * Returns the saved last 8 digits of the user's CBE account, or null if none is stored.
     */
    fun getMyCbeAccountSuffix(): String? {
        val raw = prefs.getString(KEY_MY_CBE_ACCOUNT_SUFFIX, null) ?: return null
        return normalizeAccountSuffix(raw)
    }

    /**
     * Saves only the last 8 digits of the user's CBE account, or clears it when null/invalid.
     */
    fun setMyCbeAccountSuffix(rawAccountOrSuffix: String?) {
        val suffix = rawAccountOrSuffix?.let(::normalizeAccountSuffix)
        prefs.edit().apply {
            if (suffix != null) {
                putString(KEY_MY_CBE_ACCOUNT_SUFFIX, suffix)
            } else {
                remove(KEY_MY_CBE_ACCOUNT_SUFFIX)
            }
        }.apply()
    }

    /**
     * Clears the saved CBE account suffix from SharedPreferences.
     */
    fun clearMyCbeAccountSuffix() {
        prefs.edit().remove(KEY_MY_CBE_ACCOUNT_SUFFIX).apply()
    }

    /**
     * Returns whether the user is usually the receiver of checked payments.
     */
    fun isUsuallyReceiver(): Boolean = prefs.getBoolean(KEY_USUALLY_RECEIVER, true)

    /**
     * Updates whether the user is usually the receiver of checked payments.
     */
    fun setUsuallyReceiver(value: Boolean) {
        prefs.edit().putBoolean(KEY_USUALLY_RECEIVER, value).apply()
    }

    companion object {
        /**
         * Accepts a pasted full account number (e.g., 13 digits) or 8+ digits and returns only the last 8 digits.
         * Returns null if fewer than 8 digits are present or the text contains masking characters (* or X).
         */
        fun normalizeAccountSuffix(raw: String): String? {
            if (raw.contains('*') || raw.contains('x', ignoreCase = true)) return null
            val digits = raw.filter(Char::isDigit)
            return if (digits.length >= 8) digits.takeLast(8) else null
        }
    }
}
