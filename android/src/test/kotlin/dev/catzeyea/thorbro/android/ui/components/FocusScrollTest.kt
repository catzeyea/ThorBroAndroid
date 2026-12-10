package dev.catzeyea.thorbro.android.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

/** Scrolling with focus keeps a row of room to the edge. */
class FocusScrollTest {

    @Test
    fun visibleWithRoomDoesNotScroll() {
        assertEquals(0f, FocusScroll.scrollDistance(offset = 100f, size = 50f, containerSize = 500f), 0f)
    }

    @Test
    fun nearTheBottomScrollsOneRowFurther() {
        // Row at 430..480 in a 500 px list: scroll until 50 px of room are left below it.
        assertEquals(30f, FocusScroll.scrollDistance(offset = 430f, size = 50f, containerSize = 500f), 0f)
    }

    @Test
    fun nearTheTopScrollsBackOneRow() {
        assertEquals(-30f, FocusScroll.scrollDistance(offset = 20f, size = 50f, containerSize = 500f), 0f)
    }

    @Test
    fun smallContainerUsesWhatRoomThereIs() {
        // 80 px container, 60 px row: 10 px room on each side at most, so the row ends up at offset 10.
        assertEquals(20f, FocusScroll.scrollDistance(offset = 30f, size = 60f, containerSize = 80f), 0f)
    }

    @Test
    fun biggerThanContainerShowsItsStart() {
        assertEquals(40f, FocusScroll.scrollDistance(offset = 40f, size = 900f, containerSize = 500f), 0f)
    }
}
