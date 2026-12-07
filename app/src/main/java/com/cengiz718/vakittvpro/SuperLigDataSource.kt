package com.cengiz718.vakittvpro

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

data class SuperLigStanding(
    val position: Int,
    val team: String,
    val played: Int,
    val won: Int,
    val drawn: Int,
    val lost: Int,
    val goalsFor: Int,
    val goalsAgainst: Int,
    val goalDifference: Int,
    val points: Int
)

data class SuperLigFixture(
    val week: Int,
    val homeTeam: String,
    val awayTeam: String,
    val homeScore: Int?,
    val awayScore: Int?,
    val status: String,
    val matchId: String
)

data class SuperLigScorer(
    val name: String,
    val team: String,
    val goals: Int
)

data class SuperLigClub(val id: Int, val name: String)

data class SuperLigData(
    val scrapedAt: String,
    val ageDays: Long?,
    val standings: List<SuperLigStanding>,
    val fixtures: List<SuperLigFixture>,
    val scorers: List<SuperLigScorer>,
    val clubs: List<SuperLigClub>
) {
    val isFresh: Boolean get() = ageDays != null && ageDays <= 7
}

object SuperLigDataSource {
    const val SOURCE_URL = "https://raw.githubusercontent.com/slaweally/superlig-api/main/tff_superlig_data.json"
    const val REPOSITORY_URL = "https://github.com/slaweally/superlig-api"

    suspend fun fetch(): SuperLigData = withContext(Dispatchers.IO) {
        val connection = (URL(SOURCE_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12000
            readTimeout = 18000
            requestMethod = "GET"
            setRequestProperty("User-Agent", "Zaman-SporMerkezi/1.0")
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = connection.responseCode
            require(code in 200..299) { "Veri sunucusu HTTP $code yanıtı verdi." }
            val raw = connection.inputStream.bufferedReader().use { it.readText() }
            val root = JSONObject(raw)
            val meta = root.optJSONObject("meta") ?: JSONObject()
            val scrapedAt = meta.optString("scraped_at", "")
            val ageDays = parseAgeDays(scrapedAt)

            val standingsArray = root.optJSONArray("standings")
            val standings = buildList {
                if (standingsArray != null) for (i in 0 until standingsArray.length()) {
                    val item = standingsArray.optJSONObject(i) ?: continue
                    add(SuperLigStanding(
                        position = item.optInt("position"),
                        team = item.optString("team"),
                        played = item.optInt("played"),
                        won = item.optInt("won"),
                        drawn = item.optInt("drawn"),
                        lost = item.optInt("lost"),
                        goalsFor = item.optInt("goals_for"),
                        goalsAgainst = item.optInt("goals_against"),
                        goalDifference = item.optInt("goal_difference"),
                        points = item.optInt("points")
                    ))
                }
            }.sortedBy { it.position }

            val fixturesArray = root.optJSONArray("fixtures")
            val fixtures = buildList {
                if (fixturesArray != null) for (i in 0 until fixturesArray.length()) {
                    val item = fixturesArray.optJSONObject(i) ?: continue
                    add(SuperLigFixture(
                        week = item.optInt("week"),
                        homeTeam = item.optString("home_team"),
                        awayTeam = item.optString("away_team"),
                        homeScore = if (item.isNull("home_score")) null else item.optInt("home_score"),
                        awayScore = if (item.isNull("away_score")) null else item.optInt("away_score"),
                        status = item.optString("status"),
                        matchId = item.optString("match_id")
                    ))
                }
            }.sortedWith(compareBy<SuperLigFixture> { it.week }.thenBy { it.homeTeam })

            val scorersArray = root.optJSONArray("top_scorers")
            val scorers = buildList {
                if (scorersArray != null) for (i in 0 until scorersArray.length()) {
                    val item = scorersArray.optJSONObject(i) ?: continue
                    add(SuperLigScorer(
                        name = item.optString("name"),
                        team = item.optString("team"),
                        goals = item.optInt("goals")
                    ))
                }
            }.sortedByDescending { it.goals }

            val clubsArray = root.optJSONArray("clubs")
            val clubs = buildList {
                if (clubsArray != null) for (i in 0 until clubsArray.length()) {
                    val item = clubsArray.optJSONObject(i) ?: continue
                    add(SuperLigClub(item.optInt("id"), item.optString("name")))
                }
            }.sortedBy { it.name }

            SuperLigData(scrapedAt, ageDays, standings, fixtures, scorers, clubs)
        } finally {
            connection.disconnect()
        }
    }

    private fun parseAgeDays(value: String): Long? {
        return runCatching {
            val formats = listOf("yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd")
            val parsed = formats.firstNotNullOfOrNull { pattern ->
                runCatching {
                    SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }.parse(value)
                }.getOrNull()
            } ?: return null
            TimeUnit.MILLISECONDS.toDays((Date().time - parsed.time).coerceAtLeast(0))
        }.getOrNull()
    }
}
