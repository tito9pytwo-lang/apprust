package com.example.island

import android.graphics.Bitmap
import java.util.Locale

data class BatteryState(
  val isCharging: Boolean = false,
  val percentage: Int = 85,
  val isLow: Boolean = false,
  val pluggedType: String = "",
  val isLowAlert: Boolean = false,
  val isFullAlert: Boolean = false,
  val isAlertActive: Boolean = false,
  val temperatureC: Float = 0f,
  val chargingWatts: Float = 0f,
  val currentMa: Int = 0,
  val voltageV: Float = 0f,
  val chargeSpeedLabel: String = "",
  val chargeTierIndex: Int = 0,
  val isPowerSaveMode: Boolean = false,
  val lastEventTime: Long = 0L
)

enum class CallPhase {
  INCOMING_RINGING,
  OUTGOING_RINGING,
  ONGOING
}

data class CallState(
  val isActive: Boolean = false,
  val callerName: String = "Incoming Call",
  val callerNumber: String = "Mobile",
  val durationSeconds: Int = 0,
  val isIncoming: Boolean = true,
  val phase: CallPhase = if (isIncoming) CallPhase.INCOMING_RINGING else CallPhase.ONGOING,
  val packageName: String = "",
  val notificationKey: String = ""
) {
  val isOutgoingRinging: Boolean
    get() = phase == CallPhase.OUTGOING_RINGING

  val isConnectedOngoing: Boolean
    get() = phase == CallPhase.ONGOING

  fun formatDuration(): String {
    val mins = durationSeconds / 60
    val secs = durationSeconds % 60
    return String.format(Locale.US, "%02d:%02d", mins, secs)
  }
}

data class TimerState(
  val isActive: Boolean = false,
  val isRunning: Boolean = false,
  val remainingSeconds: Int = 0,
  val totalSeconds: Int = 0,
  val title: String = "المؤقت",
  val isStopwatch: Boolean = false,
  val elapsedSeconds: Int = 0,
  val targetEndTimeMs: Long = 0L,
  val sourcePackage: String = "",
  val notificationKey: String = ""
) {
  fun formatRemaining(): String {
    val secValue = if (isStopwatch) elapsedSeconds else remainingSeconds
    return formatSeconds(secValue)
  }

  private fun formatSeconds(totalSec: Int): String {
    val safe = totalSec.coerceAtLeast(0)
    val hrs = safe / 3600
    val mins = (safe % 3600) / 60
    val secs = safe % 60
    return if (hrs > 0) {
      String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
    } else {
      String.format(Locale.US, "%02d:%02d", mins, secs)
    }
  }
}

data class NotificationEvent(
  val id: Long = System.currentTimeMillis(),
  val packageName: String = "",
  val appName: String = "",
  val title: String = "",
  val text: String = "",
  val timestamp: Long = System.currentTimeMillis()
)

data class BluetoothState(
  val isConnected: Boolean = false,
  val isAlertActive: Boolean = false,
  val deviceName: String = "Bluetooth Audio",
  val batteryPct: Int = -1,
  val timestamp: Long = 0L
)

data class FlashlightState(
  val isOn: Boolean = false
)

enum class SoundMode(val labelAr: String, val badgeAr: String) {
  RING("وضع الرنين", "رنين"),
  VIBRATE("وضع الاهتزاز", "اهتزاز"),
  SILENT("الوضع الصامت", "صامت"),
  MUTED_DND("مكتوم • عدم الإزعاج", "مكتوم")
}

data class RingerState(
  val isActive: Boolean = false,
  val mode: SoundMode = SoundMode.RING,
  val timestamp: Long = 0L
) {
  val isSilent: Boolean get() = mode != SoundMode.RING
}

data class DownloadState(
  val isActive: Boolean = false,
  val key: String = "",
  val appName: String = "",
  val title: String = "",
  val progress: Int = 0,
  val max: Int = 100,
  val isIndeterminate: Boolean = false,
  val timestamp: Long = 0L
) {
  val percent: Int
    get() = if (max > 0) ((progress * 100f) / max).toInt().coerceIn(0, 100) else 0
}

data class NavigationState(
  val isActive: Boolean = false,
  val key: String = "",
  val packageName: String = "",
  val appName: String = "",
  val instruction: String = "",
  val distanceOrStreet: String = "",
  val etaText: String = "",
  val directionIcon: Bitmap? = null,
  val timestamp: Long = 0L
)

data class PrivacyState(
  val isCameraInUse: Boolean = false,
  val isMicInUse: Boolean = false,
  val isVoiceRecorderActive: Boolean = false,
  val recorderKey: String = "",
  val recorderPackage: String = "",
  val recorderAppName: String = "",
  val recorderTitle: String = "",
  val elapsedSeconds: Int = 0,
  val isRecorderRunning: Boolean = false,
  val timestamp: Long = 0L
) {
  val hasAnyActivity: Boolean
    get() = isCameraInUse || isMicInUse || isVoiceRecorderActive

  fun formatElapsed(): String {
    val safe = elapsedSeconds.coerceAtLeast(0)
    val hrs = safe / 3600
    val mins = (safe % 3600) / 60
    val secs = safe % 60
    return if (hrs > 0) {
      String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
    } else {
      String.format(Locale.US, "%02d:%02d", mins, secs)
    }
  }
}

