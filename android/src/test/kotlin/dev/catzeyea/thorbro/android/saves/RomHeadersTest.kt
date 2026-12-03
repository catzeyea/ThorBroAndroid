package dev.catzeyea.thorbro.android.saves

import dev.catzeyea.thorbro.android.saves.RomHeaders.Platform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The header readers on headers built byte by byte here (no real ROMs in the repo). Offsets as
 * checked on the Thor's own ROMs: 3DS .3ds/.cci, Wii .rvz and a Wii save's banner.bin.
 */
class RomHeadersTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun file(bytes: ByteArray, name: String = "game.bin") = tmp.newFile(name).apply { writeBytes(bytes) }

    private fun ByteArray.put(offset: Int, value: ByteArray) = value.copyInto(this, offset)
    private fun ByteArray.putText(offset: Int, text: String) = put(offset, text.toByteArray(Charsets.ISO_8859_1))
    private fun ByteArray.putLe32(offset: Int, value: Int) = put(offset, ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array())
    private fun ByteArray.putLe64(offset: Int, value: Long) = put(offset, ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(value).array())
    private fun ByteArray.putBe32(offset: Int, value: Int) = put(offset, ByteBuffer.allocate(4).putInt(value).array())

    // --- 3DS ------------------------------------------------------------------------------------

    private val ncchAt = 0x20 * 0x200 // partition 0 at 32 media units, as in the Thor's ROMs
    private val exefsAt = ncchAt + 2 * 0x200
    private val iconAt = exefsAt + 0x200 + 0x200

    /**
     * A .3ds / .cci image: NCSD, NCCH of partition 0, ExeFS with `.code` and `icon`, and the SMDH.
     * Titles per language: [titles] index -> (short, long).
     */
    private fun n3dsImage(
        titleId: Long = 0x0004000000055D00L,
        noCrypto: Boolean = true,
        withIcon: Boolean = true,
        titles: Map<Int, Pair<String, String>> = mapOf(0 to ("ポケットモンスター Ｘ" to "ポケットモンスター Ｘ"), 1 to ("Pokémon X" to "Pokémon X")),
    ): ByteArray {
        val image = ByteArray(iconAt + 0x36C0)
        image.putText(0x100, "NCSD")
        image.putLe64(0x108, titleId)
        image.putLe32(0x120, ncchAt / 0x200)
        image.putLe32(0x124, (image.size - ncchAt) / 0x200)
        image.putText(ncchAt + 0x100, "NCCH")
        image.putLe64(ncchAt + 0x118, titleId)
        image[ncchAt + 0x18F] = if (noCrypto) 0x04 else 0x00
        image.putLe32(ncchAt + 0x1A0, (exefsAt - ncchAt) / 0x200)
        image.putLe32(ncchAt + 0x1A4, 0x40)
        image.putText(exefsAt, ".code")
        image.putLe32(exefsAt + 8, 0)
        image.putLe32(exefsAt + 12, 0x200)
        if (withIcon) {
            image.putText(exefsAt + 16, "icon")
            image.putLe32(exefsAt + 16 + 8, 0x200)
            image.putLe32(exefsAt + 16 + 12, 0x36C0)
        }
        image.putText(iconAt, "SMDH")
        for ((language, title) in titles) {
            val entry = iconAt + 8 + language * 0x200
            image.put(entry, title.first.toByteArray(Charsets.UTF_16LE))
            image.put(entry + 0x80, title.second.toByteArray(Charsets.UTF_16LE))
        }
        return image
    }

    @Test
    fun `a 3DS image gives its title ID and the English long title, a line break becomes a space`() {
        val image = n3dsImage(0x00040000000D5A00L, titles = mapOf(0 to ("マリオ" to "マリオ＆ルイージRPG4"), 1 to ("Mario & Luigi" to "Mario & Luigi\nDream Team")))
        assertEquals(RomHeaders.N3dsHeader("00040000000D5A00", "Mario & Luigi Dream Team"), RomHeaders.n3ds(file(image, "game.3ds")))
    }

    @Test
    fun `a 3DS image without a long title uses the short one`() {
        val image = n3dsImage(titles = mapOf(1 to ("Pokémon X" to "")))
        assertEquals("Pokémon X", RomHeaders.n3ds(file(image))!!.name)
    }

    @Test
    fun `an encrypted 3DS image gives its title ID, the name stays empty`() {
        assertEquals(RomHeaders.N3dsHeader("0004000000055D00", ""), RomHeaders.n3ds(file(n3dsImage(noCrypto = false))))
    }

    @Test
    fun `a 3DS image without an icon in its ExeFS gives its title ID, the name stays empty`() {
        assertEquals(RomHeaders.N3dsHeader("0004000000055D00", ""), RomHeaders.n3ds(file(n3dsImage(withIcon = false))))
    }

    @Test
    fun `a 3DS image that ends after the NCSD header gives its title ID, the name stays empty`() {
        val image = n3dsImage().copyOf(0x200)
        assertEquals(RomHeaders.N3dsHeader("0004000000055D00", ""), RomHeaders.n3ds(file(image)))
    }

    @Test
    fun `a 3DS image whose partition table points far past the end gives its title ID, the name stays empty`() {
        val image = n3dsImage().also { it.putLe32(0x120, Int.MAX_VALUE) }
        assertEquals(RomHeaders.N3dsHeader("0004000000055D00", ""), RomHeaders.n3ds(file(image)))
    }

    @Test
    fun `a 3DS image with a wrong magic, a zero title ID, too short or empty gives null`() {
        assertNull(RomHeaders.n3ds(file(n3dsImage().also { it.putText(0x100, "NCSX") }, "a")))
        assertNull(RomHeaders.n3ds(file(n3dsImage(titleId = 0L), "b")))
        assertNull(RomHeaders.n3ds(file(n3dsImage().copyOf(0x10F), "c")))
        assertNull(RomHeaders.n3ds(file(ByteArray(0), "d")))
        assertNull(RomHeaders.n3ds(File(tmp.root, "missing.3ds")))
        assertNull(RomHeaders.n3ds(tmp.newFolder("folder.3ds")))
    }

    // --- Wii and GameCube discs ------------------------------------------------------------------

    /** The first 0x80 bytes of a disc: game ID at 0, magic at 0x18 (Wii) or 0x1C (GameCube), title at 0x20. */
    private fun discHeader(gameId: String, title: ByteArray, platform: Platform): ByteArray {
        val header = ByteArray(0x80)
        header.putText(0, gameId)
        if (platform == Platform.Wii) header.putBe32(0x18, 0x5D1C9EA3) else header.putBe32(0x1C, 0xC2339F3D.toInt())
        header.put(0x20, title)
        return header
    }

    private fun discHeader(gameId: String, title: String, platform: Platform) = discHeader(gameId, title.toByteArray(Charsets.ISO_8859_1), platform)

    private fun iso(header: ByteArray) = ByteArray(0x8000).also { it.put(0, header) }

    /** WIA or RVZ ([magic]): header 1, then the disc struct with disc_type at 0x48 and the disc header copy at 0x58. */
    private fun wiaOrRvz(magic: String, header: ByteArray, platform: Platform): ByteArray {
        val image = ByteArray(0x200)
        image.putText(0, magic)
        image[3] = 1
        image.putBe32(4, 0x01000000)
        image.putBe32(0x48, if (platform == Platform.Wii) 2 else 1)
        image.putBe32(0x4C, 5)
        image.put(0x58, header)
        return image
    }

    /** WBFS: magic, sector count, hd_sector_shift at 8; the disc header copy at 1 << shift. */
    private fun wbfs(header: ByteArray, shift: Int = 9): ByteArray {
        val image = ByteArray((1 shl shift) + 0x200)
        image.putText(0, "WBFS")
        image.putBe32(4, 1234)
        image[8] = shift.toByte()
        image[9] = 21
        image.put(1 shl shift, header)
        return image
    }

    @Test
    fun `a Wii ISO gives game ID, title and platform`() {
        val header = discHeader("RK5P01", "Kirby's Epic Yarn", Platform.Wii)
        assertEquals(RomHeaders.DiscHeader("RK5P01", "Kirby's Epic Yarn", Platform.Wii), RomHeaders.disc(file(iso(header), "kirby.iso")))
    }

    @Test
    fun `a GameCube ISO gives game ID, title and platform`() {
        val header = discHeader("GALE01", "Super Smash Bros Melee", Platform.GameCube)
        assertEquals(RomHeaders.DiscHeader("GALE01", "Super Smash Bros Melee", Platform.GameCube), RomHeaders.disc(file(iso(header), "melee.iso")))
    }

    @Test
    fun `a Japanese GameCube title is read as Shift-JIS`() {
        val header = discHeader("GALJ01", "大乱闘スマッシュブラザーズDX".toByteArray(charset("Shift_JIS")), Platform.GameCube)
        assertEquals("大乱闘スマッシュブラザーズDX", RomHeaders.disc(file(iso(header)))!!.title)
    }

    @Test
    fun `an RVZ image gives game ID and title from its disc header copy`() {
        val header = discHeader("S7DP52", "Angry Birds Star Wars", Platform.Wii)
        assertEquals(RomHeaders.DiscHeader("S7DP52", "Angry Birds Star Wars", Platform.Wii), RomHeaders.disc(file(wiaOrRvz("RVZ", header, Platform.Wii), "birds.rvz")))
    }

    @Test
    fun `a WIA image gives game ID and title from its disc header copy`() {
        val header = discHeader("GZLE01", "The Legend of Zelda The Wind Waker", Platform.GameCube)
        assertEquals(RomHeaders.DiscHeader("GZLE01", "The Legend of Zelda The Wind Waker", Platform.GameCube), RomHeaders.disc(file(wiaOrRvz("WIA", header, Platform.GameCube), "zelda.wia")))
    }

    @Test
    fun `a WBFS image gives game ID and title from the disc header at 1 shl hd_sector_shift`() {
        val header = discHeader("SMNP01", "NEW SUPER MARIO BROS. Wii", Platform.Wii)
        val expected = RomHeaders.DiscHeader("SMNP01", "NEW SUPER MARIO BROS. Wii", Platform.Wii)
        assertEquals(expected, RomHeaders.disc(file(wbfs(header), "a.wbfs")))
        assertEquals(expected, RomHeaders.disc(file(wbfs(header, shift = 12), "b.wbfs")))
    }

    @Test
    fun `a disc without the Wii or GameCube magic, or with a wrong container magic, gives null`() {
        val noMagic = discHeader("RK5P01", "Kirby's Epic Yarn", Platform.Wii).also { it.putBe32(0x18, 0) }
        assertNull(RomHeaders.disc(file(iso(noMagic), "a.iso")))
        val wrongContainer = wiaOrRvz("RVY", discHeader("S7DP52", "Angry Birds Star Wars", Platform.Wii), Platform.Wii)
        assertNull(RomHeaders.disc(file(wrongContainer, "b.rvz")))
        val wrongVersion = wiaOrRvz("RVZ", discHeader("S7DP52", "Angry Birds Star Wars", Platform.Wii), Platform.Wii).also { it[3] = 2 }
        assertNull(RomHeaders.disc(file(wrongVersion, "c.rvz")))
    }

    @Test
    fun `a disc whose game ID is not 6 capital letters or digits gives null`() {
        assertNull(RomHeaders.disc(file(iso(discHeader("rk5p01", "Kirby", Platform.Wii)), "a.iso")))
        assertNull(RomHeaders.disc(file(iso(discHeader("RK5P\u0000\u0000", "Kirby", Platform.Wii)), "b.iso")))
    }

    @Test
    fun `a disc that is too short or broken gives null and does not throw`() {
        val header = discHeader("RK5P01", "Kirby's Epic Yarn", Platform.Wii)
        assertNull(RomHeaders.disc(file(header.copyOf(0x30), "a.iso")))
        assertNull(RomHeaders.disc(file(wiaOrRvz("RVZ", header, Platform.Wii).copyOf(0x80), "b.rvz")))
        assertNull(RomHeaders.disc(file(wbfs(header).copyOf(0x220), "c.wbfs")))
        assertNull(RomHeaders.disc(file(wbfs(header).also { it[8] = 40 }, "d.wbfs")))
        assertNull(RomHeaders.disc(file(wbfs(header).also { it[8] = -1 }, "e.wbfs")))
        assertNull(RomHeaders.disc(file(ByteArray(0), "f.iso")))
        assertNull(RomHeaders.disc(File(tmp.root, "missing.iso")))
    }

    // --- Wii save banner ---------------------------------------------------------------------------

    /** A Wii save's `data/banner.bin`: magic WIBN, flags, speed, 22 unused bytes, name at 0x20, description at 0x60 (UTF-16BE). */
    private fun banner(name: String, description: String = "Kirby like you've never seen!"): ByteArray {
        val bytes = ByteArray(0xA0 + 0x6000)
        bytes.putText(0, "WIBN")
        bytes.put(0x20, name.toByteArray(Charsets.UTF_16BE))
        bytes.put(0x60, description.toByteArray(Charsets.UTF_16BE))
        return bytes
    }

    @Test
    fun `a Wii save banner gives the game's name`() {
        assertEquals("Kirby's Epic Yarn", RomHeaders.wiiBannerName(file(banner("Kirby's Epic Yarn"), "banner.bin")))
    }

    @Test
    fun `a Wii save banner with a wrong magic, an empty name, too short or missing gives null`() {
        assertNull(RomHeaders.wiiBannerName(file(banner("Kirby").also { it.putText(0, "WIBM") }, "a.bin")))
        assertNull(RomHeaders.wiiBannerName(file(banner(""), "b.bin")))
        assertNull(RomHeaders.wiiBannerName(file(banner("Kirby").copyOf(0x30), "c.bin")))
        assertNull(RomHeaders.wiiBannerName(File(tmp.root, "missing.bin")))
    }
}
