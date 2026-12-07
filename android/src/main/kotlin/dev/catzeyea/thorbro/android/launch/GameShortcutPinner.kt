package dev.catzeyea.thorbro.android.launch

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import dev.catzeyea.thorbro.android.R

/** Asks the launcher to pin a game shortcut ([GameShortcuts]). The launcher shows its own "Add to home screen?" dialog. */
object GameShortcutPinner {

    sealed interface Result {
        /** The launcher got the request; it may still ask the user. */
        data object Requested : Result
        /** This game already has a pinned shortcut; its label was updated. */
        data object AlreadyThere : Result
        data class Failed(val message: String) : Result
    }

    fun pin(context: Context, game: String, pcName: String): Result {
        val manager = context.getSystemService(ShortcutManager::class.java)
        if (manager == null || !manager.isRequestPinShortcutSupported) {
            return Result.Failed("This launcher does not support shortcuts from apps.")
        }
        val spec = GameShortcuts.spec(game, pcName)
        // Explicit Intent to our own trampoline; a shortcut Intent needs an action.
        val intent = Intent(context, GameShortcutActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .putExtra(GameShortcuts.EXTRA_GAME, spec.game)
        val info = ShortcutInfo.Builder(context, spec.id)
            .setShortLabel(spec.shortLabel)
            .setLongLabel(spec.longLabel)
            .setIcon(Icon.createWithResource(context, R.mipmap.ic_launcher))
            .setIntent(intent)
            .build()
        return try {
            // Already pinned (same id): update the label instead of asking again.
            if (manager.pinnedShortcuts.any { it.id == spec.id }) {
                manager.updateShortcuts(listOf(info))
                Result.AlreadyThere
            } else if (manager.requestPinShortcut(info, null)) {
                Result.Requested
            } else {
                Result.Failed("The launcher did not accept the shortcut.")
            }
        } catch (e: IllegalStateException) {
            // Thrown when the app is not in the foreground; the button is only on screen, so this is rare.
            Result.Failed("Android did not allow the shortcut right now. Try again.")
        }
    }
}
