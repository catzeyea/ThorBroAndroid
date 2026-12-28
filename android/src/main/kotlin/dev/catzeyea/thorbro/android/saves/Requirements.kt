package dev.catzeyea.thorbro.android.saves

import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import java.io.File

/**
 * "BIOS / firmware / keys check" (issue #51): which files an emulator needs that are not there. A
 * presence check only. ThorBro never downloads, creates or distributes these files; it only says what
 * is missing and where it goes. An emulator not listed here is not checked (no false warnings).
 *
 * - yuzu forks (Eden, Eden Duo, Citron, Sudachi, yuzu): `files/keys/prod.keys` and the firmware, i.e.
 *   at least one `.nca` in `<nand>/system/Contents/registered`.
 * - AetherSX2 / NetherSX2: at least one file in `files/bios`.
 */
object Requirements {

    /** [what] is missing; [hint] says where it goes (relative to the emulator's `Android/data/<package>`). */
    data class Missing(val emulator: EmulatorSpec, val what: String, val hint: String) {
        val text: String get() = L10n.s(R.string.req_text, emulator.label, what, hint)
    }

    /**
     * [check] for every installed emulator ([SavesScan.installed]), with or without saves: right after
     * a new install there are no saves yet, and that is when keys or firmware are most likely missing.
     */
    fun checkAll(installed: List<EmulatorSpec>, androidData: File): List<Missing> = installed.flatMap { check(it, androidData) }

    fun check(emulator: EmulatorSpec, androidData: File): List<Missing> {
        val appData = File(androidData, emulator.packageName)
        if (!appData.isDirectory) return emptyList()
        val where = "Android/data/${emulator.packageName}"
        return when {
            emulator.root == RootRule.YuzuNand -> buildList {
                if (!File(appData, "files/keys/prod.keys").isFile) add(Missing(emulator, L10n.s(R.string.req_keys), L10n.s(R.string.req_keys_hint, where)))
                val registered = File(YuzuNand.nandFolder(appData), "system/Contents/registered")
                if (registered.listFiles().orEmpty().none { it.name.endsWith(".nca", ignoreCase = true) }) {
                    add(Missing(emulator, L10n.s(R.string.req_firmware), L10n.s(R.string.req_firmware_hint)))
                }
            }
            emulator.packageName == Emulators.AETHERSX2_PACKAGE -> {
                if (File(appData, "files/bios").listFiles().orEmpty().none { it.isFile }) {
                    listOf(Missing(emulator, "BIOS", L10n.s(R.string.req_bios_hint, where)))
                } else {
                    emptyList()
                }
            }
            else -> emptyList()
        }
    }
}
