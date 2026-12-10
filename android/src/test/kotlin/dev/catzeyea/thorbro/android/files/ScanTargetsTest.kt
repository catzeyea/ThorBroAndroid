package dev.catzeyea.thorbro.android.files

import dev.catzeyea.thorbro.android.pick.PickSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Scan rules that use the Update / DLC / Mods folders from the Settings tab (issue #73). */
class ScanTargetsTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val later = System.currentTimeMillis() + 10 * ScanPlanner.RECENT_MILLIS

    private fun plan(dl: File, lib: GameLibrary, targets: ScanTargets) =
        ScanPlanner.plan(dl, lib, later, { _, _, _ -> false }, targets)

    private fun ScanResult.item(name: String) = items.single { it.file.name == name }

    @Test
    fun `of ignores unset slots and folders that do not exist`() {
        val update = tmp.newFolder("upd")
        val targets = ScanTargets.of { slot ->
            when (slot) {
                PickSlot.Update -> update
                PickSlot.Dlc -> File(tmp.root, "gone")
                else -> null
            }
        }
        assertEquals(update, targets.update)
        assertNull(targets.dlc)
        assertNull(targets.mods)
    }

    @Test
    fun `updates and DLC go to the folders from Settings, games stay in the library`() {
        val lib = TestFiles.library(tmp.newFolder("sd"))
        val dl = tmp.newFolder("Download")
        val upd = tmp.newFolder("eden-updates")
        val dlc = tmp.newFolder("eden-dlc")
        TestFiles.file(dl, "Celeste [0100ABCD12345000].nsp")
        TestFiles.file(dl, "Celeste [0100ABCD12345800][v1].nsp")
        TestFiles.file(dl, "Celeste [0100ABCD12346001].nsp")
        val result = plan(dl, lib, ScanTargets(update = upd, dlc = dlc))
        assertEquals(File(lib.path, "switch"), result.item("Celeste [0100ABCD12345000].nsp").target)
        val u = result.item("Celeste [0100ABCD12345800][v1].nsp")
        assertEquals(upd, u.target)
        assertEquals(ScanGroup.Updates, u.group)
        assertTrue(u.reason.contains("Update folder (Settings)"))
        assertTrue(u.onByDefault)
        assertEquals(dlc, result.item("Celeste [0100ABCD12346001].nsp").target)
    }

    @Test
    fun `without Settings folders updates keep going to switch update`() {
        val lib = TestFiles.library(tmp.newFolder("sd"))
        val dl = tmp.newFolder("Download")
        TestFiles.file(dl, "Celeste [0100ABCD12345800][v1].nsp")
        val result = plan(dl, lib, ScanTargets.NONE)
        assertEquals(File(File(lib.path, "switch"), "update"), result.items.single().target)
    }

    @Test
    fun `an update already in the Settings folder is in place`() {
        val lib = TestFiles.library(tmp.newFolder("sd"))
        val upd = tmp.newFolder("eden-updates")
        TestFiles.file(upd, "Celeste [0100ABCD12345800][v1].nsp")
        val result = plan(upd, lib, ScanTargets(update = upd))
        val item = result.items.single()
        assertEquals(ScanGroup.InPlace, item.group)
        assertNull(item.target)
    }

    @Test
    fun `a pchtxt patch goes to the Mods folder but starts switched off`() {
        val lib = TestFiles.library(tmp.newFolder("sd"))
        val dl = tmp.newFolder("Download")
        val mods = tmp.newFolder("eden-mods")
        TestFiles.file(dl, "60fps.pchtxt")
        TestFiles.file(dl, "fix.ips")
        val result = plan(dl, lib, ScanTargets(mods = mods))
        val patch = result.item("60fps.pchtxt")
        assertEquals(ScanGroup.Mods, patch.group)
        assertEquals(mods, patch.target)
        assertFalse(patch.onByDefault)
        assertTrue(result.defaultSelection.isEmpty())
        // ROM patches fit other systems: they are not moved.
        assertNull(result.item("fix.ips").target)
    }

    @Test
    fun `a pchtxt patch stays put without a Mods folder`() {
        val lib = TestFiles.library(tmp.newFolder("sd"))
        val dl = tmp.newFolder("Download")
        TestFiles.file(dl, "60fps.pchtxt")
        assertNull(plan(dl, lib, ScanTargets.NONE).items.single().target)
    }

    @Test
    fun `answering a Switch question uses the Settings folders`() {
        val lib = TestFiles.library(tmp.newFolder("sd"))
        val dl = tmp.newFolder("Download")
        val upd = tmp.newFolder("eden-updates")
        TestFiles.file(dl, "Mario Odyssey.nsp")
        val result = plan(dl, lib, ScanTargets(update = upd))
        val key = result.items.single().askGroup!!
        val answered = ScanPlanner.answer(result, key, SwitchKind.Update)
        assertEquals(upd, answered.items.single().target)
    }
}
