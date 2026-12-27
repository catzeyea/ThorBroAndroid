package dev.catzeyea.thorbro.android.saves

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Whether a save changed since it was backed up (issue #141). */
class SaveChangedTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val backups by lazy { SaveBackups(File(tmp.root, "ThorBro/SaveBackups")) }

    private val emulator = EmulatorSpec(
        "test.emulator", "Test", "nds", RootRule.AppData("files"),
        UnitRule.FilePerSave(".sav", IdRule.FileName), NameRule.RomNextToSave,
    )

    private fun file(path: String, text: String) = File(tmp.root, path).apply {
        parentFile!!.mkdirs()
        writeText(text)
    }

    private fun entry(path: File, extdata: File? = null) = SaveEntry("game", "Game", emulator, path, emptyList(), extdata = extdata)

    /** [save] with the backups that are on disk now, as a load would find it. */
    private fun loaded(save: SaveEntry) =
        save.copy(backups = backups.backupIndex()[SaveBackups.indexKey(emulator.packageName, save.titleId)].orEmpty())

    @Test
    fun `without a backup a save is not changed`() {
        file("live/a", "one")
        assertFalse(backups.isChanged(entry(File(tmp.root, "live"))))
    }

    @Test
    fun `a save folder is changed by other bytes, sizes and files`() {
        val a = file("live/a", "one")
        file("live/sub/b", "two")
        val save = entry(File(tmp.root, "live"))
        backups.backUp(save, time = 1_000)
        assertFalse(backups.isChanged(loaded(save)))

        a.writeText("eno") // same size, other bytes
        assertTrue(backups.isChanged(loaded(save)))
        a.writeText("longer")
        assertTrue(backups.isChanged(loaded(save)))
        a.writeText("one")
        assertFalse(backups.isChanged(loaded(save)))

        val added = file("live/c", "new")
        assertTrue(backups.isChanged(loaded(save)))
        added.delete()
        a.delete()
        assertTrue(backups.isChanged(loaded(save)))
    }

    @Test
    fun `a restored old state counts as backed up`() {
        val live = file("live/game.sav", "old")
        val save = entry(live)
        backups.backUp(save, time = 1_000)
        live.writeText("new")
        backups.backUp(save, time = 2_000)
        live.writeText("old")
        assertFalse(backups.isChanged(loaded(save)))
        live.writeText("odd")
        assertTrue(backups.isChanged(loaded(save)))
    }

    @Test
    fun `extdata must be in a backup too`() {
        file("live/data/a", "one")
        val extdata = File(tmp.root, "live/extdata")
        val save = entry(File(tmp.root, "live/data"), extdata)
        backups.backUp(save, time = 1_000)
        assertFalse(backups.isChanged(loaded(save)))

        val photo = file("live/extdata/photo", "x")
        assertTrue(backups.isChanged(loaded(save)))
        backups.backUp(save, time = 2_000)
        assertFalse(backups.isChanged(loaded(save)))
        photo.writeText("y")
        assertTrue(backups.isChanged(loaded(save)))
    }
}
