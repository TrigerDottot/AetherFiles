package com.example.ui.lumo

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

val Black: Color = Color(0xFF000000)
val Gray900: Color = Color(0xFF282828)
val Gray800: Color = Color(0xFF4b4b4b)
val Gray700: Color = Color(0xFF5e5e5e)
val Gray600: Color = Color(0xFF727272)
val Gray500: Color = Color(0xFF868686)
val Gray400: Color = Color(0xFFC7C7C7)
val Gray300: Color = Color(0xFFDFDFDF)
val Gray200: Color = Color(0xFFE2E2E2)
val Gray100: Color = Color(0xFFF7F7F7)
val Gray50: Color = Color(0xFFFFFFFF)
val White: Color = Color(0xFFFFFFFF)

val Red900: Color = Color(0xFF520810)
val Red800: Color = Color(0xFF950f22)
val Red700: Color = Color(0xFFbb032a)
val Red600: Color = Color(0xFFde1135)
val Red500: Color = Color(0xFFf83446)
val Red400: Color = Color(0xFFfc7f79)
val Red300: Color = Color(0xFFffb2ab)
val Red200: Color = Color(0xFFffd2cd)
val Red100: Color = Color(0xFFffe1de)
val Red50: Color = Color(0xFFfff0ee)

val Blue900: Color = Color(0xFF276EF1)
val Blue800: Color = Color(0xFF3F7EF2)
val Blue700: Color = Color(0xFF578EF4)
val Blue600: Color = Color(0xFF6F9EF5)
val Blue500: Color = Color(0xFF87AEF7)
val Blue400: Color = Color(0xFF9FBFF8)
val Blue300: Color = Color(0xFFB7CEFA)
val Blue200: Color = Color(0xFFCFDEFB)
val Blue100: Color = Color(0xFFE7EEFD)
val Blue50: Color = Color(0xFFFFFFFF)

val Green950: Color = Color(0xFF0B4627)
val Green900: Color = Color(0xFF16643B)
val Green800: Color = Color(0xFF1A7544)
val Green700: Color = Color(0xFF178C4E)
val Green600: Color = Color(0xFF1DAF61)
val Green500: Color = Color(0xFF1FC16B)
val Green400: Color = Color(0xFF3EE089)
val Green300: Color = Color(0xFF84EBB4)
val Green200: Color = Color(0xFFC2F5DA)
val Green100: Color = Color(0xFFD0FBE9)
val Green50: Color = Color(0xFFE0FAEC)

@Immutable
data class Colors(
    val primary: Color,
    val onPrimary: Color,
    val secondary: Color,
    val onSecondary: Color,
    val tertiary: Color,
    val onTertiary: Color,
    val error: Color,
    val onError: Color,
    val success: Color,
    val onSuccess: Color,
    val disabled: Color,
    val onDisabled: Color,
    val surface: Color,
    val onSurface: Color,
    val background: Color,
    val onBackground: Color,
    val outline: Color,
    val transparent: Color = Color.Transparent,
    val white: Color = White,
    val black: Color = Black,
    val text: Color,
    val textSecondary: Color,
    val textDisabled: Color,
    val scrim: Color,
    val elevation: Color,
)

internal val LightColors =
    Colors(
        primary = com.example.ui.theme.CrystalTeal,
        onPrimary = com.example.ui.theme.PureWhite,
        secondary = com.example.ui.theme.CrystalMint,
        onSecondary = com.example.ui.theme.CrystalInk,
        tertiary = com.example.ui.theme.SoftLavender,
        onTertiary = com.example.ui.theme.CrystalInk,
        surface = com.example.ui.theme.CrystalFrostWhite,
        onSurface = com.example.ui.theme.CrystalInk,
        error = com.example.ui.theme.StatusError,
        onError = com.example.ui.theme.PureWhite,
        success = com.example.ui.theme.StatusSuccess,
        onSuccess = com.example.ui.theme.PureWhite,
        disabled = Gray100,
        onDisabled = Gray500,
        background = com.example.ui.theme.SkyMist,
        onBackground = com.example.ui.theme.CrystalInk,
        outline = com.example.ui.theme.CrystalHairline,
        transparent = Color.Transparent,
        white = White,
        black = Black,
        text = com.example.ui.theme.CrystalInk,
        textSecondary = com.example.ui.theme.CrystalInkMuted,
        textDisabled = Gray400,
        scrim = Color.Black.copy(alpha = 0.32f),
        elevation = Color(0xFF143440).copy(alpha = 0.20f),
    )

internal val DarkColors =
    Colors(
        primary = com.example.ui.theme.CrystalMint,
        onPrimary = com.example.ui.theme.CrystalTealDeep,
        secondary = com.example.ui.theme.DarkCrystalCard,
        onSecondary = com.example.ui.theme.CrystalFrostWhite,
        tertiary = com.example.ui.theme.SoftLavender,
        onTertiary = Color(0xFF211C3B),
        surface = com.example.ui.theme.DarkCrystalElevated,
        onSurface = com.example.ui.theme.PureWhite,
        error = com.example.ui.theme.PastelCoral,
        onError = Color(0xFF3B1519),
        success = com.example.ui.theme.CrystalMint,
        onSuccess = com.example.ui.theme.CrystalTealDeep,
        disabled = Gray700,
        onDisabled = Gray500,
        background = com.example.ui.theme.DarkCrystalBg,
        onBackground = com.example.ui.theme.CrystalFrostWhite,
        outline = com.example.ui.theme.CrystalHairline.copy(alpha = 0.34f),
        transparent = Color.Transparent,
        white = White,
        black = Black,
        text = com.example.ui.theme.CrystalFrostWhite,
        textSecondary = Color(0xFFB5CDD6),
        textDisabled = Gray600,
        scrim = Color.Black.copy(alpha = 0.68f),
        elevation = Color.Black.copy(alpha = 0.42f),
    )

val LocalColors = staticCompositionLocalOf { LightColors }
val LocalContentColor = compositionLocalOf { Color.Black }
val LocalContentAlpha = compositionLocalOf { 1f }

fun Colors.contentColorFor(backgroundColor: Color): Color {
    return when (backgroundColor) {
        primary -> onPrimary
        secondary -> onSecondary
        tertiary -> onTertiary
        surface -> onSurface
        error -> onError
        success -> onSuccess
        disabled -> onDisabled
        background -> onBackground
        else -> Color.Unspecified
    }
}
