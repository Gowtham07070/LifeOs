@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package com.lifeos.app

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * The approved "Sunrise" design (lifeos-design.html, December 2026): four looks, each with a day
 * and a night version. Material roles carry the main colours; LifeTones carries the extra accent
 * set the design uses for rings, tags and icon tiles (apricot, rose, dusty blue, green) plus the
 * hero gradient. Every text/background pair below was checked to reach at least 4.5:1.
 */

internal enum class AppLook(val label: String, val description: String, val swatches: List<Color>) {
    SUNRISE("Sunrise", "Violet and apricot", listOf(Color(0xFF5A48B0), Color(0xFFEDA564), Color(0xFFDE7B9C))),
    POND("Pond", "Calm teal", listOf(Color(0xFF0E6B62), Color(0xFFE9B26F), Color(0xFFDC96AA))),
    MONSOON("Monsoon", "Deep blue", listOf(Color(0xFF2D5DA8), Color(0xFFE9B26F), Color(0xFF8FB6D3))),
    SLATE("Slate", "Quiet greys", listOf(Color(0xFF2B2F33), Color(0xFFC9A35A), Color(0xFFAAB4BD)));

    companion object {
        /** Reads the saved preference, mapping the six earlier palettes onto the closest new look. */
        fun fromSaved(name: String?): AppLook = when (name) {
            null -> SUNRISE
            "OBSIDIAN", "TITANIUM" -> SLATE
            "OCEAN" -> MONSOON
            "MIDNIGHT", "BURGUNDY", "COPPER" -> SUNRISE
            else -> entries.firstOrNull { it.name == name } ?: SUNRISE
        }
    }
}

/** Saved under the same names as before (SYSTEM, LIGHT, DARK) so existing choices carry over. */
internal enum class AppearanceMode(val label: String) {
    SYSTEM("Follow phone"), LIGHT("Day"), DARK("Night");

    companion object {
        fun fromSaved(name: String?): AppearanceMode = entries.firstOrNull { it.name == name } ?: SYSTEM
    }
}

@Immutable
internal data class LifeTones(
    val gold: Color, val onGold: Color, val goldSoft: Color, val goldText: Color,
    val lotus: Color, val onLotus: Color, val lotusSoft: Color, val lotusText: Color,
    val sky: Color, val skySoft: Color, val skyText: Color,
    val win: Color, val winSoft: Color, val winText: Color,
    val redSoft: Color,
    val heroStart: Color, val heroMid: Color, val heroEnd: Color, val heroMute: Color, val onHero: Color,
    val track: Color, val line: Color, val isDark: Boolean
)

/** Tone of an icon tile, tag or ring: a soft background with a readable foreground. */
internal enum class Tone { PRIMARY, GOLD, LOTUS, SKY, WIN, RED }

internal val LocalLifeTones = staticCompositionLocalOf { lookTheme(AppLook.SUNRISE, dark = false).tones }

internal object Life {
    val tones: LifeTones
        @Composable @ReadOnlyComposable get() = LocalLifeTones.current
}

@Composable @ReadOnlyComposable
internal fun Tone.soft(): Color = when (this) {
    Tone.PRIMARY -> MaterialTheme.colorScheme.primaryContainer
    Tone.GOLD -> Life.tones.goldSoft
    Tone.LOTUS -> Life.tones.lotusSoft
    Tone.SKY -> Life.tones.skySoft
    Tone.WIN -> Life.tones.winSoft
    Tone.RED -> Life.tones.redSoft
}

@Composable @ReadOnlyComposable
internal fun Tone.ink(): Color = when (this) {
    Tone.PRIMARY -> MaterialTheme.colorScheme.onPrimaryContainer
    Tone.GOLD -> Life.tones.goldText
    Tone.LOTUS -> Life.tones.lotusText
    Tone.SKY -> Life.tones.skyText
    Tone.WIN -> Life.tones.winText
    Tone.RED -> MaterialTheme.colorScheme.error
}

/** The solid colour of a tone, used for rings, bars and chart series. */
@Composable @ReadOnlyComposable
internal fun Tone.solid(): Color = when (this) {
    Tone.PRIMARY -> MaterialTheme.colorScheme.primary
    Tone.GOLD -> Life.tones.gold
    Tone.LOTUS -> Life.tones.lotus
    Tone.SKY -> Life.tones.sky
    Tone.WIN -> Life.tones.win
    Tone.RED -> MaterialTheme.colorScheme.error
}

private class Neutrals(
    val primary: Long, val onPrimary: Long, val primarySoft: Long, val primaryText: Long,
    val bg: Long, val card: Long, val line: Long, val ink: Long, val mute: Long, val track: Long,
    val heroStart: Long, val heroMid: Long, val heroEnd: Long, val heroMute: Long
)

