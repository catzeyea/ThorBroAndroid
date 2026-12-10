package dev.catzeyea.thorbro.android.pick

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PickFoldersTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val eden = PickConsoles.ALL.single()

    private fun lookup(vararg set: Pair<PickSlot, File>): (PickSlot) -> File? = { slot -> set.toMap()[slot] }

    @Test
    fun `the folder set for the purpose is opened`() {
        val update = tmp.newFolder("updates")
        val start = PickFolders.start(eden, PickPurpose.Update, lookup(PickSlot.Update to update))
        assertEquals(PickFolders.Start.Folder(update), start)
    }

    @Test
    fun `without a purpose folder the game directory is offered`() {
        val games = tmp.newFolder("switch")
        val start = PickFolders.start(eden, PickPurpose.Dlc, lookup(PickSlot.Update to tmp.newFolder("u"), PickSlot.GameDir to games))
        assertEquals(PickFolders.Start.AskGameDir(games), start)
    }

    @Test
    fun `a folder that no longer exists counts as not set`() {
        val gone = File(tmp.root, "gone")
        assertEquals(PickFolders.Start.NothingSet, PickFolders.start(eden, PickPurpose.Mods, lookup(PickSlot.Mods to gone, PickSlot.GameDir to gone)))
    }

    @Test
    fun `every purpose has its own slot and keys are per console`() {
        assertEquals(PickPurpose.entries.map { it.id }, PickPurpose.entries.map { PickSlot.of(it).id })
        assertTrue(PickFolders.key("eden", PickSlot.Dlc) != PickFolders.key("eden", PickSlot.Mods))
        assertEquals("eden/gamedir", PickFolders.key("eden", PickSlot.GameDir))
    }
}
