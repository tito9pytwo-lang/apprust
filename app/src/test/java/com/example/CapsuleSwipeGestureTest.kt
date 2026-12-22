package com.example

import android.app.Notification
import android.content.Context
import android.os.Bundle
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.CapsuleBackupManager
import com.example.data.CapsuleSettings
import com.example.data.CapsuleSettingsManager
import com.example.island.IslandActiveCard
import com.example.island.IslandStateManager
import com.example.media.MediaSessionHolder
import com.example.media.MediaTrackInfo
import com.example.media.MusicNotificationListenerService
import com.example.ui.capsule.CapsuleMode
import com.example.ui.capsule.DynamicCapsuleView
import com.example.ui.capsule.computeTiltNormalizedOffset
import com.example.ui.capsule.drawTiltGyroSpecular
import com.example.ui.capsule.hasGyroscopeSensor
import com.example.ui.capsule.resolveExpandedCapsuleHeightDp
import com.example.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CapsuleSwipeGestureTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Before
  fun setUp() {
    IslandStateManager.clearAllTransientStates()
  }

  @Test
  fun `swipe tab switch setting persists and round-trips through backup JSON`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val settingsManager = CapsuleSettingsManager.getInstance(context)
    val backup = settingsManager.settings.value

    try {
      assertTrue(settingsManager.settings.value.enableSwipeTabSwitch)

      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_SWIPE_TAB_SWITCH, false)
      assertFalse(settingsManager.settings.value.enableSwipeTabSwitch)

      val disabledJson = CapsuleBackupManager.exportToJsonString(settingsManager.settings.value)
      val restoredDisabled = CapsuleBackupManager.parseAndValidateBackupJson(disabledJson).getOrThrow()
      assertFalse(restoredDisabled.settings.enableSwipeTabSwitch)

      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_SWIPE_TAB_SWITCH, true)
      assertTrue(settingsManager.settings.value.enableSwipeTabSwitch)

      val enabledJson = CapsuleBackupManager.exportToJsonString(settingsManager.settings.value)
      val restoredEnabled = CapsuleBackupManager.parseAndValidateBackupJson(enabledJson).getOrThrow()
      assertTrue(restoredEnabled.settings.enableSwipeTabSwitch)
    } finally {
      settingsManager.importAllSettings(backup)
    }
  }

  @Test
  fun `cycleMiniCard moves both forward and backward with wrap-around`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val settingsManager = CapsuleSettingsManager.getInstance(context)
    val backup = settingsManager.settings.value

    val prayerField = IslandStateManager::class.java.getDeclaredField("_prayerState")
    prayerField.isAccessible = true
    @Suppress("UNCHECKED_CAST")
    val prayerFlow = prayerField.get(IslandStateManager) as kotlinx.coroutines.flow.MutableStateFlow<com.example.island.PrayerTimesState>
    val previousPrayer = prayerFlow.value

    val weatherField = IslandStateManager::class.java.getDeclaredField("_weatherState")
    weatherField.isAccessible = true
    @Suppress("UNCHECKED_CAST")
    val weatherFlow = weatherField.get(IslandStateManager) as kotlinx.coroutines.flow.MutableStateFlow<com.example.island.WeatherState>
    val previousWeather = weatherFlow.value

    try {
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_FOOTBALL_SCORES, false)
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_PRAYER_ALERTS, true)
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_PIN_PRAYER, true)
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_WEATHER_ALERTS, true)
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_PIN_WEATHER, true)
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_STEPS_COUNTER, false)
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_FOCUS_TIMER, false)
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_DELIVERY_ALERTS, false)

      prayerFlow.value = com.example.island.PrayerTimesState(isLoaded = true, cityName = "الرياض")
      weatherFlow.value = com.example.island.WeatherState(isLoaded = true, cityName = "الرياض")

      val settings = settingsManager.settings.value
      val playingTrack = MediaTrackInfo(
        title = "Track",
        artist = "Artist",
        isPlaying = true,
        durationMs = 180_000L,
        currentPositionMs = 10_000L
      )
      IslandStateManager.onObservedMediaPlayback(playingTrack, isExpanded = false, settings = settings)

      // Active mini pool order: MUSIC -> PRAYER -> WEATHER
      val firstForward = IslandStateManager.cycleMiniCard(
        trackInfo = playingTrack,
        settings = settings,
        fromCard = IslandActiveCard.MUSIC,
        direction = 1
      )
      assertEquals(IslandActiveCard.PRAYER, firstForward)

      val secondForward = IslandStateManager.cycleMiniCard(
        trackInfo = playingTrack,
        settings = settings,
        fromCard = firstForward,
        direction = 1
      )
      assertEquals(IslandActiveCard.WEATHER, secondForward)

      val wrappedForward = IslandStateManager.cycleMiniCard(
        trackInfo = playingTrack,
        settings = settings,
        fromCard = secondForward,
        direction = 1
      )
      assertEquals(IslandActiveCard.MUSIC, wrappedForward)

      // Backward from MUSIC wraps to WEATHER
      val wrappedBackward = IslandStateManager.cycleMiniCard(
        trackInfo = playingTrack,
        settings = settings,
        fromCard = IslandActiveCard.MUSIC,
        direction = -1
      )
      assertEquals(IslandActiveCard.WEATHER, wrappedBackward)

      val prevFromWeather = IslandStateManager.cycleMiniCard(
        trackInfo = playingTrack,
        settings = settings,
        fromCard = wrappedBackward,
        direction = -1
      )
      assertEquals(IslandActiveCard.PRAYER, prevFromWeather)
    } finally {
      prayerFlow.value = previousPrayer
      weatherFlow.value = previousWeather
      IslandStateManager.clearAllTransientStates()
      settingsManager.importAllSettings(backup)
    }
  }

  @Test
  fun `expanded capsule horizontal swipe switches tabs and upward swipe hides when enabled`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val settingsManager = CapsuleSettingsManager.getInstance(context)
    val backup = settingsManager.settings.value

    try {
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_SWIPE_TAB_SWITCH, true)
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_FOOTBALL_SCORES, true)
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_PRAYER_ALERTS, true)

      val settings = settingsManager.settings.value
      var dismissedCount by mutableStateOf(0)
      val track = MediaTrackInfo(
        title = "Ambient Drift",
        artist = "Composer",
        isPlaying = true,
        durationMs = 200_000L,
        currentPositionMs = 25_000L
      )

      composeTestRule.mainClock.autoAdvance = false
      composeTestRule.setContent {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
          MyApplicationTheme(
            darkTheme = true,
            appThemeIndex = settings.appThemeIndex,
            customSettings = settings
          ) {
            DynamicCapsuleView(
              trackInfo = track,
              settings = settings,
              mode = CapsuleMode.EXPANDED,
              onModeChange = {},
              onDismissToNotification = { dismissedCount++ }
            )
          }
        }
      }

      repeat(10) {
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.waitForIdle()
      }

      // Initially on MUSIC
      composeTestRule.onNodeWithTag("play_pause_button", useUnmergedTree = true).assertExists()

      // Swipe left (avoiding waveform seekbar near bottom) -> switches from MUSIC to FOOTBALL
      composeTestRule.onNodeWithTag("expanded_capsule_card").performTouchInput {
        swipe(
          start = Offset(right * 0.85f, top + 72f),
          end = Offset(right * 0.15f, top + 72f),
          durationMillis = 150L
        )
      }
      repeat(12) {
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.waitForIdle()
      }
      assertEquals(0, dismissedCount)
      composeTestRule.onNodeWithTag("expanded_football_view", useUnmergedTree = true).assertExists()

      // Swipe left again -> switches from FOOTBALL to PRAYER
      composeTestRule.onNodeWithTag("expanded_capsule_card").performTouchInput {
        swipeLeft()
      }
      repeat(12) {
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.waitForIdle()
      }
      assertEquals(0, dismissedCount)
      composeTestRule.onNodeWithTag("expanded_prayer_view", useUnmergedTree = true).assertExists()

      // Swipe right -> switches back from PRAYER to FOOTBALL
      composeTestRule.onNodeWithTag("expanded_capsule_card").performTouchInput {
        swipeRight()
      }
      repeat(12) {
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.waitForIdle()
      }
      assertEquals(0, dismissedCount)
      composeTestRule.onNodeWithTag("expanded_football_view", useUnmergedTree = true).assertExists()

      // Swipe up -> temporarily hides capsule
      composeTestRule.onNodeWithTag("expanded_capsule_card").performTouchInput {
        swipeUp()
      }
      composeTestRule.mainClock.advanceTimeBy(300L)
      composeTestRule.waitForIdle()
      assertEquals(1, dismissedCount)
    } finally {
      IslandStateManager.clearAllTransientStates()
      settingsManager.importAllSettings(backup)
    }
  }

  @Test
  fun `mini capsule horizontal swipe switches cards and horizontal swipe dismisses when disabled`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val settingsManager = CapsuleSettingsManager.getInstance(context)
    val backup = settingsManager.settings.value

    try {
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_SWIPE_TAB_SWITCH, true)
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_FOOTBALL_SCORES, false)
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_PRAYER_ALERTS, true)
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_WEATHER_ALERTS, true)
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_STEPS_COUNTER, false)
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_FOCUS_TIMER, false)
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_DELIVERY_ALERTS, false)

      val playingTrack = MediaTrackInfo(
        title = "Mini Track",
        artist = "Artist",
        isPlaying = true,
        durationMs = 180_000L,
        currentPositionMs = 15_000L
      )
      var currentSettings by mutableStateOf(settingsManager.settings.value)
      var dismissedCount by mutableStateOf(0)

      IslandStateManager.onObservedMediaPlayback(playingTrack, isExpanded = false, settings = currentSettings)

      composeTestRule.mainClock.autoAdvance = false
      composeTestRule.setContent {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
          MyApplicationTheme(
            darkTheme = true,
            appThemeIndex = currentSettings.appThemeIndex,
            customSettings = currentSettings
          ) {
            DynamicCapsuleView(
              trackInfo = playingTrack,
              settings = currentSettings,
              mode = CapsuleMode.MINI,
              onModeChange = {},
              onDismissToNotification = { dismissedCount++ }
            )
          }
        }
      }

      repeat(8) {
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.waitForIdle()
      }

      // Swipe left in MINI with feature enabled -> MUSIC cycles to WEATHER
      composeTestRule.onNodeWithTag("mini_capsule_surface").performTouchInput {
        swipeLeft()
      }
      repeat(10) {
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.waitForIdle()
      }
      assertEquals(0, dismissedCount)
      assertEquals(IslandActiveCard.WEATHER, IslandStateManager.activeCard.value)

      // Swipe up in MINI with feature enabled -> dismisses capsule
      composeTestRule.onNodeWithTag("mini_capsule_surface").performTouchInput {
        swipeUp()
      }
      composeTestRule.mainClock.advanceTimeBy(300L)
      composeTestRule.waitForIdle()
      assertEquals(1, dismissedCount)

      // Disable swipe-tab-switch -> horizontal swipe now dismisses instead of switching
      currentSettings = currentSettings.copy(enableSwipeTabSwitch = false)
      composeTestRule.waitForIdle()
      val cardBeforeDisabledSwipe = IslandStateManager.activeCard.value

      composeTestRule.onNodeWithTag("mini_capsule_surface").performTouchInput {
        swipeRight()
      }
      composeTestRule.mainClock.advanceTimeBy(300L)
      composeTestRule.waitForIdle()
      assertEquals(2, dismissedCount)
      assertEquals(cardBeforeDisabledSwipe, IslandStateManager.activeCard.value)
    } finally {
      IslandStateManager.clearAllTransientStates()
      settingsManager.importAllSettings(backup)
    }
  }

  @Test
  @Config(qualifiers = "w411dp-h891dp-xxhdpi")
  fun `expanded capsule in RTL keeps music tab and collapse button visible at spacious width`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val settingsManager = CapsuleSettingsManager.getInstance(context)
    val backup = settingsManager.settings.value

    try {
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_FOOTBALL_SCORES, true)
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_PRAYER_ALERTS, true)
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_WEATHER_ALERTS, true)
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_STEPS_COUNTER, true)
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_FOCUS_TIMER, true)

      val settings = settingsManager.settings.value
      val track = MediaTrackInfo(
        title = "RTL Spatial Track",
        artist = "Artist",
        isPlaying = true,
        durationMs = 200_000L,
        currentPositionMs = 20_000L
      )

      composeTestRule.mainClock.autoAdvance = false
      composeTestRule.setContent {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
          MyApplicationTheme(
            darkTheme = true,
            appThemeIndex = settings.appThemeIndex,
            customSettings = settings
          ) {
            DynamicCapsuleView(
              trackInfo = track,
              settings = settings,
              mode = CapsuleMode.EXPANDED,
              onModeChange = {}
            )
          }
        }
      }

      repeat(24) {
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.waitForIdle()
      }

      val cardBounds = composeTestRule.onNodeWithTag("expanded_capsule_card").fetchSemanticsNode().boundsInRoot
      val density = context.resources.displayMetrics.density
      val cardWidthDp = cardBounds.width / density
      assertTrue("Expanded width ($cardWidthDp dp) should be spacious (>= 344dp)", cardWidthDp >= 344f)

      val musicTabBounds = composeTestRule.onNodeWithTag("capsule_tab_music", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
      val collapseBounds = composeTestRule.onNodeWithTag("collapse_capsule_button", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
      assertTrue("Music tab must stay inside capsule card horizontally in RTL", musicTabBounds.left >= cardBounds.left && musicTabBounds.right <= cardBounds.right)
      assertTrue("Collapse button must stay inside capsule card horizontally in RTL", collapseBounds.left >= cardBounds.left && collapseBounds.right <= cardBounds.right)

      // Switch to FOOTBALL and then back to MUSIC via tab tap -> music tab stays visible
      composeTestRule.onNodeWithTag("capsule_tab_football", useUnmergedTree = true).performTouchInput {
        down(center)
        up()
      }
      repeat(12) {
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.waitForIdle()
      }
      composeTestRule.onNodeWithTag("expanded_football_view", useUnmergedTree = true).assertExists()

      composeTestRule.onNodeWithTag("capsule_tab_music", useUnmergedTree = true).performTouchInput {
        down(center)
        up()
      }
      repeat(12) {
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.waitForIdle()
      }
      val musicTabAfterSwitch = composeTestRule.onNodeWithTag("capsule_tab_music", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
      assertTrue("Music tab must remain visible after switching back in RTL", musicTabAfterSwitch.left >= cardBounds.left && musicTabAfterSwitch.right <= cardBounds.right)
      composeTestRule.onNodeWithTag("play_pause_button", useUnmergedTree = true).assertExists()
    } finally {
      IslandStateManager.clearAllTransientStates()
      settingsManager.importAllSettings(backup)
    }
  }

  @Test
  @Config(qualifiers = "w411dp-h891dp-xxhdpi")
  fun `expanded capsule fits bounded preview container without clipping music or collapse buttons`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val settingsManager = CapsuleSettingsManager.getInstance(context)
    val backup = settingsManager.settings.value

    try {
      val settings = settingsManager.settings.value
      val track = MediaTrackInfo(
        title = "Preview Track",
        artist = "Artist",
        isPlaying = true,
        durationMs = 180_000L,
        currentPositionMs = 15_000L
      )

      composeTestRule.mainClock.autoAdvance = false
      composeTestRule.setContent {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
          MyApplicationTheme(
            darkTheme = true,
            appThemeIndex = settings.appThemeIndex,
            customSettings = settings
          ) {
            Box(
              modifier = Modifier.width(316.dp)
            ) {
              DynamicCapsuleView(
                trackInfo = track,
                settings = settings,
                mode = CapsuleMode.EXPANDED,
                onModeChange = {}
              )
            }
          }
        }
      }

      repeat(24) {
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.waitForIdle()
      }

      val cardBounds = composeTestRule.onNodeWithTag("expanded_capsule_card").fetchSemanticsNode().boundsInRoot
      val musicTabBounds = composeTestRule.onNodeWithTag("capsule_tab_music", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
      val collapseBounds = composeTestRule.onNodeWithTag("collapse_capsule_button", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
      assertTrue("Music tab must not be clipped in bounded preview", musicTabBounds.left >= cardBounds.left && musicTabBounds.right <= cardBounds.right)
      assertTrue("Collapse button must not be clipped in bounded preview", collapseBounds.left >= cardBounds.left && collapseBounds.right <= cardBounds.right)
    } finally {
      IslandStateManager.clearAllTransientStates()
      settingsManager.importAllSettings(backup)
    }
  }

  @Test
  fun `expanded swipe works over buttons and inside vertically scrollable container without blocking seekbar or clicks`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val settingsManager = CapsuleSettingsManager.getInstance(context)
    val backup = settingsManager.settings.value

    try {
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_SWIPE_TAB_SWITCH, true)
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_FOOTBALL_SCORES, true)
      settingsManager.toggleFeature(CapsuleSettingsManager.KEY_PRAYER_ALERTS, true)

      val settings = settingsManager.settings.value
      var playPauseClicks = 0
      var seekCount = 0
      val track = MediaTrackInfo(
        title = "Gesture Isolation Track",
        artist = "Artist",
        isPlaying = true,
        durationMs = 200_000L,
        currentPositionMs = 20_000L,
        canSeek = true
      )

      composeTestRule.mainClock.autoAdvance = false
      composeTestRule.setContent {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
          MyApplicationTheme(
            darkTheme = true,
            appThemeIndex = settings.appThemeIndex,
            customSettings = settings
          ) {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
              item {
                DynamicCapsuleView(
                  trackInfo = track,
                  settings = settings,
                  mode = CapsuleMode.EXPANDED,
                  onModeChange = {},
                  onPlayPauseClick = { playPauseClicks++ },
                  onSeek = { seekCount++ },
                  enableVerticalDismiss = false
                )
              }
            }
          }
        }
      }

      repeat(14) {
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.waitForIdle()
      }

      // 1. Tapping play/pause still triggers click cleanly
      composeTestRule.onNodeWithTag("play_pause_button", useUnmergedTree = true).performClick()
      composeTestRule.waitForIdle()
      assertEquals(1, playPauseClicks)

      // 2. Horizontal drag directly on the waveform seekbar scrubs track without switching tabs
      composeTestRule.onNodeWithTag("track_progress_slider", useUnmergedTree = true).performTouchInput {
        swipeRight()
      }
      repeat(10) {
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.waitForIdle()
      }
      assertTrue("Dragging waveform seekbar should trigger seek", seekCount >= 1)
      composeTestRule.onNodeWithTag("play_pause_button", useUnmergedTree = true).assertExists()

      // 3. Swiping right in RTL starting directly on the clickable play/pause button switches to FOOTBALL
      composeTestRule.onNodeWithTag("play_pause_button", useUnmergedTree = true).performTouchInput {
        swipeRight()
      }
      repeat(14) {
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.waitForIdle()
      }
      composeTestRule.onNodeWithTag("expanded_football_view", useUnmergedTree = true).assertExists()
      // Play/pause click count should NOT increment from a swipe gesture
      assertEquals(1, playPauseClicks)

      // 4. Swiping right in RTL starting over a top tab button switches from FOOTBALL to PRAYER
      composeTestRule.onNodeWithTag("capsule_tab_football", useUnmergedTree = true).performTouchInput {
        swipe(
          start = center,
          end = Offset(center.x + 180f, center.y),
          durationMillis = 120L
        )
      }
      repeat(14) {
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.waitForIdle()
      }
      composeTestRule.onNodeWithTag("expanded_prayer_view", useUnmergedTree = true).assertExists()

      // 5. Swiping left in RTL returns from PRAYER back to FOOTBALL
      composeTestRule.onNodeWithTag("expanded_prayer_view", useUnmergedTree = true).performTouchInput {
        swipeLeft()
      }
      repeat(14) {
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.waitForIdle()
      }
      composeTestRule.onNodeWithTag("expanded_football_view", useUnmergedTree = true).assertExists()
    } finally {
      IslandStateManager.clearAllTransientStates()
      settingsManager.importAllSettings(backup)
    }
  }

  @Test
  fun `media player track-change notifications are suppressed while real chat notifications remain allowed`() {
    val activeTrack = MediaTrackInfo(
      title = "Starlight Horizon",
      artist = "Synth Collective",
      isPlaying = true,
      packageName = "com.spotify.music"
    )

    // 1. Notification.CATEGORY_TRANSPORT -> suppressed
    assertTrue(
      MusicNotificationListenerService.shouldSuppressMediaAppNotification(
        pkg = "com.custom.player",
        category = Notification.CATEGORY_TRANSPORT,
        templateExtra = null,
        hasMediaSessionExtra = false,
        hasMessagingExtras = false,
        title = "Next Song",
        text = "Artist"
      )
    )

    // 2. Android 13+ MediaStyle / EXTRA_MEDIA_SESSION dismissible notification -> suppressed
    assertTrue(
      MusicNotificationListenerService.shouldSuppressMediaAppNotification(
        pkg = "com.spotify.music",
        category = null,
        templateExtra = "android.app.Notification\$MediaStyle",
        hasMediaSessionExtra = true,
        hasMessagingExtras = false,
        title = "Starlight Horizon",
        text = "Synth Collective"
      )
    )

    // 3. Plain notification from active media player within skip window or matching current track -> suppressed
    assertTrue(
      MusicNotificationListenerService.shouldSuppressMediaAppNotification(
        pkg = "com.spotify.music",
        category = null,
        templateExtra = null,
        hasMediaSessionExtra = false,
        hasMessagingExtras = false,
        title = "Starlight Horizon",
        text = "Synth Collective",
        activeTrack = activeTrack,
        activeMediaPackages = setOf("com.spotify.music"),
        elapsedSinceMediaInteractionMs = 450L
      )
    )

    // 4. Genuine WhatsApp / MessagingStyle notification must NEVER be suppressed even shortly after skipping a track
    assertFalse(
      MusicNotificationListenerService.shouldSuppressMediaAppNotification(
        pkg = "com.whatsapp",
        category = Notification.CATEGORY_MESSAGE,
        templateExtra = "android.app.Notification\$MessagingStyle",
        hasMediaSessionExtra = false,
        hasMessagingExtras = true,
        title = "Ahmed",
        text = "السلام عليكم",
        activeTrack = activeTrack,
        activeMediaPackages = setOf("com.spotify.music"),
        elapsedSinceMediaInteractionMs = 200L
      )
    )

    // 5. Non-dedicated apps with a paused MediaController (e.g. Chrome/Telegram) must NOT be suppressed during another app's track change
    assertFalse(
      MusicNotificationListenerService.shouldSuppressMediaAppNotification(
        pkg = "com.android.chrome",
        category = null,
        templateExtra = null,
        hasMediaSessionExtra = false,
        hasMessagingExtras = false,
        title = "تنبيه جديد",
        text = "وصلتك رسالة مهمة",
        activeTrack = activeTrack,
        activeMediaPackages = setOf("com.spotify.music", "com.android.chrome"),
        elapsedSinceMediaInteractionMs = 250L,
        lastMediaInteractionPackage = "com.spotify.music"
      )
    )

    // 6. Dedicated media app non-playback notification outside its track-change window must NOT be permanently suppressed
    assertFalse(
      MusicNotificationListenerService.shouldSuppressMediaAppNotification(
        pkg = "com.google.android.youtube",
        category = null,
        templateExtra = null,
        hasMediaSessionExtra = false,
        hasMessagingExtras = false,
        title = "رد جديد على تعليقك",
        text = "أعجب المستخدم بتعليقك",
        activeTrack = activeTrack,
        activeMediaPackages = setOf("com.spotify.music", "com.google.android.youtube"),
        elapsedSinceMediaInteractionMs = 25_000L,
        lastMediaInteractionPackage = "com.spotify.music"
      )
    )
  }

  @Test
  fun `expanded height stays compact on regular tabs and expands tall only for prayer and football`() {
    val prayerH = resolveExpandedCapsuleHeightDp(IslandActiveCard.PRAYER)
    val footballH = resolveExpandedCapsuleHeightDp(IslandActiveCard.FOOTBALL, footballHasScopedEvent = false)
    val footballEventH = resolveExpandedCapsuleHeightDp(IslandActiveCard.FOOTBALL, footballHasScopedEvent = true)

    assertTrue("Prayer should remain tall ($prayerH)", prayerH >= 300.dp)
    assertTrue("Football should remain tall ($footballH)", footballH >= 300.dp)
    assertTrue("Football with event should fit cleanly ($footballEventH)", footballEventH > footballH)

    val compactCards = listOf(
      IslandActiveCard.MUSIC,
      IslandActiveCard.QUICK_CONTROLS,
      IslandActiveCard.CALL,
      IslandActiveCard.NOTIFICATION,
      IslandActiveCard.VOLUME,
      IslandActiveCard.RINGER,
      IslandActiveCard.BATTERY,
      IslandActiveCard.DELIVERY,
      IslandActiveCard.STEPS,
      IslandActiveCard.FOCUS,
      IslandActiveCard.COMPASS,
      IslandActiveCard.TIMER,
      IslandActiveCard.SLEEP_TIMER,
      IslandActiveCard.DOWNLOAD,
      IslandActiveCard.FLASHLIGHT,
      IslandActiveCard.NETWORK,
      IslandActiveCard.PRIVACY,
      IslandActiveCard.BLUETOOTH,
      IslandActiveCard.NAVIGATION
    )
    for (card in compactCards) {
      val h = resolveExpandedCapsuleHeightDp(card)
      assertTrue("$card expanded height ($h) should be compact (< 250dp) and much shorter than Prayer/Football", h <= 244.dp && h < prayerH - 60.dp)
    }
  }

  @Test
  fun `extracts MessagingStyle BigText InboxStyle and surfaces notification in Mini and Expanded while music plays`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val settingsManager = CapsuleSettingsManager.getInstance(context)
    val backup = settingsManager.settings.value

    try {
      // BigTextStyle without EXTRA_TEXT
      val bigExtras = Bundle().apply {
        putCharSequence(Notification.EXTRA_TITLE, "البنك")
        putCharSequence(Notification.EXTRA_BIG_TEXT, "تم إيداع راتبك بنجاح")
      }
      val (bigTitle, bigBody) = MusicNotificationListenerService.extractNotificationTitleAndText(
        notif = Notification(),
        extras = bigExtras,
        fallbackAppName = "BankApp"
      )
      assertEquals("البنك", bigTitle)
      assertEquals("تم إيداع راتبك بنجاح", bigBody)

      // MessagingStyle with EXTRA_MESSAGES array and empty EXTRA_TEXT
      val msgExtras = Bundle().apply {
        putParcelableArray(
          Notification.EXTRA_MESSAGES,
          arrayOf(
            Bundle().apply {
              putCharSequence("sender", "سارة")
              putCharSequence("text", "أين أنت الآن؟")
            }
          )
        )
      }
      val (msgTitle, msgBody) = MusicNotificationListenerService.extractNotificationTitleAndText(
        notif = Notification(),
        extras = msgExtras,
        fallbackAppName = "WhatsApp"
      )
      assertEquals("سارة", msgTitle)
      assertEquals("أين أنت الآن؟", msgBody)

      // InboxStyle with EXTRA_TEXT_LINES
      val inboxExtras = Bundle().apply {
        putCharSequence(Notification.EXTRA_TITLE, "رسائل جديدة")
        putCharSequenceArray(Notification.EXTRA_TEXT_LINES, arrayOf("رسالة ١", "رسالة ٢"))
      }
      val (inboxTitle, inboxBody) = MusicNotificationListenerService.extractNotificationTitleAndText(
        notif = Notification(),
        extras = inboxExtras,
        fallbackAppName = "Mail"
      )
      assertEquals("رسائل جديدة", inboxTitle)
      assertEquals("رسالة ١ • رسالة ٢", inboxBody)

      // Posting a notification while music is active surfaces it in BOTH Mini and Expanded
      val playingTrack = MediaTrackInfo(
        title = "Midnight Melody",
        artist = "LoFi",
        isPlaying = true,
        packageName = "com.spotify.music"
      )
      MediaSessionHolder.updateTrackInfo(playingTrack)
      val settings = settingsManager.settings.value.copy(
        enableNotifications = true,
        enableSwipeTabSwitch = true
      )
      settingsManager.importAllSettings(settings)

      IslandStateManager.postNotificationEvent(
        appName = "WhatsApp",
        title = "أحمد",
        text = "موعدنا الساعة 8",
        pkg = "com.whatsapp"
      )

      assertEquals(
        IslandActiveCard.NOTIFICATION,
        IslandStateManager.resolvePrimaryMiniCard(playingTrack, settings)
      )

      var mode by mutableStateOf(CapsuleMode.MINI)
      composeTestRule.setContent {
        MyApplicationTheme(darkTheme = true, customSettings = settings) {
          DynamicCapsuleView(
            trackInfo = playingTrack,
            settings = settings,
            mode = mode,
            onModeChange = { mode = it }
          )
        }
      }
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithText("WhatsApp: أحمد", useUnmergedTree = true).assertIsDisplayed()

      mode = CapsuleMode.EXPANDED
      composeTestRule.mainClock.advanceTimeBy(300L)
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithText("أحمد", useUnmergedTree = true).assertIsDisplayed()
      composeTestRule.onNodeWithText("موعدنا الساعة 8", useUnmergedTree = true).assertIsDisplayed()
    } finally {
      MediaSessionHolder.updateTrackInfo(null)
      IslandStateManager.clearAllTransientStates()
      settingsManager.importAllSettings(backup)
    }
  }

  @Test
  fun `music app morph ignores own overlay window events and works with OEM recents and POCO launcher`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val settingsManager = CapsuleSettingsManager.getInstance(context)
    val backup = settingsManager.settings.value

    try {
      IslandStateManager.resetAppMorphTrackingForTesting()
      val settings = CapsuleSettings(
        serviceEnabled = true,
        enableAppMorphAnimation = true
      )
      settingsManager.importAllSettings(settings)

      val playingSpotify = MediaTrackInfo(
        title = "Ocean Breeze",
        artist = "Wave",
        durationMs = 200_000L,
        currentPositionMs = 15_000L,
        isPlaying = true,
        packageName = "com.spotify.music"
      )
      MediaSessionHolder.updateTrackInfo(playingSpotify)

      // 1. User opens Spotify
      IslandStateManager.onAccessibilityWindowPackageChanged(
        context = context,
        packageName = "com.spotify.music",
        windowClassName = "com.spotify.music.MainActivity"
      )

      // 2. Dynamic Capsule's own overlay window fires accessibility window change (ComposeView / FrameLayout / null) -> MUST be ignored!
      assertTrue(
        IslandStateManager.isOwnOverlayAccessibilityWindow(
          pkg = context.packageName,
          ownPackageName = context.packageName,
          windowClassName = "androidx.compose.ui.platform.ComposeView"
        )
      )
      assertFalse(
        IslandStateManager.isOwnOverlayAccessibilityWindow(
          pkg = context.packageName,
          ownPackageName = context.packageName,
          windowClassName = "com.example.MainActivity"
        )
      )
      IslandStateManager.onAccessibilityWindowPackageChanged(
        context = context,
        packageName = context.packageName,
        windowClassName = "android.widget.FrameLayout"
      )

      // 3. Transient MIUI recents / gesture window fires -> ignored
      IslandStateManager.onAccessibilityWindowPackageChanged(
        context = context,
        packageName = "com.miui.home.recents",
        windowClassName = "com.miui.home.recents.RecentsActivity"
      )

      // 4. User reaches POCO / Xiaomi Home Launcher -> Music App Morph triggers!
      IslandStateManager.onAccessibilityWindowPackageChanged(
        context = context,
        packageName = "com.mi.android.globallauncher",
        windowClassName = "com.miui.home.launcher.Launcher"
      )

      val morph = IslandStateManager.appMorphState.value
      assertNotNull("Expected Music App Morph after returning Home even when capsule overlay emitted window events", morph)
      assertEquals("com.spotify.music", morph!!.sourcePackage)
      assertEquals("Ocean Breeze", morph.trackTitle)
    } finally {
      MediaSessionHolder.updateTrackInfo(null)
      IslandStateManager.resetAppMorphTrackingForTesting()
      settingsManager.importAllSettings(backup)
    }
  }

  @Test
  fun `paused media session is retained by listener selector and keeps capsule resumable`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val settingsManager = CapsuleSettingsManager.getInstance(context)
    val backup = settingsManager.settings.value

    val session = android.media.session.MediaSession(context, "test_music_session")
    try {
      val metadata = android.media.MediaMetadata.Builder()
        .putString(android.media.MediaMetadata.METADATA_KEY_TITLE, "Midnight City")
        .putString(android.media.MediaMetadata.METADATA_KEY_ARTIST, "M83")
        .putLong(android.media.MediaMetadata.METADATA_KEY_DURATION, 240_000L)
        .build()
      val pausedState = android.media.session.PlaybackState.Builder()
        .setState(android.media.session.PlaybackState.STATE_PAUSED, 42_000L, 1.0f)
        .setActions(
          android.media.session.PlaybackState.ACTION_PLAY or
            android.media.session.PlaybackState.ACTION_PAUSE or
            android.media.session.PlaybackState.ACTION_PLAY_PAUSE or
            android.media.session.PlaybackState.ACTION_SKIP_TO_NEXT
        )
        .build()
      session.setMetadata(metadata)
      session.setPlaybackState(pausedState)
      session.isActive = true
      val controller = session.controller
      val shadowCtrl = org.robolectric.Shadows.shadowOf(controller)
      shadowCtrl.setMetadata(metadata)
      shadowCtrl.setPlaybackState(pausedState)

      // 1. Even when currentController is paused, selectPreferredController MUST keep it alive!
      val retainedCurrent = com.example.media.MusicNotificationListenerService.selectPreferredController(
        controllers = listOf(controller),
        currentController = controller,
        lastActiveMediaPackage = controller.packageName ?: context.packageName,
        cachedTrack = null
      )
      assertNotNull("Paused active controller must not be discarded", retainedCurrent)

      // 2. Even without currentController reference (fresh refresh), a paused session with valid metadata & PLAY action is selected
      val selectedPaused = com.example.media.MusicNotificationListenerService.selectPreferredController(
        controllers = listOf(controller),
        currentController = null,
        lastActiveMediaPackage = controller.packageName ?: context.packageName,
        cachedTrack = null
      )
      assertNotNull("Controllable paused controller with track metadata should be selected", selectedPaused)

      // 3. When session actually stops/clears, controller is released cleanly
      val stoppedState = android.media.session.PlaybackState.Builder()
        .setState(android.media.session.PlaybackState.STATE_STOPPED, 0L, 0f)
        .build()
      session.setPlaybackState(stoppedState)
      shadowCtrl.setPlaybackState(stoppedState)
      val stopped = com.example.media.MusicNotificationListenerService.selectPreferredController(
        controllers = listOf(controller),
        currentController = controller,
        lastActiveMediaPackage = controller.packageName ?: context.packageName,
        cachedTrack = null
      )
      assertNull("Stopped controller should clear cleanly", stopped)

      // 4. Capsule UI & state keep paused music active and resumable in both Mini and Expanded modes
      val settings = CapsuleSettings(serviceEnabled = true, showWhenIdle = false)
      settingsManager.importAllSettings(settings)
      val pausedTrack = MediaTrackInfo(
        title = "Midnight City",
        artist = "M83",
        durationMs = 240_000L,
        currentPositionMs = 42_000L,
        isPlaying = false,
        packageName = "com.spotify.music"
      )
      MediaSessionHolder.updateTrackInfo(pausedTrack)

      assertTrue(IslandStateManager.hasRenderableActivity(pausedTrack, settings))
      assertEquals(
        IslandActiveCard.MUSIC,
        IslandStateManager.resolvePrimaryMiniCard(pausedTrack, settings)
      )

      var mode by mutableStateOf(CapsuleMode.EXPANDED)
      var playClickedCount = 0
      composeTestRule.setContent {
        MyApplicationTheme(darkTheme = true, customSettings = settings) {
          DynamicCapsuleView(
            trackInfo = pausedTrack,
            settings = settings,
            mode = mode,
            onModeChange = { mode = it },
            onPlayPauseClick = { playClickedCount++ }
          )
        }
      }
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithText("Midnight City", useUnmergedTree = true).assertIsDisplayed()
      composeTestRule.onNodeWithTag("play_pause_button", useUnmergedTree = true).performClick()
      composeTestRule.waitForIdle()
      assertEquals(1, playClickedCount)

      mode = CapsuleMode.MINI
      composeTestRule.mainClock.advanceTimeBy(300L)
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithText("Midnight City", useUnmergedTree = true).assertIsDisplayed()
    } finally {
      session.release()
      MediaSessionHolder.updateTrackInfo(null)
      IslandStateManager.clearAllTransientStates()
      settingsManager.importAllSettings(backup)
    }
  }

  @Test
  fun `music app morph triggers reliably across multiple enter and exit cycles`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val settingsManager = CapsuleSettingsManager.getInstance(context)
    val backup = settingsManager.settings.value

    try {
      IslandStateManager.resetAppMorphTrackingForTesting()
      val settings = CapsuleSettings(
        serviceEnabled = true,
        enableAppMorphAnimation = true
      )
      settingsManager.importAllSettings(settings)

      val playingSpotify = MediaTrackInfo(
        title = "Repeat Suction",
        artist = "Artist",
        durationMs = 180_000L,
        currentPositionMs = 20_000L,
        isPlaying = true,
        packageName = "com.spotify.music"
      )
      MediaSessionHolder.updateTrackInfo(playingSpotify)

      // Run 3 consecutive Enter Spotify -> Exit to Home cycles (simulating Accessibility events + overlay window noise)
      var prevSeq = 0L
      for (cycle in 1..3) {
        IslandStateManager.onAccessibilityWindowPackageChanged(
          context = context,
          packageName = "com.spotify.music",
          windowClassName = "com.spotify.music.MainActivity"
        )
        // Own overlay / system UI transient window events must not disrupt pending music morph
        IslandStateManager.onAccessibilityWindowPackageChanged(
          context = context,
          packageName = context.packageName,
          windowClassName = "androidx.compose.ui.platform.ComposeView"
        )
        IslandStateManager.onAccessibilityWindowPackageChanged(
          context = context,
          packageName = "com.miui.freeform",
          windowClassName = "com.miui.freeform.FreeformWindow"
        )

        Thread.sleep(5L)
        // Advance past 1600ms debounce via handleForegroundWindowChanged-compatible spacing or direct timestamped transition
        val launchers = setOf("com.miui.home", "com.android.launcher3")
        val cycleBaseMs = 50_000L + cycle * 5_000L
        IslandStateManager.handleForegroundWindowChanged(
          packageName = "com.spotify.music",
          launcherPackages = launchers,
          ownPackageName = context.packageName,
          trackInfo = playingSpotify,
          settings = settings,
          appDisplayName = "Spotify",
          nowMs = cycleBaseMs
        )
        val triggered = IslandStateManager.handleForegroundWindowChanged(
          packageName = "com.miui.home",
          launcherPackages = launchers,
          ownPackageName = context.packageName,
          trackInfo = playingSpotify,
          settings = settings,
          appDisplayName = "Spotify",
          nowMs = cycleBaseMs + 600L
        )
        assertTrue("Expected morph to trigger on cycle #$cycle", triggered)
        val morph = IslandStateManager.appMorphState.value
        assertNotNull("Expected morphState on cycle #$cycle", morph)
        assertTrue("Morph seq should advance on cycle #$cycle", morph!!.seq > prevSeq)
        prevSeq = morph.seq
        IslandStateManager.clearAppMorphAnimation(morph.seq)
        assertNull(IslandStateManager.appMorphState.value)
      }
    } finally {
      MediaSessionHolder.updateTrackInfo(null)
      IslandStateManager.resetAppMorphTrackingForTesting()
      settingsManager.importAllSettings(backup)
    }
  }

  @Test
  fun `tilt gyro specular skips missing gyroscope and safely ignores zero size or NaN inputs`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as android.hardware.SensorManager
    val shadowSensorManager = org.robolectric.Shadows.shadowOf(sensorManager)

    // 1. Device without hardware gyroscope -> hasGyroscopeSensor returns false cleanly
    sensorManager.getDefaultSensor(android.hardware.Sensor.TYPE_GYROSCOPE)?.let { existing ->
      shadowSensorManager.removeSensor(existing)
    }
    assertFalse(hasGyroscopeSensor(context))

    // 2. Device with hardware gyroscope -> hasGyroscopeSensor returns true, then false once removed
    val gyroSensor = org.robolectric.shadows.ShadowSensor.newInstance(android.hardware.Sensor.TYPE_GYROSCOPE)
    shadowSensorManager.addSensor(gyroSensor)
    assertTrue(hasGyroscopeSensor(context))
    shadowSensorManager.removeSensor(gyroSensor)
    assertFalse(hasGyroscopeSensor(context))

    // 3. computeTiltNormalizedOffset handles NaN / Infinite inputs safely
    assertEquals(
      Offset.Zero,
      computeTiltNormalizedOffset(Float.NaN, 0.2f)
    )
    assertEquals(
      Offset.Zero,
      computeTiltNormalizedOffset(0.2f, Float.POSITIVE_INFINITY)
    )
    assertEquals(
      Offset.Zero,
      computeTiltNormalizedOffset(0.2f, 0.2f, maxTiltRad = Float.NaN)
    )

    // 4. drawTiltGyroSpecular guards zero-sized canvas, non-finite tilt, and non-finite alpha without throwing
    composeTestRule.setContent {
      androidx.compose.foundation.Canvas(modifier = Modifier.width(0.dp)) {
        drawTiltGyroSpecular(
          tilt = Offset(0.5f, 0.5f),
          accentColor = androidx.compose.ui.graphics.Color.Cyan,
          capsuleAlpha = 1f,
          isExpanded = false
        )
      }
      androidx.compose.foundation.Canvas(
        modifier = Modifier
          .width(120.dp)
          .height(48.dp)
      ) {
        drawTiltGyroSpecular(
          tilt = Offset(Float.NaN, 0.3f),
          accentColor = androidx.compose.ui.graphics.Color.Cyan,
          capsuleAlpha = 1f,
          isExpanded = true
        )
        drawTiltGyroSpecular(
          tilt = Offset(0.3f, 0.3f),
          accentColor = androidx.compose.ui.graphics.Color.Cyan,
          capsuleAlpha = Float.NaN,
          isExpanded = false
        )
      }
    }
    composeTestRule.waitForIdle()
  }
}
