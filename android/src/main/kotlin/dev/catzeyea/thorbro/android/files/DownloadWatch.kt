package dev.catzeyea.thorbro.android.files

import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import java.io.File

/**
 * The light check behind the "new downloads" notification (issue #53). It looks at the file names of
 * one folder only (no file is opened, no header read, no sub folder entered): a file counts as a new
 * game when it lies directly in the folder, is not hidden, is not an unfinished download, was changed
 * after [since] and a minute or more ago (so it is not still growing), and is an archive or has an
 * extension one of the library's systems lists. Whether it can really be sorted is for the scan.
 */
object DownloadWatch {

    /** A file must be at least this old to count (a download that is still being written changes all the time). */
    const val SETTLE_MILLIS = 60_000L

    fun newGames(folder: File, library: GameLibrary?, since: Long, now: Long): List<File> {
        if (library == null) return emptyList()
        val known = library.systems.values.flatMap { it.exts }.map { it.lowercase() }.toSet()
        return folder.listFiles().orEmpty().filter { file ->
            val ext = FileNames.extOf(file.name).lowercase()
            file.isFile &&
                !file.name.startsWith(".") &&
                !FileNames.isUnfinishedName(file.name) &&
                file.lastModified() > since &&
                now - file.lastModified() >= SETTLE_MILLIS &&
                (ext in Classifier.ARCHIVES || ext in known) &&
                ext !in Classifier.MEDIA_EXTS
        }.sortedBy { it.name.lowercase() }
    }

    /** The notification text: "3 new games in Download. Sort them now?" */
    fun message(count: Int, folderName: String): String =
        L10n.p(R.plurals.watch_message, count, count, folderName)
}
