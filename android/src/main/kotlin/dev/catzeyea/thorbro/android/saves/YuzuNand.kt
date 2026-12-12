package dev.catzeyea.thorbro.android.saves

import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import java.io.File
import java.util.Locale

/**
 * Save folders of yuzu forks (Eden, Eden Duo, …), with the PC app's rule: the NAND folder from
 * `config.ini` (`[Data%20Storage] nand_directory`), the user folder from `profiles.dat` (the current
 * user's UUID, bytes reversed). Other user folders are orphans and ignored. Checked on a real Thor:
 * Eden Duo has such an orphan (`1DAA9E48BC2B43C12000000000000000`).
 */
object YuzuNand {
    private const val PROFILES_DAT = "system/save/8000000000000010/su/avators/profiles.dat"
    private const val DEVICE_SAVES = "user/save/0000000000000000"

    /**
     * The folders that hold the saves of [appData] (the emulator's `Android/data/<package>`): the
     * current user's folder. If profiles.dat can't be read, every user folder, and a note says so.
     */
    fun userFolders(appData: File, label: String, notes: MutableList<String>): List<File> {
        val config = runCatching { File(appData, "files/config/config.ini").readText() }.getOrNull()
        val nand = nandFolder(appData)
        val index = config?.let { iniValue(it, "System", "current_user") }?.toIntOrNull()
        val user = runCatching { File(nand, PROFILES_DAT).readBytes() }.getOrNull()?.let { userFolder(it, index) }
        val deviceSaves = File(nand, DEVICE_SAVES)
        if (user != null) return listOf(File(deviceSaves, user))
        // Fallback: profiles.dat not readable. Use every user folder (as before) and say so.
        notes += L10n.s(R.string.yuzu_profiles, label)
        return deviceSaves.listFiles().orEmpty().filter { it.isDirectory }
    }

    /** The NAND folder: `nand_directory` of the emulator's config.ini if that folder exists, else `files/nand`. */
    fun nandFolder(appData: File): File {
        val config = runCatching { File(appData, "files/config/config.ini").readText() }.getOrNull()
        return config?.let { iniValue(it, "Data%20Storage", "nand_directory") }?.let(::File)?.takeIf { it.isDirectory }
            ?: File(appData, "files/nand")
    }

    /** Value of `key=` in an ini file inside `[section]`; empty values count as missing (as on the PC). */
    fun iniValue(text: String, section: String, key: String): String? {
        var current: String? = null
        for (raw in text.lines()) {
            val line = raw.trim()
            if (line.startsWith("[") && line.endsWith("]")) {
                current = line.substring(1, line.length - 1)
                continue
            }
            if (current != section) continue
            if (line.startsWith("$key=")) return line.substring(key.length + 1).trim().ifEmpty { null }
        }
        return null
    }

    /**
     * The save folder name of a user in a yuzu `profiles.dat`: the slot's 16-byte UUID with its
     * bytes reversed, uppercase hex (PC: ids.rs). [index] is `current_user`; an empty slot falls
     * back to the first user. Null if there is no user.
     */
    fun userFolder(data: ByteArray, index: Int?): String? {
        fun uuidAt(slot: Int): ByteArray? {
            val start = 0x10 + slot * 0xC8
            if (start + 16 > data.size) return null
            val uuid = data.copyOfRange(start, start + 16)
            return if (uuid.any { it.toInt() != 0 }) uuid else null
        }
        val uuid = index?.let(::uuidAt) ?: (0 until 8).firstNotNullOfOrNull(::uuidAt) ?: return null
        return uuid.reversed().joinToString("") { String.format(Locale.ROOT, "%02X", it.toInt() and 0xFF) }
    }
}
