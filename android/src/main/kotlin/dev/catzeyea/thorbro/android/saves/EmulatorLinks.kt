package dev.catzeyea.thorbro.android.saves

/**
 * Where to get an emulator: the project's own page (never a store listing or mirror). Only emulators
 * whose official page is known are listed; for the others the overview shows no link. ThorBro never
 * installs anything (issue #74).
 */
object EmulatorLinks {
    private val pages = mapOf(
        "dev.eden.eden_emulator" to "https://eden-emu.dev/",
        "org.citron.citron_emu" to "https://citron-emu.org/",
        "org.vita3k.emulator" to "https://vita3k.org/",
        Emulators.MELONDS_PACKAGE to "https://github.com/rafaelvcaetano/melonDS-android",
        Emulators.AZAHAR_PACKAGE to "https://azahar-emu.org/",
        Emulators.DOLPHIN_PACKAGE to "https://dolphin-emu.org/download/",
        Emulators.CEMU_PACKAGE to "https://cemu.info/",
    )

    fun downloadPage(packageName: String): String? = pages[packageName]
}
