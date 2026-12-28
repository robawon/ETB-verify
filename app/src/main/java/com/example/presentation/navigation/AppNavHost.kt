package com.example.presentation.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.example.data.local.PolicyProgressStore
import com.example.data.local.ScanRecordEntity
import com.example.domain.classifier.BanknoteClassifier
import com.example.domain.model.ClassificationResult
import com.example.presentation.screens.alerts.AlertsScreen
import com.example.presentation.screens.analytics.IntelligenceScreen
import com.example.presentation.screens.history.ScanHistoryScreen
import com.example.presentation.screens.home.HomeScreen
import com.example.presentation.screens.manual.ManualGuideScreen
import com.example.presentation.screens.map.FraudMapScreen
import com.example.presentation.screens.payment.PaymentCheckScreen
import com.example.presentation.screens.policy.PolicyCenterScreen
import com.example.presentation.screens.policy.PolicyCenterTab
import com.example.presentation.screens.report.IncidentReportScreen
import com.example.presentation.screens.result.InspectionResultScreen
import com.example.presentation.screens.scanner.ScannerScreen
import com.example.presentation.screens.serial.SerialLookupScreen
import com.example.presentation.screens.settings.SettingsScreen
import com.example.presentation.screens.splash.SplashScreen
import com.example.presentation.viewmodel.CloudSyncViewModel
import com.example.presentation.viewmodel.UiState

/**
 * Composable navigation host managing app routing across authenticated screens
 * wired to live Firebase Firestore sync.
 */
