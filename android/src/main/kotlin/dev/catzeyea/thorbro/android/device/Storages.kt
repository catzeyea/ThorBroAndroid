package dev.catzeyea.thorbro.android.device

import android.content.Context
import android.os.Environment
import android.os.storage.StorageManager
import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import dev.catzeyea.thorbro.android.files.FileNames
import dev.catzeyea.thorbro.android.files.StorageRoot
import java.io.File

/** The storages of the device: internal shared storage plus every mounted SD card / USB stick. */
object Storages {

    fun list(context: Context): List<StorageRoot> {
        val manager = context.getSystemService(StorageManager::class.java)
        val volumes = manager.storageVolumes.filter { it.state == Environment.MEDIA_MOUNTED && it.directory != null }
        val result = volumes.map { volume ->
            val label = if (volume.isPrimary) L10n.s(R.string.storage_internal) else if (volume.isRemovable) L10n.s(R.string.gauge_sd) else volume.getDescription(context)
            StorageRoot(label, volume.directory!!, volume.isRemovable)
        }.sortedBy { !it.root.path.startsWith(Environment.getExternalStorageDirectory().path) }
        return result.ifEmpty { listOf(StorageRoot(L10n.s(R.string.storage_internal), Environment.getExternalStorageDirectory(), false)) }
    }

    /** The storage [file] is on, or null. */
    fun rootOf(file: File, storages: List<StorageRoot>): StorageRoot? =
        storages.filter { FileNames.isInside(it.root, file) }.maxByOrNull { it.root.path.length }
}
