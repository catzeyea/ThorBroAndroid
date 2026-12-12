package dev.catzeyea.thorbro.android.files

import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import java.io.File
import java.io.IOException
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files

/**
 * ES-DE `systeminfo.txt` files and game folders on the Thor (issue #34). Same format, same rules
 * and same "common systems" as the PC app (ThorBro `src/esde_import.rs`); keep both in sync.
 *
 * - **Write ES-DE info:** [plan] lists the folders of a games folder; recognized systems without a
 *   `systeminfo.txt` get one from [write]. Unknown folders and ROM files are never touched, and an
 *   existing info file is always kept.
 * - **Create game folders:** [create] makes `<ROMs>/<system>` with its info file for the chosen
 *   systems, so a Thor without ES-DE gets a library that Scan can sort into.
 *
 * Every file is written to a temp name first and then moved into place without replacing; a
 * failure in one folder doesn't stop the others. Pure Kotlin (JVM tests).
 */
object EsdeInfo {

    const val INFO_FILE = Libraries.SYSTEM_INFO
    private const val TEMP_SUFFIX = ".thorbro-tmp"

    /** The consoles ticked at first in "Create game folders" (same list as the PC app). */
    val COMMON_SYSTEMS = listOf(
        "nes", "snes", "n64", "gc", "wii", "wiiu", "switch", "gb", "gbc", "gba", "nds", "n3ds",
        "psx", "ps2", "psp", "psvita", "megadrive", "dreamcast",
    )

    /**
     * Content of a `systeminfo.txt`, laid out as ES-DE writes it (SystemData::createSystemDirectories):
     * header line, value on the next line, a blank line between sections. Extensions in lower and
     * upper case, like ES-DE. ThorBro doesn't know ES-DE's launch command or scraping platform:
     * "None defined", as ES-DE writes for a missing value; theme folder = system id.
     */
    fun content(system: KnownSystem): String {
        val exts = system.exts.flatMap { listOf(it, it.uppercase()) }.joinToString(" ")
        val sections = listOf(
            "System name:" to system.id,
            "Full system name:" to system.full,
            "Supported file extensions:" to exts,
            "Launch command:" to "None defined",
            "Platform (for scraping):" to "None defined",
            "Theme folder:" to system.id,
        )
        return sections.joinToString("\n") { (header, value) -> "$header\n$value\n" }
    }

    enum class Action { Create, Exists, Unknown }

    data class PlanItem(val folder: File, val system: KnownSystem?, val action: Action)

    /** The direct, not hidden sub folders of [games], with what [write] would do in each. */
    fun plan(games: File): List<PlanItem> =
        games.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") }?.sortedBy { it.name.lowercase() }.orEmpty().map { dir ->
            val system = KnownSystems.byFolderName(dir.name)
            val action = when {
                system == null -> Action.Unknown
                File(dir, INFO_FILE).exists() -> Action.Exists
                else -> Action.Create
            }
            PlanItem(dir, system, action)
        }

    sealed interface Outcome {
        val name: String
        data class Written(override val name: String) : Outcome
        /** The info file was there already (kept as it is). */
        data class Kept(override val name: String) : Outcome
        data class Failed(override val name: String, val reason: String) : Outcome
    }

    /** Writes the info file into every [Action.Create] item. Checks again right before writing. */
    fun write(items: List<PlanItem>): List<Outcome> = items.filter { it.action == Action.Create }.map { item ->
        writeInfo(item.folder, item.system!!)
    }

    /**
     * Creates `<roms>/<id>` with its info file for every known id in [ids] (unknown ids are left out).
     * An existing folder is used as it is, and an existing info file is kept.
     */
    fun create(roms: File, ids: List<String>): List<Outcome> = ids.mapNotNull(KnownSystems::byId).map { system ->
        val dir = File(roms, system.id)
        try {
            Files.createDirectories(dir.toPath())
            writeInfo(dir, system)
        } catch (e: IOException) {
            Outcome.Failed(system.id, e.message ?: e.javaClass.simpleName)
        }
    }

    private fun writeInfo(dir: File, system: KnownSystem): Outcome {
        val target = File(dir, INFO_FILE)
        if (target.exists()) return Outcome.Kept(dir.name)
        val temp = File(dir, INFO_FILE + TEMP_SUFFIX)
        return try {
            temp.writeText(content(system))
            // Never replaces: if a systeminfo.txt appeared meanwhile, it wins.
            Files.move(temp.toPath(), target.toPath())
            Outcome.Written(dir.name)
        } catch (e: FileAlreadyExistsException) {
            temp.delete()
            Outcome.Kept(dir.name)
        } catch (e: IOException) {
            temp.delete()
            Outcome.Failed(dir.name, e.message ?: e.javaClass.simpleName)
        }
    }

    /** "Wrote 3 info files, 1 kept, 1 failed (wii: …)". */
    fun summary(outcomes: List<Outcome>, written: String): String {
        val done = outcomes.count { it is Outcome.Written }
        val kept = outcomes.count { it is Outcome.Kept }
        val failed = outcomes.filterIsInstance<Outcome.Failed>()
        return buildList {
            add("$written $done")
            if (kept > 0) add(L10n.s(R.string.esde_already_there, kept))
            if (failed.isNotEmpty()) add(L10n.s(R.string.esde_failed, failed.size, failed.joinToString { "${it.name}: ${it.reason}" }))
        }.joinToString(", ")
    }
}
