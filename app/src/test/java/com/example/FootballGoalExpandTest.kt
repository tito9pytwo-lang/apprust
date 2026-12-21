package com.example

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.CapsuleSettingsManager
import com.example.island.FootballEventType
import com.example.island.IslandActiveCard
import com.example.island.IslandStateManager
import com.example.ui.capsule.CapsuleMode
import com.example.ui.capsule.DynamicCapsuleView
import com.example.ui.capsule.clampCanvasParticleOffset
import com.example.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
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
class FootballGoalExpandTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Before
  fun setUp() {
    IslandStateManager.clearAllTransientStates()
  }

  @Test
  fun `clampCanvasParticleOffset returns null on zero or collapsed bounds and clamps valid bounds`() {
    assertNull(clampCanvasParticleOffset(10f, 10f, width = 0f, height = 0f, padX = 6f, padY = 6f))
    assertNull(clampCanvasParticleOffset(10f, 10f, width = 200f, height = 0f, padX = 6f, padY = 6f))
    assertNull(clampCanvasParticleOffset(10f, 10f, width = 12f, height = 100f, padX = 6f, padY = 6f))
    assertNull(clampCanvasParticleOffset(10f, 10f, width = 100f, height = 12f, padX = 6f, padY = 6f))

    val clamped = clampCanvasParticleOffset(-50f, 500f, width = 200f, height = 100f, padX = 6f, padY = 6f)
    assertEquals(Offset(6f, 94f), clamped)
  }

  @Test
  fun `goal celebration preview preserves preview hold and survives ensureFootballFresh`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val settingsManager = CapsuleSettingsManager.getInstance(context)
    val backup = settingsManager.settings.value

    try {
      IslandStateManager.triggerGoalCelebrationPreview(context)
      val stateBefore = IslandStateManager.footballState.value
      assertTrue(stateBefore.isLoaded)
      assertTrue(stateBefore.isAlertActive)
      assertTrue(stateBefore.lastUpdatedMs > 0L)
      assertTrue(IslandStateManager.hasActiveFootballPreviewHold())
      assertEquals(FootballEventType.GOAL, stateBefore.activeEvent?.type)
      assertEquals(IslandActiveCard.FOOTBALL, IslandStateManager.activeCard.value)

      // Expanding triggers ensureFootballFresh; active preview hold must NOT be overwritten
      IslandStateManager.ensureFootballFresh(context, maxAgeMs = 12_000L)
      val stateAfter = IslandStateManager.footballState.value
      assertNotNull(stateAfter.activeEvent)
      assertEquals(FootballEventType.GOAL, stateAfter.activeEvent?.type)
      assertTrue(stateAfter.matches.isNotEmpty())
      assertTrue(IslandStateManager.hasActiveFootballPreviewHold())
    } finally {
      IslandStateManager.clearAllTransientStates()
      settingsManager.importAllSettings(backup)
    }
  }

  @Test
  fun `tapping mini capsule during active goal animation expands to football view without crashing`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val settingsManager = CapsuleSettingsManager.getInstance(context)
    val backup = settingsManager.settings.value

    try {
      IslandStateManager.triggerGoalCelebrationPreview(context)
      val settings = settingsManager.settings.value
      var mode by mutableStateOf(CapsuleMode.MINI)

      composeTestRule.mainClock.autoAdvance = false
      composeTestRule.setContent {
        MyApplicationTheme(
          darkTheme = true,
          appThemeIndex = settings.appThemeIndex,
          customSettings = settings
        ) {
          DynamicCapsuleView(
            trackInfo = null,
            settings = settings,
            mode = mode,
            onModeChange = { mode = it }
          )
        }
      }

      // Advance through several mini goal-animation frames
      repeat(5) {
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.waitForIdle()
      }

      // Tap the mini capsule while goal animation is actively playing
      composeTestRule.onNodeWithTag("mini_capsule_surface").assertExists().performClick()
      assertEquals(CapsuleMode.EXPANDED, mode)

      // Advance frame-by-frame across the 40dp -> 334dp spring resize and goal FX rendering
      repeat(20) {
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.waitForIdle()
      }

      composeTestRule.onNodeWithTag("expanded_capsule_card").assertExists()
      composeTestRule.onNodeWithTag("expanded_football_view", useUnmergedTree = true).assertExists()
      composeTestRule.onNodeWithTag("football_event_banner", useUnmergedTree = true).assertExists()
    } finally {
      IslandStateManager.clearAllTransientStates()
      settingsManager.importAllSettings(backup)
    }
  }

  @Test
  fun `expanded music control buttons do not overlap inside capsule card`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val settingsManager = CapsuleSettingsManager.getInstance(context)
    val backup = settingsManager.settings.value

    try {
      val settings = settingsManager.settings.value
      var mode by mutableStateOf(CapsuleMode.MINI)
      val track = com.example.media.MediaTrackInfo(
        title = "Very Long Track Title For Layout Check",
        artist = "Artist Name",
        durationMs = 210_000L,
        currentPositionMs = 45_000L,
        isPlaying = true,
        packageName = "com.spotify.music"
      )

      composeTestRule.mainClock.autoAdvance = false
      composeTestRule.setContent {
        MyApplicationTheme(
          darkTheme = true,
          appThemeIndex = settings.appThemeIndex,
          customSettings = settings
        ) {
          DynamicCapsuleView(
            trackInfo = track,
            settings = settings,
            mode = mode,
            onModeChange = { mode = it }
          )
        }
      }

      composeTestRule.onNodeWithTag("mini_capsule_surface").assertExists().performClick()
      assertEquals(CapsuleMode.EXPANDED, mode)

      repeat(24) {
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.waitForIdle()
      }

      val cardRect = composeTestRule.onNodeWithTag("expanded_capsule_card").fetchSemanticsNode().boundsInRoot
      val tags = listOf(
        "repeat_track_button",
        "prev_track_button",
        "play_pause_button",
        "next_track_button",
        "favorite_track_button"
      )
      val rects = tags.map { tag ->
        tag to composeTestRule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
      }

      rects.forEach { (tag, rect) ->
        assertTrue("$tag width must be positive", rect.width > 0f)
        assertTrue("$tag height must be positive", rect.height > 0f)
        assertTrue("$tag must lie inside expanded card", rect.left >= cardRect.left - 1f && rect.right <= cardRect.right + 1f)
      }

      for (i in rects.indices) {
        for (j in i + 1 until rects.size) {
          val a = rects[i].second
          val b = rects[j].second
          val overlaps = a.left < b.right && a.right > b.left && a.top < b.bottom && a.bottom > b.top
          assertTrue("${rects[i].first} and ${rects[j].first} must not overlap", !overlaps)
        }
      }
    } finally {
      IslandStateManager.clearAllTransientStates()
      settingsManager.importAllSettings(backup)
    }
  }
}
