package dev.catzeyea.thorbro.android.saves

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process

/** The Android side of [EmulatorRunning]: usage access and the events of one package. */
object UsageAccess {

    fun granted(context: Context): Boolean {
        val ops = context.getSystemService(AppOpsManager::class.java)
        return ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName) == AppOpsManager.MODE_ALLOWED
    }

    /** Foreground/background events of [packageName] in the last hour; empty without usage access. */
    fun events(context: Context, packageName: String, now: Long = System.currentTimeMillis()): List<EmulatorRunning.Event> {
        if (!granted(context)) return emptyList()
        val manager = context.getSystemService(UsageStatsManager::class.java)
        val result = mutableListOf<EmulatorRunning.Event>()
        val events = runCatching { manager.queryEvents(now - 60 * 60 * 1000L, now) }.getOrNull() ?: return emptyList()
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.packageName != packageName) continue
            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> result += EmulatorRunning.Event(event.timeStamp, true)
                UsageEvents.Event.ACTIVITY_PAUSED -> result += EmulatorRunning.Event(event.timeStamp, false)
            }
        }
        return result
    }
}
