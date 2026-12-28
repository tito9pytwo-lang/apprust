package com.example.ui.capsule

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AirplanemodeActive
import androidx.compose.material.icons.filled.AirplanemodeInactive
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeliveryDining
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Mosque
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material.icons.filled.WifiTetheringOff
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.zIndex
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.CapsuleSettings
import com.example.island.BatteryState
import com.example.island.BluetoothState
import com.example.island.CallPhase
import com.example.island.CallState
import com.example.island.CompassState
import com.example.island.DeliveryState
import com.example.island.DownloadState
import com.example.island.FlashlightState
import com.example.island.FocusState
import com.example.island.FootballEventType
import com.example.island.FootballMatchPhase
import com.example.island.FootballState
import com.example.island.IslandActiveCard
import com.example.island.IslandStateManager
import com.example.island.NavigationState
import com.example.island.NetworkEventType
import com.example.island.NetworkState
import com.example.island.NextAlarmState
import com.example.island.NotificationEvent
import com.example.island.PrayerTimesState
import com.example.island.PrivacyState
import com.example.island.RingerState
import com.example.island.SleepTimerState
import com.example.island.SoundMode
import com.example.island.StepsState
import com.example.island.TimerState
import com.example.island.VolumeState
import com.example.island.WeatherState
import com.example.media.AlbumColorExtractor
import com.example.media.LyricLine
import com.example.media.MediaSessionHolder
import com.example.media.MediaTrackInfo
import com.example.media.SyncedLyricsManager
import java.util.Locale
import java.util.UUID
import com.example.ui.theme.ObsidianError
import com.example.ui.theme.ObsidianPrimary
import com.example.ui.theme.ObsidianSecondary
import com.example.ui.theme.ObsidianSuccess
import com.example.ui.theme.ObsidianTertiary
import com.example.ui.theme.ObsidianWarning
import com.example.ui.theme.RealmeGreen
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

enum class CapsuleMode {
  MINI,
  EXPANDED
}

/**
 * Reusable Marquee Text with soft edge fade ("يتحرك و يختفي")
 * Scrolls horizontally if text is longer than container, and fades at both ends.
 */
@Composable
fun MarqueeFadingText(
  text: String,
  modifier: Modifier = Modifier,
  color: Color = Color.White,
  fontSize: TextUnit = 12.sp,
  fontWeight: FontWeight = FontWeight.Bold,
  maxLines: Int = 1,
  edgeFadeWidth: Dp = 8.dp,
  textAlign: TextAlign? = null
) {
  val edgePx = with(LocalDensity.current) { edgeFadeWidth.toPx() }
  Text(
    text = text,
    color = color,
    fontSize = fontSize,
    fontWeight = fontWeight,
    maxLines = maxLines,
    textAlign = textAlign,
    modifier = modifier
      .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
      .drawWithContent {
        drawContent()
        if (size.width > edgePx * 2) {
          // Left soft fade
          drawRect(
            brush = Brush.horizontalGradient(
              colors = listOf(Color.Transparent, Color.Black),
              startX = 0f,
              endX = edgePx
            ),
            blendMode = BlendMode.DstIn
          )
          // Right soft fade
          drawRect(
            brush = Brush.horizontalGradient(
              colors = listOf(Color.Black, Color.Transparent),
              startX = size.width - edgePx,
              endX = size.width
            ),
            blendMode = BlendMode.DstIn
          )
        }
      }
      .basicMarquee(
        iterations = Int.MAX_VALUE,
        repeatDelayMillis = 1400,
        initialDelayMillis = 900,
        velocity = 32.dp
      )
  )
}

/**
 * Displays either the active synced lyric line or fallback metadata with a smooth
 * fade + vertical slide transition matching the capsule's glassmorphic aesthetic.
 */
@Composable
private fun AnimatedLyricLineText(
  text: String,
  isLyricActive: Boolean,
  normalColor: Color,
  lyricColor: Color,
  fontSize: TextUnit,
  normalFontWeight: FontWeight,
  animDurationMs: Int = 260,
  modifier: Modifier = Modifier
) {
  val safeDuration = animDurationMs.coerceIn(140, 320)
  val exitDuration = (safeDuration * 0.62f).toInt().coerceIn(90, 200)
  AnimatedContent(
    targetState = text to isLyricActive,
    contentAlignment = Alignment.CenterStart,
    transitionSpec = {
      val smoothCurve = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
      (fadeIn(tween(safeDuration, easing = FastOutSlowInEasing)) +
        slideInVertically(tween(safeDuration, easing = smoothCurve)) { height -> (height * 0.78f).toInt() } +
        scaleIn(initialScale = 0.95f, animationSpec = tween(safeDuration, easing = smoothCurve))) togetherWith
        (fadeOut(tween(exitDuration, easing = FastOutSlowInEasing)) +
          slideOutVertically(tween(exitDuration, easing = FastOutSlowInEasing)) { height -> -(height * 0.65f).toInt() })
    },
    modifier = modifier.clipToBounds(),
    label = "capsule_synced_lyric_transition"
  ) { (displayText, lyricMode) ->
    MarqueeFadingText(
      text = displayText,
      color = if (lyricMode) lyricColor else normalColor,
      fontSize = fontSize,
      fontWeight = if (lyricMode) FontWeight.SemiBold else normalFontWeight,
      maxLines = 1,
      modifier = if (lyricMode) Modifier.testTag("capsule_synced_lyric_text") else Modifier
    )
  }
}

/**
 * Self-contained leaf composable that observes [SyncedLyricsManager.currentLyricLine]
 * locally so lyric line updates never recompose the root DynamicCapsuleView.
 */
@Composable
private fun LiveSyncedLyricSubtitle(
  enabled: Boolean,
  fallbackText: String,
  overrideText: String? = null,
  overrideColor: Color? = null,
  normalColor: Color,
  lyricColor: Color,
  fontSize: TextUnit,
  normalFontWeight: FontWeight = FontWeight.Normal,
  overrideFontWeight: FontWeight = FontWeight.SemiBold,
  modifier: Modifier = Modifier
) {
  val liveLine by SyncedLyricsManager.currentLyricLine.collectAsState()
  val liveLines by SyncedLyricsManager.lyricsLines.collectAsState()
  val liveSynced by SyncedLyricsManager.isSynced.collectAsState()
  val isAutoHidden by SyncedLyricsManager.isAutoHidden.collectAsState()
  val nextLineAnimMs by SyncedLyricsManager.nextLineAnimDurationMs.collectAsState()
  val liveTrack by MediaSessionHolder.currentTrack.collectAsState()

  val canEstimatePlain = enabled &&
    !isAutoHidden &&
    overrideText == null &&
    !liveSynced &&
    liveLines.isNotEmpty() &&
    (liveTrack?.durationMs ?: 0L) > 0L

  var estimatedPlainIndex by remember(liveLines, canEstimatePlain) {
    val initial = if (canEstimatePlain && liveTrack != null && (liveTrack!!.isPlaying || liveTrack!!.currentPositionMs > 0L)) {
      SyncedLyricsManager.estimatePlainLineIndex(
        lines = liveLines,
        positionMs = liveTrack!!.getEstimatedPositionMs(),
        durationMs = liveTrack!!.durationMs
      )
    } else -1
    mutableIntStateOf(initial)
  }

  LaunchedEffect(canEstimatePlain, liveLines, liveTrack) {
    if (!canEstimatePlain) {
      estimatedPlainIndex = -1
      return@LaunchedEffect
    }
    val track = liveTrack ?: return@LaunchedEffect
    estimatedPlainIndex = if (track.isPlaying || track.currentPositionMs > 0L) {
      SyncedLyricsManager.estimatePlainLineIndex(
        lines = liveLines,
        positionMs = track.getEstimatedPositionMs(),
        durationMs = track.durationMs
      )
    } else -1
    if (!track.isPlaying) return@LaunchedEffect
    while (isActive) {
      delay(250L)
      val latest = MediaSessionHolder.currentTrack.value ?: break
      estimatedPlainIndex = SyncedLyricsManager.estimatePlainLineIndex(
        lines = liveLines,
        positionMs = latest.getEstimatedPositionMs(),
        durationMs = latest.durationMs
      )
      if (!latest.isPlaying) break
    }
  }

  val activeSyncedLyric = if (enabled && !isAutoHidden && overrideText == null) {
    liveLine?.takeIf { it.isNotBlank() }
  } else null
  val activeEstimatedLyric = if (activeSyncedLyric == null && canEstimatePlain && estimatedPlainIndex in liveLines.indices) {
    liveLines[estimatedPlainIndex].text.takeIf { it.isNotBlank() }
  } else null
  val activeLyric = activeSyncedLyric ?: activeEstimatedLyric
  val displayText = overrideText ?: activeLyric ?: fallbackText
  val displayNormalColor = overrideColor ?: normalColor
  val effectiveAnimDurationMs = if (activeSyncedLyric != null) {
    nextLineAnimMs
  } else {
    SyncedLyricsManager.computeEstimatedPlainAnimDurationMs(
      lines = liveLines,
      activeIndex = estimatedPlainIndex,
      durationMs = liveTrack?.durationMs ?: 0L
    )
  }
  AnimatedLyricLineText(
    text = displayText,
    isLyricActive = activeLyric != null,
    normalColor = displayNormalColor,
    lyricColor = lyricColor,
    fontSize = fontSize,
    normalFontWeight = if (overrideText != null) overrideFontWeight else normalFontWeight,
    animDurationMs = effectiveAnimDurationMs,
    modifier = modifier
  )
}

internal fun resolveExpandedCapsuleHeightDp(
  activeCard: IslandActiveCard,
  footballHasScopedEvent: Boolean = false,
  isSpotifyNoSeek: Boolean = false,
  isLyricsSheetOpen: Boolean = false
): Dp = when (activeCard) {
  IslandActiveCard.PRAYER -> 312.dp
  IslandActiveCard.FOOTBALL -> if (footballHasScopedEvent) 340.dp else 304.dp
  IslandActiveCard.WEATHER -> 280.dp
  IslandActiveCard.MUSIC -> when {
    isLyricsSheetOpen -> 364.dp
    isSpotifyNoSeek -> 276.dp
    else -> 262.dp
  }
  IslandActiveCard.STEPS -> 222.dp
  IslandActiveCard.BATTERY -> 220.dp
  IslandActiveCard.DELIVERY -> 204.dp
  IslandActiveCard.BLUETOOTH -> 202.dp
  IslandActiveCard.QUICK_CONTROLS -> 196.dp
  IslandActiveCard.FOCUS -> 194.dp
  IslandActiveCard.NOTIFICATION -> 192.dp
  IslandActiveCard.NAVIGATION -> 192.dp
  IslandActiveCard.PRIVACY -> 184.dp
  IslandActiveCard.VOLUME -> 180.dp
  IslandActiveCard.TIMER -> 178.dp
  IslandActiveCard.RINGER -> 178.dp
  IslandActiveCard.SLEEP_TIMER -> 176.dp
  IslandActiveCard.CALL -> 166.dp
  IslandActiveCard.COMPASS -> 166.dp
  IslandActiveCard.DOWNLOAD -> 164.dp
  IslandActiveCard.FLASHLIGHT,
  IslandActiveCard.NETWORK,
  IslandActiveCard.CLOCK -> 164.dp
}

