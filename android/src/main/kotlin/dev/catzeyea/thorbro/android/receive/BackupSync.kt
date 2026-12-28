package dev.catzeyea.thorbro.android.receive

import dev.catzeyea.thorbro.android.saves.SaveBackups
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * Save backups to and from the PC (issue #69). The PC lists the backups in `ThorBro/SaveBackups`,
 * downloads one as a zip, and uploads a zip (a backup folder as ThorBro on the PC wrote it) to add
 * as a new backup. An imported backup only lands in the backup folder: nothing live is overwritten.
 * To use it, restore it in the Saves tab, which backs up the current save first.
 *
 * A backup id is `<game folder>/<stamp folder>`, the two folder names below the backup root.
 */
object BackupSync {

    data class Item(val id: String, val game: String, val name: String, val emulator: String, val titleId: String, val time: Long, val bytes: Long, val note: String)

    /** All backups under [root] that have a readable backup.json and a save folder, newest first. */
    fun list(root: File): List<Item> {
        val items = mutableListOf<Item>()
        for (game in root.listFiles().orEmpty().filter { it.isDirectory }) {
            for (dir in game.listFiles().orEmpty().filter { it.isDirectory && !it.name.endsWith(SaveBackups.PART_SUFFIX) }) {
                val meta = runCatching { Json.parseToJsonElement(File(dir, SaveBackups.META).readText()).jsonObject }.getOrNull() ?: continue
                if (!File(dir, SaveBackups.SAVE_DIR).isDirectory) continue
                // jsonPrimitive throws on an object or array: skip only this backup
                items += runCatching {
                    Item(
                        id = "${game.name}/${dir.name}", game = game.name,
                        name = meta["name"]?.jsonPrimitive?.content.orEmpty(),
                        emulator = meta["emulator"]?.jsonPrimitive?.content.orEmpty(),
                        titleId = meta["titleId"]?.jsonPrimitive?.content.orEmpty(),
                        time = meta["time"]?.jsonPrimitive?.content?.toLongOrNull() ?: return@runCatching null,
                        bytes = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() },
                        note = meta["note"]?.jsonPrimitive?.content.orEmpty(),
                    )
                }.getOrNull() ?: continue
            }
        }
        return items.sortedByDescending { it.time }
    }

    /** The two folder names of [id], or null when it is not `<game>/<stamp>` or tries to leave the root. */
    fun parseId(id: String?): Pair<String, String>? {
        val parts = id?.split('/') ?: return null
        if (parts.size != 2) return null
        if (parts.any { it.isBlank() || it == "." || it == ".." || '\\' in it || it.any { c -> c.code < 32 } || it.length > 200 }) return null
        return parts[0] to parts[1]
    }

    /** The backup folder of [id], or null if invalid or missing. */
    fun find(root: File, id: String?): File? {
        val (game, stamp) = parseId(id) ?: return null
        return File(File(root, game), stamp).takeIf { it.isDirectory }
    }

    /** Writes the backup folder [dir] as a zip into [target] (paths inside: `backup.json`, `save/...`, `extdata/...`). */
    fun zip(dir: File, target: File) {
        ZipOutputStream(target.outputStream().buffered()).use { zip ->
            for (file in dir.walkTopDown().filter { it.isFile }) {
                zip.putNextEntry(ZipEntry(file.relativeTo(dir).path.replace('\\', '/')))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    sealed interface Import {
        data class Added(val id: String) : Import
        data object AlreadyThere : Import
        data class Rejected(val why: String) : Import
    }

    /**
     * Adds the zip [zipFile] as backup [id]. Refused when the id exists (it is the same backup), the zip
     * has entries outside the folder, has no `backup.json` or `save/`, or the backup.json can't be read.
     * Extracted into a temporary folder and moved into place when complete.
     */
    fun import(root: File, id: String?, zipFile: File): Import {
        val (game, stamp) = parseId(id) ?: return Import.Rejected("Invalid id")
        SaveBackups.ensureNoMedia(root)
        val target = File(File(root, game), stamp)
        if (target.exists()) return Import.AlreadyThere
        val temp = File(File(root, game), stamp + SaveBackups.PART_SUFFIX)
        temp.deleteRecursively()
        try {
            ZipFile(zipFile).use { zip ->
                val base = temp.canonicalFile
                for (entry in zip.entries().asSequence()) {
                    val out = File(base, entry.name).canonicalFile
                    if (out.path != base.path && !out.path.startsWith(base.path + File.separator)) return Import.Rejected("Unsafe path in the zip")
                    if (entry.isDirectory) {
                        out.mkdirs()
                    } else {
                        out.parentFile?.mkdirs()
                        zip.getInputStream(entry).use { input -> out.outputStream().use { input.copyTo(it) } }
                    }
                }
            }
            val ok = File(temp, SaveBackups.SAVE_DIR).isDirectory &&
                runCatching { Json.parseToJsonElement(File(temp, SaveBackups.META).readText()).jsonObject["time"]?.jsonPrimitive?.content?.toLongOrNull() }.getOrNull() != null
            if (!ok) return Import.Rejected("Not a ThorBro backup (backup.json or save/ missing)")
            if (!temp.renameTo(target)) return Import.Rejected("Can't save the backup")
            return Import.Added("$game/$stamp")
        } catch (e: IOException) {
            if (ReceiveServer.isNoSpace(e)) throw e // not the zip's fault, the server reports it
            return Import.Rejected("Not a readable zip")
        } finally {
            temp.deleteRecursively()
        }
    }
}
