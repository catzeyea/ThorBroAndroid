package dev.catzeyea.thorbro.android.support

/** The last error messages shown in the hint bar, kept in memory only (gone when the app is closed) for the debug info. */
object RecentErrors {
    private const val KEEP = 10
    private val lines = ArrayDeque<String>()

    @Synchronized
    fun add(text: String) {
        lines.addFirst(text)
        while (lines.size > KEEP) lines.removeLast()
    }

    /** Newest first. */
    @Synchronized
    fun all(): List<String> = lines.toList()
}
