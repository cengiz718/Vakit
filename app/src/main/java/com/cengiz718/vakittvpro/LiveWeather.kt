package com.cengiz718.vakittvpro

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class WeatherDay(
    val date: String,
    val description: String,
    val minC: Int,
    val maxC: Int
)

object LiveWeather {
    suspend fun fetchAdiyamanForecast(): List<WeatherDay> = withContext(Dispatchers.IO) {
        val url = URL(
            "https://api.open-meteo.com/v1/forecast?latitude=37.7648&longitude=38.2786" +
                "&daily=weather_code,temperature_2m_max,temperature_2m_min" +
                "&timezone=Asia%2FIstanbul&forecast_days=5"
        )
        val connection = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 10000
            requestMethod = "GET"
            setRequestProperty("User-Agent", "ZamanTV/2.2")
        }
        try {
            val root = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            val daily = root.getJSONObject("daily")
            val dates = daily.getJSONArray("time")
            val codes = daily.getJSONArray("weather_code")
            val max = daily.getJSONArray("temperature_2m_max")
            val min = daily.getJSONArray("temperature_2m_min")
            (0 until dates.length()).map { index ->
                WeatherDay(
                    date = dates.optString(index),
                    description = description(codes.optInt(index, -1)),
                    minC = min.optDouble(index).toInt(),
                    maxC = max.optDouble(index).toInt()
                )
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun description(code: Int): String = when (code) {
        0 -> "Açık"
        1 -> "Çoğunlukla açık"
        2 -> "Parçalı bulutlu"
        3 -> "Kapalı"
        45, 48 -> "Sisli"
        51, 53, 55 -> "Çisenti"
        56, 57 -> "Donan çisenti"
        61, 63, 65 -> "Yağmurlu"
        66, 67 -> "Donan yağmur"
        71, 73, 75, 77 -> "Kar yağışlı"
        80, 81, 82 -> "Sağanak"
        85, 86 -> "Kar sağanağı"
        95, 96, 99 -> "Gök gürültülü fırtına"
        else -> "Durum bilgisi yok"
    }
}
