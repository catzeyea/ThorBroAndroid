package dev.catzeyea.thorbro.android.saves

import dev.catzeyea.thorbro.android.saves.Ps2MemoryCard.CardSave
import dev.catzeyea.thorbro.android.saves.Ps2TestCards.CardSaveSpec
import dev.catzeyea.thorbro.android.saves.Ps2TestCards.DMC3
import dev.catzeyea.thorbro.android.saves.Ps2TestCards.Time
import dev.catzeyea.thorbro.android.saves.Ps2TestCards.card
import dev.catzeyea.thorbro.android.saves.Ps2TestCards.iconSys
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** What a restore changes on a memory card, game by game ([Ps2CardDiff]). */
class Ps2CardDiffTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun game(folder: String, modified: Long?) = CardSave(folder, "Title $folder", Ps2MemoryCard.serial(folder), modified)

    @Test
    fun `games are matched by folder and sorted into the five groups`() {
        val card = listOf(game("BESLES-11111A", 200), game("BESLES-22222B", 100), game("BESLES-33333C", 100), game("BESLES-55555E", 50))
        val backup = listOf(game("BESLES-22222B", 100), game("BESLES-11111A", 150), game("BESLES-44444D", 100), game("BESLES-55555E", 80))
        val diff = Ps2CardDiff.diff(card, backup)
        assertEquals(listOf(Ps2CardDiff.Changed(card[0], backup[1])), diff.newerOnCard)
        assertEquals(listOf("BESLES-33333C"), diff.onlyOnCard.map { it.folder })
        assertEquals(listOf("BESLES-44444D"), diff.onlyInBackup.map { it.folder })
        assertEquals(listOf(Ps2CardDiff.Changed(card[3], backup[3])), diff.newerInBackup)
        assertEquals(listOf("BESLES-22222B"), diff.unchanged.map { it.folder })
    }

    @Test
    fun `a game whose time can't be read on one side counts as newer on card, so a possible loss is never hidden`() {
        val diff = Ps2CardDiff.diff(
            listOf(game("BESLES-11111A", null), game("BESLES-22222B", 100), game("BESLES-33333C", null)),
            listOf(game("BESLES-11111A", 100), game("BESLES-22222B", null), game("BESLES-33333C", null)),
        )
        assertEquals(listOf("BESLES-11111A", "BESLES-22222B"), diff.newerOnCard.map { it.card.folder })
        assertEquals(listOf("BESLES-33333C"), diff.unchanged.map { it.folder })
        assertEquals(emptyList<Ps2CardDiff.Changed>(), diff.newerInBackup)
    }

    @Test
    fun `the same card is all unchanged, an empty card gets everything back, an empty backup loses everything`() {
        val games = listOf(game("BESLES-11111A", 1), game("BESLES-22222B", 2))
        assertEquals(Ps2CardDiff.Diff(emptyList(), emptyList(), emptyList(), emptyList(), games), Ps2CardDiff.diff(games, games))
        assertEquals(Ps2CardDiff.Diff(emptyList(), emptyList(), games, emptyList(), emptyList()), Ps2CardDiff.diff(emptyList(), games))
        assertEquals(Ps2CardDiff.Diff(emptyList(), games, emptyList(), emptyList(), emptyList()), Ps2CardDiff.diff(games, emptyList()))
    }

    @Test
    fun `groups keep the order of their card`() {
        val card = listOf(game("BESLES-33333C", 1), game("BESLES-11111A", 1))
        val backup = listOf(game("BESLES-44444D", 1), game("BESLES-22222B", 1))
        val diff = Ps2CardDiff.diff(card, backup)
        assertEquals(listOf("BESLES-33333C", "BESLES-11111A"), diff.onlyOnCard.map { it.folder })
        assertEquals(listOf("BESLES-44444D", "BESLES-22222B"), diff.onlyInBackup.map { it.folder })
    }

    @Test
    fun `two real cards - Devil May Cry 3 saved again after the backup, a second game only in the backup`() {
        val second = CardSaveSpec("BASLUS-21050GAME", iconSys("Second Game"), modified = Time(2025, 1, 2, 3, 4, 5))
        val backupCard = tmp.newFile("backup.ps2").apply { writeBytes(card(DMC3, second)) }
        val nowCard = tmp.newFile("now.ps2").apply { writeBytes(card(DMC3.copy(modified = Time(2026, 11, 9, 20, 0, 0)))) }
        val diff = Ps2CardDiff.diff(Ps2MemoryCard.read(nowCard).saves, Ps2MemoryCard.read(backupCard).saves)
        assertEquals(listOf("Devil May Cry 3 Special Edition"), diff.newerOnCard.map { it.card.title })
        assertEquals(listOf("Second Game"), diff.onlyInBackup.map { it.title })
        assertEquals(emptyList<CardSave>(), diff.onlyOnCard + diff.unchanged)
    }
}
