package dev.catzeyea.thorbro.android.ui

import dev.catzeyea.thorbro.android.saves.EmulatorSpec
import dev.catzeyea.thorbro.android.saves.Ps2CardDiff
import dev.catzeyea.thorbro.android.saves.Ps2MemoryCard
import dev.catzeyea.thorbro.android.saves.Ps2MemoryCard.CardSave
import dev.catzeyea.thorbro.android.saves.Ps2MemoryCard.Status
import dev.catzeyea.thorbro.android.saves.SaveEntry
import dev.catzeyea.thorbro.android.saves.UnitRule
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

// Words and texts of the Saves tab that depend on whether a save is a game or a whole memory card.
// Plain logic (unit-tested in Ps2CardsUiTest).

/** What one entry of the Saves tab is: a game's save, or a whole memory card. */
enum class SaveNoun(val one: String, val many: String) {
    Game("game", "games"),
    Card("card", "cards");

    /** "1 card", "2 cards". */
    fun count(n: Int): String = if (n == 1) "1 $one" else "$n $many"
}

val EmulatorSpec.noun: SaveNoun get() = if (unit is UnitRule.MemoryCard) SaveNoun.Card else SaveNoun.Game

/** Cards when every emulator of the console keeps memory cards (PS2), else games. */
val ConsoleSaves.noun: SaveNoun get() = if (groups.isNotEmpty() && groups.all { it.emulator.noun == SaveNoun.Card }) SaveNoun.Card else SaveNoun.Game

/** The line under an empty "Back up" in the options bar. */
fun markHint(noun: SaveNoun): String = "Mark ${noun.many} with X"

/** The A hint on level 2. */
fun openHint(noun: SaveNoun): String = "Open ${noun.one}"

/**
 * A card's time in [zone], the device's time zone by default. The card stores Japan time (UTC+9);
 * [Ps2MemoryCard] already turned it into a real point in time, so only the zone of the display is left.
 */
fun cardTime(time: Long, zone: TimeZone = TimeZone.getDefault()): String =
    SimpleDateFormat("dd.MM.yyyy, HH:mm", Locale.ROOT).apply { timeZone = zone }.format(Date(time))

/** One game on a card, for the card's detail and the restore dialog: its title (or folder), then serial and time. */
data class CardGameLine(val title: String, val detail: String)

fun cardGameLine(save: CardSave, zone: TimeZone = TimeZone.getDefault()): CardGameLine =
    CardGameLine(save.title ?: save.folder, listOfNotNull(save.serial, save.modified?.let { cardTime(it, zone) }).joinToString(" · "))

/** A game that is on both cards: both times. */
private fun changedLine(changed: Ps2CardDiff.Changed, zone: TimeZone): CardGameLine {
    val game = changed.card
    val times = listOfNotNull(
        game.serial,
        "card " + (game.modified?.let { cardTime(it, zone) } ?: "unknown time"),
        "backup " + (changed.backup.modified?.let { cardTime(it, zone) } ?: "unknown time"),
    )
    return CardGameLine(game.title ?: changed.backup.title ?: game.folder, times.joinToString(" · "))
}

/** Why X can't mark [save] (an empty or unreadable card), or null if it can. */
fun markRefusal(save: SaveEntry): String? = when (save.cardStatus) {
    Status.Unformatted -> "${save.name} is empty (never formatted): nothing to back up."
    Status.Unreadable -> "Can't read ${save.name}, so it can't be backed up."
    Status.Formatted, null -> null
}

/** The line under a greyed out "Back up now": why it can't back up, or null. */
fun backUpReason(save: SaveEntry): String? = when (save.cardStatus) {
    Status.Unformatted -> "This card is empty (never formatted): nothing to back up. Restore still works."
    Status.Unreadable -> "ThorBro can't read this card: nothing to back up. Restore still works."
    Status.Formatted, null -> null
}

/** A group of the restore dialog: "newer on card" and what the restore does to it. */
data class RestoreGroup(val title: String, val effect: String, val lines: List<CardGameLine>) {
    /** The restore loses these games (shown in orange); else they come back. */
    val lost: Boolean get() = effect == LOST
}

/** The per-game part of the restore dialog: [groups], [summary] ("3 games unchanged"), [notes] (a card that can't be read). */
data class RestoreCompare(val groups: List<RestoreGroup>, val summary: String?, val notes: List<String>)

private const val LOST = "lost on restore"
private const val BACK = "comes back"

/**
 * What a restore of [backup] over [card] does, game by game ([Ps2CardDiff]): what is lost, what
 * comes back, and the unchanged games in one line. An empty (unformatted) card counts as a card
 * without games. A card that can't be read is said so; restoring stays possible.
 */
fun restoreCompare(card: Ps2MemoryCard.Card, backup: Ps2MemoryCard.Card, zone: TimeZone = TimeZone.getDefault()): RestoreCompare {
    val notes = mutableListOf<String>()
    if (backup.status == Status.Unreadable) {
        notes += "Can't read the card in this backup, so ThorBro can't show what changes. Restore still works."
        if (card.status == Status.Unreadable) notes += CARD_UNREADABLE
        return RestoreCompare(emptyList(), null, notes)
    }
    if (backup.status == Status.Unformatted) notes += "The card in this backup is empty (never formatted). Restore makes this card empty too."
    val lines = { games: List<CardSave> -> games.map { cardGameLine(it, zone) } }
    if (card.status == Status.Unreadable) {
        notes += CARD_UNREADABLE
        val groups = listOf(RestoreGroup("in the backup", BACK, lines(backup.saves))).filter { it.lines.isNotEmpty() }
        return RestoreCompare(groups, null, notes)
    }
    val diff = Ps2CardDiff.diff(card.saves, backup.saves)
    val groups = listOf(
        RestoreGroup("newer on card", LOST, diff.newerOnCard.map { changedLine(it, zone) }),
        RestoreGroup("only on card", LOST, lines(diff.onlyOnCard)),
        RestoreGroup("only in backup", BACK, lines(diff.onlyInBackup)),
    ).filter { it.lines.isNotEmpty() }
    val summary = listOfNotNull(
        diff.unchanged.size.takeIf { it > 0 }?.let { "${SaveNoun.Game.count(it)} unchanged" },
        diff.newerInBackup.size.takeIf { it > 0 }?.let { "${SaveNoun.Game.count(it)} newer in backup ($BACK)" },
    ).joinToString(" · ").ifEmpty { null }
    return RestoreCompare(groups, summary, notes)
}

private const val CARD_UNREADABLE =
    "Can't read the card that is there now, so ThorBro can't show what gets lost. It is backed up before the restore."
