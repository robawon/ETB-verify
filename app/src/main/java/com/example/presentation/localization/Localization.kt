package com.example.presentation.localization

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf

enum class AppLanguage(val code: String, val label: String) {
    ENGLISH("en", "English"),
    AMHARIC("am", "አማርኛ")
}

class LocalizationManager(initialLanguage: AppLanguage = AppLanguage.ENGLISH) {
    var currentLanguage = mutableStateOf(initialLanguage)

    fun toggleLanguage() {
        currentLanguage.value = if (currentLanguage.value == AppLanguage.ENGLISH) {
            AppLanguage.AMHARIC
        } else {
            AppLanguage.ENGLISH
        }
    }

    fun isAmharic(): Boolean = currentLanguage.value == AppLanguage.AMHARIC
}

val LocalAppLanguage = staticCompositionLocalOf { LocalizationManager() }

object Loc {
    fun appTitle(isAm: Boolean) = if (isAm) "ETB verify • የኢትዮጵያ ብር ማረጋገጫ" else "ETB verify"
    fun appSubtitle(isAm: Boolean) = if (isAm) "የኢትዮጵያ ብር የጸጥታና ትክክለኛነት ማረጋገጫ ስርዓት" else "National Currency Verification & Intelligence"
    fun federalSuite(isAm: Boolean) = if (isAm) "ብሔራዊ የፍተሻ ስርዓት" else "FEDERAL INSPECTION SUITE"
    fun nbeCore(isAm: Boolean) = if (isAm) "ካውንተርዎች AI" else "CounterWatch AI"
    fun publicScanner(isAm: Boolean) = if (isAm) "የህዝብ ብር ማረጋገጫ ስካነር" else "ETB verify Public Scanner"
    fun noAccountReq(isAm: Boolean) = if (isAm) "ፈጣን የብር ማረጋገጫ • መለያ አያስፈልግም" else "Instant AI Banknote Authentication • No Account Required"
    fun freeService(isAm: Boolean) = if (isAm) "ነፃ የህዝብ አገልግሎት • ለሁሉም ክፍት" else "Free Public Service • Open for all citizens & merchants"
    
    // Bottom Navigation
    fun navHome(isAm: Boolean) = if (isAm) "መነሻ" else "Home"
    fun navScan(isAm: Boolean) = if (isAm) "ቃኝ" else "Scan"
    fun navMap(isAm: Boolean) = if (isAm) "የማጭበርበር ካርታ" else "Fraud Map"
    fun navAlerts(isAm: Boolean) = if (isAm) "ማስጠንቀቂያዎች" else "Alerts"
    fun navProfile(isAm: Boolean) = if (isAm) "ኢንተሊጀንስ" else "Intelligence"

    // Dashboard Actions
    fun snapScanTitle(isAm: Boolean) = if (isAm) "ፎቶ አንስተው በብርሃን ይመርምሩ" else "Snap & Scan with Flashlight"
    fun snapScanDesc(isAm: Boolean) = if (isAm) "የ 100 እና 200 ብር ኖቶችን ፈጣን በሆነ የካሜራ AI ያረጋግጡ" else "Instant camera verification for 100 & 200 ETB banknotes. Hold note steady in any lighting."
    fun reportIncident(isAm: Boolean) = if (isAm) "አስመሳይ ብር ሪፖርት ያድርጉ" else "Report Incident"
    fun reportIncidentSub(isAm: Boolean) = if (isAm) "የተጠረጠረ ብር ከቦታው መረጃ ጋር" else "Submit forged note with real-time GPS tag"
    fun fraudMap(isAm: Boolean) = if (isAm) "የአደጋ ካርታ" else "Fraud Map"
    fun fraudMapSub(isAm: Boolean) = if (isAm) "የአዲስ አበባ አደጋ ቀጠናዎች ራዳር" else "Live Addis Ababa hotspot radar & telemetry"
    fun auditArchive(isAm: Boolean) = if (isAm) "የተመረመሩ ማህደር" else "Audit Archive"
    fun auditArchiveSub(isAm: Boolean) = if (isAm) "በምስጠራ የተረጋገጡ ፍተሻዎች" else "Cryptographically Signed Scans"
    fun viewAll(isAm: Boolean) = if (isAm) "ሁሉንም እይ" else "View All"

