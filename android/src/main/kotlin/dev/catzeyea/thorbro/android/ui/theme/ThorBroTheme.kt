package dev.catzeyea.thorbro.android.ui.theme

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.luminance
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.catzeyea.thorbro.android.R

// The ThorBro look (same tokens as the PC app). Screens and components take every color, corner,
// shadow and text style from this file, so the look can be changed in one place.
// Reference: docs/design/thorbro-android-design/DESIGN-ANDROID.md

/** Color tokens. Every value comes from the current [ThorPalette] ([ThorColors.palette]); changing it recolors the whole app. */
object ThorColors {
    /** The active palette. Compose state: everything that reads a color below redraws when it changes. */
    var palette by mutableStateOf(ThorThemes.Thor)

    val Bg get() = palette.bg
    val Panel get() = palette.panel
    val PanelSelected get() = palette.panelSelected
    val Ink get() = palette.ink
    /** Default outline of panels and secondary buttons. */
    val InkLine get() = Ink.copy(alpha = 0.78f)
    /** Quieter outline (small buttons, the L1/R1 chips in the header). */
    val InkSoft get() = Ink.copy(alpha = 0.5f)
    /** Divider lines between rows of a panel. */
    val InkHairline get() = Ink.copy(alpha = 0.2f)
    val Mute get() = palette.mute
    /** Body copy, a bit brighter than [Mute]. */
    val Body get() = palette.body
    val Sage get() = palette.sage
    val SageShadow get() = palette.sageShadow
    val Orange get() = palette.accent
    val OrangeShadow get() = palette.accentShadow
    val Danger get() = palette.danger
    val Shadow get() = palette.shadow
    /** Text on sage or orange fills. */
    val OnAccent get() = palette.onAccent
    /** The focus outline. */
    val Focus get() = Ink
    /** The light fill of a focused element (design "Variant A": about 12 % ink). */
    val FocusFill get() = Ink.copy(alpha = 0.12f)
}

/** One complete set of colors. "Orange" in [ThorColors] is the palette's [accent], "Sage" its second accent. */
@Immutable
data class ThorPalette(
    val id: String,
    val label: String,
    val bg: Color,
    val panel: Color,
    val panelSelected: Color,
    val ink: Color,
    val mute: Color,
    val body: Color,
    val sage: Color,
    val sageShadow: Color,
    val accent: Color,
    val accentShadow: Color,
    val danger: Color,
    val shadow: Color,
    val onAccent: Color,
)

/** The selectable themes (Settings tab). [Thor] is the original look and the default. */
object ThorThemes {
    val Thor = ThorPalette(
        "thor", "Thor", Color(0xFF1A1E1F), Color(0xFF252A2A), Color(0xFF2B312E), Color(0xFFEFE7D2), Color(0xFFB4B6AA), Color(0xFFC4C6BA),
        Color(0xFFA5B98C), Color(0xFF4A5C38), Color(0xFFF0A94B), Color(0xFF7A4A0F), Color(0xFFFF9C84), Color(0xFF0C0F0F), Color(0xFF1A1E1F),
    )
    val Midnight = ThorPalette(
        "midnight", "Midnight", Color(0xFF14181F), Color(0xFF1E242E), Color(0xFF263040), Color(0xFFE6ECF5), Color(0xFFA3AEBE), Color(0xFFBCC6D4),
        Color(0xFF8FC4B4), Color(0xFF2F5A4E), Color(0xFF7FB2F0), Color(0xFF254A7A), Color(0xFFFF9C9C), Color(0xFF080B10), Color(0xFF10141A),
    )
    val Forest = ThorPalette(
        "forest", "Forest", Color(0xFF161D17), Color(0xFF212B22), Color(0xFF2A372B), Color(0xFFE9EBD8), Color(0xFFAFB59E), Color(0xFFC3C9B2),
        Color(0xFFB7CF8A), Color(0xFF50662F), Color(0xFFD9B35A), Color(0xFF6E5518), Color(0xFFFF9C84), Color(0xFF0A0F0B), Color(0xFF161D17),
    )
    val Plum = ThorPalette(
        "plum", "Plum", Color(0xFF1C171F), Color(0xFF282230), Color(0xFF32293C), Color(0xFFF0E6F2), Color(0xFFB8AABF), Color(0xFFCDC0D3),
        Color(0xFF9FD0B0), Color(0xFF3E6650), Color(0xFFE59AC4), Color(0xFF7A2F5C), Color(0xFFFF9C84), Color(0xFF0D0A10), Color(0xFF1C171F),
    )
    val Paper = ThorPalette(
        "paper", "Paper", Color(0xFFF3EDDD), Color(0xFFFFFAEC), Color(0xFFE8E2CC), Color(0xFF2A2A24), Color(0xFF6E6E60), Color(0xFF45453B),
        Color(0xFF6F8F4E), Color(0xFFB9C7A0), Color(0xFFE08A1E), Color(0xFFB87A3A), Color(0xFFC0482E), Color(0xFFCFC8B0), Color(0xFF211F18),
    )