private val accentsDay = LifeTones(
    gold = Color(0xFFEDA564), onGold = Color(0xFF2A1200), goldSoft = Color(0xFFFCEFE2), goldText = Color(0xFF85460F),
    lotus = Color(0xFFDE7B9C), onLotus = Color(0xFF33061A), lotusSoft = Color(0xFFFBEAF0), lotusText = Color(0xFF963558),
    sky = Color(0xFF4F87A6), skySoft = Color(0xFFE7F1F6), skyText = Color(0xFF2F6683),
    win = Color(0xFF2F9A5F), winSoft = Color(0xFFE5F3EA), winText = Color(0xFF1F7246),
    redSoft = Color(0xFFFDE5E3),
    heroStart = Color.Unspecified, heroMid = Color.Unspecified, heroEnd = Color.Unspecified,
    heroMute = Color.Unspecified, onHero = Color.White,
    track = Color.Unspecified, line = Color.Unspecified, isDark = false
)

private val accentsNight = LifeTones(
    gold = Color(0xFFE8B07E), onGold = Color(0xFF2A1200), goldSoft = Color(0xFF3A2B1C), goldText = Color(0xFFF2CCA6),
    lotus = Color(0xFFE796B1), onLotus = Color(0xFF33061A), lotusSoft = Color(0xFF3B2330), lotusText = Color(0xFFF1BFD0),
    sky = Color(0xFF8CBDD6), skySoft = Color(0xFF1C2F3B), skyText = Color(0xFFB9D9EA),
    win = Color(0xFF72C496), winSoft = Color(0xFF183126), winText = Color(0xFFA3D9B9),
    redSoft = Color(0xFF3E1F1F),
    heroStart = Color.Unspecified, heroMid = Color.Unspecified, heroEnd = Color.Unspecified,
    heroMute = Color.Unspecified, onHero = Color.White,
    track = Color.Unspecified, line = Color.Unspecified, isDark = true
)

private fun neutrals(look: AppLook, dark: Boolean): Neutrals = when (look) {
    AppLook.SUNRISE -> if (dark) Neutrals(
        0xFFAB9FE4, 0xFF191433, 0xFF2D2950, 0xFFC6BDEE,
        0xFF14121C, 0xFF1F1C2B, 0xFF2F2B3F, 0xFFF0EEF7, 0xFFACA7BE, 0xFF2A2738,
        0xFF34296C, 0xFF463B7F, 0xFF674764, 0xFFDBD5EF
    ) else Neutrals(
        0xFF5A48B0, 0xFFFFFFFF, 0xFFEFECF8, 0xFF4B3B96,
        0xFFF8F7FB, 0xFFFFFFFF, 0xFFE8E5EF, 0xFF1D1930, 0xFF615C73, 0xFFEEECF3,
        0xFF4C3D96, 0xFF6553A8, 0xFF8A5A7A, 0xFFF2EEFA
    )
    AppLook.POND -> if (dark) Neutrals(
        0xFF7CCFC2, 0xFF062A26, 0xFF17332F, 0xFFA8E3D9,
        0xFF111816, 0xFF1A2421, 0xFF2A3834, 0xFFEAF3F1, 0xFFA3B5B0, 0xFF22302C,
        0xFF0B3B36, 0xFF12524B, 0xFF2F5F57, 0xFFD3ECE7
    ) else Neutrals(
        0xFF0E6B62, 0xFFFFFFFF, 0xFFE3F2EF, 0xFF0B5A52,
        0xFFF6F9F8, 0xFFFFFFFF, 0xFFE2EBE8, 0xFF142320, 0xFF566763, 0xFFEAF1EF,
        0xFF0B4F49, 0xFF0E6B62, 0xFF336E65, 0xFFE3F2EF
    )
    AppLook.MONSOON -> if (dark) Neutrals(
        0xFF9DBCF0, 0xFF0E2142, 0xFF1E2C47, 0xFFC4D7F6,
        0xFF10141D, 0xFF1A202C, 0xFF2A3242, 0xFFEEF2F9, 0xFFA6AFC0, 0xFF242B39,
        0xFF1B2D52, 0xFF27406F, 0xFF3E557E, 0xFFD6E1F5
    ) else Neutrals(
        0xFF2D5DA8, 0xFFFFFFFF, 0xFFE8EFFA, 0xFF234C8C,
        0xFFF6F8FC, 0xFFFFFFFF, 0xFFE3E8F1, 0xFF16213A, 0xFF5A6478, 0xFFECF0F6,
        0xFF1F3F78, 0xFF2D5DA8, 0xFF435F8F, 0xFFE6EEFB
    )
    AppLook.SLATE -> if (dark) Neutrals(
        0xFFC9CFD6, 0xFF1B1E21, 0xFF2A2E33, 0xFFDDE2E7,
        0xFF121416, 0xFF1C1F22, 0xFF2D3135, 0xFFEEF0F2, 0xFFA9B0B7, 0xFF25292D,
        0xFF22262A, 0xFF2F3439, 0xFF4A4F54, 0xFFDADFE4
    ) else Neutrals(
        0xFF3A4048, 0xFFFFFFFF, 0xFFECEEF0, 0xFF2B2F33,
        0xFFF6F7F8, 0xFFFFFFFF, 0xFFE3E6E9, 0xFF1B1E21, 0xFF5C636B, 0xFFECEEF0,
        0xFF2B2F33, 0xFF3A4048, 0xFF5A5F63, 0xFFE9ECEF
    )
}

