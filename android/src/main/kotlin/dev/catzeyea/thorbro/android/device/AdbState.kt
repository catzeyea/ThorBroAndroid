package dev.catzeyea.thorbro.android.device

import android.content.ContentResolver
import android.provider.Settings

/**
 * Whether USB debugging and wireless debugging are on. ThorBro on the PC talks to the Thor over adb,
 * so with USB debugging off it sees no Thor even when the cable is in. Global settings are readable
 * by any app; null = could not be read (then the UI must not claim either).
 */
data class AdbState(val usbDebugging: Boolean?, val wirelessDebugging: Boolean?) {
    companion object {
        /** Hidden constant Settings.Global.ADB_WIFI_ENABLED (Android 11+). */
        private const val ADB_WIFI_ENABLED = "adb_wifi_enabled"

        fun read(resolver: ContentResolver) = AdbState(
            usbDebugging = flag(resolver, Settings.Global.ADB_ENABLED),
            wirelessDebugging = flag(resolver, ADB_WIFI_ENABLED),
        )

        private fun flag(resolver: ContentResolver, name: String): Boolean? =
            runCatching { Settings.Global.getString(resolver, name) }.getOrNull()?.trim()?.toIntOrNull()?.let { it != 0 }
    }
}
