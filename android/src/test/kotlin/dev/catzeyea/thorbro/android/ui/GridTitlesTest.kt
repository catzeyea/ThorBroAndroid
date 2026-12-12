package dev.catzeyea.thorbro.android.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GridTitlesTest {
    @Test
    fun `titles follow the choice`() {
        assertFalse(GridTitles.Never.show(focused = true))
        assertTrue(GridTitles.Focused.show(focused = true))
        assertFalse(GridTitles.Focused.show(focused = false))
        assertTrue(GridTitles.Always.show(focused = false))
    }

    @Test
    fun `A cycles through the choices and unknown names mean always`() {
        assertEquals(GridTitles.Focused, GridTitles.Never.next())
        assertEquals(GridTitles.Never, GridTitles.Always.next())
        assertEquals(GridTitles.Always, GridTitles.byName("x"))
    }
}