@Composable
fun DynamicCapsuleView(
  trackInfo: MediaTrackInfo?,
  settings: CapsuleSettings,
  mode: CapsuleMode,
  onModeChange: (CapsuleMode) -> Unit,
  modifier: Modifier = Modifier,
  onPlayPauseClick: () -> Unit = { MediaSessionHolder.togglePlayPause() },
  onNextClick: () -> Unit = { MediaSessionHolder.skipToNext() },
  onPrevClick: () -> Unit = { MediaSessionHolder.skipToPrevious() },
  onSeek: (Long) -> Unit = { MediaSessionHolder.seekTo(it) },
  onDismissToNotification: () -> Unit = {},
  isPostCollapseMusicHold: Boolean = false,
  enableVerticalDismiss: Boolean = true
) {
  val baseAccent = settings.effectiveAccentColor
  val rawDynamicAccent = remember(trackInfo?.albumArt, settings.enableDynamicAlbumColors, baseAccent) {
    if (settings.enableDynamicAlbumColors && trackInfo?.albumArt != null) {
      AlbumColorExtractor.extractAccentColor(trackInfo.albumArt, baseAccent)
    } else {
      baseAccent
    }
  }
  val accentColor by animateColorAsState(
    targetValue = rawDynamicAccent,
    animationSpec = tween(durationMillis = 600),
    label = "dynamic_album_accent"
  )

  val activeCard by IslandStateManager.activeCard.collectAsState()
  val batteryState by IslandStateManager.batteryState.collectAsState()
  val callState by IslandStateManager.callState.collectAsState()
  val timerState by IslandStateManager.timerState.collectAsState()
  val notifEvent by IslandStateManager.activeNotification.collectAsState()
  val bluetooth by IslandStateManager.bluetoothState.collectAsState()
  val flashlight by IslandStateManager.flashlightState.collectAsState()
  val ringer by IslandStateManager.ringerState.collectAsState()
  val currentSoundMode by IslandStateManager.currentSoundMode.collectAsState()
  val downloadState by IslandStateManager.downloadState.collectAsState()
  val navigationState by IslandStateManager.navigationState.collectAsState()
  val privacyState by IslandStateManager.privacyState.collectAsState()
  val networkState by IslandStateManager.networkState.collectAsState()
  val volumeState by IslandStateManager.volumeState.collectAsState()
  val sleepTimerState by IslandStateManager.sleepTimerState.collectAsState()
  val nextAlarmState by IslandStateManager.nextAlarmState.collectAsState()
  val weatherState by IslandStateManager.weatherState.collectAsState()
  val stepsState by IslandStateManager.stepsState.collectAsState()
  val compassState by IslandStateManager.compassState.collectAsState()
  val focusState by IslandStateManager.focusState.collectAsState()
  val deliveryState by IslandStateManager.deliveryState.collectAsState()
  val footballState by IslandStateManager.footballState.collectAsState()
  val prayerState by IslandStateManager.prayerState.collectAsState()
  val suppressedCards by IslandStateManager.suppressedCards.collectAsState()

  val capsuleContext = LocalContext.current
  val isExpanded = mode == CapsuleMode.EXPANDED
  val primaryMiniCard = IslandStateManager.resolvePrimaryMiniCard(trackInfo, settings)
  val secondaryMiniCard = IslandStateManager.getSecondaryActiveCard(trackInfo, settings, primaryMiniCard)
  val lyricsConsumerId = remember { "capsule_lyrics_${UUID.randomUUID()}" }
  val isLyricsAutoHidden by SyncedLyricsManager.isAutoHidden.collectAsState()
  var isLyricsSheetOpen by remember(isExpanded) { mutableStateOf(false) }

  val haptic = LocalHapticFeedback.current
  val triggerHaptic: () -> Unit = {
    if (settings.hapticFeedback) {
      haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }
  }

  val scope = rememberCoroutineScope()
  val dragOffsetX = remember { Animatable(0f) }
  val dragOffsetY = remember { Animatable(0f) }
  val pressScaleAnim = remember { Animatable(1f) }
  val morphDockScale = remember { Animatable(1f) }
  val morphDockFlash = remember { Animatable(0f) }
  val goalBurstAnim = remember { Animatable(0f) }
  val volumePulseAnim = remember { Animatable(1f) }
  val morphImpactSeq by IslandStateManager.morphImpactSeq.collectAsState()
  val goalBurstSeq by IslandStateManager.goalBurstSeq.collectAsState()
  var lastObservedMorphImpact by remember { mutableLongStateOf(morphImpactSeq) }
  var lastObservedGoalBurst by remember { mutableLongStateOf(goalBurstSeq) }
  val tabSwipeThresholdPx = with(LocalDensity.current) { 24.dp.toPx() }
  val swipeFlingVelocityPx = with(LocalDensity.current) { 200.dp.toPx() }
  val dismissThresholdPx = with(LocalDensity.current) { 55.dp.toPx() }
  val swipeUpThresholdPx = with(LocalDensity.current) { 36.dp.toPx() }
  val miniSwipeUpThresholdPx = with(LocalDensity.current) { 22.dp.toPx() }
  val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
  val horizontalControlTracker = remember { HorizontalControlGestureTracker() }
  var expandedBodyCanScroll by remember { mutableStateOf(false) }
  var expandedTabTransitionDir by remember { mutableIntStateOf(1) }

  LaunchedEffect(Unit) {
    dragOffsetX.snapTo(0f)
    dragOffsetY.snapTo(0f)
    pressScaleAnim.snapTo(1f)
    morphDockScale.snapTo(1f)
    morphDockFlash.snapTo(0f)
    goalBurstAnim.snapTo(0f)
    volumePulseAnim.snapTo(1f)
  }

  LaunchedEffect(morphImpactSeq) {
    if (morphImpactSeq > lastObservedMorphImpact) {
      lastObservedMorphImpact = morphImpactSeq
      launch {
        morphDockScale.snapTo(1.11f)
        morphDockScale.animateTo(
          targetValue = 1f,
          animationSpec = spring(
            dampingRatio = 0.42f,
            stiffness = Spring.StiffnessMedium
          )
        )
      }
      launch {
        morphDockFlash.snapTo(1f)
        morphDockFlash.animateTo(
          targetValue = 0f,
          animationSpec = tween(durationMillis = 540)
        )
      }
    }
  }

  LaunchedEffect(goalBurstSeq) {
    if (goalBurstSeq > lastObservedGoalBurst) {
      lastObservedGoalBurst = goalBurstSeq
      if (settings.enableGoalCelebrationBurst) {
        launch {
          morphDockScale.snapTo(1.10f)
          morphDockScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
              dampingRatio = 0.40f,
              stiffness = Spring.StiffnessMedium
            )
          )
        }
        launch {
          morphDockFlash.snapTo(1f)
          morphDockFlash.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = 760)
          )
        }
        launch {
          goalBurstAnim.snapTo(0.01f)
          goalBurstAnim.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1250)
          )
          goalBurstAnim.snapTo(0f)
        }
      }
    }
  }

  val activityEventSeq by IslandStateManager.activityEventSeq.collectAsState()
  var expandedActiveTab by remember(isExpanded) { mutableStateOf(primaryMiniCard ?: activeCard) }
  var lastSyncedEventSeq by remember { mutableLongStateOf(activityEventSeq) }
  LaunchedEffect(primaryMiniCard, activityEventSeq) {
    val eventArrived = activityEventSeq != lastSyncedEventSeq
    if (primaryMiniCard != null && (!isExpanded || eventArrived)) {
      expandedActiveTab = primaryMiniCard
    }
    lastSyncedEventSeq = activityEventSeq
  }

  val availableExpandedTabs = remember(
    navigationState.isActive,
    deliveryState.isActive,
    settings.enableFootballScores,
    settings.enablePrayerAlerts,
    batteryState.isCharging,
    batteryState.isAlertActive,
    batteryState.isLowAlert,
    privacyState.hasAnyActivity,
    timerState.isActive,
    downloadState.isActive,
    networkState.isActive,
    notifEvent,
    volumeState.isActive,
    flashlight.isOn,
    callState.isActive,
    sleepTimerState.isActive,
    bluetooth.isConnected,
    bluetooth.isAlertActive,
    settings.enableWeatherAlerts,
    settings.enableStepsCounter,
    settings.enableFocusTimer,
    settings.enableCompass
  ) {
    buildList {
      add(IslandActiveCard.MUSIC)
      if (navigationState.isActive) add(IslandActiveCard.NAVIGATION)
      if (deliveryState.isActive) add(IslandActiveCard.DELIVERY)
      if (settings.enableFootballScores) add(IslandActiveCard.FOOTBALL)
      if (settings.enablePrayerAlerts) add(IslandActiveCard.PRAYER)
      if (batteryState.isCharging || batteryState.isAlertActive || batteryState.isLowAlert) add(IslandActiveCard.BATTERY)
      if (privacyState.hasAnyActivity) add(IslandActiveCard.PRIVACY)
      if (timerState.isActive) add(IslandActiveCard.TIMER)
      if (downloadState.isActive) add(IslandActiveCard.DOWNLOAD)
      if (networkState.isActive) add(IslandActiveCard.NETWORK)
      if (notifEvent != null) add(IslandActiveCard.NOTIFICATION)
      if (volumeState.isActive) add(IslandActiveCard.VOLUME)
      add(IslandActiveCard.RINGER)
      add(IslandActiveCard.QUICK_CONTROLS)
      if (flashlight.isOn) add(IslandActiveCard.FLASHLIGHT)
      if (callState.isActive) add(IslandActiveCard.CALL)
      if (sleepTimerState.isActive) add(IslandActiveCard.SLEEP_TIMER)
      if (bluetooth.isConnected || bluetooth.isAlertActive) add(IslandActiveCard.BLUETOOTH)
      if (settings.enableWeatherAlerts) add(IslandActiveCard.WEATHER)
      if (settings.enableStepsCounter) add(IslandActiveCard.STEPS)
      if (settings.enableFocusTimer) add(IslandActiveCard.FOCUS)
      if (settings.enableCompass) add(IslandActiveCard.COMPASS)
    }
  }

  LaunchedEffect(availableExpandedTabs, primaryMiniCard) {
    if (expandedActiveTab !in availableExpandedTabs) {
      expandedActiveTab = primaryMiniCard?.takeIf { it in availableExpandedTabs }
        ?: availableExpandedTabs.firstOrNull()
        ?: IslandActiveCard.MUSIC
    }
  }

  val displayedActivityCard = if (isExpanded) expandedActiveTab else (primaryMiniCard ?: activeCard)
  val isLandscapeNow = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
  var isDeviceLockedOrOff by remember(capsuleContext) {
    val km = capsuleContext.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
    val pm = capsuleContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
    mutableStateOf(km?.isKeyguardLocked == true || pm?.isInteractive == false)
  }
  DisposableEffect(capsuleContext) {
    val receiver = object : BroadcastReceiver() {
      override fun onReceive(context: Context?, intent: Intent?) {
        val km = capsuleContext.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val pm = capsuleContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        isDeviceLockedOrOff = when (intent?.action) {
          Intent.ACTION_SCREEN_OFF -> true
          Intent.ACTION_USER_PRESENT -> false
          else -> km?.isKeyguardLocked == true || pm?.isInteractive == false
        }
      }
    }
    val filter = IntentFilter().apply {
      addAction(Intent.ACTION_SCREEN_OFF)
      addAction(Intent.ACTION_SCREEN_ON)
      addAction(Intent.ACTION_USER_PRESENT)
    }
    runCatching { capsuleContext.registerReceiver(receiver, filter) }
    onDispose {
      runCatching { capsuleContext.unregisterReceiver(receiver) }
    }
  }
  val autoHideReasonKey = remember { "ui_auto_hide_${UUID.randomUUID()}" }
  val shouldAutoHideLyrics = settings.autoHideLyricsInGamesOrLock && (isDeviceLockedOrOff || isLandscapeNow)
  LaunchedEffect(shouldAutoHideLyrics) {
    SyncedLyricsManager.setAutoHidden(autoHideReasonKey, shouldAutoHideLyrics)
  }
  DisposableEffect(autoHideReasonKey) {
    onDispose {
      SyncedLyricsManager.setAutoHidden(autoHideReasonKey, false)
    }
  }
  LaunchedEffect(displayedActivityCard, settings.enableSyncedLyrics) {
    if (displayedActivityCard != IslandActiveCard.MUSIC || !settings.enableSyncedLyrics) {
      isLyricsSheetOpen = false
    }
  }
  val isLyricsUiVisible = settings.enableSyncedLyrics &&
    !shouldAutoHideLyrics &&
    displayedActivityCard == IslandActiveCard.MUSIC &&
    trackInfo != null
  LaunchedEffect(settings.enableSyncedLyrics) {
    SyncedLyricsManager.setFeatureEnabled(settings.enableSyncedLyrics)
  }
  LaunchedEffect(settings.lyricsOffsetMs) {
    SyncedLyricsManager.setOffsetMs(settings.lyricsOffsetMs)
  }
  LaunchedEffect(isLyricsUiVisible) {
    SyncedLyricsManager.setCapsuleConsumerActive(lyricsConsumerId, isLyricsUiVisible)
  }
  DisposableEffect(lyricsConsumerId) {
    onDispose {
      SyncedLyricsManager.setCapsuleConsumerActive(lyricsConsumerId, false)
    }
  }
  LaunchedEffect(isExpanded, displayedActivityCard, settings.enableCompass) {
    if (isExpanded && settings.enableCompass && displayedActivityCard == IslandActiveCard.COMPASS) {
      IslandStateManager.startCompassForTab(capsuleContext)
    } else {
      IslandStateManager.stopCompassTabIfPassive()
    }
  }
  LaunchedEffect(
    displayedActivityCard,
    settings.enableFootballScores,
    settings.enableWeatherAlerts,
    settings.pinWeatherInCapsule,
    settings.enablePrayerAlerts,
    suppressedCards
  ) {
    if (settings.enableWeatherAlerts &&
      !suppressedCards.contains(IslandActiveCard.WEATHER) &&
      !weatherState.isLoaded &&
      (displayedActivityCard == IslandActiveCard.WEATHER || settings.pinWeatherInCapsule)
    ) {
      IslandStateManager.ensureWeatherFresh(capsuleContext)
    }
    if (displayedActivityCard == IslandActiveCard.PRAYER &&
      settings.enablePrayerAlerts &&
      !suppressedCards.contains(IslandActiveCard.PRAYER)
    ) {
      IslandStateManager.ensurePrayerFresh(capsuleContext, maxAgeMs = 15_000L)
    }
    if (displayedActivityCard == IslandActiveCard.FOOTBALL &&
      settings.enableFootballScores &&
      !suppressedCards.contains(IslandActiveCard.FOOTBALL)
    ) {
      IslandStateManager.ensureFootballFresh(capsuleContext, maxAgeMs = 5_000L)
      while (isActive) {
        delay(5_000L)
        IslandStateManager.ensureFootballFresh(capsuleContext, maxAgeMs = 5_000L)
      }
    }
  }

  val switchCapsuleCardBySwipe: (Int) -> Unit = { step ->
    if (isExpanded) {
      val tabs = availableExpandedTabs
      if (tabs.isNotEmpty()) {
        val curIdx = tabs.indexOf(expandedActiveTab)
        val nextIdx = if (curIdx < 0) {
          if (step > 0) 0 else tabs.lastIndex
        } else {
          ((curIdx + step) % tabs.size + tabs.size) % tabs.size
        }
        expandedTabTransitionDir = if (step >= 0) 1 else -1
        expandedActiveTab = tabs[nextIdx]
      }
    } else {
      IslandStateManager.cycleMiniCard(
        trackInfo = trackInfo,
        settings = settings,
        fromCard = primaryMiniCard,
        direction = step
      )
    }
  }

  val latestIsExpanded by rememberUpdatedState(isExpanded)
  val latestSettings by rememberUpdatedState(settings)
  val latestIsRtl by rememberUpdatedState(isRtl)
  val latestTriggerHaptic by rememberUpdatedState(triggerHaptic)
  val latestOnDismiss by rememberUpdatedState(onDismissToNotification)
  val latestSwitchCardBySwipe by rememberUpdatedState(switchCapsuleCardBySwipe)
  val latestEnableVerticalDismiss by rememberUpdatedState(enableVerticalDismiss)
  val latestExpandedBodyCanScroll by rememberUpdatedState(expandedBodyCanScroll)
  val isLyricsSheetActive = isExpanded && isLyricsSheetOpen && expandedActiveTab == IslandActiveCard.MUSIC && settings.enableSyncedLyrics
  val latestIsLyricsSheetActive by rememberUpdatedState(isLyricsSheetActive)

  LaunchedEffect(volumeState.volume, volumeState.timestamp, displayedActivityCard, settings.enableDynamicEdgeGlow) {
    if (displayedActivityCard == IslandActiveCard.VOLUME && settings.enableDynamicEdgeGlow) {
      volumePulseAnim.snapTo(1.036f)
      volumePulseAnim.animateTo(
        targetValue = 1f,
        animationSpec = spring(dampingRatio = 0.46f, stiffness = Spring.StiffnessMedium)
      )
    }
  }

  val rawActivityGlowColor = remember(
    displayedActivityCard,
    accentColor,
    settings.enableDynamicEdgeGlow,
    weatherState.isWarning,
    weatherState.weatherCode,
    privacyState.isMicInUse,
    privacyState.isVoiceRecorderActive,
    volumeState.isMuted,
    volumeState.percent,
    batteryState.percentage,
    batteryState.isCharging,
    batteryState.chargeTierIndex,
    prayerState.isPreAdhanAlert,
    footballState.activeEvent?.type,
    footballState.currentMatch?.matchPhase
  ) {
    resolveActivityGlowColor(
      card = displayedActivityCard,
      accentColor = accentColor,
      weatherIsWarning = weatherState.isWarning,
      privacyIsAudio = privacyState.isMicInUse || privacyState.isVoiceRecorderActive,
      volumeIsMuted = volumeState.isMuted,
      batteryLevel = batteryState.percentage,
      batteryCharging = batteryState.isCharging,
      batteryTierIndex = batteryState.chargeTierIndex,
      prayerIsPreAdhan = prayerState.isPreAdhanAlert,
      footballEventType = footballState.activeEvent?.type,
      footballPhase = footballState.currentMatch?.matchPhase,
      volumePercent = volumeState.percent,
      weatherCode = weatherState.weatherCode,
      enableDynamicEdgeGlow = settings.enableDynamicEdgeGlow
    )
  }
  val isGoalBurstActive by remember { derivedStateOf { goalBurstAnim.value > 0.01f } }
  val activityGlowColor by animateColorAsState(
    targetValue = if (isGoalBurstActive) Color(0xFFFFD60A) else rawActivityGlowColor,
    animationSpec = tween(durationMillis = if (isGoalBurstActive) 180 else 420),
    label = "capsule_activity_glow"
  )

  // Open / Morph animation physics driven by settings.openAnimationIndex
  // Keep spacious expanded dimensions while fitting within bounded containers (such as LivePreviewCard)
  // without clipping edges, and keep WindowManager size curves non-oscillating.
  BoxWithConstraints(
    modifier = modifier,
    contentAlignment = Alignment.TopCenter
  ) {
  val screenWidthDp = LocalConfiguration.current.screenWidthDp.dp
  val desiredExpandedWidth = (screenWidthDp - 12.dp).coerceIn(344.dp, 392.dp)
  val expandedTargetWidth = if (constraints.hasBoundedWidth) {
    minOf(desiredExpandedWidth, maxWidth)
  } else {
    desiredExpandedWidth
  }
  val miniTargetWidth = if (constraints.hasBoundedWidth) {
    minOf(236.dp, maxWidth)
  } else {
    236.dp
  }
  val hasScopedFootballEvent = footballState.activeEvent != null &&
    (footballState.currentMatch == null || footballState.activeEvent?.matchId == footballState.currentMatch?.id)
  val isSpotifyNoSeek = trackInfo != null &&
    !trackInfo.canSeek &&
    trackInfo.packageName.contains("spotify", ignoreCase = true)
  val expandedTargetHeight = resolveExpandedCapsuleHeightDp(
    activeCard = expandedActiveTab,
    footballHasScopedEvent = hasScopedFootballEvent,
    isSpotifyNoSeek = isSpotifyNoSeek,
    isLyricsSheetOpen = isLyricsSheetOpen && expandedActiveTab == IslandActiveCard.MUSIC && settings.enableSyncedLyrics
  )
  val targetWidth = if (isExpanded) expandedTargetWidth else miniTargetWidth
  val targetHeight = if (isExpanded) expandedTargetHeight else settings.capsuleHeightDp.dp
  val targetCornerRadius = if (isExpanded) 32.dp else 24.dp

  var wasExpanded by remember { mutableStateOf(isExpanded) }
  val isTabHeightTransition = isExpanded && wasExpanded
  SideEffect { wasExpanded = isExpanded }

  val widthSpec = when (settings.openAnimationIndex) {
    1 -> spring<Dp>(dampingRatio = 0.86f, stiffness = Spring.StiffnessMedium)
    2 -> tween<Dp>(durationMillis = 250, easing = FastOutSlowInEasing)
    3 -> spring<Dp>(dampingRatio = 0.84f, stiffness = Spring.StiffnessMedium)
    4 -> tween<Dp>(durationMillis = 145, easing = FastOutSlowInEasing)
    else -> spring<Dp>(dampingRatio = 0.88f, stiffness = Spring.StiffnessMedium)
  }
  val heightSpec = if (isTabHeightTransition) {
    tween<Dp>(durationMillis = 165, easing = FastOutSlowInEasing)
  } else {
    when (settings.openAnimationIndex) {
      1 -> spring<Dp>(dampingRatio = 0.88f, stiffness = Spring.StiffnessMedium)
      2 -> tween<Dp>(durationMillis = 250, easing = FastOutSlowInEasing)
      3 -> spring<Dp>(dampingRatio = 0.86f, stiffness = Spring.StiffnessMedium)
      4 -> tween<Dp>(durationMillis = 145, easing = FastOutSlowInEasing)
      else -> spring<Dp>(dampingRatio = 0.90f, stiffness = Spring.StiffnessMedium)
    }
  }

  val animatedWidth by animateDpAsState(targetValue = targetWidth, animationSpec = widthSpec, label = "capsule_width")
  val animatedHeight by animateDpAsState(targetValue = targetHeight, animationSpec = heightSpec, label = "capsule_height")
  val animatedCornerRadius by animateDpAsState(
    targetValue = targetCornerRadius,
    animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
    label = "capsule_corners"
  )

  // Put springy bounce expression on GPU transform instead of oscillating WindowManager dimensions
  val expandPopScale by animateFloatAsState(
    targetValue = if (isExpanded) 1f else 0.992f,
    animationSpec = when (settings.openAnimationIndex) {
      1 -> spring(dampingRatio = 0.56f, stiffness = Spring.StiffnessMedium)
      3 -> spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
      else -> tween(durationMillis = 180)
    },
    label = "capsule_gpu_pop"
  )

  val anim3DTilt by animateFloatAsState(
    targetValue = if (settings.openAnimationIndex == 3 && !isExpanded) -4f else 0f,
    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
    label = "capsule_3d_tilt"
  )

  val isActivelyVibrant = trackInfo?.isPlaying == true ||
    batteryState.isCharging ||
    callState.isActive ||
    navigationState.isActive ||
    deliveryState.isActive ||
    timerState.isActive ||
    downloadState.isActive ||
    privacyState.hasAnyActivity ||
    focusState.isRunning ||
    weatherState.isAlertActive ||
    prayerState.isPreAdhanAlert ||
    footballState.isAlertActive ||
    footballState.matches.any { !it.isFinished && it.isLive }

  // Live Aura / Border animation driver (5 selectable styles) - only ticks when aura or live vibrancy is active
  val shouldTickAura = settings.auraAnimationIndex in 1..4 ||
    isActivelyVibrant ||
    (displayedActivityCard == IslandActiveCard.WEATHER && settings.enableDynamicEdgeGlow)
  val auraCycleState: State<Float>
  val pulseGlowState: State<Float>
  if (shouldTickAura) {
    val auraTransition = rememberInfiniteTransition(label = "capsule_aura")
    auraCycleState = auraTransition.animateFloat(
      initialValue = 0f,
      targetValue = 1f,
      animationSpec = infiniteRepeatable(
        animation = tween(durationMillis = if (settings.auraAnimationIndex == 4) 1100 else 2800),
        repeatMode = RepeatMode.Restart
      ),
      label = "aura_cycle"
    )
    pulseGlowState = auraTransition.animateFloat(
      initialValue = 0.25f,
      targetValue = 1f,
      animationSpec = infiniteRepeatable(
        animation = tween(durationMillis = if (settings.auraAnimationIndex == 4) 650 else 1500),
        repeatMode = RepeatMode.Reverse
      ),
      label = "aura_pulse"
    )
  } else {
    auraCycleState = remember { mutableFloatStateOf(0f) }
    pulseGlowState = remember { mutableFloatStateOf(0.55f) }
  }

  val effectiveCapsuleStyle = if (settings.isLiquidGlassCapsule && settings.capsuleStyleIndex == 0) 3 else settings.capsuleStyleIndex
  val isMinimalStyle = effectiveCapsuleStyle == 2 && !settings.isLiquidGlassCapsule
  val capsuleAlpha = if (!settings.capsuleTransparent) {
    1.0f
  } else {
    (settings.capsuleOpacityPercent / 100f).coerceIn(0.40f, 0.96f)
  }
  val defaultFillBase = when (effectiveCapsuleStyle) {
    3 -> Color(0xFF120F0B)
    4 -> Color(0xFF1A1E26)
    5 -> Color(0xFF070C12)
    6 -> Color(0xFF2B010B)
    7 -> Color(0xFF1B3B1A)
    8 -> Color(0xFF2A184F)
    9 -> Color(0xFF003D3D)
    10 -> Color(0xFF0A1F44)
    else -> com.example.ui.theme.paletteForThemeIndex(settings.appThemeIndex).capsuleBackground
  }
  val resolvedFillBase = if (settings.useCustomColors && settings.customCapsuleBgColor != null) {
    Color(settings.customCapsuleBgColor)
  } else {
    defaultFillBase
  }
  val glassBaseFill = resolvedFillBase.copy(alpha = capsuleAlpha)

  val hasSecondaryPill = !isExpanded && settings.enableDualCapsule && secondaryMiniCard != null
  var activeDisplaySecondaryCard by remember { mutableStateOf(secondaryMiniCard) }
  LaunchedEffect(secondaryMiniCard) {
    if (secondaryMiniCard != null) {
      activeDisplaySecondaryCard = secondaryMiniCard
    }
  }
  val liquidSplitReplaySeq by IslandStateManager.liquidSplitReplaySeq.collectAsState()
  var lastObservedSplitReplay by remember { mutableLongStateOf(liquidSplitReplaySeq) }
  val splitProgress = remember { Animatable(if (hasSecondaryPill) 1f else 0f) }
  val dropletSquish = remember { Animatable(0f) }
  val primaryPullAnim = remember { Animatable(0f) }
  val snapFlashAnim = remember { Animatable(0f) }
  val magneticDragX = remember { Animatable(0f) }
  val magneticSnapThresholdPx = with(LocalDensity.current) { 36.dp.toPx() }
  val hasGyroscope = remember(capsuleContext) { hasGyroscopeSensor(capsuleContext) }
  val tiltOffset by rememberDeviceTiltOffset(
    enabled = hasGyroscope && settings.enableTiltGyroShimmer && (settings.capsuleTransparent || effectiveCapsuleStyle in listOf(0, 1, 3, 4, 5))
  )
  val layoutDir = LocalLayoutDirection.current

  LaunchedEffect(hasSecondaryPill, isExpanded, settings.enableMagneticDualPhysics) {
    if (!hasSecondaryPill || isExpanded || !settings.enableMagneticDualPhysics) {
      magneticDragX.snapTo(0f)
    }
  }

  LaunchedEffect(hasSecondaryPill, liquidSplitReplaySeq, isExpanded) {
    val replayRequested = liquidSplitReplaySeq != lastObservedSplitReplay
    lastObservedSplitReplay = liquidSplitReplaySeq

    if (isExpanded) {
      splitProgress.snapTo(0f)
      dropletSquish.snapTo(0f)
      primaryPullAnim.snapTo(0f)
      snapFlashAnim.snapTo(0f)
    } else if (hasSecondaryPill) {
      if (replayRequested || splitProgress.value < 0.99f) {
        if (replayRequested) {
          splitProgress.snapTo(0.02f)
          dropletSquish.snapTo(0f)
          primaryPullAnim.snapTo(0f)
          snapFlashAnim.snapTo(0f)
        }
        // Phase 1: Viscous emergence & taffy neck stretch past resting gap (0..0.72)
        launch {
          dropletSquish.animateTo(0.22f, tween(durationMillis = 360, easing = FastOutSlowInEasing))
          dropletSquish.animateTo(-0.15f, tween(durationMillis = 120, easing = FastOutSlowInEasing))
          dropletSquish.animateTo(
            targetValue = 0f,
            animationSpec = spring(dampingRatio = 0.42f, stiffness = Spring.StiffnessMedium)
          )
        }
        launch {
          primaryPullAnim.animateTo(1f, tween(durationMillis = 340, easing = FastOutSlowInEasing))
          primaryPullAnim.animateTo(-0.35f, tween(durationMillis = 120, easing = FastOutSlowInEasing))
          primaryPullAnim.animateTo(
            targetValue = 0f,
            animationSpec = spring(dampingRatio = 0.48f, stiffness = Spring.StiffnessMedium)
          )
        }
        launch {
          delay(355)
          snapFlashAnim.snapTo(1f)
          snapFlashAnim.animateTo(0f, tween(durationMillis = 220))
        }
        splitProgress.animateTo(
          targetValue = 0.72f,
          animationSpec = tween(
            durationMillis = 380,
            easing = CubicBezierEasing(0.24f, 0.86f, 0.36f, 1.0f)
          )
        )
        // Phase 2: Surface tension snap & elastic rebound settle to docked spot (0.72..1.0)
        splitProgress.animateTo(
          targetValue = 1f,
          animationSpec = spring(dampingRatio = 0.50f, stiffness = Spring.StiffnessMediumLow)
        )
      }
    } else if (splitProgress.value > 0.005f) {
      dropletSquish.animateTo(0.14f, tween(durationMillis = 120))
      splitProgress.animateTo(0f, tween(durationMillis = 300, easing = FastOutSlowInEasing))
      dropletSquish.snapTo(0f)
      primaryPullAnim.snapTo(0f)
      snapFlashAnim.snapTo(0f)
    }
  }

  val gapDp = 8.dp
  val secSizeDp = settings.capsuleHeightDp.dp
  val secGlowColor = activeDisplaySecondaryCard?.let { secCard ->
    resolveActivityGlowColor(
      card = secCard,
      accentColor = accentColor,
      weatherIsWarning = weatherState.isWarning,
      privacyIsAudio = privacyState.isMicInUse || privacyState.isVoiceRecorderActive,
      volumeIsMuted = false,
      batteryLevel = batteryState.percentage,
      batteryCharging = batteryState.isCharging,
      batteryTierIndex = batteryState.chargeTierIndex,
      prayerIsPreAdhan = prayerState.isPreAdhanAlert,
      weatherCode = weatherState.weatherCode,
      enableDynamicEdgeGlow = settings.enableDynamicEdgeGlow
    )
  } ?: activityGlowColor

  val computeShiftAwayPx: (Float, Float, Float) -> Float = { gapPxVal, secSizePxVal, pSplitVal ->
    val tuckedInsidePx = -(gapPxVal + secSizePxVal * 0.78f)
    val stretchPeakPx = gapPxVal * 1.05f // pulls ~8.4dp past docked gap at neck-stretch peak
    if (pSplitVal <= 0.72f) {
      val t = (pSplitVal / 0.72f).coerceIn(0f, 1f)
      val eased = 1f - (1f - t).pow(1.65f)
      tuckedInsidePx + (stretchPeakPx - tuckedInsidePx) * eased
    } else {
      val s = ((pSplitVal - 0.72f) / 0.28f).coerceIn(0f, 1f)
      stretchPeakPx * (1f - s) * cos(s * PI * 1.35).toFloat()
    }
  }

  Row(
    modifier = Modifier.drawBehind {
      if (size.width <= 2f || size.height <= 2f) return@drawBehind
      val pSplit = splitProgress.value
      if (!isExpanded && (pSplit in 0.04f..0.86f || snapFlashAnim.value > 0.02f)) {
        val w = size.width
        val h = size.height
        val gapPx = gapDp.toPx()
        val secSizePx = secSizeDp.toPx().coerceAtMost(h)
        val primaryW = animatedWidth.toPx().coerceAtMost(w)
        val shiftAwayPx = computeShiftAwayPx(gapPx, secSizePx, pSplit)
        val awaySign = if (layoutDir == LayoutDirection.Rtl) -1f else 1f

        val primaryEdgeX = if (layoutDir == LayoutDirection.Rtl) {
          (w - primaryW).coerceAtLeast(secSizePx + gapPx)
        } else {
          primaryW.coerceAtMost(w - secSizePx - gapPx)
        }
        val primaryAnchorX = (primaryEdgeX - awaySign * (secSizePx * 0.40f)).coerceIn(0f, w)
        val dockedCenterX = if (layoutDir == LayoutDirection.Rtl) {
          secSizePx * 0.5f
        } else {
          primaryEdgeX + gapPx + secSizePx * 0.5f
        }
        val dropletCenterX = dockedCenterX + awaySign * shiftAwayPx
        val dropletAnchorX = (dropletCenterX + awaySign * (secSizePx * 0.16f)).coerceIn(-secSizePx, w + secSizePx)
        val dropletInnerEdgeX = dropletCenterX - awaySign * (secSizePx * 0.5f)
        val waistX = (primaryEdgeX + dropletInnerEdgeX) * 0.5f
        val midY = h / 2f

        if (pSplit in 0.04f..0.84f) {
          val pinchT = ((pSplit - 0.06f) / 0.76f).coerceIn(0f, 1f)
          val outerHalfH = (secSizePx * 0.47f).coerceAtMost(h * 0.49f)
          val dropletHalfH = (outerHalfH * (0.94f - 0.12f * dropletSquish.value.coerceAtLeast(0f))).coerceAtLeast(3f)
          val neckHalfH = (outerHalfH * 0.90f + (2.4.dp.toPx() - outerHalfH * 0.90f) * pinchT.pow(0.82f))
            .coerceIn(2.2.dp.toPx(), outerHalfH)

          val ctrl1X = primaryAnchorX + (waistX - primaryAnchorX) * 0.58f
          val ctrl2X = dropletAnchorX + (waistX - dropletAnchorX) * 0.58f

          val bridgePath = Path().apply {
            moveTo(primaryAnchorX, midY - outerHalfH)
            cubicTo(
              ctrl1X, midY - outerHalfH * 0.85f,
              ctrl1X, midY - neckHalfH,
              waistX, midY - neckHalfH
            )
            cubicTo(
              ctrl2X, midY - neckHalfH,
              ctrl2X, midY - dropletHalfH * 0.85f,
              dropletAnchorX, midY - dropletHalfH
            )
            lineTo(dropletAnchorX, midY + dropletHalfH)
            cubicTo(
              ctrl2X, midY + dropletHalfH * 0.85f,
              ctrl2X, midY + neckHalfH,
              waistX, midY + neckHalfH
            )
            cubicTo(
              ctrl1X, midY + neckHalfH,
              ctrl1X, midY + outerHalfH * 0.85f,
              primaryAnchorX, midY + outerHalfH
            )
            close()
          }

          drawPath(
            path = bridgePath,
            color = resolvedFillBase.copy(alpha = capsuleAlpha.coerceAtLeast(0.92f))
          )
          drawPath(
            path = bridgePath,
            brush = Brush.horizontalGradient(
              colors = listOf(
                activityGlowColor.copy(alpha = 0.24f),
                Color.White.copy(alpha = 0.16f),
                secGlowColor.copy(alpha = 0.24f)
              ),
              startX = minOf(primaryAnchorX, dropletAnchorX),
              endX = maxOf(primaryAnchorX, dropletAnchorX)
            )
          )

          val topRim = Path().apply {
            moveTo(primaryAnchorX, midY - outerHalfH)
            cubicTo(
              ctrl1X, midY - outerHalfH * 0.85f,
              ctrl1X, midY - neckHalfH,
              waistX, midY - neckHalfH
            )
            cubicTo(
              ctrl2X, midY - neckHalfH,
              ctrl2X, midY - dropletHalfH * 0.85f,
              dropletAnchorX, midY - dropletHalfH
            )
          }
          val bottomRim = Path().apply {
            moveTo(primaryAnchorX, midY + outerHalfH)
            cubicTo(
              ctrl1X, midY + outerHalfH * 0.85f,
              ctrl1X, midY + neckHalfH,
              waistX, midY + neckHalfH
            )
            cubicTo(
              ctrl2X, midY + neckHalfH,
              ctrl2X, midY + dropletHalfH * 0.85f,
              dropletAnchorX, midY + dropletHalfH
            )
          }
          val rimAlpha = (1f - pinchT * 0.25f).coerceIn(0.35f, 0.95f)
          val rimBrush = Brush.horizontalGradient(
            colors = listOf(
              activityGlowColor.copy(alpha = 0.72f * rimAlpha),
              Color(0xFFFFF4E0).copy(alpha = 0.85f * rimAlpha),
              secGlowColor.copy(alpha = 0.72f * rimAlpha)
            ),
            startX = minOf(primaryAnchorX, dropletAnchorX),
            endX = maxOf(primaryAnchorX, dropletAnchorX)
          )
          drawPath(
            path = topRim,
            brush = rimBrush,
            style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
          )
          drawPath(
            path = bottomRim,
            brush = rimBrush,
            style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
          )
        }

        // Pinch-off droplet snap flash right at waist when neck breaks free
        val snapAlpha = snapFlashAnim.value
        if (snapAlpha > 0.02f) {
          val snapRadius = (5.dp.toPx() + 9.dp.toPx() * (1f - snapAlpha)).coerceAtLeast(1f)
          drawCircle(
            brush = Brush.radialGradient(
              colors = listOf(
                Color(0xFFFFF4E0).copy(alpha = 0.75f * snapAlpha),
                secGlowColor.copy(alpha = 0.45f * snapAlpha),
                Color.Transparent
              ),
              center = Offset(waistX, midY),
              radius = snapRadius
            ),
            radius = snapRadius,
            center = Offset(waistX, midY)
          )
        }
      }

      // Feature #7: Magnetic elastic energy tether while dragging SecondaryMiniPill
      if (!isExpanded && hasSecondaryPill && settings.enableMagneticDualPhysics && pSplit >= 0.84f && abs(magneticDragX.value) > 2f) {
        val w = size.width
        val h = size.height
        val gapPx = gapDp.toPx()
        val secSizePx = secSizeDp.toPx().coerceAtMost(h)
        val primaryW = animatedWidth.toPx().coerceAtMost(w)
        val awaySign = if (layoutDir == LayoutDirection.Rtl) -1f else 1f
        val primaryEdgeX = if (layoutDir == LayoutDirection.Rtl) {
          (w - primaryW).coerceAtLeast(secSizePx + gapPx)
        } else {
          primaryW.coerceAtMost(w - secSizePx - gapPx)
        }
        val dockedCenterX = if (layoutDir == LayoutDirection.Rtl) {
          secSizePx * 0.5f
        } else {
          primaryEdgeX + gapPx + secSizePx * 0.5f
        }
        val draggedCenterX = dockedCenterX + awaySign * computeShiftAwayPx(gapPx, secSizePx, pSplit) + magneticDragX.value
        val pullFraction = computeMagneticTetherFraction(magneticDragX.value, magneticSnapThresholdPx)
        drawMagneticDualTether(
          anchorX = primaryEdgeX - awaySign * (secSizePx * 0.14f),
          pillCenterX = draggedCenterX,
          midY = h * 0.5f,
          pillRadiusPx = secSizePx * 0.5f,
          pullFraction = pullFraction,
          primaryColor = activityGlowColor,
          secondaryColor = secGlowColor,
          fillColor = resolvedFillBase
        )
      }
    },
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(gapDp)
  ) {
    Surface(
      modifier = Modifier
        .zIndex(1f)
        .testTag(if (isExpanded) "expanded_capsule_card" else "mini_capsule_surface")
        .graphicsLayer {
          val dragTiltDeg = (dragOffsetX.value / dismissThresholdPx).coerceIn(-1f, 1f) * 2.4f
          val upwardPullStretch = (-dragOffsetY.value / swipeUpThresholdPx).coerceIn(0f, 1f)
          val splitPullSign = if (layoutDir == LayoutDirection.Rtl) -1f else 1f
          val splitPullShiftPx = if (!isExpanded) primaryPullAnim.value * 2.6.dp.toPx() * splitPullSign else 0f
          val splitStretchX = if (!isExpanded) (primaryPullAnim.value * 0.022f).coerceIn(-0.01f, 0.025f) else 0f
          val magneticFollowPx = if (!isExpanded && settings.enableMagneticDualPhysics) magneticDragX.value * 0.14f else 0f
          val gyroRotX = if (hasGyroscope && settings.enableTiltGyroShimmer && tiltOffset.y.isFinite()) tiltOffset.y * 4.5f else 0f
          val gyroRotY = if (hasGyroscope && settings.enableTiltGyroShimmer && tiltOffset.x.isFinite()) tiltOffset.x * 5.5f else 0f
          cameraDistance = 14f * density
          translationX = dragOffsetX.value + splitPullShiftPx + magneticFollowPx
          translationY = dragOffsetY.value
          rotationX = anim3DTilt + gyroRotX
          rotationY = gyroRotY
          rotationZ = if (!isExpanded) dragTiltDeg else dragTiltDeg * 0.4f
          val popScale = if (isExpanded) expandPopScale else 1f
          scaleX = popScale * pressScaleAnim.value * morphDockScale.value * volumePulseAnim.value * (1f - upwardPullStretch * 0.03f) * (1f + splitStretchX)
          scaleY = popScale * pressScaleAnim.value * morphDockScale.value * (1f + upwardPullStretch * 0.055f) * (1f - splitStretchX * 0.5f)
          val distance = kotlin.math.hypot(dragOffsetX.value.toDouble(), dragOffsetY.value.toDouble()).toFloat()
          alpha = (1f - (distance / (dismissThresholdPx * 2.2f))).coerceIn(0.25f, 1f)
        }
        .pointerInput(isExpanded) {
          awaitEachGesture {
            val downEvent = awaitPointerEvent(PointerEventPass.Initial)
            if (downEvent.type == PointerEventType.Press && !latestIsLyricsSheetActive) {
              scope.launch {
                pressScaleAnim.animateTo(
                  targetValue = if (isExpanded) 0.985f else 0.935f,
                  animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessHigh)
                )
              }
              while (true) {
                val ev = awaitPointerEvent(PointerEventPass.Initial)
                if (ev.type == PointerEventType.Release ||
                  ev.type == PointerEventType.Exit ||
                  ev.changes.none { it.pressed }
                ) {
                  scope.launch {
                    pressScaleAnim.animateTo(
                      targetValue = 1f,
                      animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                      )
                    )
                  }
                  break
                }
              }
            }
          }
        }
        .pointerInput(Unit) {
          val touchSlop = viewConfiguration.touchSlop
          awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val velocityTracker = VelocityTracker()
            velocityTracker.addPosition(down.uptimeMillis, down.position)

            var totalDx = 0f
            var totalDy = 0f
            // 0 = undecided, 1 = horizontal capsule swipe, 2 = upward dismiss swipe, -1 = yielded to child/scroll
            var gestureMode = 0
            var lastUpChange: androidx.compose.ui.input.pointer.PointerInputChange? = null

            while (true) {
              val event = awaitPointerEvent(PointerEventPass.Initial)
              val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull() ?: break
              if (!change.pressed) {
                lastUpChange = change
                if (gestureMode == 1 || gestureMode == 2) {
                  change.consume()
                }
                break
              }

              if (horizontalControlTracker.isActive()) {
                gestureMode = -1
                continue
              }

              val delta = change.position - change.previousPosition
              totalDx += delta.x
              totalDy += delta.y
              velocityTracker.addPosition(change.uptimeMillis, change.position)

              if (gestureMode == 0) {
                val absX = abs(totalDx)
                val absY = abs(totalDy)
                if (absX > touchSlop || absY > touchSlop) {
                  val allowVerticalDismissHere = latestEnableVerticalDismiss &&
                    (!latestIsExpanded || (!latestExpandedBodyCanScroll && !latestIsLyricsSheetActive))
                  val horizRatio = if (latestIsLyricsSheetActive) 1.85f else 1.05f
                  gestureMode = when {
                    absX >= absY * horizRatio && absX > touchSlop -> 1
                    allowVerticalDismissHere && totalDy < -touchSlop && absY > absX -> 2
                    else -> -1
                  }
                }
              }

              when (gestureMode) {
                1 -> {
                  change.consume()
                  val clampedDragX = if (latestSettings.enableSwipeTabSwitch) {
                    totalDx.coerceIn(-tabSwipeThresholdPx * 2.2f, tabSwipeThresholdPx * 2.2f)
                  } else {
                    totalDx
                  }
                  scope.launch {
                    dragOffsetX.snapTo(clampedDragX)
                  }
                }
                2 -> {
                  change.consume()
                  scope.launch {
                    dragOffsetY.snapTo(totalDy.coerceAtMost(25f))
                  }
                }
              }
            }

            if (horizontalControlTracker.isActive()) {
              if (dragOffsetX.value != 0f || dragOffsetY.value != 0f) {
                scope.launch {
                  launch { dragOffsetX.animateTo(0f, spring(dampingRatio = Spring.DampingRatioLowBouncy)) }
                  launch { dragOffsetY.animateTo(0f, spring(dampingRatio = Spring.DampingRatioLowBouncy)) }
                }
              }
              return@awaitEachGesture
            }

            val velocity = runCatching { velocityTracker.calculateVelocity() }.getOrNull()
            val vx = velocity?.x ?: 0f
            val vy = velocity?.y ?: 0f
            val effectiveSwipeUpPx = if (latestIsExpanded) swipeUpThresholdPx else miniSwipeUpThresholdPx
            val effectiveHorizontal = gestureMode == 1 || (gestureMode == 0 && abs(totalDx) >= tabSwipeThresholdPx && abs(totalDx) >= abs(totalDy))

            if (effectiveHorizontal) {
              if (latestSettings.enableSwipeTabSwitch) {
                val passedDistance = abs(totalDx) >= tabSwipeThresholdPx
                val passedVelocityFling = abs(vx) >= swipeFlingVelocityPx && abs(totalDx) >= touchSlop
                if (passedDistance || passedVelocityFling) {
                  lastUpChange?.consume()
                  latestTriggerHaptic()
                  val step = if (latestIsRtl) {
                    if (totalDx > 0f) 1 else -1
                  } else {
                    if (totalDx < 0f) 1 else -1
                  }
                  latestSwitchCardBySwipe(step)
                  scope.launch {
                    launch { dragOffsetX.animateTo(0f, spring(dampingRatio = Spring.DampingRatioLowBouncy)) }
                    launch { dragOffsetY.animateTo(0f, spring(dampingRatio = Spring.DampingRatioLowBouncy)) }
                    launch {
                      pressScaleAnim.snapTo(1.045f)
                      pressScaleAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                          dampingRatio = Spring.DampingRatioMediumBouncy,
                          stiffness = Spring.StiffnessMedium
                        )
                      )
                    }
                  }
                } else {
                  scope.launch {
                    launch { dragOffsetX.animateTo(0f, spring(dampingRatio = Spring.DampingRatioLowBouncy)) }
                    launch { dragOffsetY.animateTo(0f, spring(dampingRatio = Spring.DampingRatioLowBouncy)) }
                  }
                }
              } else {
                val swipedRight = totalDx > dismissThresholdPx || (vx > swipeFlingVelocityPx && totalDx > touchSlop)
                val swipedLeft = totalDx < -dismissThresholdPx || (vx < -swipeFlingVelocityPx && totalDx < -touchSlop)
                if (swipedRight || swipedLeft) {
                  latestTriggerHaptic()
                  scope.launch {
                    val targetX = if (swipedRight) totalDx + 600f else totalDx - 600f
                    launch { dragOffsetX.animateTo(targetX, spring(stiffness = Spring.StiffnessMedium)) }
                    launch { dragOffsetY.animateTo(totalDy, spring(stiffness = Spring.StiffnessMedium)) }
                    delay(90)
                    latestOnDismiss()
                    dragOffsetX.snapTo(0f)
                    dragOffsetY.snapTo(0f)
                  }
                } else {
                  scope.launch {
                    launch { dragOffsetX.animateTo(0f, spring(dampingRatio = Spring.DampingRatioLowBouncy)) }
                    launch { dragOffsetY.animateTo(0f, spring(dampingRatio = Spring.DampingRatioLowBouncy)) }
                  }
                }
              }
            } else if (gestureMode == 2) {
              val swipedUp = totalDy < -effectiveSwipeUpPx || (vy < -swipeFlingVelocityPx && totalDy < -touchSlop)
              if (swipedUp) {
                latestTriggerHaptic()
                scope.launch {
                  launch { dragOffsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMedium)) }
                  launch { dragOffsetY.animateTo(totalDy - 240f, spring(stiffness = Spring.StiffnessMedium)) }
                  delay(90)
                  latestOnDismiss()
                  dragOffsetX.snapTo(0f)
                  dragOffsetY.snapTo(0f)
                }
              } else {
                scope.launch {
                  launch { dragOffsetX.animateTo(0f, spring(dampingRatio = Spring.DampingRatioLowBouncy)) }
                  launch { dragOffsetY.animateTo(0f, spring(dampingRatio = Spring.DampingRatioLowBouncy)) }
                }
              }
            } else if (dragOffsetX.value != 0f || dragOffsetY.value != 0f) {
              scope.launch {
                launch { dragOffsetX.animateTo(0f, spring(dampingRatio = Spring.DampingRatioLowBouncy)) }
                launch { dragOffsetY.animateTo(0f, spring(dampingRatio = Spring.DampingRatioLowBouncy)) }
              }
            }
          }
        }
        .width(animatedWidth)
        .height(animatedHeight)
        .clip(RoundedCornerShape(animatedCornerRadius))
        .background(glassBaseFill)
        .background(
          Brush.verticalGradient(
            colors = listOf(
              Color.White.copy(
                alpha = when {
                  !settings.capsuleTransparent && effectiveCapsuleStyle in 6..10 -> 0.08f
                  !settings.capsuleTransparent -> 0.04f
                  effectiveCapsuleStyle == 4 -> if (isExpanded) 0.18f else 0.24f
                  effectiveCapsuleStyle == 3 && !isExpanded -> 0.20f
                  effectiveCapsuleStyle == 3 && isExpanded -> 0.14f
                  isMinimalStyle -> 0.08f
                  isExpanded -> 0.09f
                  else -> 0.13f
                }
              ),
              Color.Transparent,
              when (effectiveCapsuleStyle) {
                6 -> Color(0xFFD4193C).copy(alpha = if (settings.capsuleTransparent) 0.14f else 0.09f)
                7 -> Color(0xFF8FCF6A).copy(alpha = if (settings.capsuleTransparent) 0.13f else 0.08f)
                8 -> Color(0xFF9671F6).copy(alpha = if (settings.capsuleTransparent) 0.15f else 0.09f)
                9 -> Color(0xFF34DCC7).copy(alpha = if (settings.capsuleTransparent) 0.14f else 0.08f)
                10 -> Color(0xFF5BAFF9).copy(alpha = if (settings.capsuleTransparent) 0.14f else 0.09f)
                else -> activityGlowColor.copy(
                  alpha = when {
                    !settings.capsuleTransparent -> 0.02f
                    isMinimalStyle -> 0.03f
                    effectiveCapsuleStyle in listOf(3, 5) -> 0.10f
                    else -> 0.06f
                  }
                )
              }
            )
          )
        )
        .drawBehind {
          if (size.width <= 2f || size.height <= 2f) return@drawBehind
          val auraCycle = auraCycleState.value
          val pulseGlow = pulseGlowState.value
          if (!isMinimalStyle || morphDockFlash.value > 0.01f) {
            val haloAlpha = (if (isActivelyVibrant) 0.15f + 0.11f * pulseGlow else 0.04f + 0.03f * pulseGlow) * capsuleAlpha +
              (0.24f * morphDockFlash.value)
            val driftX = if (isExpanded) 0.24f else 0.20f + 0.12f * sin((auraCycle * 2f * PI).toFloat())
            val haloRadius = maxOf(size.width * 0.62f, size.height * 1.45f, 1f)
            drawRect(
              brush = Brush.radialGradient(
                colors = listOf(
                  activityGlowColor.copy(alpha = haloAlpha.coerceIn(0f, 0.48f)),
                  Color.Transparent
                ),
                center = Offset(size.width * driftX, size.height * 0.48f),
                radius = haloRadius
              )
            )
            if (isActivelyVibrant && settings.capsuleTransparent) {
              val sweepStartX = (auraCycle * (size.width + size.height * 2f)) - size.height
              drawRect(
                brush = Brush.linearGradient(
                  colors = listOf(
                    Color.Transparent,
                    Color.White.copy(alpha = 0.055f * capsuleAlpha),
                    Color.Transparent
                  ),
                  start = Offset(sweepStartX, 0f),
                  end = Offset(sweepStartX + size.height * 1.15f, size.height)
                )
              )
            }
          }

          // Feature #6: Atmospheric Weather rim shimmer (Rain streaks / Storm pulse / Snow glints)
          if (displayedActivityCard == IslandActiveCard.WEATHER && settings.enableDynamicEdgeGlow) {
            val wCode = weatherState.weatherCode
            val isRain = wCode in 51..67 || wCode in 80..82
            val isStorm = wCode in 95..99
            val isSnow = wCode in 71..77 || wCode in 85..86
            when {
              isStorm -> {
                val flashAlpha = (0.12f + 0.24f * pulseGlow).coerceIn(0f, 0.42f)
                drawRect(
                  brush = Brush.horizontalGradient(
                    colors = listOf(
                      Color(0xFFA78BFA).copy(alpha = flashAlpha),
                      Color(0xFFFBBF24).copy(alpha = flashAlpha * 0.55f),
                      Color(0xFFA78BFA).copy(alpha = flashAlpha)
                    )
                  )
                )
              }
              isRain -> {
                for (drop in 0 until 7) {
                  val t = ((auraCycle + drop * 0.17f) % 1f)
                  val startX = (drop + 0.5f) * (size.width / 7f)
                  val startY = t * (size.height + 16f) - 12f
                  drawLine(
                    color = Color(0xFF38BDF8).copy(alpha = 0.38f * sin(t * PI).toFloat()),
                    start = Offset(startX, startY),
                    end = Offset(startX - 4.dp.toPx(), startY + 9.dp.toPx()),
                    strokeWidth = 1.4.dp.toPx(),
                    cap = StrokeCap.Round
                  )
                }
              }
              isSnow -> {
                for (flake in 0 until 8) {
                  val t = ((auraCycle + flake * 0.14f) % 1f)
                  val cx = ((flake + 0.5f) / 8f) * size.width + sin((t * 2f * PI).toFloat()) * 4.dp.toPx()
                  val cy = t * size.height
                  drawCircle(
                    color = Color(0xFFE0F2FE).copy(alpha = 0.45f * sin(t * PI).toFloat()),
                    radius = (1.6f + (flake % 2) * 0.8f).dp.toPx(),
                    center = Offset(cx, cy)
                  )
                }
              }
            }
          }

          // Feature #8: Tilt-Reactive Gyro Specular Glass Shimmer
          if (hasGyroscope && settings.enableTiltGyroShimmer && !isMinimalStyle && size.width > 0f && size.height > 0f) {
            drawTiltGyroSpecular(
              tilt = tiltOffset,
              accentColor = activityGlowColor,
              capsuleAlpha = capsuleAlpha,
              isExpanded = isExpanded
            )
          }

          // Feature #9: Turbo Charging Surge Wave & Rising Energy Sparks
          if (displayedActivityCard == IslandActiveCard.BATTERY && batteryState.isCharging && settings.enableTurboChargeSurge) {
            drawTurboChargingSurge(
              phase = auraCycle,
              chargeTierIndex = batteryState.chargeTierIndex,
              primaryColor = activityGlowColor,
              secondaryColor = if (batteryState.chargeTierIndex >= 2) Color(0xFF00E676) else Color(0xFF00E5FF),
              isExpanded = isExpanded
            )
          }

          // Feature #4: Goal Celebration Burst shockwaves & golden-emerald confetti sparks
          val burstT = goalBurstAnim.value
          if (burstT > 0.005f) {
            val env = sin(burstT * PI).toFloat()
            val cX = size.width / 2f
            val cY = size.height / 2f
            // Expanding twin shockwave halos
            for (wave in 0..1) {
              val wT = ((burstT - wave * 0.18f) / 0.82f).coerceIn(0f, 1f)
              if (wT > 0f) {
                val r = ((size.width * 0.58f) * wT).coerceAtLeast(0f)
                drawCircle(
                  color = (if (wave == 0) Color(0xFFFFD60A) else Color(0xFF10B981)).copy(alpha = (1f - wT) * 0.52f),
                  radius = r,
                  center = Offset(cX, cY),
                  style = Stroke(width = (3.2f - 2f * wT).dp.toPx().coerceAtLeast(1f))
                )
              }
            }
            // 12 confetti burst sparks inside capsule perimeter
            for (i in 0 until 12) {
              val ang = (i * (2.0 * PI / 12.0)) + (burstT * 0.65)
              val distX = (size.width * 0.46f) * burstT * cos(ang).toFloat()
              val distY = (size.height * 0.42f) * burstT * sin(ang).toFloat()
              val sparkColor = when (i % 3) {
                0 -> Color(0xFFFFD60A)
                1 -> Color(0xFF10B981)
                else -> Color.White
              }
              clampCanvasParticleOffset(cX + distX, cY + distY, size.width, size.height, padX = 4f, padY = 4f)?.let { pt ->
                drawCircle(
                  color = sparkColor.copy(alpha = (0.92f * env).coerceIn(0f, 1f)),
                  radius = (2.8f - (i % 2) * 0.9f).dp.toPx(),
                  center = pt
                )
              }
            }
          }
        }
        .drawWithContent {
          drawContent()
          if (size.width <= 2f || size.height <= 2f) return@drawWithContent
          val borderStrokePx = (if (effectiveCapsuleStyle in listOf(1, 3, 4, 5, 6, 7, 8, 9, 10) || settings.auraAnimationIndex in 1..4) 1.35.dp else 1.1.dp).toPx()
          val inset = borderStrokePx * 0.5f
          val cornerPx = animatedCornerRadius.toPx().coerceAtMost(size.minDimension * 0.5f)
          val borderBrush = buildAnimatedCapsuleBorderBrush(
            styleIndex = effectiveCapsuleStyle,
            auraAnimationIndex = settings.auraAnimationIndex,
            auraCycle = auraCycleState.value,
            pulseGlow = pulseGlowState.value,
            accentColor = activityGlowColor,
            isExpanded = isExpanded
          )
          drawRoundRect(
            brush = borderBrush,
            topLeft = Offset(inset, inset),
            size = Size((size.width - borderStrokePx).coerceAtLeast(1f), (size.height - borderStrokePx).coerceAtLeast(1f)),
            cornerRadius = CornerRadius(cornerPx, cornerPx),
            style = Stroke(width = borderStrokePx)
          )
        }
        .clickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = null,
          onClick = {
            if (!isExpanded && abs(dragOffsetX.value) < 8f && abs(dragOffsetY.value) < 8f) {
              scope.launch {
                dragOffsetX.snapTo(0f)
                dragOffsetY.snapTo(0f)
              }
              triggerHaptic()
              onModeChange(CapsuleMode.EXPANDED)
            }
          }
        ),
      color = Color.Transparent,
      shape = RoundedCornerShape(animatedCornerRadius)
    ) {
      AnimatedContent(
        targetState = isExpanded,
        contentAlignment = Alignment.TopCenter,
        transitionSpec = {
          val spec = if (targetState) {
            (fadeIn(tween(190, delayMillis = 45, easing = FastOutSlowInEasing)) +
              scaleIn(initialScale = 0.96f, animationSpec = tween(210, delayMillis = 30, easing = FastOutSlowInEasing)))
              .togetherWith(fadeOut(tween(90, easing = FastOutSlowInEasing)))
          } else {
            fadeIn(tween(145, delayMillis = 35, easing = FastOutSlowInEasing))
              .togetherWith(fadeOut(tween(90, easing = FastOutSlowInEasing)))
          }
          spec.using(SizeTransform(clip = true))
        },
        label = "capsule_morphing_content"
      ) { expanded ->
        if (expanded) {
          Box(
            modifier = Modifier
              .fillMaxSize()
              .clipToBounds(),
            contentAlignment = Alignment.TopCenter
          ) {
            Box(
              modifier = Modifier
                .requiredWidth(expandedTargetWidth)
                .requiredHeight(expandedTargetHeight)
            ) {
              ExpandedDynamicContent(
                trackInfo = trackInfo,
                settings = settings,
                accentColor = accentColor,
                activeCard = expandedActiveTab,
                batteryState = batteryState,
                callState = callState,
                timerState = timerState,
                sleepTimerState = sleepTimerState,
                nextAlarmState = nextAlarmState,
                notifEvent = notifEvent,
                bluetooth = bluetooth,
                flashlight = flashlight,
                ringer = ringer,
                currentSoundMode = currentSoundMode,
                downloadState = downloadState,
                navigationState = navigationState,
                privacyState = privacyState,
                networkState = networkState,
                volumeState = volumeState,
                weatherState = weatherState,
                stepsState = stepsState,
                compassState = compassState,
                focusState = focusState,
                deliveryState = deliveryState,
                footballState = footballState,
                prayerState = prayerState,
                isLyricsAutoHidden = isLyricsAutoHidden || shouldAutoHideLyrics,
                isLyricsSheetOpen = isLyricsSheetOpen,
                onLyricsSheetOpenChange = { isLyricsSheetOpen = it },
                onRetryLyrics = { SyncedLyricsManager.retryFetch() },
                availableTabs = availableExpandedTabs,
                tabTransitionDirection = expandedTabTransitionDir,
                horizontalControlTracker = horizontalControlTracker,
                onBodyCanScrollChange = { expandedBodyCanScroll = it },
                onTabSelected = { newTab ->
                  val curIdx = availableExpandedTabs.indexOf(expandedActiveTab)
                  val newIdx = availableExpandedTabs.indexOf(newTab)
                  if (curIdx >= 0 && newIdx >= 0 && newIdx != curIdx) {
                    expandedTabTransitionDir = if (newIdx > curIdx) 1 else -1
                  }
                  expandedActiveTab = newTab
                },
                onHaptic = triggerHaptic,
                onCollapse = {
                  triggerHaptic()
                  onModeChange(CapsuleMode.MINI)
                },
                onPlayPauseClick = {
                  triggerHaptic()
                  onPlayPauseClick()
                },
                onNextClick = {
                  triggerHaptic()
                  onNextClick()
                },
                onPrevClick = {
                  triggerHaptic()
                  onPrevClick()
                },
                onSeek = onSeek
              )
            }
          }
        } else {
          Box(
            modifier = Modifier
              .fillMaxSize()
              .clipToBounds(),
            contentAlignment = Alignment.Center
          ) {
            Box(
              modifier = Modifier
                .requiredWidth(miniTargetWidth)
                .requiredHeight(settings.capsuleHeightDp.dp),
              contentAlignment = Alignment.Center
            ) {
              MediumDynamicContent(
                trackInfo = trackInfo,
                settings = settings,
                accentColor = accentColor,
                primaryCard = primaryMiniCard,
                batteryState = batteryState,
                callState = callState,
                timerState = timerState,
                sleepTimerState = sleepTimerState,
                notifEvent = notifEvent,
                bluetooth = bluetooth,
                flashlight = flashlight,
                ringer = ringer,
                downloadState = downloadState,
                navigationState = navigationState,
                privacyState = privacyState,
                networkState = networkState,
                volumeState = volumeState,
                weatherState = weatherState,
                stepsState = stepsState,
                compassState = compassState,
                focusState = focusState,
                deliveryState = deliveryState,
                footballState = footballState,
                prayerState = prayerState,
                isPostCollapseMusicHold = isPostCollapseMusicHold
              )
            }
          }
        }
      }
    }

    // Feature #5 + #7: Detached Secondary Circular Pill with Viscous Liquid Metaball Split & Magnetic Drag-Snap Physics
    val showSecondarySlot by remember(isExpanded, settings.enableDualCapsule, hasSecondaryPill) {
      derivedStateOf { !isExpanded && settings.enableDualCapsule && (hasSecondaryPill || splitProgress.value > 0.01f) }
    }
    if (showSecondarySlot) {
      activeDisplaySecondaryCard?.let { secCard ->
        val secZIndex by remember { derivedStateOf { if (splitProgress.value < 0.24f) 0f else 2f } }
        SecondaryMiniPill(
          card = secCard,
          trackInfo = trackInfo,
          timerState = timerState,
          downloadState = downloadState,
          privacyState = privacyState,
          weatherState = weatherState,
          batteryState = batteryState,
          prayerState = prayerState,
          accentColor = accentColor,
          capsuleStyleIndex = effectiveCapsuleStyle,
          fillColor = glassBaseFill,
          isTransparent = settings.capsuleTransparent,
          sizeDp = secSizeDp,
          modifier = Modifier
            .zIndex(secZIndex)
            .graphicsLayer {
              val pSplit = splitProgress.value
              val awaySign = if (layoutDir == LayoutDirection.Rtl) -1f else 1f
              val shiftAwayPx = computeShiftAwayPx(gapDp.toPx(), secSizeDp.toPx(), pSplit)
              val magPullFraction = if (settings.enableMagneticDualPhysics) {
                computeMagneticTetherFraction(magneticDragX.value, magneticSnapThresholdPx).coerceAtMost(1f)
              } else {
                0f
              }
              translationX = awaySign * shiftAwayPx + magneticDragX.value
              val baseScale = (0.64f + 0.36f * (pSplit / 0.55f).coerceIn(0f, 1f))
              val sq = dropletSquish.value
              val magScaleBoost = 1f + magPullFraction * 0.09f
              scaleX = baseScale * (1f + sq) * magScaleBoost
              scaleY = baseScale * (1f - sq * 0.65f) * magScaleBoost
              alpha = ((pSplit - 0.02f) / 0.16f).coerceIn(0f, 1f)
            }
            .then(
              if (hasSecondaryPill && settings.enableMagneticDualPhysics) {
                Modifier.pointerInput(secCard, magneticSnapThresholdPx) {
                  detectHorizontalDragGestures(
                    onHorizontalDrag = { change, dragAmount ->
                      change.consume()
                      scope.launch {
                        val maxPull = magneticSnapThresholdPx * 1.6f
                        magneticDragX.snapTo((magneticDragX.value + dragAmount).coerceIn(-maxPull, maxPull))
                      }
                    },
                    onDragEnd = {
                      val dragVal = magneticDragX.value
                      if (shouldSnapMagneticDualSwitch(dragVal, magneticSnapThresholdPx)) {
                        latestTriggerHaptic()
                        IslandStateManager.selectCard(secCard)
                        scope.launch {
                          morphDockScale.snapTo(1.09f)
                          morphDockScale.animateTo(
                            targetValue = 1f,
                            animationSpec = spring(dampingRatio = 0.44f, stiffness = Spring.StiffnessMedium)
                          )
                        }
                      }
                      scope.launch {
                        magneticDragX.animateTo(
                          targetValue = 0f,
                          animationSpec = spring(dampingRatio = 0.46f, stiffness = Spring.StiffnessMediumLow)
                        )
                      }
                    },
                    onDragCancel = {
                      scope.launch {
                        magneticDragX.animateTo(
                          targetValue = 0f,
                          animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium)
                        )
                      }
                    }
                  )
                }
              } else {
                Modifier
              }
            ),
          onClick = {
            if (hasSecondaryPill) {
              triggerHaptic()
              IslandStateManager.selectCard(secCard)
            }
          }
        )
      }
    }
  }
  }
}

