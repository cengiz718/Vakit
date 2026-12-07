package com.cengiz718.vakittvpro

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SuperLigScreen(
    data: SuperLigData?,
    loading: Boolean,
    error: String,
    backgroundColor: Color,
    cardColor: Color,
    textColor: Color,
    accentColor: Color,
    onRefresh: () -> Unit
) {
    var section by remember { mutableStateOf("Puan Durumu") }
    val context = LocalContext.current
    val sections = listOf("Puan Durumu", "Fikstür", "Gol Krallığı", "Takımlar")

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = cardColor),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.SportsSoccer, contentDescription = null, tint = accentColor, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("SÜPER LİG", color = textColor, fontSize = 20.sp, fontWeight = FontWeight.Black)
                            Text("Türkiye • Puan, fikstür ve istatistik merkezi", color = accentColor, fontSize = 11.sp)
                        }
                        Button(onClick = onRefresh, enabled = !loading) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Yenile")
                            Spacer(Modifier.width(4.dp))
                            Text("Yenile")
                        }
                    }
                    Text(
                        "Veri kaynağı: slaweally/superlig-api • TFF verileri",
                        color = textColor.copy(alpha = 0.72f),
                        fontSize = 10.sp
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                sections.forEach { item ->
                    FilterChip(
                        selected = section == item,
                        onClick = { section = item },
                        label = { Text(item, fontSize = 11.sp) }
                    )
                }
            }
        }

        if (loading) {
            item {
                Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = accentColor)
                    Spacer(Modifier.height(8.dp))
                    Text("Süper Lig verileri alınıyor…", color = textColor)
                }
            }
        } else if (error.isNotBlank()) {
            item { NoticeCard("Veri alınamadı", error, cardColor, textColor, accentColor) }
        } else if (data != null && !data.isFresh) {
            item {
                NoticeCard(
                    "Kaynak güncel değil",
                    "Bu GitHub deposu arşivlenmiş. Son veri tarihi: ${data.scrapedAt.ifBlank { "bilinmiyor" }}. Güncel olmayan puan, gol ve takım bilgileri yanlış yönlendirmemesi için gösterilmiyor.",
                    cardColor, textColor, Color(0xFFFFB74D)
                )
            }
        }

        if (data != null && data.isFresh) {
            when (section) {
                "Puan Durumu" -> {
                    item {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("TAKIM", color = accentColor, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            listOf("O", "G", "B", "M", "AV", "P").forEach {
                                Text(it, color = accentColor, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(27.dp))
                            }
                        }
                    }
                    items(data.standings) { team ->
                        Card(colors = CardDefaults.cardColors(containerColor = cardColor)) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("${team.position}", color = accentColor, fontWeight = FontWeight.Black, modifier = Modifier.width(22.dp))
                                Text(team.team, color = textColor, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                listOf(team.played, team.won, team.drawn, team.lost, team.goalDifference, team.points).forEachIndexed { index, value ->
                                    Text(value.toString(), color = if (index == 5) accentColor else textColor, fontSize = 11.sp, fontWeight = if (index == 5) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.width(27.dp))
                                }
                            }
                        }
                    }
                }
                "Fikstür" -> {
                    if (data.fixtures.isEmpty()) item {
                        NoticeCard("Fikstür bulunamadı", "Kaynak dosyada henüz maç fikstürü bulunmuyor. Boş veri maç varmış gibi gösterilmeyecek.", cardColor, textColor, accentColor)
                    }
                    items(data.fixtures) { match ->
                        Card(colors = CardDefaults.cardColors(containerColor = cardColor)) {
                            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text("${match.week}. Hafta", color = accentColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                Text("${match.homeTeam}  -  ${match.awayTeam}", color = textColor, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                val score = if (match.homeScore != null && match.awayScore != null) "${match.homeScore} - ${match.awayScore}" else "Skor açıklanmadı"
                                Text("$score • ${match.status}", color = textColor.copy(alpha = 0.72f), fontSize = 11.sp)
                            }
                        }
                    }
                }
                "Gol Krallığı" -> {
                    if (data.scorers.isEmpty()) item { NoticeCard("Gol krallığı verisi yok", "Kaynak bu bölüm için kayıt döndürmedi.", cardColor, textColor, accentColor) }
                    items(data.scorers) { scorer ->
                        Card(colors = CardDefaults.cardColors(containerColor = cardColor)) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(scorer.name, color = textColor, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                Text(scorer.team, color = textColor.copy(alpha = 0.65f), fontSize = 10.sp, maxLines = 1, modifier = Modifier.weight(1f))
                                Text("${scorer.goals} gol", color = accentColor, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                }
                else -> {
                    if (data.clubs.isEmpty()) item { NoticeCard("Takım verisi yok", "Kaynak takım bilgisi döndürmedi.", cardColor, textColor, accentColor) }
                    items(data.clubs) { club ->
                        Card(colors = CardDefaults.cardColors(containerColor = cardColor)) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(club.name, color = textColor, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        item {
            Text(
                "Kaynak deposunu görüntüle ↗",
                color = accentColor,
                fontSize = 11.sp,
                modifier = Modifier.padding(vertical = 8.dp).then(Modifier.clickable {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(SuperLigDataSource.REPOSITORY_URL)))
                })
            )
        }
    }
}

@Composable
private fun NoticeCard(title: String, message: String, cardColor: Color, textColor: Color, accentColor: Color) {
    Card(colors = CardDefaults.cardColors(containerColor = cardColor), shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, color = accentColor, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(message, color = textColor, fontSize = 12.sp)
        }
    }
}
