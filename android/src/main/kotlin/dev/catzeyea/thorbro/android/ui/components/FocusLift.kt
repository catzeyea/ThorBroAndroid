package dev.catzeyea.thorbro.android.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import dev.catzeyea.thorbro.android.ui.navigation.ControllerKeys
import dev.catzeyea.thorbro.android.ui.theme.ThorColors
import dev.catzeyea.thorbro.android.ui.theme.ThorMotion
import dev.catzeyea.thorbro.android.ui.theme.du
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.max

/**
 * The focus lift, press, glow and edge nudge of one element (see ThorMotion.kt). All values are only
 * read in the graphics layer or while drawing, so animating them redraws without recomposing or
 * measuring anything.
 */
@Stable
internal class FocusLift(private val scope: CoroutineScope, private val tracker: FocusTracker?) {
    /** 0 = rest, 1 = lifted. */
    val lift = Animatable(0f)

    /** 0 = rest, 1 = pressed (springs a little below 0 on release). */
    val press = Animatable(0f)

    /** 0 = no glow, 1 = full glow. */
    val glow = Animatable(0f)

    /** Edge nudge offset in pixels. */
    val nudgeX = Animatable(0f)
    val nudgeY = Animatable(0f)

    /** Set by [focusLift]: this element glows while focused. */
    var glows = false

    var focused = false
        private set
    private var down = false
    private var pressIn: Job? = null
    private var breathing: Job? = null

    fun focus(focused: Boolean) {
        this.focused = focused
        if (focused) tracker?.current = this else if (tracker?.current === this) tracker.current = null
        if (!focused) release()
        scope.launch {
            lift.animateTo(
                if (focused) 1f else 0f,
                tween(if (focused) ThorMotion.LIFT_IN_MILLIS else ThorMotion.LIFT_OUT_MILLIS, easing = ThorMotion.EaseOut),
            )
        }
        if (!glows) return
        breathing?.cancel()
        breathing = scope.launch {
            if (focused) {
                glow.animateTo(1f, tween(ThorMotion.GLOW_IN_MILLIS, easing = ThorMotion.EaseOut))
                // Breathes until focus leaves (the job is cancelled then).
                glow.animateTo(ThorMotion.GLOW_LOW, infiniteRepeatable(tween(ThorMotion.GLOW_BREATH_MILLIS), RepeatMode.Reverse))
            } else {
                glow.animateTo(0f, tween(ThorMotion.LIFT_OUT_MILLIS))
            }
        }
    }

    fun pressDown() {
        if (down) return
        down = true
        pressIn = scope.launch { press.animateTo(1f, tween(ThorMotion.PRESS_IN_MILLIS, easing = ThorMotion.EaseOut)) }
    }

    fun release() {
        if (!down) return
        down = false
        val sinking = pressIn
        scope.launch {
            // A quick tap still shows the whole press before it springs back. Input is not held up:
            // the action already ran (or runs) on its own.
            sinking?.join()
            press.animateTo(0f, spring(ThorMotion.PRESS_RELEASE_DAMPING, ThorMotion.PRESS_RELEASE_STIFFNESS))
        }
    }

    /** Moves [distancePx] towards ([dx], [dy]) and springs back: the D-pad hit the end. */
    fun nudge(dx: Int, dy: Int, distancePx: Float) {
        if (dx != 0) scope.launch { nudgeX.snapTo(0f); nudgeX.animateTo(0f, nudgeSpec(dx * distancePx)) }
        if (dy != 0) scope.launch { nudgeY.snapTo(0f); nudgeY.animateTo(0f, nudgeSpec(dy * distancePx)) }
    }

    /** Out to [peak] in the first third, back to 0 in the rest. */
    private fun nudgeSpec(peak: Float) = keyframes<Float> {
        durationMillis = ThorMotion.NUDGE_MILLIS
        peak at ThorMotion.NUDGE_MILLIS / 3 using ThorMotion.EaseOut
    }
}

/**
 * Knows which element is focused, so a D-pad press that did not move focus can nudge it
 * ([onDirection]). One per window, provided by the app root ([LocalFocusTracker]).
 */
class FocusTracker(private val scope: CoroutineScope) {
    internal var current: FocusLift? = null

