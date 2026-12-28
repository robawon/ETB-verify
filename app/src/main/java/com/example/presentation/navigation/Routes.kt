package com.example.presentation.navigation

object Routes {
    const val SPLASH = "splash"
    const val HOME = "home"
    const val SCANNER = "scanner"
    const val RESULT = "result"
    const val MANUAL_GUIDE = "manual_guide"
    const val FRAUD_MAP = "fraud_map"
    const val REPORT = "report"
    const val ALERTS = "alerts"
    const val INTELLIGENCE = "intelligence"
    const val HISTORY = "history"
    const val POLICY_CENTER = "policy_center"
    const val POLICY_CENTER_WITH_TAB = "policy_center?tab={tab}"
    const val SETTINGS = "settings"
    const val SERIAL_LOOKUP = "serial_lookup"
    const val SERIAL_LOOKUP_WITH_QUERY = "serial_lookup?serial={serial}"
    const val PAYMENT_CHECK = "payment_check"

    fun policyCenterRoute(tab: String = "LEARN"): String = "policy_center?tab=$tab"
    fun serialLookupRoute(serial: String = ""): String =
        "serial_lookup?serial=${android.net.Uri.encode(serial)}"
}
