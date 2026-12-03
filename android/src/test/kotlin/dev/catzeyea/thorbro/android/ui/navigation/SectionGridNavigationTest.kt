package dev.catzeyea.thorbro.android.ui.navigation

import dev.catzeyea.thorbro.android.ui.navigation.GridNavigation.Direction
import dev.catzeyea.thorbro.android.ui.navigation.GridNavigation.Step
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * A grid split into sections (Saves tab: one per emulator), each starting on a new row. Indices
 * count the cells of all sections in order; headings are not cells.
 */
class SectionGridNavigationTest {

    // 4 columns. Section 0: cells 0-5 (rows 0-3, 4-5). Section 1: cells 6-6 (one cell). Section 2: cells 7-15 (rows 7-10, 11-14, 15).
    private val sizes = listOf(6, 1, 9)

    private fun step(focused: Int, direction: Direction, sections: List<Int> = sizes, columns: Int = 4) =
        SectionGridNavigation.step(focused, sections, columns, direction)

    @Test
    fun `inside a section it moves like the plain grid`() {
        assertEquals(Step.To(4), step(0, Direction.Down))
        assertEquals(Step.To(5), step(3, Direction.Down)) // next row shorter: its last cell
        assertEquals(Step.To(8), step(7, Direction.Right))
        assertEquals(Step.To(11), step(7, Direction.Down))
        assertEquals(Step.To(1), step(5, Direction.Up))
    }

    @Test
    fun `down from a section's last row goes over the heading into the next section, same column or its last cell`() {
        assertEquals(Step.To(6), step(4, Direction.Down)) // section 1 has one cell
        assertEquals(Step.To(6), step(5, Direction.Down))
        assertEquals(Step.To(7), step(6, Direction.Down))
        // From row 0 of section 0 with a shorter row below it stays inside the section first.
        assertEquals(Step.To(5), step(2, Direction.Down))
    }

    @Test
    fun `up from a section's first row goes into the last row of the section before, same column or its last cell`() {
        assertEquals(Step.To(6), step(9, Direction.Up)) // section 1: one cell
        assertEquals(Step.To(4), step(6, Direction.Up)) // column 0 of section 0's last row
        // Sections 0-5 and 6-9: from column 3 of the second section to the last cell of the shorter row 4-5.
        assertEquals(Step.To(5), step(9, Direction.Up, sections = listOf(6, 4)))
    }

    @Test
    fun `up from the first section and down from the last one behave like the plain grid`() {
        for (i in 0 until 4) assertEquals(Step.LeaveUp, step(i, Direction.Up))
        assertEquals(Step.Stay, step(15, Direction.Down))
        assertEquals(Step.To(15), step(12, Direction.Down)) // the last row is shorter: its last cell
    }

    @Test
    fun `left and right stay inside the row, like the plain grid`() {
        assertEquals(Step.LeaveLeft, step(7, Direction.Left))
        assertEquals(Step.LeaveRight, step(10, Direction.Right))
        assertEquals(Step.LeaveRight, step(6, Direction.Right)) // the only cell of its section
        assertEquals(Step.LeaveRight, step(5, Direction.Right)) // last cell of a shorter row
    }

    @Test
    fun `empty sections are skipped`() {
        assertEquals(Step.To(2), step(0, Direction.Down, sections = listOf(2, 0, 3), columns = 4))
        assertEquals(Step.To(0), step(2, Direction.Up, sections = listOf(2, 0, 3), columns = 4))
    }

    @Test
    fun `one section is the plain grid`() {
        for (focused in 0 until 10) for (direction in Direction.entries) {
            assertEquals(GridNavigation.step(focused, 10, 4, direction), step(focused, direction, sections = listOf(10)))
        }
    }
}