    /** Twilight: dusky violet-blue sky with a warm sunset-orange accent. */
    val Daemmerung = ThorPalette(
        "daemmerung", "Dämmerung", Color(0xFF1B1A2B), Color(0xFF26243B), Color(0xFF302D4A), Color(0xFFF2E6E0), Color(0xFFB5ADC4), Color(0xFFCCC4D6),
        Color(0xFF9CC9C0), Color(0xFF365F5A), Color(0xFFFF9A62), Color(0xFF8A3E1C), Color(0xFFFF8FA0), Color(0xFF0C0B16), Color(0xFF1B1A2B),
    )
    /** Aurora: deep polar night with northern-lights green and violet. */
    val Aurora = ThorPalette(
        "aurora", "Aurora", Color(0xFF0F1A1F), Color(0xFF172830), Color(0xFF1E3540), Color(0xFFE4F2EE), Color(0xFF9DB8B4), Color(0xFFB8D0CC),
        Color(0xFFB69CF0), Color(0xFF4C3A82), Color(0xFF5FE0B0), Color(0xFF1B6B50), Color(0xFFFF9CA8), Color(0xFF060C0F), Color(0xFF0B1418),
    )

    /** Cherry: dark wine with a rose accent (same colors as the PC app's "cherry"). */
    val Cherry = ThemeMath.derive("cherry", "Cherry", 0x1F1719, 0x2B2023, 0xF5E6E1, 0xE58F9B, 0xF0B04F, 0xFF8A7A, 0x1F1719, 0x0E0809)

    /** High contrast: black and white with strong green and yellow (same colors as the PC app's "contrast"). */
    val Contrast = ThemeMath.derive("contrast", "High contrast", 0x000000, 0x111111, 0xFFFFFF, 0x7CE08A, 0xFFD23F, 0xFF7A70, 0x000000, 0x2A2A2A)

    /** The fixed themes. "Custom colors" (id "custom") is built from [CustomColors] and listed separately. */
    val All = listOf(Thor, Midnight, Forest, Plum, Daemmerung, Aurora, Cherry, Paper, Contrast)

    /** The fixed theme with this id, or the custom one ([custom] colors) for "custom"; the default for anything else. */
    fun byId(id: String?, custom: CustomColors = CustomColors.Default): ThorPalette =
        if (id == "custom") custom.toPalette() else All.firstOrNull { it.id == id } ?: Thor
}

/**
 * The reference design is drawn on a 1280x720 landscape canvas. Sizes from it are "design units" (du).
 * [DesignScale] turns them into dp for the actual window, so the layout keeps its proportions on the
 * Thor (about 768x432 dp at the default density) and on other screens.
 */
object DesignScale {
    const val DESIGN_WIDTH = 1280f
    const val DESIGN_HEIGHT = 720f
    const val MIN = 0.5f
    const val MAX = 1.25f

    /** dp per design unit for a window of [widthDp] x [heightDp]. Pure function, unit-testable. */
    fun forWindow(widthDp: Float, heightDp: Float): Float =
        minOf(widthDp / DESIGN_WIDTH, heightDp / DESIGN_HEIGHT).coerceIn(MIN, MAX)
}

private val LocalDesignScale = staticCompositionLocalOf { 0.6f }

/** A size from the reference design, converted to dp for this window. */
val Number.du: Dp
    @Composable @ReadOnlyComposable
    get() = (toFloat() * LocalDesignScale.current).dp

/** A font size from the reference design, converted to sp (so the user's font size setting still applies). */
val Number.dsp: TextUnit
    @Composable @ReadOnlyComposable
    get() = (toFloat() * LocalDesignScale.current).sp

