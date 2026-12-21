package com.example.ui.capsule

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.media.LyricLine
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay

/**
 * Interactive in-capsule karaoke lyrics panel showing previously sung lines,
 * the highlighted current line, and upcoming lines so the user can sing along.
 * Tapping any line seeks directly to that timestamp when the active player supports seeking.
 */
@Composable
fun InteractiveLyricsPanel(
  lines: List<LyricLine>,
  currentLineIndex: Int,
  accentColor: Color,
  canSeek: Boolean,
  isAutoHidden: Boolean = false,
  onSeekToMs: (Long) -> Unit,
  onClose: () -> Unit,
  onHaptic: () -> Unit = {},
  modifier: Modifier = Modifier
) {
  val listState = rememberLazyListState()
  val isUserDragging by listState.interactionSource.collectIsDraggedAsState()
  var userScrollCooldown by remember { mutableStateOf(false) }

  LaunchedEffect(isUserDragging) {
    if (isUserDragging) {
      userScrollCooldown = true
    } else if (userScrollCooldown) {
      delay(2200L)
      userScrollCooldown = false
    }
  }

  LaunchedEffect(currentLineIndex, lines.size, userScrollCooldown) {
    if (lines.isEmpty() || userScrollCooldown || currentLineIndex < 0) return@LaunchedEffect
    val targetIndex = (currentLineIndex - 1).coerceIn(0, lines.lastIndex)
    listState.animateScrollToItem(index = targetIndex)
  }

  Column(
    modifier = modifier
      .testTag("lyrics_sheet_panel")
      .fillMaxWidth()
      .height(204.dp)
      .clip(RoundedCornerShape(18.dp))
      .background(Color.White.copy(alpha = 0.055f))
      .border(1.dp, accentColor.copy(alpha = 0.28f), RoundedCornerShape(18.dp))
      .padding(horizontal = 10.dp, vertical = 8.dp)
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        Icon(
          imageVector = Icons.Default.GraphicEq,
          contentDescription = null,
          tint = accentColor,
          modifier = Modifier.size(15.dp)
        )
        Text(
          text = "كلمات الأغنية المتزامنة",
          color = TextPrimary,
          fontSize = 11.5.sp,
          fontWeight = FontWeight.Bold
        )
        if (canSeek && lines.isNotEmpty() && !isAutoHidden) {
          Text(
            text = "• اضغط للانتقال",
            color = TextSecondary.copy(alpha = 0.8f),
            fontSize = 9.5.sp
          )
        }
      }
      Box(
        modifier = Modifier
          .testTag("lyrics_sheet_close_button")
          .clip(RoundedCornerShape(10.dp))
          .background(Color.White.copy(alpha = 0.08f))
          .clickable {
            onHaptic()
            onClose()
          }
          .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
      ) {
        Text(
          text = "التحكم",
          color = TextPrimary,
          fontSize = 10.5.sp,
          fontWeight = FontWeight.SemiBold
        )
      }
    }

    Spacer(modifier = Modifier.height(6.dp))

    when {
      isAutoHidden -> {
        Box(
          modifier = Modifier.fillMaxSize(),
          contentAlignment = Alignment.Center
        ) {
          Text(
            text = "تم إيقاف الكلمات مؤقتاً أثناء القفل أو الوضع الأفقي لتوفير البطارية",
            color = TextSecondary,
            fontSize = 11.5.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 12.dp)
          )
        }
      }
      lines.isEmpty() -> {
        Column(
          modifier = Modifier.fillMaxSize(),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center
        ) {
          Icon(
            imageVector = Icons.Default.MusicNote,
            contentDescription = null,
            tint = accentColor.copy(alpha = 0.65f),
            modifier = Modifier.size(26.dp)
          )
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = "لا توجد كلمات متزامنة متاحة لهذه الأغنية حالياً",
            color = TextSecondary,
            fontSize = 11.5.sp,
            textAlign = TextAlign.Center
          )
        }
      }
      else -> {
        val activeHighlight = lerp(accentColor, Color.White, 0.55f)
        LazyColumn(
          state = listState,
          contentPadding = PaddingValues(vertical = 22.dp),
          verticalArrangement = Arrangement.spacedBy(5.dp),
          modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
              drawContent()
              val fadeHeight = 20.dp.toPx().coerceAtMost(size.height * 0.2f)
              drawRect(
                brush = Brush.verticalGradient(
                  colors = listOf(Color.Transparent, Color.Black),
                  startY = 0f,
                  endY = fadeHeight
                ),
                blendMode = BlendMode.DstIn
              )
              drawRect(
                brush = Brush.verticalGradient(
                  colors = listOf(Color.Black, Color.Transparent),
                  startY = size.height - fadeHeight,
                  endY = size.height
                ),
                blendMode = BlendMode.DstIn
              )
            }
        ) {
          itemsIndexed(
            items = lines,
            key = { index, line -> "${index}_${line.timeMs}" }
          ) { index, line ->
            val isCurrent = index == currentLineIndex
            val isPast = currentLineIndex >= 0 && index < currentLineIndex
            val textColor by animateColorAsState(
              targetValue = when {
                isCurrent -> activeHighlight
                isPast -> Color.White.copy(alpha = 0.36f)
                else -> Color.White.copy(alpha = 0.76f)
              },
              animationSpec = tween(durationMillis = 220),
              label = "lyric_row_color"
            )
            val rowBg by animateColorAsState(
              targetValue = if (isCurrent) accentColor.copy(alpha = 0.18f) else Color.Transparent,
              animationSpec = tween(durationMillis = 220),
              label = "lyric_row_bg"
            )
            val rowBorderColor by animateColorAsState(
              targetValue = if (isCurrent) accentColor.copy(alpha = 0.45f) else Color.Transparent,
              animationSpec = tween(durationMillis = 220),
              label = "lyric_row_border"
            )

            Row(
              modifier = Modifier
                .testTag("lyric_line_item_$index")
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(rowBg)
                .border(0.8.dp, rowBorderColor, RoundedCornerShape(10.dp))
                .clickable(enabled = canSeek) {
                  onHaptic()
                  onSeekToMs(line.timeMs)
                }
                .padding(horizontal = 10.dp, vertical = if (isCurrent) 6.dp else 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Text(
                text = line.text,
                color = textColor,
                fontSize = if (isCurrent) 13.sp else if (isPast) 11.sp else 11.8.sp,
                fontWeight = if (isCurrent) FontWeight.ExtraBold else if (isPast) FontWeight.Normal else FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
              )
              if (isCurrent) {
                Text(
                  text = formatLyricTimestamp(line.timeMs),
                  color = activeHighlight.copy(alpha = 0.85f),
                  fontSize = 9.5.sp,
                  fontWeight = FontWeight.Bold,
                  modifier = Modifier.padding(start = 8.dp)
                )
              }
            }
          }
        }
      }
    }
  }
}

private fun formatLyricTimestamp(timeMs: Long): String {
  val totalSec = (timeMs / 1000L).coerceAtLeast(0L)
  val min = totalSec / 60L
  val sec = totalSec % 60L
  return "%02d:%02d".format(min, sec)
}
