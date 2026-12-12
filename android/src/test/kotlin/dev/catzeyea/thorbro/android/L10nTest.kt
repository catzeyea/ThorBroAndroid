package dev.catzeyea.thorbro.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The German strings (issue #56) must cover every English one, with the same placeholders. */
class L10nTest {

    private fun res(name: String): File =
        listOf(File("src/main/res/$name/strings.xml"), File("android/src/main/res/$name/strings.xml")).first { it.isFile }

    private val name = Regex("""<(string|plurals) name="([a-z0-9_]+)"(?! translatable="false")""")
    private val placeholder = Regex("""%(\d+)\$[sd]""")

    private fun names(file: File) = name.findAll(file.readText()).map { it.groupValues[2] }.toSet()

    /** Placeholders per string or plural, e.g. "files_count" to {1}. */
    private fun placeholders(file: File): Map<String, Set<String>> {
        val text = file.readText()
        val blocks = Regex("""<(string|plurals) name="([a-z0-9_]+)"[^>]*>(.*?)</\1>""", RegexOption.DOT_MATCHES_ALL).findAll(text)
        return blocks.associate { m -> m.groupValues[2] to placeholder.findAll(m.groupValues[3]).map { it.groupValues[1] }.toSet() }
    }

    @Test
    fun `every English string has a German one`() {
        val en = names(res("values"))
        val de = names(res("values-de"))
        assertTrue("missing in values-de: ${en - de}", (en - de).isEmpty())
        assertTrue("only in values-de: ${de - en}", (de - en).isEmpty())
    }

    @Test
    fun `German strings use the same placeholders`() {
        val en = placeholders(res("values"))
        val de = placeholders(res("values-de"))
        val wrong = en.filter { (key, used) -> de[key] != null && de[key] != used }.keys
        assertTrue("placeholders differ: $wrong", wrong.isEmpty())
    }

    @Test
    fun `tests read the English strings`() {
        assertEquals("1 file", L10n.p(R.plurals.files_count, 1, 1))
        assertEquals("3 files", L10n.p(R.plurals.files_count, 3, 3))
        assertEquals("Moved Mario to the Trash.", L10n.s(R.string.files_moved_to_trash, "Mario"))
    }
}
