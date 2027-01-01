package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val LocalAppAppearance = compositionLocalOf { AppAppearance() }

private data class AccentTokens(
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val secondary: Color,
    val onSecondary: Color,
    val secondaryContainer: Color,
    val onSecondaryContainer: Color,
)

private fun accentTokens(palette: AccentPalette, dark: Boolean): AccentTokens = when (palette) {
    AccentPalette.EMERALD -> if (dark) AccentTokens(
        primary = EmeraldPrimary,
        onPrimary = OnEmerald,
        primaryContainer = EmeraldContainer,
        onPrimaryContainer = OnEmeraldContainer,
        secondary = CyanSecondary,
        onSecondary = Color(0xFF002438),
        secondaryContainer = CyanContainer,
        onSecondaryContainer = OnCyanContainer,
    ) else AccentTokens(
        primary = EmeraldPrimaryLight,
        onPrimary = Color.White,
        primaryContainer = EmeraldContainerLight,
        onPrimaryContainer = OnEmeraldContainerLight,
        secondary = CyanSecondaryLight,
        onSecondary = Color.White,
        secondaryContainer = CyanContainerLight,
        onSecondaryContainer = OnCyanContainerLight,
    )

    AccentPalette.SAPPHIRE -> if (dark) AccentTokens(
        primary = Color(0xFF60A5FA),
        onPrimary = Color(0xFF041A3B),
        primaryContainer = Color(0xFF0F2D59),
        onPrimaryContainer = Color(0xFFDBEAFE),
        secondary = Color(0xFF38BDF8),
        onSecondary = Color(0xFF03233A),
        secondaryContainer = Color(0xFF0B3048),
        onSecondaryContainer = Color(0xFFBAE6FD),
    ) else AccentTokens(
        primary = Color(0xFF2563EB),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFDBEAFE),
        onPrimaryContainer = Color(0xFF1E3A8A),
        secondary = Color(0xFF0284C7),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFE0F2FE),
        onSecondaryContainer = Color(0xFF0C4A6E),
    )

    AccentPalette.AMETHYST -> if (dark) AccentTokens(
        primary = Color(0xFFC084FC),
        onPrimary = Color(0xFF2A0647),
        primaryContainer = Color(0xFF3B1361),
        onPrimaryContainer = Color(0xFFF3E8FF),
        secondary = Color(0xFFF472B6),
        onSecondary = Color(0xFF3D0624),
        secondaryContainer = Color(0xFF4B1032),
        onSecondaryContainer = Color(0xFFFCE7F3),
    ) else AccentTokens(
        primary = Color(0xFF7C3AED),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFEDE9FE),
        onPrimaryContainer = Color(0xFF4C1D95),
        secondary = Color(0xFFDB2777),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFFCE7F3),
        onSecondaryContainer = Color(0xFF831843),
    )

    AccentPalette.AMBER -> if (dark) AccentTokens(
        primary = Color(0xFFFB923C),
        onPrimary = Color(0xFF2E1200),
        primaryContainer = Color(0xFF482005),
        onPrimaryContainer = Color(0xFFFFEDD5),
        secondary = Color(0xFFFBBF24),
        onSecondary = Color(0xFF2B1A00),
        secondaryContainer = Color(0xFF3E2904),
        onSecondaryContainer = Color(0xFFFEF3C7),
    ) else AccentTokens(
        primary = Color(0xFFEA580C),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFFFEDD5),
        onPrimaryContainer = Color(0xFF7C2D12),
        secondary = Color(0xFFB45309),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFFEF3C7),
        onSecondaryContainer = Color(0xFF78350F),
    )

    AccentPalette.ROSE -> if (dark) AccentTokens(
        primary = Color(0xFFF472B6),
        onPrimary = Color(0xFF3A0420),
        primaryContainer = Color(0xFF501132),
        onPrimaryContainer = Color(0xFFFCE7F3),
        secondary = Color(0xFFC084FC),
        onSecondary = Color(0xFF2A0647),
        secondaryContainer = Color(0xFF3B1361),
        onSecondaryContainer = Color(0xFFF3E8FF),
    ) else AccentTokens(
        primary = Color(0xFFDB2777),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFFCE7F3),
        onPrimaryContainer = Color(0xFF831843),
        secondary = Color(0xFF7C3AED),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFEDE9FE),
        onSecondaryContainer = Color(0xFF4C1D95),
    )

    AccentPalette.CRIMSON -> if (dark) AccentTokens(
        primary = Color(0xFFF87171),
        onPrimary = Color(0xFF3E0505),
        primaryContainer = Color(0xFF521313),
        onPrimaryContainer = Color(0xFFFEE2E2),
        secondary = Color(0xFFFB923C),
        onSecondary = Color(0xFF2E1200),
        secondaryContainer = Color(0xFF482005),
        onSecondaryContainer = Color(0xFFFFEDD5),
    ) else AccentTokens(
        primary = Color(0xFFDC2626),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFFEE2E2),
        onPrimaryContainer = Color(0xFF7F1D1D),
        secondary = Color(0xFFEA580C),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFFFEDD5),
        onSecondaryContainer = Color(0xFF7C2D12),
    )
}

