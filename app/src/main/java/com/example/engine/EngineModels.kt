package com.example.engine

import com.example.data.CapsuleSettings
import com.example.island.CallPhase
import com.example.island.IslandActiveCard
import com.example.ui.capsule.CapsuleMode

enum class EngineEventType(val code: Int) {
  // 17 Core Required Events
  MUSIC_STARTED(1),
  MUSIC_PAUSED(2),
  MUSIC_RESUMED(3),
  MUSIC_STOPPED(4),
  TRACK_CHANGED(5),
  PLAYBACK_PROGRESS(6),
  NOTIFICATION_RECEIVED(7),
  CALL_STARTED(8),
  CALL_ENDED(9),
  FLASHLIGHT_ENABLED(10),
  FLASHLIGHT_DISABLED(11),
  CAPSULE_EXPANDED(12),
  CAPSULE_COLLAPSED(13),
  CAPSULE_DISMISSED(14),
  SERVICE_RESTARTED(15),
  APP_FOREGROUND(16),
  APP_BACKGROUND(17),

  // Extended Domain Events
  BATTERY_UPDATED(18),
  NETWORK_UPDATED(19),
  VOLUME_UPDATED(20),
  RINGER_UPDATED(21),
  BLUETOOTH_UPDATED(22),
  TIMER_UPDATED(23),
  TIMER_CLEARED(24),
  SLEEP_TIMER_UPDATED(25),
  FOCUS_UPDATED(26),
  WEATHER_UPDATED(27),
  PRAYER_UPDATED(28),
  FOOTBALL_UPDATED(29),
  NAVIGATION_UPDATED(30),
  DELIVERY_UPDATED(31),
  PRIVACY_UPDATED(32),
  DOWNLOAD_UPDATED(33),
  STEPS_UPDATED(34),
  COMPASS_UPDATED(35),
  CLOCK_UPDATED(36),
  CARD_SUPPRESSED(37),
  CARD_SELECTED(38),
  MORPH_TRIGGERED(39),
  MORPH_CLEARED(40),
  CAPSULE_RESTORED(41),
  SCREEN_ORIENTATION_CHANGED(42),
  ACTIVE_COORDINATOR_CHANGED(43)
}

enum class EnginePriority(val code: Int) {
  AUTO(0),
  LOW(1),
  NORMAL(2),
  HIGH(3),
  CRITICAL(4)
}

enum class ServiceCoordinatorKind(val code: Int) {
  NONE(0),
  ACCESSIBILITY(1),
  OVERLAY(2);

  companion object {
    fun fromCode(code: Int): ServiceCoordinatorKind =
      entries.firstOrNull { it.code == code } ?: NONE
  }
}

enum class EngineCapsuleVisibilityMode(val code: Int) {
  HIDDEN(0),
  MINI(1),
  EXPANDED(2),
  DISMISSED_TO_NOTIFICATION(3);

  fun toCapsuleModeOrNull(): CapsuleMode? = when (this) {
    MINI -> CapsuleMode.MINI
    EXPANDED -> CapsuleMode.EXPANDED
    HIDDEN, DISMISSED_TO_NOTIFICATION -> null
  }

  companion object {
    fun fromCode(code: Int): EngineCapsuleVisibilityMode =
      entries.firstOrNull { it.code == code } ?: HIDDEN
  }
}

