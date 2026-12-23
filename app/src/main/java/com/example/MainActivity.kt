package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.rememberNavController
import com.example.data.firebase.CloudSyncRepository
import com.example.data.local.AppDatabase
import com.example.data.local.PolicyProgressStore
import com.example.data.repository.ScanRepository
import com.example.domain.classifier.BanknoteClassifier
import com.example.domain.ocr.BanknoteSerialOcr
import com.example.presentation.auth.AuthScreen
import com.example.presentation.auth.signOutUser
import com.example.presentation.localization.LocalAppLanguage
import com.example.presentation.localization.LocalizationManager
import com.example.presentation.navigation.AppNavHost
import com.example.presentation.viewmodel.CloudSyncViewModel
import com.example.ui.theme.ETBVerifyTheme
import com.example.ui.theme.LocalAppTheme
import com.example.ui.theme.ThemeManager
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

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
        val auth: FirebaseAuth = Firebase.auth
        classifier = BanknoteClassifier(applicationContext)
        serialOcr = BanknoteSerialOcr()

        setContent {
            val localizationManager = remember { LocalizationManager() }
            val themeManager = remember { ThemeManager(applicationContext) }
            val view = LocalView.current
            val appScope = rememberCoroutineScope()

            var currentUser by remember { mutableStateOf<FirebaseUser?>(auth.currentUser) }

            DisposableEffect(auth) {
                val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
                    currentUser = firebaseAuth.currentUser
                }
                auth.addAuthStateListener(listener)
                onDispose {
                    auth.removeAuthStateListener(listener)
                }
            }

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
                        val user = currentUser
                        if (user == null) {
                            AuthScreen(auth = auth)
                        } else {
                            key(user.uid) {
                                val navController = rememberNavController()
                                val cloudViewModel: CloudSyncViewModel = viewModel(
                                    key = user.uid,
                                    factory = viewModelFactory {
                                        initializer {
                                            val db = FirebaseFirestore.getInstance(
                                                applicationContext.getString(R.string.firestore_database_id)
                                            )
                                            val cloudRepo = CloudSyncRepository(db = db, auth = auth)
                                            CloudSyncViewModel(
                                                cloudRepo = cloudRepo,
                                                scanRepo = scanRepository,
                                                currentUserId = user.uid,
                                                displayName = user.displayName,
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
                                    userDisplayName = user.displayName ?: user.email,
                                    userEmail = user.email,
                                    userPhotoUrl = user.photoUrl?.toString(),
                                    onSignOut = {
                                        appScope.launch {
                                            signOutUser(applicationContext, auth)
                                        }
                                    },
                                    onDeleteAccount = {
                                        try {
                                            val dataResult = cloudViewModel.deleteAccountCloudAndLocalData()
                                            if (dataResult.isFailure) {
                                                return@AppNavHost dataResult
                                            }
                                            auth.currentUser?.delete()?.await()
                                            signOutUser(applicationContext, auth)
                                            Result.success(Unit)
                                        } catch (e: CancellationException) {
                                            throw e
                                        } catch (_: FirebaseAuthRecentLoginRequiredException) {
                                            Result.failure(
                                                Exception("For security, please sign out, sign back in with Google, and retry deleting your account.")
                                            )
                                        } catch (e: Exception) {
                                            Result.failure(e)
                                        }
                                    }
                                )
                            }
                        }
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
