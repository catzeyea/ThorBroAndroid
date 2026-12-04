package dev.catzeyea.thorbro.android.ui

import dev.catzeyea.thorbro.android.saves.Backup
import dev.catzeyea.thorbro.android.saves.EmulatorSpec
import dev.catzeyea.thorbro.android.saves.Emulators
import dev.catzeyea.thorbro.android.saves.IdRule
import dev.catzeyea.thorbro.android.saves.NameRule
import dev.catzeyea.thorbro.android.saves.RootRule
import dev.catzeyea.thorbro.android.saves.SaveEntry
import dev.catzeyea.thorbro.android.saves.UnitRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Level 1 of the Saves tab: one card per console, built from the emulators' systems. */
class SaveConsolesTest {

    private fun emulator(label: String) = Emulators.ALL.single { it.label == label }
    private val eden = emulator("Eden")
    private val edenDuo = emulator("Eden Duo")
    private val peanuts = emulator("Peanuts")
    private val vita3k = emulator("Vita3K")
    private val melonDs = emulator("melonDS")

    private fun save(id: String, emulator: EmulatorSpec, backedUp: Boolean = false) =
        SaveEntry(id, id, emulator, File("/x/$id"), if (backedUp) listOf(Backup(File("/b/$id"), 1L, "")) else emptyList())

    private fun byConsole(list: List<ConsoleSaves>) = list.associateBy { it.console }

    @Test
    fun `systems map to consoles, unknown systems to Other`() {
        assertEquals(Console.Switch, Console.forSystem("switch"))
        assertEquals(Console.Vita, Console.forSystem("psvita"))
        assertEquals(Console.Ds, Console.forSystem("nds"))
        assertEquals(Console.N3ds, Console.forSystem("n3ds"))
        assertEquals(Console.WiiGameCube, Console.forSystem("wii"))
        assertEquals(Console.WiiGameCube, Console.forSystem("gc"))
        assertEquals(Console.Ps2, Console.forSystem("ps2"))
        assertEquals(Console.WiiU, Console.forSystem("wiiu"))
        assertEquals(Console.Other, Console.forSystem("dreamcast"))
    }

    @Test
    fun `the seven console cards are always there in design order, Other only with content`() {
        val consoles = groupByConsole(emptyList(), emptyList())
        assertEquals(
            listOf(Console.Switch, Console.Vita, Console.Ds, Console.N3ds, Console.WiiGameCube, Console.Ps2, Console.WiiU),
            consoles.map { it.console },
        )
        assertEquals(listOf("Switch", "PS Vita", "Nintendo DS", "3DS", "Wii/GameCube", "PS2", "Wii U"), consoles.map { it.console.label })
    }

    @Test
    fun `the Switch card collects its emulators in Emulators ALL order and counts their saves`() {
        val groups = listOf(
            EmulatorSaves(peanuts, listOf(save("0100000000010000", peanuts, backedUp = true))),
            EmulatorSaves(eden, listOf(save("0100000000020000", eden), save("0100000000030000", eden, backedUp = true))),
        )
        val switch = byConsole(groupByConsole(groups, listOf(eden, peanuts))).getValue(Console.Switch)
        assertEquals(listOf("Eden", "Peanuts"), switch.groups.map { it.emulator.label })
        assertEquals(3, switch.total)
        assertEquals(2, switch.backedUp)
        assertEquals("2 of 3 backed up", switch.status)
        assertEquals("Eden, Peanuts", switch.emulatorNames)
        assertEquals(ConsoleState.Ready, switch.state)
        assertTrue(switch.canOpen)
    }

    @Test
    fun `an installed emulator without saves is listed on its card`() {
        val groups = listOf(EmulatorSaves(edenDuo, listOf(save("0100000000020000", edenDuo))))
        val switch = byConsole(groupByConsole(groups, listOf(eden, edenDuo))).getValue(Console.Switch)
        assertEquals(listOf("Eden", "Eden Duo"), switch.groups.map { it.emulator.label })
        assertEquals(emptyList<SaveEntry>(), switch.groups.first().saves)
        assertEquals("0 of 1 backed up", switch.status)
    }

    @Test
    fun `installed emulators without any saves say no saves yet`() {
        val vita = byConsole(groupByConsole(emptyList(), listOf(vita3k))).getValue(Console.Vita)
        assertEquals(ConsoleState.Ready, vita.state)
        assertEquals("no saves yet", vita.status)
        assertTrue(vita.canOpen)
    }

    @Test
    fun `melonDS without a save location says save location not found`() {
        val groups = listOf(EmulatorSaves(melonDs, emptyList(), canChooseFolder = true, missing = true))
        val ds = byConsole(groupByConsole(groups, listOf(melonDs))).getValue(Console.Ds)
        assertEquals("save location not found", ds.status)
        assertTrue(ds.canChooseFolder)
        assertTrue(ds.canOpen)
    }

    @Test
    fun `a supported console without an installed emulator is not usable, nor is one without support`() {
        val consoles = byConsole(groupByConsole(emptyList(), listOf(eden)))
        val vita = consoles.getValue(Console.Vita)
        assertEquals(ConsoleState.NotInstalled, vita.state)
        assertEquals("no emulator installed", vita.status)
        assertFalse(vita.canOpen)
        // 3DS has Azahar and PS2 AetherSX2 / NetherSX2 now: without them installed, the cards say so.
        assertEquals(ConsoleState.NotInstalled, consoles.getValue(Console.N3ds).state)
        assertEquals(ConsoleState.NotInstalled, consoles.getValue(Console.Ps2).state)
        val wiiU = consoles.getValue(Console.WiiU)
        assertEquals(ConsoleState.ComingLater, wiiU.state)
        assertEquals("coming later", wiiU.status)
        assertFalse(wiiU.canOpen)
    }

    @Test
    fun `an installed emulator of another system shows the Other card`() {
        val other = EmulatorSpec(
            "test.dreamcast", "Flycast", "dreamcast",
            RootRule.AppData("files"), UnitRule.FolderPerId(IdRule.SwitchTitleId), NameRule.SwitchTitleIdInRomName,
        )
        val consoles = groupByConsole(emptyList(), listOf(other), Emulators.ALL + other)
        assertEquals(Console.Other, consoles.last().console)
        assertEquals("Flycast", consoles.last().emulatorNames)
        assertEquals(8, consoles.size)
    }

    @Test
    fun `level 2 has one section per emulator with saves, headings only from two of them`() {
        val groups = listOf(
            EmulatorSaves(eden, listOf(save("0100000000010000", eden))),
            EmulatorSaves(edenDuo, listOf(save("0100000000010000", edenDuo), save("0100000000020000", edenDuo))),
        )
        val switch = byConsole(groupByConsole(groups, listOf(eden, edenDuo, peanuts))).getValue(Console.Switch)
        assertEquals(listOf("Eden", "Eden Duo"), switch.sections.map { it.emulator.label }) // Peanuts: no saves, no section
        assertTrue(switch.showsHeadings)

        val vita = byConsole(groupByConsole(listOf(EmulatorSaves(vita3k, listOf(save("PCSE00001", vita3k)))), listOf(vita3k))).getValue(Console.Vita)
        assertEquals(1, vita.sections.size)
        assertFalse(vita.showsHeadings)

        val onlyEden = byConsole(groupByConsole(groups.take(1), listOf(eden, edenDuo))).getValue(Console.Switch)
        assertFalse(onlyEden.showsHeadings) // Eden Duo installed, but without saves
    }
}
