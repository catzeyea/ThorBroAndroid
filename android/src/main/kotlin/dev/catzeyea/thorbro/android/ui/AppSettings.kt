package dev.catzeyea.thorbro.android.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** App-wide settings from Setup, and save folders chosen in the Saves tab, stored in the app's private preferences. */
class AppSettings(context: Context) {

    private companion object {
        const val KEY_ANIMATIONS = "animations"
        const val KEY_SAVE_FOLDER = "saveFolder/"
    }

    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** All motion of the app (see ThorMotion.kt): focus lift and press, thumbnail fade-in, menu pop-in, smooth scrolling. Off = everything appears or moves at once. Default on. */
    var animations by mutableStateOf(prefs.getBoolean(KEY_ANIMATIONS, true))
        private set

    fun updateAnimations(on: Boolean) {
        animations = on
        prefs.edit().putBoolean(KEY_ANIMATIONS, on).apply()
    }

    /** The save folder the user chose for the emulator [packageName] ("Choose folder" in the Saves tab), or null. */
    fun saveFolder(packageName: String): String? = prefs.getString(KEY_SAVE_FOLDER + packageName, null)

    fun updateSaveFolder(packageName: String, path: String) {
        prefs.edit().putString(KEY_SAVE_FOLDER + packageName, path).apply()
    }
}
