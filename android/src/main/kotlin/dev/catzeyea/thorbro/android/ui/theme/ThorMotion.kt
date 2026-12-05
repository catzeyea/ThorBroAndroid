package dev.catzeyea.thorbro.android.ui.theme

import android.animation.ValueAnimator
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.Spring
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * The ThorBro motion (console menu feel). Every duration, curve and size of an animation lives here,
 * like the colors in ThorBroTheme.kt, so the feel can be tuned in one place.
 * Reference: the concept page "ThorBro Konsolen-Bewegung" (Android only; the PC app stays snappy).
 *
 * Rules every animation follows:
 * - The focus ring itself never animates: it appears in the same frame as the focus change.
 * - Motion only happens in the graphics layer (scale, translation, alpha), never in layout,
 *   so no neighbour moves and nothing is measured again.
 * - Nothing waits for an animation: input always acts at once, a new animation replaces a running one.
 * - [LocalMotion] false (Setup → Animations off, or Android's "Remove animations") turns all of it off.
 */
object ThorMotion {
    /** Fast start, soft landing. Used for everything that arrives. */
    val EaseOut: Easing = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)

    /** Focus lift: the focused element grows a little, as if lifted off the page. */
    const val LIFT_IN_MILLIS = 120
    const val LIFT_OUT_MILLIS = 100

    /** How much the focused element grows along its longer side, in design units. */
    const val LIFT_GROW_DU = 10

    /** Upper limit of the lift, so small elements (tabs, chips) don't balloon. */
    const val LIFT_MAX_SCALE = 1.05f

    /** Press (A held, or a finger on the element): the element sinks into the page. */
    const val PRESS_IN_MILLIS = 70

    /** How much a pressed element shrinks along its longer side, in design units. */
    const val PRESS_SHRINK_DU = 8

    /** Lower limit of the press, so small elements don't shrink too much. */
    const val PRESS_MIN_SCALE = 0.96f

    /** The press springs back with a small overshoot. */
    const val PRESS_RELEASE_DAMPING = 0.55f
    const val PRESS_RELEASE_STIFFNESS = Spring.StiffnessMediumLow

    /**
     * Scale of a fully lifted element whose longer side is [sizePx] pixels: it grows by [growPx]
     * pixels along that side, at most to [LIFT_MAX_SCALE]. So a wide list row grows as many pixels
     * as a small card, not proportionally more. Pure function, unit-testable.
     */
    fun liftScale(sizePx: Float, growPx: Float): Float =
        if (sizePx <= 0f) 1f else (1f + growPx / sizePx).coerceIn(1f, LIFT_MAX_SCALE)

    /** Scale of a fully pressed element whose longer side is [sizePx] pixels (see [liftScale]). */
    fun pressScale(sizePx: Float, shrinkPx: Float): Float =
        if (sizePx <= 0f) 1f else (1f - shrinkPx / sizePx).coerceIn(PRESS_MIN_SCALE, 1f)

    /**
     * Combined scale for a [lift] and a [press] progress (0 = rest, 1 = full; the press may overshoot
     * below 0 while it springs back).
     */
    fun scale(lift: Float, press: Float, fullLift: Float, fullPress: Float): Float =
        (1f + (fullLift - 1f) * lift) * (1f + (fullPress - 1f) * press)

    /** False when Android's developer option "Animator duration scale" is off ("Remove animations"). */
    fun systemAnimationsOn(): Boolean = ValueAnimator.areAnimatorsEnabled()
}

/** True = animations on (Setup → Animations and Android's own setting). Provided by [ThorBroTheme]. */
val LocalMotion = staticCompositionLocalOf { true }
