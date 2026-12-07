package com.cengiz718.vakittvpro

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class RepoPluginInfo(
    val name: String,
    val description: String,
    val url: String,
    val iconUrl: String? = null
)

data class RepoImportResult(
    val repoName: String,
    val channels: List<StreamChannel>,
    val plugins: List<RepoPluginInfo>,
    val message: String,
    val iconUrl: String? = null
)

object PlaylistSources {

    const val DEFAULT_WIOSPOR_REPO_URL = "https://raw.githubusercontent.com/Wiojelt/WioSpor/main/repo.json"
    const val DEFAULT_TURKSPOR_REPO_URL = "https://raw.githubusercontent.com/Wiojelt/TurkSpor/main/repo.json"
    const val DEFAULT_TURKSINEMA_REPO_URL = "https://raw.githubusercontent.com/Wiojelt/TurkSinema/main/repo.json"
    const val DEFAULT_RIPPLAY_REPO_URL = "https://raw.githubusercontent.com/Ripplay/cloudstream-repo/main/repo.json"

    val DEFAULT_REPO_URLS = listOf(
        DEFAULT_WIOSPOR_REPO_URL,
        DEFAULT_TURKSPOR_REPO_URL,
        DEFAULT_TURKSINEMA_REPO_URL,
        DEFAULT_RIPPLAY_REPO_URL
    )

    // Türkçe yayınlar için tek ana liste; yabancı kaynaklar varsayılan listeye eklenmez.
    val DEFAULT_M3U_URLS = listOf(
        "https://gist.githubusercontent.com/zek/209bcd5888473014d4cc5d82390e7d56/raw"
    )

    private val TURKISH_CHANNEL_PREFIXES = listOf(
        "24 tv", "360 tv", "a2tv", "a haber", "a spor", "akit tv", "atv",
        "beyaz tv", "bizimev tv", "bloomberg ht", "cnbc-e", "flash tv", "gzt",
        "habertürk", "haberturk", "halk tv", "htspor", "ht spor", "kanal 7",
        "kanal d", "kral pop tv", "minika cocuk", "minika çocuk", "minika go",
        "now tv", "now", "ntv", "number 1 türk", "number1 türk", "star tv",
        "tbmm tv", "tele 1", "tele1", "teve2", "trt 1", "trt belgesel",
        "trt çocuk", "trt diyanet çocuk", "trt eba", "trt haber", "trt müzik",
        "trt muzik", "trt spor", "trt spor yıldız", "trt türk", "tv4",
        "tv 8", "tv8", "tv 100", "tv100", "tvnet", "ülke tv", "ulke tv"
    )

    private fun isTurkishChannel(title: String): Boolean {
        val normalized = title.substringBefore(" (").trim().lowercase()
        return TURKISH_CHANNEL_PREFIXES.any { normalized == it || normalized.startsWith("$it ") }
    }

