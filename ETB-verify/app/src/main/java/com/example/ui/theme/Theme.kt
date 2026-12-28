package com.example.ui.theme

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.example.presentation.localization.LocalAppLanguage

/**
 * Persistent Light / Dark Theme Manager accessible across the whole app.
 */
class ThemeManager(context: Context? = null) {
    private val prefs = context?.getSharedPreferences("etb_verify_prefs", Context.MODE_PRIVATE)

    var isDark by mutableStateOf(prefs?.getBoolean(KEY_IS_DARK, true) ?: true)
        private set

    fun toggleTheme() {
        setDarkTheme(!isDark)
    }

    fun setDarkTheme(dark: Boolean) {
        isDark = dark
        prefs?.edit()?.putBoolean(KEY_IS_DARK, dark)?.apply()
    }

    private companion object {
        const val KEY_IS_DARK = "theme_is_dark"
    }
}

val LocalAppTheme = staticCompositionLocalOf { ThemeManager(null) }

object ETBTheme {
    val colors: ETBColorTokens
        @Composable
        @ReadOnlyComposable
        get() = LocalETBColors.current
}

private val ETBLightColorScheme = lightColorScheme(
    primary = BrandLime,
    onPrimary = BrandInk,
    primaryContainer = BrandInk,
    onPrimaryContainer = BrandWhite,
    secondary = GenuineGreen,
    onSecondary = BrandWhite,
    secondaryContainer = GenuineBgLight,
    onSecondaryContainer = GenuineGreen,
    tertiary = SuspectRed,
    onTertiary = BrandWhite,
    tertiaryContainer = SuspectBgLight,
    onTertiaryContainer = SuspectRed,
    surface = BrandOffWhite,
    onSurface = BrandInk,
    surfaceVariant = CardSubtleLight,
    onSurfaceVariant = MutedLight,
    surfaceContainerLowest = CardLight,
    surfaceContainerLow = CardSubtleLight,
    surfaceContainer = CardSubtleLight,
    surfaceContainerHigh = CardElevatedLight,
    surfaceContainerHighest = HairlineLight,
    outline = OutlineLight,
    outlineVariant = HairlineLight,
    background = BrandOffWhite,
    onBackground = BrandInk,
    error = SuspectRed,
    onError = BrandWhite
)

private val ETBDarkColorScheme = darkColorScheme(
    primary = BrandLime,
    onPrimary = BrandInk,
    primaryContainer = CardElevatedDark,
    onPrimaryContainer = OnSurfaceDark,
    secondary = GenuineGreenBright,
    onSecondary = BrandWhite,
    secondaryContainer = GenuineBgDark,
    onSecondaryContainer = GenuineGreenDark,
    tertiary = SuspectRedDark,
    onTertiary = BrandInk,
    surface = BrandInkDeep,
    onSurface = OnSurfaceDark,
    surfaceVariant = CardElevatedDark,
    onSurfaceVariant = MutedDark,
    surfaceContainerLowest = CardDark,
    surfaceContainerLow = CardElevatedDark,
    surfaceContainer = CardElevatedDark,
    surfaceContainerHigh = CardHighestDark,
    surfaceContainerHighest = HairlineDark,
    outline = MutedDark,
    outlineVariant = HairlineDark,
    background = BrandInkDeep,
    onBackground = OnSurfaceDark,
    error = SuspectRedDark,
    onError = BrandInk
)

val AppShapes = Shapes(
    small = AppRadius.smallShape,
    medium = AppRadius.mediumShape,
    large = AppRadius.largeShape,
    extraLarge = AppRadius.largeShape
)

@Composable
fun ETBVerifyTheme(
    darkTheme: Boolean = LocalAppTheme.current.isDark,
    content: @Composable () -> Unit
) {
    val isAm = LocalAppLanguage.current.isAmharic()
    val colorScheme = if (darkTheme) ETBDarkColorScheme else ETBLightColorScheme
    val etbColors = if (darkTheme) DarkETBColors else LightETBColors
    val typography = buildAppTypography(isAmharic = isAm)

    CompositionLocalProvider(LocalETBColors provides etbColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = AppShapes,
            content = content
        )
    }
}

@Composable
fun CounterWatchTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    ETBVerifyTheme(darkTheme = darkTheme, content = content)
}

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    ETBVerifyTheme(darkTheme = darkTheme, content = content)
}
