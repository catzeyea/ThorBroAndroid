package dev.catzeyea.thorbro.android.ui.components

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.catzeyea.thorbro.android.ui.navigation.ControllerKeys
import dev.catzeyea.thorbro.android.ui.theme.Corners
import dev.catzeyea.thorbro.android.ui.theme.HardShadow
import dev.catzeyea.thorbro.android.ui.theme.LocalMotion
import dev.catzeyea.thorbro.android.ui.theme.ThorColors
import dev.catzeyea.thorbro.android.ui.theme.ThorDimens
import dev.catzeyea.thorbro.android.ui.theme.ThorMotion
import dev.catzeyea.thorbro.android.ui.theme.ThorShapes
import dev.catzeyea.thorbro.android.ui.theme.ThorType
import dev.catzeyea.thorbro.android.ui.theme.du

// Building blocks for all screens. Colors, corners and sizes come from ui/theme/ThorBroTheme.kt.

/** Keeps the screen from turning off while [active] (long copies and save backups, issue #183). */
@Composable
fun KeepScreenOn(active: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, active) {
        view.keepScreenOn = active
        onDispose { view.keepScreenOn = false }
    }
}

// ---------------------------------------------------------------------------------------------
// Modifiers
// ---------------------------------------------------------------------------------------------

/**
 * Draws the focus look (design "Variant A") while the focusable element further down the modifier
 * chain has focus: a light cream fill over the element and a 2 dp cream outline of [shape] that lies
 * exactly on the element's edge, inside its bounds like `Modifier.border`. Nothing sticks out and
 * the element keeps its size. Put it early in the chain (before `focusable` / [controllerClickable])
 * so it is drawn on top of the element, its background and its own border.
 *
 * [outside]: the outline lies directly outside the edge instead (no gap, the element keeps its size).
 * For the light file tiles of the Files grid, whose own cream border would hide an outline on the edge.
 * [width]: the outline's width (the Saves covers and console cards use a thicker one).
 *
 * The focus state is written by `onFocusChanged` (called right when focus moves) and only read while
 * drawing. So a focus change only redraws, without a recomposition, and the outline appears in the
 * same frame as the focus change. (Going through `collectIsFocusedAsState` cost one extra frame.)
 *
 * With animations on ([LocalMotion]) the element also lifts while focused and sinks while pressed
 * (see [focusLift] and ThorMotion.kt). The outline still appears at once; only the scale animates.
 * [lift]: false for elements that should stay still (text fields). [press]: false for elements that
 * do nothing on A (text cards, greyed-out buttons), so they don't pretend to react. [glow]: a warm
 * glow breathes around big cards and main buttons while they are focused.
 */
@Composable
fun Modifier.focusRing(
    shape: Shape,
    outside: Boolean = false,
    width: Dp = ThorDimens.FocusRingWidth,
    lift: Boolean = true,
    press: Boolean = true,
    glow: Boolean = false,
): Modifier {
    val focused = remember { mutableStateOf(false) }
    val lifter = if (LocalMotion.current && lift) rememberFocusLift() else null
    return this
        .then(if (lifter != null) Modifier.focusLift(lifter, press, glow, shape) else Modifier)
        .drawWithCache {
            val width = width.toPx()
            val fill = shape.createOutline(size, layoutDirection, this)
            // The stroke is centered on the path: move it half its width inwards (on the edge) or
            // outwards (outside the edge).
            val grow = if (outside) width else -width
            val line = shape.createOutline(Size(size.width + grow, size.height + grow), layoutDirection, this)
            val stroke = Stroke(width)
            onDrawWithContent {
                drawContent()
                if (focused.value) {
                    drawOutline(fill, ThorColors.FocusFill)
                    translate(-grow / 2, -grow / 2) { drawOutline(line, ThorColors.Focus, style = stroke) }
                }
            }
        }
        .onFocusChanged {
            focused.value = it.isFocused
            lifter?.focus(it.isFocused)
        }
}

/** A hard drop shadow (no blur): [shape] again, moved by the shadow's offset. Draws behind the element. */
@Composable
fun Modifier.hardShadow(shadow: HardShadow, shape: Shape): Modifier {
    val x = shadow.x.du
    val y = shadow.y.du
    return drawBehind {
        val outline = shape.createOutline(size, layoutDirection, this)
        translate(x.toPx(), y.toPx()) { drawOutline(outline, shadow.color) }
    }
}