    suspend fun fetchText(urlStr: String): String = withContext(Dispatchers.IO) {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10000
            readTimeout = 20000
            requestMethod = "GET"
            setRequestProperty("User-Agent", "VakitTV-Pro/2.2")
        }
        conn.inputStream.bufferedReader().use { it.readText() }
    }

    fun parseM3u(content: String, sourceLabel: String = "M3U", turkishOnly: Boolean = false): List<StreamChannel> {
        val list = mutableListOf<StreamChannel>()
        val lines = content.lines()
        var currentTitle: String? = null
        var currentGroup = sourceLabel
        var currentLogo: String? = null

        for (raw in lines) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("#EXTINF", ignoreCase = true)) {
                val grpMatch = Regex("""group-title="([^"]*)"""").find(line)
                currentGroup = grpMatch?.groupValues?.getOrNull(1)?.ifBlank { sourceLabel } ?: sourceLabel
                val logoMatch = Regex("""tvg-logo="([^"]*)"""").find(line)
                currentLogo = logoMatch?.groupValues?.getOrNull(1)?.takeIf { it.startsWith("http") }
                val commaIdx = line.lastIndexOf(',')
                currentTitle = if (commaIdx != -1 && commaIdx + 1 < line.length) {
                    line.substring(commaIdx + 1).trim()
                } else {
                    "Kanal ${list.size + 1}"
                }
            } else if (!line.startsWith("#") && (line.startsWith("http://") || line.startsWith("https://"))) {
                val title = currentTitle ?: "Yayın ${list.size + 1}"
                if (turkishOnly && !isTurkishChannel(title)) {
                    currentTitle = null
                    currentLogo = null
                    continue
                }
                list.add(
                    StreamChannel(
                        id = "m3u_${list.size}_${title.hashCode()}",
                        name = title,
                        type = currentGroup,
                        streamUrl = line,
                        webUrl = line,
                        subtitle = "M3U / M3U8 Canlı Yayın",
                        logoUrl = currentLogo
                    )
                )
                currentTitle = null
                currentLogo = null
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
            obj.optJSONArray("live_channels")
                ?: obj.optJSONArray("channels")
                ?: obj.optJSONArray("streams")
                ?: JSONArray()
        }
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val name = item.optString("name", item.optString("title", "Kanal ${i + 1}"))
            var url = item.optString("stream_url", item.optString("url", ""))
            if (url.isBlank()) {
                val alts = item.optJSONArray("alternative_stream_urls")
                if (alts != null && alts.length() > 0) {
                    url = alts.optString(0, "")
                }
            }
            if (url.isBlank()) continue
            val type = item.optString(
                "category_name",
                item.optString("group", item.optString("type", "JSON"))
            ).ifBlank { "JSON" }
            val desc = item.optString("subtitle", item.optString("stream_type", "JSON Kanal Kaynağı"))
            val logo = item.optString("logo_url", item.optString("poster_url", item.optString("image_url", item.optString("logo", ""))))
                .takeIf { it.startsWith("http") }
            list.add(
                StreamChannel(
                    id = "json_${i}_${name.hashCode()}",
                    name = name,
                    type = type,
                    streamUrl = url,
                    webUrl = url,
                    subtitle = desc,
                    logoUrl = logo
                )
            )
        }
        return list
    }

    suspend fun importRepoOrJson(urlStr: String): RepoImportResult {
        val trimmedUrl = urlStr.trim()
        val raw = fetchText(trimmedUrl)
        val trimmed = raw.trim()

        if (trimmed.startsWith("{")) {
            val obj = JSONObject(trimmed)
            val pluginLists = obj.optJSONArray("pluginLists")
            if (pluginLists != null) {
                val repoName = obj.optString("name", "Repo")
                val repoIcon = obj.optString("iconUrl", "").takeIf { it.startsWith("http") }
                val plugins = mutableListOf<RepoPluginInfo>()
                for (i in 0 until pluginLists.length()) {
                    val listUrl = pluginLists.optString(i, "")
                    if (listUrl.isBlank()) continue
                    runCatching {
                        val pRaw = fetchText(listUrl)
                        val pArr = JSONArray(pRaw)
                        for (j in 0 until pArr.length()) {
                            val pObj = pArr.optJSONObject(j) ?: continue
                            val pName = pObj.optString("name", "Eklenti")
                            val pDesc = pObj.optString("description", "")
                            val pUrl = pObj.optString("url", "")
                            val pIcon = pObj.optString("iconUrl", "").takeIf { it.startsWith("http") } ?: repoIcon
                            plugins.add(RepoPluginInfo(pName, pDesc, pUrl, pIcon))
                        }
                    }
                }

                val channels = mutableListOf<StreamChannel>()
                val baseDir = trimmedUrl.substringBeforeLast('/', "")
                if (baseDir.isNotBlank()) {
                    val candidateFiles = listOf("cifd2m_live.json", "channels.json", "live.json", "playlist.m3u", "playlist.m3u8")
                    for (fname in candidateFiles) {
                        val candidateUrl = "$baseDir/$fname"
                        runCatching {
                            val body = fetchText(candidateUrl)
                            if (fname.endsWith(".json")) {
                                channels += parseJsonChannels(body)
                            } else {
                                channels += parseM3u(body, repoName)
                            }
                        }
                        if (channels.isNotEmpty()) break
                    }

                    if (channels.isEmpty()) {
                        runCatching {
                            val domRaw = fetchText("$baseDir/domains.json")
                            val domObj = JSONObject(domRaw)
                            val keys = domObj.keys()
                            while (keys.hasNext()) {
                                val provider = keys.next()
                                val urls = domObj.optJSONArray(provider) ?: continue
                                val firstUrl = urls.optString(0, "")
                                if (firstUrl.isNotBlank()) {
                                    channels.add(
                                        StreamChannel(
                                            id = "repo_web_${provider.hashCode()}",
                                            name = provider,
                                            type = "$repoName (Web)",
                                            streamUrl = null,
                                            webUrl = firstUrl,
                                            subtitle = "Tarayıcıda açılan sağlayıcı",
                                            logoUrl = repoIcon
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                val msg = if (channels.isNotEmpty()) {
                    "$repoName: ${channels.size} kaynak yüklendi (${plugins.size} .cs3 eklentisi listelendi)."
                } else {
                    "$repoName: ${plugins.size} .cs3 eklentisi bulundu. Not: .cs3 dosyaları CloudStream 3 gerektirir."
                }
                return RepoImportResult(repoName, channels, plugins, msg, repoIcon)
            }
        }

        val directChannels = parseJsonChannels(raw)
        return RepoImportResult(
            repoName = "JSON",
            channels = directChannels,
            plugins = emptyList(),
            message = "${directChannels.size} JSON kanalı yüklendi."
        )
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
            val icon = obj.optString("stream_icon", "").takeIf { it.startsWith("http") }
            val streamUrl = "$base/live/${username.trim()}/${password.trim()}/$streamId.m3u8"
            list.add(
                StreamChannel(
                    id = "xtream_$streamId",
                    name = name,
                    type = "Xtream TV",
                    streamUrl = streamUrl,
                    webUrl = streamUrl,
                    subtitle = "Xtream Codes Canlı Yayın",
                    logoUrl = icon
                )
            )
        }
        return list
    }

    suspend fun checkAppUpdate(
        releasesApiUrl: String = "https://api.github.com/repos/cengiz718/Vakit/releases/latest",
        currentVersion: String = "2.1.0"
    ): Pair<String, String>? {
        return try {
            val raw = fetchText(releasesApiUrl)
            val obj = JSONObject(raw)
            val tag = obj.optString("tag_name", "").removePrefix("v").trim()
            val htmlUrl = obj.optString("html_url", "")
            var apkUrl = ""
            val assets = obj.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name", "")
                    val dl = asset.optString("browser_download_url", "")
                    if (name.endsWith(".apk", ignoreCase = true) && dl.isNotBlank()) {
                        apkUrl = dl
                        break
                    }
                }
            }
            val targetUrl = apkUrl.ifBlank { htmlUrl }
            if (tag.isNotBlank() && tag != currentVersion.removePrefix("v").trim() && targetUrl.isNotBlank()) {
                tag to targetUrl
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