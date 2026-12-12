package dev.catzeyea.thorbro.android.pick

import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import dev.catzeyea.thorbro.android.files.FileNames
import dev.catzeyea.thorbro.android.files.GameLibrary
import dev.catzeyea.thorbro.android.files.KnownSystems
import dev.catzeyea.thorbro.android.files.StorageRoot
import dev.catzeyea.thorbro.android.saves.Emulators
import java.io.File

/**
 * Where the file picker starts, and what it offers. Pure logic (plus `isDirectory` checks), so it can
 * be unit-tested without a device.
 *
 * Another app (e.g. an emulator) asks for a file with ACTION_GET_CONTENT and the user picks ThorBro.
 * Android tells ThorBro which app asked (the calling package). From that ThorBro guesses the system
 * ([systemFor]) and opens the matching library folder ([start]).
 */
object PickTarget {

    /** Why the picker opened where it did. Shown to the user, so the guess is never a mystery. */
    enum class Reason {
        /** The folder this app picked from last time, inside its system's library. */
        LastPick,

        /** The library folder of the system the calling app plays. */
        Library,

        /** The folder this app picked from last time (the system is unknown). */
        LastPickUnknownSystem,

        /** Nothing better known: the Download folder. */
        Download,

        /** Not even Download exists: the list of places. */
        Places,
    }

    data class Start(val folder: File?, val reason: Reason)

    /** A shortcut on the picker's first page ("Places"). */
    data class Place(val label: String, val subtitle: String, val folder: File)

    /**
     * The system ("switch", "n3ds", ...) the app [callerPackage] plays. Only emulators ThorBro already
     * knows from the Saves tab ([Emulators.ALL]) are recognised; other apps give null.
     */
    fun systemFor(callerPackage: String?): String? {
        if (callerPackage.isNullOrBlank()) return null
        return Emulators.ALL.firstOrNull { it.packageName == callerPackage }?.system
    }

    /** All existing folders that hold [system], main library first (see [GameLibrary.foldersFor]). */
    fun libraryFolders(system: String, libraries: List<GameLibrary>): List<File> =
        libraries.flatMap { library -> library.foldersFor(system).map { File(library.path, it) } }
            .filter { it.isDirectory }

    /**
     * The folder the picker opens first:
     *
     * 1. System known and the last pick of this app lies inside one of its library folders: that folder
     *    (e.g. a sub folder like ROMs/switch/Updates).
     * 2. System known: its first library folder.
     * 3. System unknown: the last pick of this app, if the folder still exists.
     * 4. The Download folder.
     * 5. Nothing: the places list (null folder).
     */
    fun start(remembered: File?, system: String?, libraries: List<GameLibrary>, download: File?): Start {
        val lastPick = remembered?.takeIf { it.isDirectory }
        if (system != null) {
            val folders = libraryFolders(system, libraries)
            if (lastPick != null && folders.any { FileNames.isInside(it, lastPick) }) return Start(lastPick, Reason.LastPick)
            folders.firstOrNull()?.let { return Start(it, Reason.Library) }
        }
        if (lastPick != null) return Start(lastPick, Reason.LastPickUnknownSystem)
        if (download != null && download.isDirectory) return Start(download, Reason.Download)
        return Start(null, Reason.Places)
    }

    /**
     * The first page of the picker: the guessed system's folders, every library, Download and the
     * storages. Each folder appears once, in that order.
     */
    fun places(system: String?, libraries: List<GameLibrary>, download: File?, storages: List<StorageRoot>): List<Place> {
        val result = mutableListOf<Place>()
        val seen = mutableSetOf<String>()
        fun add(label: String, subtitle: String, folder: File) {
            if (folder.isDirectory && seen.add(folder.absoluteFile.normalize().path)) result += Place(label, subtitle, folder)
        }
        if (system != null) {
            val name = KnownSystems.byId(system)?.full ?: system
            for (library in libraries) {
                for (folder in library.foldersFor(system)) add(name, "${library.label} · ROMs/$folder", File(library.path, folder))
            }
        }
        for (library in libraries) add(L10n.s(R.string.pick_game_library), "${library.label} · ROMs", library.path)
        if (download != null) add("Download", download.path, download)
        for (storage in storages) add(storage.label, storage.root.path, storage.root)
        return result
    }

    /**
     * The folder above [folder], or null (= places) if [folder] is a storage root or lies on no
     * known storage.
     */
    fun parentOf(folder: File, storages: List<StorageRoot>): File? {
        val storage = storages.filter { FileNames.isInside(it.root, folder) }.maxByOrNull { it.root.path.length } ?: return null
        if (storage.root.absoluteFile.normalize() == folder.absoluteFile.normalize()) return null
        return folder.absoluteFile.normalize().parentFile
    }

    /** One line for the header that says why the picker opened here. */
    fun reasonText(reason: Reason, systemName: String?, appLabel: String?): String {
        val app = appLabel ?: L10n.s(R.string.pick_this_app)
        return when (reason) {
            Reason.LastPick -> L10n.s(R.string.pick_r_last, systemName, app)
            Reason.Library -> L10n.s(R.string.pick_r_library, systemName, app, systemName)
            Reason.LastPickUnknownSystem -> L10n.s(R.string.pick_r_last_unknown, app)
            Reason.Download -> L10n.s(R.string.pick_r_download, app)
            Reason.Places -> L10n.s(R.string.pick_r_places)
        }
    }
}

/**
 * Which files the picker shows for the MIME types the other app asked for.
 *
 * Games and saves have no reliable MIME type (Android knows nothing about .nsp or .3ds), so
 * any "application/..." type and the wildcard type ("any/any") show every file. Only concrete
 * families like "image/any" or "text/plain" hide files whose type doesn't match.
 * (Comments here avoid the real wildcard spelling: a slash next to a star would end or nest this comment.)
 */
object MimeFilter {

    fun accepts(fileName: String, requested: List<String>, mimeOf: (extWithoutDot: String) -> String?): Boolean {
        val types = requested.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        if (types.isEmpty()) return true
        if (types.any { it == "*/*" || it == "*" || it.startsWith("application/") }) return true
        val ext = FileNames.extOf(fileName).removePrefix(".")
        if (ext.isEmpty()) return false
        val mime = mimeOf(ext)?.lowercase() ?: return false
        return types.any { type -> if (type.endsWith("/*")) mime.startsWith(type.dropLast(1)) else mime == type }
    }
}
