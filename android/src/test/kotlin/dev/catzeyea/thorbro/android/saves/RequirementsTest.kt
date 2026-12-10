package dev.catzeyea.thorbro.android.saves

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class RequirementsTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val eden get() = Emulators.ALL.single { it.label == "Eden" }
    private val ps2 get() = Emulators.ALL.single { it.packageName == Emulators.AETHERSX2_PACKAGE }

    private fun file(path: String) = File(tmp.root, path).also { it.parentFile.mkdirs(); it.writeText("x") }

    @Test
    fun `an emulator that is not installed is not checked`() {
        assertTrue(Requirements.check(eden, tmp.root).isEmpty())
    }

    @Test
    fun `yuzu fork without keys and firmware reports both`() {
        file("${eden.packageName}/files/other.txt")
        val missing = Requirements.check(eden, tmp.root)
        assertEquals(listOf("keys (prod.keys)", "firmware"), missing.map { it.what })
    }

    @Test
    fun `yuzu fork with keys and firmware is fine`() {
        file("${eden.packageName}/files/keys/prod.keys")
        file("${eden.packageName}/files/nand/system/Contents/registered/abc.nca")
        assertTrue(Requirements.check(eden, tmp.root).isEmpty())
    }

    @Test
    fun `ps2 needs a file in the bios folder`() {
        file("${ps2.packageName}/files/memcards/Mcd001.ps2")
        assertEquals(listOf("BIOS"), Requirements.check(ps2, tmp.root).map { it.what })
        file("${ps2.packageName}/files/bios/scph.bin")
        assertTrue(Requirements.check(ps2, tmp.root).isEmpty())
    }

    @Test
    fun `other emulators are not checked`() {
        val dolphin = Emulators.ALL.single { it.packageName == Emulators.DOLPHIN_PACKAGE }
        file("${dolphin.packageName}/files/x")
        assertTrue(Requirements.check(dolphin, tmp.root).isEmpty())
    }
}