/** Panel look: hard shadow, fill and 2dp outline. */
@Composable
fun Modifier.panel(
    corners: Corners,
    background: Color = ThorColors.Panel,
    border: Color = ThorColors.InkLine,
    shadow: HardShadow? = null,
): Modifier {
    val shape = corners.shape()
    return this
        .then(if (shadow != null) Modifier.hardShadow(shadow, shape) else Modifier)
        .background(background, shape)
        .border(ThorDimens.Outline, border, shape)
}

/**
 * Makes an element focusable and activatable by controller, keyboard and touch.
 *
 * Unlike Modifier.clickable, the element can hold focus in touch mode too. So the focus ring is always
 * somewhere on screen, D-pad navigation starts from a known place, and initial focus works right after
 * launch. A tap moves focus to the element, so the ring follows the finger as well.
 *
 * [onActivate] runs when a confirm key (A, D-pad center, Enter) is released; it only runs if the same
 * element also got the key press, so a press that moved focus elsewhere cannot trigger the next element.
 * [onTap] runs on a touch tap (defaults to [onActivate]). [onLongPress] (optional) runs when a finger
 * rests on the element; the tap then does not run. Both move focus to the element first.
 */
@Composable
fun Modifier.controllerClickable(
    interactionSource: MutableInteractionSource,
    onActivate: () -> Unit,
    onTap: () -> Unit = onActivate,
    onLongPress: (() -> Unit)? = null,
): Modifier {
    val activate by rememberUpdatedState(onActivate)
    val tap by rememberUpdatedState(onTap)
    val longPress by rememberUpdatedState(onLongPress)
    val hasLongPress = onLongPress != null
    val requester = remember { FocusRequester() }
    var pressed by remember { mutableStateOf(false) }
    return this
        .semantics(mergeDescendants = true) {
            role = Role.Button
            onClick { activate(); true }
        }
        .onKeyEvent { event ->
            if (!ControllerKeys.isConfirm(event.nativeKeyEvent.keyCode)) return@onKeyEvent false
            when (event.type) {
                KeyEventType.KeyDown -> pressed = true
                KeyEventType.KeyUp -> if (pressed) {
                    pressed = false
                    activate()
                }
            }
            // Consume down and up, so Android does not also send a fallback key for the A button.
            true
        }
        .onFocusChanged { if (!it.isFocused) pressed = false }
        .focusRequester(requester)
        .focusable(interactionSource = interactionSource)
        .pointerInput(hasLongPress) {
            detectTapGestures(
                onTap = {
                    requester.requestFocus()
                    tap()
                },
                onLongPress = if (hasLongPress) {
                    {
                        requester.requestFocus()
                        longPress?.invoke()
                    }
                } else {
                    null
                },
            )
        }
}

/**
 * A focusable element without an action (a text card). It lets the D-pad reach and scroll to text
 * that would otherwise be out of reach, and shows the focus ring while focused.
 */
@Composable
fun Modifier.focusableCard(shape: Shape, interactionSource: MutableInteractionSource): Modifier {
    val requester = remember { FocusRequester() }
    return this
        .focusRing(shape, press = false)
        .focusRequester(requester)
        .focusable(interactionSource = interactionSource)
        .pointerInput(Unit) { detectTapGestures(onTap = { requester.requestFocus() }) }
}

// ---------------------------------------------------------------------------------------------
// Buttons
// ---------------------------------------------------------------------------------------------

enum class ButtonKind {
    /** Big orange main action with an "A" badge (Connect to PC, Play on Thor). */
    Main,

    /** Outlined button (Open Tailscale). */
    Secondary,

    /** Smaller, quieter outlined button (Open Moonlight only, links). */
    Small,
}

/**
 * A ThorBro button. [fontSize] is in design units; null uses the kind's default size.
 * [badge] draws a controller glyph ("A", "X") inside the button; main buttons show "A" by default.
 * [minHeight] overrides the default minimum height (64 dp for main buttons, 48 dp for the others).
 * A button that isn't [enabled] is greyed out (an outline in the faint ink, muted text, no orange) and
 * does nothing, but still takes focus, so the D-pad can reach it and the text below it can be read.
 * [onLongPress] (optional) runs when a finger rests on the button, instead of [onClick].
 */
