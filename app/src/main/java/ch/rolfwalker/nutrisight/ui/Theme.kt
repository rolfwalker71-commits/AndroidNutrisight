package ch.rolfwalker.nutrisight.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** iOS system colors (light / dark), so the app looks like the iOS original. */
@Immutable
data class Tokens(
    val dark: Boolean,
    /** grouped background (systemGroupedBackground) */
    val background: Color,
    /** cell background (secondarySystemGroupedBackground) */
    val card: Color,
    val label: Color,
    val secondary: Color,
    val tertiary: Color,
    val separator: Color,
    val fill: Color,
    val accent: Color,
    val orange: Color, val blue: Color, val red: Color, val purple: Color, val teal: Color, val green: Color,
    val indigo: Color, val mint: Color, val cyan: Color, val pink: Color, val yellow: Color, val gray: Color, val brown: Color,
)

private val Light = Tokens(
    dark = false,
    background = Color(0xFFF2F2F7), card = Color.White, label = Color.Black, secondary = Color(0x993C3C43),
    tertiary = Color(0x4D3C3C43), separator = Color(0x4A3C3C43), fill = Color(0x1F787880), accent = Color(0xFF1FB878),
    orange = Color(0xFFFF9500), blue = Color(0xFF007AFF), red = Color(0xFFFF3B30), purple = Color(0xFFAF52DE),
    teal = Color(0xFF30B0C7), green = Color(0xFF34C759), indigo = Color(0xFF5856D6), mint = Color(0xFF00C7BE),
    cyan = Color(0xFF32ADE6), pink = Color(0xFFFF2D55), yellow = Color(0xFFFFCC00), gray = Color(0xFF8E8E93), brown = Color(0xFFA2845E),
)

private val Dark = Tokens(
    dark = true,
    background = Color.Black, card = Color(0xFF1C1C1E), label = Color.White, secondary = Color(0x99EBEBF5),
    tertiary = Color(0x73EBEBF5), separator = Color(0x99545458), fill = Color(0x3D787880), accent = Color(0xFF1FB878),
    orange = Color(0xFFFF9F0A), blue = Color(0xFF0A84FF), red = Color(0xFFFF453A), purple = Color(0xFFBF5AF2),
    teal = Color(0xFF40C8E0), green = Color(0xFF30D158), indigo = Color(0xFF5E5CE6), mint = Color(0xFF63E6E2),
    cyan = Color(0xFF64D2FF), pink = Color(0xFFFF375F), yellow = Color(0xFFFFD60A), gray = Color(0xFF8E8E93), brown = Color(0xFFAC8E68),
)

val LocalTok = staticCompositionLocalOf { Light }
val Tok: Tokens @Composable get() = LocalTok.current

@Composable
fun NutriTheme(content: @Composable () -> Unit) {
    val t = if (isSystemInDarkTheme()) Dark else Light
    // Every role Material components read is set here: the defaults are violet and do not match the iOS colors.
    val container = if (t.dark) Color(0xFF1B4434) else Color(0xFFD3F1E4)
    val onContainer = if (t.dark) Color(0xFFB8F2D7) else Color(0xFF07482F)
    val high = if (t.dark) Color(0xFF2C2C2E) else Color(0xFFF7F7FA)
    val highest = if (t.dark) Color(0xFF3A3A3C) else Color(0xFFE5E5EA)
    val scheme = (if (t.dark) darkColorScheme() else lightColorScheme()).copy(
        primary = t.accent, onPrimary = Color.White, primaryContainer = container, onPrimaryContainer = onContainer,
        secondary = t.accent, onSecondary = Color.White, secondaryContainer = container, onSecondaryContainer = onContainer,
        tertiary = t.accent, onTertiary = Color.White, tertiaryContainer = container, onTertiaryContainer = onContainer,
        background = t.background, onBackground = t.label, surface = t.background, onSurface = t.label,
        surfaceVariant = highest, onSurfaceVariant = t.secondary, surfaceTint = t.accent,
        surfaceContainerLowest = t.card, surfaceContainerLow = t.card, surfaceContainer = t.card,
        surfaceContainerHigh = high, surfaceContainerHighest = highest,
        error = t.red, onError = Color.White,
        outline = t.gray, outlineVariant = t.separator,
    )
    CompositionLocalProvider(LocalTok provides t) {
        MaterialTheme(colorScheme = scheme) {
            // Without a Surface the default text color is black, which is invisible in dark mode.
            CompositionLocalProvider(LocalContentColor provides t.label, content = content)
        }
    }
}

/** "#E8A87C" → Color (ColorHex.swift). */
fun colorOf(hex: String): Color {
    val v = hex.trim().removePrefix("#").toLongOrNull(16) ?: 0x888888
    return Color(0xFF000000 or (v and 0xFFFFFF))
}

/** Color → "#RRGGBB". */
fun Color.hexString(): String {
    fun c(f: Float) = Math.round(f * 255).coerceIn(0, 255)
    return "#%02X%02X%02X".format(c(red), c(green), c(blue))
}

/** Readable text color on this background. */
val Color.readableForeground: Color
    get() = if (0.299 * red + 0.587 * green + 0.114 * blue > 0.6) Color.Black.copy(alpha = 0.85f) else Color.White

/**
 * NutriSight color concept (Theme.swift): emerald green as the brand, one signal color per area, fixed nutrient colors
 * (protein blue, carbs amber, fat coral, water cyan) so they are recognisable everywhere.
 */
object Brand {
    val accent = Color(0xFF1FB878)        // 0.12, 0.72, 0.47
    val accentDeep = Color(0xFF0A8066)    // 0.04, 0.50, 0.40
    val accentLight = Color(0xFF73E09E)   // 0.45, 0.88, 0.62

    val protein = Color(0xFF4085F5)
    val carbs = Color(0xFFFAB026)
    val fat = Color(0xFFF57359)
    val water = Color(0xFF33ADF2)
    val over = Color(0xFFED4D4D)

    val areaToday = accent
    val areaStats = Color(0xFF805EF2)
    val areaBody = Color(0xFFFF4A78)
    val areaSettings = Color(0xFF5C78CC)

    val breakfast = Color(0xFFFAB026)
    val lunch = Color(0xFF1FB878)
    val dinner = Color(0xFF6B66EB)
    val snack = Color(0xFFF57359)

    val sugar = Color(0xFFED669E)
    val sodium = Color(0xFF8C99B3)

    fun color(kind: ch.rolfwalker.nutrisight.core.NutrientKind): Color = when (kind) {
        ch.rolfwalker.nutrisight.core.NutrientKind.protein -> protein
        ch.rolfwalker.nutrisight.core.NutrientKind.carbs -> carbs
        ch.rolfwalker.nutrisight.core.NutrientKind.fat, ch.rolfwalker.nutrisight.core.NutrientKind.saturatedFat -> fat
        ch.rolfwalker.nutrisight.core.NutrientKind.calories -> accent
        ch.rolfwalker.nutrisight.core.NutrientKind.sugar -> sugar
        ch.rolfwalker.nutrisight.core.NutrientKind.sodium -> sodium
        else -> accentDeep
    }

    fun color(type: ch.rolfwalker.nutrisight.core.MealType): Color = when (type) {
        ch.rolfwalker.nutrisight.core.MealType.breakfast -> breakfast
        ch.rolfwalker.nutrisight.core.MealType.lunch -> lunch
        ch.rolfwalker.nutrisight.core.MealType.dinner -> dinner
        ch.rolfwalker.nutrisight.core.MealType.snack -> snack
    }
}
