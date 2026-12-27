package com.littleredbigstudio.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Dynamic room lighting palettes preserving Little Red's obsidian luxury DNA. */
@Immutable
data class StudioPalette(
    val id: String,
    val label: String,
    val background: Color,
    val surface: Color,
    val card: Color,
    val primary: Color,
    val primaryDark: Color,
    val primaryDeep: Color,
    val secondary: Color,
    val gold: Color,
    val ember: Color,
    val border: Color,
)

val PaletteCrimsonObsidian = StudioPalette(
    id = "crimson_obsidian",
    label = "Crimson Obsidian",
    background = CrimsonBackground,
    surface = CrimsonSurface,
    card = CrimsonCard,
    primary = CrimsonPrimary,
    primaryDark = CrimsonPrimaryDark,
    primaryDeep = CrimsonPrimaryDeep,
    secondary = CrimsonSecondary,
    gold = CrimsonGold,
    ember = CrimsonEmber,
    border = CrimsonBorder,
)

val PaletteEmberGold = StudioPalette(
    id = "ember_gold",
    label = "Ember Gold",
    background = Color(0xFF090503),
    surface = Color(0xFF140C06),
    card = Color(0xCC1E1208),
    primary = Color(0xFFE8642C),
    primaryDark = Color(0xFF9A3610),
    primaryDeep = Color(0xFF3E1807),
    secondary = Color(0xFF2B1A0D),
    gold = Color(0xFFF3CF6B),
    ember = Color(0xFFFF8C42),
    border = Color(0x809E5B2A),
)

val PaletteMidnightVelvet = StudioPalette(
    id = "midnight_velvet",
    label = "Midnight Velvet",
    background = Color(0xFF070409),
    surface = Color(0xFF110814),
    card = Color(0xCC1A0C1F),
    primary = Color(0xFFD9326A),
    primaryDark = Color(0xFF83163E),
    primaryDeep = Color(0xFF39081B),
    secondary = Color(0xFF28122E),
    gold = Color(0xFFEEC56E),
    ember = Color(0xFFEC5C7E),
    border = Color(0x8085325A),
)

val PaletteGardenGold = StudioPalette(
    id = "garden_gold",
    label = "Garden Gold",
    background = Color(0xFF040806),
    surface = Color(0xFF0B140F),
    card = Color(0xCC101E16),
    primary = Color(0xFFD6384B),
    primaryDark = Color(0xFF7D1B28),
    primaryDeep = Color(0xFF330C12),
    secondary = Color(0xFF182A20),
    gold = Color(0xFFE8C864),
    ember = Color(0xFF56B07A),
    border = Color(0x80477557),
)

val ALL_STUDIO_PALETTES = listOf(
    PaletteCrimsonObsidian,
    PaletteEmberGold,
    PaletteMidnightVelvet,
    PaletteGardenGold,
)

fun paletteById(id: String): StudioPalette =
    ALL_STUDIO_PALETTES.find { it.id == id } ?: PaletteCrimsonObsidian

val LocalStudioPalette = staticCompositionLocalOf { PaletteCrimsonObsidian }
val LocalOledMode = staticCompositionLocalOf { false }

private fun buildColorScheme(palette: StudioPalette, oledTrueBlack: Boolean): ColorScheme {
    val bg = if (oledTrueBlack) Color.Black else palette.background
    val surf = if (oledTrueBlack) Color(0xFF050505) else palette.surface
    val cardSolid = if (oledTrueBlack) Color(0xFF0A0607) else CrimsonCardSolid
    return darkColorScheme(
        primary = palette.primary,
        onPrimary = CrimsonPrimaryForeground,
        primaryContainer = palette.primaryDeep,
        onPrimaryContainer = CrimsonPrimaryForeground,
        secondary = palette.secondary,
        onSecondary = CrimsonSecondaryForeground,
        secondaryContainer = CrimsonMuted,
        onSecondaryContainer = CrimsonSecondaryForeground,
        tertiary = palette.gold,
        onTertiary = bg,
        background = bg,
        onBackground = CrimsonForeground,
        surface = surf,
        onSurface = CrimsonForeground,
        surfaceVariant = cardSolid,
        onSurfaceVariant = CrimsonMutedForeground,
        surfaceContainerLowest = bg,
        surfaceContainerLow = if (oledTrueBlack) Color.Black else CrimsonPopover,
        surfaceContainer = surf,
        surfaceContainerHigh = cardSolid,
        surfaceContainerHighest = palette.secondary,
        outline = palette.border,
        outlineVariant = CrimsonBorderSubtle,
        error = CrimsonDestructive,
        onError = CrimsonPrimaryForeground,
    )
}

private val StudioShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp),
)

@Composable
fun LittleRedsBigStudioTheme(
    paletteId: String = "crimson_obsidian",
    oledTrueBlack: Boolean = false,
    content: @Composable () -> Unit,
) {
    val palette = paletteById(paletteId)
    val effectivePalette = if (oledTrueBlack) {
        palette.copy(background = Color.Black, surface = Color(0xFF060606), card = Color(0xD9090506))
    } else {
        palette
    }
    CompositionLocalProvider(
        LocalStudioPalette provides effectivePalette,
        LocalOledMode provides oledTrueBlack,
    ) {
        MaterialTheme(
            colorScheme = buildColorScheme(effectivePalette, oledTrueBlack),
            typography = StudioTypography,
            shapes = StudioShapes,
            content = content,
        )
    }
}
