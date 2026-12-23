package com.example.presentation.screens.splash

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.presentation.components.BrandLogo
import com.example.presentation.localization.Loc
import com.example.presentation.localization.LocalAppLanguage
import com.example.ui.theme.*
import kotlinx.coroutines.delay

/**
 * Calm, confident brand launch screen:
 * Clean lime-tinted ink surface, ETB Verify logo, crisp title, one tagline,
 * and a thin 4dp lime progress line. No fake floating shapes or neon blobs.
 */
@Composable
fun SplashScreen(
    onLaunchScanner: () -> Unit,
    onEnterDashboard: () -> Unit
) {
    val langManager = LocalAppLanguage.current
    val isAm = langManager.isAmharic()

    var progress by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        animate(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = tween(durationMillis = 950, easing = AppMotion.EaseOut)
        ) { value, _ ->
            progress = value
        }
        delay(180)
        onEnterDashboard()
    }

    ETBVerifyTheme(darkTheme = true) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(BrandInkDeep)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = AppSpace.xl)
                .testTag("splash_screen"),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(AppSpace.sm)
            ) {
                BrandLogo(
                    size = 72.dp,
                    modifier = Modifier.testTag("splash_brand_logo")
                )

                Spacer(modifier = Modifier.height(AppSpace.xs))

                Text(
                    text = Loc.appTitle(isAm),
                    style = MaterialTheme.typography.headlineMedium,
                    color = OnSurfaceDark,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = Loc.tagline(isAm),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedDark,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(AppSpace.xl))

                Box(
                    modifier = Modifier
                        .width(120.dp)
                        .height(4.dp)
                        .clip(AppRadius.pillShape)
                        .background(CardHighestDark)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress)
                            .fillMaxHeight()
                            .clip(AppRadius.pillShape)
                            .background(BrandLime)
                    )
                }
            }
        }
    }
}
