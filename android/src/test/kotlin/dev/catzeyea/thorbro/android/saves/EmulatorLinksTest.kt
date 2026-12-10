package dev.catzeyea.thorbro.android.saves

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EmulatorLinksTest {

    @Test
    fun `links are https and belong to emulators ThorBro knows`() {
        val known = Emulators.ALL.map { it.packageName }.toSet()
        val withLink = known.filter { EmulatorLinks.downloadPage(it) != null }
        assertTrue(withLink.isNotEmpty())
        assertTrue(withLink.all { EmulatorLinks.downloadPage(it)!!.startsWith("https://") })
    }

    @Test
    fun `an unknown package has no link`() {
        assertNull(EmulatorLinks.downloadPage("com.example.nothing"))
        assertEquals("https://dolphin-emu.org/download/", EmulatorLinks.downloadPage(Emulators.DOLPHIN_PACKAGE))
    }
}
