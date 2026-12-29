package dev.catzeyea.thorbro.android.ui

import dev.catzeyea.thorbro.android.files.Transfer
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The screen stays on while work runs that must not be cut off (issue #209). */
class LongRunningTest {

    private fun longRunning(
        paste: PasteState = PasteState.Idle,
        scan: ScanState = ScanState.Idle,
        savesBusy: Boolean = false,
        receiving: Boolean = false,
        thorbroUndoing: Boolean = false,
        setupBackupBusy: Boolean = false,
        downloading: Boolean = false,
    ) = isLongRunning(paste, scan, savesBusy, receiving, thorbroUndoing, setupBackupBusy, downloading)

    @Test
    fun `nothing running lets the screen turn off`() {
        assertFalse(longRunning())
    }

    @Test
    fun `paste and its undo`() {
        val working = PasteState.Working(Transfer.Mode.Copy, 0, 2, "game.nsp", bytes = 0, bytesTotal = 10, stopping = false)
        assertTrue(longRunning(paste = working))
        assertTrue(longRunning(paste = PasteState.Undoing))
        assertFalse(longRunning(paste = PasteState.Undone(1, emptyList())))
    }

    @Test
    fun `sorting a scanned folder`() {
        val moving = ScanState.Moving(0, 2, "game.nsp", copying = true, bytes = 0, bytesTotal = 10, stopping = false)
        assertTrue(longRunning(scan = moving))
        // Still running until the file in work is rolled back.
        assertTrue(longRunning(scan = moving.copy(stopping = true)))
    }

    @Test
    fun `undo of a sort`() {
        assertTrue(longRunning(scan = ScanState.Undoing))
    }

    @Test
    fun `a scan that moves nothing lets the screen turn off`() {
        assertFalse(longRunning(scan = ScanState.Scanning(File("Download"))))
        assertFalse(longRunning(scan = ScanState.Done(1, 1, emptyList(), stopped = false, log = null)))
        assertFalse(longRunning(scan = ScanState.Undone(1, emptyList())))
    }

    @Test
    fun `saves work`() {
        assertTrue(longRunning(savesBusy = true))
    }

    @Test
    fun `Wi-Fi receive`() {
        assertTrue(longRunning(receiving = true))
    }

    @Test
    fun `undo in the ThorBro tab`() {
        assertTrue(longRunning(thorbroUndoing = true))
    }

    @Test
    fun `setup backup`() {
        assertTrue(longRunning(setupBackupBusy = true))
    }

    @Test
    fun `update download`() {
        assertTrue(longRunning(downloading = true))
    }
}
