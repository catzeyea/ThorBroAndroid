package dev.catzeyea.thorbro.android.pick

import android.database.Cursor
import android.database.MatrixCursor
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract.Document
import android.provider.DocumentsContract.Root
import android.provider.DocumentsProvider
import android.webkit.MimeTypeMap
import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import dev.catzeyea.thorbro.android.device.Storages
import dev.catzeyea.thorbro.android.files.FileNames
import dev.catzeyea.thorbro.android.files.Libraries
import java.io.File
import java.io.FileNotFoundException

/**
 * Shows the game libraries (the `ROMs` folder of each storage) as places in Android's own file picker,
 * the one apps get with ACTION_OPEN_DOCUMENT and ACTION_OPEN_DOCUMENT_TREE. So an emulator that asks
 * that way still reaches the libraries in one tap ("ThorBro · Game library" on the left).
 *
 * Read-only on purpose: other apps can open files and list folders, but nothing can be created,
 * renamed or deleted through ThorBro. Only files inside a `ROMs` folder are served.
 *
 * Document ids are absolute paths. They have to stay stable, because apps keep their access to a
 * picked folder across reboots by its id. Apps that show the picked folder print the id as it is, so
 * Eden lists it as "/tree//storage/<card>/ROMs/switch".
 *
 * Checked on the Thor (issue #65): Eden's "Folder" button → "ThorBro · Game library" (SD card) →
 * `switch` → "Use this folder" → Allow. Eden stores
 * `content://dev.catzeyea.thorbro.libraries/tree/%2Fstorage%2F<card>%2FROMs%2Fswitch` as a game folder
 * and lists the games through [queryChildDocuments] and [openDocument]. This is the only way to hand a
 * folder to an app that uses OPEN_DOCUMENT_TREE (see [PickerActivity]).
 */
class LibraryDocumentsProvider : DocumentsProvider() {

    private companion object {
        val ROOT_COLUMNS = arrayOf(
            Root.COLUMN_ROOT_ID,
            Root.COLUMN_FLAGS,
            Root.COLUMN_ICON,
            Root.COLUMN_TITLE,
            Root.COLUMN_SUMMARY,
            Root.COLUMN_DOCUMENT_ID,
            Root.COLUMN_AVAILABLE_BYTES,
        )
        val DOCUMENT_COLUMNS = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_LAST_MODIFIED,
            Document.COLUMN_FLAGS,
            Document.COLUMN_SIZE,
        )
        const val OCTET_STREAM = "application/octet-stream"
    }

    override fun onCreate(): Boolean = true

    /** Existing `ROMs` folders with their storage's name. Cheap: no system folder is read. */
    private fun libraryRoots(): List<Pair<String, File>> {
        val context = context ?: return emptyList()
        return Storages.list(context)
            .map { it.label to File(it.root, Libraries.ROMS) }
            .filter { it.second.isDirectory }
    }

    /** The file for [documentId], only if it lies inside a library. */
    private fun fileFor(documentId: String): File {
        val file = File(documentId).absoluteFile.normalize()
        if (libraryRoots().none { FileNames.isInside(it.second, file) } || !file.exists()) {
            throw FileNotFoundException("Not in a ThorBro library: $documentId")
        }
        return file
    }

    override fun queryRoots(projection: Array<out String>?): Cursor {
        val result = MatrixCursor(projection ?: ROOT_COLUMNS)
        for ((label, roms) in libraryRoots()) {
            val path = roms.absoluteFile.normalize().path
            result.newRow().apply {
                add(Root.COLUMN_ROOT_ID, path)
                // IS_CHILD: needed so apps can be given a whole folder (ACTION_OPEN_DOCUMENT_TREE).
                // LOCAL_ONLY: the files are on the device, so apps that ask for local files see it too.
                add(Root.COLUMN_FLAGS, Root.FLAG_SUPPORTS_IS_CHILD or Root.FLAG_LOCAL_ONLY)
                add(Root.COLUMN_ICON, R.mipmap.ic_launcher)
                // The provider can start before ThorBroApplication.onCreate, so it asks its own context (issue #56).
                add(Root.COLUMN_TITLE, context?.getString(R.string.provider_root_title) ?: "ThorBro · Game library")
                add(Root.COLUMN_SUMMARY, label)
                add(Root.COLUMN_DOCUMENT_ID, path)
                add(Root.COLUMN_AVAILABLE_BYTES, roms.usableSpace)
            }
        }
        return result
    }

    override fun queryDocument(documentId: String, projection: Array<out String>?): Cursor {
        val result = MatrixCursor(projection ?: DOCUMENT_COLUMNS)
        addRow(result, fileFor(documentId))
        return result
    }

    override fun queryChildDocuments(parentDocumentId: String, projection: Array<out String>?, sortOrder: String?): Cursor {
        val result = MatrixCursor(projection ?: DOCUMENT_COLUMNS)
        val parent = fileFor(parentDocumentId)
        parent.listFiles()?.filter { !it.name.startsWith(".") }?.forEach { addRow(result, it) }
        return result
    }

    override fun openDocument(documentId: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor {
        // "r" only: the provider is read-only (see the class comment).
        if (mode != "r") throw FileNotFoundException("ThorBro libraries are read-only here (mode $mode).")
        val file = fileFor(documentId)
        if (file.isDirectory) throw FileNotFoundException("$documentId is a folder.")
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun isChildDocument(parentDocumentId: String, documentId: String): Boolean = try {
        FileNames.isInside(fileFor(parentDocumentId), fileFor(documentId))
    } catch (e: FileNotFoundException) {
        false
    }

    private fun addRow(cursor: MatrixCursor, file: File) {
        val isDir = file.isDirectory
        val mime = if (isDir) {
            Document.MIME_TYPE_DIR
        } else {
            val ext = FileNames.extOf(file.name).removePrefix(".")
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: OCTET_STREAM
        }
        cursor.newRow().apply {
            add(Document.COLUMN_DOCUMENT_ID, file.absoluteFile.normalize().path)
            add(Document.COLUMN_MIME_TYPE, mime)
            add(Document.COLUMN_DISPLAY_NAME, file.name)
            add(Document.COLUMN_LAST_MODIFIED, file.lastModified())
            // No FLAG_SUPPORTS_WRITE / DELETE / RENAME: read-only.
            add(Document.COLUMN_FLAGS, 0)
            add(Document.COLUMN_SIZE, if (isDir) null else file.length())
        }
    }
}
