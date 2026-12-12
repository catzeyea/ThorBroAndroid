package dev.catzeyea.thorbro.android.files

import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/** What the Trash knows about one item: written to `info/<name>.json` before the item is moved. */
data class TrashInfo(
    /** The original name (the item in `files/` may carry a counter). */
    val name: String,
    /** The original absolute path. */
    val origin: String,
    val deletedAt: Long,
    val size: Long,
    val isDir: Boolean,
)

/** One item in `ThorBro/trash/files/` of [storageRoot]. [info] null = origin unknown (no or unreadable json). */
data class TrashItem(val storageRoot: File, val file: File, val info: TrashInfo?, val infoFile: File?) {
    val isDir: Boolean get() = info?.isDir ?: file.isDirectory
}

/**
 * The Trash: one per storage, `<storage>/ThorBro/trash/files/` (the items) and `info/<name>.json`.
 *
 * - Move to Trash: `info/<name>.json.tmp` is written and synced, renamed to `.json`, then the item
 *   is renamed into `files/` (same file system only, checked with [sameFs]; never a copy).
 * - Restore: the item is moved out first, then its json is deleted.
 * - Loading ([list]): leftover `*.json.tmp` and a json whose item is gone are deleted (and [log]ged).
 *   An item without a json is never removed automatically ("origin unknown").
 * - Empty: the only real delete of the app. Deletes only the listed items inside `files/` and their
 *   json; links are removed, never followed; nothing happens if a Trash folder is a link.
 * - Name clashes get a counter (`a (2).txt`). Nothing is ever overwritten.
 * - All operations run one after another under one lock for the whole app.
 */
