package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.rememberNavController
import com.example.data.local.AppDatabase
import com.example.data.local.PolicyProgressStore
import com.example.data.repository.ScanRepository
import com.example.domain.classifier.BanknoteClassifier
import com.example.domain.ocr.BanknoteSerialOcr
import com.example.presentation.localization.LocalAppLanguage
import com.example.presentation.localization.LocalizationManager
import com.example.presentation.navigation.AppNavHost
import com.example.presentation.viewmodel.CloudSyncViewModel
import com.example.ui.theme.ETBVerifyTheme
import com.example.ui.theme.LocalAppTheme
import com.example.ui.theme.ThemeManager

class MainActivity : ComponentActivity() {

    private lateinit var classifier: BanknoteClassifier
    private lateinit var serialOcr: BanknoteSerialOcr

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        val database = AppDatabase.getInstance(applicationContext)
        val scanRepository = ScanRepository(database.scanDao(), database.incidentDao())
        val policyProgressStore = PolicyProgressStore(applicationContext)
        classifier = BanknoteClassifier(applicationContext)
        serialOcr = BanknoteSerialOcr()

        setContent {
            val localizationManager = remember { LocalizationManager() }
            val themeManager = remember { ThemeManager(applicationContext) }
            val view = LocalView.current

            LaunchedEffect(themeManager.isDark) {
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
                        val navController = rememberNavController()
                        val cloudViewModel: CloudSyncViewModel = viewModel(
                            factory = viewModelFactory {
                                initializer {
                                    CloudSyncViewModel(
                                        cloudRepo = null,
                                        scanRepo = scanRepository,
                                        currentUserId = "",
                                        displayName = null,
                                        appContext = applicationContext
                                    )
                                }
                            }
                        )

                        AppNavHost(
                            navController = navController,
                            cloudViewModel = cloudViewModel,
                            policyProgressStore = policyProgressStore,
                            classifier = classifier,
                            serialOcr = serialOcr,
                            onDeleteAccount = {
                                cloudViewModel.deleteAccountCloudAndLocalData()
                            }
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
