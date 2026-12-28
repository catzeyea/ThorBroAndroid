package dev.catzeyea.thorbro.android.remap

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

/**
 * Remaps controller buttons in every app (the "Controller buttons" screen). Android lets an
 * accessibility service see key events before the focused app and swallow them
 * (canRequestFilterKeyEvents in res/xml/controller_remap_service.xml). A swallowed button runs one of
 * Android's global actions instead (Back, Home, Recents, screenshot ...). It cannot press another
 * button for the app: that would need to inject key events, which only root, adb or Shizuku can do.
 *
 * Nothing is read or sent anywhere: the service looks at key events only, no window content
 * (accessibility events are switched off in the XML).
 */
class ControllerRemapService : AccessibilityService() {

    private lateinit var store: RemapStore

    override fun onServiceConnected() {
        store = RemapStore.get(this)
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (RemapLearn.capture(event)) return true
        if (!RemapLearn.isController(event)) return false
        val device = event.device?.descriptor ?: return false
        val source = RemapSource.of(event.keyCode, event.scanCode)
        val action = RemapRules.resolvePress(store.bindings, device, source, thorBroFocused) ?: return false
        // Once per press; the key-up and auto-repeats of a remapped button are swallowed too.
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) run(action)
        return true
    }

    private fun run(action: RemapAction) {
        val global = when (action) {
            RemapAction.Nothing -> return
            RemapAction.Back -> GLOBAL_ACTION_BACK
            RemapAction.Home -> GLOBAL_ACTION_HOME
            RemapAction.Recents -> GLOBAL_ACTION_RECENTS
            RemapAction.Notifications -> GLOBAL_ACTION_NOTIFICATIONS
            RemapAction.QuickSettings -> GLOBAL_ACTION_QUICK_SETTINGS
            RemapAction.Screenshot -> GLOBAL_ACTION_TAKE_SCREENSHOT
            RemapAction.PowerMenu -> GLOBAL_ACTION_POWER_DIALOG
            RemapAction.LockScreen -> GLOBAL_ACTION_LOCK_SCREEN
        }
        performGlobalAction(global)
    }

    // Window content is not used (typeAllMasks is not requested in the XML).
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    companion object {
        /** Whether ThorBro's screen has the focus; set by MainActivity, which runs in the same process. */
        @Volatile
        var thorBroFocused = false

        /** Whether the user switched the service on in Android's Accessibility settings. */
        fun isEnabled(context: Context): Boolean {
            val me = ComponentName(context, ControllerRemapService::class.java).flattenToString()
            val list = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            return list.split(':').any { it.equals(me, ignoreCase = true) }
        }
    }
}
