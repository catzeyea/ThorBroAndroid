package dev.catzeyea.thorbro.android.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import dev.catzeyea.thorbro.android.ui.theme.ThorColors
import dev.catzeyea.thorbro.android.ui.theme.ThorDimens
import dev.catzeyea.thorbro.android.ui.theme.ThorShapes
import dev.catzeyea.thorbro.android.ui.theme.ThorType
import dev.catzeyea.thorbro.android.ui.theme.du

// The buttons of the options bar on the right (Files tab, Saves tab).

/** Height of an options bar button, from the board (Files tab, options bar). */
const val OPTION_HEIGHT = 52

/**
 * One button of the options bar. [enabled] = false: greyed out; it can still take focus (so the
 * D-pad moves through the bar as usual), but A does nothing.
 */
class OptionItem(val label: String, val active: Boolean, val onClick: () -> Unit, val enabled: Boolean = true)

/** A button of the options bar: outlined, orange when [OptionItem.active]. Focus: outline and light fill on top. */
@Composable
fun OptionButton(item: OptionItem, onFocused: () -> Unit, modifier: Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val shape = ThorShapes.ButtonSecondary.shape()
    val active = item.active
    val enabled = item.enabled
    Box(
        modifier
            .fillMaxWidth()
            .height(OPTION_HEIGHT.du)
            .focusRing(shape, press = enabled)
            .drawBehind {
                val outline = shape.createOutline(size, layoutDirection, this)
                if (active) drawOutline(outline, ThorColors.Orange)
            }
            .border(ThorDimens.Outline, if (enabled) ThorColors.InkLine else ThorColors.InkHairline, shape)
            .onFocusChanged { if (it.isFocused) onFocused() }
            .controllerClickable(interaction, { if (enabled) item.onClick() })
            // Little side padding: "Empty trash" just fits the bar.
            .padding(horizontal = 4.du),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            item.label,
            style = ThorType.style(16, FontWeight.SemiBold, if (active) ThorColors.OnAccent else if (enabled) ThorColors.Ink else ThorColors.Mute.copy(alpha = 0.6f)),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
