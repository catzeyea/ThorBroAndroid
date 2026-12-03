package dev.catzeyea.thorbro.android.saves

/** The emulators whose saves ThorBro knows. Only installed ones show up, in this order. */
object Emulators {

    const val PEANUTS_NOTE = "Restore isn't available for Peanuts yet: Peanuts keeps a second copy of each save " +
        "(.work), and writing a save back hasn't been tested. Back up works."

    const val DOLPHIN_NOTE = "Restore for Dolphin hasn't been tested yet: it isn't clear whether Dolphin can read a save " +
        "that ThorBro wrote back. Check the game after a restore. Back up works."

    /** Also listed under <queries> in AndroidManifest.xml (see [EmulatorSpec.askPackageManager]). */
    const val MELONDS_PACKAGE = "me.magnum.melonds"

    /** Also listed under <queries> in AndroidManifest.xml (see [EmulatorSpec.askPackageManager]). */
    const val AZAHAR_PACKAGE = "org.azahar_emu.azahar"

    const val DOLPHIN_PACKAGE = "org.dolphinemu.dolphinemu"

    private val SWITCH_SAVES = UnitRule.FolderPerId(IdRule.SwitchTitleId)

    private fun yuzuFork(packageName: String, label: String) =
        EmulatorSpec(packageName, label, "switch", RootRule.YuzuNand, SWITCH_SAVES, NameRule.SwitchTitleIdInRomName)

    val ALL: List<EmulatorSpec> = listOf(
        yuzuFork("dev.eden.eden_emulator", "Eden"),
        yuzuFork("dev.igawa6.edenduo", "Eden Duo"),
        yuzuFork("org.citron.citron_emu", "Citron"),
        yuzuFork("org.sudachi.sudachi_emu", "Sudachi"),
        yuzuFork("org.yuzu.yuzu_emu", "yuzu"),
        // Peanuts: files/saves/<title id>; next to it <id>.work (a folder) and <id>.lock, which are ignored.
        EmulatorSpec(
            "dev.nxnative.android.peanuts", "Peanuts", "switch",
            RootRule.AppData("files/saves"), SWITCH_SAVES, NameRule.SwitchTitleIdInRomName, PEANUTS_NOTE,
        ),
        // Vita3K: one folder per game, of user 00 only (the other ux0/user folders are not read).
        EmulatorSpec(
            "org.vita3k.emulator", "Vita3K", "psvita",
            RootRule.AppData("files/vita/ux0/user/00/savedata"),
            UnitRule.FolderPerId(IdRule.VitaTitleId), NameRule.VitaTitleIdInRomName,
        ),
        // melonDS: <ROM name>.sav next to the ROM (on the Thor: ROMs/nds on the SD card). Its
        // Android/data folder may be missing, so Android is asked too (package in <queries>).
        EmulatorSpec(
            MELONDS_PACKAGE, "melonDS", "nds",
            RootRule.NextToRoms(listOf("files/saves")),
            UnitRule.FilePerSave(".sav", IdRule.FileName), NameRule.RomNextToSave,
            askPackageManager = true,
        ),
        // Azahar: <user folder>/sdmc/Nintendo 3DS/<id0>/<id1>/title/00040000/<low>/data; only data is
        // backed up, never content/ (installed games) or extdata (a later step). The user folder is the
        // 3DS ROM folder on the Thor; Azahar has no Android/data folder, so Android is asked.
        EmulatorSpec(
            AZAHAR_PACKAGE, "Azahar", "n3ds",
            RootRule.AzaharUser, UnitRule.FolderPerId(IdRule.N3dsTitleId, inner = "data"), NameRule.N3dsRomHeader,
            askPackageManager = true,
            chooseFolderHint = "Open Azahar's user folder (the one with nand and sdmc in it) and press X.",
        ),
        // Dolphin, Wii only: files/Wii/title/<00010000|00010001>/<id>/data. GameCube memory cards come later.
        EmulatorSpec(
            DOLPHIN_PACKAGE, "Dolphin", "wii",
            RootRule.AppData("files/Wii/title"), UnitRule.FolderPerId(IdRule.WiiTitleId, inner = "data"), NameRule.DiscRomHeader,
            restoreWarning = DOLPHIN_NOTE,
        ),
    )
}
