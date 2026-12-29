package dev.catzeyea.thorbro.android.receive

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface
import java.security.SecureRandom

/** What the ThorBro tab shows while receiving. */
data class ReceiveState(val code: String, val port: Int, val addresses: List<String>, val folder: String, val received: List<String>)

/**
 * Start and stop of "Receive from PC" (issue #52). Off by default; it runs only while the app is
 * open (it is stopped in [shutdown] when the activity is destroyed). Each start makes a new 6 digit
 * pairing code and a new port, announces `_thorbro._tcp` on the local network (mDNS) and serves
 * [ReceiveServer] into the Download folder. Protocol: docs/RECEIVE-PROTOCOL.md.
 */
class ReceiveController(private val context: Context, private val appVersion: () -> String, private val notify: (String, Boolean) -> Unit) {

    var state by mutableStateOf<ReceiveState?>(null)
        private set

    /** An upload or download is running (keeps the screen on); waiting for the PC does not count. */
    var transferring by mutableStateOf(false)
        private set

    private var server: ReceiveServer? = null
    private var nsd: NsdManager.RegistrationListener? = null

    fun start() {
        if (server != null) return
        val folder = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val code = "%06d".format(SecureRandom().nextInt(1_000_000))
        val received = mutableListOf<String>()
        lateinit var s: ReceiveServer
        s = ReceiveServer(folder,code, appVersion(), backupRoot = File(Environment.getExternalStorageDirectory(), "ThorBro/SaveBackups"), onReceived = { name, _ ->
            received += name
            val current = state
            if (current != null) state = current.copy(received = received.takeLast(5))
            notify(L10n.s(R.string.rcv_received, name), false)
        }, onTransfer = { transferring = it }, onFailed = { name, noSpace ->
            notify(L10n.s(if (noSpace) R.string.rcv_failed_no_space else R.string.rcv_failed_aborted, name), true)
        }, onLocked = {
            // on the main thread like the Start and Stop buttons; a newer server is left alone
            Handler(Looper.getMainLooper()).post {
                if (server === s) {
                    stop()
                    notify(L10n.s(R.string.rcv_locked), true)
                }
            }
        })
        val port = try {
            s.start()
        } catch (e: Exception) {
            notify(L10n.s(R.string.rcv_cant_start, e.message), true)
            return
        }
        server = s
        state = ReceiveState(code, port, localAddresses(), folder.path, emptyList())
        announce(port)
    }

    fun stop() {
        server?.stop()
        server = null
        transferring = false
        nsd?.let { listener -> runCatching { context.getSystemService(NsdManager::class.java).unregisterService(listener) } }
        nsd = null
        state = null
    }

    fun shutdown() = stop()

    private fun announce(port: Int) {
        val info = NsdServiceInfo().apply {
            serviceName = "ThorBro-${Build.MODEL}".take(60)
            serviceType = "_thorbro._tcp."
            setPort(port)
            setAttribute("api", ReceiveServer.API.toString())
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {}
            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                notify(L10n.s(R.string.rcv_not_announced, errorCode), false)
            }
            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {}
            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
        }
        nsd = listener
        runCatching { context.getSystemService(NsdManager::class.java).registerService(info, NsdManager.PROTOCOL_DNS_SD, listener) }
            .onFailure { nsd = null }
    }

    /** The Thor's IPv4 addresses on the local network, for typing into the PC by hand. */
    private fun localAddresses(): List<String> = runCatching {
        NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }
            .filterIsInstance<Inet4Address>().filter { it.isSiteLocalAddress }.map { it.hostAddress.orEmpty() }
    }.getOrDefault(emptyList())
}
