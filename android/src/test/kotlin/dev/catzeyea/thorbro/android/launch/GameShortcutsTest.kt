package dev.catzeyea.thorbro.android.launch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class GameShortcutsTest {

    @Test
    fun `the game name goes to Moonlight unchanged, only the labels are cut`() {
        val name = "The Legend of Zelda: Tears of the Kingdom (Ryujinx)"
        val spec = GameShortcuts.spec(name, "gaming-pc")
        assertEquals(name, spec.game)
        assertEquals("game:$name", spec.id)
        assertEquals(GameShortcuts.SHORT_LABEL_MAX, spec.shortLabel.length)
        assertEquals('…', spec.shortLabel.last())
        assertEquals(GameShortcuts.LONG_LABEL_MAX, spec.longLabel.length)
    }

    @Test
    fun `short names stay as they are, the long label names the PC`() {
        val spec = GameShortcuts.spec("Steam", "gaming-pc")
        assertEquals("Steam", spec.shortLabel)
        assertEquals("Steam on gaming-pc", spec.longLabel)
        assertEquals("Desktop", GameShortcuts.spec("Desktop", " ").longLabel)
    }

    @Test
    fun `one id per game, so pinning again does not add a second shortcut`() {
        assertEquals(GameShortcuts.spec("Hades", "a").id, GameShortcuts.spec("Hades", "b").id)
        assertNotEquals(GameShortcuts.spec("Hades", "a").id, GameShortcuts.spec("Hades II", "a").id)
    }

    @Test
    fun `labels are never empty`() {
        assertEquals("Game", GameShortcuts.cut("   ", 10))
    }
}
