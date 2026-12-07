package com.cengiz718.vakittvpro

import android.content.Context
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.File
import java.io.StringReader

data class EpgProgram(val channel: String, val title: String, val start: String)

object OfflineCacheManager {

    fun saveOffline(context: Context, key: String, content: String) {
        runCatching {
            File(context.filesDir, "cache_${key}.dat").writeText(content)
        }
    }

    fun readOffline(context: Context, key: String): String? {
        return runCatching {
            val f = File(context.filesDir, "cache_${key}.dat")
            if (f.exists()) f.readText() else null
        }.getOrNull()
    }

    fun parseXmltvEpg(xmlText: String, limit: Int = 30): List<EpgProgram> {
        val list = mutableListOf<EpgProgram>()
        runCatching {
            val factory = XmlPullParserFactory.newInstance()
            val parser = factory.newPullParser()
            parser.setInput(StringReader(xmlText))
            var event = parser.eventType
            var curChannel = ""
            var curStart = ""
            var curTitle = ""
            while (event != XmlPullParser.END_DOCUMENT && list.size < limit) {
                if (event == XmlPullParser.START_TAG) {
                    when (parser.name) {
                        "programme" -> {
                            curChannel = parser.getAttributeValue(null, "channel") ?: ""
                            curStart = parser.getAttributeValue(null, "start")?.take(12) ?: ""
                        }
                        "title" -> curTitle = parser.nextText()
                    }
                } else if (event == XmlPullParser.END_TAG && parser.name == "programme" && curTitle.isNotBlank()) {
                    list.add(EpgProgram(curChannel, curTitle, curStart))
                    curTitle = ""
                }
                event = parser.next()
            }
        }
        return list
    }
}
