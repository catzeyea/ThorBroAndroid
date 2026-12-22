package dev.catzeyea.thorbro.android.remap

import android.content.Context

/**
 * The saved bindings, in the app's private preferences. The accessibility service and the screen
 * share this one object: [bindings] is a snapshot that is swapped as a whole, so the service can
 * read it from the input thread without a lock.
 */
class RemapStore private constructor(context: Context) {

    private val prefs = context.getSharedPreferences("controller_remap", Context.MODE_PRIVATE)

    @Volatile
    var bindings: List<RemapBinding> = RemapRules.decode(prefs.getString(KEY, null))
        private set

    fun update(change: (List<RemapBinding>) -> List<RemapBinding>) {
        bindings = change(bindings)
        prefs.edit().putString(KEY, RemapRules.encode(bindings)).apply()
    }

    companion object {
        private const val KEY = "bindings"

        @Volatile
        private var instance: RemapStore? = null

        fun get(context: Context): RemapStore =
            instance ?: synchronized(this) { instance ?: RemapStore(context.applicationContext).also { instance = it } }
    }
}
