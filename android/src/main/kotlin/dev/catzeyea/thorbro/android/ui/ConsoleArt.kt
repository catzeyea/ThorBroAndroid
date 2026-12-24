package dev.catzeyea.thorbro.android.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import dev.catzeyea.thorbro.android.R
import dev.catzeyea.thorbro.android.saves.EmulatorSpec
import dev.catzeyea.thorbro.android.saves.Emulators
import dev.catzeyea.thorbro.android.ui.theme.ThorColors
import dev.catzeyea.thorbro.android.ui.theme.ThorShapes
import dev.catzeyea.thorbro.android.ui.theme.ThorType

/**
 * The picture of a console card in the Saves tab: the console's little ThorBro-style mascot on a
 * softly tinted tile, or (for "Other", which has no mascot) a label on a solid tile. The card only
 * gives the size.
 */
@Composable
fun ConsoleArt(console: Console, size: Dp, modifier: Modifier = Modifier) {
    val mascot = consoleMascot(console)
    if (mascot != null) {
        Box(
            modifier.size(size).clip(ThorShapes.GameRow.shape()).background(consoleColor(console).copy(alpha = 0.3f)),
            contentAlignment = Alignment.Center,
        ) {
            Image(painterResource(mascot), contentDescription = null, modifier = Modifier.fillMaxSize().padding(size * 0.03f))
        }
        return
    }
    val glyph = consoleGlyph(console)
    Box(
        modifier.size(size).clip(ThorShapes.GameRow.shape()).background(consoleColor(console)),
        contentAlignment = Alignment.Center,
    ) {
        Text(glyph, style = ThorType.style(if (glyph.length <= 2) 40 else 30, FontWeight.Bold, ThorColors.OnAccent))
    }
}

/**
 * The picture of a memory card tile in the Saves tab (a PS2 card holds many games, so it has no game
 * cover): a card drawn on the PS2 colour, with its slot [number] on the label (none for other names).
 * Like [ConsoleArt], this is the only place to change for a real picture; the tile only gives the size.
 */
@Composable
fun MemoryCardArt(number: String?, size: Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size).clip(ThorShapes.GameRow.shape()).background(consoleColor(Console.Ps2)), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val s = this.size.minDimension
            val body = Size(s * 0.46f, s * 0.66f)
            val topLeft = Offset((this.size.width - body.width) / 2, (this.size.height - body.height) / 2)
            drawRoundRect(ThorColors.OnAccent, topLeft, body, CornerRadius(s * 0.05f))
            // Contacts along the top edge, the end that goes into the console.
            val contacts = 7
            val gap = body.width * 0.04f
            val contactWidth = (body.width * 0.8f - gap * (contacts - 1)) / contacts
            for (i in 0 until contacts) {
                drawRect(
                    ThorColors.Mute,
                    Offset(topLeft.x + body.width * 0.1f + i * (contactWidth + gap), topLeft.y + s * 0.04f),
                    Size(contactWidth, s * 0.07f),
                )
            }
            // The label.
            drawRoundRect(
                ThorColors.Ink,
                Offset(topLeft.x + s * 0.05f, topLeft.y + s * 0.18f),
                Size(body.width - s * 0.1f, body.height - s * 0.28f),
                CornerRadius(s * 0.02f),
            )
        }
        if (number != null) {
            Text(
                number,
                style = ThorType.style(if (number.length <= 2) 34 else 24, FontWeight.Bold, ThorColors.OnAccent),
                // The label sits a little below the card's middle.
                modifier = Modifier.padding(top = size * 0.08f),
            )
        }
    }
}

/** The console's mascot picture, or null where there is none yet ("Other"). */
@DrawableRes
private fun consoleMascot(console: Console): Int? = when (console) {
    Console.Switch -> R.drawable.thorbro_console_switch
    Console.Vita -> R.drawable.thorbro_console_vita
    Console.Ds -> R.drawable.thorbro_console_ds
    Console.N3ds -> R.drawable.thorbro_console_3ds
    Console.WiiGameCube -> R.drawable.thorbro_console_wii_gamecube
    Console.Ps2 -> R.drawable.thorbro_console_ps2
    Console.WiiU -> R.drawable.thorbro_console_wiiu
    Console.Other -> null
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