@Composable
private fun SecondaryMiniPill(
  card: IslandActiveCard,
  trackInfo: MediaTrackInfo?,
  timerState: TimerState,
  downloadState: DownloadState,
  privacyState: PrivacyState,
  weatherState: WeatherState,
  batteryState: BatteryState,
  prayerState: PrayerTimesState,
  accentColor: Color,
  capsuleStyleIndex: Int,
  fillColor: Color,
  isTransparent: Boolean,
  sizeDp: Dp,
  modifier: Modifier = Modifier,
  onClick: () -> Unit
) {
  val isGlass = capsuleStyleIndex == 3
  val pillGlowColor = resolveActivityGlowColor(
    card = card,
    accentColor = accentColor,
    weatherIsWarning = weatherState.isWarning,
    privacyIsAudio = privacyState.isMicInUse || privacyState.isVoiceRecorderActive,
    volumeIsMuted = false,
    batteryLevel = batteryState.percentage,
    batteryCharging = batteryState.isCharging,
    batteryTierIndex = batteryState.chargeTierIndex,
    prayerIsPreAdhan = prayerState.isPreAdhanAlert,
    weatherCode = weatherState.weatherCode
  )
  Box(
    modifier = modifier
      .testTag("secondary_capsule_pill")
      .size(sizeDp)
      .clip(CircleShape)
      .background(fillColor)
      .background(
        Brush.verticalGradient(
          listOf(
            Color(0xFFFFF5E4).copy(alpha = if (!isTransparent) 0.04f else if (isGlass || capsuleStyleIndex == 4) 0.18f else 0.12f),
            Color.Transparent,
            pillGlowColor.copy(alpha = if (!isTransparent) 0.02f else 0.08f)
          )
        )
      )
      .border(
        width = if (capsuleStyleIndex in listOf(1, 3, 4, 5, 6, 7, 8, 9, 10)) 1.35.dp else 1.1.dp,
        brush = when (capsuleStyleIndex) {
          1 -> Brush.linearGradient(listOf(pillGlowColor, ObsidianPrimary, ObsidianSecondary))
          2 -> Brush.verticalGradient(listOf(Color(0xFFFFF4E0).copy(alpha = 0.22f), pillGlowColor.copy(alpha = 0.26f)))
          3 -> Brush.linearGradient(
            listOf(Color(0xFFFFF4E0).copy(alpha = 0.68f), pillGlowColor.copy(alpha = 0.36f), Color(0xFFFFF4E0).copy(alpha = 0.38f))
          )
          4 -> Brush.linearGradient(
            listOf(Color(0xFFF8FAFC).copy(alpha = 0.85f), Color(0xFF64748B).copy(alpha = 0.45f), Color(0xFFE2E8F0).copy(alpha = 0.78f))
          )
          5 -> Brush.linearGradient(
            listOf(Color(0xFF00F5D4), Color(0xFFFF2D55), pillGlowColor)
          )
          6 -> Brush.linearGradient(
            listOf(Color(0xFFFFE7EA).copy(alpha = 0.85f), Color(0xFFD4193C), Color(0xFF8F001A))
          )
          7 -> Brush.linearGradient(
            listOf(Color(0xFFF3FBE6).copy(alpha = 0.85f), Color(0xFF8FCF6A), Color(0xFF2E5D2C))
          )
          8 -> Brush.linearGradient(
            listOf(Color(0xFFF5F2FF).copy(alpha = 0.85f), Color(0xFF9671F6), Color(0xFF4B2E83))
          )
          9 -> Brush.linearGradient(
            listOf(Color(0xFFE8FFFB).copy(alpha = 0.85f), Color(0xFF34DCC7), Color(0xFF007E7A))
          )
          10 -> Brush.linearGradient(
            listOf(Color(0xFFEAF6FF).copy(alpha = 0.85f), Color(0xFF5BAFF9), Color(0xFF1579E6))
          )
          else -> Brush.verticalGradient(listOf(Color(0xFFFFF4E0).copy(alpha = 0.24f), pillGlowColor.copy(alpha = 0.52f)))
        },
        shape = CircleShape
      )
      .clickable(onClick = onClick),
    contentAlignment = Alignment.Center
  ) {
    when (card) {
      IslandActiveCard.TIMER -> {
        val total = if (timerState.totalSeconds > 0) timerState.totalSeconds else timerState.remainingSeconds.coerceAtLeast(1)
        val progress = if (timerState.isStopwatch) {
          ((timerState.elapsedSeconds % 60) / 60f).coerceIn(0f, 1f)
        } else {
          (timerState.remainingSeconds.toFloat() / total.toFloat()).coerceIn(0f, 1f)
        }
        Canvas(modifier = Modifier.fillMaxSize().padding(4.dp)) {
          drawArc(
            color = Color(0xFF2C2F38),
            startAngle = -90f,
            sweepAngle = 360f,
            useCenter = false,
            style = Stroke(width = 2.5.dp.toPx())
          )
          drawArc(
            color = Color(0xFFFFB74D),
            startAngle = -90f,
            sweepAngle = 360f * progress,
            useCenter = false,
            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
          )
        }
        Icon(
          imageVector = if (timerState.isStopwatch) Icons.Default.Timer else Icons.Default.HourglassTop,
          contentDescription = "Switch to Timer",
          tint = Color(0xFFFFB74D),
          modifier = Modifier.size(17.dp)
        )
      }
      IslandActiveCard.MUSIC -> {
        if (trackInfo?.albumArt != null) {
          Image(
            bitmap = trackInfo.albumArt.asImageBitmap(),
            contentDescription = "Switch to Music",
            contentScale = ContentScale.Crop,
            modifier = Modifier
              .fillMaxSize()
              .padding(5.dp)
              .clip(CircleShape)
          )
        } else {
          MiniWaveformVisualizer(isPlaying = trackInfo?.isPlaying == true, color = accentColor, barCount = 3, width = 16.dp, height = 14.dp)
        }
      }
      IslandActiveCard.NAVIGATION -> {
        Icon(Icons.Default.Navigation, contentDescription = "Switch to Navigation", tint = Color(0xFF4285F4), modifier = Modifier.size(19.dp))
      }
      IslandActiveCard.DOWNLOAD -> {
        val frac = (downloadState.progress.toFloat() / downloadState.max.coerceAtLeast(1)).coerceIn(0f, 1f)
        Canvas(modifier = Modifier.fillMaxSize().padding(4.dp)) {
          drawArc(
            color = Color(0xFF2C2F38),
            startAngle = -90f,
            sweepAngle = 360f,
            useCenter = false,
            style = Stroke(width = 2.5.dp.toPx())
          )
          drawArc(
            color = Color(0xFF00E5FF),
            startAngle = -90f,
            sweepAngle = 360f * frac,
            useCenter = false,
            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
          )
        }
        Icon(Icons.Default.Download, contentDescription = "Switch to Download", tint = Color(0xFF00E5FF), modifier = Modifier.size(16.dp))
      }
      IslandActiveCard.FLASHLIGHT -> {
        Icon(Icons.Default.FlashlightOn, contentDescription = "Switch to Flashlight", tint = Color(0xFFFFD600), modifier = Modifier.size(19.dp))
      }
      IslandActiveCard.PRIVACY -> {
        val tint = if (privacyState.isMicInUse || privacyState.isVoiceRecorderActive) Color(0xFFFF9500) else Color(0xFF34C759)
        Icon(
          imageVector = if (privacyState.isCameraInUse && !privacyState.isMicInUse) Icons.Default.Videocam else Icons.Default.Mic,
          contentDescription = "Switch to Privacy / Recorder",
          tint = tint,
          modifier = Modifier.size(18.dp)
        )
      }
      IslandActiveCard.CALL -> {
        Icon(Icons.Default.Call, contentDescription = "Switch to Call", tint = RealmeGreen, modifier = Modifier.size(18.dp))
      }
      IslandActiveCard.SLEEP_TIMER -> {
        Icon(Icons.Default.Bedtime, contentDescription = "Switch to Sleep Timer", tint = Color(0xFF9C88FF), modifier = Modifier.size(18.dp))
      }
      IslandActiveCard.STEPS -> {
        Icon(Icons.AutoMirrored.Filled.DirectionsRun, contentDescription = "Switch to Steps", tint = RealmeGreen, modifier = Modifier.size(18.dp))
      }
      IslandActiveCard.WEATHER -> {
        val (wIcon, wColor) = weatherIconAndColor(weatherState.weatherCode, weatherState.isDay, weatherState.isWarning)
        Icon(wIcon, contentDescription = "Switch to Weather", tint = wColor, modifier = Modifier.size(18.dp))
      }
      IslandActiveCard.BLUETOOTH -> {
        Icon(Icons.Default.Headphones, contentDescription = "Switch to Bluetooth", tint = accentColor, modifier = Modifier.size(18.dp))
      }
      IslandActiveCard.COMPASS -> {
        Icon(Icons.Default.Explore, contentDescription = "Switch to Compass", tint = accentColor, modifier = Modifier.size(18.dp))
      }
      IslandActiveCard.FOCUS -> {
        Icon(Icons.Default.CenterFocusStrong, contentDescription = "Switch to Focus Timer", tint = Color(0xFFFF6E6E), modifier = Modifier.size(18.dp))
      }
      IslandActiveCard.DELIVERY -> {
        Icon(Icons.Default.DeliveryDining, contentDescription = "Switch to Delivery", tint = Color(0xFFFF9F0A), modifier = Modifier.size(18.dp))
      }
      IslandActiveCard.FOOTBALL -> {
        Icon(Icons.Default.SportsSoccer, contentDescription = "Switch to Football", tint = RealmeGreen, modifier = Modifier.size(18.dp))
      }
      IslandActiveCard.PRAYER -> {
        Icon(
          imageVector = Icons.Default.Mosque,
          contentDescription = "Switch to Prayer Times",
          tint = if (prayerState.isPreAdhanAlert) Color(0xFFFBBF24) else Color(0xFF10B981),
          modifier = Modifier.size(18.dp)
        )
      }
      IslandActiveCard.BATTERY -> {
        Icon(
          imageVector = Icons.Default.Bolt,
          contentDescription = "Switch to Charging",
          tint = if (batteryState.chargeTierIndex >= 2) Color(0xFF00E5FF) else RealmeGreen,
          modifier = Modifier.size(18.dp)
        )
      }
      else -> {
        Icon(Icons.Default.GraphicEq, contentDescription = "Switch Activity", tint = accentColor, modifier = Modifier.size(18.dp))
      }
    }
  }
}

