package dev.catzeyea.thorbro.android.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** The folder chooser of the Saves tab ("Choose folder"). */
class FolderChooserTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun snapshot(root: File) = root.walkTopDown().map { Triple(it.relativeTo(root).path, it.length(), it.lastModified()) }.toList()

    @Test
    fun `the folder chooser lists sub folders only, without hidden ones, in name order, and changes nothing`() {
        val root = File(tmp.root, "pick")
        listOf("b10", "b2", "A", ".hidden").forEach { File(root, it).mkdirs() }
        File(root, "b2/inner").mkdirs()
        File(root, "Game.sav").writeText("save")
        File(root, "b2/inner/x.sav").writeText("x")
        val before = snapshot(root)

        assertEquals(listOf("A", "b2", "b10"), FolderChooser.folders(root)!!.map { it.name })
        assertEquals(listOf("inner"), FolderChooser.folders(File(root, "b2"))!!.map { it.name })
        assertNull(FolderChooser.folders(File(root, "missing")))
        assertNull(FolderChooser.folders(File(root, "Game.sav")))

        assertEquals(before, snapshot(root))
    }
}