@Composable
fun AppNavHost(
    navController: NavHostController,
    cloudViewModel: CloudSyncViewModel,
    policyProgressStore: PolicyProgressStore,
    classifier: BanknoteClassifier,
    userDisplayName: String? = null,
    userEmail: String? = null,
    userPhotoUrl: String? = null,
    onSignOut: () -> Unit = {},
    onDeleteAccount: suspend () -> Result<Unit> = { Result.success(Unit) }
) {
    val scans by cloudViewModel.mergedScans.collectAsStateWithLifecycle()
    val hotspots by cloudViewModel.hotspots.collectAsStateWithLifecycle()
    val duplicateAlerts by cloudViewModel.duplicateAlerts.collectAsStateWithLifecycle()
    val communityAlertsState by cloudViewModel.communityAlertsState.collectAsStateWithLifecycle()
    val communityAlerts = (communityAlertsState as? UiState.Success)?.data.orEmpty()
    val isAlertsLoading by cloudViewModel.isAlertsLoading.collectAsStateWithLifecycle()
    val alertsError by cloudViewModel.alertsError.collectAsStateWithLifecycle()
    val syncMessage by cloudViewModel.syncMessage.collectAsStateWithLifecycle()
    val errorMessage by cloudViewModel.errorMessage.collectAsStateWithLifecycle()
    val cloudScansCount by cloudViewModel.cloudScansCount.collectAsStateWithLifecycle()
    val incidentsCount by cloudViewModel.incidentsCount.collectAsStateWithLifecycle()
    val pendingReportsCount by cloudViewModel.pendingReportsCount.collectAsStateWithLifecycle()
    val isCloudScansLoading by cloudViewModel.isCloudScansLoading.collectAsStateWithLifecycle()
    val isBusy by cloudViewModel.isBusy.collectAsStateWithLifecycle()
    val isCloudEnabled = cloudViewModel.isCloudEnabled

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(syncMessage, errorMessage) {
        val message = errorMessage ?: syncMessage
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            cloudViewModel.clearMessages()
        }
    }

    var currentInspectionResult by remember {
        mutableStateOf<ClassificationResult?>(null)
    }

    val totalCount = scans.size
    val genuineCount = remember(scans) { scans.count { it.isGenuine } }
    val counterfeitCount = remember(scans) { scans.count { !it.isGenuine } }

    Box(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = Routes.SPLASH
        ) {
            composable(Routes.SPLASH) {
                SplashScreen(
                    onLaunchScanner = {
                        navController.navigate(Routes.SCANNER) {
                            popUpTo(Routes.SPLASH) { inclusive = true }
                        }
                    },
                    onEnterDashboard = {
                        navController.navigate(Routes.HOME) {
                            popUpTo(Routes.SPLASH) { inclusive = true }
                        }
                    }
                )
            }

            composable(Routes.HOME) {
                HomeScreen(
                    scans = scans,
                    totalCount = totalCount,
                    genuineCount = genuineCount,
                    counterfeitCount = counterfeitCount,
                    liveHotspots = hotspots,
                    isCloudEnabled = isCloudEnabled,
                    userDisplayName = userDisplayName,
                    onSignOut = onSignOut,
                    onNavigateToSettings = { navController.navigate(Routes.SETTINGS) },
                    onNavigateToScan = { navController.navigate(Routes.SCANNER) },
                    onNavigateToMap = { navController.navigate(Routes.FRAUD_MAP) },
                    onNavigateToReport = { navController.navigate(Routes.REPORT) },
                    onNavigateToGuide = { navController.navigate(Routes.MANUAL_GUIDE) },
                    onNavigateToAlerts = { navController.navigate(Routes.ALERTS) },
                    onNavigateToIntel = { navController.navigate(Routes.INTELLIGENCE) },
                    onNavigateToHistory = { navController.navigate(Routes.HISTORY) },
                    onNavigateToSerialLookup = { navController.navigate(Routes.serialLookupRoute()) },
                    onNavigateToPaymentCheck = { navController.navigate(Routes.PAYMENT_CHECK) },
                    onNavigateToPolicyCenter = { tab ->
                        navController.navigate(Routes.policyCenterRoute(tab.name))
                    },
                    onScanDetailClick = { scan ->
                        currentInspectionResult = ClassificationResult(
                            label = if (scan.isGenuine) "genuine_${scan.denomination}_etb" else "counterfeit_${scan.denomination}_etb",
                            isGenuine = scan.isGenuine,
                            denomination = scan.denomination,
                            confidence = scan.confidence,
                            serialNumber = scan.serialNumber,
                            timestamp = scan.timestamp,
                            defects = if (scan.defectsSummary.isNotBlank()) listOf(scan.defectsSummary) else emptyList(),
                            imagePath = scan.imageUri
                        )
                        navController.navigate(Routes.RESULT)
                    }
                )
            }

            composable(Routes.SCANNER) {
                ScannerScreen(
                    classifier = classifier,
                    onBackClick = { navController.popBackStack() },
                    onNavigate = { route ->
                        when (route) {
                            "home" -> navController.navigate(Routes.HOME) {
                                popUpTo(Routes.HOME) { inclusive = true }
                            }
                            "fraud_map" -> navController.navigate(Routes.FRAUD_MAP)
                            "alerts" -> navController.navigate(Routes.ALERTS)
                            "intelligence" -> navController.navigate(Routes.INTELLIGENCE)
                        }
                    },
                    onInspectionResult = { result ->
                        currentInspectionResult = result
                        cloudViewModel.saveScan(
                            ScanRecordEntity(
                                denomination = result.denomination,
                                isGenuine = result.isGenuine,
                                confidence = result.confidence,
                                serialNumber = result.serialNumber,
                                timestamp = result.timestamp,
                                locationName = result.locationName,
                                defectsSummary = result.defects.joinToString(" • "),
                                imageUri = result.imagePath
                            )
                        )
                        navController.navigate(Routes.RESULT)
                    },
                    onBatchScanSaved = { result ->
                        cloudViewModel.saveScan(
                            ScanRecordEntity(
                                denomination = result.denomination,
                                isGenuine = result.isGenuine,
                                confidence = result.confidence,
                                serialNumber = result.serialNumber,
                                timestamp = result.timestamp,
                                locationName = result.locationName,
                                defectsSummary = result.defects.joinToString(" • "),
                                imageUri = result.imagePath
                            )
                        )
                    }
                )
            }

            composable(Routes.RESULT) {
                val result = currentInspectionResult
                if (result == null) {
                    LaunchedEffect(Unit) {
                        navController.popBackStack()
                    }
                    Box(modifier = Modifier.fillMaxSize())
                } else {
                    InspectionResultScreen(
                        result = result,
                        onScanNext = {
                            navController.navigate(Routes.SCANNER) {
                                popUpTo(Routes.HOME)
                            }
                        },
                        onBroadcastHeatmap = { navController.navigate(Routes.FRAUD_MAP) },
                        onReportThisNote = { navController.navigate(Routes.REPORT) },
                        onCheckSerial = { serial ->
                            navController.navigate(Routes.serialLookupRoute(serial))
                        },
                        onOpenPolicyCenter = {
                            navController.navigate(Routes.policyCenterRoute(PolicyCenterTab.POLICY.name))
                        },
                        onResultUpdated = { updated ->
                            currentInspectionResult = updated
                            cloudViewModel.saveScan(
                                ScanRecordEntity(
                                    denomination = updated.denomination,
                                    isGenuine = updated.isGenuine,
                                    confidence = updated.confidence,
                                    serialNumber = updated.serialNumber,
                                    timestamp = updated.timestamp,
                                    locationName = updated.locationName,
                                    defectsSummary = updated.defects.joinToString(" • "),
                                    imageUri = updated.imagePath
                                )
                            )
                        },
                        onBackClick = { navController.popBackStack() }
                    )
                }
            }

            composable(Routes.MANUAL_GUIDE) {
                ManualGuideScreen(
                    onBackClick = { navController.popBackStack() },
                    onReportIncident = { navController.navigate(Routes.REPORT) },
                    onOpenPolicyCenter = {
                        navController.navigate(Routes.policyCenterRoute(PolicyCenterTab.LEARN.name))
                    }
                )
            }

            composable(
                route = Routes.POLICY_CENTER_WITH_TAB,
                arguments = listOf(
                    navArgument("tab") {
                        type = NavType.StringType
                        defaultValue = PolicyCenterTab.LEARN.name
                    }
                )
            ) { backStackEntry ->
                val tabArg = backStackEntry.arguments?.getString("tab") ?: PolicyCenterTab.LEARN.name
                val initialTab = runCatching { PolicyCenterTab.valueOf(tabArg) }.getOrDefault(PolicyCenterTab.LEARN)
                PolicyCenterScreen(
                    progressStore = policyProgressStore,
                    initialTab = initialTab,
                    onBackClick = { navController.popBackStack() },
                    onOpenManualGuide = { navController.navigate(Routes.MANUAL_GUIDE) },
                    onNavigateToReport = { navController.navigate(Routes.REPORT) },
                    onOpenScanner = { navController.navigate(Routes.SCANNER) }
                )
            }

            composable(Routes.FRAUD_MAP) {
                FraudMapScreen(
                    liveHotspots = hotspots,
                    isLoading = isAlertsLoading,
                    errorMessage = alertsError,
                    onNavigateToHome = { navController.navigate(Routes.HOME) },
                    onNavigateToScan = { navController.navigate(Routes.SCANNER) },
                    onNavigateToAlerts = { navController.navigate(Routes.ALERTS) },
                    onNavigateToIntel = { navController.navigate(Routes.INTELLIGENCE) },
                    onReportIncidentClick = { navController.navigate(Routes.REPORT) }
                )
            }

            composable(Routes.REPORT) {
                IncidentReportScreen(
                    initialSerial = "",
                    initialDenom = currentInspectionResult?.denomination ?: 200,
                    scanResult = currentInspectionResult,
                    onSubmitReport = { report ->
                        cloudViewModel.submitIncident(report)
                    },
                    onBackClick = { navController.popBackStack() }
                )
            }

            composable(Routes.ALERTS) {
                AlertsScreen(
                    liveHotspots = hotspots,
                    isCloudEnabled = isCloudEnabled,
                    isLoading = isAlertsLoading,
                    errorMessage = alertsError,
                    onNavigateToHome = { navController.navigate(Routes.HOME) },
                    onNavigateToScan = { navController.navigate(Routes.SCANNER) },
                    onNavigateToMap = { navController.navigate(Routes.FRAUD_MAP) },
                    onNavigateToIntel = { navController.navigate(Routes.INTELLIGENCE) },
                    onInspectGuideClick = { navController.navigate(Routes.MANUAL_GUIDE) },
                    onCheckSerialClick = { navController.navigate(Routes.serialLookupRoute()) }
                )
            }

            composable(Routes.INTELLIGENCE) {
                IntelligenceScreen(
                    liveHotspots = hotspots,
                    liveDuplicateAlerts = duplicateAlerts,
                    isLoading = isAlertsLoading,
                    errorMessage = alertsError,
                    onNavigateToHome = { navController.navigate(Routes.HOME) },
                    onNavigateToScan = { navController.navigate(Routes.SCANNER) },
                    onNavigateToMap = { navController.navigate(Routes.FRAUD_MAP) },
                    onNavigateToAlerts = { navController.navigate(Routes.ALERTS) }
                )
            }

            composable(Routes.HISTORY) {
                ScanHistoryScreen(
                    scans = scans,
                    onDeleteScan = { id ->
                        cloudViewModel.deleteScan(id)
                    },
                    onNavigateToScan = { navController.navigate(Routes.SCANNER) },
                    onCheckSerial = { serial ->
                        navController.navigate(Routes.serialLookupRoute(serial))
                    },
                    onReportScan = { scan ->
                        currentInspectionResult = ClassificationResult(
                            label = if (scan.isGenuine) "genuine_${scan.denomination}_etb" else "counterfeit_${scan.denomination}_etb",
                            isGenuine = scan.isGenuine,
                            denomination = scan.denomination,
                            confidence = scan.confidence,
                            serialNumber = scan.serialNumber,
                            timestamp = scan.timestamp,
                            locationName = scan.locationName,
                            defects = if (scan.defectsSummary.isNotBlank()) listOf(scan.defectsSummary) else emptyList(),
                            imagePath = scan.imageUri
                        )
                        navController.navigate(Routes.REPORT)
                    },
                    onBackClick = { navController.popBackStack() }
                )
            }

            composable(Routes.SETTINGS) {
                SettingsScreen(
                    displayName = userDisplayName,
                    email = userEmail,
                    photoUrl = userPhotoUrl,
                    syncedScansCount = if (isCloudEnabled) cloudScansCount else totalCount,
                    incidentsCount = incidentsCount,
                    pendingReportsCount = pendingReportsCount,
                    isCloudEnabled = isCloudEnabled,
                    isSyncLoading = isCloudScansLoading,
                    syncErrorMessage = alertsError,
                    isBusy = isBusy,
                    onRefreshSync = { cloudViewModel.refreshCloudProfile() },
                    onOpenPolicyCenter = {
                        navController.navigate(Routes.policyCenterRoute(PolicyCenterTab.POLICY.name))
                    },
                    onSignOut = onSignOut,
                    onDeleteAccount = onDeleteAccount,
                    onBackClick = { navController.popBackStack() }
                )
            }

            composable(
                route = Routes.SERIAL_LOOKUP_WITH_QUERY,
                arguments = listOf(
                    navArgument("serial") {
                        type = NavType.StringType
                        defaultValue = ""
                    }
                )
            ) { backStackEntry ->
                val initialSerial = backStackEntry.arguments?.getString("serial").orEmpty()
                SerialLookupScreen(
                    initialSerial = initialSerial,
                    communityAlerts = communityAlerts,
                    scans = scans,
                    isAlertsLoading = isAlertsLoading,
                    alertsError = alertsError,
                    onReportSerial = { typedSerial ->
                        currentInspectionResult = ClassificationResult(
                            label = "counterfeit_200_etb",
                            isGenuine = false,
                            denomination = 200,
                            confidence = 0f,
                            serialNumber = typedSerial,
                            isUncertain = true,
                            uncertainReason = "Reported via manual serial lookup."
                        )
                        navController.navigate(Routes.REPORT)
                    },
                    onNavigateToScan = { navController.navigate(Routes.SCANNER) },
                    onBackClick = { navController.popBackStack() }
                )
            }

            composable(Routes.PAYMENT_CHECK) {
                PaymentCheckScreen(
                    onBackClick = { navController.popBackStack() }
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 84.dp, start = 16.dp, end = 16.dp)
        )
    }
}
