package dev.catzeyea.thorbro.android.saves

import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import dev.catzeyea.thorbro.android.files.FileNames
import dev.catzeyea.thorbro.android.files.StorageRoot
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Back up and restore the Thor's setup (issue #54): ES-DE gamelists, favorites, collections, settings
 * and custom systems, plus the settings folders of installed emulators the user ticks. Saves are not
 * part of it (they have their own backups); covers and videos are not either.
 *
 * Compatible with the PC app (ThorBro `src/saves/setup.rs`, same format 1): one zip with
 * `manifest.json` (`format`, `created`, `thorbro`, `items[] {id, label, path}`) and every folder
 * below `<id>/`. The paths in the manifest are the Thor's own paths (`/sdcard/...` for internal
 * storage, `/storage/<volume>/...` for a card), so a backup made by either app restores with the
 * other. Item ids are the PC app's (`esde-<key>@sdcard`, `emu-<package>`).
 *
 * Restore: a preview first (new / changed / same files per folder, nothing changes), then a backup of
 * the current state of exactly the folders that are restored, then a merge: files from the archive
 * replace files with the same name, files only on the Thor stay. Nothing is ever deleted.
 */
object SetupBackup {

    const val MANIFEST = "manifest.json"
    const val FORMAT = 1
    const val PREFIX = "ThorBro-setup"

    data class Candidate(val id: String, val label: String, val path: File, val defaultOn: Boolean, val size: Long)

    data class Item(val id: String, val label: String, val path: String)

    data class Manifest(val format: Int, val created: String, val thorbro: String, val items: List<Item>)

    /** One file of an archive: item id, path inside the item, size, CRC32 of the content. */
    data class ArchiveFile(val id: String, val rel: String, val size: Long, val crc: Long)

    data class Archive(val manifest: Manifest, val files: List<ArchiveFile>)

    data class ItemPreview(
        val item: Item,
        val files: Int,
        val new: Int,
        val changed: Int,
        val same: Int,
        val changedExamples: List<String>,
        /** The storage this folder lived on isn't there (SD card removed?): skipped. */
        val missingRoot: Boolean,
    )

    data class RestoreResult(val written: Int, val skipped: List<String>, val safetyBackup: File?)

    // ES-DE folders below a storage root: key, label, relative path.
    private val ESDE_ITEMS = listOf(
        Triple("gamelists", "ES-DE gamelists and favorites", "ES-DE/gamelists"),
        Triple("collections", "ES-DE custom collections", "ES-DE/collections"),
        Triple("settings", "ES-DE settings", "ES-DE/settings"),
        Triple("custom_systems", "ES-DE custom systems", "ES-DE/custom_systems"),
    )

    // Emulator settings folders, relative to Android/data/<package>: package, name, subfolder.
    private val EMULATOR_ITEMS = listOf(
        Triple("dev.eden.eden_emulator", "Eden", "files/config"),
        Triple("dev.igawa6.edenduo", "Eden Duo", "files/config"),
        Triple("org.citron.citron_emu", "Citron", "files/config"),
        Triple("org.sudachi.sudachi_emu", "Sudachi", "files/config"),
        Triple("org.yuzu.yuzu_emu", "yuzu", "files/config"),
        Triple("org.azahar_emu.azahar", "Azahar", "files/config"),
        Triple("org.dolphinemu.dolphinemu", "Dolphin", "files/Config"),
        Triple("xyz.aethersx2.android", "AetherSX2 / NetherSX2", "files/inis"),
        Triple("info.cemu.cemu", "Cemu", "files/settings"),
    )

    const val ESDE_PACKAGE = "org.es_de.frontend"

    /** An app that may rewrite restored files when it is closed; [name] is what the user knows it as. */
    data class App(val packageName: String, val name: String)

    /**
     * The app a manifest path belongs to: `<package>` for anything below `Android/data/<package>/`,
     * ES-DE for its folders, else null.
     */
    fun appFor(path: String): App? {
        val parts = path.split('/').filter { it.isNotEmpty() }
        val data = (0 until parts.size - 2).firstOrNull { parts[it] == "Android" && parts[it + 1] == "data" }
        if (data != null) {
            val pkg = parts[data + 2]
            return App(pkg, EMULATOR_ITEMS.firstOrNull { it.first == pkg }?.second ?: pkg)
        }
        return if ("ES-DE" in parts) App(ESDE_PACKAGE, "ES-DE") else null
    }

    private fun slug(path: String)= path.map { if (it.isLetterOrDigit() && it.code < 128) it.lowercaseChar() else '-' }.joinToString("").trim('-')

