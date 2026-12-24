package com.example.presentation.auth

import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.example.presentation.components.BrandLogo
import com.example.presentation.components.GlowingAppBackground
import com.example.presentation.localization.Loc
import com.example.presentation.localization.LocalAppLanguage
import com.example.ui.theme.*
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

fun Context?.findActivity(): ComponentActivity? {
    var current = this
    while (current is ContextWrapper) {
        if (current is ComponentActivity) return current
        current = current.baseContext
    }
    return null
}

/**
 * Silent sign-in helper for returning users who already authorized this app.
 */
suspend fun attemptAutoSignIn(
    context: Context,
    auth: FirebaseAuth,
    onSignedIn: () -> Unit = {}
) {
    val activity = context.findActivity() ?: return
    val serverClientId = context.getString(R.string.default_web_client_id)
    val credentialManager = CredentialManager.create(context)
    val googleIdOption = GetGoogleIdOption.Builder()
        .setServerClientId(serverClientId)
        .setFilterByAuthorizedAccounts(true)
        .setAutoSelectEnabled(true)
        .build()

    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    try {
        val result = credentialManager.getCredential(activity, request)
        val credential = result.credential
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
            val firebaseCred = GoogleAuthProvider.getCredential(googleCred.idToken, null)
            auth.signInWithCredential(firebaseCred).await()
            onSignedIn()
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: NoCredentialException) {
        // Expected on first launch; leave user on interactive AuthScreen.
    } catch (e: GetCredentialCancellationException) {
        Log.w("Auth", "Silent Google sign-in cancelled", e)
    } catch (e: GetCredentialException) {
        Log.w("Auth", "Silent Google sign-in unavailable: ${e.message}")
    } catch (e: Exception) {
        Log.w("Auth", "Silent Google sign-in failed: ${e.message}")
    }
}

/**
 * Interactive Google Sign-In using Credential Manager GetSignInWithGoogleOption.
 */
suspend fun signInWithGoogleInteractive(
    context: Context,
    auth: FirebaseAuth,
    onError: (String) -> Unit
) {
    val activity = context.findActivity()
    if (activity == null) {
        onError("Unable to start sign-in from this screen.")
        return
    }
    val serverClientId = context.getString(R.string.default_web_client_id)
    val credentialManager = CredentialManager.create(context)
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    try {
        val result = credentialManager.getCredential(activity, request)
        val credential = result.credential
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
            val firebaseCred = GoogleAuthProvider.getCredential(googleCred.idToken, null)
            auth.signInWithCredential(firebaseCred).await()
        } else {
            onError("Unsupported sign-in credential received.")
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: GetCredentialCancellationException) {
        Log.w("Auth", "Google sign-in cancelled by user", e)
    } catch (e: GetCredentialException) {
        Log.e("Auth", "Google sign-in credential error", e)
        onError(e.message ?: "Google Sign-In failed. Please try again.")
    } catch (e: Exception) {
        Log.e("Auth", "Firebase Google auth error", e)
        onError(e.message ?: "Unable to connect to Firebase Auth.")
    }
}

/**
 * Signs out of both Firebase Auth and Credential Manager state safely.
 */
suspend fun signOutUser(context: Context, auth: FirebaseAuth) {
    withContext(NonCancellable) {
        try {
            CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
        } catch (e: Exception) {
            Log.w("Auth", "clearCredentialState failed: ${e.message}")
        } finally {
            auth.signOut()
        }
    }
}

