package com.example.presentation.localization

import androidx.compose.runtime.mutableStateOf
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

/**
 * Plain-language bilingual string catalog for ETB Verify.
 *
 * NOTE FOR NATIVE SPEAKER REVIEW:
 * All Amharic strings below are marked with `[AM-REVIEW]` comments so a native Amharic speaker
 * can review tone, everyday clarity, and regional phrasing.
 */
object Loc {
    // Brand & Splash
    fun appTitle(isAm: Boolean) = if (isAm) "ETB Verify" else "ETB Verify"
    // [AM-REVIEW] "Know your Birr is real"
    fun tagline(isAm: Boolean) = if (isAm) "ብርዎ ትክክለኛ መሆኑን ይወቁ" else "Know your Birr is real"
    // [AM-REVIEW] "Fast & simple note check"
    fun appSubtitle(isAm: Boolean) = if (isAm) "ፈጣንና ቀላል የብር ፍተሻ" else "Fast & simple note check"

    // Legacy compatibility aliases (mapped to plain language)
    fun federalSuite(isAm: Boolean) = tagline(isAm)
    fun nbeCore(isAm: Boolean) = appTitle(isAm)
    fun publicScanner(isAm: Boolean) = checkBanknote(isAm)
    fun noAccountReq(isAm: Boolean) = appSubtitle(isAm)
    fun freeService(isAm: Boolean) = appSubtitle(isAm)

    // Bottom Navigation (5 items: Home · Map · Scan · Alerts · Insights)
    // [AM-REVIEW]
    fun navHome(isAm: Boolean) = if (isAm) "መነሻ" else "Home"
    // [AM-REVIEW]
    fun navMap(isAm: Boolean) = if (isAm) "ካርታ" else "Map"
    // [AM-REVIEW]
    fun navScan(isAm: Boolean) = if (isAm) "ቃኝ" else "Scan"
    // [AM-REVIEW]
    fun navAlerts(isAm: Boolean) = if (isAm) "ማስጠንቀቂያ" else "Alerts"
    // [AM-REVIEW] Renamed from "Intelligence" / "Intel" -> "Insights"
    fun navInsights(isAm: Boolean) = if (isAm) "መረጃ" else "Insights"
    fun navProfile(isAm: Boolean) = navInsights(isAm)

    // Home Hero & Quick Actions
    // [AM-REVIEW]
    fun checkBanknote(isAm: Boolean) = if (isAm) "ብር ይፈትሹ" else "Check a Banknote"
    // [AM-REVIEW]
    fun scan100Or200(isAm: Boolean) = if (isAm) "100 ወይም 200 ብር ይቃኙ" else "Scan 100 or 200 ETB"
    // [AM-REVIEW]
    fun howToCheck(isAm: Boolean) = if (isAm) "እንዴት እንደሚፈተሽ" else "How to Check"
    // [AM-REVIEW]
    fun reportAFake(isAm: Boolean) = if (isAm) "ሀሰተኛ ሪፖርት" else "Report a Fake"
    // [AM-REVIEW]
    fun fraudMap(isAm: Boolean) = if (isAm) "የአደጋ ካርታ" else "Fraud Map"
    // [AM-REVIEW] Renamed from "Audit Archive" -> "Scan History"
    fun scanHistory(isAm: Boolean) = if (isAm) "የፍተሻ ታሪክ" else "Scan History"
    // [AM-REVIEW] Renamed from "Inspection Telemetry" -> "Your Checks"
    fun yourChecks(isAm: Boolean) = if (isAm) "የእርስዎ ፍተሻዎች" else "Your Checks"
    // [AM-REVIEW]
    fun learnAndPolicy(isAm: Boolean) = if (isAm) "ትምህርትና ህግ" else "Learn & Policy"
    // [AM-REVIEW]
    fun learnAndPolicySub(isAm: Boolean) = if (isAm) "ፈተና፣ ማረጋገጫ ዝርዝርና ህጎች" else "Quiz, checklist & rules"
    // [AM-REVIEW] Renamed from "Review Signatures" -> "See Details"
    fun seeDetails(isAm: Boolean) = if (isAm) "ዝርዝር እይ" else "See Details"
    // [AM-REVIEW]
    fun viewAll(isAm: Boolean) = if (isAm) "ሁሉንም እይ" else "View All"

    // Counters
    // [AM-REVIEW]
    fun totalScans(isAm: Boolean) = if (isAm) "ጠቅላላ" else "Total"
    // [AM-REVIEW]
    fun genuine(isAm: Boolean) = if (isAm) "ትክክለኛ" else "Genuine"
    // [AM-REVIEW]
    fun suspect(isAm: Boolean) = if (isAm) "የተጠረጠረ" else "Suspect"
    // [AM-REVIEW]
    fun scanAgain(isAm: Boolean) = if (isAm) "እንደገና ይቃኙ" else "Scan Again"
    fun forged(isAm: Boolean) = suspect(isAm)
    fun intercepted(isAm: Boolean) = suspect(isAm)
    fun thisMonth(isAm: Boolean) = if (isAm) "በዚህ ወር" else "This month"