    /** The Thor-style path of [file]: `/sdcard/...` inside [internal], else its real path. */
    fun thorPath(file: File, internal: File): String =
        if (FileNames.isInside(internal, file)) "/sdcard" + file.absoluteFile.normalize().path.removePrefix(internal.absoluteFile.normalize().path)
        else file.absoluteFile.normalize().path

    /** The local folder for a manifest path, or null if it isn't on shared storage (never restored). */
    fun localPath(thor: String, internal: File): File? {
        if (thor.split('/').any { it == ".." }) return null
        return when {
            thor == "/sdcard" -> internal
            thor.startsWith("/sdcard/") -> File(internal, thor.removePrefix("/sdcard/"))
            thor.startsWith("/storage/") -> File(thor)
            else -> null
        }
    }

    /**
     * The folders that exist on this device and could go into a backup, with their size. ES-DE is
     * ticked by default, emulator settings are not. Only reads.
     */
    fun candidates(storages: List<StorageRoot>, internal: File): List<Candidate> {
        val found = mutableListOf<Candidate>()
        for (storage in storages) {
            val rootId = slug(thorPath(storage.root, internal))
            for ((key, label, rel) in ESDE_ITEMS) {
                val dir = File(storage.root, rel)
                if (dir.isDirectory) found += Candidate("esde-$key@$rootId", "$label (${storage.label})", dir, true, folderSize(dir))
            }
        }
        for ((pkg, name, rel) in EMULATOR_ITEMS) {
            val dir = File(internal, "Android/data/$pkg/$rel")
            if (dir.isDirectory) found += Candidate("emu-${slug(pkg)}", "$name settings", dir, false, folderSize(dir))
        }
        return found
    }

    private fun folderSize(dir: File) = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    /** Writes the chosen [items] into a new zip in [dir]; returns it. Written as `.part` and renamed when complete. */
    fun backup(items: List<Candidate>, internal: File, dir: File, version: String, time: Long = System.currentTimeMillis(), prefix: String = PREFIX): File {
        if (items.isEmpty()) throw IOException(L10n.s(R.string.sb_nothing_ticked))
        dir.mkdirs()
        val stamp = SimpleDateFormat("yyyy-MM-dd_HHmmss", Locale.ROOT).format(Date(time))
        var out = File(dir, "$prefix-$stamp.zip")
        var n = 2
        while (out.exists()) out = File(dir, "$prefix-$stamp.${n++}.zip")
        val part = File(dir, out.name + ".part")
        val manifest = JsonObject(
            mapOf(
                "format" to JsonPrimitive(FORMAT),
                "created" to JsonPrimitive(stamp),
                "thorbro" to JsonPrimitive(version),
                "items" to JsonArray(
                    items.map {
                        JsonObject(mapOf("id" to JsonPrimitive(it.id), "label" to JsonPrimitive(it.label), "path" to JsonPrimitive(thorPath(it.path, internal))))
                    },
                ),
            ),
        )
        try {
            ZipOutputStream(part.outputStream().buffered()).use { zip ->
                zip.putNextEntry(ZipEntry(MANIFEST))
                zip.write(manifest.toString().toByteArray())
                zip.closeEntry()
                for (item in items) {
                    // A folder that can't be listed fails the backup instead of being left out (issue #213).
                    for (file in item.path.walkTopDown().onFail { _, e -> throw e }.filter { it.isFile }) {
                        zip.putNextEntry(ZipEntry("${item.id}/${file.relativeTo(item.path).path.replace('\\', '/')}"))
                        file.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
                }
            }
            Files.move(part.toPath(), out.toPath())
        } finally {
            part.delete()
        }
        return out
    }

    /** Existing backups in [dir], newest first. */
    fun list(dir: File): List<File> =
        dir.listFiles { f -> f.isFile && f.name.endsWith(".zip") }.orEmpty().sortedWith(compareByDescending<File> { it.lastModified() }.thenByDescending { it.name })

    /** Reads manifest and file list of [archive]. Fails on a missing manifest or an unsafe path. */
    fun read(archive: File): Archive {
        try {
            ZipFile(archive).use { zip ->
                val entry = zip.getEntry(MANIFEST) ?: throw IOException(L10n.s(R.string.sb_not_backup_manifest))
                val json = Json.parseToJsonElement(zip.getInputStream(entry).readBytes().toString(Charsets.UTF_8)).jsonObject
                val items = json["items"]?.jsonArray?.map {
                    val o = it.jsonObject
                    Item(o["id"]!!.jsonPrimitive.content, o["label"]?.jsonPrimitive?.content.orEmpty(), o["path"]!!.jsonPrimitive.content)
                } ?: throw IOException(L10n.s(R.string.sb_broken_manifest))
                val manifest = Manifest(json["format"]?.jsonPrimitive?.int ?: 0, json["created"]?.jsonPrimitive?.content.orEmpty(), json["thorbro"]?.jsonPrimitive?.content.orEmpty(), items)
                val files = mutableListOf<ArchiveFile>()
                for (e in zip.entries()) {
                    if (e.isDirectory || e.name == MANIFEST) continue
                    if (e.name.startsWith("/") || e.name.replace('\\', '/').split('/').any { it == ".." }) throw IOException("The backup contains an unsafe path: ${e.name}")
                    val (id, rest) = e.name.split('/', limit = 2).takeIf { it.size == 2 } ?: continue
                    files += ArchiveFile(id, rest, e.size, e.crc)
                }
                return Archive(manifest, files)
            }
        } catch (e: IOException) {
            throw e
        } catch (e: Exception) {
            throw IOException(L10n.s(R.string.sb_not_backup, e.message))
        }
    }

    private fun rootMissing(local: File, internal: File): Boolean {
        val root = if (FileNames.isInside(internal, local)) internal else File("/" + local.absoluteFile.path.trimStart('/').split('/').take(2).joinToString("/"))
        return !root.isDirectory
    }

    private fun crc32(file: File): Long {
        val crc = CRC32()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        file.inputStream().use { input ->
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                crc.update(buffer, 0, n)
            }
        }
        return crc.value
    }

