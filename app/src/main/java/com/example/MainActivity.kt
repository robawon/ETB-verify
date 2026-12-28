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
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.rememberNavController
import com.example.di.AppContainer
import com.example.presentation.localization.LocalAppLanguage
import com.example.presentation.navigation.AppNavHost
import com.example.presentation.viewmodel.CloudSyncViewModel
import com.example.ui.theme.ETBVerifyTheme
import com.example.ui.theme.LocalAppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Single-activity entry point hosting navigation, theme/language providers, and DI container lifecycle.
 */
class MainActivity : ComponentActivity() {

    private lateinit var appContainer: AppContainer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        appContainer = AppContainer(applicationContext)
        lifecycleScope.launch(Dispatchers.IO) {
            appContainer.paymentCheckStore.pruneInvalidVerdicts()
        }

        setContent {
            val localizationManager = remember { appContainer.localizationManager }
            val themeManager = remember { appContainer.themeManager }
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
                                        scanRepo = appContainer.scanRepository,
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
                            policyProgressStore = appContainer.policyProgressStore,
                            classifier = appContainer.classifier,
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
        if (::appContainer.isInitialized) {
            appContainer.close()
        }
    }
}
