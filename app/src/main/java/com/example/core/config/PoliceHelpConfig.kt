package com.example.core.config

/**
 * Single configuration object for emergency police contact numbers.
 * Keep [POLICE_SMS_NUMBER] separate from [POLICE_VOICE_NUMBER] (991).
 * Leave [POLICE_SMS_NUMBER] empty until a tested SMS-capable number is added;
 * the "Send SMS" action stays disabled while it is blank.
 */
object PoliceHelpConfig {
    const val POLICE_VOICE_NUMBER: String = "991"

    // Set a tested SMS-capable police number here (for example "+251...").
    // Leave blank to keep the "Send SMS" button disabled.
    const val POLICE_SMS_NUMBER: String = ""

    val isSmsConfigured: Boolean
        get() = POLICE_SMS_NUMBER.trim().isNotEmpty()
}