private fun buildAnimatedCapsuleBorderBrush(
  styleIndex: Int,
  auraAnimationIndex: Int,
  auraCycle: Float,
  pulseGlow: Float,
  accentColor: Color,
  isExpanded: Boolean
): Brush {
  val angleRad = (auraCycle * 2f * PI).toFloat()
  val dx = cos(angleRad) * 260f
  val dy = sin(angleRad) * 140f

  return when (auraAnimationIndex) {
    // 1. Spinning Gold-Emerald-Coral Aura
    1 -> Brush.linearGradient(
      colors = listOf(
        ObsidianPrimary,
        ObsidianSecondary,
        ObsidianTertiary,
        accentColor,
        ObsidianPrimary
      ),
      start = Offset(180f - dx, 60f - dy),
      end = Offset(180f + dx, 60f + dy)
    )
    // 2. Breathing Pulse
    2 -> SolidColor(accentColor.copy(alpha = (0.20f + 0.72f * pulseGlow).coerceIn(0f, 1f)))
    // 3. Dual Amber/Jade Sweep
    3 -> Brush.linearGradient(
      colors = listOf(
        Color(0xFF1D1813),
        ObsidianPrimary,
        ObsidianSecondary,
        accentColor,
        Color(0xFF1D1813)
      ),
      start = Offset((auraCycle * 520f) - 180f, 0f),
      end = Offset((auraCycle * 520f) + 120f, 160f),
      tileMode = TileMode.Mirror
    )
    // 4. Reactive EQ Halo
    4 -> Brush.linearGradient(
      colors = listOf(
        accentColor.copy(alpha = 0.45f + 0.50f * pulseGlow),
        ObsidianSecondary.copy(alpha = 0.55f + 0.40f * (1f - pulseGlow)),
        ObsidianPrimary.copy(alpha = 0.45f + 0.50f * pulseGlow)
      ),
      start = Offset(0f, 0f),
      end = Offset(320f, 120f)
    )
    // 0. Static Glassmorphism Style (depends on capsuleStyleIndex)
    else -> when (styleIndex) {
      1 -> Brush.linearGradient(
        colors = listOf(accentColor, ObsidianPrimary, ObsidianSecondary)
      )
      2 -> Brush.verticalGradient(
        colors = listOf(
          Color(0xFFFFF4E0).copy(alpha = 0.24f),
          accentColor.copy(alpha = 0.28f)
        )
      )
      3 -> Brush.linearGradient(
        colors = listOf(
          Color(0xFFFFF4E0).copy(alpha = 0.72f),
          accentColor.copy(alpha = 0.40f),
          Color(0xFFFFF4E0).copy(alpha = 0.18f),
          ObsidianSecondary.copy(alpha = 0.44f)
        )
      )
      // 4. Metallic Chrome Silver
      4 -> Brush.linearGradient(
        colors = listOf(
          Color(0xFFF8FAFC).copy(alpha = 0.88f),
          Color(0xFF94A3B8).copy(alpha = 0.45f),
          Color(0xFFE2E8F0).copy(alpha = 0.85f),
          accentColor.copy(alpha = 0.42f)
        )
      )
      // 5. Dual Neon Matrix (Cyber Teal + Rose + Accent)
      5 -> Brush.linearGradient(
        colors = listOf(
          Color(0xFF00F5D4),
          Color(0xFFFF2D55),
          accentColor,
          Color(0xFF00BBF9)
        )
      )
      // 6. Crimson Velvet Pill
      6 -> Brush.linearGradient(
        colors = listOf(
          Color(0xFFFFE7EA).copy(alpha = 0.82f),
          Color(0xFFFF6B7A),
          Color(0xFFD4193C),
          Color(0xFF8F001A)
        )
      )
      // 7. Forest Moss Pill
      7 -> Brush.linearGradient(
        colors = listOf(
          Color(0xFFF3FBE6).copy(alpha = 0.82f),
          Color(0xFFC7E9A5),
          Color(0xFF8FCF6A),
          Color(0xFF5B8F43)
        )
      )
      // 8. Royal Amethyst Pill
      8 -> Brush.linearGradient(
        colors = listOf(
          Color(0xFFF5F2FF).copy(alpha = 0.85f),
          Color(0xFFBCA6FF),
          Color(0xFF9671F6),
          Color(0xFF6C44D9)
        )
      )
      // 9. Abyssal Aqua Teal Pill
      9 -> Brush.linearGradient(
        colors = listOf(
          Color(0xFFE8FFFB).copy(alpha = 0.85f),
          Color(0xFFA6F4EA),
          Color(0xFF34DCC7),
          Color(0xFF00B3A6)
        )
      )
      // 10. Cobalt Sapphire Pill
      10 -> Brush.linearGradient(
        colors = listOf(
          Color(0xFFEAF6FF).copy(alpha = 0.85f),
          Color(0xFFB9DEFF),
          Color(0xFF5BAFF9),
          Color(0xFF1579E6)
        )
      )
      else -> Brush.verticalGradient(
        colors = listOf(
          Color(0xFFFFF4E0).copy(alpha = if (isExpanded) 0.26f else 0.22f),
          accentColor.copy(alpha = if (isExpanded) 0.55f else 0.42f)
        )
      )
    }
  }
}

internal fun resolveActivityGlowColor(
  card: IslandActiveCard?,
  accentColor: Color,
  weatherIsWarning: Boolean,
  privacyIsAudio: Boolean,
  volumeIsMuted: Boolean,
  batteryLevel: Int,
  batteryCharging: Boolean,
  batteryTierIndex: Int = 0,
  prayerIsPreAdhan: Boolean = false,
  footballEventType: FootballEventType? = null,
  footballPhase: FootballMatchPhase? = null,
  volumePercent: Int = 50,
  weatherCode: Int = 0,
  enableDynamicEdgeGlow: Boolean = true
): Color = when (card) {
  IslandActiveCard.FOOTBALL -> when {
    footballEventType == FootballEventType.GOAL -> Color(0xFFFFD60A)
    footballEventType == FootballEventType.GOAL_DISALLOWED -> Color(0xFFFF453A)
    footballEventType == FootballEventType.KICKOFF_SOON -> ObsidianWarning
    footballEventType == FootballEventType.KICKOFF -> ObsidianSuccess
    footballEventType == FootballEventType.STOPPED || footballPhase == FootballMatchPhase.STOPPED -> ObsidianWarning
    footballEventType == FootballEventType.HALFTIME || footballPhase == FootballMatchPhase.HALFTIME -> Color(0xFF38BDF8)
    footballEventType == FootballEventType.FULL_TIME || footballPhase == FootballMatchPhase.FINISHED -> Color(0xFFFBBF24)
    else -> ObsidianSuccess
  }
  IslandActiveCard.PRAYER -> if (prayerIsPreAdhan) Color(0xFFFBBF24) else Color(0xFF10B981)
  IslandActiveCard.CALL, IslandActiveCard.STEPS -> ObsidianSuccess
  IslandActiveCard.FLASHLIGHT, IslandActiveCard.TIMER, IslandActiveCard.DELIVERY -> ObsidianWarning
  IslandActiveCard.BLUETOOTH, IslandActiveCard.SLEEP_TIMER, IslandActiveCard.COMPASS -> ObsidianSecondary
  IslandActiveCard.WEATHER -> when {
    !enableDynamicEdgeGlow -> if (weatherIsWarning) ObsidianWarning else ObsidianPrimary
    weatherCode in 95..99 -> Color(0xFFA78BFA)
    weatherCode in 51..67 || weatherCode in 80..82 -> Color(0xFF38BDF8)
    weatherCode in 71..77 || weatherCode in 85..86 -> Color(0xFFBAE6FD)
    weatherIsWarning -> Color(0xFFF97316)
    else -> ObsidianPrimary
  }
  IslandActiveCard.NAVIGATION, IslandActiveCard.DOWNLOAD, IslandActiveCard.NETWORK -> ObsidianPrimary
  IslandActiveCard.FOCUS -> ObsidianTertiary
  IslandActiveCard.PRIVACY -> if (privacyIsAudio) ObsidianWarning else ObsidianSuccess
  IslandActiveCard.VOLUME -> when {
    !enableDynamicEdgeGlow -> if (volumeIsMuted) ObsidianError else accentColor
    volumeIsMuted || volumePercent <= 0 -> Color(0xFFFF453A)
    volumePercent <= 40 -> Color(0xFF10B981)
    volumePercent <= 75 -> accentColor
    else -> Color(0xFFFF6B35)
  }
  IslandActiveCard.BATTERY -> when {
    batteryLevel <= 20 && !batteryCharging -> ObsidianError
    batteryCharging && batteryTierIndex >= 2 -> Color(0xFF00E5FF)
    else -> ObsidianSuccess
  }
  else -> accentColor
}

internal fun resolveMiniTransitionKey(
  primaryCard: IslandActiveCard?,
  trackInfo: MediaTrackInfo?,
  settings: CapsuleSettings,
  isPostCollapseMusicHold: Boolean
): String = when {
  primaryCard == IslandActiveCard.MUSIC && trackInfo != null -> "MUSIC_ACTIVE"
  primaryCard == IslandActiveCard.MUSIC -> "MUSIC_IDLE"
  primaryCard != null -> primaryCard.name
  isPostCollapseMusicHold || !settings.showWhenIdle -> "MUSIC_IDLE"
  else -> "IDLE_DOT"
}

/**
 * Collapsed / Mini Dynamic Island Content
 */
