package com.cengiz718.vakittvpro

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object PlaylistSources {

    suspend fun fetchText(urlStr: String): String = withContext(Dispatchers.IO) {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10000
            readTimeout = 15000
            requestMethod = "GET"
            setRequestProperty("User-Agent", "VakitTV-Pro/2.0")
        }
        conn.inputStream.bufferedReader().use { it.readText() }
    }

    fun parseM3u(content: String, sourceLabel: String = "M3U"): List<StreamChannel> {
        val list = mutableListOf<StreamChannel>()
        val lines = content.lines()
        var currentTitle: String? = null
        var currentGroup = sourceLabel

        for (raw in lines) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("#EXTINF", ignoreCase = true)) {
                val grpMatch = Regex("""group-title="([^"]*)"""").find(line)
                currentGroup = grpMatch?.groupValues?.getOrNull(1)?.ifBlank { sourceLabel } ?: sourceLabel
                val commaIdx = line.lastIndexOf(',')
                currentTitle = if (commaIdx != -1 && commaIdx + 1 < line.length) {
                    line.substring(commaIdx + 1).trim()
                } else {
                    "Kanal ${list.size + 1}"
                }
            } else if (!line.startsWith("#") && (line.startsWith("http://") || line.startsWith("https://"))) {
                val title = currentTitle ?: "Yayın ${list.size + 1}"
                list.add(
                    StreamChannel(
                        id = "m3u_${list.size}_${title.hashCode()}",
                        name = title,
                        type = currentGroup,
                        streamUrl = line,
                        webUrl = line,
                        subtitle = "M3U / M3U8 yayını"
                    )
                )
                currentTitle = null
            }
        }
        return list
    }

    fun parseJsonChannels(jsonText: String): List<StreamChannel> {
        val list = mutableListOf<StreamChannel>()
        val trimmed = jsonText.trim()
        val arr: JSONArray = if (trimmed.startsWith("[")) {
            JSONArray(trimmed)
        } else {
            val obj = JSONObject(trimmed)
            obj.optJSONArray("channels") ?: obj.optJSONArray("streams") ?: JSONArray()
        }
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val name = item.optString("name", item.optString("title", "Kanal ${i + 1}"))
            val url = item.optString("url", item.optString("stream_url", ""))
            if (url.isBlank()) continue
            val type = item.optString("group", item.optString("type", "JSON"))
            val desc = item.optString("subtitle", "JSON Kanal Kaynağı")
            list.add(
                StreamChannel(
                    id = "json_${i}_${name.hashCode()}",
                    name = name,
                    type = type,
                    streamUrl = url,
                    webUrl = url,
                    subtitle = desc
                )
            )
        }
        return list
    }

    suspend fun fetchXtreamLiveStreams(
        serverUrl: String,
        username: String,
        password: String
    ): List<StreamChannel> {
        val base = serverUrl.trim().trimEnd('/')
        val apiUrl = "$base/player_api.php?username=${username.trim()}&password=${password.trim()}&action=get_live_streams"
        val raw = fetchText(apiUrl)
        val arr = JSONArray(raw)
        val list = mutableListOf<StreamChannel>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val streamId = obj.optInt("stream_id", -1)
            if (streamId <= 0) continue
            val name = obj.optString("name", "Xtream #$streamId")
            val streamUrl = "$base/live/${username.trim()}/${password.trim()}/$streamId.m3u8"
            list.add(
                StreamChannel(
                    id = "xtream_$streamId",
                    name = name,
                    type = "Xtream TV",
                    streamUrl = streamUrl,
                    webUrl = streamUrl,
                    subtitle = "Xtream Codes Canlı Yayın"
                )
            )
        }
        return list
    }

    suspend fun checkAppUpdate(
        releasesApiUrl: String = "https://api.github.com/repos/cengiz718/vakittv/releases/latest",
        currentVersion: String = "2.0.0"
    ): Pair<String, String>? {
        return try {
            val raw = fetchText(releasesApiUrl)
            val obj = JSONObject(raw)
            val tag = obj.optString("tag_name", "").removePrefix("v")
            val htmlUrl = obj.optString("html_url", "")
            if (tag.isNotBlank() && tag != currentVersion && htmlUrl.isNotBlank()) {
                tag to htmlUrl
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun searchGitHubAndImport(query: String): List<StreamChannel> {
        val results = mutableListOf<StreamChannel>()
        val encoded = java.net.URLEncoder.encode(query.trim(), "UTF-8")
        val searchUrl = "https://api.github.com/search/repositories?q=$encoded&sort=updated&per_page=6"
        val raw = fetchText(searchUrl)
        val items = JSONObject(raw).optJSONArray("items") ?: return results
        for (i in 0 until items.length()) {
            val repo = items.optJSONObject(i) ?: continue
            val fullName = repo.optString("full_name", "")
            if (fullName.isBlank()) continue
            runCatching {
                val contentsRaw = fetchText("https://api.github.com/repos/$fullName/contents")
                val files = JSONArray(contentsRaw)
                for (j in 0 until files.length()) {
                    val file = files.optJSONObject(j) ?: continue
                    val fname = file.optString("name", "")
                    val dlUrl = file.optString("download_url", "")
                    if (dlUrl.isBlank()) continue
                    if (fname.endsWith(".json", ignoreCase = true)) {
                        runCatching { results += parseJsonChannels(fetchText(dlUrl)) }
                    } else if (fname.endsWith(".m3u", ignoreCase = true) || fname.endsWith(".m3u8", ignoreCase = true)) {
                        runCatching { results += parseM3u(fetchText(dlUrl), "GitHub: $fullName") }
                    }
                }
            }
        }
        return results
    }
}