@Composable
fun ThorButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.Secondary,
    badge: String? = if (kind == ButtonKind.Main) "A" else null,
    fontSize: Int? = null,
    minHeight: Dp? = null,
    enabled: Boolean = true,
    onLongPress: (() -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val corners = when (kind) {
        ButtonKind.Main -> ThorShapes.ButtonMain
        ButtonKind.Secondary -> ThorShapes.ButtonSecondary
        ButtonKind.Small -> ThorShapes.ButtonSmall
    }
    val shape = corners.shape()
    val size = fontSize ?: when (kind) {
        ButtonKind.Main -> 24
        ButtonKind.Secondary -> 18
        ButtonKind.Small -> 16
    }
    val textColor = when {
        !enabled -> ThorColors.Mute.copy(alpha = 0.6f)
        kind == ButtonKind.Main -> ThorColors.OnAccent
        else -> ThorColors.Ink
    }
    val weight = when (kind) {
        ButtonKind.Main -> FontWeight.Bold
        ButtonKind.Secondary -> FontWeight.SemiBold
        ButtonKind.Small -> FontWeight.Medium
    }
    val (padH, padV) = when (kind) {
        ButtonKind.Main -> 34.du to 18.du
        ButtonKind.Secondary -> 26.du to 14.du
        ButtonKind.Small -> 20.du to 12.du
    }
    val surface = when {
        !enabled -> Modifier.border(ThorDimens.Outline, ThorColors.InkHairline, shape)
        kind == ButtonKind.Main -> Modifier
            .hardShadow(ThorShapes.OrangeButtonShadow, shape)
            .background(ThorColors.Orange, shape)
            .border(ThorDimens.Outline, ThorColors.Ink, shape)
        kind == ButtonKind.Secondary -> Modifier.border(ThorDimens.Outline, ThorColors.InkLine, shape)
        else -> Modifier.border(ThorDimens.Outline, ThorColors.InkSoft, shape)
    }
    val height = minHeight ?: if (kind == ButtonKind.Main) ThorDimens.MinMainAction else ThorDimens.MinTarget

    Row(
        modifier
            .focusRing(shape, press = enabled, glow = enabled && kind == ButtonKind.Main)
            .then(surface)
            .controllerClickable(
                interaction,
                { if (enabled) onClick() },
                onLongPress = onLongPress?.let { longPress -> { if (enabled) longPress() } },
            )
            .heightIn(min = height)
            .padding(horizontal = padH, vertical = padV),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.du),
    ) {
        if (badge != null) {
            ButtonGlyph(badge, diameter = (size + 6).du, fontSize = (size * 2) / 3, color = textColor)
        }
        // weight(fill = false): a long label wraps inside the button instead of running out of it.
        Text(text, style = ThorType.style(size, weight, textColor), modifier = Modifier.weight(1f, fill = false))
    }
}

// ---------------------------------------------------------------------------------------------
// Small pieces
// ---------------------------------------------------------------------------------------------

/** A round controller button glyph ("A", "B"). */
@Composable
fun ButtonGlyph(letter: String, diameter: Dp, fontSize: Int, color: Color = ThorColors.Ink) {
    Box(
        Modifier.size(diameter).border(ThorDimens.Outline, color, ThorShapes.Circle),
        contentAlignment = Alignment.Center,
    ) {
        Text(letter, style = ThorType.style(fontSize, FontWeight.Bold, color), textAlign = TextAlign.Center)
    }
}

/** A shoulder button chip ("L1", "R1"). */
@Composable
fun KeyChip(label: String, corners: Corners, border: Color, textColor: Color, weight: FontWeight) {
    val shape = corners.shape()
    Box(Modifier.border(ThorDimens.Outline, border, shape).padding(horizontal = 9.du, vertical = 3.du)) {
        Text(label, style = ThorType.style(13, weight, textColor))
    }
}

/** The numbered circle of a step card. */
@Composable
fun StepNumber(number: Int, fill: Color, diameter: Int = 52, fontSize: Int = 24) {
    Box(
        Modifier
            .size(diameter.du)
            .background(fill, ThorShapes.Circle)
            .border(ThorDimens.Outline, ThorColors.Ink, ThorShapes.Circle),
        contentAlignment = Alignment.Center,
    ) {
        Text(number.toString(), style = ThorType.style(fontSize, FontWeight.Bold, ThorColors.OnAccent))
    }
}