@Composable
fun MediumDynamicContent(
  trackInfo: MediaTrackInfo?,
  settings: CapsuleSettings,
  accentColor: Color,
  primaryCard: IslandActiveCard?,
  batteryState: BatteryState,
  callState: CallState,
  timerState: TimerState,
  sleepTimerState: SleepTimerState,
  notifEvent: NotificationEvent?,
  bluetooth: BluetoothState,
  flashlight: FlashlightState,
  ringer: RingerState,
  downloadState: DownloadState,
  navigationState: NavigationState,
  privacyState: PrivacyState,
  networkState: NetworkState,
  volumeState: VolumeState,
  weatherState: WeatherState,
  stepsState: StepsState,
  compassState: CompassState,
  focusState: FocusState,
  deliveryState: DeliveryState,
  footballState: FootballState,
  prayerState: PrayerTimesState = PrayerTimesState(),
  currentLyricLine: String? = null,
  isPostCollapseMusicHold: Boolean = false
) {
  val context = LocalContext.current
  val isPlaying = trackInfo?.isPlaying == true

  // Real-time position ticker so the elapsed time ("الوقت الذي ذهب") updates smoothly
  var livePos by remember(trackInfo?.lastUpdateTime, trackInfo?.currentPositionMs) {
    mutableLongStateOf(trackInfo?.getEstimatedPositionMs() ?: 0L)
  }
  LaunchedEffect(trackInfo, isPlaying) {
    while (isActive && isPlaying) {
      delay(500)
      livePos = trackInfo?.getEstimatedPositionMs() ?: 0L
    }
  }

  val miniTransitionKey = resolveMiniTransitionKey(
    primaryCard = primaryCard,
    trackInfo = trackInfo,
    settings = settings,
    isPostCollapseMusicHold = isPostCollapseMusicHold
  )

  Row(
    modifier = Modifier
      .fillMaxSize()
      .padding(horizontal = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween
  ) {
    AnimatedContent(
      targetState = miniTransitionKey,
      modifier = Modifier.weight(1f),
      transitionSpec = {
        (slideInVertically(animationSpec = tween(230)) { it / 2 } +
          fadeIn(animationSpec = tween(220)) +
          scaleIn(
            initialScale = 0.92f,
            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
          ))
          .togetherWith(
            slideOutVertically(animationSpec = tween(160)) { -it / 3 } +
              fadeOut(animationSpec = tween(145)) +
              scaleOut(targetScale = 0.94f)
          )
      },
      label = "mini_capsule_card_switch"
    ) { cardKey ->
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        when (cardKey) {
      // 0a. Live Volume Bar Alert with Dynamic Reactive Edge Glow
      IslandActiveCard.VOLUME.name -> {
        val rawFraction = (volumeState.volume.toFloat() / volumeState.maxVolume.coerceAtLeast(1)).coerceIn(0f, 1f)
        val animatedVolFraction by animateFloatAsState(
          targetValue = rawFraction,
          animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
          label = "mini_vol_fraction"
        )
        val targetVolColor = resolveActivityGlowColor(
          card = IslandActiveCard.VOLUME,
          accentColor = accentColor,
          weatherIsWarning = false,
          privacyIsAudio = false,
          volumeIsMuted = volumeState.isMuted,
          batteryLevel = 100,
          batteryCharging = false,
          volumePercent = volumeState.percent,
          enableDynamicEdgeGlow = settings.enableDynamicEdgeGlow
        )
        val volColor by animateColorAsState(
          targetValue = targetVolColor,
          animationSpec = tween(220),
          label = "mini_vol_color"
        )
        Row(
          modifier = Modifier.weight(1f),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Icon(
            imageVector = if (volumeState.isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
            contentDescription = "الصوت",
            tint = volColor,
            modifier = Modifier.size(18.dp)
          )
          Box(
            modifier = Modifier
              .weight(1f)
              .height(6.dp)
              .clip(CircleShape)
              .background(Color.White.copy(alpha = 0.16f))
          ) {
            Box(
              modifier = Modifier
                .fillMaxWidth(animatedVolFraction)
                .height(6.dp)
                .clip(CircleShape)
                .background(
                  Brush.horizontalGradient(
                    listOf(volColor.copy(alpha = 0.80f), volColor)
                  )
                )
            )
          }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = if (volumeState.isMuted) "مكتوم" else "${volumeState.percent}%",
          color = volColor,
          fontSize = 11.sp,
          fontWeight = FontWeight.ExtraBold
        )
      }

      // 0b. Network, Wi-Fi, Mobile Data, Airplane Mode & Hotspot Alerts
      IslandActiveCard.NETWORK.name -> {
        val (netIcon, netColor, netBadge) = when (networkState.type) {
          NetworkEventType.WIFI_CONNECTED -> Triple(Icons.Default.Wifi, Color(0xFF00E5FF), "Wi-Fi")
          NetworkEventType.MOBILE_DATA -> Triple(Icons.Default.SignalCellularAlt, RealmeGreen, "4G/5G")
          NetworkEventType.NO_INTERNET -> Triple(Icons.Default.WifiOff, Color(0xFFFF453A), "مقطوع")
          NetworkEventType.AIRPLANE_ON -> Triple(Icons.Default.AirplanemodeActive, Color(0xFFFF9500), "طيران")
          NetworkEventType.AIRPLANE_OFF -> Triple(Icons.Default.AirplanemodeInactive, RealmeGreen, "متاح")
          NetworkEventType.HOTSPOT_ON -> Triple(Icons.Default.WifiTethering, Color(0xFFFFB74D), "بث نشط")
          NetworkEventType.HOTSPOT_OFF -> Triple(Icons.Default.WifiTetheringOff, TextSecondary, "متوقف")
        }
        Row(
          modifier = Modifier.weight(1f),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Box(
            modifier = Modifier
              .size(28.dp)
              .clip(CircleShape)
              .background(netColor.copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center
          ) {
            Icon(
              imageVector = netIcon,
              contentDescription = networkState.title,
              tint = netColor,
              modifier = Modifier.size(16.dp)
            )
          }
          MarqueeFadingText(
            text = networkState.title.ifBlank { netBadge },
            color = TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
          )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Box(
          modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(netColor.copy(alpha = 0.2f))
            .padding(horizontal = 7.dp, vertical = 2.dp)
        ) {
          Text(
            text = netBadge,
            color = netColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold
          )
        }
      }
      // 1. Ringer / Sound Mode Alert (Ring, Vibrate, Silent, Muted DND)
      IslandActiveCard.RINGER.name -> {
        val modeColor = when (ringer.mode) {
          SoundMode.RING -> RealmeGreen
          SoundMode.VIBRATE -> Color(0xFFFFB74D)
          SoundMode.SILENT -> Color(0xFFFF9500)
          SoundMode.MUTED_DND -> Color(0xFFFF453A)
        }
        val modeIcon = when (ringer.mode) {
          SoundMode.RING -> Icons.Default.NotificationsActive
          SoundMode.VIBRATE -> Icons.Default.Vibration
          SoundMode.SILENT -> Icons.Default.NotificationsOff
          SoundMode.MUTED_DND -> Icons.Default.DoNotDisturbOn
        }
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Box(
            modifier = Modifier
              .size(28.dp)
              .clip(CircleShape)
              .background(modeColor.copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center
          ) {
            Icon(
              imageVector = modeIcon,
              contentDescription = ringer.mode.labelAr,
              tint = modeColor,
              modifier = Modifier.size(16.dp)
            )
          }
          Text(
            text = ringer.mode.labelAr,
            color = modeColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
          )
        }
        Box(
          modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(modeColor)
            .padding(horizontal = 8.dp, vertical = 2.dp)
        ) {
          Text(
            text = ringer.mode.badgeAr,
            color = Color.Black,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold
          )
        }
      }

      // 3. Flashlight ON: Yellow icon + label + direct turn off button
      IslandActiveCard.FLASHLIGHT.name -> {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Box(
            modifier = Modifier
              .size(28.dp)
              .clip(CircleShape)
              .background(Color(0xFFFFD600)),
            contentAlignment = Alignment.Center
          ) {
            Icon(
              Icons.Default.FlashlightOn,
              contentDescription = null,
              tint = Color.Black,
              modifier = Modifier.size(17.dp)
            )
          }
          Text(
            text = "المصباح مفعّل",
            color = TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
          )
        }

        Box(
          modifier = Modifier
            .clip(CircleShape)
            .background(Color(0xFF332A00))
            .clickable { IslandStateManager.turnOffFlashlight(context) }
            .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
          Text("إطفاء", color = Color(0xFFFFD600), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
        }
      }

      // 4. Call Ongoing / Incoming / Outgoing Ringing
      IslandActiveCard.CALL.name -> {
        when (callState.phase) {
          CallPhase.INCOMING_RINGING -> {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.weight(1f, fill = false)
            ) {
              Box(
                modifier = Modifier
                  .size(28.dp)
                  .clip(CircleShape)
                  .background(RealmeGreen.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
              ) {
                Icon(Icons.Default.Call, contentDescription = null, tint = RealmeGreen, modifier = Modifier.size(15.dp))
              }
              Column {
                Text("مكالمة واردة", color = Color(0xFFFF9500), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                MarqueeFadingText(
                  text = callState.callerName,
                  color = TextPrimary,
                  fontSize = 12.sp,
                  fontWeight = FontWeight.Bold
                )
              }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
              Box(
                modifier = Modifier
                  .testTag("mini_call_decline_button")
                  .size(28.dp)
                  .clip(CircleShape)
                  .background(Color(0xFFFF3B30))
                  .clickable { IslandStateManager.declineCall(context) },
                contentAlignment = Alignment.Center
              ) {
                Icon(Icons.Default.CallEnd, contentDescription = "Decline", tint = Color.White, modifier = Modifier.size(15.dp))
              }
              Box(
                modifier = Modifier
                  .testTag("mini_call_answer_button")
                  .size(28.dp)
                  .clip(CircleShape)
                  .background(Color(0xFF34C759))
                  .clickable { IslandStateManager.answerCall(context) },
                contentAlignment = Alignment.Center
              ) {
                Icon(Icons.Default.Call, contentDescription = "Answer", tint = Color.White, modifier = Modifier.size(15.dp))
              }
            }
          }

          CallPhase.OUTGOING_RINGING -> {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.weight(1f, fill = false)
            ) {
              Box(
                modifier = Modifier
                  .size(28.dp)
                  .clip(CircleShape)
                  .background(Color(0xFFFF9500).copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
              ) {
                Icon(Icons.Default.Call, contentDescription = null, tint = Color(0xFFFF9500), modifier = Modifier.size(15.dp))
              }
              Column {
                Text("جارٍ الاتصال...", color = Color(0xFFFF9500), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                MarqueeFadingText(
                  text = callState.callerName,
                  color = TextPrimary,
                  fontSize = 12.sp,
                  fontWeight = FontWeight.Bold
                )
              }
            }

            Box(
              modifier = Modifier
                .testTag("mini_call_decline_button")
                .size(26.dp)
                .clip(CircleShape)
                .background(Color(0xFFFF3B30))
                .clickable { IslandStateManager.declineCall(context) },
              contentAlignment = Alignment.Center
            ) {
              Icon(Icons.Default.CallEnd, contentDescription = "End Call", tint = Color.White, modifier = Modifier.size(14.dp))
            }
          }

          CallPhase.ONGOING -> {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.weight(1f, fill = false)
            ) {
              Box(
                modifier = Modifier
                  .size(28.dp)
                  .clip(CircleShape)
                  .background(RealmeGreen.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
              ) {
                Icon(Icons.Default.Call, contentDescription = null, tint = RealmeGreen, modifier = Modifier.size(15.dp))
              }
              MarqueeFadingText(
                text = callState.callerName,
                color = TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
              )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
              Text(callState.formatDuration(), color = RealmeGreen, fontSize = 12.sp, fontWeight = FontWeight.Bold)
              Box(
                modifier = Modifier
                  .testTag("mini_call_decline_button")
                  .size(24.dp)
                  .clip(CircleShape)
                  .background(Color(0xFFFF3B30))
                  .clickable { IslandStateManager.declineCall(context) },
                contentAlignment = Alignment.Center
              ) {
                Icon(Icons.Default.CallEnd, contentDescription = "End Call", tint = Color.White, modifier = Modifier.size(13.dp))
              }
            }
          }
        }
      }

      // 5. Xiaomi HyperOS Charging & Battery Telemetry
      IslandActiveCard.BATTERY.name -> {
        MiniXiaomiBatteryContent(
          batteryState = batteryState,
          enableTurboSurge = settings.enableTurboChargeSurge
        )
      }

      // 6. App Notification Banner
      IslandActiveCard.NOTIFICATION.name if notifEvent != null -> {
        Row(
          modifier = Modifier.weight(1f),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Icon(Icons.Default.Notifications, contentDescription = null, tint = accentColor, modifier = Modifier.size(16.dp))
          MarqueeFadingText(
            text = "${notifEvent.appName}: ${notifEvent.title}",
            color = TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
          )
        }
      }

      // 6b. Sleep Timer Active
      IslandActiveCard.SLEEP_TIMER.name -> {
        Row(
          modifier = Modifier.weight(1f),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Icon(Icons.Default.Bedtime, contentDescription = "مؤقت النوم", tint = Color(0xFFB388FF), modifier = Modifier.size(16.dp))
          Text("مؤقت النوم", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
        Text(
          text = sleepTimerState.formatRemaining(),
          color = Color(0xFFB388FF),
          fontSize = 13.sp,
          fontWeight = FontWeight.ExtraBold
        )
      }

      // 7. Timer / Stopwatch Active (Syncs automatically with Clock app or internal timer)
      IslandActiveCard.TIMER.name -> {
        Row(
          modifier = Modifier.weight(1f),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Box(
            modifier = Modifier
              .size(28.dp)
              .clip(CircleShape)
              .background(Color(0xFFFFB74D).copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center
          ) {
            Icon(
              imageVector = if (timerState.isStopwatch) Icons.Default.Timer else Icons.Default.HourglassTop,
              contentDescription = null,
              tint = Color(0xFFFFB74D),
              modifier = Modifier.size(16.dp)
            )
          }
          MarqueeFadingText(
            text = if (timerState.isRunning) timerState.title else "${timerState.title} (متوقف)",
            color = TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
          )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = timerState.formatRemaining(),
          color = if (timerState.isRunning) Color(0xFFFFB74D) else TextMuted,
          fontSize = 13.sp,
          fontWeight = FontWeight.ExtraBold
        )
      }

      // 8. Live Navigation (Google Maps / Waze, zero API)
      IslandActiveCard.NAVIGATION.name -> {
        Row(
          modifier = Modifier.weight(1f),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          if (navigationState.directionIcon != null) {
            Image(
              bitmap = navigationState.directionIcon.asImageBitmap(),
              contentDescription = "Direction",
              modifier = Modifier
                .size(26.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xFF1A3A6A))
                .padding(2.dp)
            )
          } else {
            Box(
              modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(Color(0xFF4285F4).copy(alpha = 0.22f)),
              contentAlignment = Alignment.Center
            ) {
              Icon(Icons.Default.Navigation, contentDescription = null, tint = Color(0xFF4285F4), modifier = Modifier.size(16.dp))
            }
          }
          MarqueeFadingText(
            text = navigationState.instruction,
            color = TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
          )
        }
        if (navigationState.distanceOrStreet.isNotBlank() || navigationState.etaText.isNotBlank()) {
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = navigationState.etaText.ifBlank { navigationState.distanceOrStreet },
            color = Color(0xFF66B2FF),
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1
          )
        }
      }

      // 9. Camera, Mic & Voice Recorder Privacy Indicator
      IslandActiveCard.PRIVACY.name -> {
        Row(
          modifier = Modifier.weight(1f),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Box(
            modifier = Modifier
              .size(28.dp)
              .clip(CircleShape)
              .background(
                if (privacyState.isMicInUse || privacyState.isVoiceRecorderActive)
                  Color(0xFFFF9500).copy(alpha = 0.2f)
                else
                  Color(0xFF34C759).copy(alpha = 0.2f)
              ),
            contentAlignment = Alignment.Center
          ) {
            Icon(
              imageVector = if (privacyState.isCameraInUse && !privacyState.isMicInUse && !privacyState.isVoiceRecorderActive)
                Icons.Default.Videocam else Icons.Default.Mic,
              contentDescription = null,
              tint = if (privacyState.isMicInUse || privacyState.isVoiceRecorderActive) Color(0xFFFF9500) else Color(0xFF34C759),
              modifier = Modifier.size(16.dp)
            )
          }
          MarqueeFadingText(
            text = when {
              privacyState.isVoiceRecorderActive -> privacyState.recorderTitle
              privacyState.isCameraInUse && privacyState.isMicInUse -> "الكاميرا والميكروفون نشطان"
              privacyState.isCameraInUse -> "الكاميرا قيد الاستخدام"
              else -> "الميكروفون قيد الاستخدام"
            },
            color = TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
          )
        }
        if (privacyState.isVoiceRecorderActive) {
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = privacyState.formatElapsed(),
            color = Color(0xFFFF453A),
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold
          )
        }
      }

      // 10. Real Download / Install Progress
      IslandActiveCard.DOWNLOAD.name -> {
        Row(
          modifier = Modifier.weight(1f),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Box(
            modifier = Modifier
              .size(28.dp)
              .clip(CircleShape)
              .background(Color(0xFF00E5FF).copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center
          ) {
            Icon(Icons.Default.Download, contentDescription = null, tint = Color(0xFF00E5FF), modifier = Modifier.size(16.dp))
          }
          MarqueeFadingText(
            text = downloadState.title,
            color = TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
          )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = if (downloadState.isIndeterminate) "..." else "${downloadState.percent}%",
          color = Color(0xFF00E5FF),
          fontSize = 12.sp,
          fontWeight = FontWeight.ExtraBold
        )
      }

      // 11. Bluetooth / Wired Headset Connected (with battery %)
      IslandActiveCard.BLUETOOTH.name -> {
        MiniBluetoothContent(bluetooth = bluetooth, accentColor = accentColor)
      }

      // 11b. Live Weather
      IslandActiveCard.WEATHER.name -> {
        MiniWeatherContent(weatherState = weatherState)
      }

      // 11c. Step Counter & Distance
      IslandActiveCard.STEPS.name -> {
        MiniStepsContent(stepsState = stepsState)
      }

      // 11d. Live Digital Compass
      IslandActiveCard.COMPASS.name -> {
        MiniCompassContent(compass = compassState, accentColor = accentColor)
      }

      // 11e. Pomodoro Focus Timer
      IslandActiveCard.FOCUS.name -> {
        MiniFocusContent(focus = focusState)
      }

      // 11f. Delivery Orders Tracking
      IslandActiveCard.DELIVERY.name -> {
        MiniDeliveryContent(delivery = deliveryState)
      }

      // 11g. Live Football Scores
      IslandActiveCard.FOOTBALL.name -> {
        MiniFootballContent(footballState = footballState)
      }

      // 11h. Islamic Prayer Times
      IslandActiveCard.PRAYER.name -> {
        MiniPrayerContent(
          prayerState = prayerState
        )
      }

      // 12. Music Playing (Real-time elapsed time counter + Vinyl Spin + Crossfade Ripple + Waveform)
      "MUSIC_ACTIVE" if trackInfo != null -> {
        val isVinylActive = settings.enableVinylMusicSpin
        val trackChangeKey = resolveMusicTrackChangeKey(trackInfo)
        var lastTrackKey by remember { mutableStateOf(trackChangeKey) }
        val crossfadeRipple = remember { Animatable(0f) }
        val vinylAngle = remember { Animatable(0f) }

        LaunchedEffect(trackChangeKey, isVinylActive) {
          if (isVinylActive && trackChangeKey.isNotBlank() && trackChangeKey != lastTrackKey) {
            lastTrackKey = trackChangeKey
            crossfadeRipple.snapTo(0.01f)
            crossfadeRipple.animateTo(1f, tween(durationMillis = 620, easing = FastOutSlowInEasing))
            crossfadeRipple.snapTo(0f)
          } else {
            lastTrackKey = trackChangeKey
          }
        }

        LaunchedEffect(trackInfo.isPlaying, isVinylActive) {
          if (!isVinylActive || !trackInfo.isPlaying) return@LaunchedEffect
          var lastNanos = 0L
          while (isActive) {
            val dtSec = withFrameNanos { frameNanos ->
              val delta = if (lastNanos != 0L) (frameNanos - lastNanos) / 1_000_000_000f else 0f
              lastNanos = frameNanos
              delta
            }
            if (dtSec > 0f) {
              vinylAngle.snapTo((vinylAngle.value + dtSec * 42f) % 360f)
            }
          }
        }

        Row(
          modifier = Modifier.weight(1f),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          val coverShape = if (isVinylActive) CircleShape else RoundedCornerShape(8.dp)
          Box(
            modifier = Modifier
              .size(28.dp)
              .drawBehind {
                if (isVinylActive && crossfadeRipple.value > 0.005f) {
                  drawTrackCrossfadeRipple(
                    progress = crossfadeRipple.value,
                    accentColor = accentColor
                  )
                }
              },
            contentAlignment = Alignment.Center
          ) {
            if (trackInfo.albumArt != null) {
              Image(
                bitmap = trackInfo.albumArt.asImageBitmap(),
                contentDescription = "Album Thumbnail",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                  .fillMaxSize()
                  .graphicsLayer {
                    if (isVinylActive) rotationZ = vinylAngle.value
                  }
                  .clip(coverShape)
                  .border(0.8.dp, accentColor.copy(alpha = 0.8f), coverShape)
              )
            } else {
              Box(
                modifier = Modifier
                  .fillMaxSize()
                  .graphicsLayer {
                    if (isVinylActive) rotationZ = vinylAngle.value
                  }
                  .clip(coverShape)
                  .background(accentColor.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
              ) {
                Icon(
                  imageVector = Icons.Default.MusicNote,
                  contentDescription = null,
                  tint = accentColor,
                  modifier = Modifier.size(16.dp)
                )
              }
            }
            if (isVinylActive && trackInfo.albumArt != null) {
              Box(
                modifier = Modifier
                  .size(6.dp)
                  .clip(CircleShape)
                  .background(Color(0xFF0B0D12))
                  .border(0.8.dp, accentColor.copy(alpha = 0.75f), CircleShape)
              )
            }
          }

          Column(modifier = Modifier.weight(1f)) {
            MarqueeFadingText(
              text = trackInfo.title,
              color = TextPrimary,
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold
            )
            val lyricTint = lerp(accentColor, Color.White, 0.58f)
            LiveSyncedLyricSubtitle(
              enabled = settings.enableSyncedLyrics,
              fallbackText = trackInfo.artist,
              normalColor = TextSecondary,
              lyricColor = lyricTint,
              fontSize = 10.sp
            )
          }
        }

        Spacer(modifier = Modifier.width(6.dp))

        // Real-time Elapsed Time ("الوقت الذي ذهب") + Mini Waveform
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
          Text(
            text = trackInfo.formatTime(livePos),
            color = accentColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
          )
          MiniWaveformVisualizer(
            isPlaying = trackInfo.isPlaying,
            color = if (trackInfo.isPlaying) accentColor else accentColor.copy(alpha = 0.65f),
            styleIndex = settings.visualizerStyleIndex,
            barCount = 4,
            width = 18.dp,
            height = 14.dp
          )
        }
      }

      // 12b. Mini Songs Idle / Post-collapse state before auto-hiding
      "MUSIC_IDLE", "MUSIC_ACTIVE" -> {
        Row(
          modifier = Modifier
            .weight(1f)
            .testTag("mini_songs_idle_content"),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Box(
            modifier = Modifier
              .size(28.dp)
              .clip(RoundedCornerShape(8.dp))
              .background(accentColor.copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center
          ) {
            Icon(
              imageVector = Icons.Default.MusicNote,
              contentDescription = null,
              tint = accentColor,
              modifier = Modifier.size(16.dp)
            )
          }

          Column(modifier = Modifier.weight(1f)) {
            MarqueeFadingText(
              text = trackInfo?.title?.takeIf { it.isNotBlank() } ?: "أغاني",
              color = TextPrimary,
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold
            )
            Text(
              text = trackInfo?.artist?.takeIf { it.isNotBlank() } ?: "لا توجد موسيقى قيد التشغيل",
              color = TextSecondary,
              fontSize = 10.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
        }

        Spacer(modifier = Modifier.width(6.dp))

        MiniWaveformVisualizer(
          isPlaying = false,
          color = accentColor.copy(alpha = 0.7f),
          styleIndex = settings.visualizerStyleIndex,
          barCount = 4,
          width = 18.dp,
          height = 14.dp
        )
      }

      // Living Idle Dot with subtle breathing ambient ring
      else -> {
        val idlePulseTransition = rememberInfiniteTransition(label = "idle_dot_breath")
        val idleBreath by idlePulseTransition.animateFloat(
          initialValue = 0.86f,
          targetValue = 1.18f,
          animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900),
            repeatMode = RepeatMode.Reverse
          ),
          label = "idle_breath_scale"
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.Center,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Box(
            modifier = Modifier.size(18.dp),
            contentAlignment = Alignment.Center
          ) {
            Box(
              modifier = Modifier
                .size(15.dp)
                .graphicsLayer {
                  scaleX = idleBreath
                  scaleY = idleBreath
                }
                .clip(CircleShape)
                .background(accentColor.copy(alpha = 0.14f))
            )
            Box(
              modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(Color(0xFF1F2735))
                .border(0.8.dp, accentColor.copy(alpha = 0.45f), CircleShape)
            )
          }
        }
      }
        }
      }
    }

    // Subtle iOS-style Privacy Dots when Camera or Microphone is active in background
    if (settings.enablePrivacyAlerts && primaryCard != IslandActiveCard.PRIVACY && (privacyState.isCameraInUse || privacyState.isMicInUse)) {
      Spacer(modifier = Modifier.width(6.dp))
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
      ) {
        if (privacyState.isCameraInUse) {
          Box(
            modifier = Modifier
              .size(7.dp)
              .clip(CircleShape)
              .background(Color(0xFF34C759))
          )
        }
        if (privacyState.isMicInUse || privacyState.isVoiceRecorderActive) {
          Box(
            modifier = Modifier
              .size(7.dp)
              .clip(CircleShape)
              .background(Color(0xFFFF9500))
          )
        }
      }
    }
  }
}

/**
 * Expanded Dynamic Island Content
 */
@Composable
fun ExpandedDynamicContent(
  trackInfo: MediaTrackInfo?,
  settings: CapsuleSettings,
  accentColor: Color,
  activeCard: IslandActiveCard,
  batteryState: BatteryState,
  callState: CallState,
  timerState: TimerState,
  sleepTimerState: SleepTimerState,
  nextAlarmState: NextAlarmState,
  notifEvent: NotificationEvent?,
  bluetooth: BluetoothState,
  flashlight: FlashlightState,
  ringer: RingerState,
  currentSoundMode: SoundMode,
  downloadState: DownloadState,
  navigationState: NavigationState,
  privacyState: PrivacyState,
  networkState: NetworkState,
  volumeState: VolumeState,
  weatherState: WeatherState,
  stepsState: StepsState,
  compassState: CompassState,
  focusState: FocusState,
  deliveryState: DeliveryState,
  footballState: FootballState,
  prayerState: PrayerTimesState = PrayerTimesState(),
  currentLyricLine: String? = null,
  lyricsLines: List<LyricLine> = emptyList(),
  currentLyricIndex: Int = -1,
  isLyricsSynced: Boolean = true,
  isLyricsLoading: Boolean = false,
  isLyricsAutoHidden: Boolean = false,
  isLyricsSheetOpen: Boolean = false,
  onLyricsSheetOpenChange: (Boolean) -> Unit = {},
  onRetryLyrics: () -> Unit = {},
  availableTabs: List<IslandActiveCard> = emptyList(),
  tabTransitionDirection: Int = 1,
  horizontalControlTracker: HorizontalControlGestureTracker? = null,
  onBodyCanScrollChange: (Boolean) -> Unit = {},
  onTabSelected: (IslandActiveCard) -> Unit = {},
  onHaptic: () -> Unit,
  onCollapse: () -> Unit,
  onPlayPauseClick: () -> Unit,
  onNextClick: () -> Unit,
  onPrevClick: () -> Unit,
  onSeek: (Long) -> Unit
) {
  val context = LocalContext.current
  var syncedExternalTab by remember { mutableStateOf(activeCard) }
  var currentSelectedTab by remember { mutableStateOf(activeCard) }
  var internalTransitionDir by remember { mutableIntStateOf(tabTransitionDirection) }
  var lastHandledTab by remember { mutableStateOf(activeCard) }
  var autoCollapseFromAudioSwitch by remember { mutableStateOf(false) }
  var transitionedFromRinger by remember { mutableStateOf(false) }
  var audioInteractionSeq by remember { mutableIntStateOf(0) }

  if (activeCard != syncedExternalTab) {
    syncedExternalTab = activeCard
    currentSelectedTab = activeCard
    internalTransitionDir = tabTransitionDirection
  }
  val selectTab: (IslandActiveCard) -> Unit = { target ->
    if (target != currentSelectedTab) {
      val curIdx = availableTabs.indexOf(currentSelectedTab)
      val nextIdx = availableTabs.indexOf(target)
      if (curIdx >= 0 && nextIdx >= 0 && nextIdx != curIdx) {
        internalTransitionDir = if (nextIdx > curIdx) 1 else -1
      }
      syncedExternalTab = target
      currentSelectedTab = target
      onTabSelected(target)
    }
  }

  LaunchedEffect(callState.isActive) {
    if (!callState.isActive && currentSelectedTab == IslandActiveCard.CALL) {
      selectTab(IslandActiveCard.MUSIC)
    }
  }
  LaunchedEffect(currentSelectedTab) {
    val prev = lastHandledTab
    if (prev != currentSelectedTab) {
      lastHandledTab = currentSelectedTab
      IslandStateManager.onExpandedTabSwitched(prev, currentSelectedTab, trackInfo)
      if ((currentSelectedTab == IslandActiveCard.MUSIC || currentSelectedTab == IslandActiveCard.RINGER) &&
        prev != IslandActiveCard.MUSIC &&
        prev != IslandActiveCard.RINGER
      ) {
        transitionedFromRinger = false
        autoCollapseFromAudioSwitch = true
      } else if (currentSelectedTab != IslandActiveCard.MUSIC && currentSelectedTab != IslandActiveCard.RINGER) {
        transitionedFromRinger = false
        autoCollapseFromAudioSwitch = false
      }
    }
    onTabSelected(currentSelectedTab)
  }
  LaunchedEffect(autoCollapseFromAudioSwitch, currentSelectedTab, audioInteractionSeq) {
    if (!autoCollapseFromAudioSwitch) return@LaunchedEffect
    when (currentSelectedTab) {
      IslandActiveCard.RINGER -> {
        delay(2000L)
        transitionedFromRinger = true
        selectTab(IslandActiveCard.MUSIC)
      }
      IslandActiveCard.MUSIC -> {
        val waitMs = if (transitionedFromRinger) 900L else 1600L
        delay(waitMs)
        autoCollapseFromAudioSwitch = false
        transitionedFromRinger = false
        onCollapse()
      }
      else -> {
        autoCollapseFromAudioSwitch = false
        transitionedFromRinger = false
      }
    }
  }

  val tabRowScrollState = rememberScrollState()
  val isTabRowRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
  var tabViewportWidthPx by remember { mutableIntStateOf(0) }
  var tabContentWidthPx by remember { mutableIntStateOf(0) }
  var tabMeasureSeq by remember { mutableIntStateOf(0) }
  val tabPositions = remember { mutableMapOf<IslandActiveCard, Pair<Int, Int>>() }
  LaunchedEffect(currentSelectedTab, tabViewportWidthPx, tabContentWidthPx, tabMeasureSeq, isTabRowRtl) {
    if (tabViewportWidthPx <= 0 || tabContentWidthPx <= 0) return@LaunchedEffect
    val bounds = tabPositions[currentSelectedTab] ?: return@LaunchedEffect
    val (tabX, tabW) = bounds
    val startOffset = if (isTabRowRtl) (tabContentWidthPx - (tabX + tabW)) else tabX
    val targetScroll = (startOffset + tabW / 2 - tabViewportWidthPx / 2).coerceIn(0, tabRowScrollState.maxValue)
    tabRowScrollState.animateScrollTo(targetScroll)
  }
  fun tabMeasureMod(card: IslandActiveCard): Modifier = Modifier
    .testTag("capsule_tab_${card.name.lowercase()}")
    .onGloballyPositioned { coords ->
      val newBounds = coords.positionInParent().x.toInt() to coords.size.width
      val parentW = coords.parentLayoutCoordinates?.size?.width ?: 0
      if (tabPositions[card] != newBounds || (parentW > 0 && tabContentWidthPx != parentW)) {
        tabPositions[card] = newBounds
        if (parentW > 0) tabContentWidthPx = parentW
        if (card == currentSelectedTab) {
          tabMeasureSeq++
        }
      }
    }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .padding(horizontal = 14.dp, vertical = 12.dp)
  ) {
    // Header Bar: Scrollable Activity Tabs + Immediate Collapse Button
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Row(
        modifier = Modifier
          .weight(1f)
          .onSizeChanged { tabViewportWidthPx = it.width }
          .protectHorizontalControlGesture(horizontalControlTracker)
          .horizontalScroll(tabRowScrollState),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        TabIndicator(
          icon = Icons.Default.GraphicEq,
          isSelected = currentSelectedTab == IslandActiveCard.MUSIC,
          color = accentColor,
          modifier = tabMeasureMod(IslandActiveCard.MUSIC),
          onClick = { selectTab(IslandActiveCard.MUSIC) }
        )

        if (navigationState.isActive) {
          TabIndicator(
            icon = Icons.Default.Navigation,
            isSelected = currentSelectedTab == IslandActiveCard.NAVIGATION,
            color = Color(0xFF4285F4),
            modifier = tabMeasureMod(IslandActiveCard.NAVIGATION),
            onClick = { selectTab(IslandActiveCard.NAVIGATION) }
          )
        }

        if (deliveryState.isActive) {
          TabIndicator(
            icon = Icons.Default.DeliveryDining,
            isSelected = currentSelectedTab == IslandActiveCard.DELIVERY,
            color = Color(0xFFFF9F0A),
            modifier = tabMeasureMod(IslandActiveCard.DELIVERY),
            onClick = { selectTab(IslandActiveCard.DELIVERY) }
          )
        }

        if (settings.enableFootballScores) {
          TabIndicator(
            icon = Icons.Default.SportsSoccer,
            isSelected = currentSelectedTab == IslandActiveCard.FOOTBALL,
            color = RealmeGreen,
            modifier = tabMeasureMod(IslandActiveCard.FOOTBALL),
            onClick = {
              IslandStateManager.unsuppressCard(IslandActiveCard.FOOTBALL)
              selectTab(IslandActiveCard.FOOTBALL)
            }
          )
        }

        if (settings.enablePrayerAlerts) {
          TabIndicator(
            icon = Icons.Default.Mosque,
            isSelected = currentSelectedTab == IslandActiveCard.PRAYER,
            color = if (prayerState.isPreAdhanAlert) Color(0xFFFBBF24) else Color(0xFF10B981),
            modifier = tabMeasureMod(IslandActiveCard.PRAYER),
            onClick = {
              IslandStateManager.unsuppressCard(IslandActiveCard.PRAYER)
              selectTab(IslandActiveCard.PRAYER)
            }
          )
        }

        if (batteryState.isCharging || batteryState.isAlertActive || batteryState.isLowAlert) {
          TabIndicator(
            icon = Icons.Default.Bolt,
            isSelected = currentSelectedTab == IslandActiveCard.BATTERY,
            color = if (batteryState.chargeTierIndex >= 2) Color(0xFF00E5FF) else RealmeGreen,
            modifier = tabMeasureMod(IslandActiveCard.BATTERY),
            onClick = { selectTab(IslandActiveCard.BATTERY) }
          )
        }

        if (privacyState.hasAnyActivity) {
          TabIndicator(
            icon = Icons.Default.Security,
            isSelected = currentSelectedTab == IslandActiveCard.PRIVACY,
            color = Color(0xFF34C759),
            modifier = tabMeasureMod(IslandActiveCard.PRIVACY),
            onClick = { selectTab(IslandActiveCard.PRIVACY) }
          )
        }

        if (timerState.isActive) {
          TabIndicator(
            icon = if (timerState.isStopwatch) Icons.Default.Timer else Icons.Default.HourglassTop,
            isSelected = currentSelectedTab == IslandActiveCard.TIMER,
            color = Color(0xFFFFB74D),
            modifier = tabMeasureMod(IslandActiveCard.TIMER),
            onClick = { selectTab(IslandActiveCard.TIMER) }
          )
        }

        if (downloadState.isActive) {
          TabIndicator(
            icon = Icons.Default.Download,
            isSelected = currentSelectedTab == IslandActiveCard.DOWNLOAD,
            color = Color(0xFF00E5FF),
            modifier = tabMeasureMod(IslandActiveCard.DOWNLOAD),
            onClick = { selectTab(IslandActiveCard.DOWNLOAD) }
          )
        }

        if (networkState.isActive) {
          TabIndicator(
            icon = Icons.Default.Wifi,
            isSelected = currentSelectedTab == IslandActiveCard.NETWORK,
            color = Color(0xFF00E5FF),
            modifier = tabMeasureMod(IslandActiveCard.NETWORK),
            onClick = { selectTab(IslandActiveCard.NETWORK) }
          )
        }

        if (notifEvent != null) {
          TabIndicator(
            icon = Icons.Default.Notifications,
            isSelected = currentSelectedTab == IslandActiveCard.NOTIFICATION,
            color = accentColor,
            modifier = tabMeasureMod(IslandActiveCard.NOTIFICATION),
            onClick = { selectTab(IslandActiveCard.NOTIFICATION) }
          )
        }

        if (volumeState.isActive) {
          TabIndicator(
            icon = if (volumeState.isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
            isSelected = currentSelectedTab == IslandActiveCard.VOLUME,
            color = accentColor,
            modifier = tabMeasureMod(IslandActiveCard.VOLUME),
            onClick = { selectTab(IslandActiveCard.VOLUME) }
          )
        }

        TabIndicator(
          icon = when (currentSoundMode) {
            SoundMode.RING -> Icons.AutoMirrored.Filled.VolumeUp
            SoundMode.VIBRATE -> Icons.Default.Vibration
            SoundMode.SILENT -> Icons.Default.NotificationsOff
            SoundMode.MUTED_DND -> Icons.Default.DoNotDisturbOn
          },
          isSelected = currentSelectedTab == IslandActiveCard.RINGER,
          color = Color(0xFFFF9500),
          modifier = tabMeasureMod(IslandActiveCard.RINGER),
          onClick = { selectTab(IslandActiveCard.RINGER) }
        )

        TabIndicator(
          icon = Icons.Default.Tune,
          isSelected = currentSelectedTab == IslandActiveCard.QUICK_CONTROLS,
          color = Color(0xFF64D2FF),
          modifier = tabMeasureMod(IslandActiveCard.QUICK_CONTROLS),
          onClick = { selectTab(IslandActiveCard.QUICK_CONTROLS) }
        )

        if (flashlight.isOn) {
          TabIndicator(
            icon = Icons.Default.FlashlightOn,
            isSelected = currentSelectedTab == IslandActiveCard.FLASHLIGHT,
            color = Color(0xFFFFD600),
            modifier = tabMeasureMod(IslandActiveCard.FLASHLIGHT),
            onClick = { selectTab(IslandActiveCard.FLASHLIGHT) }
          )
        }

        if (callState.isActive) {
          TabIndicator(
            icon = Icons.Default.Call,
            isSelected = currentSelectedTab == IslandActiveCard.CALL,
            color = RealmeGreen,
            modifier = tabMeasureMod(IslandActiveCard.CALL),
            onClick = { selectTab(IslandActiveCard.CALL) }
          )
        }

        if (sleepTimerState.isActive) {
          TabIndicator(
            icon = Icons.Default.Bedtime,
            isSelected = currentSelectedTab == IslandActiveCard.SLEEP_TIMER,
            color = Color(0xFF9C88FF),
            modifier = tabMeasureMod(IslandActiveCard.SLEEP_TIMER),
            onClick = { selectTab(IslandActiveCard.SLEEP_TIMER) }
          )
        }

        if (bluetooth.isConnected || bluetooth.isAlertActive) {
          TabIndicator(
            icon = Icons.Default.Headphones,
            isSelected = currentSelectedTab == IslandActiveCard.BLUETOOTH,
            color = accentColor,
            modifier = tabMeasureMod(IslandActiveCard.BLUETOOTH),
            onClick = { selectTab(IslandActiveCard.BLUETOOTH) }
          )
        }

        if (settings.enableWeatherAlerts) {
          val (wIcon, wColor) = weatherIconAndColor(weatherState.weatherCode, weatherState.isDay, weatherState.isWarning)
          TabIndicator(
            icon = wIcon,
            isSelected = currentSelectedTab == IslandActiveCard.WEATHER,
            color = wColor,
            modifier = tabMeasureMod(IslandActiveCard.WEATHER),
            onClick = {
              IslandStateManager.unsuppressCard(IslandActiveCard.WEATHER)
              selectTab(IslandActiveCard.WEATHER)
            }
          )
        }

        if (settings.enableStepsCounter) {
          TabIndicator(
            icon = Icons.AutoMirrored.Filled.DirectionsRun,
            isSelected = currentSelectedTab == IslandActiveCard.STEPS,
            color = RealmeGreen,
            modifier = tabMeasureMod(IslandActiveCard.STEPS),
            onClick = { selectTab(IslandActiveCard.STEPS) }
          )
        }

        if (settings.enableFocusTimer) {
          TabIndicator(
            icon = Icons.Default.CenterFocusStrong,
            isSelected = currentSelectedTab == IslandActiveCard.FOCUS,
            color = Color(0xFFFF6E6E),
            modifier = tabMeasureMod(IslandActiveCard.FOCUS),
            onClick = { selectTab(IslandActiveCard.FOCUS) }
          )
        }

        if (settings.enableCompass) {
          TabIndicator(
            icon = Icons.Default.Explore,
            isSelected = currentSelectedTab == IslandActiveCard.COMPASS,
            color = accentColor,
            modifier = tabMeasureMod(IslandActiveCard.COMPASS),
            onClick = { selectTab(IslandActiveCard.COMPASS) }
          )
        }
      }

      Spacer(modifier = Modifier.width(6.dp))

      // Collapse Button
      Box(
        modifier = Modifier
          .testTag("collapse_capsule_button")
          .size(30.dp)
          .clip(CircleShape)
          .background(Color.White.copy(alpha = 0.12f))
          .clickable(onClick = onCollapse),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = Icons.Rounded.KeyboardArrowUp,
          contentDescription = "Collapse Capsule",
          tint = TextPrimary,
          modifier = Modifier.size(18.dp)
        )
      }
    }

    Spacer(modifier = Modifier.height(10.dp))

    // Active Card View wrapped in bounded verticalScroll (enabled only when overflowing so upward swipes dismiss smoothly)
    val bodyScrollState = rememberScrollState()
    val canBodyScroll by remember { derivedStateOf { bodyScrollState.maxValue > 0 } }
    LaunchedEffect(canBodyScroll) {
      onBodyCanScrollChange(canBodyScroll)
    }
    Box(
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth()
        .clipToBounds()
        .verticalScroll(state = bodyScrollState, enabled = canBodyScroll)
    ) {
      AnimatedContent(
        targetState = currentSelectedTab,
        transitionSpec = {
          val visualDir = if (isTabRowRtl) -internalTransitionDir else internalTransitionDir
          (slideInHorizontally(tween(185, easing = FastOutSlowInEasing)) { w -> (w * 0.24f * visualDir).toInt() } +
            fadeIn(tween(170, easing = FastOutSlowInEasing)))
            .togetherWith(
              slideOutHorizontally(tween(145, easing = FastOutSlowInEasing)) { w -> (-w * 0.18f * visualDir).toInt() } +
                fadeOut(tween(120, easing = FastOutSlowInEasing))
            )
        },
        label = "expanded_tab_crossfade"
      ) { selectedTab ->
        when (selectedTab) {
      IslandActiveCard.NAVIGATION -> {
        ExpandedNavigationView(
          navigationState = navigationState,
          onOpenMaps = {
            IslandStateManager.openNavigationApp(context)
            onCollapse()
          },
          onStopNav = {
            IslandStateManager.stopNavigation()
            selectTab(IslandActiveCard.MUSIC)
          }
        )
      }
      IslandActiveCard.PRIVACY -> {
        ExpandedPrivacyView(
          privacyState = privacyState,
          onTogglePause = { IslandStateManager.toggleVoiceRecorderPause() },
          onStopRecorder = {
            IslandStateManager.stopVoiceRecorder()
            if (!privacyState.isCameraInUse && !privacyState.isMicInUse) {
              selectTab(IslandActiveCard.MUSIC)
            }
          },
          onOpenRecorder = {
            IslandStateManager.openSourceApp(context, privacyState.recorderPackage)
            onCollapse()
          }
        )
      }
      IslandActiveCard.NETWORK -> {
        ExpandedNetworkView(
          networkState = networkState,
          onOpenSettings = {
            try {
              val action = when (networkState.type) {
                NetworkEventType.AIRPLANE_ON, NetworkEventType.AIRPLANE_OFF -> Settings.ACTION_AIRPLANE_MODE_SETTINGS
                NetworkEventType.MOBILE_DATA -> Settings.ACTION_DATA_ROAMING_SETTINGS
                else -> Settings.ACTION_WIFI_SETTINGS
              }
              val intent = Intent(action).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
              context.startActivity(intent)
            } catch (_: Exception) {
              try {
                val fallback = Intent(Settings.ACTION_WIRELESS_SETTINGS).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                context.startActivity(fallback)
              } catch (_: Exception) {}
            }
            onCollapse()
          }
        )
      }
      IslandActiveCard.NOTIFICATION -> {
        ExpandedNotificationView(
          notifEvent = notifEvent,
          accentColor = accentColor,
          onOpenApp = {
            IslandStateManager.openActiveNotificationApp(context)
            onCollapse()
          }
        )
      }
      IslandActiveCard.VOLUME -> {
        ExpandedVolumeView(
          volumeState = volumeState,
          accentColor = accentColor,
          horizontalControlTracker = horizontalControlTracker,
          onToggleMute = {
            onHaptic()
            IslandStateManager.toggleMuteMediaFromCapsule(context, suppressBanner = true)
          },
          onSetVolume = { newVol ->
            IslandStateManager.setMediaVolumeFromCapsule(context, newVol, suppressBanner = true)
          }
        )
      }
      IslandActiveCard.QUICK_CONTROLS -> {
        ExpandedQuickControlsView(
          accentColor = accentColor,
          flashlightOn = flashlight.isOn,
          currentSoundMode = currentSoundMode,
          sleepTimerState = sleepTimerState,
          nextAlarmState = nextAlarmState,
          horizontalControlTracker = horizontalControlTracker,
          onToggleFlashlight = {
            onHaptic()
            IslandStateManager.toggleFlashlight(context)
          },
          onCycleSoundMode = {
            onHaptic()
            IslandStateManager.cycleSoundMode(context)
          },
          onStartQuickTimer = { secs, label ->
            onHaptic()
            IslandStateManager.startTimer(secs, label)
            selectTab(IslandActiveCard.TIMER)
          },
          onStartSleepTimer = { mins ->
            onHaptic()
            IslandStateManager.startSleepTimer(mins)
            selectTab(IslandActiveCard.SLEEP_TIMER)
          },
          onCancelSleepTimer = {
            onHaptic()
            IslandStateManager.cancelSleepTimer()
          },
          onOpenAlarms = {
            onHaptic()
            IslandStateManager.openAlarmApp(context)
            onCollapse()
          },
          onOpenWeather = {
            onHaptic()
            IslandStateManager.refreshWeather(context, showAlertBanner = false)
            selectTab(IslandActiveCard.WEATHER)
          },
          onOpenSteps = {
            onHaptic()
            selectTab(IslandActiveCard.STEPS)
          },
          onOpenCompass = {
            onHaptic()
            IslandStateManager.openCompassCard(context)
            selectTab(IslandActiveCard.COMPASS)
          },
          onOpenFocus = {
            onHaptic()
            selectTab(IslandActiveCard.FOCUS)
          }
        )
      }
      IslandActiveCard.SLEEP_TIMER -> {
        ExpandedSleepTimerView(
          sleepTimerState = sleepTimerState,
          onStartMinutes = { mins ->
            onHaptic()
            IslandStateManager.startSleepTimer(mins)
          },
          onCancel = {
            onHaptic()
            IslandStateManager.cancelSleepTimer()
            selectTab(IslandActiveCard.MUSIC)
          }
        )
      }
      IslandActiveCard.RINGER -> {
        ExpandedRingerView(
          currentMode = currentSoundMode,
          onSelectMode = { mode ->
            onHaptic()
            audioInteractionSeq++
            IslandStateManager.setSoundMode(context, mode)
          }
        )
      }
      IslandActiveCard.FLASHLIGHT -> {
        ExpandedFlashlightView(
          flashlight = flashlight,
          onToggle = { IslandStateManager.toggleFlashlight(context) },
          onTurnOff = {
            IslandStateManager.turnOffFlashlight(context)
            if (trackInfo?.isPlaying == true) selectTab(IslandActiveCard.MUSIC)
          }
        )
      }
      IslandActiveCard.TIMER -> {
        ExpandedTimerView(
          timerState = timerState,
          onTogglePause = { IslandStateManager.toggleTimerPause() },
          onCancel = { IslandStateManager.cancelTimer(); selectTab(IslandActiveCard.MUSIC) }
        )
      }
      IslandActiveCard.DOWNLOAD -> {
        ExpandedDownloadView(
          downloadState = downloadState,
          onOpenApp = {
            IslandStateManager.openDownloadApp(context)
            onCollapse()
          },
          onDismiss = {
            IslandStateManager.clearDownloadProgress()
            selectTab(IslandActiveCard.MUSIC)
          }
        )
      }
      IslandActiveCard.BATTERY -> {
        ExpandedXiaomiBatteryView(
          batteryState = batteryState,
          enableTurboSurge = settings.enableTurboChargeSurge
        )
      }
      IslandActiveCard.CALL -> {
        ExpandedCallView(
          callState = callState,
          onAnswer = { IslandStateManager.answerCall(context) },
          onDecline = { IslandStateManager.declineCall(context); selectTab(IslandActiveCard.MUSIC) }
        )
      }
      IslandActiveCard.BLUETOOTH -> {
        ExpandedBluetoothView(
          bluetooth = bluetooth,
          accentColor = accentColor,
          context = context,
          onOpenSettings = onCollapse
        )
      }
      IslandActiveCard.WEATHER -> {
        ExpandedWeatherView(
          weatherState = weatherState,
          onRefresh = {
            onHaptic()
            IslandStateManager.refreshWeather(context, showAlertBanner = false)
          }
        )
      }
      IslandActiveCard.STEPS -> {
        ExpandedStepsView(
          stepsState = stepsState,
          onCycleGoal = {
            onHaptic()
            IslandStateManager.cycleStepsGoal()
          },
          onTogglePause = {
            onHaptic()
            IslandStateManager.toggleStepsPause()
          },
          onResetToday = {
            onHaptic()
            IslandStateManager.resetTodaySteps()
          }
        )
      }
      IslandActiveCard.COMPASS -> {
        ExpandedCompassView(
          compass = compassState,
          accentColor = accentColor,
          onStopCompass = {
            onHaptic()
            IslandStateManager.stopCompassCard()
            selectTab(IslandActiveCard.MUSIC)
          }
        )
      }
      IslandActiveCard.FOCUS -> {
        ExpandedFocusView(
          focus = focusState,
          onTogglePause = {
            onHaptic()
            IslandStateManager.toggleFocusPause()
          },
          onStartFocus = { mins, isBreak ->
            onHaptic()
            IslandStateManager.startFocusSession(mins, isBreak)
          },
          onCancel = {
            onHaptic()
            IslandStateManager.cancelFocusSession()
            selectTab(IslandActiveCard.MUSIC)
          }
        )
      }
      IslandActiveCard.DELIVERY -> {
        ExpandedDeliveryView(
          delivery = deliveryState,
          onOpenApp = {
            onHaptic()
            IslandStateManager.openDeliveryApp(context)
            onCollapse()
          },
          onDismiss = {
            onHaptic()
            IslandStateManager.stopDeliveryTracking()
            selectTab(IslandActiveCard.MUSIC)
          }
        )
      }
      IslandActiveCard.FOOTBALL -> {
        ExpandedFootballView(
          footballState = footballState,
          onPrevMatch = {
            onHaptic()
            IslandStateManager.cycleFootballMatch(-1)
          },
          onNextMatch = {
            onHaptic()
            IslandStateManager.cycleFootballMatch(1)
          },
          onRefresh = {
            onHaptic()
            IslandStateManager.refreshFootballScores(context, showAlertBanner = false, forceRefresh = true)
          },
          onSelectLeague = { leagueCode ->
            onHaptic()
            IslandStateManager.selectFootballLeague(context, leagueCode)
          },
          horizontalControlTracker = horizontalControlTracker
        )
      }
      IslandActiveCard.PRAYER -> {
        ExpandedPrayerView(
          prayerState = prayerState,
          onRefresh = {
            onHaptic()
            IslandStateManager.refreshPrayerTimes(context, showAlertBanner = false)
          },
          onOpenQibla = {
            onHaptic()
            IslandStateManager.openCompassCard(context)
            selectTab(IslandActiveCard.COMPASS)
          }
        )
      }
          else -> {
            ExpandedMusicView(
              trackInfo = trackInfo,
              accentColor = accentColor,
              enableVinylSpin = settings.enableVinylMusicSpin,
              currentLyricLine = if (settings.enableSyncedLyrics && !isLyricsAutoHidden) currentLyricLine else null,
              lyricsLines = lyricsLines,
              currentLyricIndex = currentLyricIndex,
              enableSyncedLyrics = settings.enableSyncedLyrics,
              isLyricsSynced = isLyricsSynced,
              isLyricsLoading = isLyricsLoading,
              isLyricsAutoHidden = isLyricsAutoHidden,
              isLyricsSheetOpen = isLyricsSheetOpen,
              onLyricsSheetOpenChange = onLyricsSheetOpenChange,
              onRetryLyrics = onRetryLyrics,
              lyricsOffsetMs = null,
              onLyricsOffsetChange = { newOffset ->
                val clamped = newOffset.coerceIn(SyncedLyricsManager.MIN_OFFSET_MS, SyncedLyricsManager.MAX_OFFSET_MS)
                SyncedLyricsManager.setCurrentTrackOffsetMs(clamped)
              },
              onLyricsOffsetReset = {
                SyncedLyricsManager.resetCurrentTrackOffsetMs()
              },
              horizontalControlTracker = horizontalControlTracker,
              onHaptic = onHaptic,
              onCollapse = onCollapse,
              onOpenMusicApp = {
                autoCollapseFromAudioSwitch = false
                IslandStateManager.openSourceApp(context, trackInfo?.packageName)
                onCollapse()
              },
              onPlayPauseClick = {
                autoCollapseFromAudioSwitch = false
                onPlayPauseClick()
              },
              onNextClick = {
                autoCollapseFromAudioSwitch = false
                onNextClick()
              },
              onPrevClick = {
                autoCollapseFromAudioSwitch = false
                onPrevClick()
              },
              onSeek = { pos ->
                autoCollapseFromAudioSwitch = false
                onSeek(pos)
              }
            )
          }
        }
      }
    }
  }
}

@Composable
private fun TabIndicator(
  icon: ImageVector,
  isSelected: Boolean,
  color: Color,
  modifier: Modifier = Modifier,
  onClick: () -> Unit
) {
  Box(
    modifier = modifier
      .size(26.dp)
      .clip(CircleShape)
      .background(if (isSelected) color.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.06f))
      .border(1.dp, if (isSelected) color else Color.Transparent, CircleShape)
      .clickable(onClick = onClick),
    contentAlignment = Alignment.Center
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = if (isSelected) color else TextSecondary,
      modifier = Modifier.size(14.dp)
    )
  }
}

class HorizontalControlGestureTracker {
  private var activeCount = 0

  fun isActive(): Boolean = activeCount > 0

  fun enter() {
    activeCount++
  }

  fun exit() {
    if (activeCount > 0) activeCount--
  }
}

internal fun Modifier.protectHorizontalControlGesture(
  tracker: HorizontalControlGestureTracker?,
  enabled: Boolean = true
): Modifier {
  if (!enabled || tracker == null) return this
  return this.pointerInput(tracker) {
    awaitEachGesture {
      awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
      tracker.enter()
      try {
        do {
          val ev = awaitPointerEvent(PointerEventPass.Initial)
        } while (ev.changes.any { it.pressed })
      } finally {
        tracker.exit()
      }
    }
  }
}

/**
 * Music Expanded Player with Audio Waveform Seekbar, Real Favorites & Functional Cast / Output Panel
 */
private enum class MusicExpandedPanel {
  CONTROLS,
  CAST,
  LYRICS
}

@Composable
fun ExpandedMusicView(
  trackInfo: MediaTrackInfo?,
  accentColor: Color,
  enableVinylSpin: Boolean = true,
  currentLyricLine: String? = null,
  lyricsLines: List<LyricLine> = emptyList(),
  currentLyricIndex: Int = -1,
  enableSyncedLyrics: Boolean = true,
  isLyricsSynced: Boolean = true,
  isLyricsLoading: Boolean = false,
  isLyricsAutoHidden: Boolean = false,
  isLyricsSheetOpen: Boolean = false,
  onLyricsSheetOpenChange: (Boolean) -> Unit = {},
  onRetryLyrics: () -> Unit = {},
  lyricsOffsetMs: Int? = null,
  onLyricsOffsetChange: ((Int) -> Unit)? = null,
  onLyricsOffsetReset: (() -> Unit)? = null,
  horizontalControlTracker: HorizontalControlGestureTracker? = null,
  onHaptic: () -> Unit = {},
  onCollapse: () -> Unit = {},
  onOpenMusicApp: () -> Unit,
  onPlayPauseClick: () -> Unit,
  onNextClick: () -> Unit,
  onPrevClick: () -> Unit,
  onSeek: (Long) -> Unit
) {
  val context = LocalContext.current
  val isPlaying = trackInfo?.isPlaying == true
  val vinylAngle = remember { Animatable(0f) }
  val trackChangeKey = resolveMusicTrackChangeKey(trackInfo)
  var lastTrackKey by remember { mutableStateOf(trackChangeKey) }
  val crossfadeRipple = remember { Animatable(0f) }

  LaunchedEffect(trackChangeKey) {
    MediaSessionHolder.refreshFavoriteStateFromController()
  }

  LaunchedEffect(trackChangeKey, enableVinylSpin) {
    if (enableVinylSpin && trackChangeKey.isNotBlank() && trackChangeKey != lastTrackKey) {
      lastTrackKey = trackChangeKey
      crossfadeRipple.snapTo(0.01f)
      crossfadeRipple.animateTo(1f, tween(durationMillis = 660, easing = FastOutSlowInEasing))
      crossfadeRipple.snapTo(0f)
    } else {
      lastTrackKey = trackChangeKey
    }
  }

  LaunchedEffect(isPlaying, enableVinylSpin) {
    if (!enableVinylSpin || !isPlaying) return@LaunchedEffect
    var lastNanos = 0L
    while (isActive) {
      val dtSec = withFrameNanos { frameNanos ->
        val delta = if (lastNanos != 0L) (frameNanos - lastNanos) / 1_000_000_000f else 0f
        lastNanos = frameNanos
        delta
      }
      if (dtSec > 0f) {
        vinylAngle.snapTo((vinylAngle.value + dtSec * 36f) % 360f)
      }
    }
  }

  // Real-time position ticker so the elapsed time and waveform progress smoothly advance
  var livePositionMs by remember(trackInfo?.lastUpdateTime, trackInfo?.currentPositionMs) {
    mutableLongStateOf(trackInfo?.getEstimatedPositionMs() ?: 0L)
  }

  LaunchedEffect(trackInfo, isPlaying) {
    while (isActive && isPlaying) {
      delay(400)
      livePositionMs = trackInfo?.getEstimatedPositionMs() ?: 0L
    }
  }

  val rawDuration = trackInfo?.durationMs ?: 0L
  val hasValidDuration = rawDuration > 0L
  val duration = if (hasValidDuration) rawDuration else 180000L

  var isUserDragging by remember { mutableStateOf(false) }
  var dragPositionFraction by remember { mutableFloatStateOf(0f) }
  val repeatMode by MediaSessionHolder.repeatMode.collectAsState()
  var showCastPanel by remember { mutableStateOf(false) }
  val activePanel = when {
    isLyricsSheetOpen && enableSyncedLyrics -> MusicExpandedPanel.LYRICS
    showCastPanel -> MusicExpandedPanel.CAST
    else -> MusicExpandedPanel.CONTROLS
  }
  var favoriteFeedback by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(favoriteFeedback) {
    if (favoriteFeedback != null) {
      delay(2200)
      favoriteFeedback = null
    }
  }

  val isFavoriteSupported = trackInfo?.isFavoriteSupported == true
  val isFavorite = isFavoriteSupported && trackInfo?.isFavorite == true
  val isExternalCastConnected = remember(showCastPanel, trackInfo) {
    IslandStateManager.hasExternalCastOrAudio(context)
  }
  val outputSummary = remember(showCastPanel, trackInfo) {
    IslandStateManager.getAudioOutputSummary(context)
  }

  val effectiveFraction = if (isUserDragging) {
    dragPositionFraction
  } else if (hasValidDuration) {
    (livePositionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
  } else {
    ((livePositionMs % 60000L).toFloat() / 60000f)
  }

  Column(modifier = Modifier.fillMaxWidth()) {
    // Top Row: Album Cover + Track Title (Marquee) + Artist + Functional Cast/Screen-Share Button
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically
    ) {
      val albumArtScale by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0.91f,
        animationSpec = spring(
          dampingRatio = Spring.DampingRatioMediumBouncy,
          stiffness = Spring.StiffnessMediumLow
        ),
        label = "expanded_album_scale"
      )
      Row(
        modifier = Modifier
          .weight(1f)
          .clip(RoundedCornerShape(14.dp))
          .clickable(enabled = !trackInfo?.packageName.isNullOrBlank(), onClick = onOpenMusicApp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        val coverShape = if (enableVinylSpin) CircleShape else RoundedCornerShape(14.dp)
        Box(
          modifier = Modifier
            .size(50.dp)
            .drawBehind {
              if (enableVinylSpin && crossfadeRipple.value > 0.005f) {
                drawTrackCrossfadeRipple(
                  progress = crossfadeRipple.value,
                  accentColor = accentColor
                )
              }
            },
          contentAlignment = Alignment.Center
        ) {
          if (trackInfo?.albumArt != null) {
            Image(
              bitmap = trackInfo.albumArt.asImageBitmap(),
              contentDescription = "Album Art",
              contentScale = ContentScale.Crop,
              modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                  scaleX = albumArtScale
                  scaleY = albumArtScale
                  if (enableVinylSpin) rotationZ = vinylAngle.value
                }
                .clip(coverShape)
                .border(
                  width = if (isPlaying) 1.3.dp else 1.dp,
                  color = if (isPlaying) accentColor.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.2f),
                  shape = coverShape
                )
                .shadow(if (isPlaying) 14.dp else 6.dp, coverShape, spotColor = accentColor.copy(alpha = 0.55f))
            )
          } else {
            Box(
              modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                  scaleX = albumArtScale
                  scaleY = albumArtScale
                  if (enableVinylSpin) rotationZ = vinylAngle.value
                }
                .clip(coverShape)
                .background(
                  Brush.linearGradient(
                    listOf(Color(0xFF263248), Color(0xFF131926))
                  )
                )
                .border(
                  width = if (isPlaying) 1.2.dp else 0.8.dp,
                  color = if (isPlaying) accentColor.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.12f),
                  shape = coverShape
                ),
              contentAlignment = Alignment.Center
            ) {
              Icon(
                imageVector = Icons.Default.MusicNote,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(26.dp)
              )
            }
          }
          if (enableVinylSpin && trackInfo?.albumArt != null) {
            Box(
              modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(Color(0xFF0A0C12))
                .border(1.dp, accentColor.copy(alpha = 0.78f), CircleShape)
            )
          }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
          MarqueeFadingText(
            text = trackInfo?.title?.takeIf { it.isNotBlank() } ?: "لا توجد موسيقى",
            color = TextPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold
          )
          Spacer(modifier = Modifier.height(2.dp))
          val lyricTint = lerp(accentColor, Color.White, 0.58f)
          LiveSyncedLyricSubtitle(
            enabled = enableSyncedLyrics,
            fallbackText = trackInfo?.artist?.takeIf { it.isNotBlank() } ?: "أغاني • جاهز للتشغيل",
            overrideText = favoriteFeedback,
            overrideColor = Color(0xFFFF6B81),
            normalColor = TextSecondary,
            lyricColor = lyricTint,
            fontSize = 12.sp,
            modifier = if (enableSyncedLyrics) {
              Modifier.clickable {
                onHaptic()
                showCastPanel = false
                onLyricsSheetOpenChange(!isLyricsSheetOpen)
              }
            } else Modifier
          )
        }
      }

      if (enableSyncedLyrics) {
        Spacer(modifier = Modifier.width(6.dp))
        // Dedicated Interactive Lyrics Sheet Button (past + current + upcoming lines)
        Box(
          modifier = Modifier
            .testTag("music_lyrics_button")
            .size(34.dp)
            .clip(CircleShape)
            .background(
              if (activePanel == MusicExpandedPanel.LYRICS) accentColor.copy(alpha = 0.24f)
              else Color.White.copy(alpha = 0.09f)
            )
            .border(
              1.dp,
              if (activePanel == MusicExpandedPanel.LYRICS) accentColor.copy(alpha = 0.78f) else Color.Transparent,
              CircleShape
            )
            .clickable {
              onHaptic()
              showCastPanel = false
              onLyricsSheetOpenChange(!isLyricsSheetOpen)
            },
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = Icons.Default.Lyrics,
            contentDescription = "عرض كلمات الأغنية التفاعلية",
            tint = if (activePanel == MusicExpandedPanel.LYRICS) accentColor else TextPrimary,
            modifier = Modifier.size(17.dp)
          )
        }
      }

      Spacer(modifier = Modifier.width(6.dp))

      // Functional Cast / Screen-Share & Output Switcher Button
      Box(
        modifier = Modifier
          .testTag("music_cast_button")
          .size(34.dp)
          .clip(CircleShape)
          .background(
            if (activePanel == MusicExpandedPanel.CAST || isExternalCastConnected) accentColor.copy(alpha = 0.22f)
            else Color.White.copy(alpha = 0.09f)
          )
          .border(
            1.dp,
            if (activePanel == MusicExpandedPanel.CAST || isExternalCastConnected) accentColor.copy(alpha = 0.7f) else Color.Transparent,
            CircleShape
          )
          .clickable {
            onHaptic()
            onLyricsSheetOpenChange(false)
            showCastPanel = !showCastPanel
          },
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = Icons.Default.Cast,
          contentDescription = "مشاركة مع شاشة وبث الصوت",
          tint = if (activePanel == MusicExpandedPanel.CAST || isExternalCastConnected) accentColor else TextPrimary,
          modifier = Modifier.size(17.dp)
        )
      }
    }

    Spacer(modifier = Modifier.height(6.dp))

    AnimatedContent(
      targetState = activePanel,
      transitionSpec = { fadeIn(tween(190)) togetherWith fadeOut(tween(140)) },
      label = "music_expanded_panel_switch"
    ) { panel ->
      when (panel) {
        MusicExpandedPanel.LYRICS -> {
          InteractiveLyricsPanel(
            accentColor = accentColor,
            canSeek = trackInfo?.canSeek ?: true,
            extraAutoHidden = isLyricsAutoHidden,
            onRetry = onRetryLyrics,
            onSeekToMs = { targetMs -> onSeek(targetMs) },
            onClose = { onLyricsSheetOpenChange(false) },
            onHaptic = onHaptic
          )
        }
        MusicExpandedPanel.CAST -> {
          // Real Cast / Wireless Screen Share & Audio Output Panel
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, accentColor.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
            .padding(10.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "البث ومشاركة المقطع",
                color = TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
              )
              Text(
                text = "المخرج الحالي: $outputSummary",
                color = accentColor,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
            Text(
              text = "رجوع",
              color = TextSecondary,
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable {
                  onHaptic()
                  showCastPanel = false
                }
                .padding(horizontal = 8.dp, vertical = 4.dp)
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            CastActionButton(
              icon = Icons.Default.Cast,
              label = "بث الشاشة",
              accentColor = accentColor,
              modifier = Modifier.weight(1f),
              onClick = {
                onHaptic()
                IslandStateManager.openScreenCastSettings(context)
                onCollapse()
              }
            )
            CastActionButton(
              icon = Icons.Default.Headphones,
              label = "مخرج الصوت",
              accentColor = Color(0xFF64D2FF),
              modifier = Modifier.weight(1f),
              onClick = {
                onHaptic()
                IslandStateManager.openMediaOutputSwitcher(context, trackInfo?.packageName)
                onCollapse()
              }
            )
            CastActionButton(
              icon = Icons.Default.Share,
              label = "مشاركة",
              accentColor = RealmeGreen,
              modifier = Modifier.weight(1f),
              onClick = {
                onHaptic()
                IslandStateManager.shareTrack(
                  context,
                  trackInfo?.title ?: "مقطع صوتي",
                  trackInfo?.artist ?: ""
                )
                onCollapse()
              }
            )
          }
        }
        }
        MusicExpandedPanel.CONTROLS -> {
          Column(modifier = Modifier.fillMaxWidth()) {
          val canSeek = trackInfo?.canSeek ?: true
          val canSkipNext = trackInfo?.canSkipNext ?: true
          val canSkipPrev = trackInfo?.canSkipPrevious ?: true

          // Controls Row: Repeat, Previous, Play/Pause, Next, Persistent Favorite
          // Using explicit clipped circular Boxes instead of M3 IconButton avoids 48dp min-component overlap
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Box(
              modifier = Modifier
                .testTag("repeat_track_button")
                .size(38.dp)
                .clip(CircleShape)
                .background(if (repeatMode > 0) accentColor.copy(alpha = 0.14f) else Color.Transparent)
                .clickable {
                  onHaptic()
                  val res = MediaSessionHolder.cycleRepeatMode()
                  favoriteFeedback = res.messageAr
                },
              contentAlignment = Alignment.Center
            ) {
              Icon(
                imageVector = if (repeatMode == MediaSessionHolder.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                contentDescription = "Repeat",
                tint = if (repeatMode > 0) accentColor else TextMuted,
                modifier = Modifier.size(19.dp)
              )
            }

            Box(
              modifier = Modifier
                .testTag("prev_track_button")
                .size(40.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = if (canSkipPrev) 0.06f else 0.02f))
                .clickable(enabled = canSkipPrev) {
                  onHaptic()
                  onPrevClick()
                },
              contentAlignment = Alignment.Center
            ) {
              Icon(
                imageVector = Icons.Default.SkipPrevious,
                contentDescription = "Previous Track",
                tint = if (canSkipPrev) TextPrimary else TextMuted.copy(alpha = 0.4f),
                modifier = Modifier.size(22.dp)
              )
            }

            Box(
              modifier = Modifier
                .testTag("play_pause_button")
                .size(48.dp)
                .shadow(12.dp, CircleShape, spotColor = accentColor)
                .clip(CircleShape)
                .background(accentColor)
                .clickable {
                  onHaptic()
                  onPlayPauseClick()
                },
              contentAlignment = Alignment.Center
            ) {
              Icon(
                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = if (isPlaying) "Pause" else "Play",
                tint = Color.Black,
                modifier = Modifier.size(28.dp)
              )
            }

            Box(
              modifier = Modifier
                .testTag("next_track_button")
                .size(40.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = if (canSkipNext) 0.06f else 0.02f))
                .clickable(enabled = canSkipNext) {
                  onHaptic()
                  onNextClick()
                },
              contentAlignment = Alignment.Center
            ) {
              Icon(
                imageVector = Icons.Default.SkipNext,
                contentDescription = "Next Track",
                tint = if (canSkipNext) TextPrimary else TextMuted.copy(alpha = 0.4f),
                modifier = Modifier.size(22.dp)
              )
            }

            Box(
              modifier = Modifier
                .testTag("favorite_track_button")
                .size(38.dp)
                .clip(CircleShape)
                .background(
                  when {
                    isFavorite -> Color(0xFFFF5252).copy(alpha = 0.16f)
                    !isFavoriteSupported -> Color.White.copy(alpha = 0.04f)
                    else -> Color.Transparent
                  }
                )
                .clickable {
                  onHaptic()
                  val result = MediaSessionHolder.toggleFavoriteOnActiveSession()
                  favoriteFeedback = result.messageAr
                },
              contentAlignment = Alignment.Center
            ) {
              Icon(
                imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                contentDescription = when {
                  !isFavoriteSupported -> "الإعجاب غير مدعوم"
                  isFavorite -> "إزالة من المفضلة"
                  else -> "إضافة إلى المفضلة"
                },
                tint = when {
                  isFavorite -> Color(0xFFFF5252)
                  isFavoriteSupported -> TextPrimary.copy(alpha = 0.85f)
                  else -> TextMuted.copy(alpha = 0.45f)
                },
                modifier = Modifier.size(20.dp)
              )
            }
          }

          Spacer(modifier = Modifier.height(4.dp))

          // Audio Waveform Interactive Progress Seekbar
          WaveformProgressSeekBar(
            trackKey = "${trackInfo?.title ?: "demo"}|${trackInfo?.artist ?: ""}",
            fraction = effectiveFraction,
            isPlaying = isPlaying,
            canSeek = canSeek,
            isDragging = isUserDragging,
            accentColor = accentColor,
            horizontalControlTracker = horizontalControlTracker,
            onFractionChange = { fraction ->
              if (canSeek) {
                isUserDragging = true
                dragPositionFraction = fraction
              }
            },
            onFractionFinished = { finalFraction ->
              if (canSeek) {
                val seekTargetMs = (finalFraction * duration).toLong()
                onSeek(seekTargetMs)
              }
              isUserDragging = false
            },
            modifier = Modifier
              .fillMaxWidth()
              .testTag("track_progress_slider")
          )

          // Timestamp Row: Elapsed time + Total Duration
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            val displayPos = if (isUserDragging) (dragPositionFraction * duration).toLong() else livePositionMs
            Text(
              text = trackInfo?.formatTime(displayPos) ?: "00:00",
              color = TextPrimary,
              fontSize = 11.sp,
              fontWeight = FontWeight.Medium
            )
            Text(
              text = if (hasValidDuration) (trackInfo?.formatTime(duration) ?: "00:00") else "--:--",
              color = TextMuted,
              fontSize = 11.sp
            )
          }

          if (enableSyncedLyrics) {
            val liveOffsetMs by SyncedLyricsManager.offsetMs.collectAsState()
            val hasTrackOffsetOverride by SyncedLyricsManager.hasTrackOffsetOverride.collectAsState()
            val effectiveOffsetMs = (lyricsOffsetMs ?: liveOffsetMs)
              .coerceIn(SyncedLyricsManager.MIN_OFFSET_MS, SyncedLyricsManager.MAX_OFFSET_MS)
            val applyOffset: (Int) -> Unit = { target ->
              val clamped = target.coerceIn(SyncedLyricsManager.MIN_OFFSET_MS, SyncedLyricsManager.MAX_OFFSET_MS)
              if (onLyricsOffsetChange != null) {
                onLyricsOffsetChange(clamped)
              } else {
                SyncedLyricsManager.setCurrentTrackOffsetMs(clamped)
              }
            }
            val offsetLabel = if (effectiveOffsetMs > 0) "+${effectiveOffsetMs}ms" else "${effectiveOffsetMs}ms"
            Spacer(modifier = Modifier.height(2.dp))
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color.White.copy(alpha = 0.055f))
                .border(0.6.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(10.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Text(
                text = if (hasTrackOffsetOverride) "توقيت الكلمات • مخصص" else "توقيت الكلمات",
                color = if (hasTrackOffsetOverride) lerp(accentColor, Color.White, 0.45f) else TextSecondary,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
              )
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
              ) {
                Box(
                  modifier = Modifier
                    .testTag("lyrics_offset_minus_button")
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(7.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .clickable {
                      onHaptic()
                      applyOffset(effectiveOffsetMs - 50)
                    }
                    .padding(horizontal = 7.dp, vertical = 3.dp),
                  contentAlignment = Alignment.Center
                ) {
                  Text(
                    text = "-50",
                    color = TextPrimary,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                  )
                }
                Box(
                  modifier = Modifier
                    .testTag("lyrics_offset_value_chip")
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(7.dp))
                    .background(accentColor.copy(alpha = if (hasTrackOffsetOverride || effectiveOffsetMs != 0) 0.22f else 0.09f))
                    .clickable {
                      onHaptic()
                      if (hasTrackOffsetOverride) {
                        if (onLyricsOffsetReset != null) {
                          onLyricsOffsetReset()
                        } else {
                          SyncedLyricsManager.resetCurrentTrackOffsetMs()
                        }
                      } else {
                        applyOffset(0)
                      }
                    }
                    .padding(horizontal = 7.dp, vertical = 3.dp),
                  contentAlignment = Alignment.Center
                ) {
                  Text(
                    text = offsetLabel,
                    color = if (hasTrackOffsetOverride || effectiveOffsetMs != 0) lerp(accentColor, Color.White, 0.52f) else TextPrimary,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold
                  )
                }
                Box(
                  modifier = Modifier
                    .testTag("lyrics_offset_plus_button")
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(7.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .clickable {
                      onHaptic()
                      applyOffset(effectiveOffsetMs + 50)
                    }
                    .padding(horizontal = 7.dp, vertical = 3.dp),
                  contentAlignment = Alignment.Center
                ) {
                  Text(
                    text = "+50",
                    color = TextPrimary,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                  )
                }
              }
            }
          }

          if (!canSeek && trackInfo?.packageName?.contains("spotify", ignoreCase = true) == true) {
            Text(
              text = "التقديم غير متاح في خطة Spotify المجانية",
              color = Color(0xFF1DB954).copy(alpha = 0.75f),
              fontSize = 9.sp,
              fontWeight = FontWeight.Normal,
              textAlign = TextAlign.Center,
              modifier = Modifier
                .fillMaxWidth()
                .padding(top = 1.dp)
            )
          }
        }
      }
    }
  }
}
}

