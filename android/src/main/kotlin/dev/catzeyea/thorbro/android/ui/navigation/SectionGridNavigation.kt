package dev.catzeyea.thorbro.android.ui.navigation

import dev.catzeyea.thorbro.android.ui.navigation.GridNavigation.Direction
import dev.catzeyea.thorbro.android.ui.navigation.GridNavigation.Step

/**
 * D-pad moves in a grid split into sections (Saves tab: one per emulator), as plain logic
 * (unit-tested). Each section starts on a new row below its heading, so its last row may be shorter;
 * headings are not cells. Cell indices count the cells of all sections in order.
 *
 * Inside a section it moves exactly like [GridNavigation]. Down from a section's last row goes over
 * the heading into the first row of the next section, up from its first row into the last row of the
 * section before: in the same column, or on the last cell of that row if it is shorter. Empty
 * sections are skipped. With one section it is [GridNavigation].
 */
object SectionGridNavigation {

    fun step(focused: Int, sections: List<Int>, columns: Int, direction: Direction): Step {
        val total = sections.sum()
        if (total <= 0 || columns <= 0) return GridNavigation.step(focused, total, columns, direction)
        val current = focused.coerceIn(0, total - 1)
        val starts = sections.runningFold(0) { start, size -> start + size }
        val section = sections.indices.first { current < starts[it + 1] }
        val local = current - starts[section]
        val column = local % columns
        val step = GridNavigation.step(local, sections[section], columns, direction)
        return when {
            step is Step.To -> Step.To(starts[section] + step.index)
            step == Step.LeaveUp && direction == Direction.Up -> {
                val before = (section - 1 downTo 0).firstOrNull { sections[it] > 0 } ?: return Step.LeaveUp
                val lastRowStart = (sections[before] - 1) / columns * columns
                Step.To(starts[before] + minOf(lastRowStart + column, sections[before] - 1))
            }
            step == Step.Stay && direction == Direction.Down -> {
                val after = (section + 1 until sections.size).firstOrNull { sections[it] > 0 } ?: return Step.Stay
                Step.To(starts[after] + minOf(column, sections[after] - 1))
            }
            else -> step
        }
    }
}
