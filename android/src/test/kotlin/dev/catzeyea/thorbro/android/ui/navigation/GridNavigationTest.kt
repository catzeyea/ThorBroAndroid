package dev.catzeyea.thorbro.android.ui.navigation

import dev.catzeyea.thorbro.android.ui.navigation.GridNavigation.Direction
import dev.catzeyea.thorbro.android.ui.navigation.GridNavigation.Step
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GridNavigationTest {

    private fun step(focused: Int, direction: Direction, count: Int = 40, columns: Int = 6) =
        GridNavigation.step(focused, count, columns, direction)

    @Test
    fun `moves by one cell left and right, by one row up and down`() {
        assertEquals(Step.To(8), step(7, Direction.Right))
        assertEquals(Step.To(6), step(7, Direction.Left))
        assertEquals(Step.To(13), step(7, Direction.Down))
        assertEquals(Step.To(1), step(7, Direction.Up))
    }

    @Test
    fun `only up from the first row leaves the grid`() {
        for (i in 0 until 6) assertEquals(Step.LeaveUp, step(i, Direction.Up))
        assertEquals(Step.To(0), step(6, Direction.Up))
    }

    @Test
    fun `left from the first column goes to the left bar, like the list`() {
        for (i in listOf(0, 6, 12, 36)) assertEquals(Step.LeaveLeft, step(i, Direction.Left))
        assertEquals(Step.To(6), step(7, Direction.Left))
    }

    @Test
    fun `right from the last column goes to the options bar, no wrap to the next row`() {
        for (i in listOf(5, 11, 35)) assertEquals(Step.LeaveRight, step(i, Direction.Right))
        assertEquals(Step.To(11), step(10, Direction.Right))
        // Last cell of a shorter last row: nothing to the right, so the bar as well.
        assertEquals(Step.LeaveRight, step(39, Direction.Right))
        // Fewer entries than columns: the bar is still reachable.
        assertEquals(Step.To(1), step(0, Direction.Right, count = 3))
        assertEquals(Step.LeaveRight, step(2, Direction.Right, count = 3))
    }

    @Test
    fun `down into a shorter last row goes to its last cell, down on the last row stays`() {
        // 40 cells, 6 columns: last row is 36..39.
        assertEquals(Step.To(39), step(34, Direction.Down))
        assertEquals(Step.To(36), step(30, Direction.Down))
        assertEquals(Step.Stay, step(37, Direction.Down))
    }

    @Test
    fun `empty grid and out of range index`() {
        assertEquals(Step.LeaveUp, GridNavigation.step(0, 0, 6, Direction.Up))
        assertEquals(Step.Stay, GridNavigation.step(0, 0, 6, Direction.Down))
        assertEquals(Step.Stay, step(99, Direction.Down))
    }

    @Test
    fun `25 fast downs and 25 fast ups from the first cell never leave the grid`() {
        var focused = 2
        repeat(25) { (step(focused, Direction.Down) as? Step.To)?.let { focused = it.index } }
        assertEquals(38, focused)
        repeat(25) {
            when (val s = step(focused, Direction.Up)) {
                is Step.To -> focused = s.index
                else -> Unit // LeaveUp is only allowed from the first row; we stop there
            }
        }
        assertEquals(2, focused)
    }

    @Test
    fun `25 fast lefts leave from the first column, 25 fast rights leave from the last column`() {
        var focused = 15 // row 2, column 3
        var left = false
        repeat(25) {
            when (val s = step(focused, Direction.Left)) {
                is Step.To -> focused = s.index
                Step.LeaveLeft -> left = true
                else -> Unit
            }
            if (left) return@repeat
        }
        assertEquals(12, focused)
        assertEquals(true, left)
        var right = false
        repeat(25) {
            when (val s = step(focused, Direction.Right)) {
                is Step.To -> focused = s.index
                Step.LeaveRight -> right = true
                else -> Unit
            }
            if (right) return@repeat
        }
        assertEquals(17, focused)
        assertEquals(true, right)
    }

    @Test
    fun `back from the left bar to the last cell if it is visible`() {
        // Cells 12..23 fully visible (rows 2..3).
        assertEquals(15, GridNavigation.reentry(last = 15, count = 40, columns = 6, firstFull = 12, lastFull = 23))
    }

    @Test
    fun `back from the left bar to the closest visible cell if the last one scrolled away`() {
        // Last cell above the visible rows: first visible row, same column.
        assertEquals(15, GridNavigation.reentry(last = 3, count = 40, columns = 6, firstFull = 12, lastFull = 23))
        // Below: last visible row, same column.
        assertEquals(22, GridNavigation.reentry(last = 34, count = 40, columns = 6, firstFull = 12, lastFull = 23))
        // Scrolled to the end (cells 30..39 visible, last row 36..39 is shorter): column 5 of row 5.
        assertEquals(35, GridNavigation.reentry(last = 5, count = 40, columns = 6, firstFull = 30, lastFull = 39))
    }

    @Test
    fun `back from the left bar in a list and edge cases`() {
        // List (1 column), rows 10..17 visible.
        assertEquals(12, GridNavigation.reentry(last = 12, count = 40, columns = 1, firstFull = 10, lastFull = 17))
        assertEquals(10, GridNavigation.reentry(last = 2, count = 40, columns = 1, firstFull = 10, lastFull = 17))
        assertEquals(17, GridNavigation.reentry(last = 30, count = 40, columns = 1, firstFull = 10, lastFull = 17))
        // Not laid out yet: the last cell. Empty: -1.
        assertEquals(7, GridNavigation.reentry(last = 7, count = 40, columns = 6, firstFull = -1, lastFull = -1))
        assertEquals(-1, GridNavigation.reentry(last = 0, count = 0, columns = 6, firstFull = -1, lastFull = -1))
    }

    @Test
    fun `scroll whole rows, only when the target row is not fully visible`() {
        // Rows 2..3 fully visible (cells 12..23).
        assertNull(GridNavigation.scrollFor(target = 15, firstFull = 12, lastFull = 23, columns = 6))
        // Up into row 1: row 1 becomes the top row.
        assertEquals(6, GridNavigation.scrollFor(target = 8, firstFull = 12, lastFull = 23, columns = 6))
        // Down into row 4: row 4 becomes the bottom row, top = row 3.
        assertEquals(18, GridNavigation.scrollFor(target = 26, firstFull = 12, lastFull = 23, columns = 6))
        // Nothing laid out yet: scroll to the target's row.
        assertEquals(30, GridNavigation.scrollFor(target = 33, firstFull = -1, lastFull = -1, columns = 6))
    }
}
