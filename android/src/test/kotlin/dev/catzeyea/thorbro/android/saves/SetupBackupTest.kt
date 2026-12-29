package dev.catzeyea.thorbro.android.saves

import dev.catzeyea.thorbro.android.files.StorageRoot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Setup backup (issue #54): same zip format as the PC app. */
class SetupBackupTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val internal get() = File(tmp.root, "emulated0").also { it.mkdirs() }
    private val backups get() = File(tmp.root, "setup-backups")

    private fun write(path: String, text: String) = File(internal, path).apply { parentFile!!.mkdirs(); writeText(text) }

    private fun storages() = listOf(StorageRoot("Internal storage", internal, false))

    @Test
    fun `candidates are the existing ES-DE folders (on by default) and emulator settings (off)`() {
        write("ES-DE/gamelists/switch/gamelist.xml", "<gl/>")
        write("ES-DE/collections/favorites.cfg", "x")
        write("Android/data/dev.eden.eden_emulator/files/config/qt-config.ini", "k=v")
        val found = SetupBackup.candidates(storages(), internal)
        assertEquals(
            listOf("esde-gamelists@" + found[0].id.substringAfter('@'), "esde-collections@" + found[0].id.substringAfter('@'), "emu-dev-eden-eden-emulator"),
            found.map { it.id },
        )
        assertEquals(listOf(true, true, false), found.map { it.defaultOn })
        assertTrue(found[0].size > 0)
    }

    @Test
    fun `thor paths use sdcard for internal storage`() {
        val f = File(internal, "ES-DE/gamelists")
        assertEquals("/sdcard/ES-DE/gamelists", SetupBackup.thorPath(f, internal))
        assertEquals(f, SetupBackup.localPath("/sdcard/ES-DE/gamelists", internal))
        assertEquals(File("/storage/ABCD-1234/ES-DE"), SetupBackup.localPath("/storage/ABCD-1234/ES-DE", internal))
        assertNull(SetupBackup.localPath("/data/local/tmp", internal))
        assertNull(SetupBackup.localPath("/sdcard/../etc", internal))
    }

    @Test
    fun `a path below Android data belongs to that package`() {
        assertEquals(
            SetupBackup.App("dev.eden.eden_emulator", "Eden"),
            SetupBackup.appFor("/sdcard/Android/data/dev.eden.eden_emulator/files/config"),
        )
        assertEquals(
            SetupBackup.App("com.example.other", "com.example.other"),
            SetupBackup.appFor("/storage/ABCD-1234/Android/data/com.example.other/files"),
        )
    }

    @Test
    fun `ES-DE folders belong to ES-DE, other paths to no app`() {
        val esde = SetupBackup.App(SetupBackup.ESDE_PACKAGE, "ES-DE")
        assertEquals(esde, SetupBackup.appFor("/sdcard/ES-DE/gamelists"))
        assertEquals(esde, SetupBackup.appFor("/storage/ABCD-1234/ES-DE/settings"))
        assertNull(SetupBackup.appFor("/sdcard/ROMs/switch"))
        assertNull(SetupBackup.appFor("/sdcard/Android/data"))
    }

    @Test
    fun `backup writes the PC format and restore brings files back after backing up the current state`() {
        write("ES-DE/gamelists/switch/gamelist.xml", "old list")
        write("ES-DE/gamelists/nes/gamelist.xml", "nes")
        val items = SetupBackup.candidates(storages(), internal)
        val zip = SetupBackup.backup(items, internal, backups, "9.9.9", time = 1_000_000)
        val archive = SetupBackup.read(zip)
        assertEquals(1, archive.manifest.format)
        assertEquals("9.9.9", archive.manifest.thorbro)
        assertEquals("/sdcard/ES-DE/gamelists", archive.manifest.items.single().path)
        val id = archive.manifest.items.single().id
        assertEquals(setOf("switch/gamelist.xml", "nes/gamelist.xml"), archive.files.filter { it.id == id }.map { it.rel }.toSet())

        // Something changes, a new file appears, then restore.
        write("ES-DE/gamelists/switch/gamelist.xml", "edited text")
        write("ES-DE/gamelists/extra/gamelist.xml", "only now")
        val preview = SetupBackup.preview(zip, internal).single()
        assertEquals(2, preview.files)
        assertEquals(1, preview.changed)
        assertEquals(1, preview.same)
        assertEquals(listOf("switch/gamelist.xml"), preview.changedExamples)

        val result = SetupBackup.restore(zip, internal, backups, "9.9.9", time = 2_000_000)
        assertEquals(2, result.written)
        assertEquals("old list", File(internal, "ES-DE/gamelists/switch/gamelist.xml").readText())
        assertEquals("only now", File(internal, "ES-DE/gamelists/extra/gamelist.xml").readText()) // nothing is deleted
        val safety = SetupBackup.read(result.safetyBackup!!)
        assertTrue(safety.files.any { it.rel == "switch/gamelist.xml" && it.size == "edited text".length.toLong() })
        assertEquals(2, SetupBackup.list(backups).size)
    }

    @Test
    fun `a file with the same size but other content counts as changed`() {
        write("ES-DE/settings/es_settings.xml", "value=0")
        write("ES-DE/settings/other.xml", "untouched")
        val zip = SetupBackup.backup(SetupBackup.candidates(storages(), internal), internal, backups, "1")
        write("ES-DE/settings/es_settings.xml", "value=1")
        val preview = SetupBackup.preview(zip, internal).single()
        assertEquals(0, preview.new)
        assertEquals(1, preview.changed)
        assertEquals(1, preview.same)
        assertEquals(listOf("es_settings.xml"), preview.changedExamples)
    }

    @Test
    fun `restoring only some folders leaves the others alone`() {
        write("ES-DE/gamelists/a.xml", "1")
        write("ES-DE/collections/c.cfg", "1")
        val zip = SetupBackup.backup(SetupBackup.candidates(storages(), internal), internal, backups, "1")
        write("ES-DE/gamelists/a.xml", "2")
        write("ES-DE/collections/c.cfg", "2")
        val only = SetupBackup.read(zip).manifest.items.first { it.id.startsWith("esde-collections") }.id
        SetupBackup.restore(zip, internal, backups, "1", ids = setOf(only))
        assertEquals("1", File(internal, "ES-DE/collections/c.cfg").readText())
        assertEquals("2", File(internal, "ES-DE/gamelists/a.xml").readText())
    }

    @Test
    fun `a backup with a path outside shared storage or an unsafe entry is refused`() {
        fun zipOf(manifestPath: String, entry: String): File {
            val f = File(tmp.root, "x-${manifestPath.hashCode()}-${entry.hashCode()}.zip")
            ZipOutputStream(f.outputStream()).use { z ->
                z.putNextEntry(ZipEntry("manifest.json"))
                z.write("""{"format":1,"created":"c","thorbro":"t","items":[{"id":"i","label":"L","path":"$manifestPath"}]}""".toByteArray())
                z.closeEntry()
                z.putNextEntry(ZipEntry(entry)); z.write("x".toByteArray()); z.closeEntry()
            }
            return f
        }
        assertTrue(runCatching { SetupBackup.preview(zipOf("/data/local/tmp", "i/a.txt"), internal) }.isFailure)
        assertTrue(runCatching { SetupBackup.read(zipOf("/sdcard/x", "i/../../evil.txt")) }.isFailure)
        assertTrue(runCatching { SetupBackup.read(File(tmp.root, "nothing.zip").also { it.writeText("no") }) }.isFailure)
    }

    @Test
    fun `an unreadable subfolder fails the backup and no zip stays`() {
        write("ES-DE/gamelists/switch/gamelist.xml", "list")
        write("ES-DE/gamelists/nes/gamelist.xml", "nes")
        val items = SetupBackup.candidates(storages(), internal)
        val locked = File(internal, "ES-DE/gamelists/nes")
        locked.setReadable(false, false)
        try {
            assumeFalse("permissions don't apply (root)", locked.canRead())

            val result = runCatching { SetupBackup.backup(items, internal, backups, "1") }

            assertTrue(result.exceptionOrNull() is IOException)
            assertEquals(emptyList<String>(), backups.list().orEmpty().toList())
        } finally {
            locked.setReadable(true, false)
        }
    }

    @Test
    fun `nothing ticked is an error and no half-written zip stays`() {
        assertTrue(runCatching { SetupBackup.backup(emptyList(), internal, backups, "1") }.isFailure)
        assertFalse(backups.listFiles().orEmpty().any { it.name.endsWith(".part") })
    }
}
