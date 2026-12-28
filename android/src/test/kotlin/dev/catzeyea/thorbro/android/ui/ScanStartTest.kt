package dev.catzeyea.thorbro.android.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** A new scan (e.g. from the "new downloads" notification) must not replace a running one (issue #175). */
class ScanStartTest {

    @Test
    fun `no new scan while files are moved`() {
        val moving = ScanState.Moving(0, 2, "game.nsp", copying = true, bytes = 0, bytesTotal = 10, stopping = false)
        assertFalse(mayStartScan(moving))
        // Still running until the file in work is rolled back.
        assertFalse(mayStartScan(moving.copy(stopping = true)))
    }

    @Test
    fun `no new scan while an undo runs`() {
        assertFalse(mayStartScan(ScanState.Undoing))
    }

    @Test
    fun `a new scan replaces an idle or finished one`() {
        assertTrue(mayStartScan(ScanState.Idle))
        assertTrue(mayStartScan(ScanState.Scanning(File("Download"))))
        assertTrue(mayStartScan(ScanState.Done(1, 1, emptyList(), stopped = false, log = null)))
        assertTrue(mayStartScan(ScanState.Undone(1, emptyList())))
    }
}
