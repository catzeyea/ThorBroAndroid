package dev.catzeyea.thorbro.android.saves

import dev.catzeyea.thorbro.android.saves.Ps2MemoryCard.CardSave

/**
 * What a restore changes on a PS2 memory card, game by game: the games on the card now compared with
 * the games on the card in a backup. Plain logic (unit-tested in Ps2CardDiffTest).
 */
object Ps2CardDiff {

    /** A game that is on both cards with different times: [card] as it is now, [backup] as in the backup. */
    data class Changed(val card: CardSave, val backup: CardSave)

    data class Diff(
        /** Saved again after the backup: lost on restore. */
        val newerOnCard: List<Changed>,
        /** Not in the backup: lost on restore. */
        val onlyOnCard: List<CardSave>,
        /** Not on the card any more: comes back. */
        val onlyInBackup: List<CardSave>,
        /** Older on the card than in the backup: the backup's newer save comes back. */
        val newerInBackup: List<Changed>,
        /** The same time on both cards. */
        val unchanged: List<CardSave>,
    )

    /**
     * Games are matched by their folder name. A game with a time on only one side, or two times that
     * differ, counts as [Diff.newerOnCard] unless the backup's time is known to be later: a possible
     * loss is never hidden. Each group keeps the order of its card.
     */
    fun diff(card: List<CardSave>, backup: List<CardSave>): Diff {
        val inBackup = backup.associateBy { it.folder }
        val onCard = card.mapTo(HashSet()) { it.folder }
        val newerOnCard = mutableListOf<Changed>()
        val newerInBackup = mutableListOf<Changed>()
        val unchanged = mutableListOf<CardSave>()
        val onlyOnCard = mutableListOf<CardSave>()
        for (game in card) {
            val old = inBackup[game.folder]
            val now = game.modified
            val then = old?.modified
            when {
                old == null -> onlyOnCard += game
                now == then -> unchanged += game
                now != null && then != null && now < then -> newerInBackup += Changed(game, old)
                else -> newerOnCard += Changed(game, old)
            }
        }
        return Diff(newerOnCard, onlyOnCard, backup.filter { it.folder !in onCard }, newerInBackup, unchanged)
    }
}
