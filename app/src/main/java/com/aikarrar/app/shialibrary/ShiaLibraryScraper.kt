package com.aikarrar.app.shialibrary

import android.content.Context
import java.io.File
import java.net.URL

object ShiaLibraryScraper {
    const val BASE = "https://shiabooks.net/"

    data class ScrapedBook(val id: Long, val title: String, val section: String?)

    fun scrapeSection(sectionId: Int): List<ScrapedBook> {
        val result = mutableListOf<ScrapedBook>()
        try {
            val html = URL("${BASE}library.php?catid=$sectionId").readText()
            val regex = Regex("library\\.php\\?id=(\\d+)[^>]*>([^<]+)</a>")
            regex.findAll(html).forEach { m ->
                val id = m.groupValues[1].toLongOrNull() ?: return@forEach
                val title = m.groupValues[2].trim()
                if (title.isNotEmpty()) result.add(ScrapedBook(id, title, null))
            }
        } catch (_: Exception) {}
        return result.distinctBy { it.id }
    }

    fun scrapeBookPage(bookId: Long): Pair<String?, List<String>> {
        // returns (title, mediafire urls)
        val urls = mutableListOf<String>()
        var title: String? = null
        try {
            val html = URL("${BASE}library.php?id=$bookId").readText()
            val titleRegex = Regex("<title>([^<]+)</title>")
            title = titleRegex.find(html)?.groupValues?.get(1)?.trim()
            val mfRegex = Regex("https://www\\.mediafire\\.com/file/[A-Za-z0-9]+")
            mfRegex.findAll(html).forEach { urls.add(it.value) }
        } catch (_: Exception) {}
        return title to urls
    }

    fun saveIndex(context: Context, books: List<ScrapedBook>) {
        val f = File(context.filesDir, "shia_index.json")
        val sb = StringBuilder("[")
        books.forEachIndexed { i, b ->
            if (i > 0) sb.append(",")
            sb.append("{\"id\":${b.id},\"title\":\"${b.title.replace("\"","\\\"")}\",\"section\":\"${b.section ?: ""}\"}")
        }
        sb.append("]")
        f.writeText(sb.toString())
    }
}