data class EngineSnapshot(
  val stateVersion: Long = 1L,
  val mode: EngineCapsuleVisibilityMode = EngineCapsuleVisibilityMode.HIDDEN,
  val primaryMiniCard: IslandActiveCard? = null,
  val secondaryMiniCard: IslandActiveCard? = null,
  val selectedCard: IslandActiveCard = IslandActiveCard.MUSIC,
  val expandedTab: IslandActiveCard = IslandActiveCard.MUSIC,
  val suppressedMask: Long = 0L,
  val activityEventSeq: Long = 0L,
  val playbackStatusCode: Int = 0, // 0=Stopped, 1=Paused, 2=Playing
  val trackEpoch: Long = 0L,
  val mediaVersion: Long = 0L,
  val estimatedPositionMs: Long = 0L,
  val durationMs: Long = 0L,
  val isCurrentTrackDismissed: Boolean = false,
  val capsuleVisible: Boolean = false,
  val isExpanded: Boolean = false,
  val isVibrant: Boolean = false,
  val shouldRunAuraTicker: Boolean = false,
  val shouldRunWaveformTicker: Boolean = false,
  val openAnimStyle: Int = 0,
  val auraStyle: Int = 1,
  val visualizerStyle: Int = 0,
  val morphImpactSeq: Long = 0L,
  val goalBurstSeq: Long = 0L,
  val liquidSplitSeq: Long = 0L,
  val volumePulseSeq: Long = 0L,
  val morphActive: Boolean = false,
  val activeCoordinator: ServiceCoordinatorKind = ServiceCoordinatorKind.NONE,
  val appInForeground: Boolean = false,
  val isScreenOn: Boolean = true,
  val isLandscape: Boolean = false,
  val callActive: Boolean = false,
  val callPhase: CallPhase = CallPhase.ONGOING,
  val flashlightOn: Boolean = false,
  val transientAlertMask: Long = 0L,
  val serviceRestartCount: Long = 0L
) {
  val isDismissedToNotification: Boolean
    get() = mode == EngineCapsuleVisibilityMode.DISMISSED_TO_NOTIFICATION

  val isMusicPlaying: Boolean
    get() = playbackStatusCode == 2

  fun suppressedCardsSet(): Set<IslandActiveCard> {
    if (suppressedMask == 0L) return emptySet()
    val out = mutableSetOf<IslandActiveCard>()
    for (card in IslandActiveCard.entries) {
      if ((suppressedMask and (1L shl card.ordinal)) != 0L) {
        out.add(card)
      }
    }
    return out
  }

  fun hasPendingTimedState(): Boolean {
    return transientAlertMask != 0L ||
      morphActive ||
      isExpanded ||
      (callActive && callPhase == CallPhase.ONGOING) ||
      isMusicPlaying
  }

  companion object {
    const val SNAPSHOT_ARRAY_LEN = 36

    fun fromLongArray(arr: LongArray): EngineSnapshot {
      if (arr.size < SNAPSHOT_ARRAY_LEN) return EngineSnapshot()
      val entries = IslandActiveCard.entries
      fun cardAt(idx: Int): IslandActiveCard? =
        if (idx in entries.indices) entries[idx] else null

      val phase = when (arr[32].toInt()) {
        1 -> CallPhase.INCOMING_RINGING
        2 -> CallPhase.OUTGOING_RINGING
        else -> CallPhase.ONGOING
      }

      return EngineSnapshot(
        stateVersion = arr[0],
        mode = EngineCapsuleVisibilityMode.fromCode(arr[1].toInt()),
        primaryMiniCard = cardAt(arr[2].toInt()),
        secondaryMiniCard = cardAt(arr[3].toInt()),
        selectedCard = cardAt(arr[4].toInt()) ?: IslandActiveCard.MUSIC,
        expandedTab = cardAt(arr[5].toInt()) ?: IslandActiveCard.MUSIC,
        suppressedMask = arr[6],
        activityEventSeq = arr[7],
        playbackStatusCode = arr[8].toInt(),
        trackEpoch = arr[9],
        mediaVersion = arr[10],
        estimatedPositionMs = arr[11],
        durationMs = arr[12],
        isCurrentTrackDismissed = arr[13] != 0L,
        capsuleVisible = arr[14] != 0L,
        isExpanded = arr[15] != 0L,
        isVibrant = arr[16] != 0L,
        shouldRunAuraTicker = arr[17] != 0L,
        shouldRunWaveformTicker = arr[18] != 0L,
        openAnimStyle = arr[19].toInt(),
        auraStyle = arr[20].toInt(),
        visualizerStyle = arr[21].toInt(),
        morphImpactSeq = arr[22],
        goalBurstSeq = arr[23],
        liquidSplitSeq = arr[24],
        volumePulseSeq = arr[25],
        morphActive = arr[26] != 0L,
        activeCoordinator = ServiceCoordinatorKind.fromCode(arr[27].toInt()),
        appInForeground = arr[28] != 0L,
        isScreenOn = arr[29] != 0L,
        isLandscape = arr[30] != 0L,
        callActive = arr[31] != 0L,
        callPhase = phase,
        flashlightOn = arr[33] != 0L,
        transientAlertMask = arr[34],
        serviceRestartCount = arr[35]
      )
    }
  }
}

