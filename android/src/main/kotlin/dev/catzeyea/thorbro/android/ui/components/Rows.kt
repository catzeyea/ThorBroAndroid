package dev.catzeyea.thorbro.android.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import dev.catzeyea.thorbro.android.ui.theme.ThorColors
import dev.catzeyea.thorbro.android.ui.theme.ThorShapes
import dev.catzeyea.thorbro.android.ui.theme.ThorType
import dev.catzeyea.thorbro.android.ui.theme.du

/** Sage fill of a [selected] row. Focus is drawn by [focusRing] on top (outline and light fill). */
fun Modifier.selectedFill(shape: Shape, selected: Boolean, fill: Color = ThorColors.Sage): Modifier =
    if (!selected) this else drawBehind { drawOutline(shape.createOutline(size, layoutDirection, this), fill) }

/** Rows are smaller than the 48 dp touch minimum (the design shows about 7 rows), but stay tappable. */
private val MIN_ROW_HEIGHT = 40.dp

/**
 * A row in a list (files, places, saves): title, optional second line and a value on the right.
 * [selected] rows are sage with dark text. Focus adds the outline and light fill of [focusRing],
 * decided at draw time, so a row that gets focus is drawn complete in the same frame.
 */
@Composable
fun ListRow(
    title: String,
    onActivate: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: String? = null,
    selected: Boolean = false,
    onFocused: () -> Unit = {},
    onTap: () -> Unit = onActivate,
    titleSize: Int = 20,
) {
    val interaction = remember { MutableInteractionSource() }
    val shape = ThorShapes.GameRow.shape()
    val ink = if (selected) ThorColors.OnAccent else ThorColors.Ink
    val soft = if (selected) ThorColors.OnAccent else ThorColors.Mute
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = max(46.du, MIN_ROW_HEIGHT))
            .focusRing(shape)
            .selectedFill(shape, selected)
            .onFocusChanged { if (it.isFocused) onFocused() }
            .controllerClickable(interaction, onActivate, onTap)
            .padding(horizontal = 20.du, vertical = 6.du),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.du),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.du)) {
            BasicText(
                title,
                style = ThorType.style(titleSize, FontWeight.Medium),
                color = { ink },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                BasicText(subtitle, style = ThorType.style(14), color = { soft }, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (trailing != null) BasicText(trailing, style = ThorType.style(16, FontWeight.Medium), color = { ink }, maxLines = 1)
    }
}

/**
 * A titled panel with the standard padding and shadow, used for the cards of a settings-like screen.
 * [cornerIndex] picks one of [ThorShapes.SetupCards] (every card gets slightly different corners).
 */
@Composable
fun SectionPanel(
    title: String,
    cornerIndex: Int,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val corners = ThorShapes.SetupCards[Math.floorMod(cornerIndex, ThorShapes.SetupCards.size)]
    Column(
        modifier.fillMaxWidth().panel(corners, shadow = ThorShapes.PcCardShadow).padding(horizontal = 24.du, vertical = 20.du),
        verticalArrangement = Arrangement.spacedBy(6.du),
    ) {
        BasicText(title, style = ThorType.sectionTitle().copy(color = ThorColors.Ink))
        content()
    }
}
