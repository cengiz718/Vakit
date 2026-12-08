package com.cengiz718.vakittvpro

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.location.LocationManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.sin

object AdhanReminderManager {

    private const val CHANNEL_ID = "vakittv_adhan_5s"

    @SuppressLint("MissingPermission")
    fun getDeviceCoordsOrDefault(context: Context): Pair<Double, Double> {
        return try {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val loc = lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                ?: lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
            if (loc != null) loc.latitude to loc.longitude else 37.7648 to 38.2786 // Adıyaman varsayılan
        } catch (_: Exception) {
            37.7648 to 38.2786
        }
    }

    suspend fun fetchPrayerTimesByLocation(lat: Double, lon: Double): List<Pair<String, String>> =
        withContext(Dispatchers.IO) {
            val urlStr = "https://api.aladhan.com/v1/timings?latitude=$lat&longitude=$lon&method=13"
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10000
                readTimeout = 10000
            }
            val raw = conn.inputStream.bufferedReader().use { it.readText() }
            val timings = JSONObject(raw).getJSONObject("data").getJSONObject("timings")
            listOf(
                "İmsak" to timings.getString("Fajr").take(5),
                "Güneş" to timings.getString("Sunrise").take(5),
                "Öğle" to timings.getString("Dhuhr").take(5),
                "İkindi" to timings.getString("Asr").take(5),
                "Akşam" to timings.getString("Maghrib").take(5),
                "Yatsı" to timings.getString("Isha").take(5)
            )
        }

    fun scheduleDailyReminders(context: Context, times: List<Pair<String, String>>, leadMinutes: Int = 0) {
        val saved = JSONArray()
        times.forEach { (name, time) -> saved.put(JSONObject().put("name", name).put("time", time)) }
        context.getSharedPreferences("vakittv_prefs", Context.MODE_PRIVATE).edit()
            .putString("adhan_times_json", saved.toString())
            .putInt("adhan_lead_min", leadMinutes.coerceIn(0, 60)).apply()
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val now = Calendar.getInstance()
        times.filter { it.first != "Güneş" }.forEach { (name, hhmm) ->
            val parts = hhmm.split(":")
            if (parts.size != 2) return@forEachIndexed
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, parts[0].toIntOrNull() ?: 0)
                set(Calendar.MINUTE, parts[1].toIntOrNull() ?: 0)
                set(Calendar.SECOND, 0)
                add(Calendar.MINUTE, -leadMinutes.coerceIn(0, 60))
                if (before(now)) add(Calendar.DAY_OF_YEAR, 1)
            }
            val intent = Intent(context, AdhanAlarmReceiver::class.java).putExtra("prayer_name", name)
            val pi = PendingIntent.getBroadcast(
                context,
                100 + name.hashCode().and(0x7fffffff) % 100000,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
                else am.setExact(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
            }.onFailure { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi) }
        }
    }

    fun cancelReminders(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val names = runCatching {
            val array = JSONArray(context.getSharedPreferences("vakittv_prefs", Context.MODE_PRIVATE)
                .getString("adhan_times_json", "[]"))
            (0 until array.length()).map { array.getJSONObject(it).optString("name") }
        }.getOrDefault(listOf("İmsak", "Öğle", "İkindi", "Akşam", "Yatsı"))
        names.forEach { name ->
            val intent = Intent(context, AdhanAlarmReceiver::class.java)
            val pi = PendingIntent.getBroadcast(
                context,
                100 + name.hashCode().and(0x7fffffff) % 100000,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            am.cancel(pi)
        }
    }

    /**
     * 5 saniyelik melodik ezan hatırlatma sesi çalar (tam 5.0 sn sonra durur).
     */
    fun playFiveSecondAdhanTone() {
        Thread {
            try {
                val sampleRate = 22050
                val durationSec = 5
                val totalSamples = sampleRate * durationSec
                val buffer = ShortArray(totalSamples)
                // Hicaz makamı çağrışımlı yumuşak 5 sn'lik uyarı melodisi
                val notes = doubleArrayOf(293.66, 311.13, 392.00, 440.00, 392.00)
                for (i in 0 until totalSamples) {
                    val seg = (i * notes.size) / totalSamples
                    val freq = notes[seg.coerceAtMost(notes.lastIndex)]
                    val t = i.toDouble() / sampleRate
                    val env = if (i < 1500) i / 1500.0 else if (i > totalSamples - 3000) (totalSamples - i) / 3000.0 else 1.0
                    buffer[i] = (sin(2.0 * PI * freq * t) * 12000.0 * env).toInt().toShort()
                }
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(buffer.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(buffer, 0, buffer.size)
                track.play()
                Thread.sleep(5000)
                track.stop()
                track.release()
            } catch (_: Exception) {
            }
        }.start()
    }

    fun showNotification(context: Context, prayerName: String) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(CHANNEL_ID, "Ezan Hatırlatması (5 sn)", NotificationManager.IMPORTANCE_HIGH)
            nm.createNotificationChannel(ch)
        }
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Namaz Vakti: $prayerName")
            .setContentText("$prayerName vakti girdi (5 sn ezan hatırlatması).")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        nm.notify(prayerName.hashCode(), notif)
    }
}

class AdhanAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val name = intent.getStringExtra("prayer_name") ?: "Namaz"
        AdhanReminderManager.showNotification(context, name)
        AdhanReminderManager.playFiveSecondAdhanTone()
        val prefs = context.getSharedPreferences("vakittv_prefs", Context.MODE_PRIVATE)
        runCatching {
            val array = JSONArray(prefs.getString("adhan_times_json", "[]"))
            val times = (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                val prayer = item.optString("name")
                val time = item.optString("time")
                if (prayer.isNotBlank() && time.isNotBlank()) prayer to time else null
            }
            if (times.isNotEmpty()) AdhanReminderManager.scheduleDailyReminders(
                context, times, prefs.getInt("adhan_lead_min", 0)
            )
        }
    }
}

class AdhanBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != "android.intent.action.MY_PACKAGE_REPLACED") return
        val prefs = context.getSharedPreferences("vakittv_prefs", Context.MODE_PRIVATE)
        runCatching {
            val array = JSONArray(prefs.getString("adhan_times_json", "[]"))
            val times = (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                val prayer = item.optString("name")
                val time = item.optString("time")
                if (prayer.isNotBlank() && time.isNotBlank()) prayer to time else null
            }
            if (times.isNotEmpty() && prefs.getBoolean("adhan_reminder", false))
                AdhanReminderManager.scheduleDailyReminders(context, times, prefs.getInt("adhan_lead_min", 0))
        }
    }
}
