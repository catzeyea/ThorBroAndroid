package dev.catzeyea.thorbro.android.launch

import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R

/**
 * Launcher shortcuts for PC games (issue #32, the Thor side of ThorBro #36). A pinned shortcut opens
 * [GameShortcutActivity], which starts the game in Moonlight with the PC of the stored stream
 * profile, the same way the Stream tab does. Pure Kotlin: the values are built and tested here,
 * GameShortcutPinner only copies them into a ShortcutInfo.
 */
data class ShortcutSpec(
    /** Stable per game: pinning the same game again updates the one shortcut instead of adding a second. */
    val id: String,
    val shortLabel: String,
    val longLabel: String,
    /** Sunshine's app name, passed to Moonlight unchanged (Moonlight matches it exactly). */
    val game: String,
)

object GameShortcuts {
    /** Intent extra of [GameShortcutActivity]: the Sunshine app name. */
    const val EXTRA_GAME = "game"

    /** Android cuts labels that are longer; the launcher shows about this much under an icon. */
    const val SHORT_LABEL_MAX = 25
    const val LONG_LABEL_MAX = 60

    fun spec(game: String, pcName: String): ShortcutSpec = ShortcutSpec(
        id = "game:$game",
        shortLabel = cut(game, SHORT_LABEL_MAX),
        longLabel = cut(if (pcName.isBlank()) game else L10n.s(R.string.sc_game_on, game, pcName), LONG_LABEL_MAX),
        game = game,
    )

    /** [text] with at most [max] characters, ending in "…" when it was cut. Never empty. */
    fun cut(text: String, max: Int): String {
        val clean = text.trim().ifEmpty { L10n.s(R.string.sc_game) }
        return if (clean.length <= max) clean else clean.take(max - 1).trimEnd() + "…"
    }
}
