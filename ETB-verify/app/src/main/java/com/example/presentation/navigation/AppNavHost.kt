package com.example.presentation.navigation

import androidx.compose.runtime.*
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.example.data.local.PolicyProgressStore
import com.example.data.local.ScanRecordEntity
import com.example.data.repository.IntelligenceRepository
import com.example.data.repository.ScanRepository
import com.example.domain.classifier.BanknoteClassifier
import com.example.domain.model.ClassificationResult
import com.example.domain.ocr.BanknoteSerialOcr
import com.example.presentation.screens.alerts.AlertsScreen
import com.example.presentation.screens.analytics.IntelligenceScreen
import com.example.presentation.screens.history.ScanHistoryScreen
import com.example.presentation.screens.home.HomeScreen
import com.example.presentation.screens.manual.ManualGuideScreen
import com.example.presentation.screens.map.FraudMapScreen
import com.example.presentation.screens.policy.PolicyCenterScreen
import com.example.presentation.screens.policy.PolicyCenterTab
import com.example.presentation.screens.police.PoliceHelpScreen
import com.example.presentation.screens.report.IncidentReportScreen
import com.example.presentation.screens.result.InspectionResultScreen
import com.example.presentation.screens.scanner.ScannerScreen
import com.example.presentation.screens.splash.SplashScreen
import kotlinx.coroutines.launch

/**
 * Composable navigation host managing app routing across screens.
 */
@Composable
fun AppNavHost(
    navController: NavHostController,
    scanRepo: ScanRepository,
    intelRepo: IntelligenceRepository,
    policyProgressStore: PolicyProgressStore,
    classifier: BanknoteClassifier,
    serialOcr: BanknoteSerialOcr
) {
    val coroutineScope = rememberCoroutineScope()
    val scans by scanRepo.allScans.collectAsState(initial = emptyList())
    val totalCount by scanRepo.totalCount.collectAsState(initial = 0)
    val genuineCount by scanRepo.genuineCount.collectAsState(initial = 0)
    val counterfeitCount by scanRepo.counterfeitCount.collectAsState(initial = 0)
    val localIncidents by scanRepo.allIncidents.collectAsState(initial = emptyList())

    var currentInspectionResult by remember {
        mutableStateOf<ClassificationResult?>(null)
    }

    NavHost(
        navController = navController,
        startDestination = Routes.SPLASH
    ) {
        composable(Routes.SPLASH) {
            SplashScreen(
                onLaunchScanner = { navController.navigate(Routes.SCANNER) },
                onEnterDashboard = { navController.navigate(Routes.HOME) }
            )
        }

        composable(Routes.HOME) {
            HomeScreen(
                scans = scans,
                totalCount = if (totalCount == 0) scans.size else totalCount,
                genuineCount = if (genuineCount == 0) scans.count { it.isGenuine } else genuineCount,
                counterfeitCount = if (counterfeitCount == 0) scans.count { !it.isGenuine } else counterfeitCount,
                onNavigateToScan = { navController.navigate(Routes.SCANNER) },
                onNavigateToMap = { navController.navigate(Routes.FRAUD_MAP) },
                onNavigateToReport = { navController.navigate(Routes.REPORT) },
                onNavigateToGuide = { navController.navigate(Routes.MANUAL_GUIDE) },
                onNavigateToAlerts = { navController.navigate(Routes.ALERTS) },
                onNavigateToIntel = { navController.navigate(Routes.INTELLIGENCE) },
                onNavigateToHistory = { navController.navigate(Routes.HISTORY) },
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
                        defects = if (scan.defectsSummary.isNotBlank()) listOf(scan.defectsSummary) else emptyList()
                    )
                    navController.navigate(Routes.RESULT)
                }
            )
        }

        composable(Routes.SCANNER) {
            ScannerScreen(
                classifier = classifier,
                serialOcr = serialOcr,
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
                    coroutineScope.launch {
                        scanRepo.saveScan(
                            ScanRecordEntity(
                                denomination = result.denomination,
                                isGenuine = result.isGenuine,
                                confidence = result.confidence,
                                serialNumber = result.serialNumber,
                                timestamp = result.timestamp,
                                locationName = result.locationName,
                                defectsSummary = result.defects.joinToString(" • ")
                            )
                        )
                    }
                    navController.navigate(Routes.RESULT)
                },
                onBatchScanSaved = { result ->
                    coroutineScope.launch {
                        scanRepo.saveScan(
                            ScanRecordEntity(
                                denomination = result.denomination,
                                isGenuine = result.isGenuine,
                                confidence = result.confidence,
                                serialNumber = result.serialNumber,
                                timestamp = result.timestamp,
                                locationName = result.locationName,
                                defectsSummary = result.defects.joinToString(" • ")
                            )
                        )
                    }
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
                    onReportToPolice = {
                        if (!result.isGenuine && !result.isUncertain) {
                            navController.navigate(Routes.POLICE_HELP)
                        }
                    },
                    onOpenPolicyCenter = {
                        navController.navigate(Routes.policyCenterRoute(PolicyCenterTab.POLICY.name))
                    },
                    onBackClick = { navController.popBackStack() }
                )
            }
        }

        composable(Routes.POLICE_HELP) {
            val result = currentInspectionResult
            if (result == null || result.isGenuine || result.isUncertain) {
                LaunchedEffect(Unit) {
                    navController.popBackStack()
                }
                Box(modifier = Modifier.fillMaxSize())
            } else {
                PoliceHelpScreen(
                    result = result,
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
                intelRepo = intelRepo,
                localIncidents = localIncidents,
                onNavigateToHome = { navController.navigate(Routes.HOME) },
                onNavigateToScan = { navController.navigate(Routes.SCANNER) },
                onNavigateToAlerts = { navController.navigate(Routes.ALERTS) },
                onNavigateToIntel = { navController.navigate(Routes.INTELLIGENCE) },
                onReportIncidentClick = { navController.navigate(Routes.REPORT) }
            )
        }

        composable(Routes.REPORT) {
            IncidentReportScreen(
                initialSerial = currentInspectionResult?.serialNumber ?: "",
                initialDenom = currentInspectionResult?.denomination ?: 200,
                scanResult = currentInspectionResult,
                onSubmitReport = { report ->
                    scanRepo.reportIncident(report)
                },
                onBackClick = { navController.popBackStack() }
            )
        }

        composable(Routes.ALERTS) {
            AlertsScreen(
                intelRepo = intelRepo,
                onNavigateToHome = { navController.navigate(Routes.HOME) },
                onNavigateToScan = { navController.navigate(Routes.SCANNER) },
                onNavigateToMap = { navController.navigate(Routes.FRAUD_MAP) },
                onNavigateToIntel = { navController.navigate(Routes.INTELLIGENCE) },
                onInspectGuideClick = { navController.navigate(Routes.MANUAL_GUIDE) }
            )
        }

        composable(Routes.INTELLIGENCE) {
            IntelligenceScreen(
                intelRepo = intelRepo,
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
                    coroutineScope.launch {
                        scanRepo.deleteScan(id)
                    }
                },
                onBackClick = { navController.popBackStack() }
            )
        }
    }
}