/** Fixed sizes that must not shrink with the design scale (accessibility minimums, focus ring). */
object ThorDimens {
    /** Minimum height of anything that can be touched or focused. */
    val MinTarget = 48.dp
    /** Minimum height of the main action buttons (Connect to PC, Play on Thor). */
    val MinMainAction = 64.dp
    val Outline = 2.dp
    /** The focus outline lies on the element's edge, as wide as [Outline]. */
    val FocusRingWidth = Outline
    /**
     * Room that scrolling containers keep around their content, so hard shadows are not cut off.
     * Kept at its old size (it also made room for the old outer focus ring), so layouts don't move.
     */
    val ScrollBleed = 12.dp
}

/**
 * Corner radii in design units, in CSS order: top-left, top-right, bottom-right, bottom-left.
 * The design gives every element slightly different corners ("hand-drawn" look).
 *
 * The reference also uses elliptical corners (CSS `a b c d / e f g h`). Compose's RoundedCornerShape
 * only has circular corners, so only the horizontal radii are kept.
 */
@Immutable
data class Corners(val topLeft: Int, val topRight: Int, val bottomRight: Int, val bottomLeft: Int) {
    constructor(all: Int) : this(all, all, all, all)

    @Composable
    @ReadOnlyComposable
    fun shape(): Shape = RoundedCornerShape(
        topStart = topLeft.du,
        topEnd = topRight.du,
        bottomEnd = bottomRight.du,
        bottomStart = bottomLeft.du,
    )
}

/** A hard drop shadow: no blur, just the shape again, offset and filled with [color]. Offsets in design units. */
@Immutable
class HardShadow(val x: Int, val y: Int, private val source: () -> Color = { ThorColors.Shadow }) {
    /** Read when drawing, so a theme change recolors shadows that were created once at startup. */
    val color: Color get() = source()
}

/** Corner sets and shadows used by the components. Values from the reference HTML files. */
object ThorShapes {
    val PcCard = Corners(24, 18, 26, 16)
    val StepCardQuiet = Corners(18, 24, 16, 26)
    val StepCardMain = Corners(26, 18, 24, 16)
    val GamesList = Corners(22, 18, 24, 16)
    val SelectedGameCard = Corners(26, 18, 24, 16)
    val SetupCards = listOf(
        Corners(22, 18, 24, 16),
        Corners(18, 24, 16, 22),
        Corners(24, 16, 20, 22),
        Corners(16, 22, 24, 18),
    )

    val TabActive = Corners(22, 16, 24, 15)
    val TabIdle = Corners(16)
    val ChipLeft = Corners(9, 7, 10, 7)
    val ChipRight = Corners(7, 10, 7, 9)
    val StatusChip = Corners(14, 10, 15, 11)

    val ButtonMain = Corners(22, 26, 20, 28)
    val ButtonSecondary = Corners(16, 13, 17, 12)
    val ButtonSmall = Corners(14, 11, 15, 12)
    val GameRow = Corners(14, 11, 15, 12)

    val Circle: Shape = CircleShape

    val PcCardShadow = HardShadow(5, 6)
    val StepQuietShadow = HardShadow(4, 5)
    val MainCardShadow = HardShadow(6, 6)
    val SetupShadows = listOf(HardShadow(5, 5), HardShadow(4, 6), HardShadow(6, 4), HardShadow(5, 6))
    val OrangeButtonShadow = HardShadow(4, 4) { ThorColors.OrangeShadow }
    val ActiveTabShadow = HardShadow(3, 3) { ThorColors.OrangeShadow }
    val SageButtonShadow = HardShadow(4, 4) { ThorColors.SageShadow }

    /** Tilt of the active tab, in degrees. */
    const val ACTIVE_TAB_ROTATION = -1f
}

/** The only font family of the app, bundled in res/font (no downloadable fonts: the app has no INTERNET permission). */
val JetBrainsMono = FontFamily(
    Font(R.font.jetbrains_mono_regular, FontWeight.Normal),
    Font(R.font.jetbrains_mono_medium, FontWeight.Medium),
    Font(R.font.jetbrains_mono_semibold, FontWeight.SemiBold),
    Font(R.font.jetbrains_mono_bold, FontWeight.Bold),
)

/** Text styles, sizes in design units. Line height is optional, as a multiple of the font size. */
object ThorType {
    @Composable
    @ReadOnlyComposable
    fun style(
        size: Int,
        weight: FontWeight = FontWeight.Normal,
        color: Color = Color.Unspecified,
        lineHeight: Float? = null,
        letterSpacingEm: Float = 0f,
    ): TextStyle = TextStyle(
        fontFamily = JetBrainsMono,
        fontWeight = weight,
        fontSize = size.dsp,
        color = color,
        lineHeight = lineHeight?.let { (size * it).dsp } ?: TextUnit.Unspecified,
        letterSpacing = letterSpacingEm.em,
    )

