package dev.catzeyea.thorbro.android.saves

import dev.catzeyea.thorbro.android.saves.EmulatorRunning.Event
import dev.catzeyea.thorbro.android.saves.EmulatorRunning.Status
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class EmulatorRunningTest {

    private val now = 10_000_000L

    @Test
    fun `no events means not seen`() = assertEquals(Status.NotSeen, EmulatorRunning.status(emptyList(), now))

    @Test
    fun `last event foreground is in the foreground, whatever order the list is in`() {
        val events = listOf(Event(now - 10, true), Event(now - 5000, false))
        assertEquals(Status.InForeground, EmulatorRunning.status(events, now))
    }

    @Test
    fun `gone to the background a minute ago is recently used`() {
        assertEquals(Status.RecentlyUsed, EmulatorRunning.status(listOf(Event(now - 60_000, true), Event(now - 30_000, false)), now))
    }

    @Test
    fun `gone to the background long ago is not seen`() {
        assertEquals(Status.NotSeen, EmulatorRunning.status(listOf(Event(now - EmulatorRunning.RECENT_MILLIS - 1, false)), now))
    }

    @Test
    fun `only a seen emulator gives a warning`() {
        assertNull(EmulatorRunning.warning("Eden", Status.NotSeen))
        assertNotNull(EmulatorRunning.warning("Eden", Status.InForeground))
        assertNotNull(EmulatorRunning.warning("Eden", Status.RecentlyUsed))
    }
}
