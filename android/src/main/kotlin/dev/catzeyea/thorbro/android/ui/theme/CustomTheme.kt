package dev.catzeyea.thorbro.android.ui.theme

import androidx.compose.ui.graphics.Color
import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * The five base colors of a theme, same fields as the PC app's "Custom colors" (js/core/themes.js):
 * page background, cards, text, accent (the PC "accent", here [ThorPalette.sage]) and main action
 * (the PC "hi", here [ThorPalette.accent]). Colors are plain "#RRGGBB" ints without alpha so they can
 * be stored and checked without Android classes.
 */
data class CustomColors(val bg: Int, val panel: Int, val ink: Int, val accent: Int, val hi: Int) {
    companion object {
        private const val MIN_CONTRAST = 4.5

        /** Same defaults as the PC app. */
        val Default = CustomColors(0x1A1E1F, 0x252A2A, 0xEFE7D2, 0x8FA7A0, 0xFF9C84)

        /** The stored form: five hex values joined by commas ("1a1e1f,252a2a,..."). Bad input gives null. */
        fun parse(text: String?): CustomColors? {
            val parts = text?.split(',')?.map { it.trim().removePrefix("#") } ?: return null
            if (parts.size != 5) return null
            val v = parts.map { if (it.length == 6) it.toIntOrNull(16) else null }
            if (v.any { it == null }) return null
            return CustomColors(v[0]!!, v[1]!!, v[2]!!, v[3]!!, v[4]!!)
        }
    }

    fun encode(): String = listOf(bg, panel, ink, accent, hi).joinToString(",") { hex(it).removePrefix("#") }

    /** The palette derived from the five colors, the same way the PC app derives its tokens. */
    fun toPalette(): ThorPalette = ThemeMath.derive("custom", "Custom colors", bg, panel, ink, accent, hi, 0xFF9C84, onFor(accent, hi), ThemeMath.mix(bg, 0x000000, 0.5))

    /** Text on the accent and main-action fills: dark or white, whichever reads better on both. */
    private fun onFor(a: Int, b: Int): Int {
        val dark = 0x161616
        val white = 0xFFFFFF
        val darkScore = minOf(ThemeMath.contrast(dark, a), ThemeMath.contrast(dark, b))
        val whiteScore = minOf(ThemeMath.contrast(white, a), ThemeMath.contrast(white, b))
        return if (darkScore >= whiteScore) dark else white
    }

    /** Warnings for combinations that are hard to read (text on the page and on cards below 4.5:1). Empty = fine. */
    fun contrastWarnings(): List<String> = buildList {
        if (ThemeMath.contrast(ink, bg) < MIN_CONTRAST) add(L10n.s(R.string.color_warn_text_bg))
        if (ThemeMath.contrast(ink, panel) < MIN_CONTRAST) add(L10n.s(R.string.color_warn_text_cards))
        if (ThemeMath.contrast(accent, bg) < 3.0) add(L10n.s(R.string.color_warn_accent))
    }

    fun with(field: Field, color: Int): CustomColors = when (field) {
        Field.Background -> copy(bg = color)
        Field.Cards -> copy(panel = color)
        Field.Text -> copy(ink = color)
        Field.Accent -> copy(accent = color)
        Field.MainAction -> copy(hi = color)
    }

    fun get(field: Field): Int = when (field) {
        Field.Background -> bg
        Field.Cards -> panel
        Field.Text -> ink
        Field.Accent -> accent
        Field.MainAction -> hi
    }

    /** The five editable colors, with the PC app's labels. */
    enum class Field(private val labelId: Int, val presets: List<Int>) {
        Background(R.string.color_background, listOf(0x1A1E1F, 0x12161F, 0x161D17, 0x1C171F, 0x1F1719, 0x0F1A1F, 0x000000, 0xF3EDDD)),
        Cards(R.string.color_cards, listOf(0x252A2A, 0x1B2130, 0x212B22, 0x282230, 0x2B2023, 0x172830, 0x111111, 0xFFFAEC)),
        Text(R.string.color_text, listOf(0xEFE7D2, 0xE6ECF5, 0xE9EBD8, 0xF5E6E1, 0xE4F2EE, 0xFFFFFF, 0x2A2A24)),
        Accent(R.string.color_accent, listOf(0x8FA7A0, 0xA5B98C, 0x7FB2F0, 0xB69CF0, 0x5FE0B0, 0xE59AC4, 0x7CE08A, 0x55743B)),
        MainAction(R.string.color_main_action, listOf(0xFF9C84, 0xF0A94B, 0xFF9A62, 0xD9B35A, 0xF0B04F, 0xFFD23F, 0xE08A1E, 0xB05E0C)),
        ;

        val label: String get() = L10n.s(labelId)
    }
}

/** "#RRGGBB" of a 24-bit color. */
fun hex(rgb: Int): String = "#%06X".format(rgb and 0xFFFFFF)

/** Color math shared by the custom, Cherry and High contrast themes. All colors are 24-bit RGB ints. */
object ThemeMath {
    fun mix(a: Int, b: Int, t: Double): Int {
        fun ch(shift: Int): Int {
            val x = (a shr shift) and 0xFF
            val y = (b shr shift) and 0xFF
            return (x + (y - x) * t).roundToInt().coerceIn(0, 255)
        }
        return (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    private fun lin(c: Int): Double {
        val s = c / 255.0
        return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
    }

    /** WCAG relative luminance, 0..1. */
    fun luminance(rgb: Int): Double =
        0.2126 * lin((rgb shr 16) and 0xFF) + 0.7152 * lin((rgb shr 8) and 0xFF) + 0.0722 * lin(rgb and 0xFF)

    /** WCAG contrast ratio, 1..21. */
    fun contrast(a: Int, b: Int): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    private fun color(rgb: Int) = Color(0xFF000000.toInt() or (rgb and 0xFFFFFF))

    /** All palette values from the base colors, like the PC app's `themeTokens`. */
    fun derive(id: String, label: String, bg: Int, panel: Int, ink: Int, accent: Int, hi: Int, danger: Int, on: Int, shadow: Int): ThorPalette {
        val dark = luminance(bg) < 0.18
        val toward = if (dark) 0xFFFFFF else 0x000000
        return ThorPalette(
            id = id, label = label,
            bg = color(bg), panel = color(panel), panelSelected = color(mix(panel, toward, 0.06)),
            ink = color(ink), mute = color(mix(ink, bg, 0.25)), body = color(mix(ink, bg, 0.15)),
            sage = color(accent), sageShadow = color(mix(accent, shadow, 0.55)),
            accent = color(hi), accentShadow = color(mix(hi, shadow, 0.6)),
            danger = color(danger), shadow = color(shadow), onAccent = color(on),
        )
    }
}
