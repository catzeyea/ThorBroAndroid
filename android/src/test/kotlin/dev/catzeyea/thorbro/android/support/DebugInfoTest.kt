package dev.catzeyea.thorbro.android.support

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DebugInfoTest {

    private val base = DebugInfo.Input(
        appVersion = "0.2.0", androidVersion = "13 (API 33)", device = "AYN Thor",
        allFilesAccess = true, usbDebugging = true, wirelessDebugging = null,
        moonlightInstalled = true, tailscaleInstalled = false, animations = true,
        libraries = mapOf("Internal storage" to listOf("switch", "psp")),
        saveBackupCount = 4, recentProblems = emptyList(),
    )

    @Test
    fun `lists versions, permission state and consoles`() {
        val text = DebugInfo.text(base)
        assertTrue(text.contains("App version: 0.2.0"))
        assertTrue(text.contains("All files access: yes"))
        assertTrue(text.contains("Wireless debugging: unknown"))
        assertTrue(text.contains("Game library on Internal storage: switch, psp"))
        assertTrue(text.contains("Recent problems: none"))
    }

    @Test
    fun `only the newest problems are listed`() {
        val text = DebugInfo.text(base.copy(recentProblems = (1..15).map { "problem $it" }))
        assertTrue(text.contains("- problem 10"))
        assertEquals(false, text.contains("- problem 11"))
    }

    @Test
    fun `scrub hides storage paths and shortens`() {
        assertEquals("Could not move <storage>/ROMs/x", DebugInfo.scrub("Could not move  /storage/emulated/0/ROMs/x", "/storage/emulated/0"))
        assertEquals(160, DebugInfo.scrub("a".repeat(500)).length)
    }
}
