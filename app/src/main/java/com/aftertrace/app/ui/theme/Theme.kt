package com.aftertrace.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Shapes
import androidx.compose.foundation.shape.RoundedCornerShape

private val DarkColors = darkColorScheme(
    primary = Iris,
    onPrimary = Color.White,
    primaryContainer = IrisSoft,
    onPrimaryContainer = Color(0xFFDDD8FF),
    secondary = Mint,
    onSecondary = Ink,
    secondaryContainer = MintSoft,
    onSecondaryContainer = Color(0xFFC9F7EA),
    tertiary = Amber,
    onTertiary = Ink,
    tertiaryContainer = AmberSoft,
    onTertiaryContainer = Color(0xFFFFE7BC),
    background = Ink,
    onBackground = TextPrimary,
    surface = Slate,
    onSurface = TextPrimary,
    surfaceVariant = SlateRaised,
    onSurfaceVariant = TextSecondary,
    outline = Hairline,
    outlineVariant = Hairline,
    error = Rose,
    onError = Color.White,
    scrim = Color(0xCC000000),
)

private val LightColors = lightColorScheme(
    primary = IrisDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE6E2FF),
    onPrimaryContainer = Color(0xFF1B1247),
    secondary = Color(0xFF0E9E7E),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD3F5EC),
    onSecondaryContainer = Color(0xFF04352B),
    tertiary = Color(0xFF9A6B12),
    onTertiary = Color.White,
    background = PaperLight,
    onBackground = InkOnLight,
    surface = SurfaceLight,
    onSurface = InkOnLight,
    surfaceVariant = SurfaceLightAlt,
    onSurfaceVariant = MutedOnLight,
    outline = HairlineLight,
    error = Color(0xFFB3264A),
)

/** Extras that Material's scheme does not cover. */
data class AftertraceColors(
    val glassTint: Color,
    val glassBorder: Color,
    val muted: Color,
    val accentMint: Color,
    val accentAmber: Color,
)

val LocalAftertraceColors = staticCompositionLocalOf {
    AftertraceColors(
        glassTint = SlateRaised.copy(alpha = 0.55f),
        glassBorder = Hairline,
        muted = TextSecondary,
        accentMint = Mint,
        accentAmber = Amber,
    )
}

val AftertraceShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun AftertraceTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        darkTheme -> DarkColors
        else -> LightColors
    }
    val extras = if (darkTheme) {
        AftertraceColors(
            glassTint = SlateRaised.copy(alpha = 0.55f),
            glassBorder = Hairline,
            muted = TextSecondary,
            accentMint = Mint,
            accentAmber = Amber,
        )
    } else {
        AftertraceColors(
            glassTint = Color.White.copy(alpha = 0.72f),
            glassBorder = HairlineLight,
            muted = MutedOnLight,
            accentMint = Color(0xFF0E9E7E),
            accentAmber = Color(0xFF9A6B12),
        )
    }

    CompositionLocalProvider(LocalAftertraceColors provides extras) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AftertraceTypography,
            shapes = AftertraceShapes,
            content = content,
        )
    }
}
