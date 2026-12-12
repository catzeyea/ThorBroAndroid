package dev.catzeyea.thorbro.android.ui

import dev.catzeyea.thorbro.android.ui.navigation.AppTab
import dev.catzeyea.thorbro.android.ui.navigation.ControllerNavigation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutOptionsTest {
    @Test
    fun `nothing hidden shows all tabs`() {
        assertEquals(AppTab.entries.toList(), LayoutOptions.visibleTabs(emptySet()))
    }

    @Test
    fun `files and settings can never be hidden`() {
        val visible = LayoutOptions.visibleTabs(AppTab.entries.map { it.name }.toSet())
        assertEquals(listOf(AppTab.Files, AppTab.Settings), visible)
    }

    @Test
    fun `a hidden selected tab falls back to files`() {
        assertEquals(AppTab.Files, LayoutOptions.shownTab(AppTab.Stream, setOf("Stream")))
        assertEquals(AppTab.Saves, LayoutOptions.shownTab(AppTab.Saves, setOf("Stream")))
    }

    @Test
    fun `L1 and R1 skip hidden tabs`() {
        val visible = LayoutOptions.visibleTabs(setOf("Stream"))
        assertEquals(AppTab.Settings, ControllerNavigation.neighbour(visible, AppTab.Saves, 1))
        assertEquals(AppTab.Saves, ControllerNavigation.neighbour(visible, AppTab.Settings, -1))
        assertEquals(AppTab.Start, ControllerNavigation.neighbour(visible, AppTab.ThorBro, 1))
        assertEquals(AppTab.Settings, ControllerNavigation.neighbour(visible, AppTab.Settings, 1))
    }

    @Test
    fun `hidden sets round trip and toggle`() {
        val set = LayoutOptions.toggle(LayoutOptions.toggle(emptySet(), "Cpu"), "Ram")
        assertEquals(set, LayoutOptions.decode(LayoutOptions.encode(set)))
        assertTrue("Cpu" !in LayoutOptions.toggle(set, "Cpu"))
        assertEquals(emptySet<String>(), LayoutOptions.decode(null))
    }

    @Test
    fun `tile and density names fall back to the defaults`() {
        assertEquals(TileSize.Medium, TileSize.byName("nonsense"))
        assertEquals(Density.Normal, Density.byName(null))
        assertEquals(6, TileSize.Medium.columns)
    }
}
