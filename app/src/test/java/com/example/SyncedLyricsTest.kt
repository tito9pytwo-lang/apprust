package com.example

import android.content.Context
import android.os.SystemClock
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.CapsuleBackupManager
import com.example.data.CapsuleSettings
import com.example.data.CapsuleSettingsManager
import com.example.media.LrclibTrackResponse
import com.example.media.LyricLine
import com.example.media.LyricsRepository
import com.example.media.LyricsResult
import com.example.media.MediaTrackInfo
import com.example.media.MusicNotificationListenerService
import com.example.media.SyncedLyricsManager
import com.example.ui.capsule.CapsuleMode
import com.example.ui.capsule.DynamicCapsuleView
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SyncedLyricsTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Before
  fun setUp() {
    SyncedLyricsManager.resetForTesting()
  }

  @After
  fun tearDown() {
    SyncedLyricsManager.resetForTesting()
  }

  @Test
  fun parseLrc_handlesFormatsMultiTimestampsHeadersAndSorting() {
    val lrc = """
      [ar:Test Artist]
      [ti:Test Song]
      [al:Test Album]
      [offset:500]
      [00:10.00]Line ten
      [00:02.50][00:20.123]Repeated line
      [00:05]No millis line
      [00:08.2]Single decimal
      [00:15.00]   
    """.trimIndent()

    val lines = LyricsRepository.parseLrc(lrc)
    assertEquals(5, lines.size)
    assertEquals(LyricLine(3_000L, "Repeated line"), lines[0])
    assertEquals(LyricLine(5_500L, "No millis line"), lines[1])
    assertEquals(LyricLine(8_700L, "Single decimal"), lines[2])
    assertEquals(LyricLine(10_500L, "Line ten"), lines[3])
    assertEquals(LyricLine(20_623L, "Repeated line"), lines[4])
  }

  @Test
  fun cleanMetadataForSearch_stripsVideoRemasterFeatAndTopicNoise() {
    assertEquals("Blinding Lights", LyricsRepository.cleanTitleForSearch("Blinding Lights (Official Video)"))
    assertEquals("Save Your Tears", LyricsRepository.cleanTitleForSearch("Save Your Tears - Remastered 2020"))
    assertEquals("Stay", LyricsRepository.cleanTitleForSearch("Stay (feat. Justin Bieber) [Lyrics]"))
    assertEquals("تملي معاك", LyricsRepository.cleanTitleForSearch("تملي معاك (فيديو كليب حصري) | كلمات"))
    assertEquals("The Weeknd", LyricsRepository.cleanArtistForSearch("The Weeknd - Topic"))
    assertEquals("Drake", LyricsRepository.cleanArtistForSearch("Drake, Future & Metro Boomin"))
    assertEquals("Amr Diab" to "Tamally Maak", LyricsRepository.splitArtistAndTitleIfCombined("Amr Diab - Tamally Maak (Official Audio)", "Unknown Artist"))
  }

  @Test
  fun scoreCandidate_matchesArabicNormalizationAndDurationTolerance() {
    val arabicMatch = LrclibTrackResponse(
      trackName = "أنت عمري",
      artistName = "ام كلثوم",
      duration = 212.0,
      syncedLyrics = "[00:01.00]يا ليل"
    )
    val score = LyricsRepository.scoreCandidate(
      item = arabicMatch,
      targetTitle = "انت عمري",
      targetArtist = "أم كلثوم",
      targetDurationSec = 208L,
      requireSynced = true
    )
    assertTrue("Expected strong Arabic match score, got $score", score > 0.75)

    val unrelated = LrclibTrackResponse(
      trackName = "Totally Different Song",
      artistName = "Random Singer",
      duration = 208.0,
      syncedLyrics = "[00:01.00]nope"
    )
    assertTrue(
      LyricsRepository.scoreCandidate(unrelated, "انت عمري", "أم كلثوم", 208L, requireSynced = true) < 0.0
    )

    // Unrelated English song with identical English title must be rejected
    val wrongEnglishSong = LrclibTrackResponse(
      trackName = "Habibi",
      artistName = "Random English Pop Star",
      duration = 200.0,
      syncedLyrics = "[00:01.00]baby come with me tonight"
    )
    assertTrue(
      LyricsRepository.scoreCandidate(wrongEnglishSong, "Habibi", "Mohamed Ramadan", 200L, requireSynced = true) < 0.0
    )

    // Original Arabic lyrics beat an English translation/version for the same artist & title
    val arabicOriginal = LrclibTrackResponse(
      trackName = "Habibi",
      artistName = "Mohamed Ramadan",
      duration = 200.0,
      syncedLyrics = "[00:01.00]يا حبيبي انت قلبي"
    )
    val englishTranslation = LrclibTrackResponse(
      trackName = "Habibi (English Version)",
      artistName = "Mohamed Ramadan",
      duration = 200.0,
      syncedLyrics = "[00:01.00]my love you are my heart"
    )
    val origScore = LyricsRepository.scoreCandidate(arabicOriginal, "Habibi", "Mohamed Ramadan", 200L, requireSynced = true)
    val transScore = LyricsRepository.scoreCandidate(englishTranslation, "Habibi", "Mohamed Ramadan", 200L, requireSynced = true)
    assertTrue("Original Arabic ($origScore) must beat English translation ($transScore)", origScore > transScore)
  }

  @Test
  fun findActiveLine_returnsExpectedLineAndHandlesSeekForwardBackward() {
    val lines = listOf(
      LyricLine(1_000L, "First"),
      LyricLine(5_000L, "Second"),
      LyricLine(10_000L, "Third")
    )

    assertEquals(-1, SyncedLyricsManager.findActiveLineIndex(lines, 500L))
    assertEquals(0, SyncedLyricsManager.findActiveLineIndex(lines, 1_000L))
    assertEquals(0, SyncedLyricsManager.findActiveLineIndex(lines, 4_999L))
    assertEquals(1, SyncedLyricsManager.findActiveLineIndex(lines, 5_000L))
    assertEquals(2, SyncedLyricsManager.findActiveLineIndex(lines, 12_500L))
    assertEquals(-1, SyncedLyricsManager.findActiveLineIndex(emptyList(), 2_000L))

    assertNull(SyncedLyricsManager.findActiveLine(lines, 500L))
    assertEquals("First", SyncedLyricsManager.findActiveLine(lines, 1_000L))
    assertEquals("First", SyncedLyricsManager.findActiveLine(lines, 4_999L))
    assertEquals("Second", SyncedLyricsManager.findActiveLine(lines, 5_000L))
    assertEquals("Third", SyncedLyricsManager.findActiveLine(lines, 12_500L))
    assertEquals("First", SyncedLyricsManager.findActiveLine(lines, 2_200L))
  }

  @Test
  fun fetchSyncedLyrics_cachesHitsAndNegativeResultsAndHandlesErrorsGracefully() = runTest {
    var callCount = 0
    LyricsRepository.customFetcher = { artist, title, _ ->
      callCount++
      when {
        artist == "Hit" -> listOf(LyricLine(1_000L, "Hello $title"))
        artist == "Missing" -> emptyList()
        else -> throw RuntimeException("Simulated network failure")
      }
    }

    val first = LyricsRepository.fetchSyncedLyrics("Hit", "Song", 180_000L)
    val second = LyricsRepository.fetchSyncedLyrics("  hit ", "SONG", 180_000L)
    assertEquals(1, callCount)
    assertEquals(first, second)
    assertEquals("Hello Song", first.first().text)

    val missing1 = LyricsRepository.fetchSyncedLyrics("Missing", "Track", 120_000L)
    val missing2 = LyricsRepository.fetchSyncedLyrics("Missing", "Track", 120_000L)
    assertTrue(missing1.isEmpty())
    assertTrue(missing2.isEmpty())
    assertEquals(2, callCount)

    // Unknown placeholders should not hit network
    val unknown = LyricsRepository.fetchSyncedLyrics("Unknown Artist", "Unknown Track", 100_000L)
    assertTrue(unknown.isEmpty())
    assertEquals(2, callCount)

    // Errors return emptyList without crashing
    val errored = LyricsRepository.fetchSyncedLyrics("Broken", "Track", 120_000L)
    assertTrue(errored.isEmpty())
    assertEquals(3, callCount)
  }

  @Test
  fun negativeCacheExpiresAfterTtl_andTransientUnknownDoesNotWipeLyrics() = runTest {
    var fakeNowMs = 1_000_000L
    var calls = 0
    LyricsRepository.clockMsProvider = { fakeNowMs }
    LyricsRepository.customResultFetcher = { _, _, _ ->
      calls++
      if (calls == 1) LyricsResult.EMPTY else LyricsResult(listOf(LyricLine(0L, "Found after retry")), isSynced = true)
    }

    assertTrue(LyricsRepository.fetchLyricsResult("Artist", "Song", 120_000L).isEmpty)
    assertTrue(LyricsRepository.fetchLyricsResult("Artist", "Song", 120_000L).isEmpty)
    assertEquals(1, calls)

    // After 6 minutes, negative cache expires and retries automatically
    fakeNowMs += 6 * 60_000L
    val retried = LyricsRepository.fetchLyricsResult("Artist", "Song", 120_000L)
    assertEquals(2, calls)
    assertEquals("Found after retry", retried.lines.first().text)

    // Verify SyncedLyricsManager keeps loaded lyrics on seek & transient Unknown Track flicker
    val testDispatcher = StandardTestDispatcher(testScheduler)
    SyncedLyricsManager.configureForTesting(testDispatcher)
    val track = MediaTrackInfo(
      title = "Song",
      artist = "Artist",
      album = "Album",
      durationMs = 120_000L,
      currentPositionMs = 0L,
      isPlaying = true,
      packageName = "com.spotify.music",
      appName = "Spotify",
      lastUpdateTime = SystemClock.elapsedRealtime()
    )
    SyncedLyricsManager.setCapsuleConsumerActive("flicker_test", true)
    SyncedLyricsManager.onTrackUpdated(track)
    runCurrent()
    assertEquals(1, SyncedLyricsManager.lyricsLines.value.size)

    // Transient Unknown Track from same player must NOT wipe loaded lyrics
    SyncedLyricsManager.onTrackUpdated(track.copy(title = "Unknown Track", artist = "Unknown Artist"))
    assertEquals(1, SyncedLyricsManager.lyricsLines.value.size)
    assertEquals("Found after retry", SyncedLyricsManager.currentLyricLine.value)

    // Seeking must keep lyrics intact
    SyncedLyricsManager.onSeekPositionChanged(45_000L, SystemClock.elapsedRealtime())
    assertEquals(1, SyncedLyricsManager.lyricsLines.value.size)
    assertEquals("Found after retry", SyncedLyricsManager.currentLyricLine.value)

    // STATE_BUFFERING must remain retained so seeking never kills active session
    assertTrue(MusicNotificationListenerService.isLivePlaybackState(android.media.session.PlaybackState.STATE_BUFFERING))
  }

  @Test
  fun plainLyricsFallback_populatesPanelLinesWithoutRunningSyncLoop() = runTest {
    val testDispatcher = StandardTestDispatcher(testScheduler)
    SyncedLyricsManager.configureForTesting(testDispatcher)
    LyricsRepository.customResultFetcher = { _, _, _ ->
      LyricsResult(LyricsRepository.parsePlainLyrics("Line one\nLine two"), isSynced = false)
    }

    val track = MediaTrackInfo(
      title = "Plain Song",
      artist = "Plain Artist",
      album = "Album",
      durationMs = 150_000L,
      currentPositionMs = 5_000L,
      isPlaying = true,
      packageName = "com.spotify.music",
      appName = "Spotify",
      lastUpdateTime = SystemClock.elapsedRealtime()
    )
    SyncedLyricsManager.setCapsuleConsumerActive("plain_test", true)
    SyncedLyricsManager.onTrackUpdated(track)
    runCurrent()

    assertEquals(2, SyncedLyricsManager.lyricsLines.value.size)
    assertFalse(SyncedLyricsManager.isSynced.value)
    assertFalse(SyncedLyricsManager.hasSyncedLyrics.value)
    assertNull(SyncedLyricsManager.currentLyricLine.value)
    assertFalse(SyncedLyricsManager.isSyncLoopRunning)
  }

  @Test
  fun syncEngine_startsOnPlayingStopsOnPauseStopToggleOffAndConsumerClose() = runTest {
    val testDispatcher = StandardTestDispatcher(testScheduler)
    SyncedLyricsManager.configureForTesting(testDispatcher)

    LyricsRepository.customFetcher = { _, _, _ ->
      listOf(
        LyricLine(0L, "Intro line"),
        LyricLine(3_000L, "Verse line"),
        LyricLine(8_000L, "Chorus line")
      )
    }

    val now = SystemClock.elapsedRealtime()
    val playingTrack = MediaTrackInfo(
      title = "Starlight",
      artist = "Muse",
      album = "Black Holes",
      durationMs = 240_000L,
      currentPositionMs = 2_800L,
      isPlaying = true,
      packageName = "com.spotify.music",
      appName = "Spotify",
      lastUpdateTime = now
    )

    SyncedLyricsManager.setCapsuleConsumerActive("test_consumer", true)
    SyncedLyricsManager.onTrackUpdated(playingTrack)
    runCurrent()

    assertTrue(SyncedLyricsManager.hasSyncedLyrics.value)
    assertEquals("Intro line", SyncedLyricsManager.currentLyricLine.value)
    assertEquals(0, SyncedLyricsManager.currentLineIndex.value)
    assertTrue(SyncedLyricsManager.isSyncLoopRunning)

    // Immediate seek updates line and index right away without waiting
    SyncedLyricsManager.onSeekPositionChanged(8_500L, SystemClock.elapsedRealtime())
    assertEquals("Chorus line", SyncedLyricsManager.currentLyricLine.value)
    assertEquals(2, SyncedLyricsManager.currentLineIndex.value)

    // Seek back to verse
    SyncedLyricsManager.onSeekPositionChanged(3_500L, SystemClock.elapsedRealtime())
    assertEquals("Verse line", SyncedLyricsManager.currentLyricLine.value)
    assertEquals(1, SyncedLyricsManager.currentLineIndex.value)

    // Auto-hide stops loop immediately & clears active line until cleared
    SyncedLyricsManager.setAutoHidden("lock", true)
    assertTrue(SyncedLyricsManager.isAutoHidden.value)
    assertFalse(SyncedLyricsManager.isSyncLoopRunning)
    assertNull(SyncedLyricsManager.currentLyricLine.value)

    // Adding second reason keeps auto-hidden even after first clears
    SyncedLyricsManager.setAutoHidden("landscape", true)
    SyncedLyricsManager.setAutoHidden("lock", false)
    assertTrue(SyncedLyricsManager.isAutoHidden.value)
    assertFalse(SyncedLyricsManager.isSyncLoopRunning)

    // Clearing final reason resumes loop and restores line & index
    SyncedLyricsManager.setAutoHidden("landscape", false)
    runCurrent()
    assertFalse(SyncedLyricsManager.isAutoHidden.value)
    assertTrue(SyncedLyricsManager.isSyncLoopRunning)
    assertEquals("Verse line", SyncedLyricsManager.currentLyricLine.value)
    assertEquals(1, SyncedLyricsManager.currentLineIndex.value)

    // Pause stops loop immediately
    SyncedLyricsManager.onTrackUpdated(playingTrack.copy(isPlaying = false, currentPositionMs = 3_500L))
    advanceTimeBy(1_000L)
    assertFalse(SyncedLyricsManager.isSyncLoopRunning)

    // Resume restarts loop
    SyncedLyricsManager.onTrackUpdated(playingTrack.copy(isPlaying = true, currentPositionMs = 3_500L))
    runCurrent()
    assertTrue(SyncedLyricsManager.isSyncLoopRunning)

    // Toggle off stops loop & clears current lyric
    SyncedLyricsManager.setFeatureEnabled(false)
    assertFalse(SyncedLyricsManager.isSyncLoopRunning)
    assertNull(SyncedLyricsManager.currentLyricLine.value)

    // Toggle back on resumes loop
    SyncedLyricsManager.setFeatureEnabled(true)
    runCurrent()
    assertTrue(SyncedLyricsManager.isSyncLoopRunning)

    // Closing/collapsing capsule stops loop immediately
    SyncedLyricsManager.setCapsuleConsumerActive("test_consumer", false)
    assertFalse(SyncedLyricsManager.isSyncLoopRunning)

    // Reopen then stop playback clears everything
    SyncedLyricsManager.setCapsuleConsumerActive("test_consumer", true)
    runCurrent()
    assertTrue(SyncedLyricsManager.isSyncLoopRunning)
    SyncedLyricsManager.onTrackUpdated(null)
    assertFalse(SyncedLyricsManager.isSyncLoopRunning)
    assertNull(SyncedLyricsManager.currentLyricLine.value)
    assertFalse(SyncedLyricsManager.hasSyncedLyrics.value)
  }

  @Test
  fun settingsAndBackup_defaultEnabledAndRoundTrip() {
    val context: Context = ApplicationProvider.getApplicationContext()
    val mgr = CapsuleSettingsManager.getInstance(context)
    assertTrue(CapsuleSettings().enableSyncedLyrics)
    assertTrue(CapsuleSettings().autoHideLyricsInGamesOrLock)

    mgr.toggleFeature(CapsuleSettingsManager.KEY_SYNCED_LYRICS, false)
    mgr.toggleFeature(CapsuleSettingsManager.KEY_AUTO_HIDE_LYRICS_GAMES_LOCK, false)
    assertFalse(mgr.settings.value.enableSyncedLyrics)
    assertFalse(mgr.settings.value.autoHideLyricsInGamesOrLock)

    val json = CapsuleBackupManager.exportToJsonString(mgr.settings.value)
    val parsed = CapsuleBackupManager.parseAndValidateBackupJson(json, fallback = CapsuleSettings()).getOrThrow()
    assertFalse(parsed.settings.enableSyncedLyrics)
    assertFalse(parsed.settings.autoHideLyricsInGamesOrLock)

    // Restore back to default true
    mgr.toggleFeature(CapsuleSettingsManager.KEY_SYNCED_LYRICS, true)
    mgr.toggleFeature(CapsuleSettingsManager.KEY_AUTO_HIDE_LYRICS_GAMES_LOCK, true)
    assertTrue(mgr.settings.value.enableSyncedLyrics)
    assertTrue(mgr.settings.value.autoHideLyricsInGamesOrLock)
  }

  @Test
  fun dynamicCapsuleView_fallsBackToArtistWhenNoLyrics() {
    val track = MediaTrackInfo(
      title = "Fallback Song",
      artist = "Fallback Artist",
      album = "Album",
      durationMs = 180_000L,
      currentPositionMs = 10_000L,
      isPlaying = false,
      packageName = "com.google.android.apps.youtube.music",
      appName = "YouTube Music",
      lastUpdateTime = SystemClock.elapsedRealtime()
    )

    composeTestRule.setContent {
      MyApplicationTheme(darkTheme = true) {
        DynamicCapsuleView(
          trackInfo = track,
          settings = CapsuleSettings(enableSyncedLyrics = true),
          mode = CapsuleMode.EXPANDED,
          onModeChange = {}
        )
      }
    }

    composeTestRule.onNodeWithText("Fallback Song").assertIsDisplayed()
    composeTestRule.onNodeWithText("Fallback Artist").assertIsDisplayed()
    composeTestRule.onNodeWithTag("capsule_synced_lyric_text").assertDoesNotExist()
  }

  @Test
  fun dynamicCapsuleView_opensAndClosesInteractiveLyricsSheet() {
    LyricsRepository.customFetcher = { _, _, _ ->
      listOf(
        LyricLine(0L, "Past lyric line"),
        LyricLine(5_000L, "Current lyric line"),
        LyricLine(10_000L, "Upcoming lyric line"),
        LyricLine(15_000L, "Fourth lyric line"),
        LyricLine(20_000L, "Fifth lyric line"),
        LyricLine(25_000L, "Sixth lyric line"),
        LyricLine(30_000L, "Seventh lyric line"),
        LyricLine(35_000L, "Eighth lyric line")
      )
    }

    val track = MediaTrackInfo(
      title = "Karaoke Song",
      artist = "Karaoke Artist",
      album = "Album",
      durationMs = 180_000L,
      currentPositionMs = 6_000L,
      isPlaying = false,
      packageName = "com.spotify.music",
      appName = "Spotify",
      lastUpdateTime = SystemClock.elapsedRealtime()
    )

    var dismissCount = 0
    SyncedLyricsManager.setCapsuleConsumerActive("compose_test", true)
    SyncedLyricsManager.onTrackUpdated(track)

    composeTestRule.setContent {
      MyApplicationTheme(darkTheme = true) {
        DynamicCapsuleView(
          trackInfo = track,
          settings = CapsuleSettings(enableSyncedLyrics = true, autoHideLyricsInGamesOrLock = true),
          mode = CapsuleMode.EXPANDED,
          onModeChange = {},
          onDismissToNotification = { dismissCount++ }
        )
      }
    }

    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      SyncedLyricsManager.hasSyncedLyrics.value
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("music_lyrics_button").assertIsDisplayed().performClick()
    composeTestRule.mainClock.advanceTimeBy(450L)
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("lyrics_sheet_panel", useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithTag("lyric_line_item_0").assertIsDisplayed().assertTextContains("Past lyric line")
    composeTestRule.onNodeWithTag("lyric_line_item_1").assertIsDisplayed().assertTextContains("Current lyric line")
    composeTestRule.onNodeWithTag("lyric_line_item_2").assertIsDisplayed().assertTextContains("Upcoming lyric line")

    // Dragging UP inside the lyrics sheet must scroll lyrics, NEVER dismiss the capsule
    composeTestRule.onNodeWithTag("lyrics_sheet_panel", useUnmergedTree = true).performTouchInput {
      down(center)
      moveBy(Offset(0f, -90f), delayMillis = 16L)
      up()
    }
    composeTestRule.mainClock.advanceTimeBy(300L)
    composeTestRule.waitForIdle()
    assertEquals(0, dismissCount)
    composeTestRule.onNodeWithTag("lyrics_sheet_panel", useUnmergedTree = true).assertIsDisplayed()

    // Close lyrics sheet and reopen it — lines MUST remain visible
    composeTestRule.onNodeWithTag("lyrics_sheet_close_button").assertIsDisplayed().performClick()
    composeTestRule.mainClock.advanceTimeBy(450L)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("lyrics_sheet_panel", useUnmergedTree = true).assertDoesNotExist()

    composeTestRule.onNodeWithTag("music_lyrics_button").assertIsDisplayed().performClick()
    composeTestRule.mainClock.advanceTimeBy(450L)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("lyrics_sheet_panel", useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithTag("lyric_line_item_1").assertIsDisplayed().assertTextContains("Current lyric line")
  }
}
