package com.cengiz718.vakittvpro

import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

data class EpgProgramme(
    val channelId: String,
    val channelName: String,
    val title: String,
    val startRaw: String,
    val stopRaw: String
)

object EpgDataSource {
    suspend fun fetch(url: String): List<EpgProgramme> = withContext(Dispatchers.IO) {
        require(url.startsWith("https://") || url.startsWith("http://")) { "Geçerli bir XMLTV adresi girin." }
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10000
            readTimeout = 20000
            requestMethod = "GET"
            setRequestProperty("User-Agent", "ZamanTV/2.2")
        }
        try {
            parseXmltv(connection.inputStream.bufferedReader().use { it.readText() })
        } finally {
            connection.disconnect()
        }
    }

    fun parseXmltv(xml: String): List<EpgProgramme> {
        val parser = Xml.newPullParser()
        parser.setInput(StringReader(xml))
        val channelNames = mutableMapOf<String, String>()
        val result = mutableListOf<EpgProgramme>()
        var event = parser.eventType
        var inChannel = false
        var inProgramme = false
        var channelId = ""
        var programmeChannel = ""
        var start = ""
        var stop = ""
        var title = ""
        var displayName = ""
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "channel" -> {
                        inChannel = true
                        channelId = parser.getAttributeValue(null, "id").orEmpty()
                        displayName = ""
                    }
                    "programme" -> {
                        inProgramme = true
                        programmeChannel = parser.getAttributeValue(null, "channel").orEmpty()
                        start = parser.getAttributeValue(null, "start").orEmpty()
                        stop = parser.getAttributeValue(null, "stop").orEmpty()
                        title = ""
                    }
                    "display-name" -> if (inChannel) displayName = parser.nextText().trim()
                    "title" -> if (inProgramme) title = parser.nextText().trim()
                }
                XmlPullParser.END_TAG -> when (parser.name) {
                    "channel" -> {
                        if (channelId.isNotBlank() && displayName.isNotBlank()) channelNames[channelId] = displayName
                        inChannel = false
                    }
                    "programme" -> {
                        if (programmeChannel.isNotBlank() && title.isNotBlank()) {
                            result += EpgProgramme(
                                channelId = programmeChannel,
                                channelName = channelNames[programmeChannel] ?: programmeChannel,
                                title = title,
                                startRaw = start,
                                stopRaw = stop
                            )
                        }
                        inProgramme = false
                    }
                }
            }
            event = parser.next()
        }
        return result
    }

    fun currentProgramme(programmes: List<EpgProgramme>, channelName: String, nowMillis: Long = System.currentTimeMillis()): EpgProgramme? {
        val target = normalize(channelName)
        return programmes.firstOrNull { item ->
            val candidate = normalize(item.channelName)
            (candidate == target || candidate.contains(target) || target.contains(candidate)) &&
                parseTime(item.startRaw) <= nowMillis &&
                parseTime(item.stopRaw) > nowMillis
        }
    }

    private fun normalize(value: String): String =
        value.lowercase(Locale("tr", "TR")).filter { it.isLetterOrDigit() }

    private fun parseTime(raw: String): Long {
        if (raw.isBlank()) return 0L
        val patterns = listOf("yyyyMMddHHmmss Z", "yyyyMMddHHmmss")
        for (pattern in patterns) {
            runCatching {
                val format = SimpleDateFormat(pattern, Locale.US)
                if (!raw.contains("+") && !raw.contains("-")) format.timeZone = TimeZone.getTimeZone("UTC")
                return format.parse(raw.trim())?.time ?: 0L
            }
        }
        return 0L
    }
}
