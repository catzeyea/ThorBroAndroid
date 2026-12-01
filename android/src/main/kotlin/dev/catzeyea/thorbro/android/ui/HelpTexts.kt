package dev.catzeyea.thorbro.android.ui

/**
 * Texts of the Scan info card and "How it works". Every sentence must stay true for the code
 * (ScanPlanner, Classifier, FileMover, MoveLog). In particular: there is no later undo, only the
 * Undo button on the result screen.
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
            "Only files directly in this folder. Folders, unfinished downloads, pictures, music, videos, documents and " +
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
                "Undo on the result screen puts the files back.",
        ),
    )

    const val START = "How your Thor is doing: battery, storage, CPU and temperature. ThorBro looks happy, busy, tired or " +
        "stuffed, and sleeps when no PC is connected."
    const val FILES = "Browse the Thor and sort it. Start switches between list and grid. X marks files and folders, B clears the marks. " +
        "Select opens the actions: copy, cut, paste, new folder, properties, mark all or none, scan a folder, pin it, make it the default scan folder. " +
        "Paste never overwrites: a name that is taken gets a number, like \"name (2).txt\". A cut can be undone right after pasting. " +
        "Android/, ThorBro/ and the top of the ROMs folder are protected."
    const val SAVES = "Your saves from the Switch emulators and Vita3K, grouped by emulator. Back up before you try " +
        "something risky, restore when you need it. Peanuts saves can be backed up, but not restored yet."
    const val STREAM = "Connect to your PC and start your PC games on the Thor. Setup tells you what to do on the PC first."
}
