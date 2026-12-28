package dev.catzeyea.thorbro.android.remap

import android.view.KeyEvent

/**
 * What a remapped controller button does. Without root only Android's own global actions are
 * possible: an app cannot press another button on the user's behalf (injecting key events needs the
 * INJECT_EVENTS permission, which only the system and adb/Shizuku have).
 * [id] is what is stored on disk, so never rename it.
 */
enum class RemapAction(val id: String) {
    /** Swallow the button: nothing happens, in no app. */
    Nothing("nothing"),
    Back("back"),
    Home("home"),
    Recents("recents"),
    Notifications("notifications"),
    QuickSettings("quick_settings"),
    Screenshot("screenshot"),
    PowerMenu("power_menu"),
    LockScreen("lock_screen"),
    ;

    companion object {
        fun fromId(id: String): RemapAction? = entries.firstOrNull { it.id == id }
    }
}

/** The physical button of a binding: its Android key code, or its raw scan code when Android has no name for it (KEYCODE_UNKNOWN). */
data class RemapSource(val keyCode: Int, val scanCode: Int) {

    /** Stored form: `k96` (key code) or `s309` (scan code). */
    fun encode(): String = if (keyCode != KeyEvent.KEYCODE_UNKNOWN) "k$keyCode" else "s$scanCode"

    /** Readable name, e.g. "BUTTON_A"; unnamed buttons show their scan code. */
    fun label(): String =
        if (keyCode != KeyEvent.KEYCODE_UNKNOWN) KeyEvent.keyCodeToString(keyCode).removePrefix("KEYCODE_") else "Key $scanCode"

    companion object {
        fun of(keyCode: Int, scanCode: Int) = RemapSource(keyCode, if (keyCode == KeyEvent.KEYCODE_UNKNOWN) scanCode else 0)

        fun decode(text: String): RemapSource? {
            val number = text.drop(1).toIntOrNull() ?: return null
            return when (text.firstOrNull()) {
                'k' -> RemapSource(number, 0)
                's' -> RemapSource(KeyEvent.KEYCODE_UNKNOWN, number)
                else -> null
            }
        }
    }
}

/**
 * One remapped button. [device] is the controller's stable Android descriptor, or [ALL] for every
 * connected controller; a binding for one controller wins over one for all.
 */
data class RemapBinding(val device: String, val source: RemapSource, val action: RemapAction) {
    companion object {
        const val ALL = "*"
    }
}

/** The list of bindings: lookup and the text form saved in the app's preferences. */
object RemapRules {

    /** The action for a press of [source] on the controller [device], or null when it is not remapped. */
    fun resolve(bindings: List<RemapBinding>, device: String, source: RemapSource): RemapAction? {
        val matching = bindings.filter { it.source == source }
        return (matching.firstOrNull { it.device == device } ?: matching.firstOrNull { it.device == RemapBinding.ALL })?.action
    }

    /**
     * Like [resolve], but while ThorBro has the focus ([thorBroFocused]) the buttons needed to get
     * around in it are never remapped. Otherwise a mapping on A or the D-pad could not be removed
     * with the controller any more.
     */
    fun resolvePress(bindings: List<RemapBinding>, device: String, source: RemapSource, thorBroFocused: Boolean): RemapAction? =
        if (thorBroFocused && source.keyCode in navigationKeys) null else resolve(bindings, device, source)

    /** D-pad (with its center, which confirms like A), A, B and Y (menu). */
    private val navigationKeys = setOf(
        KeyEvent.KEYCODE_DPAD_UP,
        KeyEvent.KEYCODE_DPAD_DOWN,
        KeyEvent.KEYCODE_DPAD_LEFT,
        KeyEvent.KEYCODE_DPAD_RIGHT,
        KeyEvent.KEYCODE_DPAD_CENTER,
        KeyEvent.KEYCODE_BUTTON_A,
        KeyEvent.KEYCODE_BUTTON_B,
        KeyEvent.KEYCODE_BUTTON_Y,
    )

    /** Sets (or replaces) the binding of [source] on [device]. */
    fun with(bindings: List<RemapBinding>, binding: RemapBinding): List<RemapBinding> =
        bindings.filterNot { it.device == binding.device && it.source == binding.source } + binding

    /** Removes the binding of [source] on [device]. */
    fun without(bindings: List<RemapBinding>, device: String, source: RemapSource): List<RemapBinding> =
        bindings.filterNot { it.device == device && it.source == source }

    /** One line per binding: `device TAB source TAB action`. */
    fun encode(bindings: List<RemapBinding>): String =
        bindings.joinToString("\n") { "${it.device}\t${it.source.encode()}\t${it.action.id}" }

    /** Reads [encode]'s text; broken lines are skipped, never fatal. */
    fun decode(text: String?): List<RemapBinding> = text.orEmpty().lines().mapNotNull { line ->
        val parts = line.split('\t')
        if (parts.size != 3 || parts[0].isEmpty()) return@mapNotNull null
        RemapBinding(parts[0], RemapSource.decode(parts[1]) ?: return@mapNotNull null, RemapAction.fromId(parts[2]) ?: return@mapNotNull null)
    }
}
