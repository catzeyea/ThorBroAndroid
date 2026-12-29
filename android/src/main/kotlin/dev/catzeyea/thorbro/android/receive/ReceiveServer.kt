package dev.catzeyea.thorbro.android.receive

import dev.catzeyea.thorbro.android.saves.SaveBackups
import java.io.BufferedOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URLDecoder
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * "Receive files from the PC over Wi-Fi" (issue #52): a tiny HTTP server, off by default, started by
 * the user. Protocol: docs/RECEIVE-PROTOCOL.md. Pure JDK (no Android classes), so it is unit-tested.
 *
 * Safety: only clients on the local network (private, link-local or loopback addresses) are served;
 * every request but `GET /ping` needs the pairing [code]; after [MAX_FAILURES] wrong codes the server
 * answers 429 to everyone until it is restarted (a new code; the app stops it then, see [onLocked]);
 * files never overwrite (a taken name gets `name (2).ext`); a file is written as `.thorbro-part` and renamed when complete; names and folders
 * cannot leave [destination].
 */
class ReceiveServer(
    private val destination: File,
    val code: String,
    private val appVersion: String,
    /** `ThorBro/SaveBackups`: when set, the backup endpoints work ([BackupSync]). */
    private val backupRoot: File? = null,
    private val onReceived: (name: String, bytes: Long) -> Unit = { _, _ -> },
    /** Test hook: replaces the "is this client on the LAN" check. */
    private val isLocal: (InetAddress) -> Boolean = ::isLocalAddress,
    /** True when the first upload or download starts, false when the last one ends; silent after [stop]. Called from pool threads. */
    private val onTransfer: (active: Boolean) -> Unit = {},
    /** An upload broke off or could not be written; nothing was saved. Silent after [stop]. Called from pool threads. */
    private val onFailed: (name: String, noSpace: Boolean) -> Unit = { _, _ -> },
    /** Called once, when the [MAX_FAILURES]th wrong code locks the server. Silent after [stop]. Called from a pool thread. */
    private val onLocked: () -> Unit = {},
) {
    companion object {
        const val API = 2
        const val MAX_FAILURES = 5
        const val PART_SUFFIX = SaveBackups.PART_SUFFIX
        private const val MAX_HEADER = 16 * 1024
        private const val TIMEOUT_MS = 30_000

        fun isLocalAddress(address: InetAddress): Boolean =
            address.isLoopbackAddress || address.isSiteLocalAddress || address.isLinkLocalAddress ||
                // IPv6 unique local addresses (fc00::/7)
                (address.address.size == 16 && (address.address[0].toInt() and 0xFE) == 0xFC)

        /** Whether writing failed because the storage is full. */
        fun isNoSpace(e: IOException): Boolean =
            e.message.orEmpty().let { "ENOSPC" in it || "No space left" in it }

        /** A file name without folders or tricks; null when nothing usable is left. */
        fun cleanName(raw: String): String? {
            val name = raw.replace('\\', '/').substringAfterLast('/').trim().trimEnd('.', ' ')
            if (name.isEmpty() || name == "." || name == ".." || name.any { it.code < 32 } || name.length > 200) return null
            if (name.endsWith(PART_SUFFIX)) return null
            return name
        }

        /** A relative folder below the destination ("switch/update"); null if it tries to leave it or is invalid. Empty = no folder. */
        fun cleanDir(raw: String?): List<String>? {
            if (raw.isNullOrBlank()) return emptyList()
            val parts = raw.replace('\\', '/').split('/').filter { it.isNotBlank() }
            if (parts.any { it == "." || it == ".." || it.any { c -> c.code < 32 } || it.length > 200 }) return null
            return parts.map { it.trim() }
        }

        /**
         * [name] if free in [dir], else `name (2).ext`, `name (3).ext`, ... (same rule as Paste in Files).
         * A name is taken when the file exists or [isReserved] (an upload of it is running).
         */
        fun freeName(dir: File, name: String, isReserved: (File) -> Boolean = { false }): String {
            fun taken(candidate: String) = File(dir, candidate).let { it.exists() || isReserved(it) }
            if (!taken(name)) return name
            val dot = name.lastIndexOf('.').takeIf { it > 0 } ?: name.length
            val stem = name.substring(0, dot)
            val ext = name.substring(dot)
            var n = 2
            while (taken("$stem ($n)$ext")) n++
            return "$stem ($n)$ext"
        }
    }

    private var socket: ServerSocket? = null
    private val pool = Executors.newCachedThreadPool()
    private val failures = AtomicInteger(0)
    /** Targets of the running uploads ([reservationKey]); guarded by itself. */
    private val reserved = mutableSetOf<String>()
    /** Running uploads and downloads; also the lock that keeps the [onTransfer] calls in order. */
    private val transfers = AtomicInteger(0)

    @Volatile
    var running = false
        private set

    /** Starts listening on [port] (0 = any free port) and returns the port. */
    fun start(port: Int = 0): Int {
        val server = ServerSocket(port)
        socket = server
        running = true
        pool.execute {
            while (running) {
                val client = try { server.accept() } catch (e: IOException) { break }
                pool.execute { handle(client) }
            }
        }
        return server.localPort
    }

    fun stop() {
        synchronized(transfers) { running = false }
        runCatching { socket?.close() }
        pool.shutdownNow()
    }

    private class Request(val method: String, val path: String, val query: Map<String, String>, val headers: Map<String, String>)

    private fun handle(client: Socket) {
        client.use {
            it.soTimeout = TIMEOUT_MS
            val out = it.getOutputStream()
            try {
                if (!isLocal(it.inetAddress)) return respond(out, 403, "Only the local network is allowed")
                val input = it.getInputStream()
                val request = readRequest(input) ?: return respond(out, 400, "Bad request")
                route(request, input, out)
            } catch (e: SocketTimeoutException) {
                runCatching { respond(out, 408, "Timeout") }
            } catch (e: IOException) {
                // the client went away
            } catch (e: RuntimeException) {
                // uncaught, it would take the whole app down from the pool thread
                runCatching { respond(out, 500, "Internal error") }
            }
        }
    }

    private fun route(request: Request, input: InputStream, out: OutputStream) {
        if (request.method == "GET" && request.path == "/ping") {
            return respond(out, 200, """{"app":"ThorBro","api":$API,"version":${json(appVersion)},"features":[${if (backupRoot != null) "\"upload\",\"backups\"" else "\"upload\""}]}""")
        }
        if (failures.get() >= MAX_FAILURES) return respond(out, 429, "Too many wrong codes. Restart receiving on the Thor.")
        if (request.headers["x-thorbro-code"] != code) {
            // only one request can get exactly this count, also when several arrive at once
            val locks = failures.incrementAndGet() == MAX_FAILURES
            try {
                respond(out, 401, "Wrong code")
            } finally {
                // after the answer, and also when the client did not wait for it
                if (locks) synchronized(transfers) { if (running) onLocked() }
            }
            return
        }
        when {
            request.method == "GET" && request.path == "/info" ->
                respond(out, 200, """{"api":$API,"freeBytes":${destination.usableSpace}}""")
            request.method == "PUT" && request.path == "/upload" -> transfer { upload(request, input, out) }
            backupRoot != null && request.method == "GET" && request.path == "/backups" -> listBackups(backupRoot, out)
            backupRoot != null && request.method == "GET" && request.path == "/backups/zip" -> transfer { sendBackup(backupRoot, request, out) }
            backupRoot != null && request.method == "PUT" && request.path == "/backups/zip" -> transfer { receiveBackup(backupRoot, request, input, out) }
            else -> respond(out, 404, "Not found")
        }
    }

    /** Runs an upload or download and reports it to [onTransfer], also when it breaks off. */
    private fun transfer(block: () -> Unit) {
        synchronized(transfers) { if (transfers.incrementAndGet() == 1 && running) onTransfer(true) }
        try {
            block()
        } finally {
            synchronized(transfers) { if (transfers.decrementAndGet() == 0 && running) onTransfer(false) }
        }
    }

    private fun upload(request: Request, input: InputStream, out: OutputStream) {
        val name = cleanName(request.query["name"].orEmpty()) ?: return respond(out, 400, "Missing or invalid name")
        val dirParts = cleanDir(request.query["dir"]) ?: return respond(out, 400, "Invalid dir")
        val length = request.headers["content-length"]?.toLongOrNull()?.takeIf { it >= 0 } ?: return respond(out, 411, "Content-Length required")
        val folder = dirParts.fold(destination) { dir, part -> File(dir, part) }
        if (!folder.isDirectory && !folder.mkdirs()) return respond(out, 500, "Can't create the folder")
        if (folder.usableSpace < length) return respond(out, 507, "Not enough space")

        // Reserve a free name, write to a part file, rename when complete.
        val finalName = synchronized(reserved) {
            freeName(folder, name) { reservationKey(it) in reserved }.also { reserved.add(reservationKey(File(folder, it))) }
        }
        try {
            save(input, out, folder, finalName, length)
        } finally {
            synchronized(reserved) { reserved.remove(reservationKey(File(folder, finalName))) }
        }
    }

    /** Shared storage ignores case: `A.txt` and `a.txt` would be the same part file. */
    private fun reservationKey(file: File) = file.absolutePath.lowercase()

    private fun save(input: InputStream, out: OutputStream, folder: File, finalName: String, length: Long) {
        val part = File(folder, finalName + PART_SUFFIX)
        var written = 0L
        var read = 0L
        try {
            BufferedOutputStream(part.outputStream()).use { file ->
                val buffer = ByteArray(64 * 1024)
                while (written < length) {
                    val n = input.read(buffer, 0, minOf(buffer.size.toLong(), length - written).toInt())
                    if (n < 0) throw IOException("The connection ended after $written of $length bytes")
                    read += n
                    file.write(buffer, 0, n)
                    written += n
                }
            }
        } catch (e: IOException) {
            part.delete()
            return broken(e, finalName, input, out, length - read)
        }
        val target = File(folder, finalName)
        if (target.exists() || !part.renameTo(target)) {
            part.delete()
            return respond(out, 500, "Can't save the file")
        }
        onReceived(finalName, written)
        respond(out, 201, """{"saved":${json(finalName)},"bytes":$written}""")
    }

    /**
     * Reports a failed upload of [name]. On full storage the PC is told with 507; any other [e] is
     * thrown on to [handle]. [unread] is what is left of the request body.
     */
    private fun broken(e: IOException, name: String, input: InputStream, out: OutputStream, unread: Long) {
        val noSpace = isNoSpace(e)
        synchronized(transfers) { if (running) onFailed(name, noSpace) }
        if (!noSpace) throw e
        runCatching {
            respond(out, 507, "Not enough space")
            // closing with unread data resets the connection, and the PC would never see the answer
            val buffer = ByteArray(64 * 1024)
            var left = unread
            while (left > 0 && running) {
                val n = input.read(buffer, 0, minOf(buffer.size.toLong(), left).toInt())
                if (n < 0) break
                left -= n
            }
        }
    }

    private fun listBackups(root: File, out: OutputStream) {
        val items = BackupSync.list(root).joinToString(",") {
            """{"id":${json(it.id)},"game":${json(it.game)},"name":${json(it.name)},"emulator":${json(it.emulator)},"titleId":${json(it.titleId)},"time":${it.time},"bytes":${it.bytes},"note":${json(it.note)}}"""
        }
        respond(out, 200, """{"backups":[$items]}""")
    }

    private fun sendBackup(root: File, request: Request, out: OutputStream) {
        val dir = BackupSync.find(root, request.query["id"]) ?: return respond(out, 404, "No such backup")
        val temp = File.createTempFile("thorbro-backup", ".zip", root)
        try {
            BackupSync.zip(dir, temp)
            out.write("HTTP/1.1 200 OK\r\nContent-Type: application/zip\r\nContent-Length: ${temp.length()}\r\nConnection: close\r\n\r\n".toByteArray())
            temp.inputStream().use { it.copyTo(out) }
            out.flush()
        } finally {
            temp.delete()
        }
    }

    private fun receiveBackup(root: File, request: Request, input: InputStream, out: OutputStream) {
        BackupSync.parseId(request.query["id"]) ?: return respond(out, 400, "Missing or invalid id")
        val length = request.headers["content-length"]?.toLongOrNull()?.takeIf { it >= 0 } ?: return respond(out, 411, "Content-Length required")
        root.mkdirs()
        if (root.usableSpace < length * 2) return respond(out, 507, "Not enough space")
        var left = length
        var temp: File? = null
        val result = try {
            val zip = File.createTempFile("thorbro-import", ".zip", root).also { temp = it }
            zip.outputStream().buffered().use { file ->
                val buffer = ByteArray(64 * 1024)
                while (left > 0) {
                    val n = input.read(buffer, 0, minOf(buffer.size.toLong(), left).toInt())
                    if (n < 0) throw IOException("The connection ended early")
                    left -= n
                    file.write(buffer, 0, n)
                }
            }
            BackupSync.import(root, request.query["id"], zip)
        } catch (e: IOException) {
            temp?.delete() // frees the space before the rest of the body is read
            return broken(e, "backup ${request.query["id"]}", input, out, left)
        } finally {
            temp?.delete()
        }
        when (result) {
            is BackupSync.Import.Added -> {
                onReceived("backup ${result.id}", length)
                respond(out, 201, """{"saved":${json(result.id)},"bytes":$length}""")
            }
            BackupSync.Import.AlreadyThere -> respond(out, 409, "This backup is already on the Thor")
            is BackupSync.Import.Rejected -> respond(out, 400, result.why)
        }
    }

    private fun readRequest(input: InputStream): Request? {
        val head = StringBuilder()
        while (head.length < MAX_HEADER) {
            val b = input.read()
            if (b < 0) return null
            head.append(b.toChar())
            if (head.endsWith("\r\n\r\n")) break
        }
        if (!head.endsWith("\r\n\r\n")) return null
        val lines = head.toString().split("\r\n")
        val parts = lines.first().split(" ")
        if (parts.size < 3) return null
        val target = parts[1]
        val path = target.substringBefore('?')
        val query = try {
            target.substringAfter('?', "").split('&').filter { it.isNotEmpty() }.associate {
                val key = URLDecoder.decode(it.substringBefore('='), "UTF-8")
                val value = URLDecoder.decode(it.substringAfter('=', ""), "UTF-8")
                key to value
            }
        } catch (e: IllegalArgumentException) {
            return null // a broken % escape
        }
        val headers = lines.drop(1).filter { ':' in it }.associate { it.substringBefore(':').trim().lowercase() to it.substringAfter(':').trim() }
        return Request(parts[0], path, query, headers)
    }

    private fun respond(out: OutputStream, status: Int, body: String) {
        val text = if (body.startsWith("{")) body else """{"error":${json(body)}}"""
        val bytes = text.toByteArray()
        val reason = mapOf(200 to "OK", 201 to "Created", 400 to "Bad Request", 401 to "Unauthorized", 403 to "Forbidden", 404 to "Not Found", 409 to "Conflict", 408 to "Request Timeout", 411 to "Length Required", 429 to "Too Many Requests", 500 to "Internal Server Error", 507 to "Insufficient Storage")[status] ?: ""
        out.write("HTTP/1.1 $status $reason\r\nContent-Type: application/json\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray())
        out.write(bytes)
        out.flush()
    }

    private fun json(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ") + "\""
}
