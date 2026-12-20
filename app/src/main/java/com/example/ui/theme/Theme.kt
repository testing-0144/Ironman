package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val IronmanDarkColorScheme = darkColorScheme(
    primary = ArcCyan,
    onPrimary = ObsidianVoid,
    primaryContainer = Color(0xFF0A2E47),
    onPrimaryContainer = Color(0xFFBAE6FD),
    secondary = ArcSapphire,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF14274E),
    onSecondaryContainer = Color(0xFFDBEAFE),
    tertiary = ArcMint,
    onTertiary = ObsidianVoid,
    tertiaryContainer = Color(0xFF0A3229),
    onTertiaryContainer = Color(0xFFA7F3D0),
    background = ObsidianVoid,
    onBackground = ObsidianTextPrimary,
    surface = ObsidianSurface,
    onSurface = ObsidianTextPrimary,
    surfaceVariant = ObsidianCard,
    onSurfaceVariant = ObsidianTextSecondary,
    surfaceContainerLowest = ObsidianVoid,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianCard,
    surfaceContainerHigh = ObsidianCardHigh,
    surfaceContainerHighest = Color(0xFF1F304E),
    outline = ObsidianGlassStroke,
    outlineVariant = Color(0xFF1A2A42),
    error = ArcCoral,
    onError = Color(0xFF2B060D),
    errorContainer = Color(0xFF4C0D1D),
    onErrorContainer = Color(0xFFFECDD3)
)

private val IronmanLightColorScheme = lightColorScheme(
    primary = ArcCyanDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0F2FE),
    onPrimaryContainer = Color(0xFF0C4A6E),
    secondary = ArcSapphire,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDBEAFE),
    onSecondaryContainer = Color(0xFF1E3A8A),
    tertiary = ArcMintDeep,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD1FAE5),
    onTertiaryContainer = Color(0xFF064E3B),
    background = CrystalCanvas,
    onBackground = CrystalTextPrimary,
    surface = CrystalSurface,
    onSurface = CrystalTextPrimary,
    surfaceVariant = CrystalCard,
    onSurfaceVariant = CrystalTextSecondary,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF8FAFE),
    surfaceContainer = CrystalCard,
    surfaceContainerHigh = CrystalCardHigh,
    surfaceContainerHighest = Color(0xFFD1DEF0),
    outline = CrystalGlassStroke,
    outlineVariant = Color(0xFFD6E3F4),
    error = ArcCoralDeep,
    onError = Color.White,
    errorContainer = Color(0xFFFFE4E6),
    onErrorContainer = Color(0xFF881337)
)

@Immutable
data class IronmanExtendedColors(
    val isDark: Boolean,
    val glassFill: Color,
    val glassBorder: Color,
    val glassHighlight: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val orbCore: Color,
    val orbGlow: Color,
    val orbThinking: Color,
    val orbSpeaking: Color
)

val LocalIronmanColors = staticCompositionLocalOf {
    IronmanExtendedColors(
        isDark = true,
        glassFill = Color(0xCC111B2E),
        glassBorder = Color(0x4D7DD3FC),
        glassHighlight = Color(0x22FFFFFF),
        success = ArcMint,
        warning = ArcAmber,
        danger = ArcCoral,
        orbCore = ArcCyan,
        orbGlow = ArcSapphire,
        orbThinking = ArcViolet,
        orbSpeaking = ArcMint
    )
}

val IronmanShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun IronmanTheme(
    darkTheme: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> IronmanDarkColorScheme
        else -> IronmanLightColorScheme
    }
    val extendedColors = if (darkTheme) {
        IronmanExtendedColors(
            isDark = true,
            glassFill = Color(0xCC0F182A),
            glassBorder = Color(0x406BC7F7),
            glassHighlight = Color(0x1CFFFFFF),
            success = ArcMint,
            warning = ArcAmber,
            danger = ArcCoral,
            orbCore = ArcCyan,
            orbGlow = ArcSapphire,
            orbThinking = ArcViolet,
            orbSpeaking = ArcMint
        )
    } else {
        IronmanExtendedColors(
            isDark = false,
            glassFill = Color(0xDBFFFFFF),
            glassBorder = Color(0x660284C7),
            glassHighlight = Color(0x99FFFFFF),
            success = ArcMintDeep,
            warning = ArcAmberDeep,
            danger = ArcCoralDeep,
            orbCore = ArcCyanDeep,
            orbGlow = ArcSapphire,
            orbThinking = ArcIndigo,
            orbSpeaking = ArcMintDeep
        )
    }

    CompositionLocalProvider(LocalIronmanColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = IronmanTypography,
            shapes = IronmanShapes,
            content = content
        )
    }
}
