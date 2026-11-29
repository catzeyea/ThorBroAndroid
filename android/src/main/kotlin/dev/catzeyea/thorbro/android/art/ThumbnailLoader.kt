package dev.catzeyea.thorbro.android.art

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.os.Process
import android.os.SystemClock
import android.util.Log
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import dev.catzeyea.thorbro.android.files.FileNames
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.Executors

/** Pure rules of the file thumbnails (unit-tested without a device). */
object Thumbs {
    /** Long side of a thumbnail in px. A grid tile is about 220 x 160 px on the Thor. */
    const val THUMB_PX = 256

    /**
     * Memory cache: 24 MB. A 1920x1080 screenshot gives a 256x144 thumbnail = 147 KB (measured),
     * so 24 MB hold about 170 thumbnails: a full grid page is 12 (1.8 MB), the 40-file test folder
     * 5.9 MB, so about four such folders stay instant. Thumbnails are hardware bitmaps (graphics
     * memory, not the 256 MB Java heap); the Thor has 16 GB RAM.
     */
    const val MEMORY_BYTES = 24 shl 20

    /** Disk thumbnails (WebP, 1-13 KB each, measured): trimmed to 32 MB, oldest first. */
    const val DISK_BYTES = 32L shl 20

    /** At most this many decodes at once (Stage 0: 2 keep the UI thread free, ~106 thumbnails/s). */
    const val PARALLEL = 2

    /**
     * File types that get a thumbnail: only types measured on the Thor (2026-11-28, background
     * decode to 256 px): PNG 1080p 16 ms, JPG 1080p 6 ms, JPG 12 MP 41 ms, WebP 12 ms, GIF 8 ms,
     * BMP 2 ms; scrolling stayed at 0 janky frames. HEIC and videos: not measured, no thumbnail.
     */
    val EXTS: Set<String> = setOf(".png", ".jpg", ".jpeg", ".webp", ".gif", ".bmp")

    fun canThumb(name: String): Boolean = FileNames.extOf(name) in EXTS

    /** Memory key: path, time and size, so a changed file gets a new thumbnail. Cheap (no hashing). */
    fun key(path: String, modified: Long, size: Long): String = "$path|$modified|$size"

    /** Bytes a thumbnail takes, for the memory cache (4 bytes per pixel). */
    fun bytes(width: Int, height: Int): Int = width * height * 4

    /** Thumbnail size for a source of [width] x [height]: long side [THUMB_PX], never upscaled. */
    fun targetSize(width: Int, height: Int): Pair<Int, Int> {
        val scale = THUMB_PX.toFloat() / maxOf(width, height)
        if (scale >= 1f) return width to height
        return (width * scale).toInt().coerceAtLeast(1) to (height * scale).toInt().coerceAtLeast(1)
    }

    data class DiskFile(val name: String, val bytes: Long, val lastUsed: Long)

    /** Disk thumbnails to delete so the rest fits in [limit] bytes: least recently used first. */
    fun toTrim(files: List<DiskFile>, limit: Long): List<String> {
        var total = files.sumOf { it.bytes }
        if (total <= limit) return emptyList()
        val out = mutableListOf<String>()
        for (f in files.sortedBy { it.lastUsed }) {
            if (total <= limit) break
            out += f.name
            total -= f.bytes
        }
        return out
    }
}

/**
 * Thumbnails of image files for the Files tab. Never on the UI thread: at most [Thumbs.PARALLEL]
 * decodes on two low-priority threads. A request whose cell scrolled away is cancelled before it
 * starts (the coroutine of the cell is gone). Decoded once to a small WebP in the app's cache
 * folder; shown as hardware bitmaps from a memory cache of [Thumbs.MEMORY_BYTES].
 */
class ThumbnailLoader(cacheDir: File) {

    private companion object {
        const val TAG = "ThorBroThumbs"
        /** Logs every decode with its time (for measuring new file types). Off in normal builds. */
        const val LOG_TIMES = false
    }

    private val dir = File(cacheDir, "thumbs").apply { mkdirs() }
    private val memory = object : LruCache<String, ImageBitmap>(Thumbs.MEMORY_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap) = Thumbs.bytes(value.width, value.height)
    }
    private val decoder = Executors.newFixedThreadPool(Thumbs.PARALLEL) { task ->
        Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
            task.run()
        }, "thumbs")
    }.asCoroutineDispatcher()

    /** A thumbnail that is already in memory (no file access): safe while composing. */
    fun cached(key: String): ImageBitmap? = memory.get(key)

    /** The thumbnail of [file], or null if it can't be decoded. Cancelled with the caller. */
    suspend fun load(file: File, key: String): ImageBitmap? = memory.get(key) ?: withContext(decoder) {
        ensureActive()
        memory.get(key) ?: runCatching { decode(file, key) }.getOrNull()?.also { memory.put(key, it) }
    }

    private fun diskName(key: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(key.toByteArray())
        return digest.joinToString("") { String.format(Locale.ROOT, "%02x", it) } + ".webp"
    }

    private fun decode(file: File, key: String): ImageBitmap {
        val start = SystemClock.elapsedRealtimeNanos()
        val thumb = File(dir, diskName(key))
        if (thumb.isFile) {
            thumb.setLastModified(System.currentTimeMillis())
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(thumb)).asImageBitmap().also {
                if (LOG_TIMES) log(file, "disk", start, it.width, it.height)
            }
        }
        val software = ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
            val (w, h) = Thumbs.targetSize(info.size.width, info.size.height)
            if (w != info.size.width) decoder.setTargetSize(w, h)
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        val decoded = SystemClock.elapsedRealtimeNanos()
        val temp = File(dir, thumb.name + ".tmp")
        temp.outputStream().use { software.compress(Bitmap.CompressFormat.WEBP_LOSSY, 85, it) }
        // Our own cache file: replacing a leftover is fine (atomic, never half written).
        Files.move(temp.toPath(), thumb.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        val hardware = software.copy(Bitmap.Config.HARDWARE, false) ?: software
        if (hardware !== software) software.recycle()
        if (LOG_TIMES) {
            Log.i(TAG, "decode ${FileNames.extOf(file.name)} ${file.length() / 1024}KB decodeMs=${(decoded - start) / 1_000_000.0} totalMs=${(SystemClock.elapsedRealtimeNanos() - start) / 1_000_000.0} ${hardware.width}x${hardware.height}")
        }
        return hardware.asImageBitmap()
    }

    private fun log(file: File, from: String, start: Long, w: Int, h: Int) =
        Log.i(TAG, "$from ${FileNames.extOf(file.name)} ms=${(SystemClock.elapsedRealtimeNanos() - start) / 1_000_000.0} ${w}x$h")

    /** Keeps the disk thumbnails under [Thumbs.DISK_BYTES]. Call off the UI thread. */
    fun trimDisk() {
        val files = dir.listFiles()?.filter { it.isFile } ?: return
        val names = Thumbs.toTrim(files.map { Thumbs.DiskFile(it.name, it.length(), it.lastModified()) }, Thumbs.DISK_BYTES).toSet()
        // Only our own cache folder: thumbnails and leftover temp files.
        files.filter { it.name in names || it.name.endsWith(".tmp") }.forEach { Files.deleteIfExists(it.toPath()) }
    }
}