class Trash(
    private val sameFs: (File, File) -> Boolean,
    private val log: (storageRoot: File, message: String) -> Unit = { _, _ -> },
    private val clock: () -> Long = System::currentTimeMillis,
    /** Renames without replacing (tests inject failures here). */
    private val move: (File, File) -> Unit = { from, to -> Files.move(from.toPath(), to.toPath()) },
) {
    companion object {
        const val DIR = "ThorBro/trash"
        const val FILES = "files"
        const val INFO = "info"
        const val JSON = ".json"
        const val TMP = ".json.tmp"
        private val LOCK = Any()
        private val json = Json { ignoreUnknownKeys = true }

        fun trashDir(storageRoot: File) = File(storageRoot, DIR)

        /** True if [file] is a symbolic link (not followed). */
        private fun isLink(file: File) = Files.isSymbolicLink(file.toPath())

        private fun existsNoFollow(file: File) = Files.exists(file.toPath(), LinkOption.NOFOLLOW_LINKS)
    }

    sealed interface Result {
        data class Trashed(val item: TrashItem) : Result
        data class Restored(val to: File) : Result

        /** Restore can't go to the saved origin: the user picks a folder ([restoreTo]). */
        data class NeedsLocation(val item: TrashItem, val reason: String) : Result
        data class Refused(val file: File, val reason: String) : Result
        data class Failed(val file: File, val reason: String) : Result
    }

    data class Emptied(val deleted: Int, val problems: List<String>)

    private class Dirs(val trash: File, val files: File, val info: File)

    /**
     * The Trash folders of [storageRoot] if they are safe to use: `ThorBro`, `ThorBro/trash`,
     * `files` and `info` are real folders, not links. [create]: make missing ones (Move to Trash).
     */
    private fun dirs(storageRoot: File, create: Boolean): Dirs? {
        val thorbro = File(storageRoot, Protection.THORBRO)
        val trash = trashDir(storageRoot)
        val d = Dirs(trash, File(trash, FILES), File(trash, INFO))
        val chain = listOf(thorbro, d.trash, d.files, d.info)
        for (dir in chain) {
            if (isLink(dir)) return null
            if (!dir.exists()) {
                if (!create) return null
                if (!dir.mkdir() && !dir.isDirectory) return null
                if (dir == d.trash) runCatching { File(dir, ".nomedia").createNewFile() }
            }
            if (!dir.isDirectory || isLink(dir)) return null
        }
        return d
    }

    // --- Move to Trash -----------------------------------------------------------------------------

    /**
     * Moves [item] into the Trash of its storage. [createdByBatch]: the move log proves the app
     * created exactly this path (undo of a copy); then items directly in `ROMs/` may go too.
     */
    fun moveIn(item: File, roots: List<File>, createdByBatch: Boolean = false): Result = synchronized(LOCK) {
        Protection.trashRefusal(item, roots, createdByBatch)?.let { return Result.Refused(item, it) }
        if (!existsNoFollow(item)) return Result.Refused(item, L10n.s(R.string.trash_r_gone))
        val root = Protection.rootOf(item, roots) ?: return Result.Refused(item, L10n.s(R.string.trash_r_unknown_storage))
        if (FileNames.isInside(trashDir(root), item)) return Result.Refused(item, L10n.s(R.string.trash_r_is_trash))
        if (FileNames.isInside(item, trashDir(root))) return Result.Refused(item, L10n.s(R.string.trash_r_holds_trash))
        val d = dirs(root, create = true) ?: return Result.Failed(item, L10n.s(R.string.trash_r_unusable))
        if (!sameFs(item, d.files)) return Result.Refused(item, L10n.s(R.string.trash_r_other_fs))
        val isDir = item.isDirectory && !isLink(item)
        val name = FileNames.keepBoth(item.name, isDir) { n ->
            File(d.files, n).exists() || File(d.info, n + JSON).exists() || File(d.info, n + TMP).exists()
        }
        val size = if (isLink(item)) 0L else Transfer.sizeOf(item).bytes
        val info = TrashInfo(item.name, item.absoluteFile.normalize().path, clock(), size, isDir)
        val tmp = File(d.info, name + TMP)
        val jsonFile = File(d.info, name + JSON)
        val target = File(d.files, name)
        try {
            FileOutputStream(tmp).use { out ->
                out.write(encode(info).toByteArray())
                out.fd.sync()
            }
            move(tmp, jsonFile)
        } catch (e: IOException) {
            tmp.delete()
            return Result.Failed(item, L10n.s(R.string.trash_r_cant_write, e.message ?: L10n.s(R.string.trash_r_io)))
        }
        return try {
            move(item, target)
            Result.Trashed(TrashItem(root, target, info, jsonFile))
        } catch (e: IOException) {
            jsonFile.delete()
            Result.Failed(item, e.message ?: L10n.s(R.string.trash_r_io))
        }
    }

    // --- Listing and cleanup -----------------------------------------------------------------------

    /**
     * Items in the Trash of every storage in [roots], newest first. Cleans up on the way: leftover
     * `*.json.tmp` and json files without their item are deleted. A storage whose Trash can't be
     * listed (card pulled, folder is a link) is skipped untouched.
     */
    fun list(roots: List<File>): List<TrashItem> = synchronized(LOCK) {
        roots.flatMap { listOne(it) }.sortedByDescending { it.info?.deletedAt ?: it.file.lastModified() }
    }

    private fun listOne(root: File): List<TrashItem> {
        val d = dirs(root, create = false) ?: return emptyList()
        // Only judge "item missing" if both folders can really be listed right now.
        val names = d.files.list()?.toSet() ?: return emptyList()
        val infos = d.info.list() ?: return emptyList()
        for (n in infos) {
            val f = File(d.info, n)
            when {
                n.endsWith(TMP) -> if (f.delete()) log(root, "Trash: removed leftover ${f.path}")
                n.endsWith(JSON) && n.removeSuffix(JSON) !in names && !existsNoFollow(File(d.files, n.removeSuffix(JSON))) ->
                    if (f.delete()) log(root, "Trash: removed ${f.path} (its item is gone)")
            }
        }
        return names.sorted().map { n ->
            val file = File(d.files, n)
            val infoFile = File(d.info, n + JSON).takeIf { it.isFile }
            val info = infoFile?.let { runCatching { decode(it.readText()) }.getOrNull() }
            TrashItem(root, file, info, infoFile)
        }
    }

    // --- Restore -----------------------------------------------------------------------------------

    /**
     * Puts [item] back where it came from. A missing original folder is created again. If the saved
     * origin can't be used (unknown, `..`, Android/ or ThorBro/, another storage, a file where a
     * folder should be), the result is [Result.NeedsLocation].
     */
    fun restore(item: TrashItem, roots: List<File>): Result = synchronized(LOCK) {
        val info = item.info ?: return Result.NeedsLocation(item, L10n.s(R.string.trash_r_origin_unknown))
        if (item.storageRoot !in roots) return Result.Refused(item.file, L10n.s(R.string.trash_r_not_inserted))
        Protection.restoreRefusal(info.origin, item.storageRoot, roots)?.let { return Result.NeedsLocation(item, it) }
        val origin = File(info.origin)
        val parent = origin.parentFile ?: return Result.NeedsLocation(item, L10n.s(R.string.trash_r_invalid_origin))
        // Walk down from the storage root: every existing step must be a real folder.
        var step: File? = parent
        val chain = ArrayDeque<File>()
        while (step != null && step != item.storageRoot) {
            chain.addFirst(step)
            step = step.parentFile
        }
        for (dir in chain) {
            if (isLink(dir)) return Result.NeedsLocation(item, L10n.s(R.string.trash_r_link_now, dir.name))
            if (dir.exists() && !dir.isDirectory) return Result.NeedsLocation(item, L10n.s(R.string.trash_r_file_now, dir.name))
        }
        try {
            Files.createDirectories(parent.toPath())
        } catch (e: IOException) {
            return Result.NeedsLocation(item, L10n.s(R.string.trash_r_cant_create, parent.name))
        }
        return moveOut(item, parent, origin.name)
    }

    /** Restores [item] into [folder] (chosen by the user). Same storage only (a rename). */
    fun restoreTo(item: TrashItem, folder: File, roots: List<File>): Result = synchronized(LOCK) {
        if (item.storageRoot !in roots) return Result.Refused(item.file, L10n.s(R.string.trash_r_not_inserted))
        Protection.pasteRefusal(folder, roots)?.let { return Result.Refused(item.file, it) }
        if (FileNames.isInside(trashDir(item.storageRoot), folder)) return Result.Refused(item.file, L10n.s(R.string.trash_r_not_into))
        if (!folder.isDirectory || isLink(folder)) return Result.Refused(item.file, L10n.s(R.string.trash_r_not_folder))
        if (!sameFs(item.file, folder)) return Result.Refused(item.file, L10n.s(R.string.trash_r_same_storage))
        return moveOut(item, folder, item.info?.name ?: item.file.name)
    }

    private fun moveOut(item: TrashItem, folder: File, name: String): Result {
        if (!existsNoFollow(item.file)) return Result.Failed(item.file, L10n.s(R.string.trash_r_not_in_trash_now))
        if (!sameFs(item.file, folder)) return Result.NeedsLocation(item, L10n.s(R.string.trash_r_orig_other_fs))
        val free = FileNames.keepBoth(name, item.isDir) { File(folder, it).exists() }
        val target = File(folder, free)
        return try {
            move(item.file, target)
            item.infoFile?.delete()
            Result.Restored(target)
        } catch (e: IOException) {
            Result.Failed(item.file, e.message ?: L10n.s(R.string.trash_r_io))
        }
    }

    // --- Empty -------------------------------------------------------------------------------------

    /**
     * Deletes exactly the [items] shown in the confirmation (things trashed later stay). Every item
     * must still sit directly in `files/` of a safe Trash; folders are walked without following links
     * and every deleted path is checked to be inside `files/`.
     */
    fun empty(items: List<TrashItem>, roots: List<File>): Emptied = synchronized(LOCK) {
        var deleted = 0
        val problems = mutableListOf<String>()
        for (item in items) {
            if (item.storageRoot !in roots) {
                problems += L10n.s(R.string.trash_p_not_inserted, item.file.name)
                continue
            }
            val d = dirs(item.storageRoot, create = false)
            if (d == null) {
                problems += L10n.s(R.string.trash_p_unusable, item.file.name)
                continue
            }
            val filesPath = d.files.toPath().toAbsolutePath().normalize()
            val path = item.file.toPath().toAbsolutePath().normalize()
            if (path.parent != filesPath || (item.infoFile != null && item.infoFile.parentFile?.absoluteFile?.normalize() != d.info.absoluteFile.normalize())) {
                problems += L10n.s(R.string.trash_p_not_in, item.file.name)
                continue
            }
            try {
                if (existsNoFollow(item.file)) deleteTree(path, filesPath)
                item.infoFile?.let { Files.deleteIfExists(it.toPath()) }
                deleted++
                log(item.storageRoot, "Trash: deleted ${item.file.path}")
            } catch (e: IOException) {
                problems += "${item.file.name}: ${e.message ?: L10n.s(R.string.trash_r_io)}"
            }
        }
        Emptied(deleted, problems)
    }

    /** Deletes [start] and, for a real folder, everything in it; links are deleted, not followed. */
    private fun deleteTree(start: Path, inside: Path) {
        fun delete(p: Path) {
            val n = p.toAbsolutePath().normalize()
            if (!n.startsWith(inside) || n == inside) throw IOException("Outside the Trash: $n")
            Files.delete(p)
        }
        Files.walkFileTree(start, object : SimpleFileVisitor<Path>() {
            override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                delete(file)
                return FileVisitResult.CONTINUE
            }

            override fun postVisitDirectory(dir: Path, exc: IOException?): FileVisitResult {
                if (exc != null) throw exc
                delete(dir)
                return FileVisitResult.CONTINUE
            }
        })
    }

    // --- json --------------------------------------------------------------------------------------

    fun encode(info: TrashInfo): String = JsonObject(
        mapOf(
            "name" to JsonPrimitive(info.name),
            "origin" to JsonPrimitive(info.origin),
            "deletedAt" to JsonPrimitive(info.deletedAt),
            "size" to JsonPrimitive(info.size),
            "isDir" to JsonPrimitive(info.isDir),
        ),
    ).toString()

    fun decode(text: String): TrashInfo? {
        val o = json.parseToJsonElement(text).jsonObject
        val name = o["name"]?.jsonPrimitive?.content ?: return null
        val origin = o["origin"]?.jsonPrimitive?.content ?: return null
        return TrashInfo(
            name,
            origin,
            o["deletedAt"]?.jsonPrimitive?.longOrNull ?: 0L,
            o["size"]?.jsonPrimitive?.longOrNull ?: 0L,
            o["isDir"]?.jsonPrimitive?.booleanOrNull ?: false,
        )
    }
}
