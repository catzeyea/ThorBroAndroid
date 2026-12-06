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

    /** Tabs (L1/R1): the orange plate slides to the new tab and settles with a small overshoot. */
    const val TAB_PLATE_MILLIS = 220
    val PlateEasing: Easing = CubicBezierEasing(0.3f, 1.35f, 0.5f, 1f)

    /** A new screen arrives in this long (tab switch, and in later steps a level deeper or back). */
    const val SCREEN_ENTER_MILLIS = 200

    /** How far a new tab's content slides in from the side of the switch, in design units. */
    const val TAB_SLIDE_DU = 48

    /** A level deeper (A on a console, a folder, a sub-screen): the new level grows from this scale. */
    const val ZOOM_DEEPER_START = 0.96f

    /** A level back (B): the level shrinks into place from this scale, as if stepping back out. */
    const val ZOOM_BACK_START = 1.04f

    /** Overlays (Y menu): pop open from their corner. */
    const val OVERLAY_OPEN_MILLIS = 160
    const val OVERLAY_START_SCALE = 0.9f

    /** How far an overlay drops in from above while it opens, in design units. */
    const val OVERLAY_DROP_DU = 8

    /** The screen behind an open overlay is dimmed this much. */
    const val OVERLAY_SCRIM_ALPHA = 0.35f

    /** Entrance: cards and rows of a new screen arrive one after another, this far apart. */
    const val ENTRANCE_STAGGER_MILLIS = 30

    /** Each card or row takes this long to arrive. */
    const val ENTRANCE_ITEM_MILLIS = 180

    /** Only the first few are staggered; the rest arrive with the last of them. */
    const val ENTRANCE_MAX_ITEMS = 8

    /** How far a card or row rises while it arrives, in design units. */
    const val ENTRANCE_RISE_DU = 12

    /** Glow: big cards and main buttons get a warm orange glow while focused, breathing slowly. */
    const val GLOW_IN_MILLIS = 200
    const val GLOW_BREATH_MILLIS = 1800

    /** The glow breathes between this strength and full. */
    const val GLOW_LOW = 0.55f

    /** How far the glow reaches beyond the element's edge, in design units, and how strong it is at the edge. */
    const val GLOW_REACH_DU = 14
    const val GLOW_MAX_ALPHA = 0.28f

    /** Edge nudge: D-pad against the end of a list or grid moves the element this far and back. */
    const val NUDGE_DU = 6
    const val NUDGE_MILLIS = 160

    /** Frames to wait before deciding that a D-pad press did not move focus (lazy lists may need a few). */
    const val NUDGE_WAIT_FRAMES = 4

    /** Hint bar: new hints fade up from [HINTS_START_ALPHA]; a notice rises this far. */
    const val HINTS_MILLIS = 120
    const val HINTS_START_ALPHA = 0.3f
    const val NOTICE_MILLIS = 160
    const val NOTICE_RISE_DU = 8

    /** D-pad held: first repeat after this pause, then this often, and faster after a second. */
    const val HOLD_FIRST_DELAY_MILLIS = 300L
    const val HOLD_INTERVAL_MILLIS = 90L
    const val HOLD_FAST_AFTER_MILLIS = 1000L
    const val HOLD_FAST_INTERVAL_MILLIS = 50L

    /** Start tab: ThorBro breathes, growing to this scale and back in [BREATH_MILLIS]. */
    const val BREATH_SCALE = 1.03f
    const val BREATH_MILLIS = 3000

    /**
     * A new screen starts at this opacity, not at 0: its focus ring must be visible in the very first
     * frame (the rule above), so the screen is there at once and only settles into place.
     */
    const val SCREEN_START_ALPHA = 0.35f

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
