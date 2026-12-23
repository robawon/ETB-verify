package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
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
import com.example.ui.theme.LocalAppTheme
import com.example.ui.theme.ThemeManager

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

        setContent {
            val localizationManager = remember { LocalizationManager() }
            val themeManager = remember { ThemeManager(applicationContext) }
            val navController = rememberNavController()
            val view = LocalView.current

            SideEffect {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !themeManager.isDark
                controller.isAppearanceLightNavigationBars = !themeManager.isDark
            }

            CompositionLocalProvider(
                LocalAppLanguage provides localizationManager,
                LocalAppTheme provides themeManager
            ) {
                ETBVerifyTheme(darkTheme = themeManager.isDark) {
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
        serialOcr.close()
    }
}
