package dev.catzeyea.thorbro.android.device

import android.system.Os
import java.io.File

/**
 * Same file system = a rename instead of copy, check, delete. Decided by `st_dev` (Os.stat), not by
 * the storage root: on the Thor `Android/data` and `Android/obb` are their own file system inside
 * internal storage (measured: internal 92, Android/data 65038, SD card 173).
 */
object FileSystems {

    /** The device number of [file], or null if it can't be read. */
    fun deviceOf(file: File): Long? = runCatching { Os.stat(file.path).st_dev }.getOrNull()

    fun same(a: File, b: File): Boolean = same(a, b, ::deviceOf)

    /**
     * True only if both paths are known to be on one file system. A path that does not exist yet
     * (a target folder) counts with its nearest existing parent. Unknown = false (copy, the safe way).
     */
    fun same(a: File, b: File, device: (File) -> Long?): Boolean {
        val da = existing(a)?.let(device) ?: return false
        val db = existing(b)?.let(device) ?: return false
        return da == db
    }

    private fun existing(file: File): File? {
        var f: File? = file.absoluteFile
        while (f != null && !f.exists()) f = f.parentFile
        return f
    }

    /**
     * True if [path] is on a FAT32 (vfat) card, where files must stay below 4 GiB. [mounts]: the text
     * of /proc/mounts. Cards are mounted as `/mnt/media_rw/<id>` (real type) and shown to apps as
     * `/storage/<id>` (fuse).
     */
    fun isFat32(path: File, mounts: String): Boolean {
        val parts = path.absoluteFile.path.split('/').filter { it.isNotEmpty() }
        if (parts.size < 2 || parts[0] != "storage") return false
        val raw = "/mnt/media_rw/${parts[1]}"
        return mounts.lineSequence().map { it.split(' ') }.any { it.size > 2 && it[1] == raw && it[2] == "vfat" }
    }

    fun readMounts(): String = runCatching { File("/proc/mounts").readText() }.getOrDefault("")
}