    // Telemetry
    fun inspectionTelemetry(isAm: Boolean) = if (isAm) "የፍተሻ ስታትስቲክስ" else "Inspection Telemetry"
    fun totalScans(isAm: Boolean) = if (isAm) "ጠቅላላ ፍተሻ" else "Scans Total"
    fun genuine(isAm: Boolean) = if (isAm) "ትክክለኛ" else "Genuine"
    fun forged(isAm: Boolean) = if (isAm) "የተጭበረበረ" else "Forged"
    fun intercepted(isAm: Boolean) = if (isAm) "የተያዙ" else "Intercepted"
    fun thisMonth(isAm: Boolean) = if (isAm) "በዚህ ወር" else "This month"

    // Alert Banner
    fun criticalAlert(isAm: Boolean) = if (isAm) "አስቸኳይ ማስጠንቀቂያ • መርካቶ ቀጠና" else "CRITICAL ALERT • Merkato Zone"
    fun alertDesc(isAm: Boolean) = if (isAm) "የተጭበረበረ 200 ብር በስርጭት ላይ ይገኛል" else "Counterfeit 200 ETB In Circulation"
    fun alertDetail(isAm: Boolean) = if (isAm) "3 ተመሳሳይ የተጭበረበሩ ተከታታይ ቁጥሮች በመርካቶ አካባቢ ተገኝተዋል" else "3 forged serial series flagged near Merkato, Addis Ababa within the last hour."
    fun reviewSignatures(isAm: Boolean) = if (isAm) "ምልክቶችን ይመርምሩ" else "Review Signatures"

    // Inspection
    fun genuineBanknote(isAm: Boolean) = if (isAm) "ትክክለኛ የኢትዮጵያ ብር" else "GENUINE BANKNOTE"
    fun counterfeitDetected(isAm: Boolean) = if (isAm) "የተጭበረበረ ብር ተገኝቷል!" else "COUNTERFEIT DETECTED"
    fun certifiedHash(isAm: Boolean) = if (isAm) "በመሣሪያው ላይ ባለው የ AI ሞዴል የተረጋገጠ" else "Checked by on-device AI model"
    fun highAuthenticity(isAm: Boolean) = if (isAm) "ከፍተኛ ትክክለኛነት ምዘና" else "High Authenticity Rating"
    fun counterfeitRisk(isAm: Boolean) = if (isAm) "የማጭበርበር ስጋት" else "Counterfeit Risk"
    fun nbeStatus(isAm: Boolean) = if (isAm) "የሞዴል ሁኔታ" else "AI Model Status"
    fun scanNext(isAm: Boolean) = if (isAm) "ቀጣዩን ብር ይመርምሩ" else "Scan Next Banknote"
    fun callPolice(isAm: Boolean) = if (isAm) "ለፌዴራል ፖሊስ ይደውሉ (991 / 8044)" else "Call Federal Police Hotline (991 / 8044)"
    fun broadcastHeatmap(isAm: Boolean) = if (isAm) "ለቀጥታ ካርታው ሪፖርት አድርግ" else "Broadcast to Live Fraud Heatmap"
    fun legalDirective(isAm: Boolean) = if (isAm) "ማስጠንቀቂያ • የህግ መመሪያ" else "Legal Safekeeping Directive"
    fun legalDesc(isAm: Boolean) = if (isAm) "በኢትዮጵያ ፌዴራል አዋጅ (አዋጅ ቁጥር 1110/2019) መሰረት የተጭበረበረ ገንዘብ ማሰራጨት ወይም መልሶ መስጠት በጥብቅ የተከለከለ ነው።" else "Under Ethiopian Federal Law (Proc. 1110/2019), it is strictly unlawful to circulate, pass on, or return counterfeit currency to the payer."