    /**
     * A D-pad key went down ([dx], [dy] = -1, 0 or 1). If the same element still has focus a few
     * frames later (lazy lists may need some to move focus), it was the end: nudge it.
     */
    fun onDirection(dx: Int, dy: Int, distancePx: Float) {
        val before = current ?: return
        scope.launch {
            repeat(ThorMotion.NUDGE_WAIT_FRAMES) { withFrameNanos { } }
            if (current === before && before.focused) before.nudge(dx, dy, distancePx)
        }
    }
}

/** The window's [FocusTracker], or null (no edge nudge, e.g. in the file picker). */
val LocalFocusTracker = staticCompositionLocalOf<FocusTracker?> { null }

/**
 * Root modifier of a window: reports D-pad presses to [tracker] for the edge nudge. It only
 * watches keys, it never consumes them.
 */
@Composable
fun Modifier.edgeNudge(tracker: FocusTracker): Modifier {
    val distancePx = with(LocalDensity.current) { ThorMotion.NUDGE_DU.du.toPx() }
    return onPreviewKeyEvent { event ->
        if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0) {
            when (event.key) {
                Key.DirectionUp -> tracker.onDirection(0, -1, distancePx)
                Key.DirectionDown -> tracker.onDirection(0, 1, distancePx)
                Key.DirectionLeft -> tracker.onDirection(-1, 0, distancePx)
                Key.DirectionRight -> tracker.onDirection(1, 0, distancePx)
                else -> Unit
            }
        }
        false
    }
}

@Composable
internal fun rememberFocusLift(): FocusLift {
    val scope = rememberCoroutineScope()
    val tracker = LocalFocusTracker.current
    return remember(scope, tracker) { FocusLift(scope, tracker) }
}

/**
 * Scales the element (and everything drawn after this modifier: its shadow, fill, border, focus ring
 * and content) by the lift and press of [state], and moves it by the edge nudge. With [press], a
 * confirm key (A, D-pad center, Enter) or a finger on the element presses it; both are only
 * observed, never consumed, so controllerClickable and scrolling work as before. With [glow], a warm
 * orange glow of [shape] breathes around the element while it is focused.
 */
@Composable
internal fun Modifier.focusLift(state: FocusLift, press: Boolean, glow: Boolean, shape: Shape): Modifier {
    state.glows = glow
    val density = LocalDensity.current
    val growPx = with(density) { ThorMotion.LIFT_GROW_DU.du.toPx() }
    val shrinkPx = with(density) { ThorMotion.PRESS_SHRINK_DU.du.toPx() }
    val reachPx = with(density) { ThorMotion.GLOW_REACH_DU.du.toPx() }
    val scaled = graphicsLayer {
        val longer = max(size.width, size.height)
        val s = ThorMotion.scale(
            lift = state.lift.value,
            press = state.press.value,
            fullLift = ThorMotion.liftScale(longer, growPx),
            fullPress = ThorMotion.pressScale(longer, shrinkPx),
        )
        scaleX = s
        scaleY = s
        translationX = state.nudgeX.value
        translationY = state.nudgeY.value
    }
    val glowing = if (!glow) {
        Modifier
    } else {
        Modifier.drawBehind {
            val g = state.glow.value
            if (g <= 0f) return@drawBehind
            // Layers of the shape, each a bit larger and faint: together they fade out with distance.
            val color = ThorColors.Orange.copy(alpha = ThorMotion.GLOW_MAX_ALPHA * g / GLOW_LAYERS)
            for (i in 1..GLOW_LAYERS) {
                val inset = reachPx * i / GLOW_LAYERS
                val outline = shape.createOutline(Size(size.width + 2 * inset, size.height + 2 * inset), layoutDirection, this)
                translate(-inset, -inset) { drawOutline(outline, color) }
            }
        }
    }
    val pressing = if (!press) {
        Modifier
    } else {
        Modifier
            .onPreviewKeyEvent { event ->
                val native = event.nativeKeyEvent
                if (ControllerKeys.isConfirm(native.keyCode)) {
                    when (event.type) {
                        KeyEventType.KeyDown -> if (native.repeatCount == 0) state.pressDown()
                        KeyEventType.KeyUp -> state.release()
                    }
                }
                false
            }
            .pointerInput(state) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    state.pressDown()
                    // Up, or cancelled (the finger moved away, or a list started scrolling).
                    waitForUpOrCancellation()
                    state.release()
                }
            }
    }
    return this.then(scaled).then(glowing).then(pressing)
}

private const val GLOW_LAYERS = 6