enum class NetworkEventType {
  WIFI_CONNECTED,
  MOBILE_DATA,
  NO_INTERNET,
  AIRPLANE_ON,
  AIRPLANE_OFF,
  HOTSPOT_ON,
  HOTSPOT_OFF
}

data class NetworkState(
  val isActive: Boolean = false,
  val type: NetworkEventType = NetworkEventType.WIFI_CONNECTED,
  val title: String = "",
  val subtitle: String = "",
  val timestamp: Long = 0L
)

data class VolumeState(
  val isActive: Boolean = false,
  val volume: Int = 0,
  val maxVolume: Int = 15,
  val isMuted: Boolean = false,
  val timestamp: Long = 0L
) {
  val percent: Int
    get() = if (maxVolume > 0) ((volume * 100f) / maxVolume).toInt().coerceIn(0, 100) else 0
}

data class SleepTimerState(
  val isActive: Boolean = false,
  val totalSeconds: Int = 0,
  val remainingSeconds: Int = 0
) {
  fun formatRemaining(): String {
    val safe = remainingSeconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return String.format(Locale.US, "%02d:%02d", mins, secs)
  }
}

data class NextAlarmState(
  val hasAlarm: Boolean = false,
  val triggerTimeMs: Long = 0L,
  val formattedTime: String = "",
  val isUrgent: Boolean = false
)

data class HourlyWeatherItem(
  val hourLabel: String = "",
  val tempC: Int = 0,
  val weatherCode: Int = 0
)

data class WeatherState(
  val isLoaded: Boolean = false,
  val isLoading: Boolean = false,
  val isAlertActive: Boolean = false,
  val cityName: String = "",
  val actualCityName: String = "",
  val isCustomCity: Boolean = false,
  val resolvedCoordinatesLabel: String = "",
  val temperatureC: Int = 0,
  val conditionAr: String = "",
  val weatherCode: Int = 0,
  val isDay: Boolean = true,
  val windSpeedKmh: Int = 0,
  val humidityPct: Int = 0,
  val sunriseText: String = "",
  val sunsetText: String = "",
  val sunriseProgress: Float = 0.5f,
  val utcOffsetSeconds: Int? = null,
  val dateLabel: String = "",
  val isWarning: Boolean = false,
  val hourlyForecast: List<HourlyWeatherItem> = emptyList(),
  val errorMessage: String? = null,
  val lastUpdatedMs: Long = 0L
)

data class DailyStepRecord(
  val dateKey: String = "",
  val steps: Int = 0,
  val stars: Int = 0
)

data class StepsState(
  val isActive: Boolean = false,
  val isAlertActive: Boolean = false,
  val steps: Int = 0,
  val dailyGoal: Int = 6000,
  val distanceKm: Float = 0f,
  val caloriesKcal: Int = 0,
  val activeSeconds: Int = 0,
  val isPaused: Boolean = false,
  val hasHardwareSensor: Boolean = true,
  val timestamp: Long = 0L,
  val starsToday: Int = 0,
  val totalRewardStars: Int = 0,
  val nextStarTargetSteps: Int = 1500,
  val nextStarStepsRemaining: Int = 1500,
  val recentHistory: List<DailyStepRecord> = emptyList()
) {
  val goalFraction: Float
    get() = if (dailyGoal > 0) (steps.toFloat() / dailyGoal).coerceIn(0f, 1f) else 0f

  val goalDistanceKm: Float
    get() = (dailyGoal * 0.762f) / 1000f

  fun formatActiveDuration(): String {
    val safe = activeSeconds.coerceAtLeast(0)
    val hrs = safe / 3600
    val mins = (safe % 3600) / 60
    val secs = safe % 60
    return if (hrs > 0) {
      String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
    } else {
      String.format(Locale.US, "%02d:%02d", mins, secs)
    }
  }
}

data class CompassState(
  val isActive: Boolean = false,
  val azimuthDeg: Float = 0f,
  val directionAr: String = "شمال",
  val hasSensor: Boolean = true,
  val qiblaBearingDeg: Float = 0f,
  val isFacingQibla: Boolean = false
)

data class PrayerTimeItem(
  val key: String = "",
  val nameAr: String = "",
  val timeFormatted: String = "",
  val triggerTimeMs: Long = 0L,
  val isPassed: Boolean = false,
  val isNext: Boolean = false
)

data class PrayerTimesState(
  val isLoaded: Boolean = false,
  val isAlertActive: Boolean = false,
  val isPreAdhanAlert: Boolean = false,
  val isFriday: Boolean = false,
  val cityName: String = "مكة المكرمة",
  val nextPrayerNameAr: String = "الظهر",
  val nextPrayerTimeFormatted: String = "12:15",
  val remainingMinutes: Int = 0,
  val remainingLabel: String = "",
  val qiblaBearingDeg: Float = 0f,
  val prayers: List<PrayerTimeItem> = emptyList(),
  val lastUpdatedMs: Long = 0L
)