    // Phase 1: Police Help & Uncertain Verdict
    fun uncertainTitle(isAm: Boolean) = if (isAm) "እርግጠኛ ያልሆነ ውጤት" else "UNCERTAIN RESULT"
    fun uncertainPill(isAm: Boolean) = if (isAm) "የ AI ፍተሻ፡ እርግጠኛ አይደለም" else "AI SCREENING: UNCERTAIN"
    fun uncertainHelp(isAm: Boolean) = if (isAm) "እባክዎ ብሩን በጥሩ ብርሃን እንደገና ይቃኙ ወይም የደህንነት ምልክቶችን በእጅ ይፈትሹ።" else "Please rescan the banknote in good lighting or check the security features by hand."
    fun reportToPolice(isAm: Boolean) = if (isAm) "ለፖሊስ ሪፖርት ያድርጉ" else "Report to Police"
    fun reportToPoliceSub(isAm: Boolean) = if (isAm) "ደህንነት መመሪያ፣ 991 ጥሪ እና SMS ቦታ" else "Safety guidance, call 991, and SMS location"
    fun policeHelpTitle(isAm: Boolean) = if (isAm) "የፖሊስ እርዳታ" else "Police Help"
    fun policeHelpSubtitle(isAm: Boolean) = if (isAm) "አስቸኳይ ደህንነት እና ሪፖርት" else "Emergency safety & reporting"
    fun policeSafetyWarning(isAm: Boolean) = if (isAm) "ይህ የብር ኖት ሀሰተኛ ሊሆን ይችላል። ከማንም ጋር አይከራከሩ ወይም ማንንም አይከተሉ።" else "This note may be fake. Don't argue with or follow anyone."
    fun policeCallButton(isAm: Boolean) = if (isAm) "ለፖሊስ ይደውሉ (991)" else "Call Police (991)"
    fun policeCallSub(isAm: Boolean) = if (isAm) "የስልክ መደወያውን በ991 ይከፍታል (ራሱ አይደውልም)" else "Opens dialer with 991 (never calls automatically)"
    fun policeSmsButton(isAm: Boolean) = if (isAm) "SMS ይላኩ" else "Send SMS"
    fun policeSmsSubReady(isAm: Boolean) = if (isAm) "የተዘጋጀ መልእክት በSMS መተግበሪያ ይከፍታል (ራሱ አይልክም)" else "Opens SMS app with details (never sends automatically)"
    fun policeSmsDisabledNote(isAm: Boolean) = if (isAm) "የተፈተነ የፖሊስ SMS ቁጥር እስኪዘጋጅ ድረስ SMS ተሰናክሏል።" else "SMS is disabled until a tested police SMS number is configured."
    fun policeLocationTitle(isAm: Boolean) = if (isAm) "የእርስዎ ቦታ" else "Your Location"
    fun policeGpsOffHint(isAm: Boolean) = if (isAm) "GPS ጠፍቷል ወይም ቦታ አልተገኘም። እባክዎ ቦታዎን ከታች ይጻፉ።" else "GPS is off or unavailable. Please type your location below."
    fun policeManualLocationLabel(isAm: Boolean) = if (isAm) "ቦታ / አካባቢ (ለምሳሌ፡ መርካቶ፣ አዲስ አበባ)" else "Place / landmark (e.g., Merkato, Addis Ababa)"
    fun policeRetryGps(isAm: Boolean) = if (isAm) "GPS እንደገና ሞክር" else "Retry GPS"
    fun policeUseLocation(isAm: Boolean) = if (isAm) "GPS ቦታ ፍቀድ" else "Allow Location"
    fun policeNoteSummaryTitle(isAm: Boolean) = if (isAm) "የተጠረጠረው ኖት መረጃ" else "Suspected Note Details"
    fun policeSmsPreviewTitle(isAm: Boolean) = if (isAm) "የSMS መልእክት ቅድመ-ዕይታ" else "SMS Message Preview"
}

