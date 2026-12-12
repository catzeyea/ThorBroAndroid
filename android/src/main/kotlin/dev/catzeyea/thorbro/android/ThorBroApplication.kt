package dev.catzeyea.thorbro.android

import android.app.Application

/**
 * Runs before any activity, service or receiver of the app. It only hands the application context to
 * [L10n], so texts can be read everywhere, also outside Compose (issue #56).
 */
class ThorBroApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        L10n.init(this)
    }
}
