package dev.catzeyea.thorbro.android.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import dev.catzeyea.thorbro.android.device.Storages
import dev.catzeyea.thorbro.android.files.EsdeInfo
import dev.catzeyea.thorbro.android.files.GameLibrary
import dev.catzeyea.thorbro.android.files.Libraries
import dev.catzeyea.thorbro.android.files.StorageRoot
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * State of "Game folders" (menu, issue #34): ES-DE info for the main games folder, and new game
 * folders for a Thor without ES-DE. The work itself is [EsdeInfo]; this only loads and runs it on IO.
 */
class GameFoldersController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val notify: (String, Boolean) -> Unit,
) {
    var storages by mutableStateOf<List<StorageRoot>>(emptyList())
        private set
    /** The main games folder (most games), or null on a Thor without one. */
    var library by mutableStateOf<GameLibrary?>(null)
        private set
    var plan by mutableStateOf<List<EsdeInfo.PlanItem>>(emptyList())
        private set
    /** Where new folders go when there is no games folder yet: index into [storages]. */
    var storageIndex by mutableStateOf(0)
    /** Systems ticked for "Create game folders". */
    var chosen by mutableStateOf(EsdeInfo.COMMON_SYSTEMS.toSet())
    var busy by mutableStateOf(false)
        private set

    /** The ROMs folder new system folders go into: the games folder, else `<storage>/ROMs`. */
    val romsDir: File? get() = library?.path ?: storages.getOrNull(storageIndex)?.let { File(it.root, Libraries.ROMS) }

    val toWrite: Int get() = plan.count { it.action == EsdeInfo.Action.Create }

    /** Ticked systems that don't have a folder yet. */
    val toCreate: List<String> get() = EsdeInfo.COMMON_SYSTEMS.filter { it in chosen && !exists(it) }

    fun exists(id: String): Boolean = romsDir?.let { File(it, id).isDirectory } == true ||
        library?.foldersFor(id)?.isNotEmpty() == true

    fun toggle(id: String) {
        chosen = if (id in chosen) chosen - id else chosen + id
    }

    fun refresh() {
        scope.launch {
            val (found, main, items) = withContext(Dispatchers.IO) {
                val found = Storages.list(context)
                val main = Libraries.find(found).firstOrNull()
                Triple(found, main, main?.let { EsdeInfo.plan(it.path) }.orEmpty())
            }
            storages = found
            library = main
            plan = items
            storageIndex = storageIndex.coerceIn(0, (found.size - 1).coerceAtLeast(0))
        }
    }

    fun writeInfo() {
        if (busy || toWrite == 0) return
        busy = true
        scope.launch {
            val outcomes = withContext(Dispatchers.IO) { EsdeInfo.write(EsdeInfo.plan(library?.path ?: return@withContext emptyList<EsdeInfo.Outcome>())) }
            busy = false
            notify(EsdeInfo.summary(outcomes, L10n.s(R.string.gf_info_written)), outcomes.any { it is EsdeInfo.Outcome.Failed })
            refresh()
        }
    }

    fun createFolders() {
        val roms = romsDir ?: return
        val ids = toCreate
        if (busy || ids.isEmpty()) return
        busy = true
        scope.launch {
            val outcomes = withContext(Dispatchers.IO) { EsdeInfo.create(roms, ids) }
            busy = false
            notify(EsdeInfo.summary(outcomes, L10n.s(R.string.gf_folders_ready)), outcomes.any { it is EsdeInfo.Outcome.Failed })
            refresh()
        }
    }
}
