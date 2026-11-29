package dev.catzeyea.thorbro.android.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FocusHoldTest {

    /** What the controller does with row focus events: only accepted ones move the focus index. */
    private class Rows(var focusIndex: Int = 0) {
        val hold = FocusHold()
        fun shown(target: Int) {
            focusIndex = target
            hold.hold(target)
        }
        fun focused(index: Int) {
            if (hold.accept(index)) focusIndex = index
        }
    }

    @Test
    fun `B up - the old row number does not overwrite the folder we came from`() {
        // In the sub folder row 7 had focus; in the parent the folder we came from is row 2.
        val rows = Rows(focusIndex = 7)
        rows.shown(2)
        rows.focused(7) // the swap hands focus to the row at the old index
        assertEquals(2, rows.focusIndex)
        rows.focused(2) // the list focuses the target row
        assertEquals(2, rows.focusIndex)
        assertNull(rows.hold.target)
    }

    @Test
    fun `after the target was reached every focus event counts again`() {
        val rows = Rows()
        rows.shown(2)
        rows.focused(2)
        rows.focused(3)
        assertEquals(3, rows.focusIndex)
    }

    @Test
    fun `release ends the hold even if the target was never focused (a panel kept the focus)`() {
        val rows = Rows()
        rows.shown(4)
        rows.hold.release()
        rows.focused(1)
        assertEquals(1, rows.focusIndex)
    }

    @Test
    fun `without a hold every index is accepted`() {
        val hold = FocusHold()
        assertTrue(hold.accept(0))
        assertTrue(hold.accept(5))
        hold.hold(3)
        assertFalse(hold.accept(5))
        assertTrue(hold.accept(3))
    }
}
