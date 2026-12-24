package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import androidx.navigation.compose.rememberNavController
import com.example.data.local.AppDatabase
import com.example.data.repository.IntelligenceRepository
import com.example.data.repository.ScanRepository
import com.example.domain.classifier.BanknoteClassifier
import com.example.domain.ocr.BanknoteSerialOcr
import com.example.presentation.localization.LocalAppLanguage
import com.example.presentation.localization.LocalizationManager
import com.example.presentation.navigation.AppNavHost
import com.example.ui.theme.ETBVerifyTheme
import com.tomtom.sdk.common.configuration.buildSdkConfiguration
import com.tomtom.sdk.init.TomTomSdk
import com.tomtom.sdk.telemetry.UserConsent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import android.util.Log

class MainActivity : ComponentActivity() {

    private lateinit var classifier: BanknoteClassifier
    private lateinit var serialOcr: BanknoteSerialOcr

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val database = AppDatabase.getInstance(applicationContext)
        val scanRepository = ScanRepository(database.scanDao(), database.incidentDao())
        val intelligenceRepository = IntelligenceRepository()
        val policyProgressStore = com.example.data.local.PolicyProgressStore(applicationContext)
        classifier = BanknoteClassifier(applicationContext)
        serialOcr = BanknoteSerialOcr()

        // Start the TomTom SDK once off the main thread when a real API key is configured
        if (com.example.presentation.components.isTomTomApiKeyConfigured()) {
            lifecycleScope.launch(Dispatchers.Default) {
                try {
                    if (!TomTomSdk.isInitialized) {
                        val sdkConfiguration = buildSdkConfiguration(
                            context = application,
                            apiKey = BuildConfig.TOMTOM_API_KEY,
                            telemetryUserConsent = { UserConsent.TelemetryOff },
                        )
                        TomTomSdk.initialize(
                            context = application,
                            sdkConfiguration = sdkConfiguration,
                        )
                    }
                    com.example.presentation.components.TomTomInitStatus.lastError = null
                    Log.d("TomTomCheck", "TomTom initialized = ${TomTomSdk.isInitialized}")
                } catch (e: Exception) {
                    com.example.presentation.components.TomTomInitStatus.lastError = e.message ?: e::class.java.simpleName
                    Log.e("TomTomCheck", "TomTom init failed", e)
                }
            }
        }

        setContent {
            val localizationManager = remember { LocalizationManager() }
            val navController = rememberNavController()

            CompositionLocalProvider(LocalAppLanguage provides localizationManager) {
                ETBVerifyTheme {
                    Surface(modifier = Modifier.fillMaxSize()) {
                        AppNavHost(
                            navController = navController,
                            scanRepo = scanRepository,
                            intelRepo = intelligenceRepository,
                            policyProgressStore = policyProgressStore,
                            classifier = classifier,
                            serialOcr = serialOcr
                        )
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        classifier.close()
    }
}
