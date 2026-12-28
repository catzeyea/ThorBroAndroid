package dev.catzeyea.thorbro.android.launch

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import dev.catzeyea.thorbro.android.MainActivity
import dev.catzeyea.thorbro.android.profile.ProfileStore
import dev.catzeyea.thorbro.android.ui.AppSettings

/**
 * Target of a pinned game shortcut ([GameShortcuts]): starts the game in Moonlight and closes at
 * once, without showing anything. The PC comes from the stored stream profile, so a shortcut keeps
 * working after a new profile from the same PC. Without a profile ThorBro opens instead (Stream tab
 * tells what to do); if Moonlight can't be started, a short message says why.
 */
class GameShortcutActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val game = intent.getStringExtra(GameShortcuts.EXTRA_GAME)
        val pc = ProfileStore(filesDir).load()?.profile?.pc
        if (game.isNullOrBlank() || pc == null) {
            startActivity(Intent(this, MainActivity::class.java))
        } else {
            val outcome = MoonlightLauncher.launch(this, pc, game)
            when (outcome) {
                // Counts as "started last", like a start from the Stream tab (MainActivity reads it in onResume).
                LaunchOutcome.Started -> AppSettings(applicationContext).lastPcGame = game
                is LaunchOutcome.Failed -> Toast.makeText(this, outcome.message, Toast.LENGTH_LONG).show()
            }
        }
        finish()
    }
}
