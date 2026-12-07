package com.cengiz718.vakittvpro

import android.text.Html
import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.net.HttpURLConnection
import java.net.URL

/**
 * Multi-publisher RSS aggregator. A failed feed never blocks the remaining publishers.
 * Articles are opened by the app's own WebView; this class only fetches headlines and summaries.
 */
object NewsDataSource {
    private data class Feed(val name: String, val url: String)

    private val feeds = listOf(
        Feed("TRT Haber", "https://www.trthaber.com/sondakika_articles.rss"),
        Feed("Anadolu Ajansı", "https://www.aa.com.tr/tr/rss/default?cat=guncel"),
        Feed("BBC Türkçe", "https://feeds.bbci.co.uk/turkce/rss.xml"),
        Feed("DW Türkçe", "https://rss.dw.com/xml/rss-tur-all"),
        Feed("NTV", "https://www.ntv.com.tr/son-dakika.rss")
    )

    suspend fun fetchLatest(): List<NewsEntry> = coroutineScope {
        val results = feeds.map { feed ->
            async {
                withTimeoutOrNull(12_000L) {
                    runCatching { fetchFeed(feed) }.getOrDefault(emptyList())
                } ?: emptyList()
            }
        }.map { it.await() }
        results.flatten()
            .filter { it.title.isNotBlank() && it.url.startsWith("http") }
            .distinctBy { it.url }
            .take(80)
    }

    private suspend fun fetchFeed(feed: Feed): List<NewsEntry> = withContext(Dispatchers.IO) {
        val connection = (URL(feed.url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 8_000
            requestMethod = "GET"
            setRequestProperty("User-Agent", "ZamanNews/2.4 Android")
            setRequestProperty("Accept", "application/rss+xml, application/xml, text/xml, */*")
        }
        try {
            connection.inputStream.use { input ->
                val parser = Xml.newPullParser()
                parser.setInput(input, "UTF-8")
                val entries = mutableListOf<NewsEntry>()
                var event = parser.eventType
                var insideItem = false
                var title = ""
                var description = ""
                var link = ""
                var pubDate = ""
                while (event != XmlPullParser.END_DOCUMENT) {
                    when (event) {
                        XmlPullParser.START_TAG -> {
                            when (parser.name.lowercase()) {
                                "item", "entry" -> {
                                    insideItem = true
                                    title = ""
                                    description = ""
                                    link = ""
                                    pubDate = ""
                                }
                                "title" -> if (insideItem) title = parser.nextText()
                                "description", "summary", "content" -> if (insideItem) description = parser.nextText()
                                "link" -> if (insideItem) {
                                    val href = parser.getAttributeValue(null, "href")
                                    link = href ?: parser.nextText()
                                }
                                "pubdate", "published", "updated" -> if (insideItem) pubDate = parser.nextText()
                            }
                        }
                        XmlPullParser.END_TAG -> if (parser.name.equals("item", true) || parser.name.equals("entry", true)) {
                            val cleanTitle = clean(title)
                            val cleanSummary = clean(description)
                            if (cleanTitle.isNotBlank() && link.startsWith("http")) {
                                entries += NewsEntry(feed.name, pubDate.trim(), cleanTitle, cleanSummary, link.trim())
                            }
                            insideItem = false
                        }
                    }
                    event = parser.next()
                }
                entries
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun clean(raw: String): String =
        Html.fromHtml(raw, Html.FROM_HTML_MODE_COMPACT).toString()
            .replace(Regex("\\s+"), " ")
            .trim()
}
