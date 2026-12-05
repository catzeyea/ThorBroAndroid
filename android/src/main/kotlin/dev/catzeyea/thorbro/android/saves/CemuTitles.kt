package dev.catzeyea.thorbro.android.saves

import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Game names from Cemu's game list cache (`title_list_cache.xml` in its user folder), which Cemu
 * writes after it scanned the game folders:
 * `<title_list><title titleId="00050000101c9500" …><name>…</name>…</title>…</title_list>`.
 */
object CemuTitles {

    /** Game name by 16 digit title ID in upper case. Empty when the file is missing or can't be read. */
    fun read(file: File): Map<String, String> {
        if (!file.isFile) return emptyMap()
        return runCatching {
            val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
            val titles = doc.getElementsByTagName("title")
            buildMap {
                for (i in 0 until titles.length) {
                    val title = titles.item(i) as? Element ?: continue
                    val id = title.getAttribute("titleId").takeIf { TITLE_ID.matches(it) }?.uppercase() ?: continue
                    // Long names can have a line break ("Game\nSubtitle").
                    val name = title.getElementsByTagName("name").item(0)?.textContent?.trim()?.replace(Regex("\\s+"), " ").orEmpty()
                    if (name.isNotEmpty()) putIfAbsent(id, name)
                }
            }
        }.getOrDefault(emptyMap())
    }

    private val TITLE_ID = Regex("[0-9A-Fa-f]{16}")
}
