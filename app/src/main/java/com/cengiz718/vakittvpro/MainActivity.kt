package com.cengiz718.vakittvpro

import android.app.Activity
import android.app.DownloadManager
import android.app.PictureInPictureParams
import android.os.Build
import android.util.Rational
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.onFocusChanged
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Environment
import android.widget.Toast
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun youtubeEmbedUrl(raw: String): String {
    val uri = Uri.parse(raw)
    val videoId = uri.getQueryParameter("v")
        ?: if (uri.host?.contains("youtu.be", ignoreCase = true) == true) uri.lastPathSegment else null
        ?: uri.pathSegments.lastOrNull()?.takeIf {
            uri.path?.contains("/embed/") == true || uri.path?.contains("/shorts/") == true
        }
    return if (!videoId.isNullOrBlank()) {
        "https://m.youtube.com/watch?v=$videoId"
    } else {
        raw.replace("https://www.youtube.com", "https://m.youtube.com")
            .replace("https://youtube.com", "https://m.youtube.com")
            .replace("http://www.youtube.com", "https://m.youtube.com")
    }
}

private fun playbackWebUrl(raw: String): String {
    val host = Uri.parse(raw).host.orEmpty().lowercase(Locale.ROOT)
    return if (host.contains("youtube.com") || host.contains("youtu.be")) youtubeEmbedUrl(raw) else raw
}

data class StreamChannel(
    val id: String,
    val name: String,
    val type: String,
    val streamUrl: String?,
    val webUrl: String,
    val subtitle: String,
    val logoUrl: String? = null
)

data class KnowledgeCard(
    val category: String,
    val title: String,
    val body: String
)

data class NewsEntry(
    val source: String,
    val time: String,
    val title: String,
    val summary: String,
    val url: String
)

private fun turkishChannelCategory(channel: StreamChannel): String {
    val text = "${channel.type} ${channel.name}".lowercase(Locale("tr", "TR"))
    return when {
        listOf("çocuk", "cocuk", "kids").any { text.contains(it) } -> "Çocuk"
        listOf("radyo", "radio", " fm", "powertürk", "powerturk", "kral").any { text.contains(it) } -> "Radyo"
        listOf("haber", "news", "cnn türk", "ntv", "habertürk", "24 tv", "bloomberg").any { text.contains(it) } -> "Haber"
        listOf("spor", "sport", "a spor", "ht spor").any { text.contains(it) } -> "Spor"
        listOf("belgesel", "documentary", "kültür", "culture", "trt 2", "trt türk").any { text.contains(it) } -> "Belgesel & Kültür"
        listOf("diyanet", "kuran", "kur'an", "mekke", "medine", "haram", "nebevi", "dini").any { text.contains(it) } -> "Dini Yayınlar"
        else -> "Ulusal TV"
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            VakitTvProApp(onExitApp = {
                stopService(Intent(this, BackgroundAudioService::class.java))
                finishAndRemoveTask()
            })
        }
    }

    override fun onDestroy() {
        stopService(Intent(this, BackgroundAudioService::class.java))
        super.onDestroy()
    }
}

