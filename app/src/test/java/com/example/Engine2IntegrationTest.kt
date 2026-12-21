package com.example

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import com.example.data.CapsuleSettings
import com.example.data.CapsuleSettingsManager
import com.example.engine.CapsuleEngineBridge
import com.example.engine.EngineCapsuleVisibilityMode
import com.example.engine.EngineEventType
import com.example.engine.EnginePriority
import com.example.engine.ServiceCoordinatorKind
import com.example.island.IslandActiveCard
import com.example.island.IslandStateManager
import com.example.media.MediaSessionHolder
import com.example.media.MediaTrackInfo
import com.example.receiver.BootReceiver
import com.example.service.FloatingLifecycleOwner
import com.example.service.OverlayCapsuleService
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSettings

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Engine2IntegrationTest {

  private lateinit var context: Context

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    CapsuleEngineBridge.resetForTesting()
    IslandStateManager.clearAllTransientStates()
    MediaSessionHolder.updateTrackInfo(null)
  }

  @After
  fun tearDown() {
    MediaSessionHolder.updateTrackInfo(null)
    IslandStateManager.shutdown(context)
    CapsuleEngineBridge.resetForTesting()
  }

  @Test
  fun `dispatches all 17 core EngineEventType events cleanly and maintains coherent state`() {
    CapsuleEngineBridge.updateConfig(CapsuleSettings(serviceEnabled = true))
    val baseEvents = CapsuleEngineBridge.getDiagnosticsSnapshot().totalEnqueued

    val coreEvents = listOf(
      EngineEventType.MUSIC_STARTED,
      EngineEventType.PLAYBACK_PROGRESS,
      EngineEventType.TRACK_CHANGED,
      EngineEventType.MUSIC_PAUSED,
      EngineEventType.MUSIC_RESUMED,
      EngineEventType.MUSIC_STOPPED,
      EngineEventType.NOTIFICATION_RECEIVED,
      EngineEventType.CALL_STARTED,
      EngineEventType.CALL_ENDED,
      EngineEventType.FLASHLIGHT_ENABLED,
      EngineEventType.FLASHLIGHT_DISABLED,
      EngineEventType.CAPSULE_EXPANDED,
      EngineEventType.CAPSULE_COLLAPSED,
      EngineEventType.CAPSULE_DISMISSED,
      EngineEventType.SERVICE_RESTARTED,
      EngineEventType.APP_FOREGROUND,
      EngineEventType.APP_BACKGROUND
    )

    coreEvents.forEachIndexed { index, eventType ->
      val flag = when (eventType) {
        EngineEventType.MUSIC_STARTED, EngineEventType.MUSIC_RESUMED -> 1 or 4
        else -> 0
      }
      CapsuleEngineBridge.dispatch(
        type = eventType,
        priority = EnginePriority.NORMAL,
        arg0 = index.toLong(),
        arg1 = 200_000L,
        flagBits = flag,
        strA = "pkg.test.$index",
        strB = "Title $index"
      )
    }

    val diag = CapsuleEngineBridge.getDiagnosticsSnapshot()
    assertTrue(
      "Expected all ${coreEvents.size} core events to be processed (total=${diag.totalEnqueued}, base=$baseEvents)",
      diag.totalEnqueued >= baseEvents + coreEvents.size
    )
    assertTrue("Restart count should advance on SERVICE_RESTARTED", diag.serviceRestartCount >= 1L)

    // Verify visibility transitions and coordinator election
    val expandedSnap = CapsuleEngineBridge.dispatch(EngineEventType.CAPSULE_EXPANDED)
    assertEquals(EngineCapsuleVisibilityMode.EXPANDED, expandedSnap.mode)
    assertTrue(expandedSnap.isExpanded)

    val collapsedSnap = CapsuleEngineBridge.dispatch(EngineEventType.CAPSULE_COLLAPSED)
    assertEquals(EngineCapsuleVisibilityMode.MINI, collapsedSnap.mode)
    assertFalse(collapsedSnap.isExpanded)

    val dismissedSnap = CapsuleEngineBridge.dispatch(EngineEventType.CAPSULE_DISMISSED)
    assertEquals(EngineCapsuleVisibilityMode.DISMISSED_TO_NOTIFICATION, dismissedSnap.mode)
    assertFalse(dismissedSnap.capsuleVisible)

    val restoredSnap = CapsuleEngineBridge.dispatch(EngineEventType.CAPSULE_RESTORED, flagBits = 0)
    assertEquals(EngineCapsuleVisibilityMode.MINI, restoredSnap.mode)
    assertTrue(restoredSnap.capsuleVisible)

    CapsuleEngineBridge.notifyCoordinatorState(ServiceCoordinatorKind.OVERLAY, true)
    assertEquals(ServiceCoordinatorKind.OVERLAY, CapsuleEngineBridge.snapshot.value.activeCoordinator)

    CapsuleEngineBridge.notifyCoordinatorState(ServiceCoordinatorKind.ACCESSIBILITY, true)
    assertEquals(ServiceCoordinatorKind.ACCESSIBILITY, CapsuleEngineBridge.snapshot.value.activeCoordinator)

    val suppressed = CapsuleEngineBridge.dispatch(
      type = EngineEventType.CARD_SUPPRESSED,
      arg0 = IslandActiveCard.WEATHER.ordinal.toLong(),
      flagBits = 1
    )
    assertTrue(suppressed.suppressedCardsSet().contains(IslandActiveCard.WEATHER))
  }

  @Test
  fun `FloatingLifecycleOwner steps cleanly through start stop destroy and duplicate cleanup`() {
    val owner1 = FloatingLifecycleOwner()
    assertEquals(Lifecycle.State.CREATED, owner1.lifecycle.currentState)

    owner1.start()
    assertEquals(Lifecycle.State.RESUMED, owner1.lifecycle.currentState)

    // Duplicate start is a safe no-op
    owner1.start()
    assertEquals(Lifecycle.State.RESUMED, owner1.lifecycle.currentState)

    owner1.stop()
    assertEquals(Lifecycle.State.CREATED, owner1.lifecycle.currentState)

    owner1.destroy()
    assertEquals(Lifecycle.State.DESTROYED, owner1.lifecycle.currentState)

    // Duplicate stop/destroy after DESTROYED are safe no-ops
    owner1.stop()
    owner1.destroy()
    assertEquals(Lifecycle.State.DESTROYED, owner1.lifecycle.currentState)

    // Direct start -> destroy path also steps cleanly down ON_PAUSE -> ON_STOP -> ON_DESTROY
    val owner2 = FloatingLifecycleOwner()
    owner2.start()
    assertEquals(Lifecycle.State.RESUMED, owner2.lifecycle.currentState)
    owner2.destroy()
    assertEquals(Lifecycle.State.DESTROYED, owner2.lifecycle.currentState)
  }

  @Test
  fun `IslandStateManager initialize and shutdown are idempotent without leaks or crashes`() {
    IslandStateManager.initialize(context)
    IslandStateManager.initialize(context) // Idempotent repeat call

    IslandStateManager.turnOnFlashlight(context)
    assertTrue(IslandStateManager.flashlightState.value.isOn)

    IslandStateManager.shutdown(context)
    assertFalse(IslandStateManager.flashlightState.value.isOn)

    // Repeat shutdown after already shut down is safe
    IslandStateManager.shutdown(context)

    // Re-initialize after shutdown restores operational state cleanly
    IslandStateManager.initialize(context)
    IslandStateManager.showBluetoothConnected("Test Buds", 90)
    assertTrue(IslandStateManager.bluetoothState.value.isConnected)
    IslandStateManager.shutdown(context)
  }

  @Test
  fun `MediaSessionHolder emits Engine 2 events on start pause stop and demo track`() {
    val baseEvents = CapsuleEngineBridge.getDiagnosticsSnapshot().totalEnqueued

    val track = MediaTrackInfo(
      title = "Engine 2.0 Beat",
      artist = "Kotlin Rust",
      album = "Hybrid",
      durationMs = 240_000L,
      currentPositionMs = 15_000L,
      isPlaying = true,
      packageName = "com.spotify.music",
      appName = "Spotify"
    )
    MediaSessionHolder.updateTrackInfo(track)
    val afterStart = CapsuleEngineBridge.getDiagnosticsSnapshot().totalEnqueued
    assertTrue("Track start should dispatch event", afterStart > baseEvents)

    MediaSessionHolder.updateTrackInfo(track.copy(isPlaying = false, currentPositionMs = 20_000L))
    val afterPause = CapsuleEngineBridge.getDiagnosticsSnapshot().totalEnqueued
    assertTrue("Track pause should dispatch event", afterPause > afterStart)

    MediaSessionHolder.startDemoTrack()
    assertTrue(MediaSessionHolder.currentTrack.value?.isPlaying == true)
    MediaSessionHolder.stopDemoTrack()
    assertNull(MediaSessionHolder.currentTrack.value)
  }

  @Test
  fun `BootReceiver skips specialUse foreground service start cleanly on Android 15 plus`() {
    val settingsMgr = CapsuleSettingsManager.getInstance(context)
    val backup = settingsMgr.settings.value
    try {
      settingsMgr.updateServiceEnabled(true)
      ShadowSettings.setCanDrawOverlays(true)

      val startedDirectly = OverlayCapsuleService.tryStartOverlayService(
        context = context,
        action = OverlayCapsuleService.ACTION_RESTORE_CAPSULE,
        fromBootCompleted = true
      )
      assertFalse("API 35 must block BOOT_COMPLETED specialUse FGS start", startedDirectly)

      val app = ApplicationProvider.getApplicationContext<Application>()
      val shadowApp = shadowOf(app)
      shadowApp.clearStartedServices()

      BootReceiver().onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED))
      assertNull(
        "BootReceiver must NOT enqueue startForegroundService for OverlayCapsuleService on Android 15",
        shadowApp.nextStartedService
      )
    } finally {
      settingsMgr.importAllSettings(backup)
      ShadowSettings.setCanDrawOverlays(false)
    }
  }
}
