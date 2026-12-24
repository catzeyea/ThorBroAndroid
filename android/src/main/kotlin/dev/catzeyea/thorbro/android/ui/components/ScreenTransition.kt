package dev.catzeyea.thorbro.android.ui.components

import androidx.compose.animation.core.Animatable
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
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameMillis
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
 * new screen's. The new screen is drawn in its first frame and settles into place in the graphics
 * layer. Cards and rows marked with [entrance] arrive one after another (not on Back).
 *
 * Everything is driven by one clock ([elapsed]) that is only read while drawing, so a transition
 * never recomposes or measures the screen.
 */
@Stable
class ScreenTransition(
    /** The transition of the screen around this one (a level inside a tab): its cards stagger too. */
    internal val parent: ScreenTransition? = null,
) {
    internal var from by mutableStateOf(EnterFrom.Right)
        private set

    /** Milliseconds since the transition started; [IDLE] when none is running. */
    internal val elapsed = mutableFloatStateOf(IDLE)

    /** Bumped by [start], restarts the clock. */
    internal var runs by mutableIntStateOf(0)
        private set

    /** The screen itself, 1 = start of the transition, 0 = at rest. */
    internal fun progress(): Float {
        val e = elapsed.floatValue
        if (e >= ThorMotion.SCREEN_ENTER_MILLIS) return 0f
        return 1f - ThorMotion.EaseOut.transform(e / ThorMotion.SCREEN_ENTER_MILLIS)
    }

    /** Cards and rows arrive one by one on every transition but Back. */
    internal val staggers: Boolean get() = from != EnterFrom.Back && !chained

    /** True when this transition interrupted a running one (fast L1/R1 presses): no stagger, a head start. */
    internal var chained by mutableStateOf(false)
        private set

    /** Where the clock starts: 0, or part-way in when [chained], so the screen does not jump back to full offset. */
    internal var headStart = 0f
        private set

    /**
     * Starts a transition. Call it from a SideEffect of the composition that shows the new screen:
     * the start state is then set before that frame is drawn. With [motion] off nothing moves.
     */
    fun start(from: EnterFrom, motion: Boolean) {
        if (!motion) {
            elapsed.floatValue = IDLE
            return
        }
        // A press while the last transition still runs: don't snap back to the far start (offset, 35 %
        // alpha, restarted stagger) every time; begin part-way in and just slide, so fast switching stays calm.
        val running = elapsed.floatValue != IDLE
        chained = running
        headStart = if (running) ThorMotion.SCREEN_ENTER_MILLIS * CHAIN_HEAD_START else 0f
        this.from = from
        elapsed.floatValue = headStart
        runs++
    }

    internal companion object {
        const val IDLE = Float.MAX_VALUE

        /** Share of the enter time that a transition interrupting another one skips. */
        const val CHAIN_HEAD_START = 0.55f

        /** The clock runs until the last staggered element has arrived. */
        val TOTAL_MILLIS = maxOf(
            ThorMotion.SCREEN_ENTER_MILLIS,
            (ThorMotion.ENTRANCE_MAX_ITEMS - 1) * ThorMotion.ENTRANCE_STAGGER_MILLIS + ThorMotion.ENTRANCE_ITEM_MILLIS,
        )
    }
}

/** The transition of the screen (or level) around, for [entrance]. */
val LocalScreenTransition = staticCompositionLocalOf<ScreenTransition?> { null }

/** Moves the content into place for [transition] (see [ScreenTransition]). */
@Composable
fun Modifier.screenTransition(transition: ScreenTransition): Modifier {
    val slidePx = with(LocalDensity.current) { ThorMotion.TAB_SLIDE_DU.du.toPx() }
    val runs = transition.runs
    LaunchedEffect(runs) {
        if (runs == 0) return@LaunchedEffect
        val start = withFrameMillis { it }
        while (true) {
            val now = withFrameMillis { it }
            val e = (now - start).toFloat() + transition.headStart
            if (e >= ScreenTransition.TOTAL_MILLIS) break
            transition.elapsed.floatValue = e
        }
        transition.elapsed.floatValue = ScreenTransition.IDLE
    }
    return graphicsLayer {
        val p = transition.progress()
        if (p > 0f) {
            // With staggered cards the cards fade in themselves; the screen only moves.
            if (!transition.staggers) alpha = 1f - p * (1f - ThorMotion.SCREEN_START_ALPHA)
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

/**
 * Lets a card or row arrive with the screen around it ([LocalScreenTransition]): the [index]-th
 * element starts [ThorMotion.ENTRANCE_STAGGER_MILLIS] after the one before, rises
 * [ThorMotion.ENTRANCE_RISE_DU] and fades up from [ThorMotion.SCREEN_START_ALPHA] (so a focus ring
 * is visible at once). Elements from the [ThorMotion.ENTRANCE_MAX_ITEMS]th on arrive with the last
 * one. Outside a transition (e.g. rows that appear while scrolling) nothing moves.
 */
@Composable
fun Modifier.entrance(index: Int): Modifier = entrance { index }

/**
 * [entrance] for rows of a scrolled list: [index] is read while drawing, so it can count from the
 * first visible row (e.g. `index - listState.firstVisibleItemIndex`) without recomposing on scroll.
 */
@Composable
fun Modifier.entrance(index: () -> Int): Modifier {
    val own = LocalScreenTransition.current ?: return this
    val risePx = with(LocalDensity.current) { ThorMotion.ENTRANCE_RISE_DU.du.toPx() }
    return graphicsLayer {
        // A level's own transition, or else the tab switch around it.
        val transition = if (own.elapsed.floatValue != ScreenTransition.IDLE) own else own.parent ?: own
        val e = transition.elapsed.floatValue
        if (e == ScreenTransition.IDLE || !transition.staggers) return@graphicsLayer
        val slot = index().coerceIn(0, ThorMotion.ENTRANCE_MAX_ITEMS - 1)
        val t = ((e - slot * ThorMotion.ENTRANCE_STAGGER_MILLIS) / ThorMotion.ENTRANCE_ITEM_MILLIS).coerceIn(0f, 1f)
        if (t >= 1f) return@graphicsLayer
        val eased = ThorMotion.EaseOut.transform(t)
        alpha = ThorMotion.SCREEN_START_ALPHA + (1f - ThorMotion.SCREEN_START_ALPHA) * eased
        translationY = (1f - eased) * risePx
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
    val parent = LocalScreenTransition.current
    val transition = remember { ScreenTransition(parent) }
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
