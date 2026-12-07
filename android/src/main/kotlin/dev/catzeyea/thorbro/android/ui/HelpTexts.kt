package dev.catzeyea.thorbro.android.ui

/**
 * Texts of the Scan info card and "How it works". Every sentence must stay true for the code
 * (ScanPlanner, Classifier, FileMover, MoveLog). Undo: the button on the result screen, and later the
 * newest scan or cut in the ThorBro tab (MoveHistory.undoTarget).
 */
object HelpTexts {

    data class Point(val title: String, val text: String)

    fun scanIntro(folder: String) = "Scan reads one folder, here $folder. Nothing is moved until you say so."

    /**
     * Shown in the scan preview when updates or DLC go to switch/update. Only what Eden's code says
     * (commit b0e3eb0, "external content scanner"): a game folder with Deep scan is read three levels
     * deep and its .nsp/.xci files count as updates and DLC (setting on by default); External
     * Content Folders are read too. Android menu path from the Eden v0.2.0-rc1 release notes.
     */
    const val EDEN_UPDATES = "Eden loads updates and DLC from switch/update if ROMs/switch is added as a game folder " +
        "with Deep scan, or if switch/update is added as an External Content Folder (Settings → Manage Game Folders → +)."

    val SCAN_POINTS = listOf(
        Point(
            "What it looks at",
            "This folder and the folders directly in it. Deeper folders, unfinished downloads, pictures, music, videos, documents and " +
                "files that look like apps, saves, cheats, mods or firmware stay where they are.",
        ),
        // Adapted from the spec (decision): unsure guesses can be switched on in the preview.
        Point(
            "What gets sorted",
            "A file is switched on only when its Switch title ID, its file header or its file extension points to " +
                "exactly one system in your biggest ROMs folder. Unsure files start switched off, and so do program " +
                "files (.exe, .bat); you decide.",
        ),
        Point(
            "Safe by default",
            "Nothing moves until you press A, nothing is overwritten, and every move is written to ThorBro/logs. " +
                "Undo on the result screen, or later in the ThorBro tab, puts the files back.",
        ),
    )

    const val START = "How your Thor is doing: battery, storage, CPU and temperature. ThorBro looks happy, busy, tired or " +
        "stuffed, and sleeps when no PC is connected."
    /** Kept short: the Files card of "How it works" doesn't scroll, and the Scan points follow below. */
    const val FILES = "Browse the Thor and sort it. X marks files, Select opens the actions. " +
        "Paste never overwrites; a cut can be undone right after pasting. " +
        "Android/, ThorBro/, the top of ROMs and Azahar's data in ROMs/n3ds (except inside load and cheats) are special: you get a warning that says what can go wrong, then you can still move, rename or delete them."
    /** Kept short: the Saves card shares its column with two others and doesn't scroll. */
    const val SAVES = "Your saves by console: Switch emulators, Vita3K, melonDS, Azahar, Dolphin, Cemu, and whole PS2 memory cards " +
        "from NetherSX2. Open a console, mark games or cards and back them up together. Peanuts saves can be backed up, but not restored yet."
    /** The buttons at the bottom of the Saves card. */
    val SAVES_KEYS = listOf("A" to "open", "X" to "mark", "B" to "back")
    /** Kept short: shares the left column of "How it works" with three other cards. */
    const val THORBRO = "The link to ThorBro on your PC: USB and USB debugging, your last scans and moves with Undo, " +
        "your save backups and the app version."
    const val STREAM = "Connect to your PC and start your PC games on the Thor. Setup tells you what to do on the PC first."
}
