package dev.catzeyea.thorbro.android.support

/**
 * The text of "Copy debug info" (issue #55). Pure, so it can be unit-tested.
 *
 * Only technical facts that help with a bug report: versions, permission state, which console folders
 * were found, and the newest problems from the move logs. Nothing personal: no file or game names, no
 * profile (PC name), and storage paths are shortened to "internal storage" / "SD card".
 */
object DebugInfo {

    data class Input(
        val appVersion: String,
        val androidVersion: String,
        val device: String,
        val allFilesAccess: Boolean,
        val usbDebugging: Boolean?,
        val wirelessDebugging: Boolean?,
        val moonlightInstalled: Boolean,
        val tailscaleInstalled: Boolean,
        val animations: Boolean,
        /** Library label to its console folder names, e.g. "Internal storage" to ["switch", "psp"]. */
        val libraries: Map<String, List<String>>,
        val saveBackupCount: Int?,
        /** Short problem lines from the newest move logs, newest first. */
        val recentProblems: List<String>,
    )

    fun text(input: Input): String = buildString {
        fun yesNo(value: Boolean?) = when (value) { true -> "yes"; false -> "no"; null -> "unknown" }
        appendLine("ThorBro debug info")
        appendLine("App version: ${input.appVersion}")
        appendLine("Android: ${input.androidVersion}")
        appendLine("Device: ${input.device}")
        appendLine("All files access: ${yesNo(input.allFilesAccess)}")
        appendLine("USB debugging: ${yesNo(input.usbDebugging)}")
        appendLine("Wireless debugging: ${yesNo(input.wirelessDebugging)}")
        appendLine("Moonlight installed: ${yesNo(input.moonlightInstalled)}")
        appendLine("Tailscale installed: ${yesNo(input.tailscaleInstalled)}")
        appendLine("Animations: ${yesNo(input.animations)}")
        appendLine("Save backups: ${input.saveBackupCount ?: "unknown"}")
        if (input.libraries.isEmpty()) {
            appendLine("Game library: none found")
        } else {
            for ((label, folders) in input.libraries) appendLine("Game library on $label: ${folders.joinToString(", ").ifEmpty { "no console folders" }}")
        }
        if (input.recentProblems.isEmpty()) {
            appendLine("Recent problems: none")
        } else {
            appendLine("Recent problems:")
            input.recentProblems.take(MAX_PROBLEMS).forEach { appendLine("- $it") }
        }
    }

    const val MAX_PROBLEMS = 10

    /** Keeps a problem line short and free of file names: only what is before the first colon-free word run. */
    fun scrub(line: String, vararg roots: String): String {
        var result = line
        for (root in roots) if (root.isNotEmpty()) result = result.replace(root, "<storage>")
        return result.replace(Regex("\\s+"), " ").trim().take(160)
    }
}