    // Named styles shared by several screens.
    @Composable @ReadOnlyComposable fun brand() = style(26, FontWeight.Bold, letterSpacingEm = -0.01f)
    @Composable @ReadOnlyComposable fun label() = style(14, color = ThorColors.Mute)
    @Composable @ReadOnlyComposable fun body() = style(16, color = ThorColors.Body, lineHeight = 1.4f)
    @Composable @ReadOnlyComposable fun small() = style(14, color = ThorColors.Mute, lineHeight = 1.5f)
    /** Title of a panel in Settings-like screens. */
    @Composable @ReadOnlyComposable fun sectionTitle() = style(22, FontWeight.Bold, lineHeight = 1.2f)
    @Composable @ReadOnlyComposable fun cardTitle() = style(24, FontWeight.Bold, lineHeight = 1.2f)
    @Composable @ReadOnlyComposable fun bigTitle() = style(34, FontWeight.Bold, lineHeight = 1.1f)
    @Composable @ReadOnlyComposable fun hint() = style(15, color = ThorColors.Mute)
}

private fun thorTypography(): Typography {
    val base = TextStyle(fontFamily = JetBrainsMono, color = ThorColors.Ink)
    val defaults = Typography()
    return Typography(
        displayLarge = defaults.displayLarge.merge(base),
        displayMedium = defaults.displayMedium.merge(base),
        displaySmall = defaults.displaySmall.merge(base),
        headlineLarge = defaults.headlineLarge.merge(base),
        headlineMedium = defaults.headlineMedium.merge(base),
        headlineSmall = defaults.headlineSmall.merge(base),
        titleLarge = defaults.titleLarge.merge(base),
        titleMedium = defaults.titleMedium.merge(base),
        titleSmall = defaults.titleSmall.merge(base),
        bodyLarge = defaults.bodyLarge.merge(base),
        bodyMedium = defaults.bodyMedium.merge(base),
        bodySmall = defaults.bodySmall.merge(base),
        labelLarge = defaults.labelLarge.merge(base),
        labelMedium = defaults.labelMedium.merge(base),
        labelSmall = defaults.labelSmall.merge(base),
    )
}

private fun thorColorScheme() = (if (ThorColors.Bg.luminance() > 0.5f) lightColorScheme(
    background = ThorColors.Bg,
    surface = ThorColors.Panel,
    onBackground = ThorColors.Ink,
    onSurface = ThorColors.Ink,
    primary = ThorColors.Orange,
    onPrimary = ThorColors.OnAccent,
    error = ThorColors.Danger,
) else darkColorScheme(
    background = ThorColors.Bg,
    surface = ThorColors.Panel,
    onBackground = ThorColors.Ink,
    onSurface = ThorColors.Ink,
    primary = ThorColors.Orange,
    onPrimary = ThorColors.OnAccent,
    error = ThorColors.Danger,
))

/**
 * Applies the ThorBro look: dark colors, JetBrains Mono everywhere, and the design scale for this window.
 * Material3 is only used for Text; its typography is set to JetBrains Mono as well so nothing falls back
 * to the system font.
 *
 * [motion]: animations on or off for everything below (see ThorMotion.kt and [LocalMotion]).
 * [density]: factor on the design scale (Settings, Appearance: compact 0.9, normal 1, roomy 1.12).
 */
@Composable
fun ThorBroTheme(motion: Boolean = true, density: Float = 1f, content: @Composable () -> Unit) {
    BoxWithConstraints {
        val scale = DesignScale.forWindow(maxWidth.value, maxHeight.value) * density
        // Created once: a new color scheme on every recomposition (e.g. every tab switch) would make
        // MaterialTheme's static composition local change, which recomposes the whole UI.
        val typography = remember(ThorColors.palette) { thorTypography() }
        val colors = remember(ThorColors.palette) { thorColorScheme() }
        MaterialTheme(colorScheme = colors, typography = typography) {
            CompositionLocalProvider(
                LocalDesignScale provides scale,
                LocalContentColor provides ThorColors.Ink,
                LocalMotion provides motion,
            ) {
                ProvideTextStyle(ThorType.style(16, color = ThorColors.Ink), content)
            }
        }
    }
}
