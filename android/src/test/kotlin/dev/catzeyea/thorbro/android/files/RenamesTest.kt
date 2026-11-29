package dev.catzeyea.thorbro.android.files

import dev.catzeyea.thorbro.android.files.Renames.Check
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.FileAlreadyExistsException

class RenamesTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun `names that can't be saved are refused`() {
        for (typed in listOf("", "   ", ".", "..", "a/b", "/x")) assertTrue(typed, Renames.check(typed) is Check.Invalid)
        assertTrue(Renames.check("x".repeat(256)) is Check.Invalid)
        assertTrue(Renames.check("ä".repeat(128)) is Check.Invalid) // 256 bytes in UTF-8
        assertEquals(Check.Ok("x".repeat(255), false), Renames.check("x".repeat(255)))
    }

    @Test
    fun `FAT-unsafe characters are cleaned like Paste and the change is shown`() {
        assertEquals(Check.Ok("Zelda - BotW", true), Renames.check("Zelda: BotW"))
        assertEquals(Check.Ok("a_b_.txt", true), Renames.check("a*b?.txt"))
        assertEquals(Check.Ok("name", true), Renames.check("name..."))
        assertEquals(Check.Ok("Game (USA).zip", false), Renames.check("  Game (USA).zip "))
    }

    @Test
    fun `a clash is another existing name, a case change is none`() {
        val taken = setOf("b.txt", "a.txt")
        val exists = { n: String -> taken.any { it.equals(n, ignoreCase = true) } }
        assertTrue(Renames.clashes("a.txt", "b.txt", exists))
        assertTrue(Renames.clashes("a.txt", "B.TXT", exists))
        assertFalse(Renames.clashes("a.txt", "A.txt", exists))
        assertFalse(Renames.clashes("a.txt", "c.txt", exists))
    }

    @Test
    fun `rename never overwrites, even if the target appears after the check`() {
        val dir = tmp.newFolder()
        val a = TestFiles.file(dir, "a.txt", byteArrayOf(1))
        val b = TestFiles.file(dir, "b.txt", byteArrayOf(2))
        val mover = FileMover(sameStorage = { _, _ -> true })
        try {
            mover.rename(a, "b.txt")
            throw AssertionError("overwrote")
        } catch (_: FileAlreadyExistsException) {
        }
        assertEquals(2, b.readBytes()[0].toInt())
        assertTrue(a.exists())
        assertEquals(File(dir, "A.txt"), mover.rename(a, "A.txt"))
    }
}