@Composable
private fun CastActionButton(
  icon: ImageVector,
  label: String,
  accentColor: Color,
  modifier: Modifier = Modifier,
  onClick: () -> Unit
) {
  Column(
    modifier = modifier
      .clip(RoundedCornerShape(12.dp))
      .background(accentColor.copy(alpha = 0.14f))
      .border(1.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
      .clickable(onClick = onClick)
      .padding(vertical = 8.dp, horizontal = 4.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(4.dp)
  ) {
    Icon(
      imageVector = icon,
      contentDescription = label,
      tint = accentColor,
      modifier = Modifier.size(18.dp)
    )
    Text(
      text = label,
      color = TextPrimary,
      fontSize = 10.sp,
      fontWeight = FontWeight.Bold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis
    )
  }
}

/**
 * Interactive Audio Waveform Seekbar rendered via Canvas with real touch drag/tap seeking
 */
@Composable
fun WaveformProgressSeekBar(
  trackKey: String,
  fraction: Float,
  isPlaying: Boolean,
  canSeek: Boolean,
  isDragging: Boolean,
  accentColor: Color,
  onFractionChange: (Float) -> Unit,
  onFractionFinished: (Float) -> Unit,
  modifier: Modifier = Modifier,
  horizontalControlTracker: HorizontalControlGestureTracker? = null
) {
  val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
  val barCount = 38

  // Deterministic musical silhouette per track
  val barHeights = remember(trackKey) {
    val seed = trackKey.hashCode()
    List(barCount) { index ->
      val t = index.toFloat() / (barCount - 1).coerceAtLeast(1)
      val envelope = 0.65f + 0.35f * kotlin.math.sin(t * Math.PI).toFloat()
      val wave1 = kotlin.math.sin((index * 0.62) + (seed and 0xFF) * 0.1).toFloat()
      val wave2 = kotlin.math.cos((index * 1.15) - ((seed ushr 8) and 0xFF) * 0.07).toFloat()
      val raw = 0.48f + 0.28f * wave1 + 0.18f * wave2
      (raw * envelope).coerceIn(0.20f, 0.96f)
    }
  }

  // Live gentle beat ripple while playing
  val beatPhase: Float = if (isPlaying) {
    val pulseTransition = rememberInfiniteTransition(label = "waveform_seek_pulse")
    val animBeat by pulseTransition.animateFloat(
      initialValue = 0f,
      targetValue = (Math.PI * 2).toFloat(),
      animationSpec = infiniteRepeatable(
        animation = tween(durationMillis = 1200),
        repeatMode = RepeatMode.Restart
      ),
      label = "beat_phase"
    )
    animBeat
  } else {
    0f
  }

  var currentDragFraction by remember { mutableFloatStateOf(fraction) }

  Box(
    modifier = modifier
      .height(34.dp)
      .protectHorizontalControlGesture(horizontalControlTracker, enabled = canSeek)
      .pointerInput(canSeek, isRtl) {
        if (!canSeek) return@pointerInput
        detectTapGestures { offset ->
          val w = size.width.toFloat().coerceAtLeast(1f)
          val rawFrac = (offset.x / w).coerceIn(0f, 1f)
          val logicalFrac = if (isRtl) 1f - rawFrac else rawFrac
          currentDragFraction = logicalFrac
          onFractionChange(logicalFrac)
          onFractionFinished(logicalFrac)
        }
      }
      .pointerInput(canSeek, isRtl) {
        if (!canSeek) return@pointerInput
        detectHorizontalDragGestures(
          onDragStart = { offset ->
            val w = size.width.toFloat().coerceAtLeast(1f)
            val rawFrac = (offset.x / w).coerceIn(0f, 1f)
            val logicalFrac = if (isRtl) 1f - rawFrac else rawFrac
            currentDragFraction = logicalFrac
            onFractionChange(logicalFrac)
          },
          onHorizontalDrag = { change, _ ->
            change.consume()
            val w = size.width.toFloat().coerceAtLeast(1f)
            val rawFrac = (change.position.x / w).coerceIn(0f, 1f)
            val logicalFrac = if (isRtl) 1f - rawFrac else rawFrac
            currentDragFraction = logicalFrac
            onFractionChange(logicalFrac)
          },
          onDragEnd = {
            onFractionFinished(currentDragFraction)
          },
          onDragCancel = {
            onFractionFinished(currentDragFraction)
          }
        )
      },
    contentAlignment = Alignment.Center
  ) {
    Canvas(
      modifier = Modifier
        .fillMaxWidth()
        .height(26.dp)
    ) {
      val w = size.width
      val h = size.height
      if (w <= 0f || h <= 0f) return@Canvas

      val clampedFraction = fraction.coerceIn(0f, 1f)
      val slotWidth = w / barCount
      val barWidth = (slotWidth * 0.56f).coerceIn(2.5f, 7f)
      val radius = androidx.compose.ui.geometry.CornerRadius(barWidth / 2f, barWidth / 2f)

      for (i in 0 until barCount) {
        val visualRatio = (i + 0.5f) / barCount.toFloat()
        val logicalRatio = if (isRtl) 1f - visualRatio else visualRatio
        val isPlayed = logicalRatio <= clampedFraction
        val distanceFromHead = kotlin.math.abs(logicalRatio - clampedFraction)

        val liveBoost = if (isPlaying) {
          val wave = 0.5f + 0.5f * kotlin.math.sin(beatPhase + i * 0.55f).toFloat()
          val headGlow = (1f - (distanceFromHead / 0.16f).coerceIn(0f, 1f)) * 0.24f
          0.86f + 0.14f * wave + headGlow
        } else {
          1f
        }

        val barH = (h * barHeights[i] * liveBoost).coerceIn(h * 0.18f, h)
        val x = i * slotWidth + (slotWidth - barWidth) / 2f
        val y = (h - barH) / 2f

        val barColor = when {
          isPlayed && distanceFromHead < 0.05f -> Color.White
          isPlayed -> accentColor
          canSeek -> Color.White.copy(alpha = 0.24f)
          else -> Color.White.copy(alpha = 0.15f)
        }

        drawRoundRect(
          color = barColor,
          topLeft = Offset(x, y),
          size = Size(barWidth, barH),
          cornerRadius = radius
        )
      }

      if (canSeek) {
        val pillW = if (isDragging) 4.5.dp.toPx() else 3.dp.toPx()
        if (w > pillW) {
          val playheadX = (if (isRtl) (1f - clampedFraction) else clampedFraction) * w
          val pillH = if (isDragging) h else h * 0.88f
          drawRoundRect(
            color = Color.White,
            topLeft = Offset((playheadX - pillW / 2f).coerceIn(0f, (w - pillW).coerceAtLeast(0f)), (h - pillH) / 2f),
            size = Size(pillW, pillH),
            cornerRadius = CornerRadius(pillW / 2f, pillW / 2f)
          )
        }
      }
    }
  }
}

/**
 * Sound Mode Expanded Card (Ring, Vibrate, Silent, Muted/DND)
 */
@Composable
fun ExpandedRingerView(
  currentMode: SoundMode,
  onSelectMode: (SoundMode) -> Unit
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 4.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    Text(
      text = "وضع الصوت الحالي: ${currentMode.labelAr}",
      color = TextPrimary,
      fontSize = 13.sp,
      fontWeight = FontWeight.Bold
    )

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      val modes = listOf(
        Triple(SoundMode.RING, Icons.Default.NotificationsActive, RealmeGreen),
        Triple(SoundMode.VIBRATE, Icons.Default.Vibration, Color(0xFFFFB74D)),
        Triple(SoundMode.SILENT, Icons.Default.NotificationsOff, Color(0xFFFF9500)),
        Triple(SoundMode.MUTED_DND, Icons.Default.DoNotDisturbOn, Color(0xFFFF453A))
      )
      modes.forEach { (mode, icon, color) ->
        val selected = currentMode == mode
        Column(
          modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) color.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.06f))
            .border(
              width = 1.dp,
              color = if (selected) color else Color.Transparent,
              shape = RoundedCornerShape(14.dp)
            )
            .clickable { onSelectMode(mode) }
            .padding(vertical = 10.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          Icon(
            imageVector = icon,
            contentDescription = mode.badgeAr,
            tint = if (selected) color else TextSecondary,
            modifier = Modifier.size(20.dp)
          )
          Text(
            text = mode.badgeAr,
            color = if (selected) color else TextPrimary,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium
          )
        }
      }
    }
  }
}

