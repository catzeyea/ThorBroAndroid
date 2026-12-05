package dev.catzeyea.thorbro.android.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import dev.catzeyea.thorbro.android.ui.navigation.ControllerKeys
import dev.catzeyea.thorbro.android.ui.theme.ThorMotion
import dev.catzeyea.thorbro.android.ui.theme.du
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.max

/**
 * The focus lift and the press of one element (see ThorMotion.kt): two progress values from 0 (rest)
 * to 1 (fully lifted / fully pressed). Both are only read in the graphics layer, so animating them
 * redraws the layer without recomposing or measuring anything.
 */
@Stable
internal class FocusLift(private val scope: CoroutineScope) {
    val lift = Animatable(0f)
    val press = Animatable(0f)
    private var down = false
    private var pressIn: Job? = null

    fun focus(focused: Boolean) {
        if (!focused) release()
        scope.launch {
            lift.animateTo(
                if (focused) 1f else 0f,
                tween(if (focused) ThorMotion.LIFT_IN_MILLIS else ThorMotion.LIFT_OUT_MILLIS, easing = ThorMotion.EaseOut),
            )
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
}

@Composable
internal fun rememberFocusLift(): FocusLift {
    val scope = rememberCoroutineScope()
    return remember(scope) { FocusLift(scope) }
}

/**
 * Scales the element (and everything drawn after this modifier: its shadow, fill, border, focus ring
 * and content) by the lift and press of [state]. With [press], a confirm key (A, D-pad center, Enter)
 * or a finger on the element presses it; both are only observed, never consumed, so
 * controllerClickable and scrolling work as before.
 */
@Composable
internal fun Modifier.focusLift(state: FocusLift, press: Boolean): Modifier {
    val density = LocalDensity.current
    val growPx = with(density) { ThorMotion.LIFT_GROW_DU.du.toPx() }
    val shrinkPx = with(density) { ThorMotion.PRESS_SHRINK_DU.du.toPx() }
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
    }
    if (!press) return this.then(scaled)
    return this
        .then(scaled)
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