data class EngineDiagnostics(
  val stateVersion: Long = 0L,
  val totalEnqueued: Long = 0L,
  val deduplicatedCount: Long = 0L,
  val outOfOrderDropped: Long = 0L,
  val cancelledCount: Long = 0L,
  val activeQueueLen: Long = 0L,
  val mediaVersion: Long = 0L,
  val trackEpoch: Long = 0L,
  val serviceRestartCount: Long = 0L,
  val recoveryCount: Long = 0L,
  val activeCoordinatorCode: Int = 0,
  val nativeLoaded: Boolean = false
) {
  companion object {
    fun fromLongArray(arr: LongArray?, nativeLoaded: Boolean): EngineDiagnostics {
      if (arr == null || arr.size < 11) {
        return EngineDiagnostics(nativeLoaded = nativeLoaded)
      }
      return EngineDiagnostics(
        stateVersion = arr[0],
        totalEnqueued = arr[1],
        deduplicatedCount = arr[2],
        outOfOrderDropped = arr[3],
        cancelledCount = arr[4],
        activeQueueLen = arr[5],
        mediaVersion = arr[6],
        trackEpoch = arr[7],
        serviceRestartCount = arr[8],
        recoveryCount = arr[9],
        activeCoordinatorCode = arr[10].toInt(),
        nativeLoaded = nativeLoaded
      )
    }
  }
}

fun CapsuleSettings.toPackedEngineConfig(): LongArray = longArrayOf(
  if (serviceEnabled) 1L else 0L,
  if (showWhenIdle) 1L else 0L,
  if (hideInLandscape) 1L else 0L,
  if (enableDualCapsule) 1L else 0L,
  autoCollapseSeconds.toLong(),
  auraAnimationIndex.toLong(),
  openAnimationIndex.toLong(),
  visualizerStyleIndex.toLong(),
  if (enableBatteryAlerts) 1L else 0L,
  if (enableCallAlerts) 1L else 0L,
  if (enableTimer) 1L else 0L,
  if (enableNotifications) 1L else 0L,
  if (enableBluetoothAlerts) 1L else 0L,
  if (enableFlashlightAlert) 1L else 0L,
  if (enableRingerAlerts) 1L else 0L,
  if (enableDownloadProgress) 1L else 0L,
  if (enableNavigationAlerts) 1L else 0L,
  if (enablePrivacyAlerts) 1L else 0L,
  if (enableNetworkAlerts) 1L else 0L,
  if (enableVolumeAlerts) 1L else 0L,
  if (enableStepsCounter) 1L else 0L,
  if (pinStepsInCapsule) 1L else 0L,
  if (enableWeatherAlerts) 1L else 0L,
  if (pinWeatherInCapsule) 1L else 0L,
  if (enableCompass) 1L else 0L,
  if (enableFocusTimer) 1L else 0L,
  if (enableDeliveryAlerts) 1L else 0L,
  if (enableFootballScores) 1L else 0L,
  if (pinFootballInCapsule) 1L else 0L,
  if (enablePrayerAlerts) 1L else 0L,
  if (pinPrayerInCapsule) 1L else 0L,
  if (enableGoalCelebrationBurst) 1L else 0L
)
