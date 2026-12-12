package dev.catzeyea.thorbro.android.ui

import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R

/**
 * Texts of the Scan info card and "How it works". Every sentence must stay true for the code
 * (ScanPlanner, Classifier, FileMover, MoveLog). Undo: the button on the result screen, and later the
 * newest scan or cut in the ThorBro tab (MoveHistory.undoTarget).
 */
object HelpTexts {

    data class Point(val title: String, val text: String)

    fun scanIntro(folder: String) = L10n.s(R.string.help_scan_intro, folder)

    /**
     * Shown in the scan preview when updates or DLC go to switch/update. Only what Eden's code says
     * (commit b0e3eb0, "external content scanner"): a game folder with Deep scan is read three levels
     * deep and its .nsp/.xci files count as updates and DLC (setting on by default); External
     * Content Folders are read too. Android menu path from the Eden v0.2.0-rc1 release notes.
     */
    val EDEN_UPDATES: String get() = L10n.s(R.string.help_eden_updates)

    val SCAN_POINTS: List<Point> get() = listOf(
        Point(L10n.s(R.string.help_point1_title), L10n.s(R.string.help_point1_text)),
        // Adapted from the spec (decision): unsure guesses can be switched on in the preview.
        Point(L10n.s(R.string.help_point2_title), L10n.s(R.string.help_point2_text)),
        Point(L10n.s(R.string.help_point3_title), L10n.s(R.string.help_point3_text)),
    )

    val START: String get() = L10n.s(R.string.help_start)
    /** Kept short: the Files card of "How it works" doesn't scroll, and the Scan points follow below. */
    val FILES: String get() = L10n.s(R.string.help_files)
    /** Kept short: the Saves card shares its column with two others and doesn't scroll. */
    val SAVES: String get() = L10n.s(R.string.help_saves)
    /** The buttons at the bottom of the Saves card. */
    val SAVES_KEYS: List<Pair<String, String>> get() = listOf("A" to L10n.s(R.string.key_open), "X" to L10n.s(R.string.key_mark), "B" to L10n.s(R.string.key_back))
    /** Kept short: shares the left column of "How it works" with three other cards. */
    val THORBRO: String get() = L10n.s(R.string.help_thorbro)
    val STREAM: String get() = L10n.s(R.string.help_stream)
}
