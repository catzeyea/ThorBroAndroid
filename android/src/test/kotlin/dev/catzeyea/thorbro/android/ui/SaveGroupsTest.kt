package dev.catzeyea.thorbro.android.ui

import dev.catzeyea.thorbro.android.saves.Emulators
import dev.catzeyea.thorbro.android.saves.SaveEntry
import dev.catzeyea.thorbro.android.saves.SavesScan
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** The sections of the Saves tab (one per emulator) and their "Choose folder" button. */
class SaveGroupsTest {

    private val eden = Emulators.ALL.single { it.label == "Eden" }
    private val melonDs = Emulators.ALL.single { it.packageName == Emulators.MELONDS_PACKAGE }

    private fun save(id: String, emulator: dev.catzeyea.thorbro.android.saves.EmulatorSpec) = SaveEntry(id, id, emulator, File("/x/$id"), emptyList())

    @Test
    fun `the melonDS section has a Choose folder button also when its saves were found`() {
        val scan = SavesScan(listOf(save("0100646009FBE000", eden), save("X", melonDs)), emptyList(), folderChoice = listOf(melonDs))
        val groups = groupSaves(scan)
        assertEquals(listOf("Eden" to false, "melonDS" to true), groups.map { it.emulator.label to it.canChooseFolder })
        assertEquals(listOf(false, false), groups.map { it.missing })
    }

    @Test
    fun `melonDS gets a section with the button even without saves, marked missing when nothing was found`() {
        val found = groupSaves(SavesScan(listOf(save("0100646009FBE000", eden)), emptyList(), folderChoice = listOf(melonDs)))
        assertEquals(listOf("Eden", "melonDS"), found.map { it.emulator.label })
        assertEquals(EmulatorSaves(melonDs, emptyList(), canChooseFolder = true, missing = false), found.last())

        val notFound = groupSaves(SavesScan(emptyList(), emptyList(), missing = listOf(melonDs), folderChoice = listOf(melonDs)))
        assertEquals(listOf(EmulatorSaves(melonDs, emptyList(), canChooseFolder = true, missing = true)), notFound)
    }
}
