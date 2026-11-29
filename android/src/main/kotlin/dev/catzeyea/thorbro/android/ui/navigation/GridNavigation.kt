package dev.catzeyea.thorbro.android.ui.navigation

/**
 * D-pad moves inside a lazy grid, as plain logic (unit-tested). Like [ListNavigation], the grid
 * moves focus itself (fast presses would otherwise jump out while cells are not composed yet).
 * Focus leaves the grid upwards from the first row, to the left bar from the first column and to
 * the options bar from the last column (like the list); down on the last row stays.
 */
object GridNavigation {

    enum class Direction { Up, Down, Left, Right }

    sealed interface Step {
        data class To(val index: Int) : Step

        /** Up from the first row: focus may leave the grid (toolbar, tab bar). */
        data object LeaveUp : Step

        /** Left from the first column: focus may go to the left bar (storages, pins). */
        data object LeaveLeft : Step

        /**
         * Right from the last column, or from the last cell when the last row is shorter (nothing
         * to its right): focus goes to the options bar. Without the second case a folder with fewer
         * entries than columns could not reach the bar at all.
         */
        data object LeaveRight : Step

        /** At an edge: nothing to move to, focus stays. */
        data object Stay : Step
    }

    fun step(focused: Int, count: Int, columns: Int, direction: Direction): Step {
        if (count <= 0 || columns <= 0) return if (direction == Direction.Up) Step.LeaveUp else Step.Stay
        val current = focused.coerceIn(0, count - 1)
        val row = current / columns
        val column = current % columns
        val lastRow = (count - 1) / columns
        return when (direction) {
            Direction.Up -> if (row == 0) Step.LeaveUp else Step.To(current - columns)
            Direction.Down -> when {
                current + columns < count -> Step.To(current + columns)
                // The next row is shorter: go to its last cell.
                row < lastRow -> Step.To(count - 1)
                else -> Step.Stay
            }
            Direction.Left -> if (column == 0) Step.LeaveLeft else Step.To(current - 1)
            Direction.Right -> if (column == columns - 1 || current == count - 1) Step.LeaveRight else Step.To(current + 1)
        }
    }

    /**
     * The cell that gets focus when focus comes back from the left bar (D-pad Right): [last] (the
     * cell focused last) if it is fully on screen, else the closest fully visible cell: same
     * column, in the first or last fully visible row. [firstFull] / [lastFull]: fully visible
     * cells, -1 = not laid out yet (then [last]). For a list use [columns] = 1. -1 if [count] is 0.
     */
    fun reentry(last: Int, count: Int, columns: Int, firstFull: Int, lastFull: Int): Int {
        if (count <= 0) return -1
        val cell = last.coerceIn(0, count - 1)
        if (firstFull < 0 || lastFull < firstFull || cell in firstFull..lastFull) return cell
        val cols = columns.coerceAtLeast(1)
        val row = if (cell < firstFull) firstFull / cols else lastFull / cols
        return (row * cols + cell % cols).coerceIn(firstFull, lastFull)
    }

    /**
     * First cell of the row to scroll to the top so that [target] is fully on screen, or null if it
     * already is. [firstFull] / [lastFull]: first and last fully visible cell (-1 = none known yet).
     * Moving down puts the target's row at the bottom, moving up at the top: one row at a time.
     */
    fun scrollFor(target: Int, firstFull: Int, lastFull: Int, columns: Int): Int? {
        val cols = columns.coerceAtLeast(1)
        val targetRow = target / cols
        if (firstFull < 0 || lastFull < firstFull) return targetRow * cols
        val firstRow = firstFull / cols
        val lastRow = lastFull / cols
        return when {
            targetRow < firstRow -> targetRow * cols
            targetRow > lastRow -> ((targetRow - (lastRow - firstRow)).coerceAtLeast(0)) * cols
            else -> null
        }
    }
}
