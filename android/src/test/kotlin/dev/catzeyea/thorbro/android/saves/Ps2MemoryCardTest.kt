package dev.catzeyea.thorbro.android.saves

import dev.catzeyea.thorbro.android.saves.Ps2MemoryCard.CardSave
import dev.catzeyea.thorbro.android.saves.Ps2MemoryCard.Status
import dev.catzeyea.thorbro.android.saves.Ps2TestCards.CardBuilder
import dev.catzeyea.thorbro.android.saves.Ps2TestCards.CardSaveSpec
import dev.catzeyea.thorbro.android.saves.Ps2TestCards.DIR
import dev.catzeyea.thorbro.android.saves.Ps2TestCards.DMC3
import dev.catzeyea.thorbro.android.saves.Ps2TestCards.Entry
import dev.catzeyea.thorbro.android.saves.Ps2TestCards.FILE
import dev.catzeyea.thorbro.android.saves.Ps2TestCards.Time
import dev.catzeyea.thorbro.android.saves.Ps2TestCards.build
import dev.catzeyea.thorbro.android.saves.Ps2TestCards.iconSys
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Instant

/**
 * The PS2 memory card reader on cards built byte by byte ([Ps2TestCards], no real card in the repo).
 */
class Ps2MemoryCardTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun file(bytes: ByteArray, name: String = "Mcd001.ps2") = tmp.newFile(name).apply { writeBytes(bytes) }

    private fun read(card: CardBuilder) = Ps2MemoryCard.read(file(card.finish()))

    private fun jst(iso: String) = Instant.parse(iso).toEpochMilli()

    private val dmc3 = DMC3

    // --- Formatted cards ---------------------------------------------------------------------------

    @Test
    fun `a card with one game lists its folder, title, serial and time`() {
        val card = read(build(CardBuilder(), listOf(dmc3)))
        assertEquals(Status.Formatted, card.status)
        // Card times are Japan time: 2026-11-08 00:37:14 JST is 15:37:14 UTC the day before.
        assertEquals(
            listOf(CardSave("BESLES-54186DMC3SE", "Devil May Cry 3 Special Edition", "SLES-54186", jst("2026-11-07T15:37:14Z"))),
            card.saves,
        )
    }

    @Test
    fun `a card with two games lists both, also across FAT clusters and split chains`() {
        val builder = CardBuilder(clusters = 1024)
        val second = CardSaveSpec(
            "BASLUS-21050GAME01",
            iconSys("Second Game"),
            modified = Time(2025, 1, 2, 3, 4, 5),
            // Folder and icon.sys behind the first FAT cluster (relative index 256 and up), not in a row.
            dirClusters = listOf(300, 410),
            iconClusters = listOf(520),
        )
        val card = read(build(builder, listOf(dmc3, second), rootClusters = listOf(0, 700)))
        assertEquals(Status.Formatted, card.status)
        assertEquals(listOf("BESLES-54186DMC3SE", "BASLUS-21050GAME01"), card.saves.map { it.folder })
        assertEquals(listOf("Devil May Cry 3 Special Edition", "Second Game"), card.saves.map { it.title })
        assertEquals(listOf("SLES-54186", "SLUS-21050"), card.saves.map { it.serial })
        assertEquals(jst("2025-01-01T18:04:05Z"), card.saves[1].modified)
    }

    @Test
    fun `a formatted card without saves is formatted and empty`() {
        val card = read(build(CardBuilder(), emptyList()))
        assertEquals(Status.Formatted, card.status)
        assertEquals(emptyList<CardSave>(), card.saves)
    }

    @Test
    fun `a card without ECC (512 byte pages) is read too`() {
        val card = read(build(CardBuilder(ecc = false), listOf(dmc3)))
        assertEquals(Status.Formatted, card.status)
        assertEquals("Devil May Cry 3 Special Edition", card.saves.single().title)
    }

    @Test
    fun `deleted entries and plain files in the root are skipped`() {
        val deleted = CardSaveSpec("BESLES-11111GONE", iconSys("Gone"), mode = DIR and 0x8000.inv())
        val card = read(build(CardBuilder(), listOf(deleted, dmc3), rootExtra = listOf(Entry(FILE, 10, 0, "loose.bin"))))
        assertEquals(listOf("BESLES-54186DMC3SE"), card.saves.map { it.folder })
    }

    @Test
    fun `a save without icon sys, or with a broken one, has no title`() {
        val noIcon = CardSaveSpec("BESLES-22222NOICON", iconSys = null)
        val badIcon = CardSaveSpec("BESLES-33333BADICON", iconSys("Bad", magic = "XXXX"))
        val card = read(build(CardBuilder(), listOf(noIcon, badIcon)))
        assertEquals(Status.Formatted, card.status)
        assertEquals(listOf<String?>(null, null), card.saves.map { it.title })
        assertEquals(listOf("SLES-22222", "SLES-33333"), card.saves.map { it.serial })
    }

    @Test
    fun `a one line title is kept as it is, full-width characters become normal ones`() {
        val card = read(build(CardBuilder(), listOf(CardSaveSpec("BISLPM-65000ABC", iconSys("Game 2: Ｘ")))))
        assertEquals("Game 2: X", card.saves.single().title)
    }

    @Test
    fun `an impossible time gives no time`() {
        val card = read(build(CardBuilder(), listOf(CardSaveSpec("BESLES-54186DMC3SE", iconSys("X"), modified = Time(2026, 13, 40, 25, 0, 0)))))
        assertNull(card.saves.single().modified)
    }

    // --- Not formatted, unreadable -----------------------------------------------------------------

    @Test
    fun `a card of only 0xFF bytes is not formatted`() {
        val card = Ps2MemoryCard.read(file(ByteArray(8_650_752) { 0xFF.toByte() }))
        assertEquals(Status.Unformatted, card.status)
        assertEquals(emptyList<CardSave>(), card.saves)
    }

    @Test
    fun `too short files are unreadable, also when they are all 0xFF`() {
        assertEquals(Status.Unreadable, Ps2MemoryCard.read(file(ByteArray(0), "empty.ps2")).status)
        assertEquals(Status.Unreadable, Ps2MemoryCard.read(file(ByteArray(100) { 0xFF.toByte() }, "short.ps2")).status)
        assertEquals(Status.Unreadable, Ps2MemoryCard.read(file(ByteArray(4096) { 0xFF.toByte() }, "small.ps2")).status)
        // A good superblock, but the file ends before the card does.
        val whole = build(CardBuilder(), listOf(dmc3)).finish()
        assertEquals(Status.Unreadable, Ps2MemoryCard.read(file(whole.copyOf(whole.size / 2), "cut.ps2")).status)
    }

    @Test
    fun `a broken superblock is unreadable`() {
        assertEquals(Status.Unreadable, Ps2MemoryCard.read(file(build(CardBuilder(), listOf(dmc3)).finish(magic = "Sony PS1 Memory Card Format "), "a.ps2")).status)
        assertEquals(Status.Unreadable, Ps2MemoryCard.read(file(build(CardBuilder(), listOf(dmc3)).finish(pageLen = 0), "b.ps2")).status)
        assertEquals(Status.Unreadable, Ps2MemoryCard.read(file(build(CardBuilder(), listOf(dmc3)).finish(ifc0 = 999_999), "c.ps2")).status)
        assertEquals(Status.Unreadable, Ps2MemoryCard.read(file(ByteArray(8_650_752) { (it * 7).toByte() }, "d.ps2")).status)
    }

    @Test
    fun `a FAT loop in the root directory is unreadable and does not hang`() {
        // Seven root entries need four clusters; the chain goes 0 -> 1 -> 0 -> 1 -> ... instead.
        val looped = build(CardBuilder(), List(5) { CardSaveSpec("BESLES-5555${it}X", iconSys("L$it")) }, rootClusters = listOf(0, 1, 2, 3))
        looped.link(1, CardBuilder.ALLOCATED or 0)
        assertEquals(Status.Unreadable, Ps2MemoryCard.read(file(looped.finish())).status)
    }

    @Test
    fun `a root chain that ends too early is unreadable`() {
        val cut = build(CardBuilder(), List(5) { CardSaveSpec("BESLES-6666${it}X", iconSys("C$it")) }, rootClusters = listOf(0, 1, 2, 3))
        cut.link(1, CardBuilder.END)
        assertEquals(Status.Unreadable, Ps2MemoryCard.read(file(cut.finish())).status)
    }

    @Test
    fun `a save folder with a broken chain is listed without a title`() {
        val builder = build(CardBuilder(), listOf(dmc3.copy(iconClusters = listOf(200))))
        builder.link(200, CardBuilder.FREE) // icon.sys points into a free cluster
        val card = Ps2MemoryCard.read(file(builder.finish()))
        assertEquals(Status.Formatted, card.status)
        assertEquals("BESLES-54186DMC3SE", card.saves.single().folder)
        assertNull(card.saves.single().title)
    }

    @Test
    fun `a missing file or a folder is unreadable`() {
        assertEquals(Status.Unreadable, Ps2MemoryCard.read(File(tmp.root, "nope.ps2")).status)
        assertEquals(Status.Unreadable, Ps2MemoryCard.read(tmp.newFolder("Folder.ps2")).status)
    }

    @Test
    fun `reading never changes the card`() {
        val bytes = build(CardBuilder(), listOf(dmc3)).finish()
        val card = file(bytes)
        card.setLastModified(1_700_000_000_000)
        Ps2MemoryCard.read(card)
        assertArrayEquals(bytes, card.readBytes())
        assertEquals(1_700_000_000_000, card.lastModified())
    }

    // --- Serial -------------------------------------------------------------------------------------

    @Test
    fun `the serial comes from the folder name`() {
        assertEquals("SLES-54186", Ps2MemoryCard.serial("BESLES-54186DMC3SE"))
        assertEquals("SLUS-21050", Ps2MemoryCard.serial("BASLUS-21050GAME"))
        assertEquals("SLPM-65000", Ps2MemoryCard.serial("BISLPM-65000"))
        assertEquals("SCES-50000", Ps2MemoryCard.serial("BESCES-50000ABC"))
        assertNull(Ps2MemoryCard.serial("ICONS"))
        assertNull(Ps2MemoryCard.serial("BESLES54186"))
        assertNull(Ps2MemoryCard.serial("XESLES-54186"))
    }
}