data class FocusState(
  val isActive: Boolean = false,
  val isRunning: Boolean = false,
  val isBreak: Boolean = false,
  val totalSeconds: Int = 1500,
  val remainingSeconds: Int = 0
) {
  fun formatRemaining(): String {
    val safe = remainingSeconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return String.format(Locale.US, "%02d:%02d", mins, secs)
  }
}

data class DeliveryState(
  val isActive: Boolean = false,
  val key: String = "",
  val packageName: String = "",
  val appName: String = "",
  val statusTitle: String = "",
  val detailText: String = "",
  val etaText: String = "",
  val progressPct: Int = -1,
  val timestamp: Long = 0L
)

enum class FootballMatchPhase {
  SCHEDULED,
  LIVE_PLAY,
  HALFTIME,
  STOPPED,
  FINISHED
}

enum class FootballEventType {
  GOAL,
  GOAL_DISALLOWED,
  HALFTIME,
  STOPPED,
  FULL_TIME,
  KICKOFF_SOON,
  KICKOFF
}

enum class FootballScoringSide {
  HOME,
  AWAY,
  BOTH
}

data class FootballMatchEvent(
  val id: Long = System.currentTimeMillis(),
  val matchId: String = "",
  val type: FootballEventType = FootballEventType.GOAL,
  val titleAr: String = "",
  val subtitleAr: String = "",
  val homeTeam: String = "",
  val awayTeam: String = "",
  val homeScore: Int = 0,
  val awayScore: Int = 0,
  val scoringSide: FootballScoringSide? = null,
  val timestampMs: Long = System.currentTimeMillis()
)

data class FootballMatchItem(
  val id: String = "",
  val leagueNameAr: String = "",
  val homeTeam: String = "",
  val awayTeam: String = "",
  val homeLogoUrl: String = "",
  val awayLogoUrl: String = "",
  val homeAbbrev: String = "",
  val awayAbbrev: String = "",
  val homeScore: Int = 0,
  val awayScore: Int = 0,
  val minuteOrStatus: String = "",
  val isLive: Boolean = false,
  val isFinished: Boolean = false,
  val matchPhase: FootballMatchPhase = FootballMatchPhase.SCHEDULED,
  val clockSeconds: Int = -1,
  val serverClockSeconds: Int = -1,
  val isStoppageTime: Boolean = false,
  val kickoffTimeMs: Long = -1L,
  val isPreMatchSoon: Boolean = false,
  val leagueCode: String = ""
) {
  fun formattedLiveTime(): String {
    if (matchPhase == FootballMatchPhase.LIVE_PLAY && clockSeconds >= 0 && !isStoppageTime) {
      val mins = clockSeconds / 60
      val secs = clockSeconds % 60
      return String.format(Locale.US, "%02d:%02d", mins, secs)
    }
    return minuteOrStatus
  }
}

data class FootballState(
  val isLoaded: Boolean = false,
  val isLoading: Boolean = false,
  val isAlertActive: Boolean = false,
  val leagueCode: String = "uefa.champions",
  val leagueNameAr: String = "دوري الأبطال",
  val matches: List<FootballMatchItem> = emptyList(),
  val selectedIndex: Int = 0,
  val activeEvent: FootballMatchEvent? = null,
  val errorMessage: String? = null,
  val lastUpdatedMs: Long = 0L,
  val previewUntilMs: Long = 0L
) {
  val currentMatch: FootballMatchItem?
    get() = matches.getOrNull(selectedIndex.coerceIn(0, (matches.size - 1).coerceAtLeast(0)))
}

enum class IslandActiveCard {
  MUSIC,
  BATTERY,
  CALL,
  TIMER,
  SLEEP_TIMER,
  STEPS,
  WEATHER,
  PRAYER,
  DELIVERY,
  FOOTBALL,
  COMPASS,
  FOCUS,
  NAVIGATION,
  PRIVACY,
  NETWORK,
  VOLUME,
  NOTIFICATION,
  BLUETOOTH,
  FLASHLIGHT,
  RINGER,
  DOWNLOAD,
  QUICK_CONTROLS,
  CLOCK
}

enum class MorphActivityKind {
  MUSIC,
  NAVIGATION,
  TIMER,
  RECORDER,
  DELIVERY
}

data class AppToCapsuleMorphState(
  val seq: Long = 0L,
  val kind: MorphActivityKind = MorphActivityKind.MUSIC,
  val sourcePackage: String = "",
  val sourceAppName: String = "",
  val trackTitle: String = "",
  val trackArtist: String = "",
  val albumArt: Bitmap? = null,
  val durationMs: Long = 0L,
  val currentPositionMs: Long = 0L,
  val isPlaying: Boolean = true,
  val badgeText: String = "",
  val accentColorOverrideArgb: Int? = null,
  val startedAtMs: Long = System.currentTimeMillis(),
  val durationTotalMs: Long = 1080L,
  val isPreview: Boolean = false
)