/** A small sage label, e.g. "✓ profile received". */
@Composable
fun StatusChip(text: String, modifier: Modifier = Modifier) {
    val shape = ThorShapes.StatusChip.shape()
    Box(modifier.background(ThorColors.Sage, shape).padding(horizontal = 14.du, vertical = 6.du)) {
        Text(text, style = ThorType.style(15, FontWeight.SemiBold, ThorColors.OnAccent))
    }
}

/** "Label .......... value" with an optional hairline below. */
@Composable
fun InfoRow(label: String, value: String, divider: Boolean = true) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(
                if (divider) {
                    Modifier.drawBehind {
                        val y = size.height - 0.5f
                        drawLine(ThorColors.InkHairline, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                    }.padding(bottom = 10.du)
                } else {
                    Modifier
                },
            ),
        horizontalArrangement = Arrangement.spacedBy(12.du),
    ) {
        Text(label, style = ThorType.style(16, color = ThorColors.Mute))
        Text(
            value,
            modifier = Modifier.weight(1f),
            style = ThorType.style(16, color = ThorColors.Ink),
            textAlign = TextAlign.End,
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Bottom hint bar
// ---------------------------------------------------------------------------------------------

/** One entry of the hint bar: controller [keys] (e.g. "A", or "L1" + "R1") and what they do. */
data class Hint(val keys: List<String>, val label: String)

/** A short message at the right end of the hint bar (e.g. "Tailscale is not installed"). */
data class Notice(val text: String, val isError: Boolean, val id: Long)

@Composable
fun HintBar(hints: List<Hint>, notice: Notice?, modifier: Modifier = Modifier) {
    val motion = LocalMotion.current
    // New hints fade up; a new notice rises into place (ThorMotion.kt). 1 = just changed, 0 = at rest.
    val hintsArrival = rememberArrival(hints, motion, ThorMotion.HINTS_MILLIS)
    val noticeArrival = rememberArrival(notice?.id, motion, ThorMotion.NOTICE_MILLIS)
    val risePx = with(LocalDensity.current) { ThorMotion.NOTICE_RISE_DU.du.toPx() }
    val hintsLayer = Modifier.graphicsLayer { alpha = 1f - hintsArrival.floatValue * (1f - ThorMotion.HINTS_START_ALPHA) }
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(30.du),
    ) {
        hints.forEach { hint ->
            Row(hintsLayer, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.du)) {
                hint.keys.forEachIndexed { index, key ->
                    // Face buttons (A, B, X, Y) are round; everything else ("Select", "L1", "▶") is a chip.
                    if (key.length == 1 && key[0].isLetter()) {
                        ButtonGlyph(key, diameter = 28.du, fontSize = 14)
                    } else {
                        KeyChip(
                            key,
                            if (index == 0) ThorShapes.ChipLeft else ThorShapes.ChipRight,
                            border = ThorColors.Ink,
                            textColor = ThorColors.Ink,
                            weight = FontWeight.Bold,
                        )
                    }
                }
                Text(hint.label, style = ThorType.hint())
            }
        }
        if (notice != null) {
            Box(
                Modifier.weight(1f).graphicsLayer {
                    val p = noticeArrival.floatValue
                    alpha = 1f - p
                    translationY = p * risePx
                },
                contentAlignment = Alignment.CenterEnd,
            ) {
                val shape = ThorShapes.StatusChip.shape()
                val color = if (notice.isError) ThorColors.Danger else ThorColors.Sage
                Text(
                    notice.text,
                    modifier = Modifier.border(ThorDimens.Outline, color, shape).padding(horizontal = 12.du, vertical = 4.du),
                    style = ThorType.style(15, FontWeight.SemiBold, color),
                )
            }
        }
    }
}

/**
 * 1 right when [key] changes (set before that frame is drawn), then eases to 0 in [millis].
 * Only read it while drawing (graphicsLayer), so it never recomposes. Stays 0 with [motion] off.
 */
@Composable
private fun rememberArrival(key: Any?, motion: Boolean, millis: Int): FloatState {
    val progress = remember { mutableFloatStateOf(0f) }
    val last = remember { arrayOf(key) }
    var runs by remember { mutableIntStateOf(0) }
    SideEffect {
        if (last[0] != key) {
            last[0] = key
            if (motion) {
                progress.floatValue = 1f
                runs++
            }
        }
    }
    LaunchedEffect(runs) {
        if (runs == 0) return@LaunchedEffect
        animate(1f, 0f, animationSpec = tween(millis, easing = ThorMotion.EaseOut)) { value, _ -> progress.floatValue = value }
    }
    return progress
}
