package dev.catzeyea.thorbro.android.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Scan looks one level into sub folders (issue #33). */
class ScanSubFolderTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val later = System.currentTimeMillis() + 10 * ScanPlanner.RECENT_MILLIS
    private val neverGrowing: (File, Long, Long) -> Boolean = { _, _, _ -> false }

    private fun plan(dl: File, lib: GameLibrary?, same: Boolean = true) =
        ScanPlanner.plan(dl, lib, later, neverGrowing) { _, _ -> same }

    private fun ScanResult.item(name: String) = items.single { it.file.name == name }

    @Test
    fun `a folder whose files all go to one place moves as a whole`() {
        val lib = TestFiles.library(tmp.newFolder("sd"))
        val dl = tmp.newFolder("Download")
        val game = File(dl, "Pokemon Collection").apply {
            TestFiles.file(this, "Pokemon Ruby.gba")
            TestFiles.file(this, "Pokemon Sapphire.gba")
        }

        val result = plan(dl, lib)

        val item = result.item("Pokemon Collection")
        assertEquals(ScanGroup.Games, item.group)
        assertEquals(File(lib.path, "Game Boy Advance"), item.target)
        assertTrue(item.onByDefault)
        assertTrue(item.reason, item.reason.startsWith("Folder with 2 files"))
        assertEquals(1, result.items.size)
        assertTrue(game in result.defaultSelection)
    }

    @Test
    fun `a folder with one game file lists the file, not the folder`() {
        val lib = TestFiles.library(tmp.newFolder("sd"))
        val dl = tmp.newFolder("Download")
        File(dl, "Metroid").apply { TestFiles.file(this, "Metroid Fusion.gba") }

        val item = plan(dl, lib).item("Metroid Fusion.gba")

        assertEquals(File(lib.path, "Game Boy Advance"), item.target)
        assertTrue(item.reason, item.reason.endsWith("(in Metroid/)"))
    }

    @Test
    fun `a mixed folder lists its files one by one and does not enter deeper folders`() {
        val lib = TestFiles.library(tmp.newFolder("sd"))
        val dl = tmp.newFolder("Download")
        File(dl, "stuff").apply {
            TestFiles.file(this, "Zelda.gba")
            TestFiles.file(this, "readme.txt")
            TestFiles.file(File(this, "deeper"), "Kirby.gba")
        }

        val result = plan(dl, lib)

        assertEquals(ScanGroup.Games, result.item("Zelda.gba").group)
        assertEquals(ScanGroup.Review, result.item("readme.txt").group)
        val deeper = result.item("deeper")
        assertEquals(ScanGroup.Review, deeper.group)
        assertNull(deeper.target)
        assertTrue(result.items.none { it.file.name == "Kirby.gba" })
    }

    @Test
    fun `on another storage the folder's files are listed one by one`() {
        val lib = TestFiles.library(tmp.newFolder("sd"))
        val dl = tmp.newFolder("Download")
        File(dl, "Pair").apply {
            TestFiles.file(this, "a.gba")
            TestFiles.file(this, "b.gba")
        }

        val result = plan(dl, lib, same = false)

        assertEquals(listOf("a.gba", "b.gba"), result.items.map { it.file.name })
        assertTrue(result.items.all { it.target == File(lib.path, "Game Boy Advance") })
    }

    @Test
    fun `Android, ThorBro, the library and empty folders are not entered`() {
        val root = tmp.newFolder("sd")
        val lib = TestFiles.library(root)
        TestFiles.file(File(root, "Android"), "x.gba")
        TestFiles.file(File(root, "ThorBro"), "y.gba")
        File(root, "Empty").mkdirs()

        val result = plan(root, lib)

        listOf("Android", "ThorBro", "ROMs", "Empty").forEach { name ->
            val item = result.item(name)
            assertEquals(name, ScanGroup.Review, item.group)
            assertNull(name, item.target)
        }
        assertTrue(result.items.none { it.file.name.endsWith(".gba") })
    }

    @Test
    fun `hidden folders are skipped`() {
        val lib = TestFiles.library(tmp.newFolder("sd"))
        val dl = tmp.newFolder("Download")
        TestFiles.file(File(dl, ".cache"), "z.gba")

        assertTrue(plan(dl, lib).items.isEmpty())
    }
}
