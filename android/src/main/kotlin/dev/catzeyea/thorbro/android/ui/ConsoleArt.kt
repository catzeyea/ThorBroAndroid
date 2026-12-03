package dev.catzeyea.thorbro.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import dev.catzeyea.thorbro.android.saves.EmulatorSpec
import dev.catzeyea.thorbro.android.saves.Emulators
import dev.catzeyea.thorbro.android.ui.theme.ThorColors
import dev.catzeyea.thorbro.android.ui.theme.ThorShapes
import dev.catzeyea.thorbro.android.ui.theme.ThorType

/**
 * The picture of a console card in the Saves tab. For now a short label on a coloured tile; the
 * consoles' mascots replace it later. This is the only place that has to change for that (e.g. an
 * `Image(painterResource(...))` per console); the card only gives the size.
 */
@Composable
fun ConsoleArt(console: Console, size: Dp, modifier: Modifier = Modifier) {
    val glyph = consoleGlyph(console)
    Box(
        modifier.size(size).clip(ThorShapes.GameRow.shape()).background(consoleColor(console)),
        contentAlignment = Alignment.Center,
    ) {
        Text(glyph, style = ThorType.style(if (glyph.length <= 2) 40 else 30, FontWeight.Bold, ThorColors.OnAccent))
    }
}

/** The placeholder's label: the console's letter (or its short name). */
private fun consoleGlyph(console: Console): String = when (console) {
    Console.Switch -> "S"
    Console.Vita -> "V"
    Console.Ds -> "DS"
    Console.N3ds -> "3DS"
    Console.WiiGameCube -> "W"
    Console.Ps2 -> "P2"
    Console.WiiU -> "U"
    Console.Other -> "+"
}

/** The placeholder's colour, from the colours the app already uses for placeholders and type chips. */
private fun consoleColor(console: Console): Color = when (console) {
    Console.Switch -> ThorColors.Danger
    Console.Vita -> Color(0xFF8FA3B8)
    Console.Ds -> Color(0xFFD9CFA8)
    Console.N3ds -> ThorColors.Orange
    Console.WiiGameCube -> Color(0xFF8FA7A0)
    Console.Ps2 -> Color(0xFFB3A0C4)
    Console.WiiU -> ThorColors.Sage
    Console.Other -> ThorColors.Mute
}

/**
 * The colour of an emulator's section heading in the Saves tab. Fixed per emulator (by its place in
 * [Emulators.ALL]), so Eden is always orange and Eden Duo always sage.
 */
fun emulatorColor(emulator: EmulatorSpec): Color =
    EMULATOR_COLORS[Math.floorMod(Emulators.ALL.indexOf(emulator), EMULATOR_COLORS.size)]

private val EMULATOR_COLORS = listOf(
    ThorColors.Orange, ThorColors.Sage, ThorColors.Danger, Color(0xFF8FA3B8), Color(0xFFB3A0C4), Color(0xFFD9CFA8), Color(0xFF8FA7A0),
)
