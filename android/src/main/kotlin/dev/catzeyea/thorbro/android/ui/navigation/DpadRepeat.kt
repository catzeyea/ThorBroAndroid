package dev.catzeyea.thorbro.android.ui.navigation

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import dev.catzeyea.thorbro.android.ui.theme.ThorMotion

/**
 * D-pad held down: focus keeps moving at the same pace on every screen and with every controller
 * (Android's own key repeat depends on the device and starts late). The first repeat comes after
 * [ThorMotion.HOLD_FIRST_DELAY_MILLIS], then every [ThorMotion.HOLD_INTERVAL_MILLIS], and after
 * [ThorMotion.HOLD_FAST_AFTER_MILLIS] every [ThorMotion.HOLD_FAST_INTERVAL_MILLIS].
 *
 * Android's repeats of the held key are swallowed; this class sends its own repeated key-downs
 * through [dispatch] instead, so the rest of the app sees ordinary repeats.
 */
class DpadRepeat(private val dispatch: (KeyEvent) -> Unit) {
    private val handler = Handler(Looper.getMainLooper())
    private var held: KeyEvent? = null
    private var count = 0

    /** The repeat being dispatched right now: it must pass through [onKey] untouched. */
    private var sending: KeyEvent? = null

    private val tick = object : Runnable {
        override fun run() {
            val down = held ?: return
            count++
            val repeat = KeyEvent.changeTimeRepeat(down, SystemClock.uptimeMillis(), count)
            sending = repeat
            try {
                dispatch(repeat)
            } finally {
                sending = null
            }
            handler.postDelayed(this, intervalAfter(SystemClock.uptimeMillis() - down.downTime))
        }
    }

    /**
     * Call for every key event before it is dispatched. True = the event was a system repeat of the
     * held D-pad key and is dropped. With [enabled] false (Setup → Animations off) Android's own
     * repeat is used, as before.
     */
    fun onKey(event: KeyEvent, enabled: Boolean): Boolean {
        if (event === sending || !isDpad(event.keyCode)) return false
        if (!enabled) {
            stop()
            return false
        }
        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (event.repeatCount > 0) return event.keyCode == held?.keyCode
                stop()
                held = event
                count = 0
                handler.postDelayed(tick, ThorMotion.HOLD_FIRST_DELAY_MILLIS)
            }
            KeyEvent.ACTION_UP -> if (event.keyCode == held?.keyCode) stop()
        }
        return false
    }

    /** Stops repeating (key released, window lost focus, activity paused). */
    fun stop() {
        handler.removeCallbacks(tick)
        held = null
    }

    companion object {
        fun isDpad(keyCode: Int): Boolean = keyCode == KeyEvent.KEYCODE_DPAD_UP ||
            keyCode == KeyEvent.KEYCODE_DPAD_DOWN ||
            keyCode == KeyEvent.KEYCODE_DPAD_LEFT ||
            keyCode == KeyEvent.KEYCODE_DPAD_RIGHT

        /** Pause before the next repeat, when the key has been held for [heldMillis]. Pure, unit-testable. */
        fun intervalAfter(heldMillis: Long): Long =
            if (heldMillis >= ThorMotion.HOLD_FAST_AFTER_MILLIS) ThorMotion.HOLD_FAST_INTERVAL_MILLIS else ThorMotion.HOLD_INTERVAL_MILLIS
    }
}