/**
 * Network, Wi-Fi, Airplane Mode & Hotspot Expanded Card
 */
@Composable
fun ExpandedNetworkView(
  networkState: NetworkState,
  onOpenSettings: () -> Unit
) {
  val (icon, tint) = when (networkState.type) {
    NetworkEventType.WIFI_CONNECTED -> Icons.Default.Wifi to Color(0xFF00E5FF)
    NetworkEventType.MOBILE_DATA -> Icons.Default.SignalCellularAlt to RealmeGreen
    NetworkEventType.NO_INTERNET -> Icons.Default.WifiOff to Color(0xFFFF453A)
    NetworkEventType.AIRPLANE_ON -> Icons.Default.AirplanemodeActive to Color(0xFFFF9500)
    NetworkEventType.AIRPLANE_OFF -> Icons.Default.AirplanemodeInactive to RealmeGreen
    NetworkEventType.HOTSPOT_ON -> Icons.Default.WifiTethering to Color(0xFFFFB74D)
    NetworkEventType.HOTSPOT_OFF -> Icons.Default.WifiTetheringOff to TextSecondary
  }

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween
  ) {
    Row(
      modifier = Modifier.weight(1f),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Box(
        modifier = Modifier
          .size(44.dp)
          .clip(CircleShape)
          .background(tint.copy(alpha = 0.2f)),
        contentAlignment = Alignment.Center
      ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
      }
      Column(modifier = Modifier.weight(1f)) {
        MarqueeFadingText(
          text = networkState.title.ifBlank { "حالة الشبكة" },
          color = TextPrimary,
          fontSize = 15.sp,
          fontWeight = FontWeight.Bold
        )
        Text(
          text = networkState.subtitle.ifBlank { "اضغط لفتح إعدادات الشبكة" },
          color = TextSecondary,
          fontSize = 11.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
    }

    Spacer(modifier = Modifier.width(8.dp))

    Button(
      onClick = onOpenSettings,
      colors = ButtonDefaults.buttonColors(
        containerColor = tint.copy(alpha = 0.2f),
        contentColor = tint
      ),
      shape = RoundedCornerShape(12.dp)
    ) {
      Text("الإعدادات", fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
  }
}

/**
 * Real Download / Install Progress Expanded Card
 */
@Composable
fun ExpandedDownloadView(
  downloadState: DownloadState,
  onOpenApp: () -> Unit,
  onDismiss: () -> Unit
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .clickable(onClick = onOpenApp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Row(
        modifier = Modifier.weight(1f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Box(
          modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(Color(0xFF00E5FF).copy(alpha = 0.18f)),
          contentAlignment = Alignment.Center
        ) {
          Icon(Icons.Default.Download, contentDescription = null, tint = Color(0xFF00E5FF), modifier = Modifier.size(22.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
          Text("${downloadState.appName} • اضغط للفتح", color = TextSecondary, fontSize = 11.sp)
          MarqueeFadingText(
            text = downloadState.title,
            color = TextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
          )
        }
      }
      Text(
        text = if (downloadState.isIndeterminate) "..." else "${downloadState.percent}%",
        color = Color(0xFF00E5FF),
        fontSize = 16.sp,
        fontWeight = FontWeight.ExtraBold
      )
    }

    if (downloadState.isIndeterminate) {
      LinearProgressIndicator(
        modifier = Modifier
          .fillMaxWidth()
          .height(6.dp)
          .clip(RoundedCornerShape(3.dp)),
        color = Color(0xFF00E5FF),
        trackColor = Color.White.copy(alpha = 0.15f)
      )
    } else {
      LinearProgressIndicator(
        progress = { (downloadState.progress.toFloat() / downloadState.max.coerceAtLeast(1)).coerceIn(0f, 1f) },
        modifier = Modifier
          .fillMaxWidth()
          .height(6.dp)
          .clip(RoundedCornerShape(3.dp)),
        color = Color(0xFF00E5FF),
        trackColor = Color.White.copy(alpha = 0.15f)
      )
    }
  }
}

/**
 * Live Navigation Expanded View (Google Maps / Waze, API-Free)
 */
@Composable
fun ExpandedNavigationView(
  navigationState: NavigationState,
  onOpenMaps: () -> Unit,
  onStopNav: () -> Unit
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 4.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .clickable(onClick = onOpenMaps),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      if (navigationState.directionIcon != null) {
        Image(
          bitmap = navigationState.directionIcon.asImageBitmap(),
          contentDescription = "Direction",
          modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF1A3A6A))
            .padding(6.dp)
        )
      } else {
        Box(
          modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF4285F4).copy(alpha = 0.22f)),
          contentAlignment = Alignment.Center
        ) {
          Icon(Icons.Default.Navigation, contentDescription = null, tint = Color(0xFF4285F4), modifier = Modifier.size(26.dp))
        }
      }

      Column(modifier = Modifier.weight(1f)) {
        MarqueeFadingText(
          text = navigationState.instruction,
          color = TextPrimary,
          fontSize = 15.sp,
          fontWeight = FontWeight.Bold
        )
        if (navigationState.distanceOrStreet.isNotBlank()) {
          MarqueeFadingText(
            text = navigationState.distanceOrStreet,
            color = TextSecondary,
            fontSize = 12.sp
          )
        }
        if (navigationState.etaText.isNotBlank()) {
          Text(
            text = navigationState.etaText,
            color = Color(0xFF66B2FF),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
          )
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Button(
        onClick = onOpenMaps,
        modifier = Modifier.weight(1f),
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4285F4), contentColor = Color.White),
        shape = RoundedCornerShape(12.dp)
      ) {
        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("فتح الخرائط", fontSize = 12.sp, fontWeight = FontWeight.Bold)
      }

      Button(
        onClick = onStopNav,
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2C2F38), contentColor = TextPrimary),
        shape = RoundedCornerShape(12.dp)
      ) {
        Text("إنهاء", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
      }
    }
  }
}

