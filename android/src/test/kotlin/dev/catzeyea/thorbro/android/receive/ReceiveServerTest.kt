package dev.catzeyea.thorbro.android.receive

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.Socket
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

class ReceiveServerTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var dest: File
    private lateinit var server: ReceiveServer
    private var port = 0
    private val received = mutableListOf<String>()

    private val transfers = LinkedBlockingQueue<Boolean>()

    private val failed = LinkedBlockingQueue<Pair<String, Boolean>>()

    @Before
    fun start() {
        dest = tmp.newFolder("in")
        server = ReceiveServer(dest, "123456", "0.2.0", onReceived = { n, _ -> received += n }, onTransfer = { transfers.add(it) }, onFailed = { n, full -> failed.add(n to full) })
        port = server.start()
    }

    @After
    fun stop() = server.stop()

    private fun call(method: String, path: String, code: String? = "123456", body: ByteArray? = null): Pair<Int, String> {
        val c = URL("http://127.0.0.1:$port$path").openConnection() as HttpURLConnection
        c.requestMethod = method
        if (code != null) c.setRequestProperty("X-ThorBro-Code", code)
        if (body != null) {
            c.doOutput = true
            c.setFixedLengthStreamingMode(body.size)
            c.outputStream.use { it.write(body) }
        }
        val status = c.responseCode
        val text = ((if (status < 400) c.inputStream else c.errorStream)?.readBytes() ?: ByteArray(0)).decodeToString()
        return status to text
    }

    private fun upload(name: String, data: String, dir: String? = null, code: String? = "123456"): Pair<Int, String> {
        val q = "name=" + URLEncoder.encode(name, "UTF-8") + (dir?.let { "&dir=" + URLEncoder.encode(it, "UTF-8") } ?: "")
        return call("PUT", "/upload?$q", code, data.toByteArray())
    }

    @Test
    fun `ping needs no code and says which app and api`() {
        val (status, body) = call("GET", "/ping", code = null)
        assertEquals(200, status)
        assertTrue(body.contains("\"app\":\"ThorBro\"") && body.contains("\"api\":2"))
    }

    @Test
    fun `a broken percent escape is a bad request, without a code too`() {
        assertEquals(400, call("GET", "/ping?a=%zz", code = null).first)
        assertEquals(400, call("GET", "/ping?%2=a", code = null).first)
        assertEquals(200, call("GET", "/ping", code = null).first)
    }

    @Test
    fun `an unexpected error is answered with 500`() {
        val failing = ReceiveServer(dest, "123456", "0", onReceived = { _, _ -> error("boom") })
        val p = failing.start()
        try {
            val c = URL("http://127.0.0.1:$p/upload?name=a.txt").openConnection() as HttpURLConnection
            c.requestMethod = "PUT"
            c.setRequestProperty("X-ThorBro-Code", "123456")
            c.doOutput = true
            c.outputStream.use { it.write("x".toByteArray()) }
            assertEquals(500, c.responseCode)
        } finally {
            failing.stop()
        }
    }

    @Test
    fun `a file is saved and the answer names it`() {
        val (status, body) = upload("game.nsp", "hello")
        assertEquals(201, status)
        assertTrue(body.contains("\"saved\":\"game.nsp\"") && body.contains("\"bytes\":5"))
        assertEquals("hello", File(dest, "game.nsp").readText())
        assertEquals(listOf("game.nsp"), received)
        assertTrue(dest.listFiles().orEmpty().none { it.name.endsWith(ReceiveServer.PART_SUFFIX) })
    }

    @Test
    fun `an existing file is never overwritten`() {
        File(dest, "a.txt").writeText("old")
        assertTrue(upload("a.txt", "new").second.contains("a (2).txt"))
        assertEquals("old", File(dest, "a.txt").readText())
        assertEquals("new", File(dest, "a (2).txt").readText())
    }

    @Test
    fun `overlapping uploads of the same name do not mix`() {
        Socket("127.0.0.1", port).use { first ->
            first.soTimeout = 10_000
            val out = first.getOutputStream()
            out.write("PUT /upload?name=a.txt HTTP/1.1\r\nX-ThorBro-Code: 123456\r\nContent-Length: 10\r\n\r\nfirst".toByteArray())
            out.flush()
            // the first upload is running once its part file is there
            val part = File(dest, "a.txt" + ReceiveServer.PART_SUFFIX)
            val deadline = System.currentTimeMillis() + 5_000
            while (!part.exists() && System.currentTimeMillis() < deadline) Thread.sleep(10)
            assertTrue(part.exists())

            assertTrue(upload("a.txt", "second").second.contains("\"saved\":\"a (2).txt\""))

            out.write("-done".toByteArray())
            out.flush()
            assertTrue(first.getInputStream().readBytes().decodeToString().contains("\"saved\":\"a.txt\""))
        }
        assertEquals("first-done", File(dest, "a.txt").readText())
        assertEquals("second", File(dest, "a (2).txt").readText())
    }

    private fun nextTransfer() = transfers.poll(5, TimeUnit.SECONDS)

    /** Sends the head of a 10 byte upload and only the first 5 bytes. */
    private fun halfUpload(socket: Socket) {
        socket.getOutputStream().apply {
            write("PUT /upload?name=a.txt HTTP/1.1\r\nX-ThorBro-Code: 123456\r\nContent-Length: 10\r\n\r\nfirst".toByteArray())
            flush()
        }
    }

    @Test
    fun `a transfer is active during an upload and inactive afterwards`() {
        call("GET", "/info")
        assertTrue(transfers.isEmpty())
        Socket("127.0.0.1", port).use {
            it.soTimeout = 10_000
            halfUpload(it)
            assertEquals(true, nextTransfer())
            assertTrue(transfers.isEmpty())
            it.getOutputStream().write("-done".toByteArray())
            assertEquals(false, nextTransfer())
        }
    }

    @Test
    fun `an aborted upload ends the transfer`() {
        Socket("127.0.0.1", port).use {
            halfUpload(it)
            assertEquals(true, nextTransfer())
        }
        assertEquals(false, nextTransfer())
    }

    @Test
    fun `an upload that ends early is reported as failed and leaves nothing`() {
        Socket("127.0.0.1", port).use {
            halfUpload(it)
            assertEquals(true, nextTransfer())
        }
        assertEquals("a.txt" to false, failed.poll(5, TimeUnit.SECONDS))
        assertEquals(false, nextTransfer())
        assertTrue(dest.listFiles().orEmpty().isEmpty())
        assertTrue(received.isEmpty())
    }

    @Test
    fun `a full storage is told apart from other write errors`() {
        assertTrue(ReceiveServer.isNoSpace(IOException("write failed: ENOSPC (No space left on device)")))
        assertTrue(ReceiveServer.isNoSpace(IOException("No space left on device")))
        assertFalse(ReceiveServer.isNoSpace(IOException("Connection reset")))
    }

    @Test
    fun `a leftover part file does not take the name`() {
        File(dest, "a.txt" + ReceiveServer.PART_SUFFIX).writeText("leftover from an aborted upload")
        assertTrue(upload("a.txt", "new").second.contains("\"saved\":\"a.txt\""))
        assertEquals("new", File(dest, "a.txt").readText())
    }

    @Test
    fun `a wrong or missing code is refused and nothing is written`() {
        assertEquals(401, upload("x.bin", "x", code = "000000").first)
        assertEquals(401, upload("x.bin", "x", code = null).first)
        assertFalse(File(dest, "x.bin").exists())
    }

    @Test
    fun `after five wrong codes even the right one is refused`() {
        repeat(ReceiveServer.MAX_FAILURES) { call("GET", "/info", code = "bad") }
        assertEquals(429, call("GET", "/info").first)
        assertEquals(200, call("GET", "/ping", code = null).first)
    }

    @Test
    fun `the lock is reported once, at the fifth wrong code`() {
        val locked = LinkedBlockingQueue<Unit>()
        val locking = ReceiveServer(dest, "123456", "0", onLocked = { locked.add(Unit) })
        val p = locking.start()
        fun info(code: String): Int {
            val c = URL("http://127.0.0.1:$p/info").openConnection() as HttpURLConnection
            c.setRequestProperty("X-ThorBro-Code", code)
            return c.responseCode
        }
        try {
            repeat(ReceiveServer.MAX_FAILURES - 1) { assertEquals(401, info("bad")) }
            assertNull(locked.poll(200, TimeUnit.MILLISECONDS))
            assertEquals(401, info("bad"))
            assertEquals(Unit, locked.poll(5, TimeUnit.SECONDS))
            assertEquals(429, info("bad"))
            assertEquals(429, info("123456"))
            assertNull(locked.poll(200, TimeUnit.MILLISECONDS))
        } finally {
            locking.stop()
        }
    }

    @Test
    fun `names cannot leave the destination`() {
        assertEquals("evil.txt", upload("../../evil.txt", "x").second.substringAfter("\"saved\":\"").substringBefore("\""))
        assertTrue(File(dest, "evil.txt").exists())
        assertEquals(400, upload("..", "x").first)
        assertEquals(400, upload("a.txt", "x", dir = "../out").first)
    }

    @Test
    fun `a folder below the destination is created`() {
        assertEquals(201, upload("u.nsp", "x", dir = "switch/update").first)
        assertTrue(File(dest, "switch/update/u.nsp").exists())
    }

    @Test
    fun `clients outside the local network are refused`() {
        val outside = ReceiveServer(dest, "1", "0", isLocal = { false })
        val p = outside.start()
        try {
            val c = URL("http://127.0.0.1:$p/ping").openConnection() as HttpURLConnection
            assertEquals(403, c.responseCode)
        } finally {
            outside.stop()
        }
    }

    @Test
    fun `address rules`() {
        fun ip(s: String) = java.net.InetAddress.getByName(s)
        assertTrue(ReceiveServer.isLocalAddress(ip("192.168.1.5")))
        assertTrue(ReceiveServer.isLocalAddress(ip("10.0.0.2")))
        assertTrue(ReceiveServer.isLocalAddress(ip("172.16.4.4")))
        assertTrue(ReceiveServer.isLocalAddress(ip("fd12:3456::1")))
        assertFalse(ReceiveServer.isLocalAddress(ip("8.8.8.8")))
    }

    @Test
    fun `cleanName and freeName`() {
        assertEquals("a.txt", ReceiveServer.cleanName("C:\\x\\a.txt"))
        assertNull(ReceiveServer.cleanName(""))
        assertNull(ReceiveServer.cleanName("x.thorbro-part"))
        assertEquals("a (2)", ReceiveServer.freeName(dest.also { File(it, "a").writeText("") }, "a"))
    }
}
