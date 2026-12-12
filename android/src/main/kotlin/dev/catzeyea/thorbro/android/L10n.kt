package dev.catzeyea.thorbro.android

import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import java.io.File
import java.util.Locale

/**
 * The app's texts (issue #56): every string the user sees lives in `res/values/strings.xml` (English)
 * and `res/values-de/strings.xml` (German); Android picks the file for the system language.
 *
 * [s] and [p] work everywhere, also outside Compose (controllers, the scan planner, file logic), because
 * [ThorBroApplication] hands over the application context before anything else runs. When the system
 * language changes, Android restarts the activity and the texts are read again.
 *
 * Local unit tests run on the PC's JVM without Android resources. There [s] and [p] read the English
 * `strings.xml` from the source tree and format it the same way, so the tests keep seeing the English texts.
 */
object L10n {

    /** Turns a resource id into text. */
    interface Resolver {
        fun string(id: Int, args: Array<out Any?>): String
        fun plural(id: Int, count: Int, args: Array<out Any?>): String
    }

    @Volatile
    private var resolver: Resolver? = null

    /** Called once from [ThorBroApplication.onCreate]. */
    fun init(context: Context) {
        val app = context.applicationContext
        resolver = object : Resolver {
            // No args: getString(id) without formatting, so a lone "%" in a text stays as it is.
            override fun string(id: Int, args: Array<out Any?>): String =
                if (args.isEmpty()) app.resources.getString(id) else app.resources.getString(id, *args)

            override fun plural(id: Int, count: Int, args: Array<out Any?>): String =
                if (args.isEmpty()) app.resources.getQuantityString(id, count) else app.resources.getQuantityString(id, count, *args)
        }
    }

    /** The text for [id], with [args] filled into `%1$s`, `%2$s` … */
    fun s(@StringRes id: Int, vararg args: Any?): String = current().string(id, args)

    /** The plural text for [id] that fits [count] ("1 file" / "3 files"), with [args] filled in. */
    fun p(@PluralsRes id: Int, count: Int, vararg args: Any?): String = current().plural(id, count, args)

    private fun current(): Resolver = resolver ?: synchronized(this) {
        resolver ?: SourceTreeResolver.load().also { resolver = it }
    }

    /**
     * For local unit tests only: reads `src/main/res/values/strings.xml` (Gradle runs the tests in the
     * module folder) and maps resource ids to names through the generated R class.
     */
    internal class SourceTreeResolver private constructor(
        private val strings: Map<String, String>,
        private val plurals: Map<String, Map<String, String>>,
    ) : Resolver {

        private val stringNames: Map<Int, String> = namesOf("string")
        private val pluralNames: Map<Int, String> = namesOf("plurals")

        override fun string(id: Int, args: Array<out Any?>): String {
            val name = stringNames[id] ?: error("No string resource with id $id")
            val text = strings[name] ?: error("String '$name' is missing in values/strings.xml")
            return if (args.isEmpty()) text else String.format(Locale.ROOT, text, *args)
        }

        override fun plural(id: Int, count: Int, args: Array<out Any?>): String {
            val name = pluralNames[id] ?: error("No plurals resource with id $id")
            val forms = plurals[name] ?: error("Plurals '$name' is missing in values/strings.xml")
            // English rules: "one" for exactly 1, "other" for everything else.
            val text = (if (count == 1) forms["one"] else null) ?: forms["other"] ?: error("Plurals '$name' has no 'other'")
            return if (args.isEmpty()) text else String.format(Locale.ROOT, text, *args)
        }

        private fun namesOf(type: String): Map<Int, String> = try {
            Class.forName("dev.catzeyea.thorbro.android.R\$$type").fields.associate { it.getInt(null) to it.name }
        } catch (e: ClassNotFoundException) {
            emptyMap()
        }

        companion object {
            private val STRING = Regex("""<string\s+name="([^"]+)"[^>]*>(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
            private val PLURALS = Regex("""<plurals\s+name="([^"]+)"[^>]*>(.*?)</plurals>""", RegexOption.DOT_MATCHES_ALL)
            private val ITEM = Regex("""<item\s+quantity="([^"]+)"\s*>(.*?)</item>""", RegexOption.DOT_MATCHES_ALL)

            fun load(): SourceTreeResolver {
                val file = listOf("src/main/res/values/strings.xml", "android/src/main/res/values/strings.xml")
                    .map(::File).firstOrNull { it.isFile }
                    ?: error("L10n is not initialised and values/strings.xml was not found (not running in a unit test?)")
                val xml = file.readText()
                val strings = STRING.findAll(xml).associate { it.groupValues[1] to unescape(it.groupValues[2]) }
                val plurals = PLURALS.findAll(xml).associate { m ->
                    m.groupValues[1] to ITEM.findAll(m.groupValues[2]).associate { it.groupValues[1] to unescape(it.groupValues[2]) }
                }
                return SourceTreeResolver(strings, plurals)
            }

            /** The subset of Android's string escaping that strings.xml uses. */
            fun unescape(raw: String): String {
                val s = raw.trim()
                val out = StringBuilder()
                var i = 0
                while (i < s.length) {
                    val c = s[i]
                    if (c == '\\' && i + 1 < s.length) {
                        when (val n = s[i + 1]) {
                            'n' -> out.append('\n')
                            't' -> out.append('\t')
                            else -> out.append(n) // \' \" \\ \@ \?
                        }
                        i += 2
                        continue
                    }
                    // An unescaped quote only keeps the spaces around it, as aapt does; it is not part of the text.
                    if (c != '"') out.append(c)
                    i++
                }
                return out.toString()
                    .replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&")
            }
        }
    }
}
