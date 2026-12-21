package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Thunderstorm
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.ui.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.data.CapsuleSettingsManager
import com.example.data.FavoriteTracksManager
import com.example.island.CallManager
import com.example.island.CompassSensorManager
import com.example.island.IslandActiveCard
import com.example.island.IslandStateManager
import com.example.island.NetworkEventType
import com.example.island.SoundMode
import com.example.island.StepCounterManager
import com.example.island.StepsState
import com.example.island.WeatherRepository
import com.example.media.AlbumColorExtractor
import com.example.media.MediaSessionHolder
import com.example.media.MediaTrackInfo
import com.example.ui.theme.withCustomOverrides
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Before
  fun resetState() {
    IslandStateManager.clearAllTransientStates()
  }

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Dynamic Capsule", appName)
  }

  @Test
  fun `test settings manager persistence with negative and positive offset`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val settingsManager = CapsuleSettingsManager.getInstance(context)

    settingsManager.updateNotchOffsetY(-150)
    assertEquals(-150, settingsManager.settings.value.notchOffsetYDp)

    settingsManager.updateNotchOffsetY(150)
    assertEquals(150, settingsManager.settings.value.notchOffsetYDp)

    settingsManager.updateNotchOffsetY(-35)
    assertEquals(-35, settingsManager.settings.value.notchOffsetYDp)

    settingsManager.updateNotchOffsetY(0)
    assertEquals(0, settingsManager.settings.value.notchOffsetYDp)

    settingsManager.updateShowWhenIdle(false)
    assertFalse(settingsManager.settings.value.showWhenIdle)

    settingsManager.updateAccentColorIndex(2)
    assertEquals(2, settingsManager.settings.value.accentColorIndex)
  }

  @Test
  fun `test call state immediate termination on CALL_STATE_IDLE and decline`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    IslandStateManager.initialize(context)

    // Start incoming call
    IslandStateManager.startCall("Sarah Connor", "0123456789", isIncoming = true)
    assertTrue(IslandStateManager.callState.value.isActive)
    assertTrue(IslandStateManager.callState.value.isIncoming)

    // Simulate TelephonyManager reporting CALL_STATE_IDLE (call declined or ended)
    IslandStateManager.handleTelephonyState(android.telephony.TelephonyManager.CALL_STATE_IDLE)
    assertFalse("Call state must terminate immediately when phone is idle", IslandStateManager.callState.value.isActive)

    // Start another call and decline it
    IslandStateManager.startCall("John Smith", "987654321", isIncoming = true)
    assertTrue(IslandStateManager.callState.value.isActive)
    IslandStateManager.declineCall(context)
    assertFalse("Call state must terminate immediately when declined", IslandStateManager.callState.value.isActive)
  }

  @Test
  fun `test estimated position bounds and stability`() {
    val now = android.os.SystemClock.elapsedRealtime()
    val track = MediaTrackInfo(
      title = "Test Song",
      artist = "Artist",
      durationMs = 200000L,
      currentPositionMs = 50000L,
      isPlaying = true,
      lastUpdateTime = now
    )

    // Position at now should be close to base
    val estimated = track.getEstimatedPositionMs()
    assertTrue(estimated in 50000L..50050L)

    // When paused, estimated position should equal currentPositionMs exactly
    val pausedTrack = track.copy(isPlaying = false)
    assertEquals(50000L, pausedTrack.getEstimatedPositionMs())
  }

  @Test
  fun `test media track info formatting`() {
    val track = MediaTrackInfo(
      title = "Far closer",
      artist = "David",
      durationMs = 236000L,
      currentPositionMs = 174000L,
      isPlaying = false
    )

    assertEquals("03:56", track.formatTime(track.durationMs))
    assertEquals("02:54", track.formatTime(track.currentPositionMs))
  }

  @Test
  fun `test demo track activation`() {
    MediaSessionHolder.startDemoTrack()
    val track = MediaSessionHolder.currentTrack.value
    assertNotNull(track)
    assertTrue(track!!.isPlaying)
    assertEquals("Realme Cyber Pulse", track.title)
    MediaSessionHolder.stopDemoTrack()
  }

  @Test
  fun `test island state manager and activity detection`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    IslandStateManager.initialize(context)

    // When idle and no music
    assertFalse(IslandStateManager.hasAnyActiveActivity(null))

    // When torch is turned on
    IslandStateManager.turnOnFlashlight(context)
    assertTrue(IslandStateManager.flashlightState.value.isOn)
    assertTrue(IslandStateManager.hasAnyActiveActivity(null))

    // Turn torch off
    IslandStateManager.turnOffFlashlight(context)
    assertFalse(IslandStateManager.flashlightState.value.isOn)

    // When timer is started
    IslandStateManager.startTimer(60, "Tea Timer")
    assertTrue(IslandStateManager.timerState.value.isRunning)
    assertTrue(IslandStateManager.hasAnyActiveActivity(null))
    IslandStateManager.cancelTimer()

    // When call is active
    IslandStateManager.startCall("John Doe", "0123456789", isIncoming = true)
    assertTrue(IslandStateManager.callState.value.isActive)
    assertTrue(IslandStateManager.hasAnyActiveActivity(null))
    IslandStateManager.endCall()
    assertFalse(IslandStateManager.callState.value.isActive)
  }

  @Test
  fun `test external clock timer sync and paused state activity`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    IslandStateManager.initialize(context)

    val futureEnd = System.currentTimeMillis() + 120_000L
    IslandStateManager.updateExternalTimer(
      key = "0|com.google.android.deskclock|1|null|1001",
      pkg = "com.google.android.deskclock",
      title = "مؤقت المطبخ",
      remainingSeconds = 120,
      targetEndTimeMs = futureEnd,
      isRunning = true,
      isStopwatch = false
    )

    assertTrue(IslandStateManager.timerState.value.isActive)
    assertTrue(IslandStateManager.timerState.value.isRunning)
    assertEquals(120, IslandStateManager.timerState.value.totalSeconds)
    assertEquals(IslandActiveCard.TIMER, IslandStateManager.activeCard.value)
    assertTrue(IslandStateManager.hasAnyActiveActivity(null))

    // Simulate OEM second-by-second update: totalSeconds must remain preserved at 120
    IslandStateManager.updateExternalTimer(
      key = "0|com.google.android.deskclock|1|null|1001",
      pkg = "com.google.android.deskclock",
      title = "مؤقت المطبخ",
      remainingSeconds = 95,
      targetEndTimeMs = System.currentTimeMillis() + 95_000L,
      isRunning = true,
      isStopwatch = false
    )
    assertEquals(120, IslandStateManager.timerState.value.totalSeconds)

    // Pausing timer must keep isActive true so capsule stays visible
    IslandStateManager.toggleTimerPause()
    assertFalse(IslandStateManager.timerState.value.isRunning)
    assertTrue(IslandStateManager.timerState.value.isActive)
    assertTrue(IslandStateManager.hasAnyActiveActivity(null))

    // Removing notification clears the external timer cleanly
    IslandStateManager.cancelExternalTimer("0|com.google.android.deskclock|1|null|1001")
    assertFalse(IslandStateManager.timerState.value.isActive)
  }

  @Test
  fun `test 4-state sound mode transitions`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    IslandStateManager.initialize(context)

    IslandStateManager.showRingerMode(SoundMode.VIBRATE)
    assertEquals(SoundMode.VIBRATE, IslandStateManager.currentSoundMode.value)
    assertTrue(IslandStateManager.ringerState.value.isActive)
    assertTrue(IslandStateManager.ringerState.value.isSilent)
    assertEquals(IslandActiveCard.RINGER, IslandStateManager.activeCard.value)

    IslandStateManager.showRingerMode(SoundMode.SILENT)
    assertEquals(SoundMode.SILENT, IslandStateManager.currentSoundMode.value)
    assertTrue(IslandStateManager.ringerState.value.isSilent)

    IslandStateManager.showRingerMode(SoundMode.MUTED_DND)
    assertEquals(SoundMode.MUTED_DND, IslandStateManager.currentSoundMode.value)
    assertTrue(IslandStateManager.ringerState.value.isSilent)

    IslandStateManager.showRingerMode(SoundMode.RING)
    assertEquals(SoundMode.RING, IslandStateManager.currentSoundMode.value)
    assertFalse(IslandStateManager.ringerState.value.isSilent)

    IslandStateManager.dismissRinger()
    assertFalse(IslandStateManager.ringerState.value.isActive)
  }

  @Test
  fun `test download progress tracking and completion cleanup`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    IslandStateManager.initialize(context)

    IslandStateManager.updateDownloadProgress(
      key = "0|com.android.vending|42|null|1002",
      appName = "Google Play",
      title = "Downloading update",
      progress = 45,
      max = 100,
      indeterminate = false
    )

    assertTrue(IslandStateManager.downloadState.value.isActive)
    assertEquals(45, IslandStateManager.downloadState.value.percent)
    assertEquals(IslandActiveCard.DOWNLOAD, IslandStateManager.activeCard.value)
    assertTrue(IslandStateManager.hasAnyActiveActivity(null))

    IslandStateManager.clearDownloadProgress("0|com.android.vending|42|null|1002")
    assertFalse(IslandStateManager.downloadState.value.isActive)
  }

  @Test
  fun `test navigation state and voice recorder privacy state`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    IslandStateManager.initialize(context)

    // Google Maps Navigation (API-free notification parsing state)
    IslandStateManager.updateNavigation(
      key = "0|com.google.android.apps.maps|10|nav|100",
      pkg = "com.google.android.apps.maps",
      appName = "Maps",
      instruction = "200 م",
      distanceOrStreet = "انعطف يميناً إلى شارع الملك فهد",
      etaText = "12 دقيقة • 5 كم"
    )
    assertTrue(IslandStateManager.navigationState.value.isActive)
    assertEquals(IslandActiveCard.NAVIGATION, IslandStateManager.activeCard.value)
    assertTrue(IslandStateManager.hasAnyActiveActivity(null))

    IslandStateManager.clearNavigation("0|com.google.android.apps.maps|10|nav|100")
    assertFalse(IslandStateManager.navigationState.value.isActive)

    // Voice Recorder Privacy State
    IslandStateManager.updateVoiceRecorder(
      key = "0|com.coloros.soundrecorder|5|rec|100",
      pkg = "com.coloros.soundrecorder",
      appName = "المسجل",
      title = "تسجيل صوتي",
      elapsedSeconds = 15,
      isRunning = true
    )
    assertTrue(IslandStateManager.privacyState.value.isVoiceRecorderActive)
    assertEquals("00:15", IslandStateManager.privacyState.value.formatElapsed())
    assertTrue(IslandStateManager.hasAnyActiveActivity(null))

    IslandStateManager.toggleVoiceRecorderPause()
    assertFalse(IslandStateManager.privacyState.value.isRecorderRunning)

    IslandStateManager.clearVoiceRecorder("0|com.coloros.soundrecorder|5|rec|100")
    assertFalse(IslandStateManager.privacyState.value.isVoiceRecorderActive)
  }

  @Test
  fun `test dual split capsule activity switching and excluded packages persistence`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    IslandStateManager.initialize(context)
    val settingsManager = CapsuleSettingsManager.getInstance(context)

    // Test App Notification Filter persistence
    settingsManager.setPackageExcluded("com.whatsapp", true)
    assertTrue(settingsManager.settings.value.excludedPackages.contains("com.whatsapp"))
    settingsManager.clearExcludedPackages()
    assertFalse(settingsManager.settings.value.excludedPackages.contains("com.whatsapp"))

    // Test Dual Split Capsule when Music and Timer are both active
    val playingTrack = MediaTrackInfo(
      title = "Track A",
      artist = "Artist A",
      durationMs = 180000L,
      currentPositionMs = 10000L,
      isPlaying = true
    )
    IslandStateManager.startTimer(90, "Tea Timer")
    IslandStateManager.selectCard(IslandActiveCard.MUSIC)

    val settings = settingsManager.settings.value
    val primary = IslandStateManager.resolvePrimaryMiniCard(playingTrack, settings)
    val secondary = IslandStateManager.getSecondaryActiveCard(playingTrack, settings, primary)
    assertEquals(IslandActiveCard.MUSIC, primary)
    assertEquals(IslandActiveCard.TIMER, secondary)

    // Tapping secondary swaps primary to TIMER and secondary to MUSIC
    IslandStateManager.selectCard(secondary!!)
    val swappedPrimary = IslandStateManager.resolvePrimaryMiniCard(playingTrack, settings)
    val swappedSecondary = IslandStateManager.getSecondaryActiveCard(playingTrack, settings, swappedPrimary)
    assertEquals(IslandActiveCard.TIMER, swappedPrimary)
    assertEquals(IslandActiveCard.MUSIC, swappedSecondary)

    IslandStateManager.cancelTimer()
  }

  @Test
  fun `test album color extractor extracts vibrant color and falls back safely`() {
    val fallback = Color(0xFF00E676)

    // Null bitmap returns fallback
    assertEquals(fallback, AlbumColorExtractor.extractAccentColor(null, fallback))

    // Pure black bitmap returns fallback
    val blackBmp = Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888).apply {
      eraseColor(AndroidColor.BLACK)
    }
    assertEquals(fallback, AlbumColorExtractor.extractAccentColor(blackBmp, fallback))

    // Bright crimson bitmap extracts red-dominant vibrant accent
    val redBmp = Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888).apply {
      eraseColor(AndroidColor.rgb(230, 30, 60))
    }
    val extracted = AlbumColorExtractor.extractAccentColor(redBmp, fallback)
    assertTrue("Red channel should dominate extracted color", extracted.red > extracted.green && extracted.red > extracted.blue)
  }

  @Test
  fun `test landscape auto-hide orientation logic preserves incoming and active calls`() {
    assertTrue(IslandStateManager.shouldShowInOrientation(isLandscape = false, hideInLandscape = true, hasActiveCall = false))
    assertFalse(IslandStateManager.shouldShowInOrientation(isLandscape = true, hideInLandscape = true, hasActiveCall = false))
    assertTrue(IslandStateManager.shouldShowInOrientation(isLandscape = true, hideInLandscape = true, hasActiveCall = true))
    assertTrue(IslandStateManager.shouldShowInOrientation(isLandscape = true, hideInLandscape = false, hasActiveCall = false))
  }

  @Test
  fun `test network alerts and new capsule settings persistence`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    IslandStateManager.initialize(context)
    val settingsManager = CapsuleSettingsManager.getInstance(context)

    settingsManager.updateCapsuleStyleIndex(1)
    assertEquals(1, settingsManager.settings.value.capsuleStyleIndex)

    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_DYNAMIC_ALBUM_COLORS, false)
    assertFalse(settingsManager.settings.value.enableDynamicAlbumColors)
    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_DYNAMIC_ALBUM_COLORS, true)
    assertTrue(settingsManager.settings.value.enableDynamicAlbumColors)

    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_HIDE_IN_LANDSCAPE, false)
    assertFalse(settingsManager.settings.value.hideInLandscape)

    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_NETWORK_ALERTS, true)
    assertTrue(settingsManager.settings.value.enableNetworkAlerts)

    IslandStateManager.showNetworkAlert(
      type = NetworkEventType.WIFI_CONNECTED,
      title = "HomeWiFi",
      subtitle = "تم الاتصال بالشبكة اللاسلكية"
    )
    assertTrue(IslandStateManager.networkState.value.isActive)
    assertEquals(NetworkEventType.WIFI_CONNECTED, IslandStateManager.networkState.value.type)
    assertEquals("HomeWiFi", IslandStateManager.networkState.value.title)
    assertEquals(IslandActiveCard.NETWORK, IslandStateManager.activeCard.value)
    assertTrue(IslandStateManager.hasAnyActiveActivity(null))
    IslandStateManager.dismissNetworkAlert()
    assertFalse(IslandStateManager.networkState.value.isActive)
  }

  @Test
  fun `test flashlight off leaves zero active activities without phantom privacy dot`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    IslandStateManager.initialize(context)
    val settings = CapsuleSettingsManager.getInstance(context).settings.value

    // Ensure clean baseline
    IslandStateManager.turnOffFlashlight(context)
    IslandStateManager.cancelTimer()
    IslandStateManager.endCall()

    // Turn flashlight ON -> should be active and renderable
    IslandStateManager.turnOnFlashlight(context)
    assertTrue(IslandStateManager.flashlightState.value.isOn)
    assertTrue(IslandStateManager.hasRenderableActivity(null, settings))

    // Turn flashlight OFF -> must immediately become inactive (Bug #1 fix)
    IslandStateManager.turnOffFlashlight(context)
    assertFalse(IslandStateManager.flashlightState.value.isOn)
    assertFalse(IslandStateManager.privacyState.value.isCameraInUse)
    assertFalse(IslandStateManager.hasRenderableActivity(null, settings))
  }

  @Test
  fun `test activityEventSeq increments on new events for auto-restore after swipe dismiss`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    IslandStateManager.initialize(context)
    IslandStateManager.turnOffFlashlight(context)

    val baselineSeq = IslandStateManager.activityEventSeq.value

    // Turning flashlight ON bumps event sequence
    IslandStateManager.turnOnFlashlight(context)
    val afterFlashOn = IslandStateManager.activityEventSeq.value
    assertTrue(afterFlashOn > baselineSeq)

    // Turning flashlight OFF does NOT trigger a re-appear event
    IslandStateManager.turnOffFlashlight(context)
    assertEquals(afterFlashOn, IslandStateManager.activityEventSeq.value)

    // Starting a new timer triggers a new event sequence so a swiped capsule auto-restores
    IslandStateManager.startTimer(120, "Focus")
    val afterTimerStart = IslandStateManager.activityEventSeq.value
    assertTrue(afterTimerStart > afterFlashOn)

    // Pausing an ongoing timer does NOT count as a new event
    IslandStateManager.toggleTimerPause()
    assertEquals(afterTimerStart, IslandStateManager.activityEventSeq.value)

    IslandStateManager.cancelTimer()
  }

  @Test
  fun `test smart media volume alert and haptic settings persistence`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    IslandStateManager.initialize(context)
    val settingsManager = CapsuleSettingsManager.getInstance(context)

    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_VOLUME_ALERTS, false)
    assertFalse(settingsManager.settings.value.enableVolumeAlerts)
    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_VOLUME_ALERTS, true)
    assertTrue(settingsManager.settings.value.enableVolumeAlerts)

    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_HAPTIC, false)
    assertFalse(settingsManager.settings.value.hapticFeedback)
    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_HAPTIC, true)
    assertTrue(settingsManager.settings.value.hapticFeedback)

    IslandStateManager.showVolumeAlert(9, 15)
    assertTrue(IslandStateManager.volumeState.value.isActive)
    assertEquals(60, IslandStateManager.volumeState.value.percent)
    assertFalse(IslandStateManager.volumeState.value.isMuted)
    assertEquals(IslandActiveCard.VOLUME, IslandStateManager.activeCard.value)

    IslandStateManager.showVolumeAlert(0, 15)
    assertEquals(0, IslandStateManager.volumeState.value.percent)
    assertTrue(IslandStateManager.volumeState.value.isMuted)
    IslandStateManager.dismissVolumeAlert()
    assertFalse(IslandStateManager.volumeState.value.isActive)
  }

  @Test
  fun `test favorite tracks manager add toggle remove and clear persistence`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val favManager = FavoriteTracksManager.getInstance(context)
    favManager.clearAll()
    assertTrue(favManager.favorites.value.isEmpty())

    val track = MediaTrackInfo(
      title = "Cyber Pulse",
      artist = "Dynamic Sound",
      album = "Beats",
      durationMs = 215000L,
      currentPositionMs = 10000L,
      isPlaying = true,
      packageName = "com.spotify.music",
      appName = "Spotify"
    )

    // First tap adds track to favorites
    val added = favManager.toggleFavorite(track)
    assertTrue(added)
    assertTrue(favManager.isFavorite(track))
    assertEquals(1, favManager.favorites.value.size)
    assertEquals("03:35", favManager.favorites.value.first().formatDuration())

    // Case-insensitive match verifies same track ID
    val sameTrackDifferentCase = track.copy(title = "  cyber pulse ")
    assertTrue(favManager.isFavorite(sameTrackDifferentCase))

    // Second tap removes track from favorites
    val afterSecondToggle = favManager.toggleFavorite(track)
    assertFalse(afterSecondToggle)
    assertFalse(favManager.isFavorite(track))
    assertTrue(favManager.favorites.value.isEmpty())

    // Add again and clearAll
    favManager.toggleFavorite(track)
    assertEquals(1, favManager.favorites.value.size)
    favManager.clearAll()
    assertTrue(favManager.favorites.value.isEmpty())
  }

  @Test
  fun `test audio output summary returns valid system route string`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val summary = IslandStateManager.getAudioOutputSummary(context)
    assertTrue(summary.isNotBlank())
  }

  @Test
  fun `test animation preferences and alarm sync persistence`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val settingsManager = CapsuleSettingsManager.getInstance(context)

    settingsManager.updateOpenAnimationIndex(3)
    assertEquals(3, settingsManager.settings.value.openAnimationIndex)

    settingsManager.updateAuraAnimationIndex(1)
    assertEquals(1, settingsManager.settings.value.auraAnimationIndex)

    settingsManager.updateVisualizerStyleIndex(2)
    assertEquals(2, settingsManager.settings.value.visualizerStyleIndex)

    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_ALARM_SYNC, false)
    assertFalse(settingsManager.settings.value.enableAlarmSync)
    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_ALARM_SYNC, true)
    assertTrue(settingsManager.settings.value.enableAlarmSync)
  }

  @Test
  fun `test sleep timer lifecycle and next alarm refresh`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    IslandStateManager.initialize(context)
    val initialSeq = IslandStateManager.activityEventSeq.value

    IslandStateManager.startSleepTimer(15)
    assertTrue(IslandStateManager.sleepTimerState.value.isActive)
    assertEquals(900, IslandStateManager.sleepTimerState.value.remainingSeconds)
    assertEquals(IslandActiveCard.SLEEP_TIMER, IslandStateManager.activeCard.value)
    assertTrue(IslandStateManager.hasAnyActiveActivity(null))
    assertTrue(IslandStateManager.activityEventSeq.value > initialSeq)

    IslandStateManager.cancelSleepTimer()
    assertFalse(IslandStateManager.sleepTimerState.value.isActive)
    assertEquals(0, IslandStateManager.sleepTimerState.value.remainingSeconds)

    IslandStateManager.refreshNextAlarm(context)
    assertNotNull(IslandStateManager.nextAlarmState.value)
  }

  @Test
  fun `test weather Open-Meteo parser and WMO Arabic severity mapping`() {
    val (clearLabel, clearWarn) = WeatherRepository.mapWmoCodeToArabic(0, tempC = 25)
    assertEquals("سماء صافية", clearLabel)
    assertFalse(clearWarn)

    val (stormLabel, stormWarn) = WeatherRepository.mapWmoCodeToArabic(95, tempC = 18)
    assertEquals("عاصفة رعدية", stormLabel)
    assertTrue(stormWarn)

    val (_, heatWarn) = WeatherRepository.mapWmoCodeToArabic(0, tempC = 46)
    assertTrue(heatWarn)

    val sampleJson = """
      {
        "current": {
          "temperature_2m": 28.4,
          "relative_humidity_2m": 42,
          "is_day": 1,
          "weather_code": 2,
          "wind_speed_10m": 14.6
        },
        "daily": {
          "sunrise": ["2026-05-12T05:18"],
          "sunset": ["2026-05-12T18:42"]
        },
        "hourly": {
          "time": [
            "2026-05-12T00:00",
            "2026-05-12T06:00",
            "2026-05-12T12:00",
            "2026-05-12T15:00",
            "2026-05-12T18:00",
            "2026-05-12T21:00"
          ],
          "temperature_2m": [20.1, 22.0, 28.4, 30.2, 27.1, 24.0],
          "weather_code": [0, 1, 2, 2, 3, 61]
        }
      }
    """.trimIndent()

    val parsed = WeatherRepository.parseOpenMeteoResponse(sampleJson, "الرياض")
    assertTrue(parsed.isLoaded)
    assertEquals("الرياض", parsed.cityName)
    assertEquals(28, parsed.temperatureC)
    assertEquals(42, parsed.humidityPct)
    assertEquals(15, parsed.windSpeedKmh)
    assertEquals("غائم جزئياً", parsed.conditionAr)
    assertEquals("05:18", parsed.sunriseText)
    assertEquals("18:42", parsed.sunsetText)
    assertFalse(parsed.isWarning)
    assertTrue(parsed.hourlyForecast.isNotEmpty())
    assertTrue(parsed.hourlyForecast.size <= 6)
    assertTrue(parsed.hourlyForecast.all { it.hourLabel.contains(":") })
  }

  @Test
  fun `test step counter accumulation, pause, reboot banking, and reset`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    var latestState = StepsState()
    var lastMilestone = false
    val manager = StepCounterManager(context) { st, hit ->
      latestState = st
      lastMilestone = hit
    }
    manager.resetToday()
    manager.setDailyGoal(6000)
    manager.setPaused(false)

    val baseTime = System.currentTimeMillis()
    // Initial reading sets baseline = 1000f -> 0 steps
    manager.processRawSensorReading(1000f, baseTime)
    assertEquals(0, latestState.steps)
    assertFalse(lastMilestone)

    // Walk 1200 steps -> 1200 steps & ~0.9144 km
    manager.processRawSensorReading(2200f, baseTime + 5_000L)
    assertEquals(1200, latestState.steps)
    assertTrue(lastMilestone)
    assertEquals((1200 * 0.762f) / 1000f, latestState.distanceKm, 0.01f)

    // Pause -> additional raw steps must NOT increment today's steps
    manager.setPaused(true)
    manager.processRawSensorReading(2500f, baseTime + 8_000L)
    assertEquals(1200, latestState.steps)

    // Resume and walk 300 more steps -> 1500 total
    manager.setPaused(false)
    manager.processRawSensorReading(2800f, baseTime + 11_000L)
    assertEquals(1500, latestState.steps)

    // Device reboot resets raw sensor to 200f (< 2800f): 1500 carried + 200 new = 1700
    manager.processRawSensorReading(200f, baseTime + 15_000L)
    assertEquals(1700, latestState.steps)

    // Reset clears today's steps
    manager.resetToday()
    assertEquals(0, latestState.steps)
  }

  @Test
  fun `test compass cardinal directions across all angles`() {
    assertEquals("شمال", CompassSensorManager.azimuthToArabicDirection(0f))
    assertEquals("شمال", CompassSensorManager.azimuthToArabicDirection(355f))
    assertEquals("شمال شرق", CompassSensorManager.azimuthToArabicDirection(45f))
    assertEquals("شرق", CompassSensorManager.azimuthToArabicDirection(90f))
    assertEquals("جنوب شرق", CompassSensorManager.azimuthToArabicDirection(135f))
    assertEquals("جنوب", CompassSensorManager.azimuthToArabicDirection(180f))
    assertEquals("جنوب غرب", CompassSensorManager.azimuthToArabicDirection(225f))
    assertEquals("غرب", CompassSensorManager.azimuthToArabicDirection(270f))
    assertEquals("شمال غرب", CompassSensorManager.azimuthToArabicDirection(315f))
    assertEquals("غرب", CompassSensorManager.azimuthToArabicDirection(-90f))
  }

  @Test
  fun `test bluetooth battery, pomodoro focus lifecycle, and new feature settings persistence`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    IslandStateManager.initialize(context)
    val settingsManager = CapsuleSettingsManager.getInstance(context)
    val backup = settingsManager.settings.value

    try {
      // Persist new feature settings
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_STEPS_COUNTER, true)
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_PIN_STEPS, true)
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_WEATHER_ALERTS, true)
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_PIN_WEATHER, true)
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_COMPASS, true)
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_FOCUS_TIMER, true)
      settingsManager.updateWeatherCityQuery("جدة")

      assertTrue(settingsManager.settings.value.enableStepsCounter)
      assertTrue(settingsManager.settings.value.pinStepsInCapsule)
      assertTrue(settingsManager.settings.value.enableWeatherAlerts)
      assertTrue(settingsManager.settings.value.pinWeatherInCapsule)
      assertTrue(settingsManager.settings.value.enableCompass)
      assertTrue(settingsManager.settings.value.enableFocusTimer)
      assertEquals("جدة", settingsManager.settings.value.weatherCityQuery)

      // Bluetooth connection with battery level
      IslandStateManager.showBluetoothConnected("Realme Buds Air 6", 82)
      assertTrue(IslandStateManager.bluetoothState.value.isConnected)
      assertEquals("Realme Buds Air 6", IslandStateManager.bluetoothState.value.deviceName)
      assertEquals(82, IslandStateManager.bluetoothState.value.batteryPct)

      // Pomodoro Focus lifecycle
      IslandStateManager.startFocusSession(25, isBreak = false)
      assertTrue(IslandStateManager.focusState.value.isActive)
      assertTrue(IslandStateManager.focusState.value.isRunning)
      assertEquals(25 * 60, IslandStateManager.focusState.value.remainingSeconds)
      assertEquals(IslandActiveCard.FOCUS, IslandStateManager.activeCard.value)
      assertTrue(IslandStateManager.hasAnyActiveActivity(null))

      IslandStateManager.toggleFocusPause()
      assertFalse(IslandStateManager.focusState.value.isRunning)

      IslandStateManager.cancelFocusSession()
      assertFalse(IslandStateManager.focusState.value.isActive)
      assertEquals(0, IslandStateManager.focusState.value.remainingSeconds)
    } finally {
      settingsManager.importAllSettings(backup)
    }
  }

  @Test
  fun `test app themes persistence including Obsidian Amber Sandstone Light and Glass`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val settingsManager = CapsuleSettingsManager.getInstance(context)

    // Obsidian Amber & Jade baseline (index 0 — zero blue, zero purple)
    settingsManager.updateAppThemeIndex(0)
    settingsManager.updateCapsuleStyleIndex(0)
    assertEquals(0, settingsManager.settings.value.appThemeIndex)
    assertFalse(settingsManager.settings.value.isLiquidGlassCapsule)
    val obsidianDark = com.example.ui.theme.paletteForThemeIndex(0)
    assertFalse(obsidianDark.isGlass)
    assertFalse(obsidianDark.isLight)
    assertEquals(Color(0xFF0E0C0A), obsidianDark.background)
    assertEquals(Color(0xFF181512), obsidianDark.surface)
    assertEquals(Color(0xFF241F1A), obsidianDark.surfaceElevated)
    assertEquals(Color(0xFFF59E0B), obsidianDark.primary)
    assertEquals(Color(0xFF10B981), obsidianDark.secondary)
    assertEquals(Color(0xFFFB7185), obsidianDark.tertiary)
    assertEquals(Color(0xFF22C55E), obsidianDark.success)
    assertEquals(Color(0xFFF97316), obsidianDark.warning)
    assertEquals(Color(0xFFEF4444), obsidianDark.error)

    // Smoked Titanium Glass (index 1) activates glass capsule & dark glass palette when transparent
    settingsManager.updateCapsuleTransparent(true)
    settingsManager.updateAppThemeIndex(1)
    assertEquals(1, settingsManager.settings.value.appThemeIndex)
    assertTrue(settingsManager.settings.value.isLiquidGlassCapsule)
    val glassPalette = com.example.ui.theme.paletteForThemeIndex(1)
    assertTrue(glassPalette.isGlass)
    assertFalse(glassPalette.isLight)

    // Light Frost switches to light glass palette with dark readable text
    settingsManager.updateAppThemeIndex(2)
    val lightGlassPalette = com.example.ui.theme.paletteForThemeIndex(2)
    assertTrue(lightGlassPalette.isGlass)
    assertTrue(lightGlassPalette.isLight)
    assertTrue(lightGlassPalette.textPrimary.red < 0.2f)

    // Sandstone Ivory Light Mode (index 4) provides clean non-glass warm light tokens
    settingsManager.updateAppThemeIndex(4)
    assertEquals(4, settingsManager.settings.value.appThemeIndex)
    val sandstoneLight = com.example.ui.theme.paletteForThemeIndex(4)
    assertFalse(sandstoneLight.isGlass)
    assertTrue(sandstoneLight.isLight)
    assertEquals(Color(0xFFF5EFE4), sandstoneLight.background)
    assertTrue(sandstoneLight.textPrimary.red < 0.2f)

    // Classic Old Design (index 5) restored cleanly for users who prefer it
    settingsManager.updateAppThemeIndex(5)
    assertEquals(5, settingsManager.settings.value.appThemeIndex)
    val oldClassic = com.example.ui.theme.paletteForThemeIndex(5)
    assertFalse(oldClassic.isLight)
    assertEquals(Color(0xFF0A0D14), oldClassic.background)

    // Viral Social-Media Themes (Nothing Mono index 6, Sunset Coral index 7, Nordic Matcha index 8)
    settingsManager.updateAppThemeIndex(6)
    val nothingMono = com.example.ui.theme.paletteForThemeIndex(6)
    assertEquals(Color(0xFF000000), nothingMono.background)
    assertEquals(Color(0xFFFF2D55), nothingMono.secondary)

    settingsManager.updateAppThemeIndex(7)
    val sunset = com.example.ui.theme.paletteForThemeIndex(7)
    assertEquals(Color(0xFFFF6B6B), sunset.primary)

    settingsManager.updateAppThemeIndex(8)
    val matcha = com.example.ui.theme.paletteForThemeIndex(8)
    assertTrue(matcha.isLight)
    assertTrue(matcha.textPrimary.red < 0.2f)

    // Apple Blue accent index 5 still resolves cleanly if explicitly chosen
    settingsManager.updateAccentColorIndex(5)
    assertEquals(Color(0xFF0A84FF), settingsManager.settings.value.accentColor)

    // Out-of-bounds theme index clamps cleanly to max index 14 (Cobalt Sapphire)
    settingsManager.updateAppThemeIndex(99)
    assertEquals(14, settingsManager.settings.value.appThemeIndex)
  }

  @Test
  fun `test capsule 6 themes, opaque vs transparent opacity, and free custom color studio overrides`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val settingsManager = CapsuleSettingsManager.getInstance(context)

    // 1. Capsule themes (0..10) and clamping
    settingsManager.updateCapsuleStyleIndex(4)
    assertEquals(4, settingsManager.settings.value.capsuleStyleIndex)
    settingsManager.updateCapsuleStyleIndex(5)
    assertEquals(5, settingsManager.settings.value.capsuleStyleIndex)
    settingsManager.updateCapsuleStyleIndex(10)
    assertEquals(10, settingsManager.settings.value.capsuleStyleIndex)
    settingsManager.updateCapsuleStyleIndex(99)
    assertEquals(10, settingsManager.settings.value.capsuleStyleIndex)

    // 2. Opaque vs Transparent & opacity clamping (40..100)
    settingsManager.updateAppThemeIndex(1)
    settingsManager.updateCapsuleTransparent(false)
    assertFalse(settingsManager.settings.value.capsuleTransparent)
    // Solid opaque mode disables liquid glass translucency even on glass app theme
    assertFalse(settingsManager.settings.value.isLiquidGlassCapsule)

    settingsManager.updateCapsuleTransparent(true)
    assertTrue(settingsManager.settings.value.capsuleTransparent)
    assertTrue(settingsManager.settings.value.isLiquidGlassCapsule)

    settingsManager.updateCapsuleOpacityPercent(62)
    assertEquals(62, settingsManager.settings.value.capsuleOpacityPercent)
    settingsManager.updateCapsuleOpacityPercent(10)
    assertEquals(40, settingsManager.settings.value.capsuleOpacityPercent)

    // 3. Free Custom Colors Studio overrides & palette composition
    settingsManager.resetAllCustomColors()
    assertFalse(settingsManager.settings.value.useCustomColors)

    settingsManager.updateCustomColor(com.example.data.CustomColorSlot.BACKGROUND, android.graphics.Color.rgb(245, 245, 250))
    settingsManager.updateCustomColor(com.example.data.CustomColorSlot.SURFACE, android.graphics.Color.WHITE)
    settingsManager.updateCustomColor(com.example.data.CustomColorSlot.PRIMARY, android.graphics.Color.rgb(255, 60, 100))
    settingsManager.updateCustomColor(com.example.data.CustomColorSlot.SECONDARY, android.graphics.Color.rgb(10, 180, 140))
    settingsManager.updateCustomColor(com.example.data.CustomColorSlot.TEXT_PRIMARY, android.graphics.Color.rgb(20, 20, 25))
    settingsManager.updateCustomColor(com.example.data.CustomColorSlot.CAPSULE_BG, android.graphics.Color.rgb(18, 24, 40))

    val s = settingsManager.settings.value
    assertTrue(s.useCustomColors)
    assertEquals(Color(255, 60, 100), s.effectiveAccentColor)
    assertEquals(android.graphics.Color.rgb(18, 24, 40), s.customCapsuleBgColor)

    val customPalette = com.example.ui.theme.paletteForThemeIndex(0).withCustomOverrides(s)
    assertTrue(customPalette.isCustomActive)
    assertTrue(customPalette.isLight) // luminance auto-detected from light custom background
    assertEquals(Color(245, 245, 250), customPalette.background)
    assertEquals(Color.White, customPalette.surface)
    assertEquals(Color(255, 60, 100), customPalette.primary)
    assertEquals(Color(10, 180, 140), customPalette.secondary)
    assertEquals(Color(20, 20, 25), customPalette.textPrimary)

    // Reset all restores preset palette cleanly
    settingsManager.resetAllCustomColors()
    assertFalse(settingsManager.settings.value.useCustomColors)
    val restored = com.example.ui.theme.paletteForThemeIndex(0).withCustomOverrides(settingsManager.settings.value)
    assertFalse(restored.isCustomActive)
    assertEquals(Color(0xFF0E0C0A), restored.background)
  }

  @Test
  fun `test showWeatherCard selects WEATHER tab even while loading`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    IslandStateManager.initialize(context)
    IslandStateManager.showWeatherCard(context)
    assertEquals(IslandActiveCard.WEATHER, IslandStateManager.activeCard.value)
  }

  @Test
  fun `test step reward stars tiers, cumulative total, and reset reconciliation`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    var latestState = StepsState()
    var lastHit = false
    val manager = StepCounterManager(context) { st, hit ->
      latestState = st
      lastHit = hit
    }
    manager.resetToday()
    manager.setDailyGoal(4000) // Tiers: 1000, 2000, 3000, 4000, 5000
    manager.setPaused(false)

    val now = System.currentTimeMillis()
    manager.processRawSensorReading(100f, now)
    assertEquals(0, latestState.starsToday)
    assertEquals(1000, latestState.nextStarStepsRemaining)

    // Walk 1000 steps -> unlocks 1★
    manager.processRawSensorReading(1100f, now + 3_000L)
    assertEquals(1, latestState.starsToday)
    assertTrue(latestState.totalRewardStars >= 1)
    assertTrue(lastHit)
    assertEquals(1000, latestState.nextStarStepsRemaining)

    // Walk to 5100 steps -> unlocks all 5★
    manager.processRawSensorReading(5200f, now + 8_000L)
    assertEquals(5, latestState.starsToday)
    assertTrue(latestState.totalRewardStars >= 5)
    assertEquals(0, latestState.nextStarStepsRemaining)
    assertTrue(latestState.recentHistory.isNotEmpty())

    // Resetting today removes today's unbanked stars without leaving negative total
    val totalBeforeReset = latestState.totalRewardStars
    manager.resetToday()
    assertEquals(0, latestState.starsToday)
    assertEquals((totalBeforeReset - 5).coerceAtLeast(0), latestState.totalRewardStars)
  }

  @Test
  fun `test weather geocoding suggestions parser and city select rename delete persistence`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val settingsManager = CapsuleSettingsManager.getInstance(context)

    val geoJson = """
      {
        "results": [
          {
            "name": "الرياض",
            "latitude": 24.6877,
            "longitude": 46.7219,
            "country": "المملكة العربية السعودية",
            "admin1": "منطقة الرياض"
          },
          {
            "name": "الرياض",
            "latitude": 24.6877,
            "longitude": 46.7219,
            "country": "المملكة العربية السعودية",
            "admin1": "منطقة الرياض"
          },
          {
            "name": "جنزور",
            "latitude": 32.8172,
            "longitude": 13.0086,
            "country": "ليبيا",
            "admin1": "طرابلس"
          }
        ]
      }
    """.trimIndent()

    val suggestions = WeatherRepository.parseGeocodingSuggestions(geoJson)
    assertEquals(2, suggestions.size) // deduplicates duplicate Riyadh entry
    assertEquals("الرياض", suggestions[0].name)
    assertEquals("منطقة الرياض • المملكة العربية السعودية", suggestions[0].displaySubtitle())
    assertEquals("جنزور", suggestions[1].name)

    // Selecting exact suggestion saves query + exact coordinates
    val janzour = suggestions[1]
    settingsManager.updateWeatherCitySelection(
      query = janzour.name,
      lat = janzour.latitude,
      lon = janzour.longitude
    )
    assertTrue(settingsManager.settings.value.hasCustomWeatherCity)
    assertEquals("جنزور", settingsManager.settings.value.weatherCityQuery)
    assertEquals(32.8172, settingsManager.settings.value.weatherCityLat!!, 0.0001)
    assertEquals(13.0086, settingsManager.settings.value.weatherCityLon!!, 0.0001)

    // Renaming display alias preserves real coordinates
    settingsManager.renameWeatherCityDisplay("مدينتي جنزور")
    assertEquals("مدينتي جنزور", settingsManager.settings.value.weatherCityDisplayAlias)
    assertEquals(32.8172, settingsManager.settings.value.weatherCityLat!!, 0.0001)

    // Deleting city clears query, alias, and coordinates cleanly
    settingsManager.clearWeatherCity()
    assertFalse(settingsManager.settings.value.hasCustomWeatherCity)
    assertEquals("", settingsManager.settings.value.weatherCityQuery)
    assertEquals("", settingsManager.settings.value.weatherCityDisplayAlias)
    assertEquals(null, settingsManager.settings.value.weatherCityLat)
    assertEquals(null, settingsManager.settings.value.weatherCityLon)
  }

  @Test
  fun `test delivery tracking, swipe-up activity cycling, and football settings persistence`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    IslandStateManager.initialize(context)
    val settingsManager = CapsuleSettingsManager.getInstance(context)

    // Delivery & Football settings persistence
    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_DELIVERY_ALERTS, false)
    assertFalse(settingsManager.settings.value.enableDeliveryAlerts)
    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_DELIVERY_ALERTS, true)
    assertTrue(settingsManager.settings.value.enableDeliveryAlerts)

    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_FOOTBALL_SCORES, false)
    assertFalse(settingsManager.settings.value.enableFootballScores)
    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_FOOTBALL_SCORES, true)
    assertTrue(settingsManager.settings.value.enableFootballScores)

    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_PIN_FOOTBALL, true)
    assertTrue(settingsManager.settings.value.pinFootballInCapsule)
    settingsManager.updateFootballLeagueCode("eng.1")
    assertEquals("eng.1", settingsManager.settings.value.footballLeagueCode)

    // Delivery tracking updates and notification-removal cleanup
    IslandStateManager.updateDeliveryOrder(
      key = "0|com.talabat|99|order|100",
      pkg = "com.talabat",
      appName = "Talabat",
      statusTitle = "المندوب في الطريق إليك",
      detailText = "باقٍ محطتان",
      etaText = "6 د",
      progressPct = 78
    )
    assertTrue(IslandStateManager.deliveryState.value.isActive)
    assertEquals("Talabat", IslandStateManager.deliveryState.value.appName)
    assertEquals(IslandActiveCard.DELIVERY, IslandStateManager.activeCard.value)
    assertTrue(IslandStateManager.hasAnyActiveActivity(null))

    // Swipe-up cycling with Music playing switches from DELIVERY to another active/enabled card
    val track = MediaTrackInfo(
      title = "Live Song",
      artist = "Artist",
      durationMs = 180000L,
      currentPositionMs = 10000L,
      isPlaying = true
    )
    val nextAfterMusic = IslandStateManager.cycleToNextCard(
      trackInfo = track,
      settings = settingsManager.settings.value,
      fromCard = IslandActiveCard.MUSIC
    )
    assertEquals(IslandActiveCard.DELIVERY, nextAfterMusic)
    assertEquals(IslandActiveCard.DELIVERY, IslandStateManager.resolvePrimaryMiniCard(track, settingsManager.settings.value))

    IslandStateManager.clearDeliveryOrder("0|com.talabat|99|order|100")
    assertFalse(IslandStateManager.deliveryState.value.isActive)
  }

  @Test
  fun `test football scoreboard parser sorts live matches first and handles halftime`() {
    val espnSample = """
      {
        "events": [
          {
            "id": "m1",
            "date": "2026-11-22T18:00Z",
            "competitions": [{
              "status": {
                "displayClock": "90'",
                "type": { "state": "post", "shortDetail": "FT" }
              },
              "competitors": [
                { "homeAway": "home", "score": "2", "team": { "shortDisplayName": "Arsenal" } },
                { "homeAway": "away", "score": "1", "team": { "shortDisplayName": "Chelsea" } }
              ]
            }]
          },
          {
            "id": "m2",
            "date": "2026-11-22T20:00Z",
            "competitions": [{
              "status": {
                "displayClock": "67'",
                "type": { "state": "in", "shortDetail": "67'" }
              },
              "competitors": [
                {
                  "homeAway": "home",
                  "score": "3",
                  "team": {
                    "shortDisplayName": "Real Madrid",
                    "abbreviation": "RMA",
                    "logos": [{ "href": "http://a.espncdn.com/i/teamlogos/soccer/500/86.png" }]
                  }
                },
                {
                  "homeAway": "away",
                  "score": "2",
                  "team": {
                    "shortDisplayName": "Barcelona",
                    "abbreviation": "BAR",
                    "logo": "https://a.espncdn.com/i/teamlogos/soccer/500/83.png"
                  }
                }
              ]
            }]
          },
          {
            "id": "m3",
            "date": "2026-11-22T20:00Z",
            "competitions": [{
              "status": {
                "displayClock": "45'",
                "type": { "state": "in", "shortDetail": "HT" }
              },
              "competitors": [
                { "homeAway": "home", "score": "1", "team": { "shortDisplayName": "Liverpool" } },
                { "homeAway": "away", "score": "1", "team": { "shortDisplayName": "Man City" } }
              ]
            }]
          }
        ]
      }
    """.trimIndent()

    val parsed = com.example.island.FootballRepository.parseEspnScoreboardJson(
      jsonStr = espnSample,
      leagueCode = "eng.1",
      leagueNameAr = "الإنجليزي"
    )
    assertTrue(parsed.isLoaded)
    assertTrue(parsed.isAlertActive)
    assertEquals(3, parsed.matches.size)
    // Live matches prioritized before finished
    assertEquals("Real Madrid", parsed.matches[0].homeTeam)
    assertTrue(parsed.matches[0].isLive)
    assertEquals("67'", parsed.matches[0].minuteOrStatus)
    assertEquals("https://a.espncdn.com/i/teamlogos/soccer/500/86.png", parsed.matches[0].homeLogoUrl)
    assertEquals("https://a.espncdn.com/i/teamlogos/soccer/500/83.png", parsed.matches[0].awayLogoUrl)
    assertEquals("RMA", parsed.matches[0].homeAbbrev)
    assertEquals("BAR", parsed.matches[0].awayAbbrev)
    assertEquals("LI", parsed.matches[1].homeAbbrev)
    assertEquals("MA", parsed.matches[1].awayAbbrev)
    assertEquals("استراحة", parsed.matches[1].minuteOrStatus)
    assertEquals("انتهت", parsed.matches[2].minuteOrStatus)
    assertTrue(parsed.matches[2].isFinished)
  }

  @Test
  fun `test manifest declares SYSTEM_ALERT_WINDOW and OverlayCapsuleService`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    @Suppress("DEPRECATION")
    val pkgInfo = context.packageManager.getPackageInfo(
      context.packageName,
      android.content.pm.PackageManager.GET_PERMISSIONS or android.content.pm.PackageManager.GET_SERVICES
    )
    val perms = pkgInfo.requestedPermissions?.toList().orEmpty()
    assertTrue("SYSTEM_ALERT_WINDOW must be declared in AndroidManifest.xml", perms.contains(android.Manifest.permission.SYSTEM_ALERT_WINDOW))
    val services = pkgInfo.services?.map { it.name }.orEmpty()
    assertTrue("OverlayCapsuleService must be registered in AndroidManifest.xml", services.any { it.endsWith("OverlayCapsuleService") })
  }

  @Test
  fun `test football live clock ticking merge and Goal Stopped Halftime FullTime event detection`() {
    val baseMatch = com.example.island.FootballMatchItem(
      id = "match_100",
      leagueNameAr = "دوري الأبطال",
      homeTeam = "Real Madrid",
      awayTeam = "Bayern",
      homeScore = 1,
      awayScore = 1,
      minuteOrStatus = "67'",
      isLive = true,
      isFinished = false,
      matchPhase = com.example.island.FootballMatchPhase.LIVE_PLAY,
      clockSeconds = 67 * 60 + 25,
      serverClockSeconds = 67 * 60 + 18,
      isStoppageTime = false
    )
    assertEquals("67:25", baseMatch.formattedLiveTime())

    // When fresh poll returns same serverClockSeconds, keep smooth local 67:25 (+7s <= +12s cap)
    val staleServerPoll = baseMatch.copy(clockSeconds = 67 * 60 + 18, serverClockSeconds = 67 * 60 + 18)
    val merged = com.example.island.FootballRepository.mergeLiveClocks(listOf(baseMatch), listOf(staleServerPoll))
    assertEquals(67 * 60 + 25, merged.first().clockSeconds)

    // Whole-minute displayClock (e.g. "22'" with clock=1320.0) should NOT fabricate synthetic ticking seconds
    val wholeMinuteJson = """
      {
        "events": [{
          "id": "match_whole",
          "competitions": [{
            "status": {
              "clock": 1320.0,
              "displayClock": "22'",
              "type": { "state": "in", "shortDetail": "22'" }
            },
            "competitors": [
              { "homeAway": "home", "score": "0", "team": { "shortDisplayName": "Team A" } },
              { "homeAway": "away", "score": "0", "team": { "shortDisplayName": "Team B" } }
            ]
          }]
        }]
      }
    """.trimIndent()
    val wholeParsed = com.example.island.FootballRepository.parseEspnScoreboardJson(wholeMinuteJson, "eng.1", "الإنجليزي")
    assertEquals(-1, wholeParsed.matches[0].clockSeconds)
    assertEquals("22'", wholeParsed.matches[0].formattedLiveTime())

    // 1. Goal event detection
    val goalScoredMatch = baseMatch.copy(homeScore = 2)
    val goalEvent = com.example.island.FootballRepository.detectMatchEvent(
      previous = listOf(baseMatch),
      fresh = listOf(goalScoredMatch),
      preferredMatchId = "match_100"
    )
    assertNotNull(goalEvent)
    assertEquals(com.example.island.FootballEventType.GOAL, goalEvent?.type)
    assertEquals(com.example.island.FootballScoringSide.HOME, goalEvent?.scoringSide)
    assertEquals("هدف!", goalEvent?.titleAr)

    // 2. Stopped / Suspended match phase + event detection via JSON parser
    val suspendedJson = """
      {
        "events": [{
          "id": "match_100",
          "competitions": [{
            "status": {
              "displayClock": "71'",
              "type": { "state": "in", "name": "STATUS_SUSPENDED", "shortDetail": "Susp" }
            },
            "competitors": [
              { "homeAway": "home", "score": "2", "team": { "shortDisplayName": "Real Madrid" } },
              { "homeAway": "away", "score": "1", "team": { "shortDisplayName": "Bayern" } }
            ]
          }]
        }]
      }
    """.trimIndent()
    val parsedSuspended = com.example.island.FootballRepository.parseEspnScoreboardJson(suspendedJson, "uefa.champions", "دوري الأبطال")
    assertEquals(com.example.island.FootballMatchPhase.STOPPED, parsedSuspended.matches[0].matchPhase)
    val stoppedEvent = com.example.island.FootballRepository.detectMatchEvent(
      previous = listOf(goalScoredMatch),
      fresh = parsedSuspended.matches,
      preferredMatchId = "match_100"
    )
    assertEquals(com.example.island.FootballEventType.STOPPED, stoppedEvent?.type)

    // 3. Halftime event detection
    val halftimeMatch = baseMatch.copy(matchPhase = com.example.island.FootballMatchPhase.HALFTIME, minuteOrStatus = "استراحة")
    val halftimeEvent = com.example.island.FootballRepository.detectMatchEvent(
      previous = listOf(baseMatch),
      fresh = listOf(halftimeMatch),
      preferredMatchId = "match_100"
    )
    assertEquals(com.example.island.FootballEventType.HALFTIME, halftimeEvent?.type)

    // 4. Full-Time event detection & verify side capsule hides when match is finished
    val fullTimeMatch = goalScoredMatch.copy(
      matchPhase = com.example.island.FootballMatchPhase.FINISHED,
      isLive = false,
      isFinished = true,
      minuteOrStatus = "انتهت"
    )
    val fullTimeEvent = com.example.island.FootballRepository.detectMatchEvent(
      previous = listOf(goalScoredMatch),
      fresh = listOf(fullTimeMatch),
      preferredMatchId = "match_100"
    )
    assertEquals(com.example.island.FootballEventType.FULL_TIME, fullTimeEvent?.type)
  }

  @Test
  fun `test secondary side capsule hides football when current match is finished`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val settingsManager = CapsuleSettingsManager.getInstance(context)
    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_FOOTBALL_SCORES, true)
    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_PIN_FOOTBALL, true)
    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_DUAL_CAPSULE, true)

    val track = com.example.media.MediaTrackInfo(
      packageName = "com.spotify.music",
      title = "Track",
      artist = "Artist",
      durationMs = 180000L,
      currentPositionMs = 10000L,
      isPlaying = true
    )

    // Inject a finished match into footballState via reflection on _footballState
    val finishedState = com.example.island.FootballState(
      isLoaded = true,
      isAlertActive = false,
      matches = listOf(
        com.example.island.FootballMatchItem(
          id = "done_1",
          homeTeam = "Team A",
          awayTeam = "Team B",
          homeScore = 2,
          awayScore = 1,
          minuteOrStatus = "انتهت",
          isLive = false,
          isFinished = true,
          matchPhase = com.example.island.FootballMatchPhase.FINISHED
        )
      )
    )
    val field = IslandStateManager::class.java.getDeclaredField("_footballState")
    field.isAccessible = true
    @Suppress("UNCHECKED_CAST")
    val flow = field.get(IslandStateManager) as kotlinx.coroutines.flow.MutableStateFlow<com.example.island.FootballState>
    val previous = flow.value
    try {
      flow.value = finishedState
      val secondary = IslandStateManager.getSecondaryActiveCard(
        trackInfo = track,
        settings = settingsManager.settings.value,
        primaryCard = IslandActiveCard.MUSIC
      )
      assertTrue(secondary != IslandActiveCard.FOOTBALL)
    } finally {
      flow.value = previous
    }
  }

  @Test
  fun `test finished football match hides primary capsule when pinned and no other activity exists`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    IslandStateManager.clearAllTransientStates()
    val settingsManager = CapsuleSettingsManager.getInstance(context)
    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_FOOTBALL_SCORES, true)
    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_PIN_FOOTBALL, true)
    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_PIN_WEATHER, false)
    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_PIN_STEPS, false)

    val finishedState = com.example.island.FootballState(
      isLoaded = true,
      isAlertActive = false,
      activeEvent = null,
      matches = listOf(
        com.example.island.FootballMatchItem(
          id = "done_only",
          homeTeam = "Augsburg",
          awayTeam = "Mainz",
          homeScore = 1,
          awayScore = 3,
          minuteOrStatus = "انتهت",
          isLive = false,
          isFinished = true,
          matchPhase = com.example.island.FootballMatchPhase.FINISHED
        )
      )
    )

    val field = IslandStateManager::class.java.getDeclaredField("_footballState")
    field.isAccessible = true
    @Suppress("UNCHECKED_CAST")
    val flow = field.get(IslandStateManager) as kotlinx.coroutines.flow.MutableStateFlow<com.example.island.FootballState>
    val previous = flow.value
    try {
      flow.value = finishedState
      val settings = settingsManager.settings.value
      assertFalse(IslandStateManager.isCardCurrentlyActive(IslandActiveCard.FOOTBALL, null, settings))
      assertEquals(null, IslandStateManager.resolvePrimaryMiniCard(null, settings))
      assertFalse(IslandStateManager.hasRenderableActivity(null, settings))
    } finally {
      flow.value = previous
    }
  }

  @Test
  fun `test github update repo normalization, semver comparison, release json parser, and settings persistence`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val settingsManager = CapsuleSettingsManager.getInstance(context)

    // Repo URL / slug normalization
    assertEquals("mustafa/dynamic-capsule", com.example.update.GitHubUpdateManager.normalizeRepo("mustafa/dynamic-capsule"))
    assertEquals("mustafa/dynamic-capsule", com.example.update.GitHubUpdateManager.normalizeRepo("https://github.com/mustafa/dynamic-capsule"))
    assertEquals("mustafa/dynamic-capsule", com.example.update.GitHubUpdateManager.normalizeRepo("https://github.com/mustafa/dynamic-capsule/releases/latest"))
    assertEquals("mustafa/dynamic-capsule", com.example.update.GitHubUpdateManager.normalizeRepo("git@github.com:mustafa/dynamic-capsule.git"))
    assertEquals("", com.example.update.GitHubUpdateManager.normalizeRepo("invalid_single_word"))

    // Persist repo and auto-check toggle
    settingsManager.updateGithubUpdateRepo("https://github.com/mustafa/dynamic-capsule")
    assertEquals("mustafa/dynamic-capsule", settingsManager.settings.value.githubUpdateRepo)
    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_AUTO_CHECK_UPDATES, false)
    assertFalse(settingsManager.settings.value.autoCheckUpdatesOnLaunch)
    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_AUTO_CHECK_UPDATES, true)
    assertTrue(settingsManager.settings.value.autoCheckUpdatesOnLaunch)

    // Semantic version comparison
    assertTrue(com.example.update.GitHubUpdateManager.isNewerVersion("v1.2.0", "1.0"))
    assertTrue(com.example.update.GitHubUpdateManager.isNewerVersion("v1.10.0", "1.2.0"))
    assertFalse(com.example.update.GitHubUpdateManager.isNewerVersion("v1.0", "1.0"))
    assertFalse(com.example.update.GitHubUpdateManager.isNewerVersion("0.9.9", "1.0"))

    // Parse GitHub Releases latest JSON with APK asset
    val releaseJson = """
      {
        "tag_name": "v2.1.0",
        "name": "الإصدار 2.1",
        "body": "تحسينات في كبسولة المباريات ودعم التحديث المباشر",
        "html_url": "https://github.com/mustafa/dynamic-capsule/releases/tag/v2.1.0",
        "published_at": "2026-11-23T10:00:00Z",
        "assets": [
          {
            "name": "app-release.apk",
            "size": 15728640,
            "browser_download_url": "https://github.com/mustafa/dynamic-capsule/releases/download/v2.1.0/app-release.apk"
          }
        ]
      }
    """.trimIndent()

    val parsed = com.example.update.GitHubUpdateManager.parseReleaseJson(
      jsonStr = releaseJson,
      configuredRepo = "mustafa/dynamic-capsule",
      currentVersionName = "1.0"
    )
    assertTrue(parsed.isUpdateAvailable)
    assertEquals("v2.1.0", parsed.latestVersionTag)
    assertEquals("الإصدار 2.1", parsed.releaseTitle)
    assertEquals("app-release.apk", parsed.apkAssetName)
    assertEquals("https://github.com/mustafa/dynamic-capsule/releases/download/v2.1.0/app-release.apk", parsed.apkDownloadUrl)
    assertEquals("15.0 MB", com.example.update.GitHubUpdateManager.formatFileSizeAr(parsed.apkSizeBytes))

    // Already on latest version -> isUpdateAvailable must be false
    val upToDate = com.example.update.GitHubUpdateManager.parseReleaseJson(
      jsonStr = releaseJson,
      configuredRepo = "mustafa/dynamic-capsule",
      currentVersionName = "2.1.0"
    )
    assertFalse(upToDate.isUpdateAvailable)

    // Multiple releases exist when user is on an old 1.0 version -> jumps directly to highest non-draft release (v4.2.0)
    val multipleReleasesJson = """
      [
        {
          "tag_name": "v5.0.0",
          "draft": true,
          "html_url": "https://github.com/mustafa/dynamic-capsule/releases/tag/v5.0.0"
        },
        {
          "tag_name": "v2.0.0",
          "draft": false,
          "html_url": "https://github.com/mustafa/dynamic-capsule/releases/tag/v2.0.0"
        },
        {
          "tag_name": "v4.2.0",
          "name": "الإصدار 4.2",
          "draft": false,
          "html_url": "https://github.com/mustafa/dynamic-capsule/releases/tag/v4.2.0",
          "assets": [
            {
              "name": "dynamic-capsule-v4.2.apk",
              "size": 16000000,
              "browser_download_url": "https://github.com/mustafa/dynamic-capsule/releases/download/v4.2.0/dynamic-capsule-v4.2.apk"
            }
          ]
        },
        {
          "tag_name": "v1.5.0",
          "draft": false,
          "html_url": "https://github.com/mustafa/dynamic-capsule/releases/tag/v1.5.0"
        }
      ]
    """.trimIndent()
    val directLatest = com.example.update.GitHubUpdateManager.parseReleaseJson(
      jsonStr = multipleReleasesJson,
      configuredRepo = "mustafa/dynamic-capsule",
      currentVersionName = "1.0"
    )
    assertTrue(directLatest.isUpdateAvailable)
    assertEquals("v4.2.0", directLatest.latestVersionTag)
    assertEquals("dynamic-capsule-v4.2.apk", directLatest.apkAssetName)

    // Verify embedded repo matches user's GitHub project and ZIP asset fallback works cleanly
    assertEquals("tito9pytwo-lang/Dynamic_249", com.example.update.GitHubUpdateManager.EMBEDDED_GITHUB_REPO)
    assertTrue(com.example.update.GitHubUpdateManager.isRepoConfigured())

    val zipReleaseJson = """
      {
        "tag_name": "v2",
        "name": "Dynamic",
        "body": "نسخة محدثة",
        "html_url": "https://github.com/tito9pytwo-lang/Dynamic_249/releases/tag/v2",
        "assets": [
          {
            "name": "Signed-APK-Build-77.zip",
            "size": 16148070,
            "browser_download_url": "https://github.com/tito9pytwo-lang/Dynamic_249/releases/download/v2/Signed-APK-Build-77.zip"
          }
        ]
      }
    """.trimIndent()
    val zipParsed = com.example.update.GitHubUpdateManager.parseReleaseJson(
      jsonStr = zipReleaseJson,
      configuredRepo = com.example.update.GitHubUpdateManager.EMBEDDED_GITHUB_REPO,
      currentVersionName = "1.0"
    )
    assertTrue(zipParsed.isUpdateAvailable)
    assertEquals("v2", zipParsed.latestVersionTag)
    assertEquals("Signed-APK-Build-77.zip", zipParsed.apkAssetName)
    assertTrue(zipParsed.apkDownloadUrl.endsWith("Signed-APK-Build-77.zip"))

    // Download progress percentage helper
    assertEquals(0, com.example.update.GitHubUpdateManager.computeProgressPercent(0L, 1000L))
    assertEquals(50, com.example.update.GitHubUpdateManager.computeProgressPercent(500L, 1000L))
    assertEquals(100, com.example.update.GitHubUpdateManager.computeProgressPercent(1200L, 1000L))
    assertEquals(-1, com.example.update.GitHubUpdateManager.computeProgressPercent(100L, -1L))
  }

  @Test
  fun `test expanded capsule remains visible without music until collapsed`() {
    // When user expands a transient notification with no music and then notification expires (hasActivity=false),
    // capsule MUST stay attached while isExpanded=true
    assertTrue(
      IslandStateManager.shouldCapsuleRemainVisible(
        hasActivity = false,
        isExpanded = true,
        showWhenIdle = false,
        serviceEnabled = true,
        effectivelyDismissed = false,
        allowedInOrientation = true
      )
    )

    // Once user collapses back to MINI (isExpanded=false), capsule hides automatically
    assertFalse(
      IslandStateManager.shouldCapsuleRemainVisible(
        hasActivity = false,
        isExpanded = false,
        showWhenIdle = false,
        serviceEnabled = true,
        effectivelyDismissed = false,
        allowedInOrientation = true
      )
    )

    // Disabling service hides even if expanded
    assertFalse(
      IslandStateManager.shouldCapsuleRemainVisible(
        hasActivity = false,
        isExpanded = true,
        showWhenIdle = false,
        serviceEnabled = false,
        effectivelyDismissed = false,
        allowedInOrientation = true
      )
    )
  }

  @Test
  fun `test astronomical prayer times ordering, next prayer rollover, pre-adhan alert, and Kaaba qibla bearing`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val settingsManager = CapsuleSettingsManager.getInstance(context)
    val backup = settingsManager.settings.value

    try {
      // Prayer settings persistence
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_PRAYER_ALERTS, true)
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_PIN_PRAYER, true)
      settingsManager.updatePrayerReminderMinutes(20)
      assertTrue(settingsManager.settings.value.enablePrayerAlerts)
      assertTrue(settingsManager.settings.value.pinPrayerInCapsule)
      assertEquals(20, settingsManager.settings.value.prayerReminderMinutes)

      // Riyadh astronomical calculation on Thursday 2026-05-14 at 10:00 AM UTC+3 (non-Friday -> الظهر)
      val riyadhTz = java.util.TimeZone.getTimeZone("GMT+3")
      val middayCal = java.util.Calendar.getInstance(riyadhTz).apply {
        set(2026, java.util.Calendar.MAY, 14, 10, 0, 0)
        set(java.util.Calendar.MILLISECOND, 0)
      }
      val dayState = com.example.island.PrayerTimesCalculator.calculate(
        lat = 24.7136,
        lon = 46.6753,
        cityName = "الرياض",
        nowMs = middayCal.timeInMillis,
        timeZone = riyadhTz,
        reminderWindowMinutes = 15
      )

      assertTrue(dayState.isLoaded)
      assertFalse(dayState.isFriday)
      assertEquals(6, dayState.prayers.size)
      // Strictly chronological Fajr < Sunrise < Dhuhr < Asr < Maghrib < Isha
      for (i in 0 until dayState.prayers.size - 1) {
        assertTrue(
          "Prayer ${dayState.prayers[i].key} must be before ${dayState.prayers[i + 1].key}",
          dayState.prayers[i].triggerTimeMs < dayState.prayers[i + 1].triggerTimeMs
        )
      }
      assertEquals("الظهر", dayState.nextPrayerNameAr)
      assertTrue(dayState.prayers.first { it.key == "dhuhr" }.isNext)
      assertFalse(dayState.isPreAdhanAlert)

      // Friday 2026-05-15 -> Dhuhr becomes صلاة الجمعة ("الجمعة") and isFriday is true
      val fridayCal = java.util.Calendar.getInstance(riyadhTz).apply {
        set(2026, java.util.Calendar.MAY, 15, 10, 0, 0)
        set(java.util.Calendar.MILLISECOND, 0)
      }
      val fridayState = com.example.island.PrayerTimesCalculator.calculate(
        lat = 24.7136,
        lon = 46.6753,
        cityName = "الرياض",
        nowMs = fridayCal.timeInMillis,
        timeZone = riyadhTz,
        reminderWindowMinutes = 15
      )
      assertTrue(fridayState.isFriday)
      assertEquals("الجمعة", fridayState.nextPrayerNameAr)
      assertEquals("الجمعة", fridayState.prayers.first { it.key == "dhuhr" }.nameAr)

      // Manual minute offsets shift triggerTimeMs accurately and persist via CapsuleSettingsManager
      val baseDhuhrMs = dayState.prayers.first { it.key == "dhuhr" }.triggerTimeMs
      val offsetState = com.example.island.PrayerTimesCalculator.calculate(
        lat = 24.7136,
        lon = 46.6753,
        cityName = "الرياض",
        nowMs = middayCal.timeInMillis,
        timeZone = riyadhTz,
        offsets = com.example.island.PrayerTimeOffsets(dhuhrMinutes = 12, asrMinutes = -5)
      )
      assertEquals(
        baseDhuhrMs + 12 * 60_000L,
        offsetState.prayers.first { it.key == "dhuhr" }.triggerTimeMs
      )
      assertEquals(
        dayState.prayers.first { it.key == "asr" }.triggerTimeMs - 5 * 60_000L,
        offsetState.prayers.first { it.key == "asr" }.triggerTimeMs
      )

      settingsManager.updatePrayerTimeOffset("asr", 7)
      settingsManager.updatePrayerTimeOffset("maghrib", -4)
      assertEquals(7, settingsManager.settings.value.prayerOffsetAsr)
      assertEquals(-4, settingsManager.settings.value.prayerOffsetMaghrib)
      settingsManager.resetPrayerTimeOffsets()
      assertEquals(0, settingsManager.settings.value.prayerOffsetAsr)
      assertEquals(0, settingsManager.settings.value.prayerOffsetMaghrib)

      // Check pre-Adhan trigger 10 minutes before Dhuhr
      val dhuhrMs = dayState.prayers.first { it.key == "dhuhr" }.triggerTimeMs
      val preAdhanState = com.example.island.PrayerTimesCalculator.calculate(
        lat = 24.7136,
        lon = 46.6753,
        cityName = "الرياض",
        nowMs = dhuhrMs - 10 * 60_000L,
        timeZone = riyadhTz,
        reminderWindowMinutes = 15
      )
      assertTrue(preAdhanState.isPreAdhanAlert)
      assertEquals("الظهر", preAdhanState.nextPrayerNameAr)

      // Late night rollover after Isha -> next prayer rolls to tomorrow's Fajr
      val lateCal = java.util.Calendar.getInstance(riyadhTz).apply {
        set(2026, java.util.Calendar.MAY, 14, 23, 30, 0)
        set(java.util.Calendar.MILLISECOND, 0)
      }
      val nightState = com.example.island.PrayerTimesCalculator.calculate(
        lat = 24.7136,
        lon = 46.6753,
        cityName = "الرياض",
        nowMs = lateCal.timeInMillis,
        timeZone = riyadhTz
      )
      assertEquals("الفجر", nightState.nextPrayerNameAr)

      // Qibla bearings from major cities toward Kaaba (21.4225, 39.8262)
      val cairoQibla = com.example.island.PrayerTimesCalculator.computeQiblaBearing(30.0444, 31.2357)
      val riyadhQibla = com.example.island.PrayerTimesCalculator.computeQiblaBearing(24.7136, 46.6753)
      val jakartaQibla = com.example.island.PrayerTimesCalculator.computeQiblaBearing(-6.2088, 106.8456)
      assertTrue("Cairo Qibla ~136 deg, got $cairoQibla", cairoQibla in 130f..142f)
      assertTrue("Riyadh Qibla ~244 deg, got $riyadhQibla", riyadhQibla in 238f..252f)
      assertTrue("Jakarta Qibla ~295 deg, got $jakartaQibla", jakartaQibla in 288f..302f)

      assertTrue(com.example.island.PrayerTimesCalculator.isAlignedWithQibla(358f, 3f, toleranceDeg = 8f))
      assertFalse(com.example.island.PrayerTimesCalculator.isAlignedWithQibla(120f, 136f, toleranceDeg = 8f))
    } finally {
      settingsManager.importAllSettings(backup)
    }
  }

  @Test
  fun `test football pre-match KICKOFF_SOON reminder, favorite team prioritization, and settings persistence`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val settingsManager = CapsuleSettingsManager.getInstance(context)

    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_PRE_MATCH_REMINDER, true)
    settingsManager.updateFootballReminderMinutes(20)
    settingsManager.updateFavoriteFootballTeam("Real Madrid")
    assertTrue(settingsManager.settings.value.enablePreMatchReminder)
    assertEquals(20, settingsManager.settings.value.footballReminderMinutes)
    assertEquals("Real Madrid", settingsManager.settings.value.favoriteFootballTeam)

    val parsedUtc = com.example.island.FootballRepository.parseIsoUtcMillis("2026-11-23T19:45Z")
    assertTrue(parsedUtc > 0L)

    val now = 1_795_460_000_000L
    val matchOther = com.example.island.FootballMatchItem(
      id = "m_other",
      homeTeam = "Inter",
      awayTeam = "Milan",
      matchPhase = com.example.island.FootballMatchPhase.SCHEDULED,
      kickoffTimeMs = now + 8 * 60_000L
    )
    val matchFav = com.example.island.FootballMatchItem(
      id = "m_fav",
      homeTeam = "Real Madrid",
      awayTeam = "Arsenal",
      matchPhase = com.example.island.FootballMatchPhase.SCHEDULED,
      kickoffTimeMs = now + 12 * 60_000L
    )
    val matchTooFar = com.example.island.FootballMatchItem(
      id = "m_far",
      homeTeam = "PSG",
      awayTeam = "Lyon",
      matchPhase = com.example.island.FootballMatchPhase.SCHEDULED,
      kickoffTimeMs = now + 90 * 60_000L
    )

    val sorted = com.example.island.FootballRepository.sortMatchesForDisplay(
      matches = listOf(matchTooFar, matchOther, matchFav),
      favoriteTeam = "Real Madrid"
    )
    assertEquals("m_fav", sorted.first().id)

    val flagged = com.example.island.FootballRepository.markPreMatchFlags(sorted, reminderMinutes = 15, nowMs = now)
    assertTrue(flagged.first { it.id == "m_fav" }.isPreMatchSoon)
    assertTrue(flagged.first { it.id == "m_other" }.isPreMatchSoon)
    assertFalse(flagged.first { it.id == "m_far" }.isPreMatchSoon)

    // Detect upcoming reminder prefers favorite team first
    val event = com.example.island.FootballRepository.detectUpcomingMatchReminder(
      matches = flagged,
      reminderMinutes = 15,
      favoriteTeam = "Real Madrid",
      nowMs = now,
      alreadyRemindedIds = emptySet()
    )
    assertNotNull(event)
    assertEquals(com.example.island.FootballEventType.KICKOFF_SOON, event!!.type)
    assertEquals("m_fav", event.matchId)

    // Once m_fav & m_other are already reminded, no duplicate banner fires
    val noDup = com.example.island.FootballRepository.detectUpcomingMatchReminder(
      matches = flagged,
      reminderMinutes = 15,
      favoriteTeam = "Real Madrid",
      nowMs = now,
      alreadyRemindedIds = setOf("m_fav", "m_other")
    )
    assertEquals(null, noDup)
  }

  @Test
  fun `test xiaomi battery current normalization and charging tier classification`() {
    assertEquals(0, IslandStateManager.normalizeBatteryCurrentMa(0))
    assertEquals(0, IslandStateManager.normalizeBatteryCurrentMa(Int.MIN_VALUE))
    // Microamps -> milliamps
    assertEquals(5400, IslandStateManager.normalizeBatteryCurrentMa(5_400_000))
    assertEquals(3200, IslandStateManager.normalizeBatteryCurrentMa(-3_200_000))
    // Already milliamps on devices returning mA
    assertEquals(2800, IslandStateManager.normalizeBatteryCurrentMa(2800))

    val (tierHyper, labelHyper) = IslandStateManager.classifyChargingTier(67f, android.os.BatteryManager.BATTERY_PLUGGED_AC)
    assertEquals(3, tierHyper)
    assertEquals("67.0 W", labelHyper)

    val (tierTurbo, labelTurbo) = IslandStateManager.classifyChargingTier(33f, android.os.BatteryManager.BATTERY_PLUGGED_AC)
    assertEquals(2, tierTurbo)
    assertEquals("33.0 W", labelTurbo)

    val (tierFast, labelFast) = IslandStateManager.classifyChargingTier(12f, android.os.BatteryManager.BATTERY_PLUGGED_AC)
    assertEquals(1, tierFast)
    assertEquals("12.0 W", labelFast)
    assertFalse(labelFast.contains("شحن سريع"))

    val (tierStd, labelStd) = IslandStateManager.classifyChargingTier(2.5f, android.os.BatteryManager.BATTERY_PLUGGED_USB)
    assertEquals(0, tierStd)
    assertEquals("2.5 W", labelStd)
    assertFalse(labelStd.contains("شحن قياسي"))
  }

  @Test
  fun `test call termination notification filtering avoids non-call false positives`() {
    // Non-call apps with generic words like "ended" or "انتهت" or "cancelled" must NOT kill an active call
    assertEquals(
      false,
      com.example.media.MusicNotificationListenerService.isCallTerminationNotification(
        pkg = "com.espn.score_center",
        category = android.app.Notification.CATEGORY_STATUS,
        title = "انتهت المباراة",
        text = "ريال مدريد 2 - 1 برشلونة",
        hasActiveCall = true
      )
    )
    assertEquals(
      false,
      com.example.media.MusicNotificationListenerService.isCallTerminationNotification(
        pkg = "com.talabat.android",
        category = android.app.Notification.CATEGORY_STATUS,
        title = "Order Cancelled",
        text = "Your order was cancelled",
        hasActiveCall = true
      )
    )
    assertEquals(
      false,
      com.example.media.MusicNotificationListenerService.isCallTerminationNotification(
        pkg = "com.google.android.calendar",
        category = android.app.Notification.CATEGORY_EVENT,
        title = "Meeting ended",
        text = "Daily Sync",
        hasActiveCall = false
      )
    )

    // Real missed/ended call notifications MUST match
    assertTrue(
      com.example.media.MusicNotificationListenerService.isCallTerminationNotification(
        pkg = "com.google.android.dialer",
        category = android.app.Notification.CATEGORY_MISSED_CALL,
        title = "أحمد",
        text = "اليوم",
        hasActiveCall = false
      )
    )
    assertTrue(
      com.example.media.MusicNotificationListenerService.isCallTerminationNotification(
        pkg = "com.google.android.dialer",
        category = android.app.Notification.CATEGORY_CALL,
        title = "Call ended",
        text = "02:14",
        hasActiveCall = true
      )
    )
    assertTrue(
      com.example.media.MusicNotificationListenerService.isCallTerminationNotification(
        pkg = "com.whatsapp",
        category = android.app.Notification.CATEGORY_CALL,
        title = "انتهت المكالمة",
        text = "05:30",
        hasActiveCall = true
      )
    )
  }

  @Test
  fun `test github update url validation blocks non-https schemes`() {
    assertTrue(com.example.update.GitHubUpdateManager.isSafeHttpsUrl("https://github.com/tito9pytwo-lang/Dynamic_249/releases/latest"))
    assertEquals(false, com.example.update.GitHubUpdateManager.isSafeHttpsUrl("http://github.com/tito9pytwo-lang/Dynamic_249/app.apk"))
    assertEquals(false, com.example.update.GitHubUpdateManager.isSafeHttpsUrl("javascript:alert(1)"))
    assertEquals(false, com.example.update.GitHubUpdateManager.isSafeHttpsUrl("file:///sdcard/Download/update.apk"))
    assertEquals(false, com.example.update.GitHubUpdateManager.isSafeHttpsUrl(""))

    val maliciousJson = """
      {
        "tag_name": "v9.9.9",
        "name": "v9.9.9",
        "html_url": "javascript:alert(1)",
        "assets": [
          {
            "name": "app-release.apk",
            "browser_download_url": "http://insecure.example.com/app-release.apk",
            "size": 12345
          }
        ]
      }
    """.trimIndent()
    val parsed = com.example.update.GitHubUpdateManager.parseReleaseJson(
      jsonStr = maliciousJson,
      configuredRepo = "tito9pytwo-lang/Dynamic_249",
      currentVersionName = "1.0"
    )
    assertEquals("", parsed.apkDownloadUrl)
    assertEquals("", parsed.releaseHtmlUrl)
    assertEquals(false, parsed.isUpdateAvailable)
  }

  @Test
  fun `test football team autocomplete suggestions and VAR goal disallowed event detection`() {
    val liveMatch = com.example.island.FootballMatchItem(
      id = "live_1",
      homeTeam = "Al-Rayyan Custom",
      awayTeam = "Duhail SC",
      matchPhase = com.example.island.FootballMatchPhase.LIVE_PLAY
    )

    val arabicSuggestions = com.example.island.FootballRepository.suggestTeams("ري", listOf(liveMatch))
    assertTrue(arabicSuggestions.any { it.englishName == "Real Madrid" && it.arabicName == "ريال مدريد" })

    val hilalSuggestions = com.example.island.FootballRepository.suggestTeams("هل", listOf(liveMatch))
    assertTrue(hilalSuggestions.any { it.englishName == "Al Hilal" })
    assertEquals("Al Hilal", hilalSuggestions.first().englishName)

    val englishPrefix = com.example.island.FootballRepository.suggestTeams("Bar", listOf(liveMatch))
    assertTrue(englishPrefix.any { it.englishName == "Barcelona" })

    val liveSuggestions = com.example.island.FootballRepository.suggestTeams("Rayyan", listOf(liveMatch))
    assertTrue(liveSuggestions.any { it.englishName == "Al-Rayyan Custom" })

    // Arabic saved team resolves against English match team name
    assertTrue(com.example.island.FootballRepository.matchesFavoriteTeam(liveMatch.copy(homeTeam = "Real Madrid"), "ريال مدريد"))

    // VAR goal disallowed detection when home or away score drops back down
    val afterGoal = com.example.island.FootballMatchItem(
      id = "m_var",
      homeTeam = "Real Madrid",
      awayTeam = "Barcelona",
      homeScore = 2,
      awayScore = 1,
      matchPhase = com.example.island.FootballMatchPhase.LIVE_PLAY
    )
    val afterVarRevertHome = afterGoal.copy(homeScore = 1)
    val varEventHome = com.example.island.FootballRepository.detectMatchEvent(listOf(afterGoal), listOf(afterVarRevertHome))
    assertNotNull(varEventHome)
    assertEquals(com.example.island.FootballEventType.GOAL_DISALLOWED, varEventHome!!.type)
    assertEquals(com.example.island.FootballScoringSide.HOME, varEventHome.scoringSide)

    val afterVarRevertAway = afterGoal.copy(awayScore = 0)
    val varEventAway = com.example.island.FootballRepository.detectMatchEvent(listOf(afterGoal), listOf(afterVarRevertAway))
    assertNotNull(varEventAway)
    assertEquals(com.example.island.FootballEventType.GOAL_DISALLOWED, varEventAway!!.type)
    assertEquals(com.example.island.FootballScoringSide.AWAY, varEventAway.scoringSide)
  }

  @Test
  fun `test github update zip extraction skips traversal entries and extracts valid apk`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val tempZip = java.io.File(context.cacheDir, "test_update_bundle.zip")
    tempZip.delete()
    java.util.zip.ZipOutputStream(java.io.FileOutputStream(tempZip)).use { zos ->
      zos.putNextEntry(java.util.zip.ZipEntry("../evil.apk"))
      zos.write("malicious".toByteArray())
      zos.closeEntry()
      zos.putNextEntry(java.util.zip.ZipEntry("release/app-release.apk"))
      zos.write("PK-valid-apk-payload".toByteArray())
      zos.closeEntry()
    }
    try {
      val extracted = com.example.update.GitHubUpdateManager.extractApkFromZip(context, tempZip)
      assertNotNull(extracted)
      assertTrue(extracted!!.name.endsWith(".apk"))
      assertEquals("PK-valid-apk-payload", extracted.readText())
      extracted.delete()
    } finally {
      tempZip.delete()
    }
  }

  @Test
  fun `test installed release confirmation prevents repeat update prompts after installing`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val trackingPrefs = context.applicationContext.getSharedPreferences("github_update_tracking_prefs", Context.MODE_PRIVATE)
    trackingPrefs.edit().clear().commit()

    val releaseV2Json = """
      {
        "id": 900200,
        "tag_name": "v2.0.0",
        "name": "الإصدار 2.0",
        "published_at": "2026-11-23T12:00:00Z",
        "html_url": "https://github.com/tito9pytwo-lang/Dynamic_249/releases/tag/v2.0.0",
        "assets": [
          {
            "name": "app-release.apk",
            "size": 15000000,
            "browser_download_url": "https://github.com/tito9pytwo-lang/Dynamic_249/releases/download/v2.0.0/app-release.apk"
          }
        ]
      }
    """.trimIndent()

    val releaseV21Json = """
      {
        "id": 900210,
        "tag_name": "v2.1.0",
        "name": "الإصدار 2.1",
        "published_at": "2026-11-24T12:00:00Z",
        "html_url": "https://github.com/tito9pytwo-lang/Dynamic_249/releases/tag/v2.1.0",
        "assets": [
          {
            "name": "app-release.apk",
            "size": 15500000,
            "browser_download_url": "https://github.com/tito9pytwo-lang/Dynamic_249/releases/download/v2.1.0/app-release.apk"
          }
        ]
      }
    """.trimIndent()

    // 1. Before update is installed: v2.0.0 shows as available
    val beforeInstall = com.example.update.GitHubUpdateManager.parseReleaseJson(
      jsonStr = releaseV2Json,
      configuredRepo = "tito9pytwo-lang/Dynamic_249",
      currentVersionName = "1.0"
    )
    assertTrue(beforeInstall.isUpdateAvailable)
    assertEquals(900200L, beforeInstall.releaseId)

    // 2. When pending install was recorded with an earlier preUpdateTime, syncConfirmedInstalledRelease checks PackageManager
    val pkgInfo = context.packageManager.getPackageInfo(context.packageName, 0)
    pkgInfo.lastUpdateTime = 2_000_000L
    @Suppress("DEPRECATION")
    pkgInfo.versionCode = 2
    org.robolectric.Shadows.shadowOf(context.packageManager).installPackage(pkgInfo)

    com.example.update.GitHubUpdateManager.recordPendingReleaseInstall(
      context = context,
      tag = "v2.0.0",
      releaseId = 900200L,
      publishedAtFull = "2026-11-23T12:00:00Z",
      installedInfo = com.example.update.InstalledAppVersionInfo(
        versionName = "1.0",
        versionCode = 1L,
        lastUpdateTime = 1_000_000L,
        firstInstallTime = 1_000_000L
      )
    )

    // After sync, PackageManager shows newer lastUpdateTime (2M > 1M) & versionCode (2 > 1) -> promoted to confirmed
    com.example.update.GitHubUpdateManager.syncConfirmedInstalledRelease(context)
    val confirmedTag = trackingPrefs.getString("confirmed_installed_tag", "")
    assertEquals("v2.0.0", confirmedTag)

    // 3. Re-parsing the same v2.0.0 release (even if internal versionName stayed 1.0) MUST NOT re-prompt
    val afterSameRelease = com.example.update.GitHubUpdateManager.parseReleaseJson(
      jsonStr = releaseV2Json,
      configuredRepo = "tito9pytwo-lang/Dynamic_249",
      currentVersionName = "1.0",
      confirmedInstalledTag = "v2.0.0",
      confirmedInstalledReleaseId = 900200L,
      confirmedInstalledPublishedAt = "2026-11-23T12:00:00Z"
    )
    assertFalse(afterSameRelease.isUpdateAvailable)

    // 4. A genuinely newer release v2.1.0 MUST still trigger update availability
    val afterNewerRelease = com.example.update.GitHubUpdateManager.parseReleaseJson(
      jsonStr = releaseV21Json,
      configuredRepo = "tito9pytwo-lang/Dynamic_249",
      currentVersionName = "1.0",
      confirmedInstalledTag = "v2.0.0",
      confirmedInstalledReleaseId = 900200L,
      confirmedInstalledPublishedAt = "2026-11-23T12:00:00Z"
    )
    assertTrue(afterNewerRelease.isUpdateAvailable)
    assertEquals("v2.1.0", afterNewerRelease.latestVersionTag)

    trackingPrefs.edit().clear().commit()
  }

  @Test
  fun `test multiple favorite football teams add deduplicate remove clear and match priority`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val settingsManager = CapsuleSettingsManager.getInstance(context)
    settingsManager.clearFavoriteFootballTeams()
    assertTrue(settingsManager.settings.value.effectiveFavoriteFootballTeams.isEmpty())

    // Add first favorite team
    assertTrue(settingsManager.addFavoriteFootballTeam("ريال مدريد"))
    // Duplicate via English alias must be rejected
    assertFalse(settingsManager.addFavoriteFootballTeam("Real Madrid"))
    // Add second distinct team
    assertTrue(settingsManager.addFavoriteFootballTeam("الهلال"))

    val saved = settingsManager.settings.value.effectiveFavoriteFootballTeams
    assertEquals(2, saved.size)
    assertEquals("الهلال", saved[0])
    assertEquals("ريال مدريد", saved[1])

    // Multi-team match sorting puts any saved team's scheduled match first
    val now = 1_795_460_000_000L
    val matchOther = com.example.island.FootballMatchItem(
      id = "other",
      homeTeam = "Arsenal",
      awayTeam = "Chelsea",
      matchPhase = com.example.island.FootballMatchPhase.SCHEDULED,
      kickoffTimeMs = now + 5 * 60_000L
    )
    val matchReal = com.example.island.FootballMatchItem(
      id = "fav_real",
      homeTeam = "Real Madrid",
      awayTeam = "Sevilla",
      matchPhase = com.example.island.FootballMatchPhase.SCHEDULED,
      kickoffTimeMs = now + 10 * 60_000L
    )
    val sorted = com.example.island.FootballRepository.sortMatchesForDisplay(
      matches = listOf(matchOther, matchReal),
      favoriteTeams = saved
    )
    assertEquals("fav_real", sorted.first().id)

    // Remove by alias / Arabic removes cleanly
    assertTrue(settingsManager.removeFavoriteFootballTeam("ريال مدريد"))
    assertEquals(listOf("الهلال"), settingsManager.settings.value.effectiveFavoriteFootballTeams)

    // Clear all empties list
    settingsManager.clearFavoriteFootballTeams()
    assertTrue(settingsManager.settings.value.effectiveFavoriteFootballTeams.isEmpty())
    assertEquals("", settingsManager.settings.value.favoriteFootballTeam)
  }

  @Test
  fun `test football team directory parsing, crest visual resolution, details card data, and suggestion logos`() {
    val directorySample = """
      {
        "sports": [
          {
            "leagues": [
              {
                "teams": [
                  {
                    "team": {
                      "shortDisplayName": "Al Hilal",
                      "displayName": "Al-Hilal Saudi FC",
                      "abbreviation": "HIL",
                      "logos": [
                        { "href": "http://a.espncdn.com/i/teamlogos/soccer/500/99901.png" }
                      ]
                    }
                  }
                ]
              }
            ]
          }
        ]
      }
    """.trimIndent()

    val parsedDirectory = com.example.island.FootballRepository.parseEspnTeamsDirectoryJson(directorySample)
    assertTrue(parsedDirectory.any { it.first == "Al Hilal" && it.second.startsWith("https://") && it.third == "HIL" })

    // Suggestions for "اله" (Al Hilal) should pick up the discovered https crest URL and metadata
    val hilalSuggestions = com.example.island.FootballRepository.suggestTeams("اله", emptyList())
    val hilalEntry = hilalSuggestions.firstOrNull { it.englishName == "Al Hilal" }
    assertNotNull(hilalEntry)
    assertEquals("https://a.espncdn.com/i/teamlogos/soccer/500/99901.png", hilalEntry!!.logoUrl)
    assertEquals("HIL", hilalEntry.shortCode)
    assertEquals("السعودية", hilalEntry.countryAr)
    assertTrue(hilalEntry.venueOrInfoAr.isNotBlank())

    // Built-in verified crest resolves immediately for Real Madrid and matches live match metadata
    val realLiveMatch = com.example.island.FootballMatchItem(
      id = "rm_live",
      leagueNameAr = "دوري الأبطال",
      homeTeam = "Real Madrid",
      awayTeam = "Bayern Munich",
      homeScore = 2,
      awayScore = 1,
      minuteOrStatus = "64'",
      isLive = true,
      matchPhase = com.example.island.FootballMatchPhase.LIVE_PLAY
    )
    val details = com.example.island.FootballRepository.resolveTeamDetails("ريال مدريد", listOf(realLiveMatch))
    assertEquals("ريال مدريد", details.displayNameAr)
    assertEquals("Real Madrid", details.englishName)
    assertEquals("RMA", details.shortCode)
    assertEquals("إسبانيا", details.countryAr)
    assertTrue(details.logoUrl.contains("/86.png"))
    assertEquals("rm_live", details.liveOrTodayMatch?.id)
  }

  @Test
  fun `test football goal and VAR vibration rules and waveform timings`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val settingsManager = CapsuleSettingsManager.getInstance(context)
    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_FOOTBALL_SCORES, true)
    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_HAPTIC, true)

    val goalHome = com.example.island.FootballMatchEvent(
      matchId = "m1",
      type = com.example.island.FootballEventType.GOAL,
      titleAr = "هدف!",
      subtitleAr = "Real Madrid • 1 - 0",
      scoringSide = com.example.island.FootballScoringSide.HOME
    )
    val goalAway = goalHome.copy(scoringSide = com.example.island.FootballScoringSide.AWAY)
    val goalBoth = goalHome.copy(scoringSide = com.example.island.FootballScoringSide.BOTH)
    val disallowed = goalHome.copy(type = com.example.island.FootballEventType.GOAL_DISALLOWED)
    val halftime = goalHome.copy(type = com.example.island.FootballEventType.HALFTIME)

    val enabledSettings = settingsManager.settings.value
    assertTrue(IslandStateManager.shouldVibrateForFootballEvent(goalHome, enabledSettings))
    assertTrue(IslandStateManager.shouldVibrateForFootballEvent(goalAway, enabledSettings))
    assertTrue(IslandStateManager.shouldVibrateForFootballEvent(goalBoth, enabledSettings))
    assertTrue(IslandStateManager.shouldVibrateForFootballEvent(disallowed, enabledSettings))
    assertFalse(IslandStateManager.shouldVibrateForFootballEvent(halftime, enabledSettings))

    assertTrue(IslandStateManager.buildGoalVibrationTimings(com.example.island.FootballEventType.GOAL).size >= 6)
    assertTrue(IslandStateManager.buildGoalVibrationTimings(com.example.island.FootballEventType.GOAL_DISALLOWED).size >= 4)
    assertEquals(0, IslandStateManager.buildGoalVibrationTimings(com.example.island.FootballEventType.FULL_TIME).size)

    // Respects hapticFeedback disabled
    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_HAPTIC, false)
    assertFalse(IslandStateManager.shouldVibrateForFootballEvent(goalHome, settingsManager.settings.value))
    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_HAPTIC, true)
  }

  @Test
  fun `test tapping favorite team focuses its live match in capsule`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    IslandStateManager.clearAllTransientStates()

    val matchOther = com.example.island.FootballMatchItem(
      id = "match_other",
      leagueNameAr = "الإنجليزي",
      homeTeam = "Arsenal",
      awayTeam = "Chelsea",
      homeScore = 0,
      awayScore = 0,
      minuteOrStatus = "21'",
      isLive = true,
      matchPhase = com.example.island.FootballMatchPhase.LIVE_PLAY
    )
    val matchReal = com.example.island.FootballMatchItem(
      id = "match_real",
      leagueNameAr = "الإسباني",
      homeTeam = "Barcelona",
      awayTeam = "Real Madrid",
      homeScore = 1,
      awayScore = 2,
      minuteOrStatus = "78'",
      isLive = true,
      matchPhase = com.example.island.FootballMatchPhase.LIVE_PLAY
    )

    val field = IslandStateManager::class.java.getDeclaredField("_footballState")
    field.isAccessible = true
    @Suppress("UNCHECKED_CAST")
    val flow = field.get(IslandStateManager) as kotlinx.coroutines.flow.MutableStateFlow<com.example.island.FootballState>
    val previous = flow.value
    try {
      flow.value = com.example.island.FootballState(
        isLoaded = true,
        isAlertActive = false,
        matches = listOf(matchOther, matchReal),
        selectedIndex = 0
      )

      // Focusing "ريال مدريد" selects index 1 (matchReal) and activates FOOTBALL card in capsule
      val found = IslandStateManager.focusFavoriteTeamMatch(context, "ريال مدريد")
      assertTrue(found)
      assertEquals(1, IslandStateManager.footballState.value.selectedIndex)
      assertEquals("match_real", IslandStateManager.footballState.value.currentMatch?.id)
      assertTrue(IslandStateManager.footballState.value.isAlertActive)
      assertEquals(com.example.island.IslandActiveCard.FOOTBALL, IslandStateManager.activeCard.value)

      // Unknown / non-playing team returns false cleanly
      assertFalse(IslandStateManager.focusFavoriteTeamMatch(context, "النصر"))
    } finally {
      flow.value = previous
      IslandStateManager.clearAllTransientStates()
    }
  }

  @Test
  fun `test app version 2_0_26 and signing certificate fingerprint compatibility checks`() {
    assertEquals("2.0.26", BuildConfig.VERSION_NAME)
    assertEquals(20026, BuildConfig.VERSION_CODE)

    val certA = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8)
    val certB = byteArrayOf(9, 10, 11, 12, 13, 14, 15, 16)
    val shaA = com.example.update.GitHubUpdateManager.formatSha256Fingerprint(certA)
    val shaB = com.example.update.GitHubUpdateManager.formatSha256Fingerprint(certB)

    // Identical SHA-256 signatures -> compatible
    assertTrue(com.example.update.GitHubUpdateManager.areSigningCertificatesCompatible(listOf(shaA), listOf(shaA)))
    // Case-insensitive match -> compatible
    assertTrue(com.example.update.GitHubUpdateManager.areSigningCertificatesCompatible(listOf(shaA), listOf(shaA.lowercase())))
    // Different signatures -> mismatch detected before Android installer rejects it
    assertFalse(com.example.update.GitHubUpdateManager.areSigningCertificatesCompatible(listOf(shaA), listOf(shaB)))
    // Unreadable/empty archive signatures safely fall back to letting system verify
    assertTrue(com.example.update.GitHubUpdateManager.areSigningCertificatesCompatible(listOf(shaA), emptyList()))
    assertTrue(com.example.update.GitHubUpdateManager.areSigningCertificatesCompatible(emptyList(), listOf(shaB)))

    val compact = com.example.update.GitHubUpdateManager.compactSha256Label(shaA)
    assertTrue(compact.contains("…"))
  }

  @Test
  fun `test pinned weather works without music playing`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    IslandStateManager.clearAllTransientStates()

    val settingsManager = CapsuleSettingsManager.getInstance(context)
    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_WEATHER_ALERTS, true)
    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_PIN_WEATHER, true)

    val weatherField = IslandStateManager::class.java.getDeclaredField("_weatherState")
    weatherField.isAccessible = true
    @Suppress("UNCHECKED_CAST")
    val weatherFlow = weatherField.get(IslandStateManager) as kotlinx.coroutines.flow.MutableStateFlow<com.example.island.WeatherState>
    val previousWeather = weatherFlow.value
    try {
      // Even before weather data finishes fetching (isLoaded = false), pinned weather must remain active with no music
      weatherFlow.value = com.example.island.WeatherState(isLoaded = false, isLoading = true, isAlertActive = false)
      val settings = settingsManager.settings.value
      assertTrue(IslandStateManager.hasRenderableActivity(null, settings))
      assertEquals(
        com.example.island.IslandActiveCard.WEATHER,
        IslandStateManager.resolvePrimaryMiniCard(null, settings)
      )

      // Once weather is loaded, it stays pinned with trackInfo = null
      weatherFlow.value = com.example.island.WeatherState(
        isLoaded = true,
        isLoading = false,
        cityName = "الرياض",
        temperatureC = 29,
        conditionAr = "مشمس",
        isAlertActive = false
      )
      assertTrue(IslandStateManager.hasRenderableActivity(null, settings))
      assertEquals(
        com.example.island.IslandActiveCard.WEATHER,
        IslandStateManager.resolvePrimaryMiniCard(null, settings)
      )
    } finally {
      weatherFlow.value = previousWeather
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_PIN_WEATHER, false)
      IslandStateManager.clearAllTransientStates()
    }
  }

  @Test
  fun `test tab switch to audio and swipe dismiss hide active cards cleanly without lock`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    IslandStateManager.clearAllTransientStates()

    val settingsManager = CapsuleSettingsManager.getInstance(context)
    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_PIN_STEPS, false)
    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_PIN_PRAYER, false)
    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_DUAL_CAPSULE, true)
    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_FOOTBALL_SCORES, true)
    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_WEATHER_ALERTS, true)
    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_PIN_WEATHER, true)

    val footballField = IslandStateManager::class.java.getDeclaredField("_footballState")
    footballField.isAccessible = true
    @Suppress("UNCHECKED_CAST")
    val footballFlow = footballField.get(IslandStateManager) as kotlinx.coroutines.flow.MutableStateFlow<com.example.island.FootballState>
    val previousFootball = footballFlow.value

    val weatherField = IslandStateManager::class.java.getDeclaredField("_weatherState")
    weatherField.isAccessible = true
    @Suppress("UNCHECKED_CAST")
    val weatherFlow = weatherField.get(IslandStateManager) as kotlinx.coroutines.flow.MutableStateFlow<com.example.island.WeatherState>
    val previousWeather = weatherFlow.value

    val triggerMethod = IslandStateManager::class.java.getDeclaredMethod(
      "triggerFootballEventBanner",
      Context::class.java,
      com.example.island.FootballMatchEvent::class.java
    )
    triggerMethod.isAccessible = true

    try {
      weatherFlow.value = com.example.island.WeatherState(
        isLoaded = true,
        isLoading = false,
        cityName = "الرياض",
        temperatureC = 29,
        conditionAr = "مشمس",
        isAlertActive = false
      )
      val liveMatch = com.example.island.FootballMatchItem(
        id = "suppress_test_match",
        leagueNameAr = "الإسباني",
        homeTeam = "Real Madrid",
        awayTeam = "Sevilla",
        homeScore = 2,
        awayScore = 1,
        minuteOrStatus = "64'",
        isLive = true,
        matchPhase = com.example.island.FootballMatchPhase.LIVE_PLAY
      )
      footballFlow.value = com.example.island.FootballState(
        isLoaded = true,
        isAlertActive = true,
        matches = listOf(liveMatch),
        selectedIndex = 0
      )
      IslandStateManager.selectCard(com.example.island.IslandActiveCard.FOOTBALL)

      val settings = settingsManager.settings.value
      assertEquals(
        com.example.island.IslandActiveCard.FOOTBALL,
        IslandStateManager.resolvePrimaryMiniCard(null, settings)
      )
      assertEquals(
        com.example.island.IslandActiveCard.WEATHER,
        IslandStateManager.getSecondaryActiveCard(null, settings, com.example.island.IslandActiveCard.FOOTBALL)
      )

      // Switching from FOOTBALL tab to RINGER (Sound) inside expanded capsule hides FOOTBALL from primary & side capsules
      IslandStateManager.onExpandedTabSwitched(
        fromCard = com.example.island.IslandActiveCard.FOOTBALL,
        toCard = com.example.island.IslandActiveCard.RINGER,
        trackInfo = null
      )
      assertTrue(IslandStateManager.isCardSuppressed(com.example.island.IslandActiveCard.FOOTBALL))
      assertEquals(
        com.example.island.IslandActiveCard.WEATHER,
        IslandStateManager.resolvePrimaryMiniCard(null, settings)
      )
      assertNull(
        IslandStateManager.getSecondaryActiveCard(null, settings, com.example.island.IslandActiveCard.WEATHER)
      )

      // Live goal polling banner must NOT pop suppressed FOOTBALL card back unexpectedly
      val seqBefore = IslandStateManager.activityEventSeq.value
      triggerMethod.invoke(
        IslandStateManager,
        context,
        com.example.island.FootballMatchEvent(
          matchId = liveMatch.id,
          type = com.example.island.FootballEventType.GOAL,
          titleAr = "هدف لـ Real Madrid!",
          homeTeam = liveMatch.homeTeam,
          awayTeam = liveMatch.awayTeam,
          homeScore = 3,
          awayScore = 1,
          scoringSide = com.example.island.FootballScoringSide.HOME
        )
      )
      assertEquals(seqBefore, IslandStateManager.activityEventSeq.value)
      assertFalse(IslandStateManager.footballState.value.isAlertActive)

      // Swiping the capsule away while pinned WEATHER is primary suppresses WEATHER cleanly
      IslandStateManager.onCapsuleSwipedDismissed(null, settings)
      assertTrue(IslandStateManager.isCardSuppressed(com.example.island.IslandActiveCard.WEATHER))
      assertNull(IslandStateManager.resolvePrimaryMiniCard(null, settings))
      assertFalse(IslandStateManager.hasRenderableActivity(null, settings))

      // Explicit user action restores both cards cleanly
      IslandStateManager.showWeatherCard(context)
      assertFalse(IslandStateManager.isCardSuppressed(com.example.island.IslandActiveCard.WEATHER))
      assertEquals(
        com.example.island.IslandActiveCard.WEATHER,
        IslandStateManager.resolvePrimaryMiniCard(null, settings)
      )

      IslandStateManager.showFootballCard(context)
      assertFalse(IslandStateManager.isCardSuppressed(com.example.island.IslandActiveCard.FOOTBALL))
      assertEquals(
        com.example.island.IslandActiveCard.FOOTBALL,
        IslandStateManager.resolvePrimaryMiniCard(null, settings)
      )
    } finally {
      footballFlow.value = previousFootball
      weatherFlow.value = previousWeather
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_PIN_WEATHER, false)
      IslandStateManager.clearAllTransientStates()
    }
  }

  @Test
  fun `test swipe up to weather during music clears immediately when music stops`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    IslandStateManager.clearAllTransientStates()

    val settingsManager = CapsuleSettingsManager.getInstance(context)
    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_PIN_STEPS, false)
    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_PIN_PRAYER, false)
    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_PIN_WEATHER, false)
    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_PIN_FOOTBALL, false)
    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_WEATHER_ALERTS, true)
    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_FOOTBALL_SCORES, false)
    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_PRAYER_ALERTS, false)
    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_STEPS_COUNTER, false)
    settingsManager.updateShowWhenIdle(false)

    val weatherField = IslandStateManager::class.java.getDeclaredField("_weatherState")
    weatherField.isAccessible = true
    @Suppress("UNCHECKED_CAST")
    val weatherFlow = weatherField.get(IslandStateManager) as kotlinx.coroutines.flow.MutableStateFlow<com.example.island.WeatherState>
    val previousWeather = weatherFlow.value

    try {
      weatherFlow.value = com.example.island.WeatherState(
        isLoaded = true,
        isLoading = false,
        cityName = "الرياض",
        temperatureC = 28,
        conditionAr = "مشمس",
        isAlertActive = false
      )
      val playingTrack = com.example.media.MediaTrackInfo(
        title = "Cyber Pulse",
        artist = "Artist",
        isPlaying = true,
        durationMs = 180_000L,
        currentPositionMs = 12_000L
      )
      val settings = settingsManager.settings.value
      IslandStateManager.onObservedMediaPlayback(playingTrack, isExpanded = false, settings = settings)

      // Swipe up from Music -> Weather card
      val cycled = IslandStateManager.cycleToNextCard(
        trackInfo = playingTrack,
        settings = settings,
        fromCard = com.example.island.IslandActiveCard.MUSIC
      )
      assertEquals(com.example.island.IslandActiveCard.WEATHER, cycled)
      assertTrue(IslandStateManager.weatherState.value.isAlertActive)
      assertEquals(
        com.example.island.IslandActiveCard.WEATHER,
        IslandStateManager.resolvePrimaryMiniCard(playingTrack, settings)
      )

      // Pausing music must immediately dismiss the unpinned swipe-peek Weather card while keeping paused MUSIC activity resumable
      val pausedTrack = playingTrack.copy(isPlaying = false)
      IslandStateManager.onObservedMediaPlayback(pausedTrack, isExpanded = false, settings = settings)
      assertFalse(IslandStateManager.weatherState.value.isAlertActive)
      assertEquals(com.example.island.IslandActiveCard.MUSIC, IslandStateManager.activeCard.value)
      assertEquals(com.example.island.IslandActiveCard.MUSIC, IslandStateManager.resolvePrimaryMiniCard(pausedTrack, settings))
      assertTrue(IslandStateManager.hasRenderableActivity(pausedTrack, settings))

      // Re-test when track clears to null directly
      IslandStateManager.onObservedMediaPlayback(playingTrack, isExpanded = false, settings = settings)
      IslandStateManager.cycleToNextCard(
        trackInfo = playingTrack,
        settings = settings,
        fromCard = com.example.island.IslandActiveCard.MUSIC
      )
      assertTrue(IslandStateManager.weatherState.value.isAlertActive)
      IslandStateManager.onObservedMediaPlayback(null, isExpanded = false, settings = settings)
      assertFalse(IslandStateManager.weatherState.value.isAlertActive)
      assertNull(IslandStateManager.resolvePrimaryMiniCard(null, settings))
      assertFalse(IslandStateManager.hasRenderableActivity(null, settings))
    } finally {
      weatherFlow.value = previousWeather
      IslandStateManager.clearAllTransientStates()
    }
  }

  @Test
  fun `test resolveMiniTransitionKey renders preview cards when showWhenIdle is false`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val settingsManager = CapsuleSettingsManager.getInstance(context)
    settingsManager.updateShowWhenIdle(false)
    val idleDisabledSettings = settingsManager.settings.value

    // Non-music preview cards must never collapse to MUSIC_IDLE when showWhenIdle is false
    assertEquals(
      IslandActiveCard.WEATHER.name,
      com.example.ui.capsule.resolveMiniTransitionKey(
        primaryCard = IslandActiveCard.WEATHER,
        trackInfo = null,
        settings = idleDisabledSettings,
        isPostCollapseMusicHold = false
      )
    )
    assertEquals(
      IslandActiveCard.FOOTBALL.name,
      com.example.ui.capsule.resolveMiniTransitionKey(
        primaryCard = IslandActiveCard.FOOTBALL,
        trackInfo = null,
        settings = idleDisabledSettings,
        isPostCollapseMusicHold = true
      )
    )
    assertEquals(
      IslandActiveCard.PRAYER.name,
      com.example.ui.capsule.resolveMiniTransitionKey(
        primaryCard = IslandActiveCard.PRAYER,
        trackInfo = null,
        settings = idleDisabledSettings,
        isPostCollapseMusicHold = false
      )
    )
    assertEquals(
      IslandActiveCard.BATTERY.name,
      com.example.ui.capsule.resolveMiniTransitionKey(
        primaryCard = IslandActiveCard.BATTERY,
        trackInfo = null,
        settings = idleDisabledSettings,
        isPostCollapseMusicHold = false
      )
    )

    // MUSIC or no active card with showWhenIdle=false maps to MUSIC_IDLE
    assertEquals(
      "MUSIC_IDLE",
      com.example.ui.capsule.resolveMiniTransitionKey(
        primaryCard = IslandActiveCard.MUSIC,
        trackInfo = null,
        settings = idleDisabledSettings,
        isPostCollapseMusicHold = false
      )
    )
    assertEquals(
      "MUSIC_IDLE",
      com.example.ui.capsule.resolveMiniTransitionKey(
        primaryCard = null,
        trackInfo = null,
        settings = idleDisabledSettings,
        isPostCollapseMusicHold = false
      )
    )
  }

  @Test
  fun `test selectFootballLeague activates live football capsule preview immediately`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    IslandStateManager.clearAllTransientStates()

    val settingsManager = CapsuleSettingsManager.getInstance(context)
    settingsManager.toggleFeature(CapsuleSettingsManager.KEY_FOOTBALL_SCORES, true)
    settingsManager.updateShowWhenIdle(false)

    val footballField = IslandStateManager::class.java.getDeclaredField("_footballState")
    footballField.isAccessible = true
    @Suppress("UNCHECKED_CAST")
    val footballFlow = footballField.get(IslandStateManager) as kotlinx.coroutines.flow.MutableStateFlow<com.example.island.FootballState>
    val previousFootball = footballFlow.value

    val jobField = IslandStateManager::class.java.getDeclaredField("footballFetchJob")
    jobField.isAccessible = true

    try {
      val seqBefore = IslandStateManager.activityEventSeq.value
      IslandStateManager.selectFootballLeague(context, "esp.1")
      // Cancel async HTTP job immediately so test stays fast & deterministic offline
      (jobField.get(IslandStateManager) as? kotlinx.coroutines.Job)?.cancel()

      val updated = IslandStateManager.footballState.value
      assertEquals("esp.1", updated.leagueCode)
      assertEquals("الإسباني", updated.leagueNameAr)
      assertTrue(updated.isAlertActive)
      assertEquals(0, updated.selectedIndex)
      assertEquals(IslandActiveCard.FOOTBALL, IslandStateManager.activeCard.value)
      assertTrue(IslandStateManager.activityEventSeq.value > seqBefore)

      val settings = settingsManager.settings.value
      assertEquals(
        IslandActiveCard.FOOTBALL,
        IslandStateManager.resolvePrimaryMiniCard(null, settings)
      )
      assertEquals(
        IslandActiveCard.FOOTBALL.name,
        com.example.ui.capsule.resolveMiniTransitionKey(
          primaryCard = IslandStateManager.resolvePrimaryMiniCard(null, settings),
          trackInfo = null,
          settings = settings,
          isPostCollapseMusicHold = false
        )
      )
    } finally {
      (jobField.get(IslandStateManager) as? kotlinx.coroutines.Job)?.cancel()
      footballFlow.value = previousFootball
      settingsManager.updateFootballLeagueCode("ksa.1")
      IslandStateManager.clearAllTransientStates()
    }
  }

  @Test
  fun `test GitHubUpdateManager rate limit cooldown timer, atom fallback parser, and duplicate check blocking`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = context.applicationContext.getSharedPreferences("github_update_tracking_prefs", Context.MODE_PRIVATE)
    val tickerField = com.example.update.GitHubUpdateManager::class.java.getDeclaredField("cooldownTickerJob")
    tickerField.isAccessible = true
    val stateField = com.example.update.GitHubUpdateManager::class.java.getDeclaredField("_state")
    stateField.isAccessible = true
    @Suppress("UNCHECKED_CAST")
    val stateFlow = stateField.get(com.example.update.GitHubUpdateManager) as kotlinx.coroutines.flow.MutableStateFlow<com.example.update.AppUpdateState>
    val prevState = stateFlow.value

    try {
      // 1. Timer formatting & rate limit header calculation
      assertEquals("00:30", com.example.update.GitHubUpdateManager.formatCooldownTimer(30))
      assertEquals("02:05", com.example.update.GitHubUpdateManager.formatCooldownTimer(125))

      val nowMs = 1_700_000_000_000L
      assertEquals(
        180_000L,
        com.example.update.GitHubUpdateManager.computeRateLimitWaitMs(
          retryAfterHeader = "180",
          rateLimitResetHeader = null,
          nowMs = nowMs
        )
      )
      assertEquals(
        300_000L,
        com.example.update.GitHubUpdateManager.computeRateLimitWaitMs(
          retryAfterHeader = null,
          rateLimitResetHeader = ((nowMs / 1000L) + 300L).toString(),
          nowMs = nowMs
        )
      )

      // 2. Public Atom feed fallback parsing works cleanly when API returns 403/429
      val sampleAtom = """
        <feed xmlns="http://www.w3.org/2005/Atom">
          <entry>
            <id>tag:github.com,2008:Repository/123/v9.9.9</id>
            <updated>2026-11-25T03:00:00Z</updated>
            <link rel="alternate" href="https://github.com/tito9pytwo-lang/Dynamic_249/releases/tag/v9.9.9"/>
            <title>Release v9.9.9</title>
          </entry>
        </feed>
      """.trimIndent()
      val parsedNewer = com.example.update.GitHubUpdateManager.parseReleasesAtomXml(
        atomXml = sampleAtom,
        configuredRepo = "tito9pytwo-lang/Dynamic_249",
        currentVersionName = "2.0.6",
        currentVersionCode = 20006
      )
      assertNotNull(parsedNewer)
      assertTrue(parsedNewer!!.isUpdateAvailable)
      assertEquals("v9.9.9", parsedNewer.latestVersionTag)

      val parsedSame = com.example.update.GitHubUpdateManager.parseReleasesAtomXml(
        atomXml = sampleAtom.replace("v9.9.9", "v2.0.6"),
        configuredRepo = "tito9pytwo-lang/Dynamic_249",
        currentVersionName = "2.0.6",
        currentVersionCode = 20006
      )
      assertNotNull(parsedSame)
      assertFalse(parsedSame!!.isUpdateAvailable)

      // 3. Cooldown timer blocks repeated manual checks while countdown is active
      val futureNextCheck = System.currentTimeMillis() + 25_000L
      prefs.edit()
        .putLong("next_allowed_check_at_ms", futureNextCheck)
        .putBoolean("is_rate_limited", false)
        .apply()
      val remaining = com.example.update.GitHubUpdateManager.syncCooldownState(context)
      assertTrue(remaining in 1..26)

      com.example.update.GitHubUpdateManager.checkForUpdates(context, forceRefresh = true)
      val blockedState = com.example.update.GitHubUpdateManager.state.value
      assertFalse(blockedState.isChecking)
      assertTrue(blockedState.cooldownRemainingSeconds > 0)
      assertTrue(blockedState.statusMessageAr.contains("إعادة التحقق بعد"))
    } finally {
      (tickerField.get(com.example.update.GitHubUpdateManager) as? kotlinx.coroutines.Job)?.cancel()
      prefs.edit().clear().apply()
      stateFlow.value = prevState
    }
  }

  @Test
  fun `test CapsuleBackupManager roundtrip exports and imports capsule settings, colors, prayer offsets, and favorite teams`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val settingsManager = CapsuleSettingsManager.getInstance(context)
    val backupBefore = settingsManager.settings.value

    try {
      val sampleSettings = com.example.data.CapsuleSettings(
        serviceEnabled = true,
        notchOffsetYDp = 18,
        capsuleWidthDp = 248,
        capsuleHeightDp = 52,
        accentColorIndex = 3,
        autoCollapseSeconds = 12,
        showWhenIdle = true,
        hapticFeedback = false,
        capsuleStyleIndex = 4,
        capsuleTransparent = false,
        capsuleOpacityPercent = 76,
        openAnimationIndex = 2,
        auraAnimationIndex = 3,
        visualizerStyleIndex = 2,
        appThemeIndex = 5,
        useCustomColors = true,
        customBackgroundColor = 0xFF101218.toInt(),
        customPrimaryColor = 0xFFFFAA00.toInt(),
        customCapsuleBgColor = 0xFF0A0C10.toInt(),
        weatherCityQuery = "الرياض",
        weatherCityDisplayAlias = "الرياض الغالية",
        weatherCityLat = 24.7136,
        weatherCityLon = 46.6753,
        footballLeagueCode = "esp.1",
        footballReminderMinutes = 30,
        favoriteFootballTeam = "Real Madrid",
        favoriteFootballTeams = listOf("Real Madrid", "Al Hilal"),
        prayerReminderMinutes = 20,
        prayerOffsetFajr = -3,
        prayerOffsetSunrise = 2,
        prayerOffsetDhuhr = 5,
        prayerOffsetAsr = -4,
        prayerOffsetMaghrib = 7,
        prayerOffsetIsha = -2,
        excludedPackages = setOf("com.example.noise", "com.whatsapp")
      )

      val exportedJson = com.example.data.CapsuleBackupManager.exportToJsonString(
        settings = sampleSettings,
        nowMs = 1_750_000_000_000L,
        appVersionName = "2.0.6"
      )
      val parsedResult = com.example.data.CapsuleBackupManager.parseAndValidateBackupJson(exportedJson)
      assertTrue(parsedResult.isSuccess)
      val imported = parsedResult.getOrThrow()

      assertEquals(248, imported.settings.capsuleWidthDp)
      assertEquals(18, imported.settings.notchOffsetYDp)
      assertEquals(4, imported.settings.capsuleStyleIndex)
      assertEquals(5, imported.settings.appThemeIndex)
      assertTrue(imported.settings.useCustomColors)
      assertEquals(0xFF101218.toInt(), imported.settings.customBackgroundColor)
      assertEquals(0xFFFFAA00.toInt(), imported.settings.customPrimaryColor)
      assertEquals(0xFF0A0C10.toInt(), imported.settings.customCapsuleBgColor)
      assertEquals("esp.1", imported.settings.footballLeagueCode)
      assertEquals(listOf("Real Madrid", "Al Hilal"), imported.settings.effectiveFavoriteFootballTeams)
      assertEquals(-3, imported.settings.prayerOffsetFajr)
      assertEquals(2, imported.settings.prayerOffsetSunrise)
      assertEquals(5, imported.settings.prayerOffsetDhuhr)
      assertEquals(-4, imported.settings.prayerOffsetAsr)
      assertEquals(7, imported.settings.prayerOffsetMaghrib)
      assertEquals(-2, imported.settings.prayerOffsetIsha)
      assertEquals(setOf("com.example.noise", "com.whatsapp"), imported.settings.excludedPackages)
      assertEquals(2, imported.summary.favoriteTeamsCount)
      assertEquals(6, imported.summary.prayerAdjustmentsCount)
      assertTrue(imported.summary.hasCustomColors)

      // Persist through CapsuleSettingsManager and verify state reload
      settingsManager.importAllSettings(imported.settings)
      val live = settingsManager.settings.value
      assertEquals(listOf("Real Madrid", "Al Hilal"), live.effectiveFavoriteFootballTeams)
      assertEquals(7, live.prayerOffsetMaghrib)
      assertEquals(0xFFFFAA00.toInt(), live.customPrimaryColor)

      // Invalid / wrong-format JSON fails safely
      val invalidRes = com.example.data.CapsuleBackupManager.parseAndValidateBackupJson("""{"format":"other"}""")
      assertTrue(invalidRes.isFailure)

      val shareMsg = com.example.data.CapsuleBackupManager.buildShareAppText()
      assertTrue(shareMsg.contains("Dynamic Capsule"))
      assertTrue(shareMsg.contains("https://github.com/"))
    } finally {
      settingsManager.importAllSettings(backupBefore)
    }
  }

  @Test
  fun `test WeatherRepository computeLiveSolarState moves accurately with actual time and UTC offset`() {
    // 2026-11-26 00:00:00 UTC epoch ms
    val utcCal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
      set(2026, java.util.Calendar.NOVEMBER, 26, 0, 0, 0)
      set(java.util.Calendar.MILLISECOND, 0)
    }
    val midnightUtcMs = utcCal.timeInMillis
    val riyadhOffsetSec = 3 * 3600 // UTC+3

    // Helper: epoch ms when Riyadh wall-clock is HH:mm on 2026-11-26
    fun riyadhWallMs(hour: Int, minute: Int): Long =
      midnightUtcMs + ((hour * 60L + minute) * 60_000L) - (riyadhOffsetSec * 1000L)

    val sunrise = "2026-11-26T06:00"
    val sunset = "2026-11-26T18:00"

    // 06:00 -> sunrise start (0.0)
    val atSunrise = WeatherRepository.computeLiveSolarState(sunrise, sunset, riyadhOffsetSec, riyadhWallMs(6, 0))
    assertTrue(atSunrise.isDayNow)
    assertEquals(0.0f, atSunrise.progress, 0.01f)

    // 09:00 -> quarter day (0.25)
    val atNine = WeatherRepository.computeLiveSolarState(sunrise, sunset, riyadhOffsetSec, riyadhWallMs(9, 0))
    assertTrue(atNine.isDayNow)
    assertEquals(0.25f, atNine.progress, 0.01f)

    // 12:00 -> solar noon (0.50)
    val atNoon = WeatherRepository.computeLiveSolarState(sunrise, sunset, riyadhOffsetSec, riyadhWallMs(12, 0))
    assertTrue(atNoon.isDayNow)
    assertEquals(0.50f, atNoon.progress, 0.01f)
    assertTrue(atNoon.remainingLabelAr.contains("متبقي للغروب"))

    // 18:05 (just after sunset) -> moon starts at sunset end (~0.99) and moves in reverse toward sunrise (0.0)
    val atAfterSunset = WeatherRepository.computeLiveSolarState(sunrise, sunset, riyadhOffsetSec, riyadhWallMs(18, 5))
    assertFalse(atAfterSunset.isDayNow)
    assertEquals(1f - (5f / 720f), atAfterSunset.progress, 0.02f)

    // 00:00 (midnight) -> mid-night (isDayNow = false, progress = 0.50)
    val atMidnight = WeatherRepository.computeLiveSolarState(sunrise, sunset, riyadhOffsetSec, riyadhWallMs(0, 0))
    assertFalse(atMidnight.isDayNow)
    assertEquals(0.50f, atMidnight.progress, 0.01f)
    assertTrue(atMidnight.remainingLabelAr.contains("متبقي للشروق"))

    // 05:55 (just before sunrise) -> moon reaches sunrise side (~0.01)
    val atBeforeSunrise = WeatherRepository.computeLiveSolarState(sunrise, sunset, riyadhOffsetSec, riyadhWallMs(5, 55))
    assertFalse(atBeforeSunrise.isDayNow)
    assertEquals(5f / 720f, atBeforeSunrise.progress, 0.02f)
  }

  @Test
  fun `test weatherIconAndColor prioritizes rain, snow, and storm icons over warning icon`() {
    val rainWarning = com.example.ui.capsule.weatherIconAndColor(weatherCode = 65, isDay = true, isWarning = true)
    assertEquals(Icons.Default.WaterDrop, rainWarning.first)

    val snowWarning = com.example.ui.capsule.weatherIconAndColor(weatherCode = 75, isDay = false, isWarning = true)
    assertEquals(Icons.Default.AcUnit, snowWarning.first)

    val stormWarning = com.example.ui.capsule.weatherIconAndColor(weatherCode = 95, isDay = true, isWarning = true)
    assertEquals(Icons.Default.Thunderstorm, stormWarning.first)

    val hailStorm = com.example.ui.capsule.weatherIconAndColor(weatherCode = 99, isDay = false, isWarning = true)
    assertEquals(Icons.Default.Thunderstorm, hailStorm.first)

    val clearWarning = com.example.ui.capsule.weatherIconAndColor(weatherCode = 0, isDay = true, isWarning = true)
    assertEquals(Icons.Default.Warning, clearWarning.first)
  }

  @Test
  fun `test App-to-Capsule Morph detection on playing music app to Home launcher and settings persistence`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val settingsManager = CapsuleSettingsManager.getInstance(context)
    val backupBefore = settingsManager.settings.value

    try {
      IslandStateManager.resetAppMorphTrackingForTesting()
      val enabledSettings = com.example.data.CapsuleSettings(
        serviceEnabled = true,
        enableAppMorphAnimation = true
      )
      val playingSpotify = MediaTrackInfo(
        title = "Mockingbird",
        artist = "Eminem",
        durationMs = 250_000L,
        currentPositionMs = 45_000L,
        isPlaying = true,
        packageName = "com.spotify.music"
      )
      val launchers = setOf("com.android.launcher3", "com.sec.android.app.launcher")

      // 1. User enters Spotify while music is playing
      assertFalse(
        IslandStateManager.handleForegroundWindowChanged(
          packageName = "com.spotify.music",
          launcherPackages = launchers,
          ownPackageName = context.packageName,
          trackInfo = playingSpotify,
          settings = enabledSettings,
          appDisplayName = "Spotify",
          nowMs = 10_000L
        )
      )

      // 2. Transient SystemUI gesture / recents overlay does not clear music app state
      assertFalse(
        IslandStateManager.handleForegroundWindowChanged(
          packageName = "com.android.systemui",
          launcherPackages = launchers,
          ownPackageName = context.packageName,
          trackInfo = playingSpotify,
          settings = enabledSettings,
          nowMs = 10_200L
        )
      )

      // 3. Pressing Home transitions to Launcher -> Morph triggers!
      val triggered = IslandStateManager.handleForegroundWindowChanged(
        packageName = "com.android.launcher3",
        launcherPackages = launchers,
        ownPackageName = context.packageName,
        trackInfo = playingSpotify,
        settings = enabledSettings,
        appDisplayName = "Spotify",
        nowMs = 10_400L
      )
      assertTrue(triggered)
      val morph = IslandStateManager.appMorphState.value
      assertNotNull(morph)
      assertEquals("com.spotify.music", morph!!.sourcePackage)
      assertEquals("Spotify", morph.sourceAppName)
      assertEquals("Mockingbird", morph.trackTitle)
      assertFalse(morph.isPreview)

      // 4. Rapid repeat within debounce window (1600ms) does not re-trigger
      assertFalse(
        IslandStateManager.handleForegroundWindowChanged(
          packageName = "com.spotify.music",
          launcherPackages = launchers,
          ownPackageName = context.packageName,
          trackInfo = playingSpotify,
          settings = enabledSettings,
          nowMs = 11_000L
        )
      )
      assertFalse(
        IslandStateManager.handleForegroundWindowChanged(
          packageName = "com.android.launcher3",
          launcherPackages = launchers,
          ownPackageName = context.packageName,
          trackInfo = playingSpotify,
          settings = enabledSettings,
          nowMs = 11_200L
        )
      )

      // 5. Switching from Spotify -> Chrome -> Home does NOT trigger morph
      assertFalse(
        IslandStateManager.handleForegroundWindowChanged(
          packageName = "com.spotify.music",
          launcherPackages = launchers,
          ownPackageName = context.packageName,
          trackInfo = playingSpotify,
          settings = enabledSettings,
          nowMs = 14_000L
        )
      )
      assertFalse(
        IslandStateManager.handleForegroundWindowChanged(
          packageName = "com.android.chrome",
          launcherPackages = launchers,
          ownPackageName = context.packageName,
          trackInfo = playingSpotify,
          settings = enabledSettings,
          nowMs = 14_500L
        )
      )
      assertFalse(
        IslandStateManager.handleForegroundWindowChanged(
          packageName = "com.android.launcher3",
          launcherPackages = launchers,
          ownPackageName = context.packageName,
          trackInfo = playingSpotify,
          settings = enabledSettings,
          nowMs = 14_800L
        )
      )

      // 5b. Opening YouTube Music BEFORE starting playback, then pressing Play & Home still triggers morph
      val playingYtm = MediaTrackInfo(
        title = "YTM Track",
        artist = "Artist",
        durationMs = 180_000L,
        currentPositionMs = 5_000L,
        isPlaying = true,
        packageName = "com.google.android.apps.youtube.music"
      )
      assertFalse(
        IslandStateManager.handleForegroundWindowChanged(
          packageName = "com.google.android.apps.youtube.music",
          launcherPackages = launchers,
          ownPackageName = context.packageName,
          trackInfo = null,
          settings = enabledSettings,
          appDisplayName = "YouTube Music",
          nowMs = 17_000L
        )
      )
      val triggeredAfterPlay = IslandStateManager.handleForegroundWindowChanged(
        packageName = "com.miui.home",
        launcherPackages = launchers + "com.miui.home",
        ownPackageName = context.packageName,
        trackInfo = playingYtm,
        settings = enabledSettings,
        appDisplayName = "YouTube Music",
        nowMs = 18_000L
      )
      assertTrue(triggeredAfterPlay)
      assertEquals("com.google.android.apps.youtube.music", IslandStateManager.appMorphState.value?.sourcePackage)

      // 5c. Multi-cycle regression: clearing first morph, re-entering Spotify, changing song, and pressing Home triggers morph #2
      val firstSeq = IslandStateManager.appMorphState.value!!.seq
      IslandStateManager.clearAppMorphAnimation(firstSeq)
      assertNull(IslandStateManager.appMorphState.value)

      val secondSpotifyTrack = playingSpotify.copy(
        title = "Lose Yourself",
        currentPositionMs = 12_000L
      )
      assertFalse(
        IslandStateManager.handleForegroundWindowChanged(
          packageName = "com.spotify.music",
          launcherPackages = launchers,
          ownPackageName = context.packageName,
          trackInfo = playingSpotify.copy(isPlaying = false),
          settings = enabledSettings,
          appDisplayName = "Spotify",
          nowMs = 20_500L
        )
      )
      val triggeredSecondCycle = IslandStateManager.handleForegroundWindowChanged(
        packageName = "com.android.launcher3",
        launcherPackages = launchers,
        ownPackageName = context.packageName,
        trackInfo = secondSpotifyTrack,
        settings = enabledSettings,
        appDisplayName = "Spotify",
        nowMs = 22_200L
      )
      assertTrue(triggeredSecondCycle)
      val secondMorph = IslandStateManager.appMorphState.value
      assertNotNull(secondMorph)
      assertEquals(firstSeq + 1L, secondMorph!!.seq)
      assertEquals("com.spotify.music", secondMorph.sourcePackage)
      assertEquals("Lose Yourself", secondMorph.trackTitle)

      // 6. Toggle & Backup roundtrip for enableAppMorphAnimation
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_APP_MORPH_ANIMATION, false)
      assertFalse(settingsManager.settings.value.enableAppMorphAnimation)
      val exported = com.example.data.CapsuleBackupManager.exportToJsonString(
        settings = settingsManager.settings.value,
        nowMs = 1_750_000_000_000L,
        appVersionName = "2.0.6"
      )
      val imported = com.example.data.CapsuleBackupManager.parseAndValidateBackupJson(exported).getOrThrow()
      assertFalse(imported.settings.enableAppMorphAnimation)
    } finally {
      IslandStateManager.resetAppMorphTrackingForTesting()
      settingsManager.importAllSettings(backupBefore)
    }
  }

  @Test
  fun `test morph styles, multi-app morph, goal celebration burst, and backup roundtrip`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val settingsManager = CapsuleSettingsManager.getInstance(context)
    val backupBefore = settingsManager.settings.value

    try {
      // 1. Settings persistence & clamping for morphStyleIndex + new toggles
      settingsManager.updateMorphStyleIndex(2)
      assertEquals(2, settingsManager.settings.value.morphStyleIndex)
      settingsManager.updateMorphStyleIndex(99)
      assertEquals(3, settingsManager.settings.value.morphStyleIndex)
      settingsManager.updateMorphStyleIndex(-4)
      assertEquals(0, settingsManager.settings.value.morphStyleIndex)
      settingsManager.updateMorphStyleIndex(1)

      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_MULTI_APP_MORPH, true)
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_GOAL_CELEBRATION_BURST, true)
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_DYNAMIC_EDGE_GLOW, false)
      assertTrue(settingsManager.settings.value.enableMultiAppMorph)
      assertTrue(settingsManager.settings.value.enableGoalCelebrationBurst)
      assertFalse(settingsManager.settings.value.enableDynamicEdgeGlow)

      val exported = com.example.data.CapsuleBackupManager.exportToJsonString(
        settings = settingsManager.settings.value,
        nowMs = 1_760_000_000_000L,
        appVersionName = "2.0.6"
      )
      val imported = com.example.data.CapsuleBackupManager.parseAndValidateBackupJson(exported).getOrThrow()
      assertEquals(1, imported.settings.morphStyleIndex)
      assertTrue(imported.settings.enableMultiAppMorph)
      assertTrue(imported.settings.enableGoalCelebrationBurst)
      assertFalse(imported.settings.enableDynamicEdgeGlow)

      // 2. Multi-App Morph: Navigation (Google Maps), Timer, Recorder, Delivery
      IslandStateManager.resetAppMorphTrackingForTesting()
      val enabledSettings = com.example.data.CapsuleSettings(
        serviceEnabled = true,
        enableAppMorphAnimation = true,
        enableMultiAppMorph = true
      )
      val launchers = setOf("com.android.launcher3")
      val nav = com.example.island.NavigationState(
        isActive = true,
        packageName = "com.google.android.apps.maps",
        appName = "خرائط Google",
        instruction = "اتجه شمالاً",
        etaText = "10 د"
      )
      assertFalse(
        IslandStateManager.handleForegroundWindowChanged(
          packageName = "com.google.android.apps.maps",
          launcherPackages = launchers,
          ownPackageName = context.packageName,
          trackInfo = null,
          settings = enabledSettings,
          nowMs = 5_000L,
          navState = nav
        )
      )
      assertTrue(
        IslandStateManager.handleForegroundWindowChanged(
          packageName = "com.android.launcher3",
          launcherPackages = launchers,
          ownPackageName = context.packageName,
          trackInfo = null,
          settings = enabledSettings,
          nowMs = 5_300L,
          navState = nav
        )
      )
      val navMorph = IslandStateManager.appMorphState.value
      assertNotNull(navMorph)
      assertEquals(com.example.island.MorphActivityKind.NAVIGATION, navMorph!!.kind)
      assertEquals("10 د", navMorph.badgeText)
      assertEquals(IslandActiveCard.NAVIGATION, IslandStateManager.activeCard.value)
      IslandStateManager.clearAppMorphAnimation(navMorph.seq)

      // Timer app -> Home
      val timer = com.example.island.TimerState(
        isActive = true,
        isRunning = true,
        remainingSeconds = 90,
        totalSeconds = 120,
        title = "مؤقت",
        sourcePackage = "com.google.android.deskclock"
      )
      assertFalse(
        IslandStateManager.handleForegroundWindowChanged(
          packageName = "com.google.android.deskclock",
          launcherPackages = launchers,
          ownPackageName = context.packageName,
          trackInfo = null,
          settings = enabledSettings,
          nowMs = 8_000L,
          timer = timer
        )
      )
      assertTrue(
        IslandStateManager.handleForegroundWindowChanged(
          packageName = "com.android.launcher3",
          launcherPackages = launchers,
          ownPackageName = context.packageName,
          trackInfo = null,
          settings = enabledSettings,
          nowMs = 8_400L,
          timer = timer
        )
      )
      val timerMorph = IslandStateManager.appMorphState.value
      assertEquals(com.example.island.MorphActivityKind.TIMER, timerMorph?.kind)
      assertEquals(IslandActiveCard.TIMER, IslandStateManager.activeCard.value)
      IslandStateManager.clearAppMorphAnimation(timerMorph!!.seq)

      // Recorder app -> Home
      val recorder = com.example.island.PrivacyState(
        isVoiceRecorderActive = true,
        isRecorderRunning = true,
        recorderPackage = "com.google.android.apps.recorder",
        recorderTitle = "ملاحظة"
      )
      assertFalse(
        IslandStateManager.handleForegroundWindowChanged(
          packageName = "com.google.android.apps.recorder",
          launcherPackages = launchers,
          ownPackageName = context.packageName,
          trackInfo = null,
          settings = enabledSettings,
          nowMs = 11_000L,
          privacy = recorder
        )
      )
      assertTrue(
        IslandStateManager.handleForegroundWindowChanged(
          packageName = "com.android.launcher3",
          launcherPackages = launchers,
          ownPackageName = context.packageName,
          trackInfo = null,
          settings = enabledSettings,
          nowMs = 11_400L,
          privacy = recorder
        )
      )
      val recMorph = IslandStateManager.appMorphState.value
      assertEquals(com.example.island.MorphActivityKind.RECORDER, recMorph?.kind)
      assertEquals(IslandActiveCard.PRIVACY, IslandStateManager.activeCard.value)
      IslandStateManager.clearAppMorphAnimation(recMorph!!.seq)

      // Disabled enableMultiAppMorph blocks non-music morphs
      assertFalse(
        IslandStateManager.handleForegroundWindowChanged(
          packageName = "com.google.android.apps.maps",
          launcherPackages = launchers,
          ownPackageName = context.packageName,
          trackInfo = null,
          settings = enabledSettings.copy(enableMultiAppMorph = false),
          nowMs = 14_000L,
          navState = nav
        )
      )
      assertFalse(
        IslandStateManager.handleForegroundWindowChanged(
          packageName = "com.android.launcher3",
          launcherPackages = launchers,
          ownPackageName = context.packageName,
          trackInfo = null,
          settings = enabledSettings.copy(enableMultiAppMorph = false),
          nowMs = 14_400L,
          navState = nav
        )
      )

      // 3. Goal Celebration Burst trigger increments goalBurstSeq
      val seqBeforeGoal = IslandStateManager.goalBurstSeq.value
      IslandStateManager.triggerGoalCelebrationPreview(context)
      assertEquals(seqBeforeGoal + 1L, IslandStateManager.goalBurstSeq.value)
      assertEquals(com.example.island.FootballEventType.GOAL, IslandStateManager.footballState.value.activeEvent?.type)
    } finally {
      IslandStateManager.resetAppMorphTrackingForTesting()
      IslandStateManager.clearAllTransientStates()
      settingsManager.importAllSettings(backupBefore)
    }
  }

  @Test
  fun `test dynamic volume and weather edge glow color resolution`() {
    val themeAccent = Color(0xFF00E5FF)

    // Volume reactive tiers when enabled
    assertEquals(
      Color(0xFFFF453A),
      com.example.ui.capsule.resolveActivityGlowColor(
        card = IslandActiveCard.VOLUME,
        accentColor = themeAccent,
        weatherIsWarning = false,
        privacyIsAudio = false,
        volumeIsMuted = true,
        batteryLevel = 80,
        batteryCharging = false,
        volumePercent = 0,
        enableDynamicEdgeGlow = true
      )
    )
    assertEquals(
      Color(0xFF10B981),
      com.example.ui.capsule.resolveActivityGlowColor(
        card = IslandActiveCard.VOLUME,
        accentColor = themeAccent,
        weatherIsWarning = false,
        privacyIsAudio = false,
        volumeIsMuted = false,
        batteryLevel = 80,
        batteryCharging = false,
        volumePercent = 30,
        enableDynamicEdgeGlow = true
      )
    )
    assertEquals(
      themeAccent,
      com.example.ui.capsule.resolveActivityGlowColor(
        card = IslandActiveCard.VOLUME,
        accentColor = themeAccent,
        weatherIsWarning = false,
        privacyIsAudio = false,
        volumeIsMuted = false,
        batteryLevel = 80,
        batteryCharging = false,
        volumePercent = 60,
        enableDynamicEdgeGlow = true
      )
    )
    assertEquals(
      Color(0xFFFF6B35),
      com.example.ui.capsule.resolveActivityGlowColor(
        card = IslandActiveCard.VOLUME,
        accentColor = themeAccent,
        weatherIsWarning = false,
        privacyIsAudio = false,
        volumeIsMuted = false,
        batteryLevel = 80,
        batteryCharging = false,
        volumePercent = 92,
        enableDynamicEdgeGlow = true
      )
    )

    // Weather reactive glow tiers: Rain, Storm, Snow, Warning
    assertEquals(
      Color(0xFF38BDF8),
      com.example.ui.capsule.resolveActivityGlowColor(
        card = IslandActiveCard.WEATHER,
        accentColor = themeAccent,
        weatherIsWarning = false,
        privacyIsAudio = false,
        volumeIsMuted = false,
        batteryLevel = 80,
        batteryCharging = false,
        weatherCode = 65,
        enableDynamicEdgeGlow = true
      )
    )
    assertEquals(
      Color(0xFFA78BFA),
      com.example.ui.capsule.resolveActivityGlowColor(
        card = IslandActiveCard.WEATHER,
        accentColor = themeAccent,
        weatherIsWarning = true,
        privacyIsAudio = false,
        volumeIsMuted = false,
        batteryLevel = 80,
        batteryCharging = false,
        weatherCode = 95,
        enableDynamicEdgeGlow = true
      )
    )
    assertEquals(
      Color(0xFFBAE6FD),
      com.example.ui.capsule.resolveActivityGlowColor(
        card = IslandActiveCard.WEATHER,
        accentColor = themeAccent,
        weatherIsWarning = false,
        privacyIsAudio = false,
        volumeIsMuted = false,
        batteryLevel = 80,
        batteryCharging = false,
        weatherCode = 73,
        enableDynamicEdgeGlow = true
      )
    )
    // Disabled dynamic edge glow falls back cleanly to theme accent
    assertEquals(
      themeAccent,
      com.example.ui.capsule.resolveActivityGlowColor(
        card = IslandActiveCard.VOLUME,
        accentColor = themeAccent,
        weatherIsWarning = false,
        privacyIsAudio = false,
        volumeIsMuted = false,
        batteryLevel = 80,
        batteryCharging = false,
        volumePercent = 95,
        enableDynamicEdgeGlow = false
      )
    )
  }

  @Test
  fun `test liquid split preview activates dual cards even from paused or suppressed state and replays animation`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val settingsManager = CapsuleSettingsManager.getInstance(context)
    val backupBefore = settingsManager.settings.value

    try {
      IslandStateManager.clearAllTransientStates()
      // Disable dual capsule + timer, pause music, and suppress both cards
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_DUAL_CAPSULE, false)
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_TIMER, false)
      MediaSessionHolder.startDemoTrack()
      MediaSessionHolder.pause()
      IslandStateManager.suppressCard(IslandActiveCard.MUSIC)
      IslandStateManager.suppressCard(IslandActiveCard.TIMER)

      val seqBefore = IslandStateManager.liquidSplitReplaySeq.value
      IslandStateManager.triggerLiquidSplitPreview(context)

      val updatedSettings = settingsManager.settings.value
      val track = MediaSessionHolder.currentTrack.value
      assertTrue(updatedSettings.enableDualCapsule)
      assertTrue(updatedSettings.enableTimer)
      assertNotNull(track)
      assertTrue(track!!.isPlaying)
      assertEquals(seqBefore + 1L, IslandStateManager.liquidSplitReplaySeq.value)
      val primary = IslandStateManager.resolvePrimaryMiniCard(track, updatedSettings)
      val secondary = IslandStateManager.getSecondaryActiveCard(track, updatedSettings, primary)
      assertEquals(IslandActiveCard.MUSIC, primary)
      assertEquals(IslandActiveCard.TIMER, secondary)

      // Tapping split preview again replays animation cleanly
      IslandStateManager.triggerLiquidSplitPreview(context)
      assertEquals(seqBefore + 2L, IslandStateManager.liquidSplitReplaySeq.value)
    } finally {
      MediaSessionHolder.stopDemoTrack()
      IslandStateManager.clearAllTransientStates()
      settingsManager.importAllSettings(backupBefore)
    }
  }

  @Test
  fun `test football favorite team focus filters matches and silences non-favorite goal floods`() {
    val matchOtherA = com.example.island.FootballMatchItem(
      id = "other_1",
      leagueNameAr = "الإنجليزي",
      homeTeam = "Arsenal",
      awayTeam = "Chelsea",
      homeScore = 1,
      awayScore = 0,
      isLive = true,
      matchPhase = com.example.island.FootballMatchPhase.LIVE_PLAY
    )
    val matchFav = com.example.island.FootballMatchItem(
      id = "fav_rm",
      leagueNameAr = "الإسباني",
      homeTeam = "Barcelona",
      awayTeam = "Real Madrid",
      homeScore = 1,
      awayScore = 1,
      isLive = true,
      matchPhase = com.example.island.FootballMatchPhase.LIVE_PLAY
    )
    val favTeams = listOf("ريال مدريد")

    // Filter mode isolates favorite team matches when focusFavoriteOnly = true
    val focusedList = com.example.island.FootballRepository.filterMatchesForFocus(
      matches = listOf(matchOtherA, matchFav),
      favoriteTeams = favTeams,
      focusFavoriteOnly = true
    )
    assertEquals(1, focusedList.size)
    assertEquals("fav_rm", focusedList.first().id)

    // When focusFavoriteOnly = false, both remain visible
    val unfilteredList = com.example.island.FootballRepository.filterMatchesForFocus(
      matches = listOf(matchOtherA, matchFav),
      favoriteTeams = favTeams,
      focusFavoriteOnly = false
    )
    assertEquals(2, unfilteredList.size)

    // Non-favorite goal is ignored in favorite-focus mode so user isn't flooded in "all" leagues mode
    val otherGoalEvent = com.example.island.FootballRepository.detectMatchEvent(
      previous = listOf(matchOtherA, matchFav),
      fresh = listOf(matchOtherA.copy(homeScore = 2), matchFav),
      favoriteTeams = favTeams,
      focusFavoriteOnly = true
    )
    assertNull(otherGoalEvent)

    // When both non-favorite and favorite score in the same poll, favorite goal wins immediately
    val favWinsEvent = com.example.island.FootballRepository.detectMatchEvent(
      previous = listOf(matchOtherA, matchFav),
      fresh = listOf(matchOtherA.copy(homeScore = 2), matchFav.copy(awayScore = 2)),
      favoriteTeams = favTeams,
      focusFavoriteOnly = false
    )
    assertNotNull(favWinsEvent)
    assertEquals("fav_rm", favWinsEvent!!.matchId)
    assertEquals(com.example.island.FootballScoringSide.AWAY, favWinsEvent.scoringSide)

    // Scoreboard parser sorts with favorite teams BEFORE slicing so match #15 still surfaces at index 0
    val eventsJson = (1..15).joinToString(",") { idx ->
      val isFav = idx == 15
      val homeName = if (isFav) "Real Madrid" else "Club $idx A"
      val awayName = if (isFav) "Sevilla" else "Club $idx B"
      """
        {
          "id": "e_$idx",
          "date": "2026-12-02T18:00Z",
          "status": { "displayClock": "55'", "type": { "state": "in", "completed": false, "shortDetail": "55'" } },
          "competitions": [
            {
              "competitors": [
                { "homeAway": "home", "score": "1", "team": { "shortDisplayName": "$homeName", "logo": "" } },
                { "homeAway": "away", "score": "0", "team": { "shortDisplayName": "$awayName", "logo": "" } }
              ]
            }
          ]
        }
      """.trimIndent()
    }
    val jsonPayload = """{ "events": [ $eventsJson ] }"""
    val parsedMatches = com.example.island.FootballRepository.parseEspnScoreboardJson(
      jsonStr = jsonPayload,
      leagueCode = "all",
      leagueNameAr = "كل البطولات",
      favoriteTeams = favTeams
    ).matches
    assertTrue(parsedMatches.isNotEmpty())
    assertEquals("e_15", parsedMatches.first().id)
  }

  @Test
  fun `test RTL goal spark alignment and match event scoping prevent wrong-team highlight`() {
    val event = com.example.island.FootballMatchEvent(
      matchId = "match_123",
      type = com.example.island.FootballEventType.GOAL,
      titleAr = "هدف!",
      scoringSide = com.example.island.FootballScoringSide.HOME
    )

    // Scoped check rejects mismatching match IDs and accepts matching ID
    assertNull(com.example.ui.capsule.scopeEventToMatch(event, "other_match"))
    assertNotNull(com.example.ui.capsule.scopeEventToMatch(event, "match_123"))

    // In RTL: HOME is rendered on the right (> 0.5f), AWAY on the left (< 0.5f)
    val rtlHomeExpandedX = com.example.ui.capsule.resolveExpandedGoalFxCenterXFraction(
      scoringSide = com.example.island.FootballScoringSide.HOME,
      isRtl = true
    )
    val rtlAwayExpandedX = com.example.ui.capsule.resolveExpandedGoalFxCenterXFraction(
      scoringSide = com.example.island.FootballScoringSide.AWAY,
      isRtl = true
    )
    assertTrue(rtlHomeExpandedX > 0.5f)
    assertTrue(rtlAwayExpandedX < 0.5f)

    // Mini capsule coordinates follow the same RTL mirroring
    val rtlHomeMiniX = com.example.ui.capsule.resolveMiniGoalFxCenterXFraction(
      scoringSide = com.example.island.FootballScoringSide.HOME,
      isRtl = true
    )
    val rtlAwayMiniX = com.example.ui.capsule.resolveMiniGoalFxCenterXFraction(
      scoringSide = com.example.island.FootballScoringSide.AWAY,
      isRtl = true
    )
    assertTrue(rtlHomeMiniX > rtlAwayMiniX)
    assertTrue(
      com.example.ui.capsule.resolveMiniGoalFxCenterXFraction(
        scoringSide = com.example.island.FootballScoringSide.HOME,
        isRtl = false
      ) < com.example.ui.capsule.resolveMiniGoalFxCenterXFraction(
        scoringSide = com.example.island.FootballScoringSide.AWAY,
        isRtl = false
      )
    )

    // In LTR: mirrored back (HOME < 0.5f, AWAY > 0.5f)
    assertTrue(
      com.example.ui.capsule.resolveExpandedGoalFxCenterXFraction(
        scoringSide = com.example.island.FootballScoringSide.HOME,
        isRtl = false
      ) < 0.5f
    )
    assertTrue(
      com.example.ui.capsule.resolveExpandedGoalFxCenterXFraction(
        scoringSide = com.example.island.FootballScoringSide.AWAY,
        isRtl = false
      ) > 0.5f
    )
  }

  @Test
  fun `test backup roundtrip and helpers for five new animations and football focus`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val settingsManager = CapsuleSettingsManager.getInstance(context)
    val backupBefore = settingsManager.settings.value

    try {
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_FOCUS_FAVORITE_FOOTBALL, false)
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_MAGNETIC_DUAL_PHYSICS, false)
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_TILT_GYRO_SHIMMER, false)
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_TURBO_CHARGE_SURGE, false)
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_VINYL_MUSIC_SPIN, false)
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_PRAYER_RIPPLE_AURA, false)

      val exportedJson = com.example.data.CapsuleBackupManager.exportToJsonString(
        settings = settingsManager.settings.value
      )

      // Flip all back to true before restoring from JSON
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_FOCUS_FAVORITE_FOOTBALL, true)
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_MAGNETIC_DUAL_PHYSICS, true)
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_TILT_GYRO_SHIMMER, true)
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_TURBO_CHARGE_SURGE, true)
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_VINYL_MUSIC_SPIN, true)
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_PRAYER_RIPPLE_AURA, true)

      val imported = com.example.data.CapsuleBackupManager
        .parseAndValidateBackupJson(exportedJson, settingsManager.settings.value)
        .getOrThrow()
      assertFalse(imported.settings.focusFavoriteFootball)
      assertFalse(imported.settings.enableMagneticDualPhysics)
      assertFalse(imported.settings.enableTiltGyroShimmer)
      assertFalse(imported.settings.enableTurboChargeSurge)
      assertFalse(imported.settings.enableVinylMusicSpin)
      assertFalse(imported.settings.enablePrayerRippleAura)

      settingsManager.importAllSettings(imported.settings)
      assertFalse(settingsManager.settings.value.focusFavoriteFootball)
      assertFalse(settingsManager.settings.value.enableVinylMusicSpin)

      // Pure physics & reactive effect helpers
      assertEquals(0.5f, com.example.ui.capsule.computeMagneticTetherFraction(50f, 100f), 0.01f)
      assertFalse(com.example.ui.capsule.shouldSnapMagneticDualSwitch(35f, 100f))
      assertTrue(com.example.ui.capsule.shouldSnapMagneticDualSwitch(-105f, 100f))
      assertEquals(
        "Track A|Artist B",
        com.example.ui.capsule.resolveMusicTrackChangeKey(
          MediaTrackInfo(title = "Track A", artist = "Artist B", isPlaying = true)
        )
      )
      val tilt = com.example.ui.capsule.computeTiltNormalizedOffset(rollRad = 1.0f, pitchRad = -1.0f, maxTiltRad = 0.5f)
      assertEquals(1f, tilt.x, 0.001f)
      assertEquals(-1f, tilt.y, 0.001f)
    } finally {
      settingsManager.importAllSettings(backupBefore)
    }
  }

  @Test
  fun `test media session real like detection across custom actions, rating api, and unsupported players`() {
    // Spotify style custom action (unliked -> liked)
    val spotifyUnliked = com.example.media.MediaSessionHolder.resolveFavoriteStatusFromSignals(
      customActions = listOf("com.spotify.music.ACTION_HEART" to "Add to Liked Songs"),
      ratingType = android.media.Rating.RATING_NONE,
      userRating = null
    )
    assertTrue(spotifyUnliked.isSupported)
    assertFalse(spotifyUnliked.isLiked)

    val spotifyLiked = com.example.media.MediaSessionHolder.resolveFavoriteStatusFromSignals(
      customActions = listOf("REMOVE_FROM_COLLECTION" to "Remove from Liked Songs"),
      ratingType = android.media.Rating.RATING_NONE,
      userRating = null
    )
    assertTrue(spotifyLiked.isSupported)
    assertTrue(spotifyLiked.isLiked)

    // YouTube Music style custom actions (exclude Thumbs down, detect Thumbs up & selected)
    val ytmUnliked = com.example.media.MediaSessionHolder.resolveFavoriteStatusFromSignals(
      customActions = listOf(
        "ACTION_THUMBS_DOWN" to "Thumbs down",
        "ACTION_THUMBS_UP" to "Thumbs up"
      ),
      ratingType = android.media.Rating.RATING_NONE,
      userRating = null
    )
    assertTrue(ytmUnliked.isSupported)
    assertFalse(ytmUnliked.isLiked)

    val ytmLiked = com.example.media.MediaSessionHolder.resolveFavoriteStatusFromSignals(
      customActions = listOf("ACTION_THUMBS_UP_SELECTED" to "Remove thumbs up"),
      ratingType = android.media.Rating.RATING_NONE,
      userRating = null
    )
    assertTrue(ytmLiked.isSupported)
    assertTrue(ytmLiked.isLiked)

    // Rating API fallback (heart / thumb)
    val heartRated = com.example.media.MediaSessionHolder.resolveFavoriteStatusFromSignals(
      customActions = emptyList(),
      ratingType = android.media.Rating.RATING_HEART,
      userRating = android.media.Rating.newHeartRating(true)
    )
    assertTrue(heartRated.isSupported)
    assertTrue(heartRated.isLiked)

    val heartUnrated = com.example.media.MediaSessionHolder.resolveFavoriteStatusFromSignals(
      customActions = emptyList(),
      ratingType = android.media.Rating.RATING_HEART,
      userRating = android.media.Rating.newHeartRating(false)
    )
    assertTrue(heartUnrated.isSupported)
    assertFalse(heartUnrated.isLiked)

    // Non-like custom actions (Shuffle / Repeat / Dislike) must NOT pretend like is supported
    val unsupported = com.example.media.MediaSessionHolder.resolveFavoriteStatusFromSignals(
      customActions = listOf("ACTION_SHUFFLE" to "Shuffle", "ACTION_REPEAT" to "Repeat"),
      ratingType = android.media.Rating.RATING_NONE,
      userRating = null
    )
    assertFalse(unsupported.isSupported)
    assertFalse(unsupported.isLiked)

    // Demo / no active controller returns unsupported without saving a fake local favorite
    com.example.media.MediaSessionHolder.startDemoTrack()
    val demoToggle = com.example.media.MediaSessionHolder.toggleFavoriteOnActiveSession()
    assertFalse(demoToggle.supported)
    com.example.media.MediaSessionHolder.stopDemoTrack()
  }

  @Test
  fun `test football preview remains active without matches or music and debounces repeated taps`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val settingsManager = CapsuleSettingsManager.getInstance(context)
    val backupBefore = settingsManager.settings.value

    try {
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_FOOTBALL_SCORES, true)
      val settings = settingsManager.settings.value

      // Repeated taps when there are no active matches and no active music
      val seqBefore = IslandStateManager.activityEventSeq.value
      repeat(8) {
        IslandStateManager.showFootballCard(context)
      }
      val seqAfter = IslandStateManager.activityEventSeq.value

      // Should hold FOOTBALL preview active cleanly without spamming activity events on every tap
      assertTrue(IslandStateManager.hasActiveFootballPreviewHold())
      assertEquals(IslandActiveCard.FOOTBALL, IslandStateManager.activeCard.value)
      assertTrue(IslandStateManager.hasRenderableActivity(trackInfo = null, settings = settings))
      assertEquals(
        IslandActiveCard.FOOTBALL,
        IslandStateManager.resolvePrimaryMiniCard(trackInfo = null, settings = settings)
      )
      assertTrue((seqAfter - seqBefore) <= 2L)

      // Dismissing clears the preview hold cleanly
      IslandStateManager.suppressCard(IslandActiveCard.FOOTBALL, trackInfo = null)
      assertFalse(IslandStateManager.hasActiveFootballPreviewHold())
    } finally {
      IslandStateManager.clearAllTransientStates()
      settingsManager.importAllSettings(backupBefore)
    }
  }

  @Test
  fun `test uploaded Abyssal Cyan-Violet theme and default capsule configuration`() {
    val defaultSettings = com.example.data.CapsuleSettings()
    assertEquals(9, defaultSettings.appThemeIndex)
    assertEquals(7, defaultSettings.accentColorIndex)
    assertEquals(9, defaultSettings.notchOffsetYDp)
    assertEquals(240, defaultSettings.capsuleWidthDp)
    assertEquals(46, defaultSettings.capsuleHeightDp)
    assertFalse(defaultSettings.capsuleTransparent)
    assertEquals(100, defaultSettings.capsuleOpacityPercent)
    assertEquals(1, defaultSettings.openAnimationIndex)
    assertEquals(3, defaultSettings.morphStyleIndex)
    assertTrue(defaultSettings.enablePrayerRippleAura)
    assertEquals(Color(-16739951), defaultSettings.effectiveAccentColor) // 0xFF009191

    val abyssalPalette = com.example.ui.theme.paletteForThemeIndex(9)
    assertEquals(com.example.ui.theme.AppThemeOption.ABYSSAL_CYBER_SLATE, abyssalPalette.option)
    assertEquals(Color(-16117494), abyssalPalette.background)      // 0xFF0A110A
    assertEquals(Color(-15194308), abyssalPalette.surface)         // 0xFF18273C
    assertEquals(Color(-16579835), abyssalPalette.surfaceElevated) // 0xFF030305
    assertEquals(Color(-16739951), abyssalPalette.primary)         // 0xFF009191
    assertEquals(Color(-10076015), abyssalPalette.secondary)       // 0xFF664091
    assertEquals(Color(-10124289), abyssalPalette.textPrimary)     // 0xFF6583FF
    assertEquals(Color(-6446919), abyssalPalette.textSecondary)    // 0xFF9DA0B9
    assertEquals(Color(-16447738), abyssalPalette.capsuleBackground) // 0xFF050706
    assertFalse(abyssalPalette.isLight)
    assertFalse(abyssalPalette.isGlass)
  }

  @Test
  fun `test media repeat mode toggle, custom action parsing, and near-end auto-repeat trigger`() {
    MediaSessionHolder.resetForTesting()
    try {
      // 1. Custom action descriptor filtering (matches repeat/loop, ignores replay_10/shuffle/like)
      assertTrue(MediaSessionHolder.isRepeatCustomActionDescriptor("ACTION_REPEAT", "Repeat"))
      assertTrue(MediaSessionHolder.isRepeatCustomActionDescriptor("com.spotify.REPEAT_ONE", "Repeat One"))
      assertTrue(MediaSessionHolder.isRepeatCustomActionDescriptor("loop_mode", "تكرار"))
      assertFalse(MediaSessionHolder.isRepeatCustomActionDescriptor("replay_10", "Replay 10 seconds"))
      assertFalse(MediaSessionHolder.isRepeatCustomActionDescriptor("ACTION_SHUFFLE", "Shuffle"))
      assertFalse(MediaSessionHolder.isRepeatCustomActionDescriptor("ACTION_LIKE", "Like"))

      assertEquals(
        MediaSessionHolder.REPEAT_MODE_ONE,
        MediaSessionHolder.inferRepeatModeFromCustomActionDescriptor("repeat_single", "Repeat One")
      )
      assertEquals(
        MediaSessionHolder.REPEAT_MODE_ALL,
        MediaSessionHolder.inferRepeatModeFromCustomActionDescriptor("repeat_all", "Repeat All")
      )
      assertEquals(
        MediaSessionHolder.REPEAT_MODE_OFF,
        MediaSessionHolder.inferRepeatModeFromCustomActionDescriptor("repeat_off", "Repeat Off")
      )

      // 2. Demo track repeat toggle cycles Off -> Repeat One -> Off cleanly and survives skips
      MediaSessionHolder.startDemoTrack()
      assertEquals(MediaSessionHolder.REPEAT_MODE_OFF, MediaSessionHolder.repeatMode.value)

      val enabled = MediaSessionHolder.cycleRepeatMode()
      assertEquals(MediaSessionHolder.REPEAT_MODE_ONE, enabled.mode)
      assertEquals(MediaSessionHolder.REPEAT_MODE_ONE, MediaSessionHolder.repeatMode.value)
      assertTrue(enabled.messageAr.contains("تكرار"))

      // Skip next in demo mode updates track without disabling repeatMode
      MediaSessionHolder.skipToNext()
      assertEquals("Neon Skyline", MediaSessionHolder.currentTrack.value?.title)
      assertEquals(MediaSessionHolder.REPEAT_MODE_ONE, MediaSessionHolder.repeatMode.value)

      // 3. Auto-repeat threshold evaluation near end of track
      val now = android.os.SystemClock.elapsedRealtime()
      val track = MediaTrackInfo(
        title = "Neon Skyline",
        artist = "Realme Sound Lab",
        durationMs = 120_000L,
        currentPositionMs = 60_000L,
        isPlaying = true,
        packageName = "com.spotify.music",
        lastUpdateTime = now
      )
      assertFalse(MediaSessionHolder.shouldAutoRepeatAtPosition(MediaSessionHolder.REPEAT_MODE_ONE, track, 60_000L, now))
      assertTrue(MediaSessionHolder.shouldAutoRepeatAtPosition(MediaSessionHolder.REPEAT_MODE_ONE, track, 119_200L, now))
      assertFalse(MediaSessionHolder.shouldAutoRepeatAtPosition(MediaSessionHolder.REPEAT_MODE_OFF, track, 119_200L, now))

      // Toggle off
      val disabled = MediaSessionHolder.cycleRepeatMode()
      assertEquals(MediaSessionHolder.REPEAT_MODE_OFF, disabled.mode)
      assertEquals(MediaSessionHolder.REPEAT_MODE_OFF, MediaSessionHolder.repeatMode.value)
    } finally {
      MediaSessionHolder.resetForTesting()
    }
  }

  @Test
  fun `test outgoing VoIP call phase prevents premature timer and answer button`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    IslandStateManager.initialize(context)
    try {
      // 1. Outgoing WhatsApp/Messenger call in Arabic or English with CALL_TYPE_ONGOING + Cancel button only
      val callTypeOngoing = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
        android.app.Notification.CallStyle.CALL_TYPE_ONGOING
      } else 2
      val callTypeIncoming = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
        android.app.Notification.CallStyle.CALL_TYPE_INCOMING
      } else 1

      assertEquals(
        com.example.island.CallPhase.OUTGOING_RINGING,
        com.example.media.MusicNotificationListenerService.classifyCallPhase(
          callTypeExtra = callTypeOngoing,
          hasAnswerIntent = false,
          hasDeclineIntent = true,
          isTelephonyRinging = false,
          usesChronometer = false,
          isOngoingEvent = true,
          title = "أحمد",
          text = "جارٍ الاتصال..."
        )
      )

      // Even if a VoIP app sets chronometer=true while still ringing ("يرنّ..." / "Ringing..."), remain OUTGOING_RINGING
      assertEquals(
        com.example.island.CallPhase.OUTGOING_RINGING,
        com.example.media.MusicNotificationListenerService.classifyCallPhase(
          callTypeExtra = callTypeOngoing,
          hasAnswerIntent = false,
          hasDeclineIntent = true,
          isTelephonyRinging = false,
          usesChronometer = true,
          isOngoingEvent = true,
          title = "Sarah",
          text = "يرنّ..."
        )
      )

      // When recipient answers, text switches to ongoing call / clock duration with chronometer
      assertEquals(
        com.example.island.CallPhase.ONGOING,
        com.example.media.MusicNotificationListenerService.classifyCallPhase(
          callTypeExtra = callTypeOngoing,
          hasAnswerIntent = false,
          hasDeclineIntent = true,
          isTelephonyRinging = false,
          usesChronometer = true,
          isOngoingEvent = true,
          title = "أحمد",
          text = "مكالمة صوتية جارية",
          previousPhase = com.example.island.CallPhase.OUTGOING_RINGING
        )
      )

      // Incoming VoIP call classification & answered transition
      assertEquals(
        com.example.island.CallPhase.INCOMING_RINGING,
        com.example.media.MusicNotificationListenerService.classifyCallPhase(
          callTypeExtra = callTypeIncoming,
          hasAnswerIntent = true,
          hasDeclineIntent = true,
          isTelephonyRinging = false,
          usesChronometer = false,
          isOngoingEvent = true,
          title = "Omar",
          text = "يتصل بك"
        )
      )
      assertEquals(
        com.example.island.CallPhase.ONGOING,
        com.example.media.MusicNotificationListenerService.classifyCallPhase(
          callTypeExtra = callTypeOngoing,
          hasAnswerIntent = false,
          hasDeclineIntent = true,
          isTelephonyRinging = false,
          usesChronometer = false,
          isOngoingEvent = true,
          title = "Omar",
          text = "Voice call",
          previousPhase = com.example.island.CallPhase.INCOMING_RINGING
        )
      )

      // 2. IslandStateManager outgoing call state and answerCall guard
      IslandStateManager.startCall(
        caller = "أحمد",
        number = "WhatsApp",
        isIncoming = false,
        phase = com.example.island.CallPhase.OUTGOING_RINGING,
        packageName = "com.whatsapp",
        notificationKey = "wa|call|1"
      )
      val outgoingState = IslandStateManager.callState.value
      assertTrue(outgoingState.isActive)
      assertFalse(outgoingState.isIncoming)
      assertTrue(outgoingState.isOutgoingRinging)
      assertEquals(0, outgoingState.durationSeconds)

      // Calling answerCall during an outgoing call must be a no-op
      IslandStateManager.answerCall(context)
      assertEquals(com.example.island.CallPhase.OUTGOING_RINGING, IslandStateManager.callState.value.phase)

      // Recipient answers -> phase transitions to ONGOING
      IslandStateManager.setCallAnswered()
      assertEquals(com.example.island.CallPhase.ONGOING, IslandStateManager.callState.value.phase)
      assertTrue(IslandStateManager.callState.value.isConnectedOngoing)
      IslandStateManager.endCall()

      // 3. Telephony state IDLE -> OFFHOOK enters OUTGOING_RINGING; RINGING -> OFFHOOK enters ONGOING
      IslandStateManager.handleTelephonyState(android.telephony.TelephonyManager.CALL_STATE_IDLE)
      IslandStateManager.handleTelephonyState(android.telephony.TelephonyManager.CALL_STATE_OFFHOOK)
      assertEquals(com.example.island.CallPhase.OUTGOING_RINGING, IslandStateManager.callState.value.phase)
      IslandStateManager.handleTelephonyState(android.telephony.TelephonyManager.CALL_STATE_IDLE)

      IslandStateManager.handleTelephonyState(android.telephony.TelephonyManager.CALL_STATE_RINGING)
      assertEquals(com.example.island.CallPhase.INCOMING_RINGING, IslandStateManager.callState.value.phase)
      IslandStateManager.handleTelephonyState(android.telephony.TelephonyManager.CALL_STATE_OFFHOOK)
      assertEquals(com.example.island.CallPhase.ONGOING, IslandStateManager.callState.value.phase)
      IslandStateManager.handleTelephonyState(android.telephony.TelephonyManager.CALL_STATE_IDLE)

      // 4. VoIP termination filtering (Messenger/WhatsApp "لم يتم الرد" ends call; chat messages ignored)
      assertTrue(
        com.example.media.MusicNotificationListenerService.isCallTerminationNotification(
          pkg = "com.facebook.orca",
          category = null,
          title = "أحمد",
          text = "لم يتم الرد",
          hasActiveCall = true
        )
      )
      assertFalse(
        com.example.media.MusicNotificationListenerService.isCallTerminationNotification(
          pkg = "com.whatsapp",
          category = android.app.Notification.CATEGORY_MESSAGE,
          title = "أحمد",
          text = "Missed your call earlier, busy right now",
          hasActiveCall = true
        )
      )
    } finally {
      IslandStateManager.clearAllTransientStates()
    }
  }

  @Test
  fun `test five new color-palette app themes, capsule styles, and accent swatches`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val settingsManager = CapsuleSettingsManager.getInstance(context)
    val backup = settingsManager.settings.value
    try {
      // 1. Crimson Velvet (#2B010B, #540012, #8F001A, #D4193C, #FF6B7A, #FFE7EA)
      val crimson = com.example.ui.theme.paletteForThemeIndex(10)
      assertEquals(com.example.ui.theme.AppThemeOption.CRIMSON_VELVET, crimson.option)
      assertEquals(Color(0xFF2B010B), crimson.surface)
      assertEquals(Color(0xFF540012), crimson.surfaceElevated)
      assertEquals(Color(0xFFD4193C), crimson.primary)
      assertEquals(Color(0xFFFF6B7A), crimson.secondary)
      assertEquals(Color(0xFFFFE7EA), crimson.textPrimary)

      // 2. Forest Emerald Moss (#1B3B1A, #2E5D2C, #5B8F43, #8FCF6A, #C7E9A5, #F3FBE6)
      val moss = com.example.ui.theme.paletteForThemeIndex(11)
      assertEquals(com.example.ui.theme.AppThemeOption.FOREST_EMERALD_MOSS, moss.option)
      assertEquals(Color(0xFF1B3B1A), moss.surface)
      assertEquals(Color(0xFF2E5D2C), moss.surfaceElevated)
      assertEquals(Color(0xFF8FCF6A), moss.primary)
      assertEquals(Color(0xFF5B8F43), moss.secondary)
      assertEquals(Color(0xFFF3FBE6), moss.textPrimary)

      // 3. Royal Amethyst (#4B2E83, #6C44D9, #9671F6, #BCA6FF, #DDD0FF, #F5F2FF)
      val amethyst = com.example.ui.theme.paletteForThemeIndex(12)
      assertEquals(com.example.ui.theme.AppThemeOption.ROYAL_AMETHYST, amethyst.option)
      assertEquals(Color(0xFF4B2E83), amethyst.surfaceElevated)
      assertEquals(Color(0xFF9671F6), amethyst.primary)
      assertEquals(Color(0xFF6C44D9), amethyst.secondary)
      assertEquals(Color(0xFFDDD0FF), amethyst.textSecondary)
      assertEquals(Color(0xFFF5F2FF), amethyst.textPrimary)

      // 4. Abyssal Aqua Glow (#004D4D, #007E7A, #00B3A6, #34DCC7, #A6F4EA, #E8FFFB)
      val aqua = com.example.ui.theme.paletteForThemeIndex(13)
      assertEquals(com.example.ui.theme.AppThemeOption.ABYSSAL_AQUA_GLOW, aqua.option)
      assertEquals(Color(0xFF004D4D), aqua.surface)
      assertEquals(Color(0xFF007E7A), aqua.surfaceElevated)
      assertEquals(Color(0xFF34DCC7), aqua.primary)
      assertEquals(Color(0xFF00B3A6), aqua.secondary)
      assertEquals(Color(0xFFE8FFFB), aqua.textPrimary)

      // 5. Cobalt Sapphire (#0A1F44, #0D3E7C, #1579E6, #5BAFF9, #B9DEFF, #EAF6FF)
      val sapphire = com.example.ui.theme.paletteForThemeIndex(14)
      assertEquals(com.example.ui.theme.AppThemeOption.COBALT_SAPPHIRE, sapphire.option)
      assertEquals(Color(0xFF0A1F44), sapphire.background)
      assertEquals(Color(0xFF0D3E7C), sapphire.surface)
      assertEquals(Color(0xFF5BAFF9), sapphire.primary)
      assertEquals(Color(0xFF1579E6), sapphire.secondary)
      assertEquals(Color(0xFFEAF6FF), sapphire.textPrimary)

      // Verify persistence and clamping across all 5 new themes, capsule styles, and accent swatches
      settingsManager.updateAppThemeIndex(12)
      assertEquals(12, settingsManager.settings.value.appThemeIndex)
      settingsManager.updateCapsuleStyleIndex(8)
      assertEquals(8, settingsManager.settings.value.capsuleStyleIndex)
      settingsManager.updateAccentColorIndex(10)
      assertEquals(Color(0xFF9671F6), settingsManager.settings.value.accentColor)
      settingsManager.updateAccentColorIndex(99)
      assertEquals(12, settingsManager.settings.value.accentColorIndex)
    } finally {
      settingsManager.importAllSettings(backup)
    }
  }

  @Test
  fun `test favorite team live kickoff alert and multi league merging`() {
    val uclMatch = com.example.island.FootballMatchItem(
      id = "ucl_1",
      leagueNameAr = "دوري الأبطال",
      homeTeam = "Arsenal",
      awayTeam = "Bayern Munich",
      homeScore = 1,
      awayScore = 1,
      minuteOrStatus = "65'",
      isLive = true,
      matchPhase = com.example.island.FootballMatchPhase.LIVE_PLAY
    )
    val saudiFavMatch = com.example.island.FootballMatchItem(
      id = "ksa_99",
      leagueNameAr = "دوري روشن",
      homeTeam = "Al Hilal",
      awayTeam = "Al Nassr",
      homeScore = 1,
      awayScore = 0,
      minuteOrStatus = "12'",
      isLive = true,
      matchPhase = com.example.island.FootballMatchPhase.LIVE_PLAY
    )

    val merged = com.example.island.FootballRepository.mergeFavoriteMatchesFromAll(
      primaryMatches = listOf(uclMatch),
      allMatches = listOf(uclMatch, saudiFavMatch),
      favoriteTeams = listOf("الهلال")
    )
    assertEquals(2, merged.size)
    assertEquals("ksa_99", merged.first().id)

    val initialKickoff = com.example.island.FootballRepository.detectFavoriteLiveMatches(
      previous = emptyList(),
      fresh = merged,
      favoriteTeams = listOf("الهلال"),
      alreadyNotifiedLiveIds = emptySet()
    )
    assertNotNull(initialKickoff)
    assertEquals(com.example.island.FootballEventType.KICKOFF, initialKickoff!!.type)
    assertEquals("ksa_99", initialKickoff.matchId)

    val duplicateKickoff = com.example.island.FootballRepository.detectFavoriteLiveMatches(
      previous = merged,
      fresh = merged,
      favoriteTeams = listOf("الهلال"),
      alreadyNotifiedLiveIds = setOf("ksa_99")
    )
    assertNull(duplicateKickoff)
  }

  @Test
  fun `test capsule volume slider suppresses volume banner hijack and compass enters mini cycle`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val settingsManager = CapsuleSettingsManager.getInstance(context)
    val backup = settingsManager.settings.value
    try {
      IslandStateManager.clearAllTransientStates()
      IslandStateManager.selectCard(IslandActiveCard.QUICK_CONTROLS)
      val seqBefore = IslandStateManager.activityEventSeq.value

      IslandStateManager.setMediaVolumeFromCapsule(context, 4, suppressBanner = true)
      assertEquals(IslandActiveCard.QUICK_CONTROLS, IslandStateManager.activeCard.value)
      assertFalse(IslandStateManager.volumeState.value.isActive)
      assertEquals(seqBefore, IslandStateManager.activityEventSeq.value)

      val settings = settingsManager.settings.value.copy(
        enableCompass = true,
        enableWeatherAlerts = false,
        enablePrayerAlerts = false,
        enableStepsCounter = false,
        enableFootballScores = false,
        enableDeliveryAlerts = false,
        enableFocusTimer = false
      )
      val cycled = IslandStateManager.cycleMiniCard(
        trackInfo = null,
        settings = settings,
        fromCard = IslandActiveCard.MUSIC,
        direction = 1
      )
      assertEquals(IslandActiveCard.COMPASS, cycled)
    } finally {
      IslandStateManager.clearAllTransientStates()
      settingsManager.importAllSettings(backup)
    }
  }
}
