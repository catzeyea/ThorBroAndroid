package dev.catzeyea.thorbro.android.remap

import android.view.KeyEvent
import android.view.InputDevice
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** A controller that is connected right now. */
data class ConnectedController(val descriptor: String, val name: String)

/**
 * "Press the button" mode of the remap screen. While it is on, the next controller button press is
 * not delivered to anything else; it is reported here instead. Both the accessibility service (sees
 * keys first, in every app) and MainActivity (works without the service) ask [capture] first.
 */
object RemapLearn {

    /** True while the screen waits for a button. */
    var waiting by mutableStateOf(false)
        private set

    /** The last captured press, until the screen takes it with [take]. */
    var captured by mutableStateOf<Pair<String, RemapSource>?>(null)
        private set

    fun start() { captured = null; waiting = true }

    fun cancel() { waiting = false; captured = null }

    fun take(): Pair<String, RemapSource>? = captured.also { captured = null }

    /** Returns true when [event] was taken (every event, also key-up, is swallowed while waiting). */
    fun capture(event: KeyEvent): Boolean {
        if (!waiting || !isController(event)) return false
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            captured = (event.device?.descriptor ?: RemapBinding.ALL) to RemapSource.of(event.keyCode, event.scanCode)
            waiting = false
        }
        return true
    }

    /** Only game controllers are ever remapped, so a keyboard can never be locked out. */
    fun isController(event: KeyEvent): Boolean {
        val sources = event.source
        return sources and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD ||
            sources and InputDevice.SOURCE_JOYSTICK == InputDevice.SOURCE_JOYSTICK
    }

    /** The controllers connected now (built-in Thor controls included). */
    fun connected(): List<ConnectedController> = InputDevice.getDeviceIds().mapNotNull { InputDevice.getDevice(it) }
        .filter { !it.isVirtual && (it.sources and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD || it.sources and InputDevice.SOURCE_JOYSTICK == InputDevice.SOURCE_JOYSTICK) }
        .map { ConnectedController(it.descriptor, it.name) }
        .distinctBy { it.descriptor }
}
