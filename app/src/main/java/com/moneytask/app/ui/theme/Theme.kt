package com.moneytask.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalContext

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark"),
}

@Composable
fun MoneyTaskTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> MoneyTaskDarkColorScheme
        else -> MoneyTaskLightColorScheme
    }

    val semanticColors = if (darkTheme) DarkSemanticColors else LightSemanticColors
    val spacing = MoneyTaskSpacing()

    CompositionLocalProvider(
        LocalMoneyTaskSemanticColors provides semanticColors,
        LocalMoneyTaskSpacing provides spacing,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MoneyTaskTypography,
            shapes = MoneyTaskShapes,
            content = content,
        )
    }
}

object MoneyTaskThemeTokens {
    val semantic: MoneyTaskSemanticColors
        @Composable
        @ReadOnlyComposable
        get() = LocalMoneyTaskSemanticColors.current

    val spacing: MoneyTaskSpacing
        @Composable
        @ReadOnlyComposable
        get() = LocalMoneyTaskSpacing.current
}
