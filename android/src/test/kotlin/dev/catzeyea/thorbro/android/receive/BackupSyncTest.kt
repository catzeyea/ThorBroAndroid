package dev.catzeyea.thorbro.android.receive

import dev.catzeyea.thorbro.android.saves.SaveBackups
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BackupSyncTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val servers = mutableListOf<ReceiveServer>()

    @After
    fun stop() = servers.forEach { it.stop() }

    private fun backup(root: File, game: String = "Zelda", stamp: String = "2026-12-10_10-00-00", time: Long = 1000) {
        val dir = File(root, "$game/$stamp")
        File(dir, "save").mkdirs()
        File(dir, "save/slot1.dat").writeText("savedata")
        File(dir, "backup.json").writeText("""{"titleId":"0100","name":"$game","emulator":"dev.eden.eden_emulator","source":"/x","time":"$time","note":""}""")
    }

    private fun serve(root: File): Int {
        val server = ReceiveServer(tmp.newFolder(), "123456", "0", backupRoot = root)
        servers += server
        return server.start()
    }

    private fun call(port: Int, method: String, path: String, body: ByteArray? = null): Triple<Int, ByteArray, String?> {
        val c = URL("http://127.0.0.1:$port$path").openConnection() as HttpURLConnection
        c.requestMethod = method
        c.setRequestProperty("X-ThorBro-Code", "123456")
        if (body != null) {
            c.doOutput = true
            c.setFixedLengthStreamingMode(body.size)
            c.outputStream.use { it.write(body) }
        }
        val status = c.responseCode
        val bytes = (if (status < 400) c.inputStream else c.errorStream)?.readBytes() ?: ByteArray(0)
        return Triple(status, bytes, c.contentType)
    }

    @Test
    fun `backups are listed newest first with their details`() {
        val root = tmp.newFolder("b")
        backup(root, "Zelda", "2026-12-10_10-00-00", 1000)
        backup(root, "Mario", "2026-12-11_10-00-00", 2000)
        val items = BackupSync.list(root)
        assertEquals(listOf("Mario/2026-12-11_10-00-00", "Zelda/2026-12-10_10-00-00"), items.map { it.id })
        assertEquals("dev.eden.eden_emulator", items[0].emulator)
        assertTrue(items[0].bytes > 0)
        val (status, body, _) = call(serve(root), "GET", "/backups")
        assertEquals(200, status)
        assertTrue(body.decodeToString().contains("\"id\":\"Mario/2026-12-11_10-00-00\""))
    }

    @Test
    fun `a backup json with a wrong type only skips that backup`() {
        val root = tmp.newFolder("w")
        backup(root)
        for (field in listOf("name", "emulator", "titleId", "note", "time")) {
            backup(root, field, "2026-12-11_10-00-00")
            val fields = mutableMapOf("name" to "\"n\"", "emulator" to "\"e\"", "titleId" to "\"t\"", "note" to "\"\"", "time" to "\"2000\"")
            fields[field] = if (field == "note") "[]" else "{}"
            File(root, "$field/2026-12-11_10-00-00/backup.json").writeText(fields.entries.joinToString(",", "{", "}") { "\"${it.key}\":${it.value}" })
        }
        assertEquals(listOf("Zelda/2026-12-10_10-00-00"), BackupSync.list(root).map { it.id })
        assertEquals(200, call(serve(root), "GET", "/backups").first)
    }

    @Test
    fun `a half-transferred backup is neither listed nor indexed`() {
        val root = tmp.newFolder("p")
        backup(root, "Zelda", "2026-12-10_10-00-00", 1000)
        backup(root, "Zelda", "2026-12-11_10-00-00${SaveBackups.PART_SUFFIX}", 2000)
        assertEquals(listOf("Zelda/2026-12-10_10-00-00"), BackupSync.list(root).map { it.id })
        val indexed = SaveBackups(root).backupIndex().values.flatten()
        assertEquals(listOf(1000L), indexed.map { it.time })
    }

    @Test
    fun `a backup can be downloaded as a zip and added on another device`() {
        val from = tmp.newFolder("from")
        backup(from)
        val (status, zip, type) = call(serve(from), "GET", "/backups/zip?id=Zelda/2026-12-10_10-00-00")
        assertEquals(200, status)
        assertEquals("application/zip", type)

        val to = tmp.newFolder("to")
        val port = serve(to)
        val (put, answer, _) = call(port, "PUT", "/backups/zip?id=Zelda/2026-12-10_10-00-00", zip)
        assertEquals(201, put)
        assertTrue(answer.decodeToString().contains("Zelda/2026-12-10_10-00-00"))
        assertEquals("savedata", File(to, "Zelda/2026-12-10_10-00-00/save/slot1.dat").readText())
        // the same backup again: nothing changes
        assertEquals(409, call(port, "PUT", "/backups/zip?id=Zelda/2026-12-10_10-00-00", zip).first)
        assertTrue(to.walkTopDown().none { it.name.endsWith(".thorbro-part") })
    }

    @Test
    fun `a zip that is not a backup or escapes its folder is refused`() {
        val root = tmp.newFolder("r")
        fun zipOf(vararg entries: Pair<String, String>): File {
            val f = tmp.newFile()
            ZipOutputStream(f.outputStream()).use { z -> entries.forEach { (n, t) -> z.putNextEntry(ZipEntry(n)); z.write(t.toByteArray()); z.closeEntry() } }
            return f
        }
        assertTrue(BackupSync.import(root, "G/s", zipOf("readme.txt" to "x")) is BackupSync.Import.Rejected)
        assertTrue(BackupSync.import(root, "G/s", zipOf("../evil.txt" to "x")) is BackupSync.Import.Rejected)
        assertFalse(File(root, "evil.txt").exists() || File(root.parentFile, "evil.txt").exists())
        assertTrue(BackupSync.import(root, "G/s", tmp.newFile().also { it.writeText("not a zip") }) is BackupSync.Import.Rejected)
        assertTrue(root.walkTopDown().none { it.isFile && it.name != SaveBackups.NOMEDIA })
    }

    @Test
    fun `ids cannot leave the backup folder`() {
        assertNull(BackupSync.parseId("../x"))
        assertNull(BackupSync.parseId("a/../b"))
        assertNull(BackupSync.parseId("a"))
        assertNull(BackupSync.parseId("a/b/c"))
        assertEquals("a" to "b", BackupSync.parseId("a/b"))
        assertEquals(404, call(serve(tmp.newFolder("x")), "GET", "/backups/zip?id=../etc").first)
    }
}