fun buildColorScheme(appearance: AppAppearance): ColorScheme {
    val tokens = accentTokens(appearance.accent, appearance.isDark)
    return when (appearance.themeMode) {
        AppThemeMode.DARK -> darkColorScheme(
            primary = tokens.primary,
            onPrimary = tokens.onPrimary,
            primaryContainer = tokens.primaryContainer,
            onPrimaryContainer = tokens.onPrimaryContainer,
            secondary = tokens.secondary,
            onSecondary = tokens.onSecondary,
            secondaryContainer = tokens.secondaryContainer,
            onSecondaryContainer = tokens.onSecondaryContainer,
            tertiary = AmberTertiary,
            onTertiary = Color(0xFF2B1A00),
            tertiaryContainer = AmberContainer,
            onTertiaryContainer = OnAmberContainer,
            error = CrimsonError,
            onError = Color(0xFF3E0712),
            errorContainer = CrimsonContainer,
            onErrorContainer = OnCrimsonContainer,
            background = ObsidianBg,
            onBackground = TextPrimaryDark,
            surface = ObsidianSurface,
            onSurface = TextPrimaryDark,
            surfaceVariant = ObsidianSurfaceVariant,
            onSurfaceVariant = TextSecondaryDark,
            surfaceContainerLowest = TerminalCanvas,
            surfaceContainerLow = ObsidianBg,
            surfaceContainer = ObsidianSurface,
            surfaceContainerHigh = ObsidianSurfaceVariant,
            surfaceContainerHighest = ObsidianSurfaceHigh,
            outline = ObsidianOutline,
            outlineVariant = ObsidianOutlineVariant,
        )

        AppThemeMode.AMOLED -> darkColorScheme(
            primary = tokens.primary,
            onPrimary = tokens.onPrimary,
            primaryContainer = tokens.primaryContainer,
            onPrimaryContainer = tokens.onPrimaryContainer,
            secondary = tokens.secondary,
            onSecondary = tokens.onSecondary,
            secondaryContainer = tokens.secondaryContainer,
            onSecondaryContainer = tokens.onSecondaryContainer,
            tertiary = AmberTertiary,
            onTertiary = Color(0xFF2B1A00),
            tertiaryContainer = AmberContainer,
            onTertiaryContainer = OnAmberContainer,
            error = CrimsonError,
            onError = Color(0xFF3E0712),
            errorContainer = CrimsonContainer,
            onErrorContainer = OnCrimsonContainer,
            background = AmoledBg,
            onBackground = TextPrimaryDark,
            surface = AmoledSurface,
            onSurface = TextPrimaryDark,
            surfaceVariant = AmoledSurfaceVariant,
            onSurfaceVariant = TextSecondaryDark,
            surfaceContainerLowest = AmoledBg,
            surfaceContainerLow = AmoledBg,
            surfaceContainer = AmoledSurface,
            surfaceContainerHigh = AmoledSurfaceVariant,
            surfaceContainerHighest = AmoledSurfaceHigh,
            outline = AmoledOutline,
            outlineVariant = AmoledOutlineVariant,
        )

        AppThemeMode.LIGHT -> lightColorScheme(
            primary = tokens.primary,
            onPrimary = tokens.onPrimary,
            primaryContainer = tokens.primaryContainer,
            onPrimaryContainer = tokens.onPrimaryContainer,
            secondary = tokens.secondary,
            onSecondary = tokens.onSecondary,
            secondaryContainer = tokens.secondaryContainer,
            onSecondaryContainer = tokens.onSecondaryContainer,
            tertiary = AmberTertiaryLight,
            onTertiary = Color.White,
            tertiaryContainer = AmberContainerLight,
            onTertiaryContainer = OnAmberContainerLight,
            error = CrimsonErrorLight,
            onError = Color.White,
            errorContainer = CrimsonContainerLight,
            onErrorContainer = OnCrimsonContainerLight,
            background = SlateBgLight,
            onBackground = TextPrimaryLight,
            surface = SlateSurfaceLight,
            onSurface = TextPrimaryLight,
            surfaceVariant = SlateSurfaceVariantLight,
            onSurfaceVariant = TextSecondaryLight,
            surfaceContainerLowest = SlateSurfaceLight,
            surfaceContainerLow = SlateBgLight,
            surfaceContainer = SlateSurfaceLight,
            surfaceContainerHigh = SlateSurfaceVariantLight,
            surfaceContainerHighest = SlateSurfaceHighLight,
            outline = SlateOutlineLight,
            outlineVariant = SlateOutlineVariantLight,
        )
    }
}

fun buildShapes(cornerStyle: CornerStyle): Shapes = when (cornerStyle) {
    CornerStyle.SHARP -> Shapes(
        extraSmall = RoundedCornerShape(4.dp),
        small = RoundedCornerShape(6.dp),
        medium = RoundedCornerShape(10.dp),
        large = RoundedCornerShape(12.dp),
        extraLarge = RoundedCornerShape(16.dp),
    )

    CornerStyle.ROUNDED -> Shapes(
        extraSmall = RoundedCornerShape(8.dp),
        small = RoundedCornerShape(12.dp),
        medium = RoundedCornerShape(16.dp),
        large = RoundedCornerShape(22.dp),
        extraLarge = RoundedCornerShape(28.dp),
    )

    CornerStyle.PILL -> Shapes(
        extraSmall = RoundedCornerShape(12.dp),
        small = RoundedCornerShape(18.dp),
        medium = RoundedCornerShape(24.dp),
        large = RoundedCornerShape(30.dp),
        extraLarge = RoundedCornerShape(36.dp),
    )
}

val AppShapes = buildShapes(CornerStyle.ROUNDED)

@Composable
fun RootSmbTheme(
    darkTheme: Boolean = true,
    appearance: AppAppearance = AppAppearance(
        themeMode = if (darkTheme) AppThemeMode.DARK else AppThemeMode.LIGHT,
    ),
    content: @Composable () -> Unit,
) {
    val colorScheme = remember(appearance.themeMode, appearance.accent) { buildColorScheme(appearance) }
    val shapes = remember(appearance.cornerStyle) { buildShapes(appearance.cornerStyle) }
    CompositionLocalProvider(LocalAppAppearance provides appearance) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = shapes,
            content = content,
        )
    }
}