@Composable
fun VakitTvProApp(onExitApp: () -> Unit = {}) {
    fun nowTimestamp(): String = SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale("tr", "TR")).format(Date())
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("vakittv_prefs", Context.MODE_PRIVATE) }

    // 6-THEME ENGINE
    var themeMode by remember { mutableStateOf(prefs.getString("theme_mode", "zumrut") ?: "zumrut") }
    val bgColor = when (themeMode) {
        "gece" -> Color(0xFF0A1628)
        "krem" -> Color(0xFFF4F1EA)
        "kabe" -> Color(0xFF09090B)
        "turkuaz" -> Color(0xFF083344)
        "bordo" -> Color(0xFF3B0A18)
        else -> Color(0xFF062C22)
    }
    val cardColor = when (themeMode) {
        "gece" -> Color(0xFF132440)
        "krem" -> Color(0xFFFFFFFF)
        "kabe" -> Color(0xFF18181B)
        "turkuaz" -> Color(0xFF0E4A5F)
        "bordo" -> Color(0xFF521124)
        else -> Color(0xFF0B3B2E)
    }
    val textPrimary = if (themeMode == "krem") Color(0xFF1C1917) else Color.White
    val accentColor = when (themeMode) {
        "gece" -> Color(0xFF60A5FA)
        "krem" -> Color(0xFF166534)
        "kabe" -> Color(0xFFFBBF24)
        "turkuaz" -> Color(0xFF22D3EE)
        "bordo" -> Color(0xFFF59E0B)
        else -> Color(0xFFF59E0B)
    }

    var selectedTab by remember { mutableStateOf(0) }
    var vakitler by remember { mutableStateOf(listOf("İmsak" to "--:--", "Güneş" to "--:--", "Öğle" to "--:--", "İkindi" to "--:--", "Akşam" to "--:--", "Yatsı" to "--:--")) }
    var locLabel by remember { mutableStateOf("Adıyaman") }

    var epgProgrammes by remember { mutableStateOf<List<EpgProgramme>>(emptyList()) }
    var epgUrl by remember { mutableStateOf(prefs.getString("epg_url", "") ?: "") }
    var weatherDays by remember { mutableStateOf<List<WeatherDay>>(emptyList()) }
    var weatherLoading by remember { mutableStateOf(false) }
    var weatherError by remember { mutableStateOf("") }
    var weatherUpdatedAt by remember { mutableStateOf(prefs.getString("weather_updated_at", "Henüz güncellenmedi") ?: "Henüz güncellenmedi") }
    var marketUpdatedAt by remember { mutableStateOf(prefs.getString("market_updated_at", "Henüz açılmadı") ?: "Henüz açılmadı") }
    var marketReload by remember { mutableStateOf(0) }
    var repoUpdatedAt by remember { mutableStateOf(prefs.getString("repo_updated_at", "Henüz güncellenmedi") ?: "Henüz güncellenmedi") }
    var inAppYoutubeUrl by remember { mutableStateOf<String?>(null) }
    var inAppYoutubeTitle by remember { mutableStateOf("Video") }
    var inAppNewsUrl by remember { mutableStateOf<String?>(null) }
    var inAppNewsTitle by remember { mutableStateOf("Haber") }
    var newsEntries by remember { mutableStateOf<List<NewsEntry>>(emptyList()) }
    var newsLoading by remember { mutableStateOf(false) }
    var newsError by remember { mutableStateOf("") }
    var newsUpdatedAt by remember { mutableStateOf("Henüz güncellenmedi") }
    var superLigData by remember { mutableStateOf<SuperLigData?>(null) }
    var superLigLoading by remember { mutableStateOf(false) }
    var superLigError by remember { mutableStateOf("") }
    val tabs = listOf("TV & Radyo", "Film & Dizi", "Kaynak Ekle", "Vakitler", "Kıble", "Dini Bilgi", "Çocuk", "Harem Altın", "Haberler", "Hava", "Zikirmatik", "Ayarlar", "Spor Merkezi")
    var navGroup by remember { mutableStateOf("Canlı") }
    val navGroups = listOf(
        "Canlı" to listOf(0, 7, 8, 9, 12),
        "İçerik" to listOf(1, 2),
        "Maneviyat" to listOf(3, 4, 5, 10),
        "Aile & Sistem" to listOf(6, 11)
    )

    // PLAYER & QUALITY SETTINGS
    var isFullscreen by remember { mutableStateOf(false) }
    var autoFullscreenOnPlay by remember { mutableStateOf(prefs.getBoolean("auto_fullscreen", true)) }
    var selectedQuality by remember { mutableStateOf(prefs.getString("video_quality", "Otomatik") ?: "Otomatik") }
    var resizeModeIdx by remember { mutableStateOf(prefs.getInt("resize_mode", 0)) }
    var playbackSpeed by remember { mutableStateOf(1.0f) }
    var isMuted by remember { mutableStateOf(false) }
    var subtitlesEnabled by remember { mutableStateOf(prefs.getBoolean("subtitles_enabled", true)) }

    // OTHER SETTINGS
    var autoUpdateEnabled by remember { mutableStateOf(prefs.getBoolean("auto_update", true)) }
    var updateIntervalMin by remember { mutableStateOf(prefs.getInt("update_interval", 30)) }
    var adhanEnabled by remember { mutableStateOf(prefs.getBoolean("adhan_reminder", false)) }
    var adhanLeadMin by remember { mutableStateOf(prefs.getInt("adhan_lead_min", 0)) }
    var largeTextMode by remember { mutableStateOf(prefs.getBoolean("large_text", false)) }
    var kidsLockEnabled by remember { mutableStateOf(prefs.getBoolean("kids_lock", false)) }
    var selectedDnsIp by remember { mutableStateOf(prefs.getString("dns_ip", "8.8.8.8") ?: "8.8.8.8") }
    var favoriteIds by remember { mutableStateOf(prefs.getStringSet("favorite_ids", emptySet()) ?: emptySet()) }
    var selectedChannelCat by remember { mutableStateOf("Tümü") }
    var channelSearchQuery by remember { mutableStateOf("") }
    var playerErrorMsg by remember { mutableStateOf<String?>(null) }
    var playerRetryCount by remember { mutableStateOf(0) }
    var githubQuery by remember { mutableStateOf(prefs.getString("github_query", "turkey iptv m3u json") ?: "turkey iptv m3u json") }
    var githubAutoEnabled by remember { mutableStateOf(prefs.getBoolean("github_auto", false)) }
    var githubStatus by remember { mutableStateOf("") }

    val defaultChannels = remember {
        listOf(
            // Dini yayınlar
            StreamChannel("diyanet_tv", "Diyanet TV", "Dini Yayınlar", "https://eustr73.mediatriple.net/videoonlylive/mtkgeuihrlfwlive/uystkxrvlxl/playlist.m3u8", "https://www.diyanet.tv/ozel-yayinlar/video/canli-izle", "Resmî canlı yayın akışı"),
            StreamChannel("diyanet_radio", "Diyanet Radyo", "Radyo", "https://eustr73.mediatriple.net/audioonlylive/mtkgeuihrlfwlive/uystkxrvlxl/playlist.m3u8", "https://diyanetkuranradyo.com/canli-dinle", "Kur'an tilaveti, meal ve sohbetler"),
            StreamChannel("kuran_radyo", "Diyanet Kur'an Radyo", "Radyo", null, "https://diyanetkuranradyo.com/canli-dinle", "Kur'an-ı Kerim, hatim ve tefsir"),
            StreamChannel("mekke_medine", "Mekke ve Medine Canlı Yayın", "Dini Yayınlar", null, "https://makkahlive.net/tr", "Mescid-i Haram ve Mescid-i Nebevi yayınları"),
            StreamChannel("diyanet_cocuk", "Diyanet Çocuk", "Çocuk", null, "https://www.youtube.com/@TRTDiyanetCocuk/videos", "Çocuklara yönelik dinî ve eğitici videolar"),

            // Ulusal TV
            StreamChannel("trt1", "TRT 1", "Ulusal TV", "https://tv-trt1.medya.trt.com.tr/master_720.m3u8", "https://www.trt1.com.tr/canli-izle", "TRT 1 resmî canlı yayın sayfası"),
            StreamChannel("atv", "ATV", "Ulusal TV", null, "https://www.atv.com.tr/webtv/canli-yayin", "ATV resmî canlı yayın sayfası"),
            StreamChannel("kanal_d", "Kanal D", "Ulusal TV", null, "https://www.kanald.com.tr/canli-yayin", "Kanal D resmî canlı yayın sayfası"),
            StreamChannel("show_tv", "Show TV", "Ulusal TV", null, "https://www.showtv.com.tr/canli-yayin", "Show TV resmî canlı yayın sayfası"),
            StreamChannel("star_tv", "Star TV", "Ulusal TV", null, "https://www.startv.com.tr/canli-yayin", "Star TV resmî canlı yayın sayfası"),
            StreamChannel("now_tv", "NOW", "Ulusal TV", null, "https://www.nowtv.com.tr/canli-yayin", "NOW resmî canlı yayın sayfası"),
            StreamChannel("tv8", "TV8", "Ulusal TV", null, "https://www.tv8.com.tr/canli-yayin", "TV8 resmî canlı yayın sayfası"),
            StreamChannel("kanal7", "Kanal 7", "Ulusal TV", null, "https://www.kanal7.com/canli-izle", "Kanal 7 resmî canlı yayın sayfası"),
            StreamChannel("360", "360", "Ulusal TV", null, "https://www.tv360.com.tr/", "360 resmî yayın sitesi"),
            StreamChannel("beyaz_tv", "Beyaz TV", "Ulusal TV", null, "https://www.beyaztv.com.tr/", "Beyaz TV resmî yayın sitesi"),
            StreamChannel("halk_tv", "Halk TV", "Ulusal TV", null, "https://halktv.com.tr/canli-yayin", "Halk TV resmî canlı yayın sayfası"),
            StreamChannel("sozcu_tv", "Sözcü TV", "Ulusal TV", null, "https://www.sozcu.com.tr/tv", "Sözcü TV resmî yayın sayfası"),

            // Haber
            StreamChannel("trt_haber", "TRT Haber", "Haber", "https://tv-trthaber.medya.trt.com.tr/master.m3u8", "https://www.trthaber.com/canli-yayin-izle.html", "TRT Haber resmî canlı yayın sayfası"),
            StreamChannel("a_haber", "A Haber", "Haber", null, "https://www.ahaber.com.tr/canli-yayin", "A Haber resmî canlı yayın sayfası"),
            StreamChannel("cnn_turk", "CNN Türk", "Haber", null, "https://www.cnnturk.com/canli-yayin", "CNN Türk resmî canlı yayın sayfası"),
            StreamChannel("ntv", "NTV", "Haber", null, "https://www.ntv.com.tr/canli-yayin", "NTV resmî canlı yayın sayfası"),
            StreamChannel("haberturk", "Habertürk", "Haber", null, "https://www.haberturk.com/canliyayin", "Habertürk resmî canlı yayın sayfası"),
            StreamChannel("24_tv", "24 TV", "Haber", null, "https://www.yirmidort.tv/", "24 TV resmî yayın sitesi"),
            StreamChannel("bloomberg_ht", "Bloomberg HT", "Haber", null, "https://www.bloomberght.com/tv", "Bloomberg HT resmî yayın sayfası"),

            // Spor
            StreamChannel("trt_spor", "TRT Spor", "Spor", "https://tv-trtspor1.medya.trt.com.tr/master_720.m3u8", "https://www.trtspor.com.tr/canli-yayin", "TRT Spor resmî canlı yayın sayfası"),
            StreamChannel("trt_spor_yildiz", "TRT Spor Yıldız", "Spor", "https://tv-trtspor2.medya.trt.com.tr/master_720.m3u8", "https://www.trtspor.com.tr/", "TRT Spor resmî yayın sitesi"),
            StreamChannel("a_spor", "A Spor", "Spor", null, "https://www.aspor.com.tr/webtv/canli-yayin", "A Spor resmî canlı yayın sayfası"),
            StreamChannel("ht_spor", "HT Spor", "Spor", null, "https://www.htspor.com/canliyayin", "HT Spor resmî canlı yayın sayfası"),

            // Belgesel ve kültür
            StreamChannel("trt_belgesel", "TRT Belgesel", "Belgesel & Kültür", "https://tv-trtbelgesel.medya.trt.com.tr/master_720.m3u8", "https://www.trtbelgesel.com.tr/canli-izle", "TRT Belgesel resmî canlı yayın sayfası"),
            StreamChannel("trt2", "TRT 2", "Belgesel & Kültür", "https://tv-trt2.medya.trt.com.tr/master_720.m3u8", "https://www.trt2.com.tr/canli-izle", "Sanat, kültür ve belgesel yayınları"),
            StreamChannel("trt_turk", "TRT Türk", "Belgesel & Kültür", "https://tv-trtturk.medya.trt.com.tr/master.m3u8", "https://www.trtturk.com.tr/", "TRT Türk resmî yayın sitesi"),

            // Türkçe radyo
            StreamChannel("trt_radyo1", "TRT Radyo 1", "Radyo", "https://radio-trtradyo1.live.trt.com.tr/master.m3u8", "https://www.trtdinle.com/radyolar", "Haber, kültür, eğitim ve spor"),
            StreamChannel("trt_fm", "TRT FM", "Radyo", "https://radio-trtfm.live.trt.com.tr/master.m3u8", "https://www.trtdinle.com/radyolar", "Türkçe pop ve güncel müzik"),
            StreamChannel("trt_turku", "TRT Türkü", "Radyo", "https://radio-trtturku.live.trt.com.tr/master.m3u8", "https://www.trtdinle.com/radyolar", "Türk halk müziği ve türküler"),
            StreamChannel("trt_nagme", "TRT Nağme", "Radyo", "https://radio-trtnagme.live.trt.com.tr/master.m3u8", "https://www.trtdinle.com/radyolar", "Türk sanat müziği"),
            StreamChannel("trt_radyo_haber", "TRT Radyo Haber", "Radyo", "https://radio-trtradyohaber.live.trt.com.tr/master.m3u8", "https://www.trtdinle.com/radyolar", "Türkiye ve dünyadan haberler"),
            StreamChannel("kral_fm", "Kral FM", "Radyo", null, "https://www.kralmuzik.com.tr/kral-fm/canli-dinle", "Türkçe müzik ve arabesk"),
            StreamChannel("powerturk", "PowerTürk", "Radyo", null, "https://www.powerapp.com.tr/powerturk", "Türkçe pop"),
            StreamChannel("super_fm", "Süper FM", "Radyo", null, "https://www.superfm.com.tr/canli-dinle", "Türkçe pop"),
            StreamChannel("alem_fm", "Alem FM", "Radyo", null, "https://www.alemfm.com.tr/canli-dinle", "Türkçe pop ve eğlence"),
            StreamChannel("radyo7", "Radyo 7", "Radyo", null, "https://www.radyo7.com.tr/canli-dinle", "Türkçe müzik ve sohbet"),
            StreamChannel("joyturk", "JoyTürk", "Radyo", null, "https://www.joyturk.com/", "Türkçe pop ve slow"),
            StreamChannel("slowturk", "SlowTürk", "Radyo", null, "https://www.slowturk.com.tr/", "Türkçe slow müzik"),
            StreamChannel("number_one_turk", "Number One Türk", "Radyo", null, "https://www.numberone.com.tr/", "Türkçe hit müzik"),
            StreamChannel("radyo_d", "Radyo D", "Radyo", null, "https://www.radyod.com.tr/", "Türkçe pop müzik")
        )
    }

    var customChannels by remember { mutableStateOf<List<StreamChannel>>(emptyList()) }
    val allChannels = remember(defaultChannels, customChannels) {
        (defaultChannels + customChannels)
            .map { it.copy(type = turkishChannelCategory(it)) }
            .distinctBy { "${it.id}_${it.streamUrl ?: it.webUrl}" }
    }
    val lastChId = prefs.getString("vakit_last_tv", "diyanet_tv")
    var activeChannel by remember { mutableStateOf(defaultChannels.find { it.id == lastChId } ?: defaultChannels.first()) }
    val currentEpg = remember(epgProgrammes, activeChannel) { EpgDataSource.currentProgramme(epgProgrammes, activeChannel.name) }

    val defaultM3uUrls = PlaylistSources.DEFAULT_M3U_URLS.joinToString("\n")
    var savedM3uUrl by remember { mutableStateOf(defaultM3uUrls) }
    var savedJsonUrl by remember { mutableStateOf(prefs.getString("json_url", "") ?: "") }
    val defaultRepos = PlaylistSources.DEFAULT_REPO_URLS.joinToString("\n")
    var savedRepoUrls by remember { mutableStateOf(prefs.getString("repo_urls", defaultRepos) ?: defaultRepos) }
    var repoPlugins by remember { mutableStateOf<List<RepoPluginInfo>>(emptyList()) }
    var xtreamServer by remember { mutableStateOf(prefs.getString("xtream_server", "") ?: "") }
    var xtreamUser by remember { mutableStateOf(prefs.getString("xtream_user", "") ?: "") }
    var xtreamPass by remember { mutableStateOf(prefs.getString("xtream_pass", "") ?: "") }
    var sourceStatus by remember { mutableStateOf("") }
    val localPlaylistPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            prefs.edit().putString("local_playlist_uri", uri.toString()).apply()
            runCatching {
                val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                require(raw.isNotBlank()) { "Dosya boş veya okunamadı." }
                val imported = if (raw.trimStart().startsWith("#EXTM3U", ignoreCase = true)) PlaylistSources.parseM3u(raw, "Yerel dosya") else PlaylistSources.parseJsonChannels(raw)
                require(imported.isNotEmpty()) { "Dosyada desteklenen yayın bulunamadı." }
                customChannels = (customChannels + imported).distinctBy { it.streamUrl ?: it.name }
                sourceStatus = "Dosyadan ${imported.size} yayın eklendi."
            }.onFailure { sourceStatus = "Dosya açılamadı: ${it.message ?: "Geçersiz biçim"}" }
        }
    }

    var updateAvailable by remember { mutableStateOf<Pair<String, String>?>(null) }
    var updateStatusText by remember { mutableStateOf("") }
    val currentVersionName = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "2.4.0" }.getOrDefault("2.4.0")
    }

    val trackSelector = remember { DefaultTrackSelector(context) }
    val loadControl = remember {
        DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                15_000, // minBufferMs (donmayı önler)
                45_000, // maxBufferMs (düşük RAM dostu)
                1_500,  // bufferForPlaybackMs (hızlı başlangıç)
                3_000   // bufferForPlaybackAfterRebufferMs
            )
            .setTargetBufferBytes(12 * 1024 * 1024) // 12 MB RAM sınırı
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
    }
    val exoPlayer = remember {
        ExoPlayer.Builder(context)
            .setTrackSelector(trackSelector)
            .setLoadControl(loadControl)
            .build().apply {
                addListener(object : Player.Listener {
                    override fun onPlayerError(error: PlaybackException) {
                        if (playerRetryCount < 2) {
                            playerRetryCount += 1
                            prepare()
                            playWhenReady = true
                        } else {
                            playerErrorMsg = "Yayın bağlanamadı (${error.errorCodeName}). Yeniden Dene veya başka kanal seçin."
                        }
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_READY) {
                            playerRetryCount = 0
                            playerErrorMsg = null
                        }
                    }
                })
                defaultChannels.first().streamUrl?.let { url ->
                    setMediaItem(MediaItem.fromUri(url))
                    prepare()
                }
            }
    }

    fun setSubtitlesEnabled(enabled: Boolean) {
        subtitlesEnabled = enabled
        prefs.edit().putBoolean("subtitles_enabled", enabled).apply()
        trackSelector.setParameters(trackSelector.buildUponParameters().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !enabled).build())
    }

    LaunchedEffect(subtitlesEnabled) {
        trackSelector.setParameters(
            trackSelector.buildUponParameters()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !subtitlesEnabled)
                .build()
        )
    }

    fun applyVideoQuality(q: String) {
        selectedQuality = q
        prefs.edit().putString("video_quality", q).apply()
        val builder = trackSelector.buildUponParameters()
        when (q) {
            "1080p Full HD" -> builder.setMaxVideoSize(1920, 1080).setMaxVideoBitrate(8_000_000)
            "720p HD" -> builder.setMaxVideoSize(1280, 720).setMaxVideoBitrate(3_500_000)
            "480p SD" -> builder.setMaxVideoSize(854, 480).setMaxVideoBitrate(1_500_000)
            "360p Tasarruf" -> builder.setMaxVideoSize(640, 360).setMaxVideoBitrate(800_000)
            else -> builder.clearVideoSizeConstraints().setMaxVideoBitrate(Int.MAX_VALUE)
        }
        trackSelector.setParameters(builder.build())
    }

    fun toggleFullscreen(enter: Boolean) {
        isFullscreen = enter
        activity?.let { act ->
            val controller = WindowCompat.getInsetsController(act.window, act.window.decorView)
            if (enter) {
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            } else {
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    suspend fun refreshNews() {
        newsLoading = true
        newsError = ""
        runCatching { NewsDataSource.fetchLatest() }
            .onSuccess { entries ->
                newsEntries = entries
                newsUpdatedAt = nowTimestamp()
                if (entries.isEmpty()) newsError = "Haber kaynaklarına şu anda ulaşılamıyor. Yeniden deneyin."
            }
            .onFailure { newsError = "Haberler yüklenemedi. İnternet bağlantınızı kontrol edip yeniden deneyin." }
        newsLoading = false
    }

    suspend fun refreshAllSources() = coroutineScope {
        sourceStatus = "Kaynaklar paralel yükleniyor..."
        if (epgUrl.isNotBlank()) {
            val epg = withTimeoutOrNull(20_000L) { runCatching { EpgDataSource.fetch(epgUrl) }.getOrNull() }
            if (!epg.isNullOrEmpty()) epgProgrammes = epg
        }
        val m3uJobs = savedM3uUrl.lines().map { it.trim() }.filter { it.isNotBlank() }.map { m3uUrl ->
            async {
                withTimeoutOrNull(18_000L) {
                    runCatching { PlaylistSources.parseM3u(PlaylistSources.fetchText(m3uUrl), "M3U", turkishOnly = true) }.getOrDefault(emptyList())
                } ?: emptyList()
            }
        }
        val repoList = buildList {
            if (savedJsonUrl.isNotBlank()) add(savedJsonUrl.trim())
            addAll(savedRepoUrls.lines().map { it.trim() }.filter { it.isNotBlank() })
        }
        val repoJobs = repoList.map { repoUrl ->
            async {
                withTimeoutOrNull(18_000L) {
                    runCatching { PlaylistSources.importRepoOrJson(repoUrl) }.getOrNull()
                }
            }
        }
        val xtreamJob = async {
            if (xtreamServer.isNotBlank() && xtreamUser.isNotBlank() && xtreamPass.isNotBlank()) {
                withTimeoutOrNull(18_000L) {
                    runCatching { PlaylistSources.fetchXtreamLiveStreams(xtreamServer, xtreamUser, xtreamPass) }.getOrDefault(emptyList())
                } ?: emptyList()
            } else emptyList()
        }

        val loaded = mutableListOf<StreamChannel>()
        m3uJobs.awaitAll().forEach { loaded += it }
        val pluginsLoaded = mutableListOf<RepoPluginInfo>()
        repoJobs.awaitAll().filterNotNull().forEach { res ->
            loaded += res.channels
            pluginsLoaded += res.plugins
        }
        loaded += xtreamJob.await()

        if (pluginsLoaded.isNotEmpty()) {
            repoPlugins = pluginsLoaded.distinctBy { it.name }
        }
        if (loaded.isNotEmpty() || pluginsLoaded.isNotEmpty()) {
            repoUpdatedAt = nowTimestamp()
            prefs.edit().putString("repo_updated_at", repoUpdatedAt).apply()
        }
        if (loaded.isNotEmpty()) {
            customChannels = loaded.distinctBy { it.name.trim().lowercase(Locale("tr", "TR")) }
            sourceStatus = "${customChannels.size} kanal yüklendi (${repoPlugins.size} repo eklentisi)."
        } else if (pluginsLoaded.isNotEmpty()) {
            sourceStatus = "${repoPlugins.size} .cs3 eklentisi bulundu (doğrudan akış yok)."
        } else {
            sourceStatus = "Kaynaklardan kanal alınamadı. Bağlantıyı kontrol edin."
        }
    }

    LaunchedEffect(selectedTab) {
        if (selectedTab == 12 && superLigData == null && !superLigLoading) {
            superLigLoading = true
            superLigError = ""
            runCatching { SuperLigDataSource.fetch() }
                .onSuccess { superLigData = it }
                .onFailure { superLigError = it.message ?: "Süper Lig verileri alınamadı." }
            superLigLoading = false
        }
        if (selectedTab == 9) {
            weatherLoading = true
            weatherError = ""
            runCatching { LiveWeather.fetchAdiyamanForecast() }
                .onSuccess {
                    weatherDays = it
                    weatherUpdatedAt = nowTimestamp()
                    prefs.edit().putString("weather_updated_at", weatherUpdatedAt).apply()
                }
                .onFailure { weatherError = "Hava durumu alınamadı. İnternet bağlantısını kontrol edip yenileyin." }
            weatherLoading = false
        }
    }

    LaunchedEffect(kidsLockEnabled, selectedTab) {
        if (kidsLockEnabled && (selectedTab == 2 || selectedTab == 11)) {
            selectedTab = 6
            navGroup = "Aile & Sistem"
        }
    }

    LaunchedEffect("load_prayer_times") {
        runCatching {
            val (lat, lon) = AdhanReminderManager.getDeviceCoordsOrDefault(context)
            AdhanReminderManager.fetchPrayerTimesByLocation(lat, lon)
        }.onSuccess { fetched ->
            vakitler = fetched
            locLabel = "Adıyaman / Konum"
            if (adhanEnabled) AdhanReminderManager.scheduleDailyReminders(context, fetched, adhanLeadMin)
        }
    }

    LaunchedEffect("restore_local_playlist") {
        val savedUri = prefs.getString("local_playlist_uri", null)
        if (!savedUri.isNullOrBlank()) {
            runCatching {
                val uri = Uri.parse(savedUri)
                val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                val restored = if (raw.trimStart().startsWith("#EXTM3U", ignoreCase = true)) PlaylistSources.parseM3u(raw, "Yerel dosya") else PlaylistSources.parseJsonChannels(raw)
                customChannels = (customChannels + restored).distinctBy { it.streamUrl ?: it.name }
                sourceStatus = "Kayıtlı dosyadan ${restored.size} yayın geri yüklendi."
            }.onFailure {
                sourceStatus = "Kayıtlı yayın dosyası açılamadı; Kaynak Ekle bölümünden yeniden seçin."
            }
        }
    }

    LaunchedEffect(autoUpdateEnabled, updateIntervalMin) {
        updateAvailable = PlaylistSources.checkAppUpdate(currentVersion = currentVersionName)
        if (githubAutoEnabled && githubQuery.isNotBlank()) {
            runCatching { PlaylistSources.searchGitHubAndImport(githubQuery) }.onSuccess { ghList ->
                if (ghList.isNotEmpty()) {
                    customChannels = (customChannels + ghList).distinctBy { it.streamUrl ?: it.name }
                    githubStatus = "GitHub'dan ${ghList.size} yayın çekildi."
                }
            }
        }
        refreshAllSources()
        if (autoUpdateEnabled) {
            while (true) {
                delay(updateIntervalMin * 60_000L)
                refreshAllSources()
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
            exoPlayer.release()
        }
    }

    var showFullscreenChannels by remember { mutableStateOf(false) }
    var fsSearchQuery by remember { mutableStateOf("") }

    fun playChannelInPlayer(ch: StreamChannel, enterFullscreenIfSetting: Boolean = false) {
        activeChannel = ch
        playerRetryCount = 0
        playerErrorMsg = null
        prefs.edit().putString("vakit_last_tv", ch.id).apply()
        if (ch.streamUrl != null) {
            exoPlayer.setMediaItem(MediaItem.fromUri(ch.streamUrl))
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true
            if (enterFullscreenIfSetting && autoFullscreenOnPlay && !isFullscreen) {
                toggleFullscreen(true)
            }
        } else {
            exoPlayer.pause()
            inAppYoutubeTitle = ch.name
            inAppYoutubeUrl = ch.webUrl
        }
    }

    BackHandler(enabled = inAppYoutubeUrl != null || inAppNewsUrl != null) {
        if (inAppYoutubeUrl != null) inAppYoutubeUrl = null
        else inAppNewsUrl = null
    }

    LaunchedEffect(selectedTab) {
        if (selectedTab == 8 && newsEntries.isEmpty() && !newsLoading) refreshNews()
    }

    BackHandler(enabled = isFullscreen) {
        if (showFullscreenChannels) {
            showFullscreenChannels = false
        } else {
            toggleFullscreen(false)
        }
    }

    // FULLSCREEN VIP PLAYER OVERLAY (Kanalı kapatmadan canlı kanal değiştirme destekli)
    if (isFullscreen) {
        val playableChannels = remember(allChannels) { allChannels.filter { it.streamUrl != null } }
        val fsFiltered = remember(allChannels, fsSearchQuery) {
            if (fsSearchQuery.isBlank()) allChannels
            else allChannels.filter {
                it.name.contains(fsSearchQuery, ignoreCase = true) ||
                    it.type.contains(fsSearchQuery, ignoreCase = true)
            }
        }
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = exoPlayer
                        useController = true
                        resizeMode = when (resizeModeIdx) {
                            1 -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                            2 -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                        }
                    }
                },
                update = { view ->
                    view.resizeMode = when (resizeModeIdx) {
                        1 -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                        2 -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            // Üst Kontrol Barı (Aktif kanal + Önceki/Sonraki + Kanallar Listesi + Kalite + Çık)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    RemoteLogoImage(
                        url = activeChannel.logoUrl,
                        fallbackLabel = activeChannel.name,
                        accentColor = accentColor,
                        size = 34.dp
                    )
                    Column {
                        Text(
                            text = activeChannel.name,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${activeChannel.type} • $selectedQuality",
                            color = accentColor,
                            fontSize = 10.sp,
                            maxLines = 1
                        )
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalIconButton(
                        onClick = {
                            if (playableChannels.isNotEmpty()) {
                                val idx = playableChannels.indexOfFirst { it.id == activeChannel.id }
                                val prevIdx = if (idx <= 0) playableChannels.lastIndex else idx - 1
                                playChannelInPlayer(playableChannels[prevIdx])
                            }
                        },
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = Color(0xFF1E293B).copy(alpha = 0.85f),
                            contentColor = Color.White
                        ),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "Önceki Kanal")
                    }
                    FilledTonalIconButton(
                        onClick = {
                            if (playableChannels.isNotEmpty()) {
                                val idx = playableChannels.indexOfFirst { it.id == activeChannel.id }
                                val nextIdx = if (idx < 0 || idx >= playableChannels.lastIndex) 0 else idx + 1
                                playChannelInPlayer(playableChannels[nextIdx])
                            }
                        },
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = Color(0xFF1E293B).copy(alpha = 0.85f),
                            contentColor = Color.White
                        ),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "Sonraki Kanal")
                    }
                    VipActionButton(
                        text = if (showFullscreenChannels) "Listeyi Gizle" else "Kanallar",
                        icon = Icons.Rounded.LiveTv,
                        containerColor = accentColor,
                        contentColor = Color(0xFF0B1120)
                    ) { showFullscreenChannels = !showFullscreenChannels }

                    VipActionButton(
                        text = selectedQuality,
                        icon = Icons.Rounded.HighQuality,
                        containerColor = Color(0xFF1E293B).copy(alpha = 0.9f),
                        contentColor = Color.White,
                        borderColor = accentColor.copy(alpha = 0.6f)
                    ) {
                        val nextQ = when (selectedQuality) {
                            "Otomatik" -> "1080p Full HD"
                            "1080p Full HD" -> "720p HD"
                            "720p HD" -> "480p SD"
                            else -> "Otomatik"
                        }
                        applyVideoQuality(nextQ)
                    }
                    VipActionButton(
                        text = "Küçült",
                        icon = Icons.Rounded.FullscreenExit,
                        containerColor = Color(0xFFDC2626),
                        contentColor = Color.White
                    ) {
                        showFullscreenChannels = false
                        toggleFullscreen(false)
                    }
                }
            }

            // Tam Ekran Üzerinde Açılan Canlı Kanal Seçim Çekmecesi
            if (showFullscreenChannels) {
                Surface(
                    color = Color(0xFF0B1120).copy(alpha = 0.92f),
                    border = BorderStroke(1.2.dp, accentColor.copy(alpha = 0.55f)),
                    shape = RoundedCornerShape(topStart = 18.dp, bottomStart = 18.dp),
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .width(310.dp)
                        .padding(top = 56.dp, bottom = 12.dp, end = 6.dp)
                ) {
                    Column(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Kanallar (${fsFiltered.size})",
                                color = accentColor,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp
                            )
                            IconButton(onClick = { showFullscreenChannels = false }, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Rounded.Close, contentDescription = "Kapat", tint = Color.White)
                            }
                        }
                        OutlinedTextField(
                            value = fsSearchQuery,
                            onValueChange = { fsSearchQuery = it },
                            placeholder = { Text("Kanal ara...", fontSize = 11.sp) },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = accentColor, modifier = Modifier.size(18.dp)) },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                        )
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(fsFiltered) { ch ->
                                val isActive = activeChannel.id == ch.id
                                Card(
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isActive) accentColor.copy(alpha = 0.22f) else Color(0xFF1E293B).copy(alpha = 0.85f)
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, if (isActive) accentColor else Color.White.copy(alpha = 0.12f)),
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        playChannelInPlayer(ch)
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        RemoteLogoImage(
                                            url = ch.logoUrl,
                                            fallbackLabel = ch.name,
                                            accentColor = accentColor,
                                            size = 36.dp
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(ch.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(ch.type, color = accentColor, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        if (isActive) {
                                            VipBadge(text = "CANLI", bgColor = Color(0xFF16A34A))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        return
    }

    MaterialTheme(
        colorScheme = if (themeMode == "krem") lightColorScheme(primary = accentColor, background = bgColor, surface = cardColor)
        else darkColorScheme(primary = accentColor, background = bgColor, surface = cardColor)
    ) {
        val textScale = if (largeTextMode) 1.15f else 1.0f

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(bgColor)
                .padding(12.dp)
        ) {
            VipHeaderBanner(
                accentColor = accentColor,
                cardColor = cardColor,
                textPrimary = textPrimary,
                channelCount = allChannels.size,
                vpnActive = NetworkPrivacyManager.isSystemVpnActive(context),
                dnsEnabled = false,
                onRefreshClick = { scope.launch { refreshAllSources() } },
                onExitClick = {
                    exoPlayer.stop()
                    exoPlayer.clearMediaItems()
                    exoPlayer.release()
                    onExitApp()
                }
            )
            Spacer(modifier = Modifier.height(6.dp))
            updateAvailable?.let { (newVer, dlUrl) ->
                Surface(
                    color = accentColor.copy(alpha = 0.22f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.2.dp, accentColor),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Yeni Güncelleme Mevcut: v$newVer", color = textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text("Mevcut sürüm: v$currentVersionName", color = accentColor, fontSize = 11.sp)
                        }
                        VipActionButton(
                            text = "İndir",
                            icon = Icons.Rounded.Download,
                            containerColor = accentColor,
                            contentColor = Color(0xFF0B1120)
                        ) {
                            if (dlUrl.endsWith(".apk", ignoreCase = true)) {
                                runCatching {
                                    val request = DownloadManager.Request(Uri.parse(dlUrl))
                                        .setTitle("Zaman TV & Radyo v$newVer")
                                        .setDescription("Güncelleme indiriliyor")
                                        .setMimeType("application/vnd.android.package-archive")
                                        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                                        .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, "Zaman-TV-Radyo-$newVer.apk")
                                    val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                                    manager.enqueue(request)
                                    Toast.makeText(context, "Güncelleme indiriliyor. Tamamlanınca bildirime dokunarak kurun.", Toast.LENGTH_LONG).show()
                                }.onFailure {
                                    Toast.makeText(context, "İndirme başlatılamadı: ${it.message}", Toast.LENGTH_LONG).show()
                                }
                            } else {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(dlUrl)))
                            }
                        }
                    }
                }
            }
            Text(
                text = "Adıyaman • Canlı hava, namaz vakti ve piyasa ekranları",
                color = accentColor,
                fontSize = (12 * textScale).sp,
                modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                navGroups.forEach { group ->
                    val visibleGroup = !kidsLockEnabled || group.second.any { it != 2 && it != 11 }
                    if (visibleGroup) {
                        val activeGroup = navGroup == group.first
                        FilterChip(
                            selected = activeGroup,
                            onClick = {
                                navGroup = group.first
                                val allowed = group.second.filterNot { kidsLockEnabled && (it == 2 || it == 11) }
                                if (allowed.isNotEmpty() && selectedTab !in allowed) selectedTab = allowed.first()
                            },
                            label = { Text(group.first, fontSize = 12.sp) }
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val visibleTabs = navGroups.firstOrNull { it.first == navGroup }?.second.orEmpty()
                    .filterNot { kidsLockEnabled && (it == 2 || it == 11) }
                visibleTabs.forEach { index ->
                    val active = selectedTab == index
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (active) accentColor else cardColor,
                        modifier = Modifier.clickable { selectedTab = index }
                    ) {
                        Text(
                            text = tabs[index],
                            color = if (active) Color.White else textPrimary,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            when (selectedTab) {
                0 -> {
                    if (inAppYoutubeUrl != null) {
                        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(inAppYoutubeTitle, color = accentColor, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f))
                                TextButton(onClick = { inAppYoutubeUrl = null }) { Text("Kanal listesine dön") }
                            }
                            AndroidView(
                                factory = { ctx ->
                                    android.webkit.WebView(ctx).apply {
                                        settings.javaScriptEnabled = true
                                        settings.domStorageEnabled = true
                                        settings.mediaPlaybackRequiresUserGesture = false
                                        settings.loadsImagesAutomatically = true
                                        settings.setSupportMultipleWindows(false)
                                        settings.javaScriptCanOpenWindowsAutomatically = false
                                        android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                        webViewClient = object : android.webkit.WebViewClient() {
                                            override fun shouldOverrideUrlLoading(view: android.webkit.WebView?, request: android.webkit.WebResourceRequest?): Boolean {
                                                val scheme = request?.url?.scheme
                                                return scheme != "http" && scheme != "https"
                                            }
                                        }
                                        webChromeClient = android.webkit.WebChromeClient()
                                        loadUrl(playbackWebUrl(inAppYoutubeUrl!!))
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().weight(1f)
                            )
                        }
                    } else {
                    // GELİŞMİŞ VIP TV & RADYO PLAYER
                    Surface(
                        color = cardColor,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            RemoteLogoImage(
                                url = activeChannel.logoUrl,
                                fallbackLabel = activeChannel.name,
                                accentColor = accentColor,
                                size = 40.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = activeChannel.name,
                                    color = textPrimary,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${activeChannel.type} • $selectedQuality",
                                    color = accentColor,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            VipBadge(text = "CANLI", bgColor = Color(0xFFDC2626))
                        }
                        if (currentEpg != null) {
                            Text("Şu an: ${currentEpg.title}", color = accentColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
                        } else if (epgUrl.isNotBlank()) {
                            Text("EPG verisi bekleniyor veya bu kanal eşleşmedi.", color = textPrimary.copy(alpha = 0.7f), fontSize = 10.sp, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (context.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE) 300.dp else 220.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.5.dp, accentColor.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                            .background(Color.Black)
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                PlayerView(ctx).apply {
                                    player = exoPlayer
                                    useController = true
                                }
                            },
                            update = { view ->
                                view.resizeMode = when (resizeModeIdx) {
                                    1 -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                                    2 -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                    else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                        if (activeChannel.type == "Radyo") {
                            Column(
                                modifier = Modifier.align(Alignment.Center).padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.Radio, contentDescription = null, tint = accentColor, modifier = Modifier.size(54.dp))
                                Text("CANLI RADYO", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                                Text(activeChannel.name, color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
                            }
                        }
                    }
                    if (playerErrorMsg != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Surface(
                            color = Color(0xFF7F1D1D).copy(alpha = 0.9f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(playerErrorMsg ?: "", color = Color.White, fontSize = 11.sp, modifier = Modifier.weight(1f))
                                Spacer(modifier = Modifier.width(8.dp))
                                VipActionButton(
                                    text = "Yeniden Dene",
                                    icon = Icons.Rounded.Refresh,
                                    containerColor = accentColor,
                                    contentColor = Color(0xFF0B1120)
                                ) {
                                    playerRetryCount = 0
                                    playerErrorMsg = null
                                    activeChannel.streamUrl?.let { u ->
                                        exoPlayer.setMediaItem(MediaItem.fromUri(u))
                                        exoPlayer.prepare()
                                        exoPlayer.playWhenReady = true
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VipActionButton(
                            text = "Tam Ekran",
                            icon = Icons.Rounded.Fullscreen,
                            containerColor = accentColor,
                            contentColor = Color(0xFF0B1120)
                        ) { toggleFullscreen(true) }

                        VipActionButton(
                            text = "PiP",
                            icon = Icons.Rounded.PictureInPictureAlt,
                            containerColor = cardColor,
                            contentColor = textPrimary,
                            borderColor = accentColor.copy(alpha = 0.6f)
                        ) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                activity?.enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build())
                            }
                        }

                        VipActionButton(
                            text = "Kalite: $selectedQuality",
                            icon = Icons.Rounded.HighQuality,
                            containerColor = cardColor,
                            contentColor = textPrimary,
                            borderColor = accentColor.copy(alpha = 0.6f)
                        ) {
                            val nextQ = when (selectedQuality) {
                                "Otomatik" -> "1080p Full HD"
                                "1080p Full HD" -> "720p HD"
                                "720p HD" -> "480p SD"
                                "480p SD" -> "360p Tasarruf"
                                else -> "Otomatik"
                            }
                            applyVideoQuality(nextQ)
                        }

                        val lbl = listOf("Sığdır", "Doldur", "Yakınlaştır")[resizeModeIdx]
                        VipActionButton(
                            text = "Oran: $lbl",
                            icon = Icons.Rounded.AspectRatio,
                            containerColor = cardColor,
                            contentColor = textPrimary,
                            borderColor = accentColor.copy(alpha = 0.6f)
                        ) {
                            resizeModeIdx = (resizeModeIdx + 1) % 3
                            prefs.edit().putInt("resize_mode", resizeModeIdx).apply()
                        }

                        VipActionButton(
                            text = "Hız: ${playbackSpeed}x",
                            icon = Icons.Rounded.Speed,
                            containerColor = cardColor,
                            contentColor = textPrimary,
                            borderColor = accentColor.copy(alpha = 0.6f)
                        ) {
                            playbackSpeed = if (playbackSpeed == 1.0f) 1.25f else if (playbackSpeed == 1.25f) 1.5f else 1.0f
                            exoPlayer.playbackParameters = PlaybackParameters(playbackSpeed)
                        }

                        VipActionButton(
                            text = if (isMuted) "Sesi Aç" else "Sessiz",
                            icon = if (isMuted) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                            containerColor = if (isMuted) Color(0xFFDC2626) else cardColor,
                            contentColor = Color.White,
                            borderColor = accentColor.copy(alpha = 0.6f)
                        ) {
                            isMuted = !isMuted
                            exoPlayer.volume = if (isMuted) 0f else 1f
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    var timeshiftMin by remember { mutableStateOf(0f) }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Geri Sar (${timeshiftMin.toInt()} dk):", color = accentColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        listOf(-300 to "-5 sa", -60 to "-1 sa", -15 to "-15 dk", 0 to "CANLI").forEach { (delta, tLbl) ->
                            FilledTonalButton(
                                onClick = {
                                    if (delta == 0) {
                                        timeshiftMin = 0f
                                        exoPlayer.seekToDefaultPosition()
                                    } else {
                                        timeshiftMin = (timeshiftMin - delta).coerceIn(0f, 300f)
                                        val targetPos = (exoPlayer.currentPosition + delta * 60_000L).coerceAtLeast(0L)
                                        if (exoPlayer.isCurrentMediaItemSeekable) exoPlayer.seekTo(targetPos)
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.height(32.dp)
                            ) { Text(tLbl, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                if (selectedTab == 0) {
                    Text("Hızlı Kanal Seçimi", color = accentColor, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        allChannels.take(30).forEach { ch ->
                            val active = activeChannel.id == ch.id
                            Surface(
                                color = if (active) accentColor else cardColor,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, if (active) accentColor else accentColor.copy(alpha = 0.35f)),
                                modifier = Modifier.heightIn(min = 48.dp).clickable { playChannelInPlayer(ch) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Rounded.PlayCircle, contentDescription = null, tint = if (active) Color.White else accentColor, modifier = Modifier.size(18.dp))
                                    Text(ch.name, color = if (active) Color.White else textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                }
                            }
                        }
                    }
                }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = channelSearchQuery,
                        onValueChange = { channelSearchQuery = it },
                        placeholder = { Text("Kanal veya kategori ara (${allChannels.size} kanal)...", fontSize = 12.sp) },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = accentColor) },
                        trailingIcon = {
                            if (channelSearchQuery.isNotBlank()) {
                                IconButton(onClick = { channelSearchQuery = "" }) {
                                    Icon(Icons.Rounded.Clear, contentDescription = "Temizle")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    val chCats = listOf("Tümü", "Favoriler ★", "Ulusal TV", "Haber", "Spor", "Belgesel & Kültür", "Dini Yayınlar", "Radyo", "Çocuk")
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        chCats.forEach { cat ->
                            val act = selectedChannelCat == cat
                            FilterChip(selected = act, onClick = { selectedChannelCat = cat }, label = { Text(cat, fontSize = 11.sp, fontWeight = if (act) FontWeight.Bold else FontWeight.Normal) })
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    val filteredChannels = remember(allChannels, selectedChannelCat, channelSearchQuery, favoriteIds) {
                        allChannels.filter { ch ->
                            val catOk = when (selectedChannelCat) {
                                "Tümü" -> true
                                "Favoriler ★" -> favoriteIds.contains(ch.id)
                                else -> ch.type == selectedChannelCat
                            }
                            val queryOk = channelSearchQuery.isBlank() ||
                                ch.name.contains(channelSearchQuery, ignoreCase = true) ||
                                ch.type.contains(channelSearchQuery, ignoreCase = true)
                            catOk && queryOk
                        }
                    }
                    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(filteredChannels) { ch ->
                            val isFav = favoriteIds.contains(ch.id)
                            val isActive = activeChannel.id == ch.id
                            Card(
                                colors = CardDefaults.cardColors(containerColor = cardColor),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(
                                    width = if (isActive) 1.8.dp else 1.dp,
                                    color = if (isActive) accentColor else textPrimary.copy(alpha = 0.12f)
                                ),
                                elevation = CardDefaults.cardElevation(defaultElevation = if (isActive) 6.dp else 2.dp),
                                modifier = Modifier.fillMaxWidth().clickable {
                                    activeChannel = ch
                                    playerRetryCount = 0
                                    playerErrorMsg = null
                                    prefs.edit().putString("vakit_last_tv", ch.id).apply()
                                    if (ch.streamUrl != null) {
                                        exoPlayer.setMediaItem(MediaItem.fromUri(ch.streamUrl))
                                        exoPlayer.prepare()
                                        exoPlayer.playWhenReady = true
                                        if (autoFullscreenOnPlay) toggleFullscreen(true)
                                    } else {
                                        playChannelInPlayer(ch, enterFullscreenIfSetting = true)
                                    }
                                }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RemoteLogoImage(
                                        url = ch.logoUrl,
                                        fallbackLabel = ch.name,
                                        accentColor = accentColor,
                                        size = 48.dp
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = ch.name,
                                            color = textPrimary,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            VipBadge(
                                                text = ch.type.take(18),
                                                bgColor = accentColor.copy(alpha = 0.2f),
                                                textColor = accentColor
                                            )
                                            if (isActive) {
                                                VipBadge(text = "OYNATILIYOR", bgColor = Color(0xFF16A34A))
                                            }
                                        }
                                    }
                                    IconButton(onClick = {
                                        val nextFav = if (isFav) favoriteIds - ch.id else favoriteIds + ch.id
                                        favoriteIds = nextFav
                                        prefs.edit().putStringSet("favorite_ids", nextFav).apply()
                                    }) {
                                        Icon(
                                            imageVector = if (isFav) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                            contentDescription = "Favori",
                                            tint = accentColor
                                        )
                                    }
                                }
                            }
                        }
                    }
                    }
                }
                1 -> {
                    if (inAppYoutubeUrl != null) {
                        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(inAppYoutubeTitle, color = accentColor, fontWeight = FontWeight.Bold, maxLines = 1)
                                TextButton(onClick = { inAppYoutubeUrl = null }) { Text("Videolara Dön") }
                            }
                            AndroidView(
                                factory = { ctx ->
                                    android.webkit.WebView(ctx).apply {
                                        settings.javaScriptEnabled = true
                                        settings.domStorageEnabled = true
                                        settings.mediaPlaybackRequiresUserGesture = false
                                        settings.loadsImagesAutomatically = true
                                        settings.setSupportMultipleWindows(false)
                                        settings.javaScriptCanOpenWindowsAutomatically = false
                                        android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                        webViewClient = object : android.webkit.WebViewClient() {
                                            override fun shouldOverrideUrlLoading(
                                                view: android.webkit.WebView?,
                                                request: android.webkit.WebResourceRequest?
                                            ): Boolean {
                                                val scheme = request?.url?.scheme
                                                return scheme != "http" && scheme != "https"
                                            }
                                        }
                                        webChromeClient = android.webkit.WebChromeClient()
                                        loadUrl(playbackWebUrl(inAppYoutubeUrl!!))
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().weight(1f)
                            )
                        }
                    } else {
                    val itemsFd = remember {
                        listOf(
                            Triple("Tarih & Maneviyat", "Yunus Emre (TRT İzle)", "https://www.youtube.com/watch?v=ANayfUkfV-s"),
                            Triple("Dizi & Film", "tabii — TRT Dijital Platformu", "https://www.tabii.com/tr"),
                            Triple("Ücretsiz Dizi & Film", "PuhuTV — Türk Dizileri & Yeşilçam", "https://puhutv.com/"),
                            Triple("Ulusal TV", "TRT 1 — Gönül Dağı, Teşkilat, Diriliş", "https://www.trt.net.tr/yayin-akisi"),
                            Triple("Türkçe Radyo", "TRT FM, TRT Türkü, TRT Radyo 1", "https://radyo.trt.net.tr/")
                        )
                    }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(itemsFd) { (cat, title, url) ->
                            Card(colors = CardDefaults.cardColors(containerColor = cardColor), modifier = Modifier.fillMaxWidth().clickable {
                                if (url.contains("youtube.com") || url.contains("youtu.be")) {
                                    inAppYoutubeTitle = title
                                    inAppYoutubeUrl = url
                                } else context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text(cat, color = accentColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    Text(title, color = textPrimary, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    }
                }
                2 -> {
                    var rawInput by remember { mutableStateOf("") }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        item {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Otomatik Güncelleme ($updateIntervalMin dk)", color = textPrimary, fontWeight = FontWeight.SemiBold)
                                Switch(checked = autoUpdateEnabled, onCheckedChange = {
                                    autoUpdateEnabled = it
                                    prefs.edit().putBoolean("auto_update", it).apply()
                                })
                            }
                        }
                        item {
                            Button(onClick = { localPlaylistPicker.launch(arrayOf("application/json", "text/plain", "audio/x-mpegurl", "application/vnd.apple.mpegurl", "*/*")) }, modifier = Modifier.fillMaxWidth()) {
                                Icon(Icons.Rounded.FolderOpen, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Telefondan M3U / M3U8 / JSON Dosyası Seç")
                            }
                        }
                        item { OutlinedTextField(value = savedM3uUrl, onValueChange = { savedM3uUrl = it }, label = { Text("M3U / M3U8 URL") }, modifier = Modifier.fillMaxWidth()) }
                        item { OutlinedTextField(value = savedJsonUrl, onValueChange = { savedJsonUrl = it }, label = { Text("JSON Kanal Listesi URL (.json)") }, modifier = Modifier.fillMaxWidth()) }
                        item { OutlinedTextField(value = epgUrl, onValueChange = { epgUrl = it; prefs.edit().putString("epg_url", it).apply() }, label = { Text("EPG / XMLTV URL (isteğe bağlı)") }, modifier = Modifier.fillMaxWidth()) }
                        item {
                            Text("WioSpor & TurkSinema Repo (repo.json)", color = accentColor, fontWeight = FontWeight.Bold)
                            OutlinedTextField(
                                value = savedRepoUrls,
                                onValueChange = { savedRepoUrls = it },
                                label = { Text("Repo URL'leri (her satıra bir repo.json)") },
                                modifier = Modifier.fillMaxWidth().height(95.dp)
                            )
                        }
                        item {
                            Text("Xtream Codes Girişi", color = accentColor, fontWeight = FontWeight.Bold)
                            OutlinedTextField(value = xtreamServer, onValueChange = { xtreamServer = it }, label = { Text("Sunucu URL (http://...)") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = xtreamUser, onValueChange = { xtreamUser = it }, label = { Text("Kullanıcı Adı") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = xtreamPass, onValueChange = { xtreamPass = it }, label = { Text("Şifre") }, modifier = Modifier.fillMaxWidth())
                        }
                        item { OutlinedTextField(value = rawInput, onValueChange = { rawInput = it }, label = { Text("Veya Ham .json / #EXTM3U Yapıştır") }, modifier = Modifier.fillMaxWidth().height(90.dp)) }
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = {
                                    prefs.edit().putString("m3u_url", savedM3uUrl).putString("json_url", savedJsonUrl)
                                        .putString("repo_urls", savedRepoUrls)
                                        .putString("xtream_server", xtreamServer).putString("xtream_user", xtreamUser).putString("xtream_pass", xtreamPass).apply()
                                    scope.launch {
                                        sourceStatus = "Kaynaklar yükleniyor..."
                                        if (rawInput.isNotBlank()) {
                                            val parsed = if (rawInput.trim().startsWith("{") || rawInput.trim().startsWith("[")) PlaylistSources.parseJsonChannels(rawInput)
                                            else PlaylistSources.parseM3u(rawInput, "Yapıştırılan M3U")
                                            customChannels = customChannels + parsed
                                            sourceStatus = "${parsed.size} kanal eklendi."
                                        }
                                        refreshAllSources()
                                    }
                                }) { Text("Kaydet & Güncelle") }
                                OutlinedButton(onClick = { customChannels = emptyList(); sourceStatus = "Özel kanallar temizlendi." }) { Text("Temizle", color = textPrimary) }
                            }
                            if (sourceStatus.isNotBlank()) Text(sourceStatus, color = accentColor, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                            Text("Kaynak / repo son başarılı güncelleme: $repoUpdatedAt", color = textPrimary, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
                            if (repoPlugins.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text("Repo Eklentileri (${repoPlugins.size} adet • .cs3 eklentileri CloudStream 3 içindir, canlı kanallar TV & Radyo sekmesine eklenir):", color = textPrimary, fontSize = 11.sp)
                            }
                        }
                    }
                }
                3 -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("$locLabel — Güncel Namaz Vakitleri", color = accentColor, fontWeight = FontWeight.SemiBold)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Ezan Hatırlatması (5 sn ses)", color = textPrimary, fontSize = 13.sp)
                            Switch(checked = adhanEnabled, onCheckedChange = { enabled ->
                                adhanEnabled = enabled
                                prefs.edit().putBoolean("adhan_reminder", enabled).apply()
                                if (enabled) AdhanReminderManager.scheduleDailyReminders(context, vakitler, adhanLeadMin)
                                else AdhanReminderManager.cancelReminders(context)
                            })
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                scope.launch {
                                    val (lat, lon) = AdhanReminderManager.getDeviceCoordsOrDefault(context)
                                    runCatching { AdhanReminderManager.fetchPrayerTimesByLocation(lat, lon) }.onSuccess { fetched ->
                                        vakitler = fetched
                                        locLabel = "Konum (${String.format("%.2f", lat)}, ${String.format("%.2f", lon)})"
                                        if (adhanEnabled) AdhanReminderManager.scheduleDailyReminders(context, fetched, adhanLeadMin)
                                    }
                                }
                            }) { Text("Konuma Göre Güncelle", fontSize = 12.sp) }
                            OutlinedButton(onClick = { AdhanReminderManager.playFiveSecondAdhanTone() }) { Text("5 sn Ezan Test", color = textPrimary, fontSize = 12.sp) }
                        }
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(vakitler) { (ad, saat) ->
                                Card(colors = CardDefaults.cardColors(containerColor = cardColor)) {
                                    Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(ad, color = textPrimary, fontWeight = FontWeight.Medium)
                                        Text(saat, color = accentColor, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
                4 -> {
                    val (lat, lon) = remember { AdhanReminderManager.getDeviceCoordsOrDefault(context) }
                    QiblaCompassScreen(lat = lat, lon = lon, accentColor = accentColor, textColor = textPrimary)
                }
                5 -> {
                    if (inAppYoutubeUrl != null) {
                        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(inAppYoutubeTitle, color = accentColor, fontWeight = FontWeight.Bold, maxLines = 1)
                                TextButton(onClick = { inAppYoutubeUrl = null }) { Text("Dini Videolara Dön") }
                            }
                            AndroidView(
                                factory = { ctx ->
                                    android.webkit.WebView(ctx).apply {
                                        settings.javaScriptEnabled = true
                                        settings.domStorageEnabled = true
                                        settings.mediaPlaybackRequiresUserGesture = false
                                        settings.loadsImagesAutomatically = true
                                        settings.setSupportMultipleWindows(false)
                                        settings.javaScriptCanOpenWindowsAutomatically = false
                                        android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                        webViewClient = object : android.webkit.WebViewClient() {
                                            override fun shouldOverrideUrlLoading(
                                                view: android.webkit.WebView?,
                                                request: android.webkit.WebResourceRequest?
                                            ): Boolean {
                                                val scheme = request?.url?.scheme
                                                return scheme != "http" && scheme != "https"
                                            }
                                        }
                                        webChromeClient = android.webkit.WebChromeClient()
                                        loadUrl(playbackWebUrl(inAppYoutubeUrl!!))
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().weight(1f)
                            )
                        }
                    } else {
                    val kb = remember {
                        listOf(
                            KnowledgeCard("Akaid", "Tevhid ve Ehl-i Sünnet İtikadı", "Allah'ın zatında, sıfatlarında ve fiillerinde bir olduğunu kabul etmek; Kur'an ve sahih sünnet çizgisinde dengeli inanç esaslarına bağlı kalmaktır."),
                            KnowledgeCard("Akaid", "İmanın 6 Şartı (Âmentü)", "Allah'a, meleklerine, kitaplarına, peygamberlerine, ahiret gününe ve hayır ile şerrin Allah'ın takdiriyle olduğuna iman etmektir."),
                            KnowledgeCard("Akaid", "Zâtî ve Sübûtî Sıfatlar", "Zâtî: Vücud, Kıdem, Bekâ, Vahdâniyet, Muhâlefetün lil-havâdis, Kıyâm bi-nefsihî. Sübûtî: Hayat, İlim, Sem', Basar, İrade, Kudret, Kelâm, Tekvîn."),
                            KnowledgeCard("Tefsir", "Fâtiha Suresi Tefsiri", "Kur'an'ın özeti olan Fâtiha; hamd ile başlar, yalnız Allah'a kulluk ve yardım dilemeyi öğretir, Sırât-ı Müstakîm duasıyla biter."),
                            KnowledgeCard("Tefsir", "Âyetü'l-Kürsî Hikmetleri (Bakara, 255)", "Allah'ın Hayy ve Kayyûm olduğunu, O'nu uyku tutmadığını, ilminin gökleri ve yeri kuşattığını bildirir."),
                            KnowledgeCard("Tefsir", "İnşirah ve Asr Sureleri", "Her zorlukla beraber bir kolaylık vardır (İnşirah, 5). Kurtuluş iman, salih amel, hakkı ve sabrı tavsiye iledir (Asr)."),
                            KnowledgeCard("Siyer", "İlk Vahiy, Hicret ve Medine Vesikası", "Hira'da 'Oku!' emriyle başlayan risalet; 622 Hicret'i, Ensar-Muhacir kardeşliği ve Medine Vesikası ile kurumsallaştı."),
                            KnowledgeCard("Siyer", "Hudeybiye, Mekke'nin Fethi ve Veda Hutbesi", "628 Hudeybiye Barışı, 630 Mekke'nin fethi ve 632 Veda Hutbesi'nde insan hakları ile takva üstünlüğü ilan edildi."),
                            KnowledgeCard("Peygamberler", "Hz. Âdem, Nuh, İbrahim, Yusuf, Musa, İsa", "Tevhid, sabır, iffet, tevekkül ve merhamet örnekleriyle peygamber kıssaları."),
                            KnowledgeCard("Sahabiler", "Hulefâ-i Râşidîn, Hz. Hatice & Hz. Bilâl", "Hz. Ebubekir, Hz. Ömer, Hz. Osman, Hz. Ali, Hz. Hatice ve Hz. Bilâl-i Habeşî'nin örnek hayatları."),
                            KnowledgeCard("Kur'an Merkezi", "Fâtiha, Yâsîn, İnşirah, Asr & İhlâs (Arapça + Meal)", "Bilin ki kalpler ancak Allah'ı anmakla huzur bulur (Ra'd, 28). Sesli Kur'an ve kaldığın yerden devam desteği."),
                            KnowledgeCard("Kandil Takvimi", "2026–2027 Diyanet Dini Günler", "10 Aralık 2026 Üç Aylar & Regaip • 4 Ocak Miraç • 22 Ocak Berat • 8 Şubat Ramazan • 5 Mart Kadir Gecesi."),
                            KnowledgeCard("İlmihal", "İslam'ın 5 Şartı, Abdest & Gusül", "Kelime-i Şehadet, Namaz (Sabah 4, Öğle 10, İkindi 8, Akşam 5, Yatsı 13 rekât), Zekât, Oruç, Hac."),
                            KnowledgeCard("Peygamberler", "Hz. Âdem (a.s.)", "Kur'an'da insanın yaratılışı, Hz. Âdem'e isimlerin öğretilmesi, imtihan ve tövbe anlatılır. Bakara 2:30–39 ve Tâhâ 20:115–123."),
                            KnowledgeCard("Peygamberler", "Hz. Nuh (a.s.)", "Uzun süre kavmini tevhide çağırması, sabrı ve tufan kıssası. Hûd 11:25–49 ve Nûh sûresi."),
                            KnowledgeCard("Peygamberler", "Hz. İbrahim (a.s.)", "Putperestliğe karşı tevhid mücadelesi, ateş imtihanı, Kâbe'nin inşası ve teslimiyet. Enbiyâ 21:51–70; Bakara 2:124–129."),
                            KnowledgeCard("Peygamberler", "Hz. İsmail (a.s.)", "Babasına itaati, kurban imtihanındaki teslimiyeti ve Kâbe'nin inşasına katkısı. Sâffât 37:100–111; Bakara 2:127."),
                            KnowledgeCard("Peygamberler", "Hz. Yusuf (a.s.)", "Kardeşlerinin kıskançlığı, kuyu, iffet imtihanı, zindan ve affedicilik. Yusuf sûresi baştan sona bu kıssayı anlatır."),
                            KnowledgeCard("Peygamberler", "Hz. Eyyûb (a.s.)", "Hastalık ve sıkıntı karşısında sabır, dua ve Allah'ın rahmetine güven. Enbiyâ 21:83–84; Sâd 38:41–44."),
                            KnowledgeCard("Peygamberler", "Hz. Musa (a.s.)", "Firavun'a karşı hakikati söylemesi, İsrailoğulları'nın kurtuluşu ve vahiy. Kasas 28; Tâhâ 20; A'râf 7."),
                            KnowledgeCard("Peygamberler", "Hz. Dâvûd ve Hz. Süleyman (a.s.)", "Adalet, hikmet, şükür ve emanet bilinci. Sâd 38:17–40; Neml 27:15–44."),
                            KnowledgeCard("Peygamberler", "Hz. Yunus (a.s.)", "Zorlukta Allah'a yöneliş ve samimi dua. Enbiyâ 21:87–88; Sâffât 37:139–148."),
                            KnowledgeCard("Peygamberler", "Hz. Zekeriyyâ ve Hz. Yahyâ (a.s.)", "İbadet, güzel ahlak, dua ve Allah'ın rahmetinden ümit kesmeme. Âl-i İmrân 3:38–41; Meryem 19:2–15."),
                            KnowledgeCard("Peygamberler", "Hz. İsa (a.s.)", "Kur'an'a göre Allah'ın kulu ve elçisi, Meryem oğlu Mesih'tir; doğumu ve mucizeleri anlatılır. Âl-i İmrân 3:45–55; Mâide 5:110."),
                            KnowledgeCard("Sahabiler", "Hz. Ebû Bekir (r.a.)", "Hicrette Peygamberimize yol arkadaşlığı, sadakati ve ilk halife oluşuyla bilinir. Sakinliği ve fedakârlığı siyer kaynaklarında öne çıkar."),
                            KnowledgeCard("Sahabiler", "Hz. Ömer (r.a.)", "Adalet hassasiyeti, istişare ve kamu emanetini koruma anlayışıyla tanınır. İkinci halifedir."),
                            KnowledgeCard("Sahabiler", "Hz. Osman (r.a.)", "Hayâsı, cömertliği ve Kur'an mushaflarının çoğaltılıp merkezlere gönderilmesi hizmetiyle anılır. Üçüncü halifedir."),
                            KnowledgeCard("Sahabiler", "Hz. Ali (r.a.)", "İlim, cesaret ve hikmetiyle tanınır. Dördüncü halifedir; erken dönem İslam tarihinde önemli bir yere sahiptir."),
                            KnowledgeCard("Sahabiler", "Hz. Hatice (r.a.)", "İslam'ı ilk kabul eden kişidir. İlk vahiy sonrasında Peygamberimize destek olmuş, malı ve gönlüyle İslam davetine katkı sunmuştur."),
                            KnowledgeCard("Sahabiler", "Hz. Bilâl-i Habeşî (r.a.)", "İnancı sebebiyle ağır baskılara rağmen sebat etmiş, İslam'ın ilk müezzinlerinden biri olmuştur."),
                            KnowledgeCard("Sahabiler", "Mus'ab bin Umeyr (r.a.)", "Medine'ye gönderilen ilk öğretmen ve davetçilerden biridir. Tebliğde nezaket ve fedakârlık örneğidir."),
                            KnowledgeCard("Sahabiler", "Selmân-ı Fârisî (r.a.)", "Hakikati arayışı ve Hendek Gazvesi'nde hendek fikrini önermesiyle tanınır."),
                            KnowledgeCard("Sahabiler", "Abdurrahman bin Avf (r.a.)", "Ticarette dürüstlüğü, cömertliği ve ihtiyaç sahiplerine yardımıyla örnek gösterilir."),
                            KnowledgeCard("Siyer", "Mekke Dönemi", "İlk vahiyden hicrete kadar tebliğ, sabır, boykot, Habeşistan hicreti ve Müslümanların inançlarını koruma mücadelesi."),
                            KnowledgeCard("Siyer", "Medine Dönemi", "Mescid-i Nebevî'nin inşası, muhacir-ensar kardeşliği, Medine toplumunun düzenlenmesi ve savunma mücadeleleri."),
                            KnowledgeCard("Siyer", "Veda Haccı ve Veda Hutbesi", "Can, mal ve onur dokunulmazlığı, emanet, kul hakkı ve kardeşlik ilkeleri üzerinde durulur. Rivayetler hadis kaynaklarında farklı lafızlarla aktarılır."),
                            KnowledgeCard("Tefsir", "İhlâs Sûresi", "Allah'ın birliğini, hiçbir şeye muhtaç olmadığını ve eşinin/benzerinin bulunmadığını bildirir. Tevhidin özlü anlatımıdır."),
                            KnowledgeCard("Tefsir", "Felak ve Nâs Sureleri", "İnsanın görünen ve görünmeyen kötülüklerden Allah'a sığınmasını öğreten iki sûredir."),
                            KnowledgeCard("Tefsir", "Hucurât 49:13", "İnsanların farklı kavim ve topluluklar halinde yaratılmasının tanışma vesilesi olduğu, üstünlüğün takva ile ölçüldüğü bildirilir."),
                            KnowledgeCard("Hadis", "Ameller Niyetlere Göredir", "Buhârî ve Müslim'de yer alan hadis, amellerin değerinde niyetin belirleyici olduğunu öğretir."),
                            KnowledgeCard("Hadis", "Kendisi İçin İstediğini Kardeşi İçin İstemek", "Müslim ve Buhârî'de aktarılan hadis, müminler arasında samimiyet ve iyilik istemeyi vurgular."),
                            KnowledgeCard("Ahlak", "Doğruluk ve Emanet", "Müslüman'ın sözünde, alışverişinde ve sorumluluklarında güvenilir olması; emaneti ehline vermesi temel ahlak ilkelerindendir."),
                            KnowledgeCard("Ahlak", "Komşuluk ve Kul Hakkı", "Komşuya eziyet etmemek, ihtiyaç sahibini gözetmek ve başkasının hakkını ihlal etmemek dinî ahlakın temel konularındandır."),
                            KnowledgeCard("Dua", "Sıkıntı Anında Dua", "Enbiyâ 21:87'de Hz. Yunus'un duası yer alır: 'Senden başka ilah yoktur. Seni tenzih ederim. Ben gerçekten zalimlerden oldum.'"),
                            KnowledgeCard("İslam Tarihi", "Hicrî Takvimin Başlangıcı", "Hicrî takvim, Hz. Ömer döneminde hicret olayı başlangıç alınarak düzenlenmiştir; ay yılı esasına dayanır.")
                        )
                    }
                    var kbCat by remember { mutableStateOf("Tümü") }
                    val cats = listOf("Tümü", "Akaid", "Tefsir", "Siyer", "Peygamberler", "Sahabiler", "İlmihal", "Hadis", "Ahlak", "Dua", "İslam Tarihi", "Dini Videolar")
                    val religiousVideos = listOf(
                        Triple("Diyanet TV — Resmî Videolar", "Kur'an, tefsir, sohbet ve dini programlar", "https://www.youtube.com/@diyanetv/videos"),
                        Triple("TRT Diyanet Çocuk", "Çocuklara yönelik değerler eğitimi ve çizgi filmler", "https://www.youtube.com/@TRTDiyanetCocuk/videos"),
                        Triple("Temelden Öğreniyorum — Besmele", "Besmele ve günlük dini bilgiler", "https://www.youtube.com/watch?v=W8XSzixXGjM"),
                        Triple("Yıldızlar Gibi — İyiler Cemiyeti", "İyilik ve yardımlaşma temalı çizgi film", "https://www.youtube.com/watch?v=FCyR9gYxQ4k"),
                        Triple("Değerler Takımı — Sorumluluk", "Sorumluluk ve güzel ahlak", "https://www.youtube.com/watch?v=QZ20g0_q-Fg"),
                        Triple("Yunus Emre — TRT İzle", "Tarih ve maneviyat temalı dizi", "https://www.youtube.com/watch?v=ANayfUkfV-s")
                    )
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            cats.forEach { c ->
                                val act = kbCat == c
                                Surface(shape = RoundedCornerShape(10.dp), color = if (act) accentColor else cardColor, modifier = Modifier.clickable { kbCat = c }) {
                                    Text(c, color = if (act) Color.White else textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        if (kbCat == "Dini Videolar") {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                item {
                                    Text("Videolar uygulama içinde açılır. Oynatma YouTube bağlantısına ve içerik sahibinin gömme iznine bağlıdır.", color = textPrimary, fontSize = 12.sp)
                                }
                                items(religiousVideos) { video ->
                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = cardColor),
                                        modifier = Modifier.fillMaxWidth().clickable {
                                            inAppYoutubeTitle = video.first
                                            inAppYoutubeUrl = video.third
                                        }
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp)) {
                                            Text(video.first, color = accentColor, fontWeight = FontWeight.Bold)
                                            Text(video.second, color = textPrimary, fontSize = 12.sp)
                                            Text("Uygulama içinde izle  ▶", color = accentColor, fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(kb.filter { kbCat == "Tümü" || it.category == kbCat }) { item ->
                                    Card(colors = CardDefaults.cardColors(containerColor = cardColor)) {
                                        Column(modifier = Modifier.padding(14.dp)) {
                                            Text("[${item.category}] ${item.title}", color = accentColor, fontWeight = FontWeight.Bold)
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(item.body, color = textPrimary, fontSize = (13 * textScale).sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    }
                }
                6 -> {
                    if (inAppYoutubeUrl != null) {
                        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(inAppYoutubeTitle, color = accentColor, fontWeight = FontWeight.Bold, maxLines = 1)
                                TextButton(onClick = { inAppYoutubeUrl = null }) { Text("Videolara Dön") }
                            }
                            AndroidView(
                                factory = { ctx ->
                                    android.webkit.WebView(ctx).apply {
                                        settings.javaScriptEnabled = true
                                        settings.domStorageEnabled = true
                                        settings.mediaPlaybackRequiresUserGesture = false
                                        settings.loadsImagesAutomatically = true
                                        settings.setSupportMultipleWindows(false)
                                        settings.javaScriptCanOpenWindowsAutomatically = false
                                        android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                        webViewClient = object : android.webkit.WebViewClient() {
                                            override fun shouldOverrideUrlLoading(
                                                view: android.webkit.WebView?,
                                                request: android.webkit.WebResourceRequest?
                                            ): Boolean {
                                                val scheme = request?.url?.scheme
                                                return scheme != "http" && scheme != "https"
                                            }
                                        }
                                        webChromeClient = android.webkit.WebChromeClient()
                                        loadUrl(playbackWebUrl(inAppYoutubeUrl!!))
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().weight(1f)
                            )
                        }
                    } else {
                    data class QuizQ(val q: String, val options: List<String>, val answerIdx: Int)
                    data class KidsVideo(val badge: String, val title: String, val desc: String, val url: String)
                    val kidsVideos = remember {
                        listOf(
                            KidsVideo("Resmî Kanal", "TRT Diyanet Çocuk — Tüm Videolar", "Değerler eğitimi, çizgi filmler ve eğlenceli bilgiler.", "https://www.youtube.com/@TRTDiyanetCocuk/videos"),
                            KidsVideo("Resmî Kanal", "TRT Çocuk — Çizgi Filmler", "Rafadan Tayfa, Akıllı Tavşan Momo, İbi ve çocuk programları.", "https://www.youtube.com/@TRTCocuk/videos"),
                            KidsVideo("Resmî Kanal", "Diyanet TV — Çocuk ve Aile", "Çocuklara ve ailelere yönelik dinî içerikler, sohbetler ve eğitim.", "https://www.youtube.com/@diyanetv/videos"),
                            KidsVideo("Resmî Kanal", "TRT EBA — Eğitim Videoları", "Okul dersleri, temel beceriler ve eğitici yayınlar.", "https://www.youtube.com/@TRTEBA/videos"),
                            KidsVideo("Çizgi Film", "Temelden Öğreniyorum — Besmele", "Besmele ve günlük hayatta güzel davranışlar.", "https://www.youtube.com/watch?v=W8XSzixXGjM"),
                            KidsVideo("Çizgi Film", "Yıldızlar Gibi — İyiler Cemiyeti", "İyilik, paylaşma ve yardımlaşma.", "https://www.youtube.com/watch?v=FCyR9gYxQ4k"),
                            KidsVideo("Çizgi Film", "Değerler Takımı — Sorumluluk", "Sorumluluk alma ve sözünde durma.", "https://www.youtube.com/watch?v=QZ20g0_q-Fg"),
                            KidsVideo("Öğrenme", "Diyanet Çocuk — Peygamberimizi Tanıyalım", "Peygamberimizin örnek ahlakı ve günlük hayattan güzel davranışlar.", "https://www.youtube.com/@TRTDiyanetCocuk/videos"),
                            KidsVideo("Öğrenme", "TRT Çocuk — Bilim ve Keşif", "Merak, doğa, bilim ve keşif içerikleri.", "https://www.youtube.com/@TRTCocuk/videos")
                        )
                    }
                    val quiz = remember {
                        listOf(
                            QuizQ("İslam'ın şartı kaçtır?", listOf("3", "5", "6"), 1),
                            QuizQ("İmanın şartı kaçtır?", listOf("4", "5", "6"), 2),
                            QuizQ("İlk insan ve ilk peygamber kimdir?", listOf("Hz. Âdem (a.s.)", "Hz. Nuh (a.s.)", "Hz. İbrahim (a.s.)"), 0),
                            QuizQ("Kâbe hangi şehirdedir?", listOf("Medine", "Kudüs", "Mekke"), 2),
                            QuizQ("Müslümanların kutsal kitabı hangisidir?", listOf("Tevrat", "Kur'an-ı Kerim", "İncil"), 1),
                            QuizQ("Günde kaç vakit namaz vardır?", listOf("3", "4", "5"), 2),
                            QuizQ("Ramazan ayında hangi ibadet yapılır?", listOf("Oruç", "Hac", "Kurban"), 0),
                            QuizQ("Paylaşmak ve yardım etmek hangi güzel davranıştır?", listOf("Cimrilik", "Cömertlik", "Kibir"), 1),
                            QuizQ("Hz. Nuh'un gemisi hangi kıssada anlatılır?", listOf("Tufan", "Hicret", "Bedir"), 0),
                            QuizQ("Selamlaşırken ne söyleriz?", listOf("Günaydın", "Selamün aleyküm", "Hoşça kal"), 1)
                        )
                    }
                    var qIdx by remember { mutableStateOf(0) }
                    var score by remember { mutableStateOf(0) }
                    var feedback by remember { mutableStateOf("") }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        item {
                            Text("Çocuk Dünyası • Güvenli içerik seçkisi", color = accentColor, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text("Videolar uygulama içindeki oynatıcıda açılır. YouTube kanal ve video erişimi internet bağlantısına bağlıdır.", color = textPrimary.copy(alpha = 0.8f), fontSize = 11.sp)
                        }
                        items(kidsVideos) { v ->
                            Card(colors = CardDefaults.cardColors(containerColor = cardColor), modifier = Modifier.fillMaxWidth().clickable {
                                if (v.url.contains("youtube.com") || v.url.contains("youtu.be")) {
                                    inAppYoutubeTitle = v.title
                                    inAppYoutubeUrl = v.url
                                } else context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(v.url)))
                            }) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text("[${v.badge}] ${v.title}", color = accentColor, fontWeight = FontWeight.Bold)
                                    Text(v.desc, color = textPrimary, fontSize = 13.sp)
                                }
                            }
                        }
                        item {
                            Card(colors = CardDefaults.cardColors(containerColor = cardColor)) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Mini Yarışma (Skor: $score / ${quiz.size})", color = accentColor, fontWeight = FontWeight.Bold)
                                    val cur = quiz[qIdx]
                                    Text(cur.q, color = textPrimary, fontWeight = FontWeight.SemiBold)
                                    cur.options.forEachIndexed { idx, opt ->
                                        Button(onClick = {
                                            if (idx == cur.answerIdx) { score += 1; feedback = "Maşallah! Doğru cevap." }
                                            else { feedback = "Doğru cevap: ${cur.options[cur.answerIdx]}" }
                                            qIdx = (qIdx + 1) % quiz.size
                                        }, modifier = Modifier.fillMaxWidth()) { Text(opt) }
                                    }
                                    if (feedback.isNotBlank()) Text(feedback, color = accentColor, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                    }
                }
                7 -> {
                    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Canlı Altın & Döviz", color = accentColor, fontWeight = FontWeight.Bold)
                                Text("Sayfa son yüklenme: $marketUpdatedAt", color = textPrimary, fontSize = 11.sp)
                            }
                            IconButton(onClick = { marketUpdatedAt = "Yenileniyor..."; marketReload += 1 }) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Kurları yenile", tint = accentColor)
                            }
                        }
                        AndroidView(
                            factory = { ctx ->
                                android.webkit.WebView(ctx).apply {
                                    settings.javaScriptEnabled = true
                                    settings.domStorageEnabled = true
                                    settings.loadsImagesAutomatically = true
                                    settings.setSupportMultipleWindows(false)
                                    webViewClient = object : android.webkit.WebViewClient() {
                                        override fun onPageFinished(view: android.webkit.WebView?, url: String?) {
                                            super.onPageFinished(view, url)
                                            marketUpdatedAt = nowTimestamp()
                                            prefs.edit().putString("market_updated_at", marketUpdatedAt).apply()
                                        }
                                    }
                                    webChromeClient = android.webkit.WebChromeClient()
                                    tag = marketReload
                                    loadUrl("https://www.haremaltin.com/?lang=tr")
                                }
                            },
                            update = { view ->
                                if (view.tag != marketReload) {
                                    view.tag = marketReload
                                    view.reload()
                                }
                            },
                            modifier = Modifier.fillMaxWidth().weight(1f)
                        )
                    }
                }
                8 -> {
                    if (inAppNewsUrl != null) {
                        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(inAppNewsTitle, color = accentColor, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f))
                                TextButton(onClick = { inAppNewsUrl = null }) { Text("Haber listesine dön") }
                            }
                            AndroidView(
                                factory = { ctx ->
                                    android.webkit.WebView(ctx).apply {
                                        settings.javaScriptEnabled = true
                                        settings.domStorageEnabled = true
                                        settings.loadsImagesAutomatically = true
                                        settings.setSupportMultipleWindows(false)
                                        webViewClient = object : android.webkit.WebViewClient() {
                                            override fun shouldOverrideUrlLoading(
                                                view: android.webkit.WebView?,
                                                request: android.webkit.WebResourceRequest?
                                            ): Boolean {
                                                val scheme = request?.url?.scheme
                                                return scheme != "http" && scheme != "https"
                                            }
                                        }
                                        webChromeClient = android.webkit.WebChromeClient()
                                        loadUrl(inAppNewsUrl!!)
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().weight(1f)
                            )
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Güncel Haberler • Çoklu Kaynak", color = accentColor, fontWeight = FontWeight.Bold)
                                    Text("Son güncelleme: $newsUpdatedAt", color = textPrimary, fontSize = 11.sp)
                                }
                                IconButton(onClick = { scope.launch { refreshNews() } }) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = "Haberleri yenile", tint = accentColor)
                                }
                            }
                            if (newsLoading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            if (newsError.isNotBlank()) Text(newsError, color = Color(0xFFFCA5A5), fontSize = 12.sp)
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(newsEntries) { entry ->
                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = cardColor),
                                        modifier = Modifier.fillMaxWidth().clickable {
                                            inAppNewsTitle = entry.title
                                            inAppNewsUrl = entry.url
                                        }
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Text(entry.source, color = accentColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                Text(entry.time, color = textPrimary.copy(alpha = 0.65f), fontSize = 10.sp)
                                            }
                                            Text(entry.title, color = textPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                            if (entry.summary.isNotBlank()) Text(entry.summary, color = textPrimary.copy(alpha = 0.82f), fontSize = 12.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                            Text("Haberi uygulama içinde oku  ›", color = accentColor, fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                9 -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Adıyaman • 5 Günlük Canlı Tahmin", color = accentColor, fontWeight = FontWeight.Bold)
                                Text("Son güncelleme: $weatherUpdatedAt", color = textPrimary, fontSize = 11.sp)
                            }
                            IconButton(onClick = {
                                scope.launch {
                                    weatherLoading = true
                                    weatherError = ""
                                    runCatching { LiveWeather.fetchAdiyamanForecast() }
                                        .onSuccess {
                                            weatherDays = it
                                            weatherUpdatedAt = nowTimestamp()
                                            prefs.edit().putString("weather_updated_at", weatherUpdatedAt).apply()
                                        }
                                        .onFailure { weatherError = "Hava durumu alınamadı. Tekrar deneyin." }
                                    weatherLoading = false
                                }
                            }) { Icon(Icons.Rounded.Refresh, contentDescription = "Yenile", tint = accentColor) }
                        }
                        if (weatherLoading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        if (weatherError.isNotBlank()) Text(weatherError, color = Color(0xFFFCA5A5), fontSize = 12.sp)
                        if (weatherDays.isEmpty() && !weatherLoading) Text("Tahmin henüz yüklenmedi.", color = textPrimary)
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(weatherDays) { day ->
                                Card(colors = CardDefaults.cardColors(containerColor = cardColor)) {
                                    Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Column {
                                            Text(day.date, color = textPrimary, fontWeight = FontWeight.Medium)
                                            Text(day.description, color = accentColor, fontSize = 12.sp)
                                        }
                                        Text("${day.maxC}° / ${day.minC}°C", color = accentColor, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
                10 -> {
                    var count by remember { mutableStateOf(prefs.getInt("zikir_count", 0)) }
                    Column(modifier = Modifier.fillMaxWidth().padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Sübhanallah (Hedef: 33)", color = accentColor, fontSize = 16.sp)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("$count", color = textPrimary, fontSize = 56.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(20.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(onClick = { count = (count + 1) % 34; prefs.edit().putInt("zikir_count", count).apply() }) { Text("Zikir Çek (+1)") }
                            OutlinedButton(onClick = { count = 0; prefs.edit().putInt("zikir_count", 0).apply() }) { Text("Sıfırla", color = textPrimary) }
                        }
                    }
                }
                12 -> {
                    SuperLigScreen(
                        data = superLigData,
                        loading = superLigLoading,
                        error = superLigError,
                        backgroundColor = bgColor,
                        cardColor = cardColor,
                        textColor = textPrimary,
                        accentColor = accentColor,
                        onRefresh = {
                            scope.launch {
                                superLigLoading = true
                                superLigError = ""
                                runCatching { SuperLigDataSource.fetch() }
                                    .onSuccess { superLigData = it }
                                    .onFailure { superLigError = it.message ?: "Süper Lig verileri alınamadı." }
                                superLigLoading = false
                            }
                        }
                    )
                }
                11 -> {
                    // KAPSAMLI AYARLAR MODÜLÜ
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        item { Text("Görünüm & Tema", color = accentColor, fontWeight = FontWeight.Bold, fontSize = 15.sp) }
                        item {
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(
                                    "zumrut" to "1. Zümrüt & Altın",
                                    "gece" to "2. Gece Mavisi",
                                    "krem" to "3. Sıcak Krem",
                                    "kabe" to "4. Kâbe Siyahı (OLED)",
                                    "turkuaz" to "5. Turkuaz Çini",
                                    "bordo" to "6. Bordo & Kehribar"
                                ).forEach { (key, label) ->
                                    FilterChip(
                                        selected = themeMode == key,
                                        onClick = { themeMode = key; prefs.edit().putString("theme_mode", key).apply() },
                                        label = { Text(label, fontSize = 12.sp) }
                                    )
                                }
                            }
                        }
                        item {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Büyük Yazı / TV Modu", color = textPrimary)
                                Switch(checked = largeTextMode, onCheckedChange = { largeTextMode = it; prefs.edit().putBoolean("large_text", it).apply() })
                            }
                        }
                        item { Text("Yayın & HD Kalite Ayarları", color = accentColor, fontWeight = FontWeight.Bold, fontSize = 15.sp) }
                        item {
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("Otomatik", "1080p Full HD", "720p HD", "480p SD", "360p Tasarruf").forEach { q ->
                                    FilterChip(selected = selectedQuality == q, onClick = { applyVideoQuality(q) }, label = { Text(q, fontSize = 11.sp) })
                                }
                            }
                        }
                        item {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Altyazıları Aç / Kapat", color = textPrimary)
                                Switch(checked = subtitlesEnabled, onCheckedChange = { setSubtitlesEnabled(it) })
                            }
                            Text("Yalnızca yayın altyazı izi içeriyorsa çalışır.", color = accentColor, fontSize = 11.sp)
                        }
                        item {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Otomatik Kanal Güncelleme", color = textPrimary)
                                Switch(checked = autoUpdateEnabled, onCheckedChange = { autoUpdateEnabled = it; prefs.edit().putBoolean("auto_update", it).apply() })
                            }
                        }
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(15, 30, 60).forEach { min ->
                                    FilterChip(selected = updateIntervalMin == min, onClick = { updateIntervalMin = min; prefs.edit().putInt("update_interval", min).apply() }, label = { Text("$min dk", fontSize = 12.sp) })
                                }
                            }
                        }
                        item { Text("Ezan & Aile Güvenliği", color = accentColor, fontWeight = FontWeight.Bold, fontSize = 15.sp) }
                        item {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("5 sn Ezan Hatırlatması", color = textPrimary)
                                Switch(checked = adhanEnabled, onCheckedChange = { adhanEnabled = it; prefs.edit().putBoolean("adhan_reminder", it).apply() })
                            }
                        }
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(0 to "Vaktinde", 10 to "10 dk önce", 15 to "15 dk önce").forEach { (m, lbl) ->
                                    FilterChip(selected = adhanLeadMin == m, onClick = { adhanLeadMin = m; prefs.edit().putInt("adhan_lead_min", m).apply(); if (adhanEnabled) AdhanReminderManager.scheduleDailyReminders(context, vakitler, m) }, label = { Text(lbl, fontSize = 12.sp) })
                                }
                            }
                        }
                        item {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Çocuk Kilidi (Ayar/Kaynak Gizle)", color = textPrimary)
                                Switch(checked = kidsLockEnabled, onCheckedChange = { kidsLockEnabled = it; prefs.edit().putBoolean("kids_lock", it).apply() })
                            }
                        }
                        item { Text("GitHub Otomatik Arama (.json & Canlı Yayın)", color = accentColor, fontWeight = FontWeight.Bold, fontSize = 15.sp) }
                        item {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Açılışta GitHub'dan Otomatik Çek", color = textPrimary)
                                Switch(checked = githubAutoEnabled, onCheckedChange = {
                                    githubAutoEnabled = it
                                    prefs.edit().putBoolean("github_auto", it).apply()
                                })
                            }
                            OutlinedTextField(
                                value = githubQuery,
                                onValueChange = { githubQuery = it; prefs.edit().putString("github_query", it).apply() },
                                label = { Text("GitHub Arama Kelimesi / Kullanıcı") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Button(onClick = {
                                scope.launch {
                                    githubStatus = "GitHub'da aranıyor..."
                                    runCatching { PlaylistSources.searchGitHubAndImport(githubQuery) }
                                        .onSuccess { list ->
                                            customChannels = (customChannels + list).distinctBy { it.streamUrl ?: it.name }
                                            githubStatus = "${list.size} kanal/JSON eklendi."
                                        }
                                        .onFailure { githubStatus = "GitHub araması başarısız oldu." }
                                }
                            }) { Text("Şimdi GitHub'dan Ara & Çek", fontSize = 12.sp) }
                            if (githubStatus.isNotBlank()) Text(githubStatus, color = accentColor, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                        }
                        item { Text("Android Özel DNS (İsteğe Bağlı)", color = accentColor, fontWeight = FontWeight.Bold, fontSize = 15.sp) }
                        item {
                            Text("Google DNS için aşağıdaki sağlayıcıyı seçip Android ayarlarından etkinleştirin.", color = textPrimary, fontSize = 12.sp)
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                NetworkPrivacyManager.dnsPresets.filter { it.second.isNotBlank() }.forEach { (label, ip) ->
                                    FilterChip(
                                        selected = selectedDnsIp == ip,
                                        onClick = {
                                            selectedDnsIp = ip
                                            prefs.edit().putString("dns_ip", ip).apply()
                                        },
                                        label = { Text(label, fontSize = 11.sp) }
                                    )
                                }
                            }
                            Text(
                                "Android Özel DNS ana bilgisayar adı: ${NetworkPrivacyManager.privateDnsHostname(selectedDnsIp)}",
                                color = accentColor,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                            Text(
                                "Ayarlar düğmesi Android'in kendi Özel DNS ekranını açar. Bu yöntem cihaz genelinde DNS ayarıdır; uygulama sahte bir VPN tüneli başlatmaz.",
                                color = textPrimary,
                                fontSize = 11.sp
                            )
                            OutlinedButton(onClick = { NetworkPrivacyManager.openPrivateDnsSettings(context) }) {
                                Text("Android Özel DNS Ayarlarını Aç", color = textPrimary, fontSize = 12.sp)
                            }
                        }
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                VipActionButton(
                                    text = "Güncellemeyi Kontrol Et",
                                    icon = Icons.Rounded.SystemUpdate,
                                    containerColor = accentColor,
                                    contentColor = Color(0xFF0B1120)
                                ) {
                                    scope.launch {
                                        updateStatusText = "Güncelleme kontrol ediliyor..."
                                        val res = PlaylistSources.checkAppUpdate(currentVersion = currentVersionName)
                                        updateAvailable = res
                                        updateStatusText = if (res != null) {
                                            "Yeni sürüm bulundu: v${res.first}"
                                        } else {
                                            "Uygulamanız güncel (v$currentVersionName) veya henüz GitHub Release yayınlanmamış."
                                        }
                                    }
                                }
                                OutlinedButton(onClick = {
                                    prefs.edit().clear().apply()
                                    themeMode = "zumrut"
                                    selectedQuality = "Otomatik"
                                    largeTextMode = false
                                    kidsLockEnabled = false
                                }) {
                                    Text("Ayarları Sıfırla", color = textPrimary, fontSize = 12.sp)
                                }
                            }
                            if (updateStatusText.isNotBlank()) {
                                Text(updateStatusText, color = accentColor, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