    // Scanner 3-step guide
    // [AM-REVIEW]
    fun stepFlat(isAm: Boolean) = if (isAm) "1 ጠፍጣፋ ያድርጉ" else "1 Place flat"
    // [AM-REVIEW]
    fun stepLight(isAm: Boolean) = if (isAm) "2 በቂ ብርሃን" else "2 Good light"
    // [AM-REVIEW]
    fun stepSteady(isAm: Boolean) = if (isAm) "3 ሳይንቀሳቀስ ይያዙ" else "3 Hold steady"

    // Result actions
    // [AM-REVIEW]
    fun scanAnother(isAm: Boolean) = if (isAm) "ሌላ ብር ይቃኙ" else "Scan Another"
    // [AM-REVIEW]
    fun reportThisNote(isAm: Boolean) = if (isAm) "ይህን ብር ሪፖርት ያድርጉ" else "Report This Note"
    // [AM-REVIEW]
    fun genuineReason(isAm: Boolean, denom: Int) = if (isAm) {
        "የደህንነት ክሩና የውሃ ምልክቱ ከትክክለኛ $denom ብር ጋር ይመሳሰላሉ።"
    } else {
        "Security thread and watermark match a real $denom ETB note."
    }
    // [AM-REVIEW]
    fun suspectReason(isAm: Boolean, denom: Int) = if (isAm) {
        "ቀለሙና የህትመት ጥራቱ ከትክክለኛ $denom ብር ይለያሉ።"
    } else {
        "Colors look different from a real $denom ETB note."
    }
    // [AM-REVIEW]
    fun scanAgainReason(isAm: Boolean) = if (isAm) {
        "ፎቶው ግልጽ አይደለም። ብርሃን ጨምሩ፣ ብሩን ጠፍጣፋ ያድርጉና ቀረብ ብለው ይያዙ።"
    } else {
        "The photo was unclear. Add more light, flatten the note, and move slightly closer."
    }

    // Legacy compatibility helpers
    fun snapScanTitle(isAm: Boolean) = checkBanknote(isAm)
    fun snapScanDesc(isAm: Boolean) = scan100Or200(isAm)
    fun reportIncident(isAm: Boolean) = reportAFake(isAm)
    fun reportIncidentSub(isAm: Boolean) = if (isAm) "ከቦታው ጋር ያሳውቁ" else "Share location and details"
    fun fraudMapSub(isAm: Boolean) = if (isAm) "የአካባቢ አደጋ ቦታዎች" else "Nearby counterfeit warnings"
    fun auditArchive(isAm: Boolean) = scanHistory(isAm)
    fun auditArchiveSub(isAm: Boolean) = if (isAm) "ያለፉ ፍተሻዎችዎ" else "Your saved checks"
    fun inspectionTelemetry(isAm: Boolean) = yourChecks(isAm)
    fun criticalAlert(isAm: Boolean) = if (isAm) "አዲስ ሀሰተኛ 200 ብር • አዳማ" else "New fake 200 ETB seen in Adama"
    fun alertDesc(isAm: Boolean) = if (isAm) "አዲስ ሀሰተኛ 200 ብር በአዳማ ታይቷል · ከ2 ሰዓት በፊት" else "New fake 200 ETB seen in Adama · 2h ago"
    fun alertDetail(isAm: Boolean) = if (isAm) "ተመሳሳይ ተከታታይ ቁጥር ያላቸው ብሮች ታይተዋል። ዝርዝር ለማየት ይንኩ።" else "Notes with similar colors and serial numbers were reported. Tap to view details."
    fun reviewSignatures(isAm: Boolean) = seeDetails(isAm)
    fun genuineBanknote(isAm: Boolean) = genuine(isAm)
    fun counterfeitDetected(isAm: Boolean) = suspect(isAm)
    fun certifiedHash(isAm: Boolean) = if (isAm) "በስልክዎ ላይ ተፈትሿል" else "Checked on your phone"
    fun highAuthenticity(isAm: Boolean) = genuine(isAm)
    fun counterfeitRisk(isAm: Boolean) = suspect(isAm)
    fun nbeStatus(isAm: Boolean) = if (isAm) "ሁኔታ" else "Status"
    fun scanNext(isAm: Boolean) = scanAnother(isAm)
    fun callPolice(isAm: Boolean) = if (isAm) "ፖሊስ ይደውሉ (991 / 8044)" else "Call Police (991 / 8044)"
    fun broadcastHeatmap(isAm: Boolean) = reportThisNote(isAm)
    fun legalDirective(isAm: Boolean) = if (isAm) "የህግ ማሳሰቢያ" else "What the law says"
    fun legalDesc(isAm: Boolean) = if (isAm) "በአዋጅ 1110/2019 መሰረት ሀሰተኛ ብር መልሶ መስጠት ወይም ማሰራጨት የተከለከለ ነው።" else "Under Ethiopian law (Proc. 1110/2019), do not spend or return a suspected fake note."
}
