package dev.catzeyea.thorbro.android.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The focus lift and press sizes: same pixels for every element, capped for small ones. */
class ThorMotionTest {

    @Test
    fun liftGrowsByTheSamePixelsOnWideElements() {
        // A 1000 px list row and a 400 px card both grow by 10 px along their longer side.
        assertEquals(1.01f, ThorMotion.liftScale(1000f, 10f), 1e-6f)
        assertEquals(1.025f, ThorMotion.liftScale(400f, 10f), 1e-6f)
    }

    @Test
    fun liftIsCappedForSmallElements() {
        assertEquals(ThorMotion.LIFT_MAX_SCALE, ThorMotion.liftScale(80f, 10f), 1e-6f)
    }

    @Test
    fun liftAndPressAreNeutralForEmptySizes() {
        assertEquals(1f, ThorMotion.liftScale(0f, 10f), 0f)
        assertEquals(1f, ThorMotion.pressScale(0f, 8f), 0f)
    }

    @Test
    fun pressShrinksBySamePixelsAndIsCapped() {
        assertEquals(0.99f, ThorMotion.pressScale(800f, 8f), 1e-6f)
        assertEquals(ThorMotion.PRESS_MIN_SCALE, ThorMotion.pressScale(100f, 8f), 1e-6f)
    }

    @Test
    fun scaleCombinesLiftAndPress() {
        assertEquals(1f, ThorMotion.scale(lift = 0f, press = 0f, fullLift = 1.05f, fullPress = 0.96f), 1e-6f)
        assertEquals(1.05f, ThorMotion.scale(lift = 1f, press = 0f, fullLift = 1.05f, fullPress = 0.96f), 1e-6f)
        assertEquals(1.05f * 0.96f, ThorMotion.scale(lift = 1f, press = 1f, fullLift = 1.05f, fullPress = 0.96f), 1e-6f)
        // While the press springs back it overshoots a little above the lifted size.
        assertTrue(ThorMotion.scale(lift = 1f, press = -0.2f, fullLift = 1.05f, fullPress = 0.96f) > 1.05f)
    }
}
