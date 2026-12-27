package dev.catzeyea.thorbro.android.saves

import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R

/**
 * Is an emulator probably still running before a restore (issue #71)? Android does not tell an app
 * which other apps run, but with "usage access" (granted by the user in Settings) it lists when an app
 * came to the foreground or went to the background. Pure logic over those events, so it is testable.
 * It only ever produces a warning; a restore is never blocked.
 */
object EmulatorRunning {

    /** [foreground]: the app came to the foreground (true) or went to the background (false) at [time]. */
    data class Event(val time: Long, val foreground: Boolean)

    enum class Status {
        /** Its last event was "came to the foreground". */
        InForeground,

        /** It went to the background a short while ago: it may still run, and may write its save when closed. */
        RecentlyUsed,

        /** Nothing seen in the window, or no usage access. */
        NotSeen,
    }

    /** How long after leaving the screen an emulator still counts as probably running. */
    const val RECENT_MILLIS = 15 * 60 * 1000L

    fun status(events: List<Event>, now: Long): Status {
        val last = events.maxByOrNull { it.time } ?: return Status.NotSeen
        return when {
            last.foreground -> Status.InForeground
            now - last.time <= RECENT_MILLIS -> Status.RecentlyUsed
            else -> Status.NotSeen
        }
    }

    /** [setup]: a setup restore (settings, gamelists) is about to happen, not a save restore. */
    fun warning(label: String, status: Status, setup: Boolean = false): String? = when (status) {
        Status.InForeground -> L10n.s(if (setup) R.string.run_open_setup else R.string.run_open, label)
        Status.RecentlyUsed -> L10n.s(R.string.run_recent, label)
        Status.NotSeen -> null
    }
}