internal class LookTheme(val colors: ColorScheme, val tones: LifeTones)

internal fun lookTheme(look: AppLook, dark: Boolean): LookTheme {
    val n = neutrals(look, dark)
    val a = if (dark) accentsNight else accentsDay
    fun c(v: Long) = Color(v)
    val tones = a.copy(
        heroStart = c(n.heroStart), heroMid = c(n.heroMid), heroEnd = c(n.heroEnd), heroMute = c(n.heroMute),
        track = c(n.track), line = c(n.line)
    )
    val red = if (dark) Color(0xFFEE8A7F) else Color(0xFFC0261B)
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val colors = base.copy(
        primary = c(n.primary), onPrimary = c(n.onPrimary),
        primaryContainer = c(n.primarySoft), onPrimaryContainer = c(n.primaryText),
        inversePrimary = if (dark) c(n.primaryText) else c(n.primarySoft),
        secondary = tones.sky, onSecondary = if (dark) Color(0xFF0B1E28) else Color.White,
        secondaryContainer = tones.skySoft, onSecondaryContainer = tones.skyText,
        tertiary = tones.gold, onTertiary = tones.onGold,
        tertiaryContainer = tones.goldSoft, onTertiaryContainer = tones.goldText,
        background = c(n.bg), onBackground = c(n.ink),
        surface = c(n.card), onSurface = c(n.ink),
        surfaceVariant = c(n.track), onSurfaceVariant = c(n.mute),
        surfaceTint = c(n.primary),
        surfaceContainerLowest = c(n.card), surfaceContainerLow = c(n.card),
        surfaceContainer = c(n.card), surfaceContainerHigh = c(n.track), surfaceContainerHighest = c(n.line),
        surfaceBright = c(n.card), surfaceDim = c(n.bg),
        outline = c(n.mute), outlineVariant = c(n.line),
        inverseSurface = c(n.ink), inverseOnSurface = c(n.bg),
        error = red, onError = if (dark) Color(0xFF2A0703) else Color.White,
        errorContainer = tones.redSoft, onErrorContainer = red,
        scrim = Color.Black
    )
    return LookTheme(colors, tones)
}

private fun variable(id: Int, weight: Int) =
    Font(id, weight = FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))

/** Gabarito for screen titles and money, Figtree for everything else. Both ship inside the app (SIL OFL). */
internal val Gabarito = FontFamily(
    variable(R.font.gabarito, 400), variable(R.font.gabarito, 500),
    variable(R.font.gabarito, 600), variable(R.font.gabarito, 700)
)
internal val Figtree = FontFamily(
    variable(R.font.figtree, 400), variable(R.font.figtree, 500),
    variable(R.font.figtree, 600), variable(R.font.figtree, 700)
)

/** Money uses tabular figures so amounts line up in lists. */
internal val MoneyStyle = TextStyle(fontFamily = Gabarito, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum")

internal val LifeTypography = Typography(
    displayLarge = MoneyStyle.copy(fontSize = 44.sp, lineHeight = 48.sp, letterSpacing = (-0.5).sp),
    displayMedium = MoneyStyle.copy(fontSize = 38.sp, lineHeight = 40.sp, letterSpacing = (-0.5).sp),
    displaySmall = MoneyStyle.copy(fontSize = 30.sp, lineHeight = 34.sp, letterSpacing = (-0.4).sp),
    headlineLarge = TextStyle(fontFamily = Gabarito, fontWeight = FontWeight.SemiBold, fontSize = 26.sp, lineHeight = 29.sp, letterSpacing = (-0.3).sp),
    headlineMedium = TextStyle(fontFamily = Gabarito, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 26.sp, letterSpacing = (-0.2).sp),
    headlineSmall = TextStyle(fontFamily = Gabarito, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 22.sp),
    titleLarge = TextStyle(fontFamily = Gabarito, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 22.sp),
    titleMedium = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 21.sp),
    titleSmall = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 21.sp),
    bodyMedium = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp)
)

internal val LifeShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
internal fun LifeTheme(look: AppLook, dark: Boolean, content: @Composable () -> Unit) {
    val theme = lookTheme(look, dark)
    CompositionLocalProvider(LocalLifeTones provides theme.tones) {
        MaterialTheme(colorScheme = theme.colors, typography = LifeTypography, shapes = LifeShapes, content = content)
    }
}
