package com.example.ui.lumo

import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import com.example.ui.theme.LocalLiquidGlass

/**
 * Provides Expressive Crystal tokens ([MaterialTheme.colorScheme], [LocalLiquidGlass],
 * and [MaterialTheme.typography]) to all generated Lumo UI primitives without introducing
 * a second isolated theme system.
 */
@Composable
fun ProvideCrystalLumoTokens(content: @Composable () -> Unit) {
    val colors = crystalBridgedLumoColors()
    val typography = crystalBridgedLumoTypography()
    val selectionColors = rememberTextSelectionColors(colors)

    CompositionLocalProvider(
        LocalColors provides colors,
        LocalTypography provides typography,
        LocalTextSelectionColors provides selectionColors,
        LocalContentColor provides colors.onBackground,
        LocalTextStyle provides typography.body1,
        content = content
    )
}

@Composable
internal fun crystalBridgedLumoColors(): Colors {
    val scheme = MaterialTheme.colorScheme
    val glass = LocalLiquidGlass.current
    return remember(scheme, glass) {
        Colors(
            primary = scheme.primary,
            onPrimary = scheme.onPrimary,
            secondary = glass.groupedSubSurface,
            onSecondary = scheme.onSurface,
            tertiary = scheme.tertiary,
            onTertiary = scheme.onTertiary,
            error = scheme.error,
            onError = scheme.onError,
            success = scheme.primary,
            onSuccess = scheme.onPrimary,
            disabled = scheme.onSurface.copy(alpha = 0.12f),
            onDisabled = scheme.onSurface.copy(alpha = 0.44f),
            surface = glass.glassSurfaceElevated,
            onSurface = scheme.onSurface,
            background = scheme.background,
            onBackground = scheme.onBackground,
            outline = glass.glassBorder,
            transparent = androidx.compose.ui.graphics.Color.Transparent,
            white = White,
            black = Black,
            text = scheme.onSurface,
            textSecondary = glass.secondaryText,
            textDisabled = scheme.onSurface.copy(alpha = 0.42f),
            scrim = Black.copy(alpha = if (glass.isDark) 0.62f else 0.34f),
            elevation = glass.shadowColor.copy(alpha = 1f)
        )
    }
}

@Composable
internal fun crystalBridgedLumoTypography(): Typography {
    val appType = MaterialTheme.typography
    return remember(appType) {
        Typography(
            h1 = appType.headlineMedium,
            h2 = appType.titleLarge,
            h3 = appType.titleMedium,
            h4 = appType.titleSmall,
            body1 = appType.bodyLarge,
            body2 = appType.bodyMedium,
            body3 = appType.bodySmall,
            label1 = appType.labelLarge,
            label2 = appType.labelMedium,
            label3 = appType.labelSmall,
            button = appType.labelLarge,
            input = appType.bodyMedium
        )
    }
}
