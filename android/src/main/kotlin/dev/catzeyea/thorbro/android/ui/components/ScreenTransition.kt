package dev.catzeyea.thorbro.android.ui.components

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import dev.catzeyea.thorbro.android.ui.theme.ThorMotion
import dev.catzeyea.thorbro.android.ui.theme.du

/** Where a new screen comes from. */
enum class EnterFrom {
    /** The tab to the left (L1): the content slides in from the left. */
    Left,

    /** The tab to the right (R1): the content slides in from the right. */
    Right,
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
            translationX = when (transition.from) {
                EnterFrom.Left -> -p * slidePx
                EnterFrom.Right -> p * slidePx
            }
        }
    }
}
