package dev.catzeyea.thorbro.android.ui.navigation

import dev.catzeyea.thorbro.android.ui.theme.ThorMotion
import org.junit.Assert.assertEquals
import org.junit.Test

/** The pace of a held D-pad. */
class DpadRepeatTest {

    @Test
    fun normalPaceDuringTheFirstSecond() {
        assertEquals(ThorMotion.HOLD_INTERVAL_MILLIS, DpadRepeat.intervalAfter(300))
        assertEquals(ThorMotion.HOLD_INTERVAL_MILLIS, DpadRepeat.intervalAfter(999))
    }

    @Test
    fun fasterAfterASecond() {
        assertEquals(ThorMotion.HOLD_FAST_INTERVAL_MILLIS, DpadRepeat.intervalAfter(1000))
        assertEquals(ThorMotion.HOLD_FAST_INTERVAL_MILLIS, DpadRepeat.intervalAfter(5000))
    }
}