    /** What a restore would do, per folder. Reads only. */
    fun preview(archive: File, internal: File): List<ItemPreview> {
        val read = read(archive)
        return read.manifest.items.map { item ->
            val local = localPath(item.path, internal) ?: throw IOException(L10n.s(R.string.sb_outside, item.path))
            val missing = rootMissing(local, internal)
            val files = read.files.filter { it.id == item.id }
            var new = 0
            var changed = 0
            var same = 0
            val examples = mutableListOf<String>()
            for (f in files) {
                val have = File(local, f.rel)
                when {
                    missing || !have.isFile -> new++
                    // The CRC is only computed when the size can't tell the files apart.
                    have.length() != f.size || crc32(have) != f.crc -> { changed++; if (examples.size < 8) examples += f.rel }
                    else -> same++
                }
            }
            ItemPreview(item, files.size, new, changed, same, examples, missing)
        }
    }

    /**
     * Restores the folders [ids] of [archive] (all when null). First a backup of what is on the device
     * now in exactly those folders (into [backupDir], prefix `before-restore`), then the merge. A folder
     * whose storage is missing is skipped and reported.
     */
    fun restore(archive: File, internal: File, backupDir: File, version: String, ids: Set<String>? = null, time: Long = System.currentTimeMillis()): RestoreResult {
        val read = read(archive)
        val chosen = read.manifest.items.filter { ids == null || it.id in ids }
        val skipped = mutableListOf<String>()
        val targets = mutableListOf<Pair<Item, File>>()
        for (item in chosen) {
            val local = localPath(item.path, internal) ?: throw IOException(L10n.s(R.string.sb_outside, item.path))
            if (rootMissing(local, internal)) skipped += L10n.s(R.string.sb_storage_not_found, item.label) else targets += item to local
        }
        val current = targets.filter { it.second.isDirectory }.map { (item, local) -> Candidate(item.id, item.label, local, false, 0) }
        val safety = if (current.isNotEmpty()) backup(current, internal, backupDir, version, time, "$PREFIX-before-restore") else null
        var written = 0
        ZipFile(archive).use { zip ->
            for ((item, local) in targets) {
                for (f in read.files.filter { it.id == item.id }) {
                    val target = File(local, f.rel)
                    if (!FileNames.isInside(local, target)) { skipped += L10n.s(R.string.sb_unsafe_path, f.rel); continue }
                    val entry = zip.getEntry("${item.id}/${f.rel}") ?: continue
                    target.parentFile?.mkdirs()
                    val part = File(target.parentFile, target.name + ".thorbro-part")
                    try {
                        zip.getInputStream(entry).use { input -> part.outputStream().use { input.copyTo(it) } }
                        Files.move(part.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
                        written++
                    } catch (e: IOException) {
                        skipped += "${f.rel}: ${e.message}"
                    } finally {
                        part.delete()
                    }
                }
            }
        }
        return RestoreResult(written, skipped, safety)
    }
}
