package com.moneytask.app.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Light Palette — Warm off-white surfaces with trustworthy Forest Emerald primary
val LightPrimary = Color(0xFF0B6E4F)
val LightOnPrimary = Color(0xFFFFFFFF)
val LightPrimaryContainer = Color(0xFFCBEFE0)
val LightOnPrimaryContainer = Color(0xFF042E1F)

val LightSecondary = Color(0xFF3A6156)
val LightOnSecondary = Color(0xFFFFFFFF)
val LightSecondaryContainer = Color(0xFFD9EAE4)
val LightOnSecondaryContainer = Color(0xFF14352C)

val LightTertiary = Color(0xFF3E5F8A)
val LightOnTertiary = Color(0xFFFFFFFF)
val LightTertiaryContainer = Color(0xFFD9E6F7)
val LightOnTertiaryContainer = Color(0xFF122B4B)

val LightError = Color(0xFFB3261E)
val LightOnError = Color(0xFFFFFFFF)
val LightErrorContainer = Color(0xFFF9DEDC)
val LightOnErrorContainer = Color(0xFF410E0B)

val LightBackground = Color(0xFFF7F9F8)
val LightOnBackground = Color(0xFF111C17)
val LightSurface = Color(0xFFFFFFFF)
val LightOnSurface = Color(0xFF111C17)
val LightSurfaceVariant = Color(0xFFE7EEFA)
val LightOnSurfaceVariant = Color(0xFF4C5D55)
val LightSurfaceContainerLowest = Color(0xFFFFFFFF)
val LightSurfaceContainerLow = Color(0xFFF1F5F3)
val LightSurfaceContainer = Color(0xFFEAEFEA)
val LightSurfaceContainerHigh = Color(0xFFE1E8E4)
val LightOutline = Color(0xFF7B8C84)
val LightOutlineVariant = Color(0xFFD5DFDA)

// Dark Palette — Deep slate-charcoal surfaces with readable mint-emerald accent
val DarkPrimary = Color(0xFF5AD3A3)
val DarkOnPrimary = Color(0xFF003825)
val DarkPrimaryContainer = Color(0xFF08523A)
val DarkOnPrimaryContainer = Color(0xFFB7F3D9)

val DarkSecondary = Color(0xFFA2C9BC)
val DarkOnSecondary = Color(0xFF0F352B)
val DarkSecondaryContainer = Color(0xFF234B40)
val DarkOnSecondaryContainer = Color(0xFFC8EDE1)

val DarkTertiary = Color(0xFFA4C4EC)
val DarkOnTertiary = Color(0xFF112F52)
val DarkTertiaryContainer = Color(0xFF28466B)
val DarkOnTertiaryContainer = Color(0xFFD7E7FA)

val DarkError = Color(0xFFF2B8B5)
val DarkOnError = Color(0xFF601410)
val DarkErrorContainer = Color(0xFF8C1D18)
val DarkOnErrorContainer = Color(0xFFF9DEDC)

val DarkBackground = Color(0xFF0D1210)
val DarkOnBackground = Color(0xFFE6EFEA)
val DarkSurface = Color(0xFF131A17)
val DarkOnSurface = Color(0xFFE6EFEA)
val DarkSurfaceVariant = Color(0xFF222D28)
val DarkOnSurfaceVariant = Color(0xFF9EB0A7)
val DarkSurfaceContainerLowest = Color(0xFF0A0F0D)
val DarkSurfaceContainerLow = Color(0xFF161F1B)
val DarkSurfaceContainer = Color(0xFF1B2521)
val DarkSurfaceContainerHigh = Color(0xFF232F2A)
val DarkOutline = Color(0xFF687971)
val DarkOutlineVariant = Color(0xFF2B3832)

val MoneyTaskLightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    secondary = LightSecondary,
    onSecondary = LightOnSecondary,
    secondaryContainer = LightSecondaryContainer,
    onSecondaryContainer = LightOnSecondaryContainer,
    tertiary = LightTertiary,
    onTertiary = LightOnTertiary,
    tertiaryContainer = LightTertiaryContainer,
    onTertiaryContainer = LightOnTertiaryContainer,
    error = LightError,
    onError = LightOnError,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightOnErrorContainer,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLowest = LightSurfaceContainerLowest,
    surfaceContainerLow = LightSurfaceContainerLow,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
)

val MoneyTaskDarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    tertiary = DarkTertiary,
    onTertiary = DarkOnTertiary,
    tertiaryContainer = DarkTertiaryContainer,
    onTertiaryContainer = DarkOnTertiaryContainer,
    error = DarkError,
    onError = DarkOnError,
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkOnErrorContainer,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLowest = DarkSurfaceContainerLowest,
    surfaceContainerLow = DarkSurfaceContainerLow,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
)

@Immutable
data class MoneyTaskSemanticColors(
    val income: Color,
    val incomeContainer: Color,
    val onIncomeContainer: Color,
    val expense: Color,
    val expenseContainer: Color,
    val onExpenseContainer: Color,
    val transfer: Color,
    val transferContainer: Color,
    val onTransferContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val completedNeutral: Color,
    val completedNeutralContainer: Color,
    val onCompletedNeutralContainer: Color,
)

val LightSemanticColors = MoneyTaskSemanticColors(
    income = Color(0xFF0E7A4E),
    incomeContainer = Color(0xFFD5F2E4),
    onIncomeContainer = Color(0xFF063D26),
    expense = Color(0xFFB53B2F),
    expenseContainer = Color(0xFFFAE0DD),
    onExpenseContainer = Color(0xFF56150E),
    transfer = Color(0xFF2B5B8C),
    transferContainer = Color(0xFFDCE8F6),
    onTransferContainer = Color(0xFF112C48),
    warning = Color(0xFF9A5B00),
    warningContainer = Color(0xFFFBE9CA),
    onWarningContainer = Color(0xFF472700),
    completedNeutral = Color(0xFF42544C),
    completedNeutralContainer = Color(0xFFE4ECE8),
    onCompletedNeutralContainer = Color(0xFF1F2D27),
)

val DarkSemanticColors = MoneyTaskSemanticColors(
    income = Color(0xFF63DCAA),
    incomeContainer = Color(0xFF114731),
    onIncomeContainer = Color(0xFFC2F5DE),
    expense = Color(0xFFF28E82),
    expenseContainer = Color(0xFF5A1E18),
    onExpenseContainer = Color(0xFFFCD9D5),
    transfer = Color(0xFF8AB8E8),
    transferContainer = Color(0xFF193756),
    onTransferContainer = Color(0xFFD4E6FA),
    warning = Color(0xFFF2BC6B),
    warningContainer = Color(0xFF4D3105),
    onWarningContainer = Color(0xFFFDE6C2),
    completedNeutral = Color(0xFF9EB0A7),
    completedNeutralContainer = Color(0xFF26332D),
    onCompletedNeutralContainer = Color(0xFFD8E5DF),
)

val LocalMoneyTaskSemanticColors = staticCompositionLocalOf { LightSemanticColors }