@Composable
fun AuthScreen(
    auth: FirebaseAuth,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val langManager = LocalAppLanguage.current
    val themeManager = LocalAppTheme.current
    val isAm = langManager.isAmharic()
    val colors = ETBTheme.colors

    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        delay(500L)
        attemptAutoSignIn(context, auth)
    }

    GlowingAppBackground {
        Box(
            modifier = modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 16.dp)
                .testTag("auth_screen")
        ) {
            // Top controls row (theme & language)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { themeManager.toggleTheme() },
                    modifier = Modifier.testTag("auth_theme_toggle")
                ) {
                    Icon(
                        imageVector = if (themeManager.isDark) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                        contentDescription = if (themeManager.isDark) "Switch to light theme" else "Switch to dark theme",
                        tint = colors.textPrimary
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                FilledTonalButton(
                    onClick = { langManager.toggleLanguage() },
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = colors.card,
                        contentColor = colors.textPrimary
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("auth_language_toggle")
                ) {
                    Text(
                        text = if (isAm) "EN" else "አማርኛ",
                        fontFamily = if (isAm) PlusJakartaSans else NotoSansEthiopic,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
                    .align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Hero badge
                Box(
                    modifier = Modifier
                        .size(88.dp)
                        .clip(RoundedCornerShape(28.dp))
                        .background(
                            Brush.linearGradient(listOf(BrandLime, Color(0xFFD2DF14)))
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    BrandLogo(size = 56.dp)
                }

                Spacer(modifier = Modifier.height(24.dp))

                Text(
                    text = Loc.appTitle(isAm),
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.5).sp
                    ),
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    // [AM-REVIEW]
                    text = if (isAm) {
                        "የፍተሻ ታሪክዎን እና የሀሰተኛ ብር ማስጠንቀቂያዎችን በቀጥታ ለማመሳሰል በGoogle ይግቡ።"
                    } else {
                        "Sign in with Google to sync your scan history and receive live counterfeit alerts."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(28.dp))

                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = colors.card,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        AuthFeatureRow(
                            icon = Icons.Outlined.CloudSync,
                            // [AM-REVIEW]
                            title = if (isAm) "የቀጥታ የፍተሻ ማመሳሰል" else "Live cloud backup",
                            subtitle = if (isAm) "ፍተሻዎችዎ በስልኮች መካከል ይቀመጣሉ" else "Your scans stay backed up across devices"
                        )
                        HorizontalDivider(color = colors.border, thickness = 1.dp)
                        AuthFeatureRow(
                            icon = Icons.Outlined.Security,
                            // [AM-REVIEW]
                            title = if (isAm) "የማህበረሰብ ማስጠንቀቂያዎች" else "Real-time fraud alerts",
                            subtitle = if (isAm) "ተደጋጋሚ ቁጥሮችና የአደጋ ቦታዎች ወዲያው ይታያሉ" else "Hotspots and duplicate serials update live"
                        )
                        HorizontalDivider(color = colors.border, thickness = 1.dp)
                        AuthFeatureRow(
                            icon = Icons.Outlined.VerifiedUser,
                            // [AM-REVIEW]
                            title = if (isAm) "ግላዊነት የተጠበቀ" else "Private by design",
                            subtitle = if (isAm) "ማስታወሻዎችና ፎቶዎች ለእርስዎ ብቻ ይታያሉ" else "Notes and photos stay strictly private to you"
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                errorMessage?.let { msg ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.suspectBg,
                        border = BorderStroke(1.dp, colors.suspectFg.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 14.dp)
                            .testTag("auth_error_banner")
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.suspectFg,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            textAlign = TextAlign.Center
                        )
                    }
                }

                Button(
                    onClick = {
                        if (isLoading) return@Button
                        errorMessage = null
                        isLoading = true
                        scope.launch {
                            try {
                                signInWithGoogleInteractive(
                                    context = context,
                                    auth = auth,
                                    onError = { err -> errorMessage = err }
                                )
                            } finally {
                                isLoading = false
                            }
                        }
                    },
                    enabled = !isLoading,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrandLime,
                        contentColor = BrandInk,
                        disabledContainerColor = BrandLime.copy(alpha = 0.6f),
                        disabledContentColor = BrandInk.copy(alpha = 0.7f)
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("google_sign_in_button")
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = BrandInk
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = if (isAm) "በመግባት ላይ..." else "Signing in...",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(BrandInk),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "G",
                                color = BrandLime,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            // [AM-REVIEW]
                            text = if (isAm) "በGoogle ይቀጥሉ" else "Continue with Google",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AuthFeatureRow(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    val colors = ETBTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (colors.isDark) Color(0xFF252D18) else BrandLime.copy(alpha = 0.25f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (colors.isDark) BrandLime else BrandInk,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
    }
}
