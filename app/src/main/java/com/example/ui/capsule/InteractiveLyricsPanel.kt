package com.example.ui.capsule

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.media.LyricLine
import com.example.media.LyricsUiState
import com.example.media.MediaSessionHolder
import com.example.media.SyncedLyricsManager
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private val SmoothLyricsEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

private enum class LyricsPanelState {
  AUTO_HIDDEN,
  LOADING,
  EMPTY,
  CONTENT
}

/**
 * Interactive in-capsule karaoke lyrics panel showing previously sung lines,
 * the highlighted current line, and upcoming lines so the user can sing along.
 *
 * Collects [SyncedLyricsManager] flows internally when parameters are null so
 * lyric line ticks do NOT trigger recomposition of the parent capsule root.
 */
@Composable
fun InteractiveLyricsPanel(
  accentColor: Color,
  canSeek: Boolean,
  lines: List<LyricLine>? = null,
  currentLineIndex: Int? = null,
  isAutoHidden: Boolean? = null,
  isSynced: Boolean? = null,
  isLoading: Boolean? = null,
  extraAutoHidden: Boolean = false,
  onRetry: () -> Unit = { SyncedLyricsManager.retryFetch() },
  onSeekToMs: (Long) -> Unit,
  onClose: () -> Unit,
  onHaptic: () -> Unit = {},
  modifier: Modifier = Modifier
) {
  val liveLines by SyncedLyricsManager.lyricsLines.collectAsState()
  val liveIndex by SyncedLyricsManager.currentLineIndex.collectAsState()
  val liveAutoHidden by SyncedLyricsManager.isAutoHidden.collectAsState()
  val liveSynced by SyncedLyricsManager.isSynced.collectAsState()
  val liveLoading by SyncedLyricsManager.isLoading.collectAsState()
  val uiState by SyncedLyricsManager.uiState.collectAsState()
  val nextLineAnimMs by SyncedLyricsManager.nextLineAnimDurationMs.collectAsState()
  val liveTrack by MediaSessionHolder.currentTrack.collectAsState()

  val effectiveLines = lines ?: liveLines
  val effectiveIndex = currentLineIndex ?: liveIndex
  val effectiveAutoHidden = (isAutoHidden ?: liveAutoHidden) || extraAutoHidden
  val effectiveSynced = isSynced ?: liveSynced
  val effectiveLoading = isLoading ?: liveLoading

  // When lyrics are plain (no LRC timestamps), drive smooth estimated animation from track playback progress
  val shouldEstimatePlain = !effectiveSynced &&
    effectiveLines.isNotEmpty() &&
    !effectiveAutoHidden &&
    (liveTrack?.durationMs ?: 0L) > 0L

  var estimatedPlainIndex by remember(effectiveLines, shouldEstimatePlain) {
    val initial = if (shouldEstimatePlain && liveTrack != null) {
      SyncedLyricsManager.estimatePlainLineIndex(
        lines = effectiveLines,
        positionMs = liveTrack!!.getEstimatedPositionMs(),
        durationMs = liveTrack!!.durationMs
      )
    } else -1
    mutableIntStateOf(initial)
  }

  LaunchedEffect(shouldEstimatePlain, effectiveLines, liveTrack) {
    if (!shouldEstimatePlain) {
      estimatedPlainIndex = -1
      return@LaunchedEffect
    }
    val track = liveTrack ?: return@LaunchedEffect
    estimatedPlainIndex = SyncedLyricsManager.estimatePlainLineIndex(
      lines = effectiveLines,
      positionMs = track.getEstimatedPositionMs(),
      durationMs = track.durationMs
    )
    if (!track.isPlaying) return@LaunchedEffect
    while (isActive) {
      delay(250L)
      val latest = MediaSessionHolder.currentTrack.value ?: break
      estimatedPlainIndex = SyncedLyricsManager.estimatePlainLineIndex(
        lines = effectiveLines,
        positionMs = latest.getEstimatedPositionMs(),
        durationMs = latest.durationMs
      )
      if (!latest.isPlaying) break
    }
  }

  val isEstimatedActive = shouldEstimatePlain && estimatedPlainIndex >= 0
  val hasAnimatedTiming = effectiveSynced || isEstimatedActive
  val displayIndex = if (effectiveSynced) effectiveIndex else estimatedPlainIndex
  val animDurationMs = if (effectiveSynced) {
    nextLineAnimMs.coerceIn(140, 320)
  } else {
    SyncedLyricsManager.computeEstimatedPlainAnimDurationMs(
      lines = effectiveLines,
      activeIndex = estimatedPlainIndex,
      durationMs = liveTrack?.durationMs ?: 0L
    )
  }

  val listState = rememberLazyListState()
  val coroutineScope = rememberCoroutineScope()
  val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
  val isUserDragging by listState.interactionSource.collectIsDraggedAsState()
  var userScrollCooldown by remember { mutableStateOf(false) }

  val isActiveLineOutOfView by remember(displayIndex, hasAnimatedTiming, effectiveLines.size) {
    derivedStateOf {
      if (!hasAnimatedTiming || displayIndex < 0 || effectiveLines.isEmpty()) return@derivedStateOf false
      val visible = listState.layoutInfo.visibleItemsInfo
      if (visible.isEmpty()) return@derivedStateOf false
      visible.none { it.index == displayIndex }
    }
  }

  LaunchedEffect(isUserDragging) {
    if (isUserDragging) {
      userScrollCooldown = true
    } else if (userScrollCooldown) {
      delay(3500L)
      userScrollCooldown = false
    }
  }

  LaunchedEffect(displayIndex, effectiveLines.size, hasAnimatedTiming, userScrollCooldown) {
    if (!hasAnimatedTiming || effectiveLines.isEmpty() || userScrollCooldown || displayIndex < 0) return@LaunchedEffect
    val viewportH = listState.layoutInfo.viewportSize.height
    val centerOffset = if (viewportH > 0) -(viewportH * 0.28f).toInt() else 0
    listState.animateScrollToItem(
      index = displayIndex.coerceIn(0, effectiveLines.lastIndex),
      scrollOffset = centerOffset
    )
  }

  val panelState = when {
    effectiveAutoHidden -> LyricsPanelState.AUTO_HIDDEN
    effectiveLoading && effectiveLines.isEmpty() -> LyricsPanelState.LOADING
    effectiveLines.isEmpty() -> LyricsPanelState.EMPTY
    else -> LyricsPanelState.CONTENT
  }

  val statusBadgeText = when (val state = uiState) {
    is LyricsUiState.OfflineCached -> when {
      state.isSynced -> "محفوظة • متزامنة"
      isEstimatedActive -> "محفوظة • تقديرية"
      else -> "محفوظة محلياً"
    }
    is LyricsUiState.SyncedFound -> "متزامنة"
    is LyricsUiState.PlainOnly -> if (isEstimatedActive) "مزامنة تقديرية" else "غير متزامنة"
    is LyricsUiState.NotFound -> "غير متاحة"
    is LyricsUiState.Loading -> "جاري الجلب"
    LyricsUiState.Idle -> when {
      effectiveSynced -> "متزامنة"
      isEstimatedActive -> "مزامنة تقديرية"
      else -> null
    }
  }

  Column(
    modifier = modifier
      .testTag("lyrics_sheet_panel")
      .fillMaxWidth()
      .height(222.dp)
      .clip(RoundedCornerShape(18.dp))
      .background(Color.White.copy(alpha = 0.055f))
      .border(1.dp, accentColor.copy(alpha = 0.28f), RoundedCornerShape(18.dp))
      .padding(horizontal = 10.dp, vertical = 6.dp)
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier.weight(1f)
      ) {
        Icon(
          imageVector = Icons.Default.GraphicEq,
          contentDescription = null,
          tint = accentColor,
          modifier = Modifier.size(14.dp)
        )
        Text(
          text = if (panelState == LyricsPanelState.CONTENT && !effectiveSynced) {
            "كلمات الأغنية"
          } else {
            "الكلمات المتزامنة"
          },
          color = TextPrimary,
          fontSize = 10.8.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        if (statusBadgeText != null && !effectiveAutoHidden) {
          Box(
            modifier = Modifier
              .clip(RoundedCornerShape(6.dp))
              .background(accentColor.copy(alpha = 0.16f))
              .padding(horizontal = 5.dp, vertical = 1.dp)
          ) {
            Text(
              text = statusBadgeText,
              color = lerp(accentColor, Color.White, 0.52f),
              fontSize = 8.2.sp,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1
            )
          }
        }
      }

      Box(
        modifier = Modifier
          .testTag("lyrics_sheet_close_button")
          .minimumInteractiveComponentSize()
          .clip(RoundedCornerShape(9.dp))
          .background(Color.White.copy(alpha = 0.09f))
          .clickable {
            onHaptic()
            onClose()
          }
          .padding(horizontal = 9.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
      ) {
        Text(
          text = "التحكم",
          color = TextPrimary,
          fontSize = 9.8.sp,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1
        )
      }
    }

    Spacer(modifier = Modifier.height(4.dp))

    AnimatedContent(
      targetState = panelState,
      transitionSpec = {
        fadeIn(tween(animDurationMs.coerceAtMost(240), easing = FastOutSlowInEasing)) togetherWith
          fadeOut(tween(140, easing = FastOutSlowInEasing))
      },
      modifier = Modifier.fillMaxSize(),
      label = "lyrics_panel_state_transition"
    ) { state ->
      when (state) {
        LyricsPanelState.AUTO_HIDDEN -> {
          Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
          ) {
            Text(
              text = "تم إيقاف الكلمات مؤقتاً أثناء القفل أو الوضع الأفقي لتوفير البطارية",
              color = TextSecondary,
              fontSize = 11.2.sp,
              textAlign = TextAlign.Center,
              modifier = Modifier.padding(horizontal = 12.dp)
            )
          }
        }
        LyricsPanelState.LOADING -> {
          Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
          ) {
            CircularProgressIndicator(
              color = accentColor,
              strokeWidth = 2.2.dp,
              modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
              text = "جاري البحث عن الكلمات...",
              color = TextSecondary,
              fontSize = 11.2.sp,
              textAlign = TextAlign.Center
            )
          }
        }
        LyricsPanelState.EMPTY -> {
          val emptyMessage = (uiState as? LyricsUiState.NotFound)?.reason?.takeIf { it.isNotBlank() }
            ?: "لا توجد كلمات متاحة لهذه الأغنية حالياً"
          Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
          ) {
            Icon(
              imageVector = Icons.Default.MusicNote,
              contentDescription = null,
              tint = accentColor.copy(alpha = 0.65f),
              modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = emptyMessage,
              color = TextSecondary,
              fontSize = 11.2.sp,
              textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
              modifier = Modifier
                .testTag("lyrics_retry_button")
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(10.dp))
                .background(accentColor.copy(alpha = 0.16f))
                .border(0.8.dp, accentColor.copy(alpha = 0.42f), RoundedCornerShape(10.dp))
                .clickable {
                  onHaptic()
                  onRetry()
                }
                .padding(horizontal = 12.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
              Icon(
                imageVector = Icons.Default.Refresh,
                contentDescription = "إعادة البحث عن الكلمات",
                tint = accentColor,
                modifier = Modifier.size(13.dp)
              )
              Text(
                text = "إعادة البحث",
                color = TextPrimary,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold
              )
            }
          }
        }
        LyricsPanelState.CONTENT -> {
          val activeHighlight = lerp(accentColor, Color.White, 0.58f)
          val rowScaleOrigin = TransformOrigin(if (isRtl) 1f else 0f, 0.5f)
          Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
              state = listState,
              contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp),
              verticalArrangement = Arrangement.spacedBy(3.dp),
              modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                  drawContent()
                  val fadeHeight = 16.dp.toPx().coerceAtMost(size.height * 0.16f)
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
                items = effectiveLines,
                key = { index, line -> "${index}_${line.timeMs}" }
              ) { index, line ->
                val isCurrent = hasAnimatedTiming && index == displayIndex
                val isPast = hasAnimatedTiming && displayIndex >= 0 && index < displayIndex
                val rowScale by animateFloatAsState(
                  targetValue = when {
                    !hasAnimatedTiming -> 1f
                    isCurrent -> 1.045f
                    isPast -> 0.96f
                    else -> 0.985f
                  },
                  animationSpec = tween(durationMillis = animDurationMs, easing = SmoothLyricsEasing),
                  label = "lyric_row_scale"
                )
                val rowAlpha by animateFloatAsState(
                  targetValue = when {
                    !hasAnimatedTiming -> 0.90f
                    isCurrent -> 1f
                    isPast -> 0.36f
                    else -> 0.78f
                  },
                  animationSpec = tween(durationMillis = animDurationMs, easing = SmoothLyricsEasing),
                  label = "lyric_row_alpha"
                )
                val barScale by animateFloatAsState(
                  targetValue = if (isCurrent) 1f else 0f,
                  animationSpec = spring(dampingRatio = 0.76f, stiffness = Spring.StiffnessMedium),
                  label = "lyric_active_bar"
                )
                val textColor by animateColorAsState(
                  targetValue = if (isCurrent) activeHighlight else Color.White,
                  animationSpec = tween(durationMillis = animDurationMs, easing = SmoothLyricsEasing),
                  label = "lyric_row_color"
                )
                val rowBg by animateColorAsState(
                  targetValue = if (isCurrent) accentColor.copy(alpha = 0.24f) else Color.Transparent,
                  animationSpec = tween(durationMillis = animDurationMs, easing = SmoothLyricsEasing),
                  label = "lyric_row_bg"
                )
                val rowBorderColor by animateColorAsState(
                  targetValue = if (isCurrent) accentColor.copy(alpha = 0.56f) else Color.Transparent,
                  animationSpec = tween(durationMillis = animDurationMs, easing = SmoothLyricsEasing),
                  label = "lyric_row_border"
                )

                val rowCanSeek = effectiveSynced && canSeek && line.timeMs >= 0L
                Row(
                  modifier = Modifier
                    .testTag("lyric_line_item_$index")
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(rowBg)
                    .border(0.8.dp, rowBorderColor, RoundedCornerShape(10.dp))
                    .clickable(enabled = rowCanSeek) {
                      onHaptic()
                      userScrollCooldown = false
                      onSeekToMs(line.timeMs)
                    }
                    .padding(horizontal = 9.dp, vertical = 4.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween
                ) {
                  Box(
                    modifier = Modifier
                      .padding(end = 6.dp)
                      .width(3.dp)
                      .height(15.dp)
                      .graphicsLayer {
                        scaleY = barScale
                        alpha = barScale
                      }
                      .clip(RoundedCornerShape(2.dp))
                      .background(activeHighlight)
                  )
                  Text(
                    text = line.text,
                    color = textColor,
                    fontSize = 12.2.sp,
                    lineHeight = 16.sp,
                    fontWeight = if (isCurrent) FontWeight.ExtraBold else if (isPast) FontWeight.Normal else FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                      .weight(1f)
                      .graphicsLayer {
                        scaleX = rowScale
                        scaleY = rowScale
                        alpha = rowAlpha
                        transformOrigin = rowScaleOrigin
                      }
                  )
                  if (effectiveSynced && isCurrent && line.timeMs >= 0L) {
                    Text(
                      text = formatLyricTimestamp(line.timeMs),
                      color = activeHighlight.copy(alpha = 0.90f),
                      fontSize = 9.2.sp,
                      fontWeight = FontWeight.Bold,
                      modifier = Modifier.padding(start = 8.dp)
                    )
                  }
                }
              }
            }

            androidx.compose.animation.AnimatedVisibility(
              visible = hasAnimatedTiming && (userScrollCooldown || isActiveLineOutOfView) && displayIndex >= 0,
              enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.9f),
              exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.9f),
              modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 2.dp)
            ) {
              Row(
                modifier = Modifier
                  .testTag("lyrics_jump_current_button")
                  .minimumInteractiveComponentSize()
                  .clip(RoundedCornerShape(12.dp))
                  .background(Color(0xE6141418))
                  .border(0.8.dp, accentColor.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                  .clickable {
                    onHaptic()
                    userScrollCooldown = false
                    coroutineScope.launch {
                      val viewportH = listState.layoutInfo.viewportSize.height
                      val centerOffset = if (viewportH > 0) -(viewportH * 0.28f).toInt() else 0
                      listState.animateScrollToItem(
                        index = displayIndex.coerceIn(0, effectiveLines.lastIndex),
                        scrollOffset = centerOffset
                      )
                    }
                  }
                  .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
              ) {
                Icon(
                  imageVector = Icons.Default.KeyboardArrowDown,
                  contentDescription = null,
                  tint = accentColor,
                  modifier = Modifier.size(13.dp)
                )
                Text(
                  text = "السطر الحالي",
                  color = TextPrimary,
                  fontSize = 10.sp,
                  fontWeight = FontWeight.SemiBold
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