/**
 * Camera, Microphone & Voice Recorder Expanded Card
 */
@Composable
fun ExpandedPrivacyView(
  privacyState: PrivacyState,
  onTogglePause: () -> Unit,
  onStopRecorder: () -> Unit,
  onOpenRecorder: () -> Unit
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 4.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Row(
        modifier = Modifier
          .weight(1f)
          .clip(RoundedCornerShape(12.dp))
          .background(if (privacyState.isCameraInUse) Color(0xFF34C759).copy(alpha = 0.2f) else Color.White.copy(alpha = 0.06f))
          .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        Icon(
          Icons.Default.Videocam,
          contentDescription = null,
          tint = if (privacyState.isCameraInUse) Color(0xFF34C759) else TextMuted,
          modifier = Modifier.size(18.dp)
        )
        Text(
          text = if (privacyState.isCameraInUse) "الكاميرا نشطة" else "الكاميرا مغلقة",
          color = if (privacyState.isCameraInUse) Color(0xFF34C759) else TextSecondary,
          fontSize = 11.sp,
          fontWeight = FontWeight.Bold
        )
      }

      Row(
        modifier = Modifier
          .weight(1f)
          .clip(RoundedCornerShape(12.dp))
          .background(if (privacyState.isMicInUse || privacyState.isVoiceRecorderActive) Color(0xFFFF9500).copy(alpha = 0.2f) else Color.White.copy(alpha = 0.06f))
          .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        Icon(
          Icons.Default.Mic,
          contentDescription = null,
          tint = if (privacyState.isMicInUse || privacyState.isVoiceRecorderActive) Color(0xFFFF9500) else TextMuted,
          modifier = Modifier.size(18.dp)
        )
        Text(
          text = if (privacyState.isMicInUse || privacyState.isVoiceRecorderActive) "الميكروفون نشط" else "الميكروفون مغلق",
          color = if (privacyState.isMicInUse || privacyState.isVoiceRecorderActive) Color(0xFFFF9500) else TextSecondary,
          fontSize = 11.sp,
          fontWeight = FontWeight.Bold
        )
      }
    }

    if (privacyState.isVoiceRecorderActive) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(12.dp))
          .background(Color.White.copy(alpha = 0.07f))
          .clickable(onClick = onOpenRecorder)
          .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(privacyState.recorderAppName, color = TextSecondary, fontSize = 10.sp)
          MarqueeFadingText(text = privacyState.recorderTitle, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        Text(
          text = privacyState.formatElapsed(),
          color = Color(0xFFFF453A),
          fontSize = 15.sp,
          fontWeight = FontWeight.ExtraBold
        )
        Spacer(modifier = Modifier.width(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Box(
            modifier = Modifier
              .size(32.dp)
              .clip(CircleShape)
              .background(Color(0xFFFF9500))
              .clickable(onClick = onTogglePause),
            contentAlignment = Alignment.Center
          ) {
            Icon(
              imageVector = if (privacyState.isRecorderRunning) Icons.Default.Pause else Icons.Default.PlayArrow,
              contentDescription = "Pause/Resume",
              tint = Color.Black,
              modifier = Modifier.size(18.dp)
            )
          }
          Box(
            modifier = Modifier
              .size(32.dp)
              .clip(CircleShape)
              .background(Color(0xFFFF3B30))
              .clickable(onClick = onStopRecorder),
            contentAlignment = Alignment.Center
          ) {
            Icon(Icons.Default.Stop, contentDescription = "Stop", tint = Color.White, modifier = Modifier.size(18.dp))
          }
        }
      }
    } else {
      Text(
        text = "مؤشر الأمان يراقب استخدام الكاميرا والميكروفون بالزمن الحقيقي.",
        color = TextMuted,
        fontSize = 11.sp
      )
    }
  }
}

/**
 * Notification Expanded View with Direct Tap-to-Open App
 */
@Composable
fun ExpandedNotificationView(
  notifEvent: NotificationEvent?,
  accentColor: Color,
  onOpenApp: () -> Unit
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 4.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .clickable(onClick = onOpenApp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Box(
        modifier = Modifier
          .size(44.dp)
          .clip(CircleShape)
          .background(accentColor.copy(alpha = 0.2f)),
        contentAlignment = Alignment.Center
      ) {
        Icon(Icons.Default.Notifications, contentDescription = null, tint = accentColor, modifier = Modifier.size(22.dp))
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(notifEvent?.appName ?: "إشعار", color = accentColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Text(
          text = notifEvent?.title ?: "انتهى وقت عرض الإشعار",
          color = TextPrimary,
          fontSize = 14.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        Text(
          text = notifEvent?.text ?: "يمكنك التنقل بين التبويبات أو طي الكبسولة من الزر بالأعلى",
          color = TextSecondary,
          fontSize = 12.sp,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis
        )
      }
    }

    if (notifEvent != null) {
      Button(
        onClick = onOpenApp,
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = Color.Black),
        shape = RoundedCornerShape(12.dp)
      ) {
        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("فتح التطبيق", fontSize = 12.sp, fontWeight = FontWeight.Bold)
      }
    }
  }
}

/**
 * Live Media Volume Expanded Card
 */
@Composable
fun ExpandedVolumeView(
  volumeState: VolumeState,
  accentColor: Color,
  horizontalControlTracker: HorizontalControlGestureTracker? = null,
  onToggleMute: () -> Unit,
  onSetVolume: (Int) -> Unit
) {
  val barColor = if (volumeState.isMuted) Color(0xFFFF453A) else accentColor
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Row(
        modifier = Modifier.weight(1f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Box(
          modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(barColor.copy(alpha = 0.2f))
            .clickable(onClick = onToggleMute),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = if (volumeState.isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
            contentDescription = "تبديل الكتم",
            tint = barColor,
            modifier = Modifier.size(20.dp)
          )
        }
        Column(modifier = Modifier.weight(1f)) {
          Text("صوت الوسائط", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
          Text(
            text = if (volumeState.isMuted) "الصوت مكتوم الآن" else "اسحب للشريط أو اضغط الأيقونة للكتم",
            color = TextSecondary,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }
      Spacer(modifier = Modifier.width(8.dp))
      Text(
        text = "${volumeState.percent}%",
        color = barColor,
        fontSize = 18.sp,
        fontWeight = FontWeight.ExtraBold
      )
    }

    Slider(
      value = volumeState.volume.toFloat(),
      onValueChange = { onSetVolume(it.toInt()) },
      valueRange = 0f..volumeState.maxVolume.coerceAtLeast(1).toFloat(),
      modifier = Modifier
        .fillMaxWidth()
        .height(36.dp)
        .protectHorizontalControlGesture(horizontalControlTracker),
      colors = SliderDefaults.colors(
        thumbColor = Color.White,
        activeTrackColor = barColor,
        inactiveTrackColor = Color.White.copy(alpha = 0.16f)
      )
    )
  }
}

/**
 * Quick Volume, Brightness & Instant Action Pills inside Expanded Capsule
 */
@Composable
fun ExpandedQuickControlsView(
  accentColor: Color,
  flashlightOn: Boolean = false,
  currentSoundMode: SoundMode = SoundMode.RING,
  sleepTimerState: SleepTimerState = SleepTimerState(),
  nextAlarmState: NextAlarmState = NextAlarmState(),
  horizontalControlTracker: HorizontalControlGestureTracker? = null,
  onToggleFlashlight: () -> Unit = {},
  onCycleSoundMode: () -> Unit = {},
  onStartQuickTimer: (Int, String) -> Unit = { _, _ -> },
  onStartSleepTimer: (Int) -> Unit = {},
  onCancelSleepTimer: () -> Unit = {},
  onOpenAlarms: () -> Unit = {},
  onOpenWeather: () -> Unit = {},
  onOpenSteps: () -> Unit = {},
  onOpenCompass: () -> Unit = {},
  onOpenFocus: () -> Unit = {}
) {
  val context = LocalContext.current
  val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }
  val maxVol = remember { (audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15).coerceAtLeast(1) }
  val observedVolumeState by IslandStateManager.volumeState.collectAsState()
  var volumeValue by remember {
    mutableFloatStateOf((audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 7).toFloat())
  }
  LaunchedEffect(observedVolumeState.timestamp, observedVolumeState.volume) {
    if (observedVolumeState.maxVolume > 0 && observedVolumeState.timestamp > 0L) {
      val scaled = ((observedVolumeState.volume.toFloat() / observedVolumeState.maxVolume.toFloat()) * maxVol)
        .coerceIn(0f, maxVol.toFloat())
      if (abs(volumeValue - scaled) >= 0.8f) {
        volumeValue = scaled
      }
    }
  }

  val canWriteSettings = Settings.System.canWrite(context)
  var brightnessValue by remember {
    val cur = try {
      Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
    } catch (e: Exception) {
      128
    }
    mutableFloatStateOf(cur.toFloat().coerceIn(10f, 255f))
  }

  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    // Media Volume Slider
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "صوت الوسائط", tint = accentColor, modifier = Modifier.size(17.dp))
      Slider(
        value = volumeValue,
        onValueChange = { v ->
          volumeValue = v
          IslandStateManager.setMediaVolumeFromCapsule(
            context = context,
            volume = v.toInt().coerceIn(0, maxVol),
            suppressBanner = true
          )
        },
        valueRange = 0f..maxVol.toFloat(),
        modifier = Modifier
          .weight(1f)
          .height(34.dp)
          .protectHorizontalControlGesture(horizontalControlTracker),
        colors = SliderDefaults.colors(
          thumbColor = Color.White,
          activeTrackColor = accentColor,
          inactiveTrackColor = Color.White.copy(alpha = 0.16f)
        )
      )
      Text(
        text = "${((volumeValue / maxVol) * 100).toInt()}%",
        color = TextPrimary,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.width(34.dp),
        textAlign = TextAlign.End
      )
    }

    // Screen Brightness Slider (or Permission grant prompt)
    if (canWriteSettings) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Icon(Icons.Default.LightMode, contentDescription = "السطوع", tint = Color(0xFFFFD600), modifier = Modifier.size(17.dp))
        Slider(
          value = brightnessValue,
          onValueChange = { b ->
            brightnessValue = b
            try {
              Settings.System.putInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
              )
              Settings.System.putInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS,
                b.toInt().coerceIn(10, 255)
              )
            } catch (_: Exception) {}
          },
          valueRange = 10f..255f,
          modifier = Modifier
            .weight(1f)
            .height(34.dp)
            .protectHorizontalControlGesture(horizontalControlTracker),
          colors = SliderDefaults.colors(
            thumbColor = Color.White,
            activeTrackColor = Color(0xFFFFD600),
            inactiveTrackColor = Color.White.copy(alpha = 0.16f)
          )
        )
        Text(
          text = "${((brightnessValue / 255f) * 100).toInt()}%",
          color = TextPrimary,
          fontSize = 11.sp,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.width(34.dp),
          textAlign = TextAlign.End
        )
      }
    } else {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(10.dp))
          .background(Color.White.copy(alpha = 0.08f))
          .clickable {
            try {
              val intent = Intent(
                Settings.ACTION_MANAGE_WRITE_SETTINGS,
                Uri.parse("package:${context.packageName}")
              ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
              context.startActivity(intent)
            } catch (_: Exception) {
              try {
                val fallback = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                  addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallback)
              } catch (_: Exception) {
                try {
                  context.startActivity(Intent(Settings.ACTION_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                  })
                } catch (_: Exception) {}
              }
            }
          }
          .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Icon(Icons.Default.LightMode, contentDescription = null, tint = Color(0xFFFFD600), modifier = Modifier.size(15.dp))
          Text("تفعيل التحكم بالسطوع", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
        Text("منح الإذن", color = Color(0xFFFFD600), fontSize = 11.sp, fontWeight = FontWeight.Bold)
      }
    }

    // One-Tap Quick Action Pills: Flashlight, Sound Mode, 5m Timer, Focus / Sleep Timer, Next Alarm
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .protectHorizontalControlGesture(horizontalControlTracker)
        .horizontalScroll(rememberScrollState())
        .padding(top = 3.dp),
      horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      QuickCapsuleActionPill(
        label = "فلاش",
        icon = if (flashlightOn) Icons.Default.FlashlightOn else Icons.Default.FlashlightOff,
        tint = if (flashlightOn) Color(0xFFFFD600) else TextSecondary,
        isActive = flashlightOn,
        onClick = onToggleFlashlight
      )
      QuickCapsuleActionPill(
        label = currentSoundMode.badgeAr,
        icon = when (currentSoundMode) {
          SoundMode.RING -> Icons.Default.NotificationsActive
          SoundMode.VIBRATE -> Icons.Default.Vibration
          SoundMode.SILENT -> Icons.Default.NotificationsOff
          SoundMode.MUTED_DND -> Icons.Default.DoNotDisturbOn
        },
        tint = Color(0xFFFF9500),
        isActive = currentSoundMode != SoundMode.RING,
        onClick = onCycleSoundMode
      )
      QuickCapsuleActionPill(
        label = if (sleepTimerState.isActive) sleepTimerState.formatRemaining() else "نوم 15د",
        icon = Icons.Default.Bedtime,
        tint = Color(0xFFB388FF),
        isActive = sleepTimerState.isActive,
        onClick = {
          if (sleepTimerState.isActive) onCancelSleepTimer() else onStartSleepTimer(15)
        }
      )
      QuickCapsuleActionPill(
        label = if (nextAlarmState.hasAlarm) nextAlarmState.formattedTime else "المنبه",
        icon = Icons.Default.Alarm,
        tint = Color(0xFF64D2FF),
        isActive = nextAlarmState.hasAlarm,
        onClick = onOpenAlarms
      )
      QuickCapsuleActionPill(
        label = "5د",
        icon = Icons.Default.HourglassTop,
        tint = Color(0xFFFFB74D),
        isActive = false,
        onClick = { onStartQuickTimer(300, "مؤقت 5 دقائق") }
      )
      QuickCapsuleActionPill(
        label = "تركيز",
        icon = Icons.Default.CenterFocusStrong,
        tint = Color(0xFFFF6E6E),
        isActive = false,
        onClick = onOpenFocus
      )
      QuickCapsuleActionPill(
        label = "خطوات",
        icon = Icons.AutoMirrored.Filled.DirectionsRun,
        tint = RealmeGreen,
        isActive = false,
        onClick = onOpenSteps
      )
      QuickCapsuleActionPill(
        label = "طقس",
        icon = Icons.Default.WbSunny,
        tint = Color(0xFFFFD54F),
        isActive = false,
        onClick = onOpenWeather
      )
      QuickCapsuleActionPill(
        label = "بوصلة",
        icon = Icons.Default.Explore,
        tint = accentColor,
        isActive = false,
        onClick = onOpenCompass
      )
    }
  }
}

@Composable
fun ExpandedSleepTimerView(
  sleepTimerState: SleepTimerState,
  onStartMinutes: (Int) -> Unit,
  onCancel: () -> Unit
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 4.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Row(
        modifier = Modifier.weight(1f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Box(
          modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(Color(0xFFB388FF).copy(alpha = 0.2f)),
          contentAlignment = Alignment.Center
        ) {
          Icon(Icons.Default.Bedtime, contentDescription = null, tint = Color(0xFFB388FF), modifier = Modifier.size(22.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
          Text("مؤقت النوم التلقائي", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
          Text(
            text = "إيقاف الموسيقى تلقائياً عند الانتهاء",
            color = TextSecondary,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }
      Spacer(modifier = Modifier.width(8.dp))
      Text(
        text = sleepTimerState.formatRemaining(),
        color = Color(0xFFB388FF),
        fontSize = 22.sp,
        fontWeight = FontWeight.ExtraBold
      )
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      listOf(15, 30, 60).forEach { mins ->
        QuickCapsuleActionPill(
          label = "${mins}د",
          icon = Icons.Default.Bedtime,
          tint = Color(0xFFB388FF),
          isActive = false,
          modifier = Modifier.weight(1f),
          onClick = { onStartMinutes(mins) }
        )
      }
      QuickCapsuleActionPill(
        label = "إلغاء",
        icon = Icons.Default.Stop,
        tint = Color(0xFFFF453A),
        isActive = true,
        modifier = Modifier.weight(1f),
        onClick = onCancel
      )
    }
  }
}

@Composable
private fun QuickCapsuleActionPill(
  label: String,
  icon: ImageVector,
  tint: Color,
  isActive: Boolean,
  modifier: Modifier = Modifier,
  onClick: () -> Unit
) {
  Row(
    modifier = modifier
      .clip(RoundedCornerShape(12.dp))
      .background(if (isActive) tint.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f))
      .border(1.dp, if (isActive) tint else Color.Transparent, RoundedCornerShape(12.dp))
      .clickable(onClick = onClick)
      .padding(horizontal = 6.dp, vertical = 7.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.Center
  ) {
    Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(14.dp))
    Spacer(modifier = Modifier.width(3.dp))
    Text(
      text = label,
      color = if (isActive) tint else TextPrimary,
      fontSize = 10.sp,
      fontWeight = FontWeight.Bold,
      maxLines = 1
    )
  }
}

/**
 * Timer & Stopwatch Expanded View with Circular Progress Ring
 */
@Composable
fun ExpandedTimerView(
  timerState: TimerState,
  onTogglePause: () -> Unit,
  onCancel: () -> Unit
) {
  val remaining = timerState.remainingSeconds
  val total = if (timerState.totalSeconds > 0) timerState.totalSeconds else remaining.coerceAtLeast(1)
  val progress = if (timerState.isStopwatch) {
    ((timerState.elapsedSeconds % 60) / 60f).coerceIn(0f, 1f)
  } else {
    (remaining.toFloat() / total.toFloat()).coerceIn(0f, 1f)
  }

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceAround
  ) {
    // Left: Circular Progress Ring with Countdown / Elapsed Time
    Box(
      modifier = Modifier.size(92.dp),
      contentAlignment = Alignment.Center
    ) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        val strokeWidth = 5.dp.toPx()
        val diameter = size.minDimension - strokeWidth
        val topLeft = Offset(strokeWidth / 2, strokeWidth / 2)
        val arcSize = Size(diameter, diameter)

        drawArc(
          color = Color(0xFF2C2F38),
          startAngle = -90f,
          sweepAngle = 360f,
          useCenter = false,
          topLeft = topLeft,
          size = arcSize,
          style = Stroke(width = strokeWidth)
        )

        drawArc(
          color = Color(0xFFFF9F0A),
          startAngle = -90f,
          sweepAngle = 360f * progress,
          useCenter = false,
          topLeft = topLeft,
          size = arcSize,
          style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        )
      }

      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
          text = timerState.formatRemaining(),
          color = Color.White,
          fontSize = 15.sp,
          fontWeight = FontWeight.ExtraBold
        )
        Text(
          text = if (timerState.isStopwatch) "إيقاف" else "المؤقت",
          color = Color(0xFFFF9F0A),
          fontSize = 9.sp,
          fontWeight = FontWeight.SemiBold
        )
      }
    }

    // Right: Action Buttons (internal padding inside Surface so pill shapes frame text cleanly)
    Column(
      verticalArrangement = Arrangement.spacedBy(8.dp),
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      Surface(
        shape = CircleShape,
        color = Color(0xFFFF9F0A),
        modifier = Modifier
          .widthIn(min = 108.dp)
          .clip(CircleShape)
          .clickable(onClick = onTogglePause)
      ) {
        Box(
          modifier = Modifier.padding(horizontal = 20.dp, vertical = 9.dp),
          contentAlignment = Alignment.Center
        ) {
          Text(
            text = if (timerState.isRunning) "إيقاف مؤقت" else "استئناف",
            color = Color.Black,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
          )
        }
      }

      Surface(
        shape = CircleShape,
        color = Color(0xFF2C2F38),
        modifier = Modifier
          .widthIn(min = 108.dp)
          .clip(CircleShape)
          .clickable(onClick = onCancel)
      ) {
        Box(
          modifier = Modifier.padding(horizontal = 24.dp, vertical = 9.dp),
          contentAlignment = Alignment.Center
        ) {
          Text("إلغاء", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
      }
    }
  }
}

/**
 * Flashlight Expanded Card
 */
@Composable
fun ExpandedFlashlightView(
  flashlight: FlashlightState,
  onToggle: () -> Unit,
  onTurnOff: () -> Unit
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween
  ) {
    Row(
      modifier = Modifier.weight(1f),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      Box(
        modifier = Modifier
          .size(48.dp)
          .clip(CircleShape)
          .background(if (flashlight.isOn) Color(0xFFFFD600) else Color(0xFF262D3D)),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = if (flashlight.isOn) Icons.Default.FlashlightOn else Icons.Default.FlashlightOff,
          contentDescription = null,
          tint = if (flashlight.isOn) Color.Black else Color.White,
          modifier = Modifier.size(26.dp)
        )
      }

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = if (flashlight.isOn) "المصباح مفعّل" else "المصباح متوقف",
          color = TextPrimary,
          fontSize = 15.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        Text(
          text = if (flashlight.isOn) "Flashlight is ON" else "Flashlight is OFF",
          color = TextSecondary,
          fontSize = 12.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
    }
    Spacer(modifier = Modifier.width(8.dp))

    Button(
      onClick = onToggle,
      colors = ButtonDefaults.buttonColors(
        containerColor = if (flashlight.isOn) Color(0xFFFFD600) else Color(0xFF2E384D),
        contentColor = if (flashlight.isOn) Color.Black else Color.White
      ),
      shape = RoundedCornerShape(12.dp)
    ) {
      Text(
        text = if (flashlight.isOn) "إطفاء" else "تشغيل",
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp
      )
    }
  }
}

/**
 * Phone Call Expanded Card (Screenshot 4)
 */
@Composable
fun ExpandedCallView(
  callState: CallState,
  onAnswer: () -> Unit,
  onDecline: () -> Unit
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween
  ) {
    Box(
      modifier = Modifier
        .size(48.dp)
        .clip(CircleShape)
        .background(Color(0xFF2D2720)),
      contentAlignment = Alignment.Center
    ) {
      Icon(
        imageVector = Icons.Default.Call,
        contentDescription = null,
        tint = if (callState.phase == CallPhase.ONGOING) RealmeGreen else Color(0xFFFF9500),
        modifier = Modifier.size(24.dp)
      )
    }

    Spacer(modifier = Modifier.width(12.dp))

    Column(modifier = Modifier.weight(1f)) {
      val headerLabel = when (callState.phase) {
        CallPhase.INCOMING_RINGING -> "مكالمة واردة"
        CallPhase.OUTGOING_RINGING -> "مكالمة صادرة"
        CallPhase.ONGOING -> callState.callerNumber.takeIf {
          it.isNotBlank() && it != "Mobile" && !it.equals("Ongoing", ignoreCase = true)
        } ?: "مكالمة جارية"
      }
      Text(
        text = headerLabel,
        color = TextSecondary,
        fontSize = 11.sp
      )
      MarqueeFadingText(
        text = callState.callerName,
        color = TextPrimary,
        fontSize = 15.sp,
        fontWeight = FontWeight.Bold
      )
      when (callState.phase) {
        CallPhase.ONGOING -> {
          Text(callState.formatDuration(), color = RealmeGreen, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
        CallPhase.OUTGOING_RINGING -> {
          Text("جارٍ الاتصال...", color = Color(0xFFFF9500), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
        CallPhase.INCOMING_RINGING -> {
          Text("يرن...", color = Color(0xFFFF9500), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
      }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Box(
        modifier = Modifier
          .testTag("expanded_call_decline_button")
          .size(38.dp)
          .clip(CircleShape)
          .background(Color(0xFFFF3B30))
          .clickable(onClick = onDecline),
        contentAlignment = Alignment.Center
      ) {
        Icon(Icons.Default.CallEnd, contentDescription = "Decline", tint = Color.White, modifier = Modifier.size(18.dp))
      }

      if (callState.phase == CallPhase.INCOMING_RINGING) {
        Box(
          modifier = Modifier
            .testTag("expanded_call_answer_button")
            .size(38.dp)
            .clip(CircleShape)
            .background(Color(0xFF34C759))
            .clickable(onClick = onAnswer),
          contentAlignment = Alignment.Center
        ) {
          Icon(Icons.Default.Call, contentDescription = "Answer", tint = Color.White, modifier = Modifier.size(18.dp))
        }
      }
    }
  }
}

/**
 * Battery Charging Expanded Card (Screenshot 3)
 */
@Composable
fun ExpandedBatteryView(batteryState: BatteryState) {
  val color = if (batteryState.isLowAlert) Color(0xFFFF453A) else RealmeGreen
  val titleText = when {
    batteryState.isLowAlert -> "بطارية منخفضة"
    batteryState.isFullAlert -> "اكتمل الشحن"
    batteryState.chargingWatts >= 0.5f -> String.format(Locale.US, "%.1f W", batteryState.chargingWatts)
    else -> "${batteryState.percentage}%"
  }
  val telemetryParts = buildList {
    if (batteryState.chargingWatts >= 0.5f && (batteryState.isLowAlert || batteryState.isFullAlert)) {
      add(String.format(Locale.US, "%.1f W", batteryState.chargingWatts))
    }
    if (batteryState.temperatureC > 0f) {
      add(String.format(Locale.US, "%.1f°C", batteryState.temperatureC))
    }
  }

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween
  ) {
    Row(
      modifier = Modifier.weight(1f),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      Box(
        modifier = Modifier
          .size(44.dp)
          .clip(CircleShape)
          .background(color.copy(alpha = 0.2f)),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = if (batteryState.isLowAlert) Icons.Default.BatteryAlert else Icons.Default.BatteryChargingFull,
          contentDescription = null,
          tint = color,
          modifier = Modifier.size(24.dp)
        )
      }

      Column(modifier = Modifier.weight(1f)) {
        Text(titleText, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        if (telemetryParts.isNotEmpty()) {
          Text(
            text = telemetryParts.joinToString(" • "),
            color = TextSecondary,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }
    }

    Spacer(modifier = Modifier.width(8.dp))

    Text(
      text = "${batteryState.percentage}%",
      color = color,
      fontSize = 24.sp,
      fontWeight = FontWeight.ExtraBold
    )
  }
}
