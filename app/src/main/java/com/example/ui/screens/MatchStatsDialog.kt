package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.island.FootballH2HMatch
import com.example.island.FootballMatchDetails
import com.example.island.FootballMatchItem
import com.example.island.FootballRecentFormMatch
import com.example.island.FootballRepository
import com.example.island.FootballStatComparison
import com.example.ui.capsule.TeamCrestBadge
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DarkSurfaceBorder
import com.example.ui.theme.DarkSurfaceCard
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

private val StatsHomeColor = Color(0xFF22C55E)
private val StatsAwayColor = Color(0xFF38BDF8)
private val StatsDrawColor = Color(0xFFF59E0B)
private val StatsLossColor = Color(0xFFEF4444)

@Composable
fun MatchStatsDialog(
  match: FootballMatchItem,
  fallbackLeagueCode: String,
  onDismiss: () -> Unit
) {
  var isLoading by remember(match.id) { mutableStateOf(true) }
  var errorMsg by remember(match.id) { mutableStateOf<String?>(null) }
  var details by remember(match.id) { mutableStateOf<FootballMatchDetails?>(null) }
  var reloadKey by remember(match.id) { mutableIntStateOf(0) }
  var selectedTab by remember(match.id) { mutableIntStateOf(0) } // 0: stats, 1: H2H, 2: form

  LaunchedEffect(match.id, reloadKey) {
    isLoading = true
    errorMsg = null
    val res = FootballRepository.fetchMatchDetails(match, fallbackLeagueCode)
    res.onSuccess {
      details = it
      // Default to H2H tab if stats are empty but H2H exists
      if (it.stats.isEmpty() && it.h2hMatches.isNotEmpty() && reloadKey == 0) {
        selectedTab = 1
      }
    }.onFailure {
      errorMsg = it.message ?: "تعذر جلب تفاصيل المباراة"
    }
    isLoading = false
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 24.dp)
          .heightIn(max = 660.dp)
          .clip(RoundedCornerShape(22.dp))
          .background(DarkSurfaceCard)
          .border(1.dp, DarkSurfaceBorder, RoundedCornerShape(22.dp))
          .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        // Header Bar
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "إحصائيات والمواجهات",
              color = TextPrimary,
              fontSize = 15.sp,
              fontWeight = FontWeight.ExtraBold
            )
            val sub = listOfNotNull(
              match.leagueNameAr.takeIf { it.isNotBlank() },
              details?.venueName?.takeIf { it.isNotBlank() }
            ).joinToString(" • ")
            if (sub.isNotBlank()) {
              Text(
                text = sub,
                color = TextSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
          }
          Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { reloadKey++ }, modifier = Modifier.size(32.dp)) {
              Icon(
                imageVector = Icons.Default.Refresh,
                contentDescription = "تحديث",
                tint = TextSecondary,
                modifier = Modifier.size(18.dp)
              )
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
              Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "إغلاق",
                tint = TextSecondary,
                modifier = Modifier.size(19.dp)
              )
            }
          }
        }

        // Match Scoreboard Banner
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(DarkSurface)
            .border(1.dp, DarkSurfaceBorder, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 12.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          // Home Team
          Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            TeamCrestBadge(
              logoUrl = match.homeLogoUrl,
              teamName = match.homeTeam,
              abbrev = match.homeAbbrev,
              accentColor = StatsHomeColor,
              size = 40.dp
            )
            Text(
              text = match.homeTeam,
              color = TextPrimary,
              fontSize = 11.5.sp,
              fontWeight = FontWeight.Bold,
              textAlign = TextAlign.Center,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis
            )
          }

          // Center Score / Status
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 8.dp)
          ) {
            val showScore = match.isLive || match.isFinished
            Text(
              text = if (showScore) "${match.homeScore}  -  ${match.awayScore}" else "VS",
              color = TextPrimary,
              fontSize = if (showScore) 22.sp else 17.sp,
              fontWeight = FontWeight.Black
            )
            val statusColor = when {
              match.isLive && !match.isFinished -> StatsLossColor
              match.isFinished -> TextSecondary
              else -> StatsDrawColor
            }
            Box(
              modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(statusColor.copy(alpha = 0.16f))
                .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
              Text(
                text = match.formattedLiveTime().ifBlank { "اليوم" },
                color = statusColor,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold
              )
            }
          }

          // Away Team
          Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            TeamCrestBadge(
              logoUrl = match.awayLogoUrl,
              teamName = match.awayTeam,
              abbrev = match.awayAbbrev,
              accentColor = StatsAwayColor,
              size = 40.dp
            )
            Text(
              text = match.awayTeam,
              color = TextPrimary,
              fontSize = 11.5.sp,
              fontWeight = FontWeight.Bold,
              textAlign = TextAlign.Center,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis
            )
          }
        }

        // Tabs
        val tabs = listOf(
          "الإحصائيات",
          "المواجهات (${details?.h2hMatches?.size ?: 0})",
          "آخر 5 مباريات"
        )
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(DarkSurface)
            .padding(4.dp),
          horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          tabs.forEachIndexed { idx, label ->
            val selected = selectedTab == idx
            Box(
              modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(9.dp))
                .background(if (selected) StatsHomeColor.copy(alpha = 0.22f) else Color.Transparent)
                .clickable { selectedTab = idx }
                .padding(vertical = 8.dp),
              contentAlignment = Alignment.Center
            ) {
              Text(
                text = label,
                color = if (selected) StatsHomeColor else TextSecondary,
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
          }
        }

        // Body Content
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .weight(1f, fill = false)
            .verticalScroll(rememberScrollState())
        ) {
          when {
            isLoading -> {
              Column(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(vertical = 36.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
              ) {
                CircularProgressIndicator(
                  color = StatsHomeColor,
                  strokeWidth = 2.5.dp,
                  modifier = Modifier.size(30.dp)
                )
                Text(
                  text = "جاري جلب الإحصائيات والمواجهات السابقة...",
                  color = TextSecondary,
                  fontSize = 11.5.sp
                )
              }
            }
            errorMsg != null -> {
              Column(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
              ) {
                Text(
                  text = errorMsg ?: "حدث خطأ",
                  color = StatsLossColor,
                  fontSize = 12.sp,
                  textAlign = TextAlign.Center
                )
                Box(
                  modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(StatsHomeColor.copy(alpha = 0.16f))
                    .border(1.dp, StatsHomeColor.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                    .clickable { reloadKey++ }
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                  Text("إعادة المحاولة", color = StatsHomeColor, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
              }
            }
            details != null -> {
              val d = details!!
              when (selectedTab) {
                0 -> StatsTabContent(d.stats)
                1 -> H2HTabContent(
                  homeTeam = match.homeTeam,
                  awayTeam = match.awayTeam,
                  homeWins = d.homeWins,
                  draws = d.draws,
                  awayWins = d.awayWins,
                  matches = d.h2hMatches
                )
                else -> RecentFormTabContent(
                  homeTeam = match.homeTeam,
                  awayTeam = match.awayTeam,
                  homeForm = d.homeForm,
                  awayForm = d.awayForm
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun StatsTabContent(stats: List<FootballStatComparison>) {
  if (stats.isEmpty()) {
    EmptyStateText("لا توجد إحصائيات متاحة لهذه المباراة حالياً.")
    return
  }
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    stats.forEach { stat ->
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(12.dp))
          .background(DarkSurface)
          .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text(
            text = stat.homeValue,
            color = StatsHomeColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold
          )
          Text(
            text = stat.labelAr,
            color = TextPrimary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
          )
          Text(
            text = stat.awayValue,
            color = StatsAwayColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold
          )
        }
        // Dual comparison bar
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(DarkSurfaceBorder)
        ) {
          val homeWeight = stat.homeRatio.coerceIn(0.02f, 0.98f)
          val awayWeight = (1f - homeWeight).coerceIn(0.02f, 0.98f)
          Box(
            modifier = Modifier
              .weight(homeWeight)
              .height(6.dp)
              .background(StatsHomeColor)
          )
          Spacer(modifier = Modifier.width(2.dp))
          Box(
            modifier = Modifier
              .weight(awayWeight)
              .height(6.dp)
              .background(StatsAwayColor)
          )
        }
      }
    }
  }
}

@Composable
private fun H2HTabContent(
  homeTeam: String,
  awayTeam: String,
  homeWins: Int,
  draws: Int,
  awayWins: Int,
  matches: List<FootballH2HMatch>
) {
  if (matches.isEmpty()) {
    EmptyStateText("لا توجد مواجهات سابقة مسجلة بين الفريقين.")
    return
  }
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    // Summary bar
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(14.dp))
        .background(DarkSurface)
        .border(1.dp, DarkSurfaceBorder, RoundedCornerShape(14.dp))
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Text(
        text = "ملخص آخر ${matches.size} مواجهات مباشرة",
        color = TextSecondary,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly
      ) {
        H2HSummaryStat("فوز $homeTeam", homeWins, StatsHomeColor, Modifier.weight(1f))
        H2HSummaryStat("تعادل", draws, StatsDrawColor, Modifier.weight(0.7f))
        H2HSummaryStat("فوز $awayTeam", awayWins, StatsAwayColor, Modifier.weight(1f))
      }
      val total = (homeWins + draws + awayWins).coerceAtLeast(1).toFloat()
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .height(7.dp)
          .clip(RoundedCornerShape(4.dp))
          .background(DarkSurfaceBorder)
      ) {
        if (homeWins > 0) Box(Modifier.weight(homeWins / total).height(7.dp).background(StatsHomeColor))
        if (draws > 0) Box(Modifier.weight(draws / total).height(7.dp).background(StatsDrawColor))
        if (awayWins > 0) Box(Modifier.weight(awayWins / total).height(7.dp).background(StatsAwayColor))
      }
    }

    // Past Matches List
    matches.forEach { m ->
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(12.dp))
          .background(DarkSurface)
          .border(1.dp, DarkSurfaceBorder, RoundedCornerShape(12.dp))
          .padding(horizontal = 10.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
          Text(
            text = "${m.homeTeam}  ×  ${m.awayTeam}",
            color = TextPrimary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          val meta = listOfNotNull(
            m.dateLabel.takeIf { it.isNotBlank() },
            m.competition.takeIf { it.isNotBlank() }
          ).joinToString(" • ")
          if (meta.isNotBlank()) {
            Text(
              text = meta,
              color = TextSecondary,
              fontSize = 10.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Box(
          modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(
              when {
                m.homeWon -> StatsHomeColor.copy(alpha = 0.16f)
                m.awayWon -> StatsAwayColor.copy(alpha = 0.16f)
                else -> StatsDrawColor.copy(alpha = 0.16f)
              }
            )
            .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
          Text(
            text = "${m.homeScore} - ${m.awayScore}",
            color = when {
              m.homeWon -> StatsHomeColor
              m.awayWon -> StatsAwayColor
              else -> StatsDrawColor
            },
            fontSize = 12.sp,
            fontWeight = FontWeight.Black
          )
        }
      }
    }
  }
}

@Composable
private fun H2HSummaryStat(label: String, count: Int, color: Color, modifier: Modifier = Modifier) {
  Column(
    modifier = modifier,
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(2.dp)
  ) {
    Text(text = "$count", color = color, fontSize = 18.sp, fontWeight = FontWeight.Black)
    Text(
      text = label,
      color = TextSecondary,
      fontSize = 10.sp,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      textAlign = TextAlign.Center
    )
  }
}

@Composable
private fun RecentFormTabContent(
  homeTeam: String,
  awayTeam: String,
  homeForm: List<FootballRecentFormMatch>,
  awayForm: List<FootballRecentFormMatch>
) {
  if (homeForm.isEmpty() && awayForm.isEmpty()) {
    EmptyStateText("لا توجد بيانات لآخر 5 مباريات لكل فريق حالياً.")
    return
  }
  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    if (homeForm.isNotEmpty()) {
      TeamFormCard(teamName = homeTeam, accent = StatsHomeColor, games = homeForm)
    }
    if (awayForm.isNotEmpty()) {
      TeamFormCard(teamName = awayTeam, accent = StatsAwayColor, games = awayForm)
    }
  }
}

@Composable
private fun TeamFormCard(
  teamName: String,
  accent: Color,
  games: List<FootballRecentFormMatch>
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .background(DarkSurface)
      .border(1.dp, DarkSurfaceBorder, RoundedCornerShape(14.dp))
      .padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically
    ) {
      Text(
        text = teamName,
        color = accent,
        fontSize = 12.5.sp,
        fontWeight = FontWeight.ExtraBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f)
      )
      Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        games.forEach { g ->
          val (bg, letter) = when (g.result) {
            "W" -> StatsHomeColor to "ف"
            "L" -> StatsLossColor to "خ"
            else -> StatsDrawColor to "ت"
          }
          Box(
            modifier = Modifier
              .size(20.dp)
              .clip(CircleShape)
              .background(bg.copy(alpha = 0.22f))
              .border(1.dp, bg.copy(alpha = 0.6f), CircleShape),
            contentAlignment = Alignment.Center
          ) {
            Text(text = letter, color = bg, fontSize = 10.sp, fontWeight = FontWeight.Black)
          }
        }
      }
    }

    games.forEach { g ->
      val resColor = when (g.result) {
        "W" -> StatsHomeColor
        "L" -> StatsLossColor
        else -> StatsDrawColor
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "${if (g.isHome) "أرضه" else "خارج"} • ضد ${g.opponent}",
            color = TextPrimary,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          if (g.dateLabel.isNotBlank()) {
            Text(text = g.dateLabel, color = TextSecondary, fontSize = 9.5.sp)
          }
        }
        Text(
          text = g.score,
          color = resColor,
          fontSize = 11.5.sp,
          fontWeight = FontWeight.ExtraBold
        )
      }
    }
  }
}

@Composable
private fun EmptyStateText(message: String) {
  Box(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 28.dp),
    contentAlignment = Alignment.Center
  ) {
    Text(
      text = message,
      color = TextSecondary,
      fontSize = 12.sp,
      textAlign = TextAlign.Center
    )
  }
}
