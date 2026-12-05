package dev.catzeyea.thorbro.android.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import dev.catzeyea.thorbro.android.ui.theme.LocalMotion
import dev.catzeyea.thorbro.android.ui.theme.ThorMotion
import dev.catzeyea.thorbro.android.ui.theme.du

/** Where a new screen comes from. */
enum class EnterFrom {
    /** The tab to the left (L1): the content slides in from the left. */
    Left,

    /** The tab to the right (R1): the content slides in from the right. */
    Right,

    /** A level deeper (A): the new level grows into place. */
    Deeper,

    /** A level back (B): the level shrinks into place. */
    Back,
}

/**
 * The arrival of a new screen. Only the incoming screen moves: the old one is gone at once (it is
 * not composed any longer), so its focus targets, key handlers and effects never overlap with the
 * new screen's. The new screen is drawn in its first frame, slightly transparent and offset, and
 * settles into place in the graphics layer.
 */
@Stable
class ScreenTransition {
    internal var from by mutableStateOf(EnterFrom.Right)
        private set

    /** 1 = start of the transition, 0 = at rest. Only read in the graphics layer. */
    internal val progress = mutableFloatStateOf(0f)

    /** Bumped by [start], restarts the animation. */
    internal var runs by mutableIntStateOf(0)
        private set

    /**
     * Starts a transition. Call it from a SideEffect of the composition that shows the new screen:
     * the start state is then set before that frame is drawn. With [motion] off nothing moves.
     */
    fun start(from: EnterFrom, motion: Boolean) {
        if (!motion) {
            progress.floatValue = 0f
            return
        }
        this.from = from
        progress.floatValue = 1f
        runs++
    }
}

/** Moves the content into place for [transition] (see [ScreenTransition]). */
@Composable
fun Modifier.screenTransition(transition: ScreenTransition): Modifier {
    val slidePx = with(LocalDensity.current) { ThorMotion.TAB_SLIDE_DU.du.toPx() }
    val runs = transition.runs
    LaunchedEffect(runs) {
        if (runs == 0) return@LaunchedEffect
        animate(
            initialValue = transition.progress.floatValue,
            targetValue = 0f,
            animationSpec = tween(ThorMotion.SCREEN_ENTER_MILLIS, easing = ThorMotion.EaseOut),
        ) { value, _ -> transition.progress.floatValue = value }
    }
    return graphicsLayer {
        val p = transition.progress.floatValue
        if (p > 0f) {
            alpha = 1f - p * (1f - ThorMotion.SCREEN_START_ALPHA)
            when (transition.from) {
                EnterFrom.Left -> translationX = -p * slidePx
                EnterFrom.Right -> translationX = p * slidePx
                EnterFrom.Deeper, EnterFrom.Back -> {
                    val start = if (transition.from == EnterFrom.Deeper) ThorMotion.ZOOM_DEEPER_START else ThorMotion.ZOOM_BACK_START
                    val scale = 1f + (start - 1f) * p
                    scaleX = scale
                    scaleY = scale
                }
            }
        }
    }
}

/** The last key a [rememberScreenTransition] saw. */
private class LastKey<T>(var value: T)

/**
 * A [ScreenTransition] that starts by itself when [key] changes (the tab, the open console, the
 * folder ...): [from] tells where the new screen comes from, or null for no transition. The check
 * runs in a SideEffect, so the start state is drawn in the new screen's first frame.
 */
@Composable
fun <T> rememberScreenTransition(key: T, motion: Boolean, from: (old: T, new: T) -> EnterFrom?): ScreenTransition {
    val transition = remember { ScreenTransition() }
    val last = remember { LastKey(key) }
    SideEffect {
        val old = last.value
        if (old != key) {
            last.value = key
            from(old, key)?.let { transition.start(it, motion) }
        }
    }
    return transition
}

/**
 * Pops an overlay (the Y menu) open from its [origin] corner: it grows from 90 %, drops in a few du
 * and fades up from 35 %, so its focus ring shows in the first frame. Closing is instant.
 */
@Composable
fun Modifier.overlayPop(origin: TransformOrigin): Modifier {
    val motion = LocalMotion.current
    // 1 = just opened, 0 = at rest.
    val progress = remember { Animatable(if (motion) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (motion) progress.animateTo(0f, tween(ThorMotion.OVERLAY_OPEN_MILLIS, easing = ThorMotion.EaseOut))
    }
    val dropPx = with(LocalDensity.current) { ThorMotion.OVERLAY_DROP_DU.du.toPx() }
    return graphicsLayer {
        val p = progress.value
        if (p > 0f) {
            transformOrigin = origin
            val scale = 1f - (1f - ThorMotion.OVERLAY_START_SCALE) * p
            scaleX = scale
            scaleY = scale
            translationY = -dropPx * p
            alpha = 1f - p * (1f - ThorMotion.SCREEN_START_ALPHA)
        }
    }
}
