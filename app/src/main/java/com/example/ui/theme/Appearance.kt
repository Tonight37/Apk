package com.example.ui.theme

import androidx.compose.ui.graphics.Color

enum class AppThemeMode(val id: String, val label: String) {
    DARK("dark", "Dark"),
    AMOLED("amoled", "AMOLED"),
    LIGHT("light", "Light");

    val isDark: Boolean get() = this != LIGHT

    companion object {
        fun fromId(id: String?): AppThemeMode =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: DARK
    }
}

enum class AccentPalette(
    val id: String,
    val label: String,
    val swatch: Color,
    val swatchSecondary: Color,
) {
    EMERALD("emerald", "Emerald", Color(0xFF10D98E), Color(0xFF2DD4F7)),
    SAPPHIRE("sapphire", "Sapphire", Color(0xFF3B82F6), Color(0xFF38BDF8)),
    AMETHYST("amethyst", "Amethyst", Color(0xFFA855F7), Color(0xFFEC4899)),
    AMBER("amber", "Amber", Color(0xFFF97316), Color(0xFFFBBF24)),
    ROSE("rose", "Rose", Color(0xFFEC4899), Color(0xFFA855F7)),
    CRIMSON("crimson", "Crimson", Color(0xFFEF4444), Color(0xFFF97316));

    companion object {
        fun fromId(id: String?): AccentPalette =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: EMERALD
    }
}

enum class BackdropStyle(val id: String, val label: String) {
    AURORA_GRID("aurora_grid", "Aurora + Grid"),
    AURORA("aurora", "Aurora"),
    FLAT("flat", "Minimal");

    companion object {
        fun fromId(id: String?): BackdropStyle =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: AURORA_GRID
    }
}

enum class CornerStyle(val id: String, val label: String) {
    SHARP("sharp", "Sharp"),
    ROUNDED("rounded", "Rounded"),
    PILL("pill", "Plush");

    companion object {
        fun fromId(id: String?): CornerStyle =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: ROUNDED
    }
}

enum class CardStyle(val id: String, val label: String) {
    ELEVATED("elevated", "Elevated"),
    OUTLINED("outlined", "Flat Border");

    companion object {
        fun fromId(id: String?): CardStyle =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: ELEVATED
    }
}

enum class LayoutDensity(val id: String, val label: String) {
    COMFORTABLE("comfortable", "Comfy"),
    COMPACT("compact", "Compact");

    companion object {
        fun fromId(id: String?): LayoutDensity =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: COMFORTABLE
    }
}

data class AppAppearance(
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val accent: AccentPalette = AccentPalette.EMERALD,
    val backdropStyle: BackdropStyle = BackdropStyle.AURORA_GRID,
    val cornerStyle: CornerStyle = CornerStyle.ROUNDED,
    val cardStyle: CardStyle = CardStyle.ELEVATED,
    val density: LayoutDensity = LayoutDensity.COMFORTABLE,
    val reducedMotion: Boolean = false,
) {
    val isDark: Boolean get() = themeMode.isDark
    val isCompact: Boolean get() = density == LayoutDensity.COMPACT
}
