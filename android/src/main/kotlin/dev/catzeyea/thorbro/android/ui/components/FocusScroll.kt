package dev.catzeyea.thorbro.android.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec

/**
 * Scrolling follows focus with room to spare: a list or grid scrolls so the focused row keeps up to
 * one row of space to the edge (less in a container too small for that), so you see what comes next.
 * Pure function, unit-testable; provided through LocalBringIntoViewSpec with animations on.
 */
@OptIn(ExperimentalFoundationApi::class)
object FocusScroll : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
        scrollDistance(offset, size, containerSize)

    /** How far to scroll so the element at [offset] with [size] is in view with its margin. */
    fun scrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        // Bigger than the container: show its start, like Compose's default.
        if (size >= containerSize) return offset
        val margin = minOf(size, (containerSize - size) / 2f)
        val leading = offset - margin
        val trailing = offset + size + margin
        return when {
            leading < 0f -> leading
            trailing > containerSize -> trailing - containerSize
            else -> 0f
        }
    }
}
