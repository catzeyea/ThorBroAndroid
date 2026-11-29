package dev.catzeyea.thorbro.android.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** App-wide settings from Setup, stored in the app's private preferences. */
class AppSettings(context: Context) {

    private companion object {
        const val KEY_ANIMATIONS = "animations"
    }

    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** Exactly three things: thumbnail fade-in, Files actions menu pop-in, smooth font license scroll. Off = they appear or move at once. Default on. */
    var animations by mutableStateOf(prefs.getBoolean(KEY_ANIMATIONS, true))
        private set

    fun updateAnimations(on: Boolean) {
        animations = on
        prefs.edit().putBoolean(KEY_ANIMATIONS, on).apply()
    }
}
