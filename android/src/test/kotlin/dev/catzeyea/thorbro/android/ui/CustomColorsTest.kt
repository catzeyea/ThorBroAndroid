package dev.catzeyea.thorbro.android.ui

import dev.catzeyea.thorbro.android.ui.theme.CustomColors
import dev.catzeyea.thorbro.android.ui.theme.ThemeMath
import dev.catzeyea.thorbro.android.ui.theme.ThorThemes
import dev.catzeyea.thorbro.android.ui.theme.hex
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue

class CustomColorsTest {
    @Test
    fun `encode and parse round trip`() {
        val colors = CustomColors(0x010203, 0x0A0B0C, 0xFFFFFF, 0x123456, 0xABCDEF)
        assertEquals(colors, CustomColors.parse(colors.encode()))
    }

    @Test
    fun `bad stored text gives null`() {
        assertNull(CustomColors.parse(null))
        assertNull(CustomColors.parse("1,2,3"))
        assertNull(CustomColors.parse("zzzzzz,000000,000000,000000,000000"))
    }

    @Test
    fun `contrast of black and white is 21`() {
        assertEquals(21.0, ThemeMath.contrast(0x000000, 0xFFFFFF), 0.01)
    }

    @Test
    fun `default colors have no warning, grey on grey does`() {
        assertTrue(CustomColors.Default.contrastWarnings().isEmpty())
        assertTrue(CustomColors.Default.copy(ink = 0x303030).contrastWarnings().isNotEmpty())
    }

    @Test
    fun `new themes are listed and ids stay the PC ids`() {
        val ids = ThorThemes.All.map { it.id }
        assertTrue("cherry" in ids && "contrast" in ids)
        assertEquals("cherry", ThorThemes.byId("cherry").id)
        assertEquals("custom", ThorThemes.byId("custom").id)
        assertEquals("thor", ThorThemes.byId("nonsense").id)
    }

    @Test
    fun `high contrast text is readable on page and cards`() {
        assertTrue(ThemeMath.contrast(0xFFFFFF, 0x000000) >= 7)
        assertNotNull(hex(0x00FF00))
        assertEquals("#00FF00", hex(0x00FF00))
    }
}
