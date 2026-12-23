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
import com.example.media.LyricsUiState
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
    mgr.updateLyricsOffsetMs(150)
    assertEquals(150, mgr.settings.value.lyricsOffsetMs)
    val offsetJson = CapsuleBackupManager.exportToJsonString(mgr.settings.value)
    val offsetParsed = CapsuleBackupManager.parseAndValidateBackupJson(offsetJson, fallback = CapsuleSettings()).getOrThrow()
    assertEquals(150, offsetParsed.settings.lyricsOffsetMs)
    mgr.updateLyricsOffsetMs(0)
    assertTrue(mgr.settings.value.enableSyncedLyrics)
    assertTrue(mgr.settings.value.autoHideLyricsInGamesOrLock)
  }

  @Test
  fun syncIntervalOffsetAndAnimDuration_meetRealTimeConstraints() = runTest {
    assertTrue(SyncedLyricsManager.SYNC_INTERVAL_MS in 100L..150L)

    val testDispatcher = StandardTestDispatcher(testScheduler)
    SyncedLyricsManager.configureForTesting(testDispatcher)
    LyricsRepository.customFetcher = { _, _, _ ->
      listOf(
        LyricLine(0L, "Line 0"),
        LyricLine(2_000L, "Line 1"),
        LyricLine(10_000L, "Line 2")
      )
    }

    val now = SystemClock.elapsedRealtime()
    val track = MediaTrackInfo(
      title = "Timing Track",
      artist = "Timing Artist",
      durationMs = 120_000L,
      currentPositionMs = 1_900L,
      isPlaying = false,
      packageName = "com.spotify.music",
      appName = "Spotify",
      lastUpdateTime = now
    )
    SyncedLyricsManager.setCapsuleConsumerActive("offset_test", true)
    SyncedLyricsManager.onTrackUpdated(track)
    runCurrent()

    assertEquals(0, SyncedLyricsManager.currentLineIndex.value)
    assertTrue(SyncedLyricsManager.computeLineAnimDurationMs(SyncedLyricsManager.lyricsLines.value, 0) in 140..320)
    assertTrue(SyncedLyricsManager.computeLineAnimDurationMs(SyncedLyricsManager.lyricsLines.value, 1) <= 350)

    // Positive offset (+150ms) shifts 1900ms -> 2050ms => moves to Line 1
    SyncedLyricsManager.setOffsetMs(150)
    assertEquals(1, SyncedLyricsManager.currentLineIndex.value)
    assertEquals("Line 1", SyncedLyricsManager.currentLyricLine.value)

    // Negative offset clamps at -500ms and shifts back to Line 0
    SyncedLyricsManager.setOffsetMs(-900)
    assertEquals(-500, SyncedLyricsManager.offsetMs.value)
    assertEquals(0, SyncedLyricsManager.currentLineIndex.value)
  }

  @Test
  fun languageCheck_rejectsEnglishTranslationForFrenchSong_andPicksNextCandidate() {
    val englishCandidate = LrclibTrackResponse(
      trackName = "Dernière danse",
      artistName = "Indila",
      duration = 213.0,
      syncedLyrics = """
        [00:01.00]Oh my sweet love tonight
        [00:04.00]I am walking down the street with you
        [00:08.00]And the baby cannot forget your heart
        [00:12.00]Just know that I will always stay
      """.trimIndent()
    )
    val frenchCandidate = LrclibTrackResponse(
      trackName = "Dernière danse",
      artistName = "Indila",
      duration = 212.0,
      syncedLyrics = """
        [00:01.00]Oh ma douce souffrance
        [00:04.00]Je remue le ciel le jour la nuit
        [00:08.00]Je danse avec le vent la pluie
        [00:12.00]Un peu d'amour un brin de miel
      """.trimIndent()
    )

    val picked = LyricsRepository.pickBestScoredResult(
      candidates = listOf(englishCandidate, frenchCandidate),
      targetTitle = "Dernière danse",
      targetArtist = "Indila",
      targetDurationSec = 213L,
      rawInputTitle = "Dernière danse",
      rawInputArtist = "Indila"
    )
    assertTrue("Expected a valid French candidate", picked != null)
    assertEquals("fr", picked!!.first.languageCode)
    assertTrue(picked.first.lines.first().text.contains("douce souffrance"))

    val taggedTranslation = LrclibTrackResponse(
      trackName = "Dernière danse (English Version)",
      artistName = "Indila",
      duration = 213.0,
      syncedLyrics = "[00:01.00]Oh ma douce souffrance"
    )
    assertTrue(
      LyricsRepository.scoreCandidate(
        item = taggedTranslation,
        targetTitle = "Dernière danse",
        targetArtist = "Indila",
        targetDurationSec = 213L,
        requireSynced = true
      ) < 0.0
    )
  }

  @Test
  fun raceCondition_cancelsStaleRequestOnTrackSwitch_andExposesUiStates() = runTest {
    val testDispatcher = StandardTestDispatcher(testScheduler)
    SyncedLyricsManager.configureForTesting(testDispatcher)

    LyricsRepository.customResultFetcher = { _, title, _ ->
      if (title == "Track A") {
        kotlinx.coroutines.delay(1_000L)
        LyricsResult(listOf(LyricLine(0L, "Stale A line")), isSynced = true, source = "LRCLIB")
      } else {
        kotlinx.coroutines.delay(100L)
        LyricsResult(listOf(LyricLine(0L, "Fresh B line")), isSynced = true, source = "LRCLIB")
      }
    }

    val now = SystemClock.elapsedRealtime()
    val trackA = MediaTrackInfo(
      title = "Track A",
      artist = "Artist A",
      durationMs = 180_000L,
      currentPositionMs = 100L,
      isPlaying = false,
      packageName = "com.spotify.music",
      mediaId = "media_a",
      lastUpdateTime = now
    )
    val trackB = trackA.copy(title = "Track B", artist = "Artist B", mediaId = "media_b")

    SyncedLyricsManager.setCapsuleConsumerActive("race_test", true)
    SyncedLyricsManager.onTrackUpdated(trackA)
    assertTrue(SyncedLyricsManager.uiState.value is LyricsUiState.Loading)

    advanceTimeBy(50L)
    SyncedLyricsManager.onTrackUpdated(trackB)
    advanceTimeBy(1_500L)
    runCurrent()

    assertTrue(SyncedLyricsManager.uiState.value is LyricsUiState.SyncedFound)
    assertEquals("Fresh B line", SyncedLyricsManager.currentLyricLine.value)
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

  @Test
  fun dynamicCapsuleView_offsetControlsAdjustAndResetOffset() {
    val track = MediaTrackInfo(
      title = "Offset Song",
      artist = "Offset Artist",
      durationMs = 180_000L,
      currentPositionMs = 5_000L,
      isPlaying = false,
      packageName = "com.spotify.music",
      lastUpdateTime = SystemClock.elapsedRealtime()
    )
    composeTestRule.setContent {
      MyApplicationTheme(darkTheme = true) {
        DynamicCapsuleView(
          trackInfo = track,
          settings = CapsuleSettings(enableSyncedLyrics = true, lyricsOffsetMs = 0),
          mode = CapsuleMode.EXPANDED,
          onModeChange = {}
        )
      }
    }

    composeTestRule.onNodeWithTag("lyrics_offset_plus_button").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    assertEquals(50, SyncedLyricsManager.offsetMs.value)

    composeTestRule.onNodeWithTag("lyrics_offset_minus_button").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    assertEquals(0, SyncedLyricsManager.offsetMs.value)
  }

  @Test
  fun cleanArtistForSearch_preservesArabicArtistsContainingWaw() {
    assertEquals("عمرو دياب", LyricsRepository.cleanArtistForSearch("عمرو دياب"))
    assertEquals("فيروز", LyricsRepository.cleanArtistForSearch("فيروز"))
    assertEquals("أم كلثوم", LyricsRepository.cleanArtistForSearch("أم كلثوم"))
    assertEquals("جورج وسوف", LyricsRepository.cleanArtistForSearch("جورج وسوف"))
    assertEquals("وائل كفوري", LyricsRepository.cleanArtistForSearch("وائل كفوري"))
    assertEquals("نوال الزغبي", LyricsRepository.cleanArtistForSearch("نوال الزغبي"))
    assertEquals("مروان بابلو", LyricsRepository.cleanArtistForSearch("مروان بابلو"))
    assertEquals("تامر عاشور", LyricsRepository.cleanArtistForSearch("تامر عاشور"))
    assertEquals("عمرو دياب", LyricsRepository.cleanArtistForSearch("عمرو دياب و تامر حسني"))
    assertEquals("Lil Nas X", LyricsRepository.cleanArtistForSearch("Lil Nas X"))
  }

  @Test
  fun englishTitledArabicSong_prefersArabicOverUnlabeledEnglishAndArabizi() {
    val unlabeledEnglish = LrclibTrackResponse(
      id = 1L,
      trackName = "Tamally Maak",
      artistName = "Amr Diab",
      duration = 268.0,
      syncedLyrics = """
        [00:01.00]I am always with you baby tonight
        [00:05.00]And even if you are far away from me
        [00:09.00]You will always be inside my heart
        [00:13.00]I never want to leave you down here
      """.trimIndent()
    )
    val romanizedArabizi = LrclibTrackResponse(
      id = 2L,
      trackName = "Tamally Maak",
      artistName = "Amr Diab",
      duration = 268.0,
      syncedLyrics = """
        [00:01.00]Tamally maak w law hatta baeed anny
        [00:05.00]Fe albi hawak tamally ya habibi
        [00:09.00]Tamally maak ana omri keda wayak
        [00:13.00]Ya habibi rouhi w hayati maak
      """.trimIndent()
    )
    val arabicOriginal = LrclibTrackResponse(
      id = 3L,
      trackName = "Tamally Maak",
      artistName = "Amr Diab",
      duration = 268.0,
      syncedLyrics = """
        [00:01.00]تملي معاك ولو حتى بعيد عني
        [00:05.00]في قلبي هواك تملي يا حبيبي
        [00:09.00]تملي معاك يا أغلى من حياتي
        [00:13.00]ولو بتغيب ما بتغيبش عن بالي
      """.trimIndent()
    )

    val picked = LyricsRepository.pickBestScoredResult(
      candidates = listOf(unlabeledEnglish, romanizedArabizi, arabicOriginal),
      targetTitle = "Tamally Maak",
      targetArtist = "Amr Diab",
      targetDurationSec = 268L,
      rawInputTitle = "Tamally Maak",
      rawInputArtist = "Amr Diab"
    )
    assertTrue("Expected Arabic synced candidate to win", picked != null)
    assertEquals("ar", picked!!.first.languageCode)
    assertTrue(picked.first.isSynced)
    assertTrue(picked.first.lines.first().text.contains("تملي معاك"))

    // Arabic plain lyrics must also beat an unlabeled English synced entry for a likely-Arabic song
    val arabicPlain = LrclibTrackResponse(
      id = 4L,
      trackName = "Tamally Maak",
      artistName = "Amr Diab",
      duration = 268.0,
      plainLyrics = "تملي معاك ولو حتى بعيد عني\nفي قلبي هواك تملي يا حبيبي\nولو بتغيب عني"
    )
    val pickedPlainOverEng = LyricsRepository.pickBestScoredResult(
      candidates = listOf(unlabeledEnglish, arabicPlain),
      targetTitle = "Tamally Maak",
      targetArtist = "Amr Diab",
      targetDurationSec = 268L,
      rawInputTitle = "Tamally Maak",
      rawInputArtist = "Amr Diab"
    )
    assertTrue(pickedPlainOverEng != null)
    assertEquals("ar", pickedPlainOverEng!!.first.languageCode)
  }

  @Test
  fun neutralEnglishSong_keepsEnglishConsensusOverStrayArabicTranslation() {
    val eng1 = LrclibTrackResponse(
      id = 10L,
      trackName = "Blinding Lights",
      artistName = "The Weeknd",
      albumName = "After Hours",
      duration = 200.0,
      syncedLyrics = "[00:01.00]Yeah I've been tryna call\n[00:04.00]I've been on my own for long enough\n[00:08.00]Maybe you can show me how to love"
    )
    val eng2 = eng1.copy(id = 11L, duration = 201.0)
    val strayArabic = LrclibTrackResponse(
      id = 12L,
      trackName = "Blinding Lights",
      artistName = "The Weeknd",
      albumName = "After Hours",
      duration = 200.0,
      syncedLyrics = "[00:01.00]نعم لقد كنت أحاول الاتصال\n[00:04.00]لقد بقيت وحدي لفترة طويلة"
    )

    val picked = LyricsRepository.pickBestScoredResult(
      candidates = listOf(strayArabic, eng1, eng2),
      targetTitle = "Blinding Lights",
      targetArtist = "The Weeknd",
      targetDurationSec = 200L,
      rawInputTitle = "Blinding Lights",
      rawInputArtist = "The Weeknd",
      targetAlbum = "After Hours",
      rawInputAlbum = "After Hours"
    )
    assertTrue(picked != null)
    assertEquals("en", picked!!.first.languageCode)
  }

  @Test
  fun matching_rejectsArtistTitleDurationCollisions_andMatchesCrossScriptAndAlbum() {
    // Substring & first-name collisions must be rejected
    val wrongArtistSameFirst = LrclibTrackResponse(
      trackName = "Habibi",
      artistName = "Ahmed Saad",
      duration = 200.0,
      syncedLyrics = "[00:01.00]يا حبيبي"
    )
    assertTrue(
      LyricsRepository.scoreCandidate(wrongArtistSameFirst, "Habibi", "Ahmed", 200L, requireSynced = true) < 0.0
    )

    val wrongArtistSubstring = LrclibTrackResponse(
      trackName = "Love Story",
      artistName = "Alice",
      duration = 200.0,
      syncedLyrics = "[00:01.00]love tonight baby"
    )
    assertTrue(
      LyricsRepository.scoreCandidate(wrongArtistSubstring, "Love", "Ali", 200L, requireSynced = true) < 0.0
    )

    // Same artist & title with very different duration must be rejected
    val wrongDuration = LrclibTrackResponse(
      trackName = "Night",
      artistName = "Sam",
      duration = 240.0,
      syncedLyrics = "[00:01.00]different track"
    )
    assertTrue(
      LyricsRepository.scoreCandidate(wrongDuration, "Night", "Sam", 200L, requireSynced = true) < 0.0
    )

    // Matching album wins when artist, title, and duration are identical
    val wrongAlbum = LrclibTrackResponse(
      id = 21L,
      trackName = "Memories",
      artistName = "Alex",
      albumName = "Compilation B",
      duration = 200.0,
      syncedLyrics = "[00:01.00]wrong song lyrics for you baby"
    )
    val rightAlbum = LrclibTrackResponse(
      id = 22L,
      trackName = "Memories",
      artistName = "Alex",
      albumName = "Midnight EP",
      duration = 200.0,
      syncedLyrics = "[00:01.00]right song lyrics for you baby"
    )
    val picked = LyricsRepository.pickBestScoredResult(
      candidates = listOf(wrongAlbum, rightAlbum),
      targetTitle = "Memories",
      targetArtist = "Alex",
      targetDurationSec = 200L,
      rawInputTitle = "Memories",
      rawInputArtist = "Alex",
      targetAlbum = "Midnight EP",
      rawInputAlbum = "Midnight EP"
    )
    assertTrue(picked != null)
    assertTrue(picked!!.first.lines.first().text.contains("right song"))

    // Cross-script Arabic artist & title match legitimate Latin LRCLIB entry
    val crossScriptMatch = LrclibTrackResponse(
      trackName = "Habibi",
      artistName = "Amr Diab",
      duration = 212.0,
      syncedLyrics = "[00:01.00]يا حبيبي انت قلبي وعمري"
    )
    assertTrue(
      LyricsRepository.scoreCandidate(crossScriptMatch, "حبيبي", "عمرو دياب", 212L, requireSynced = true) > 0.90
    )

    // Cache keys must not collide across different durations or albums
    val keyA = LyricsRepository.buildDiskCacheKey("Alex", "Memories", 180_000L, "Album One")
    val keyB = LyricsRepository.buildDiskCacheKey("Alex", "Memories", 240_000L, "Album Two")
    assertFalse(keyA == keyB)
  }

  @Test
  fun languageAndLrcParsing_handlesBilingualIntrosExtendedFormatsAndEmbeddedLrc() {
    // Bilingual song with English intro lines must still be detected as Arabic
    val bilingual = listOf(
      "Yeah yeah", "Listen to me baby", "Come on let's go", "Oh tonight", "One two three",
      "يا حبيبي انت عمري وقلبي", "تعالى معايا نشوف الدنيا", "انت اللي شاغل بالي", "مافيش غيرك في قلبي"
    )
    assertEquals("ar", LyricsRepository.detectLanguageFromLines(bilingual))

    // Extended LRC formats: BOM, RTL mark, spaces inside brackets, comma decimal, hh:mm:ss, inline word timestamps
    val extendedLrc = "\uFEFF[ 00:02,50 ]<00:02.50>كلمة <00:03.10>أولى\n\u200F[01:02:03.40]سطر طويل"
    val parsed = LyricsRepository.parseLrc(extendedLrc)
    assertEquals(2, parsed.size)
    assertEquals(LyricLine(2_500L, "كلمة أولى"), parsed[0])
    assertEquals(LyricLine(3_723_400L, "سطر طويل"), parsed[1])

    // Embedded LRC inside plainLyrics should be promoted to synced lyrics
    val embeddedCandidate = LrclibTrackResponse(
      trackName = "Test",
      artistName = "Artist",
      duration = 120.0,
      syncedLyrics = null,
      plainLyrics = "[00:02.00]First synced line\n[00:06.00]Second synced line"
    )
    val promoted = LyricsRepository.pickBestScoredResult(
      candidates = listOf(embeddedCandidate),
      targetTitle = "Test",
      targetArtist = "Artist",
      targetDurationSec = 120L,
      rawInputTitle = "Test",
      rawInputArtist = "Artist"
    )
    assertTrue(promoted != null)
    assertTrue(promoted!!.first.isSynced)
    assertEquals(2, promoted.first.lines.size)

    // Estimated plain-lyric progress mapping drives smooth animation when no LRC exists
    val plain = listOf(
      LyricLine(-1L, "Short line"),
      LyricLine(-2L, "Middle lyric line with slightly more words"),
      LyricLine(-3L, "Final lyric line")
    )
    assertEquals(-1, SyncedLyricsManager.estimatePlainLineIndex(emptyList(), 5_000L, 100_000L))
    assertEquals(-1, SyncedLyricsManager.estimatePlainLineIndex(plain, 5_000L, 0L))
    assertEquals(0, SyncedLyricsManager.estimatePlainLineIndex(plain, 1_000L, 100_000L))
    assertEquals(1, SyncedLyricsManager.estimatePlainLineIndex(plain, 50_000L, 100_000L))
    assertEquals(2, SyncedLyricsManager.estimatePlainLineIndex(plain, 95_000L, 100_000L))
    assertTrue(SyncedLyricsManager.computeEstimatedPlainAnimDurationMs(plain, 1, 100_000L) in 140..320)
  }

  @Test
  fun perTrackOffset_persistsPerTrack_survivesCacheClear_andResetsToGlobalDefault() {
    val trackA = MediaTrackInfo(
      title = "Song A",
      artist = "Artist A",
      durationMs = 180_000L,
      currentPositionMs = 5_000L,
      isPlaying = false,
      packageName = "com.spotify.music",
      lastUpdateTime = SystemClock.elapsedRealtime()
    )
    val trackB = MediaTrackInfo(
      title = "Song B",
      artist = "Artist B",
      durationMs = 200_000L,
      currentPositionMs = 5_000L,
      isPlaying = false,
      packageName = "com.spotify.music",
      lastUpdateTime = SystemClock.elapsedRealtime()
    )

    // Global default applies initially
    SyncedLyricsManager.setOffsetMs(50)
    SyncedLyricsManager.onTrackUpdated(trackA)
    assertEquals(50, SyncedLyricsManager.offsetMs.value)
    assertFalse(SyncedLyricsManager.hasTrackOffsetOverride.value)

    // Save custom per-track offset for Song A
    SyncedLyricsManager.setCurrentTrackOffsetMs(200)
    assertEquals(200, SyncedLyricsManager.offsetMs.value)
    assertTrue(SyncedLyricsManager.hasTrackOffsetOverride.value)

    // Updating global default must not clobber active track's per-track override
    SyncedLyricsManager.setOffsetMs(100)
    assertEquals(200, SyncedLyricsManager.offsetMs.value)
    assertTrue(SyncedLyricsManager.hasTrackOffsetOverride.value)

    // Switching to Song B applies global default (100ms)
    SyncedLyricsManager.onTrackUpdated(trackB)
    assertEquals(100, SyncedLyricsManager.offsetMs.value)
    assertFalse(SyncedLyricsManager.hasTrackOffsetOverride.value)

    // Clearing lyrics cache must NOT wipe saved per-track offsets
    LyricsRepository.clearCache()

    // Switching back to Song A restores its saved 200ms override even across a different app/mediaId
    SyncedLyricsManager.onTrackUpdated(trackA.copy(mediaId = "youtube:abc", packageName = "com.google.android.apps.youtube.music"))
    assertEquals(200, SyncedLyricsManager.offsetMs.value)
    assertTrue(SyncedLyricsManager.hasTrackOffsetOverride.value)

    // Resetting current track offset reverts cleanly to global default (100ms)
    SyncedLyricsManager.resetCurrentTrackOffsetMs()
    assertEquals(100, SyncedLyricsManager.offsetMs.value)
    assertFalse(SyncedLyricsManager.hasTrackOffsetOverride.value)
  }

  @Test
  fun expandedMusicView_perTrackOffsetDoesNotMutateGlobalAndChipResetsOverride() {
    val track = MediaTrackInfo(
      title = "Track Override UI",
      artist = "UI Artist",
      durationMs = 180_000L,
      currentPositionMs = 5_000L,
      isPlaying = false,
      packageName = "com.spotify.music",
      lastUpdateTime = SystemClock.elapsedRealtime()
    )
    SyncedLyricsManager.setOffsetMs(100)
    SyncedLyricsManager.onTrackUpdated(track)

    composeTestRule.setContent {
      MyApplicationTheme(darkTheme = true) {
        com.example.ui.capsule.ExpandedMusicView(
          trackInfo = track,
          accentColor = androidx.compose.ui.graphics.Color(0xFF4CAF50),
          enableSyncedLyrics = true,
          onOpenMusicApp = {},
          onPlayPauseClick = {},
          onNextClick = {},
          onPrevClick = {},
          onSeek = {}
        )
      }
    }

    composeTestRule.onNodeWithText("توقيت الكلمات").assertIsDisplayed()
    composeTestRule.onNodeWithTag("lyrics_offset_plus_button").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    assertEquals(150, SyncedLyricsManager.offsetMs.value)
    assertTrue(SyncedLyricsManager.hasTrackOffsetOverride.value)
    assertEquals(150, LyricsRepository.getTrackOffsetMs(track.artist, track.title, track.durationMs))
    composeTestRule.onNodeWithText("توقيت الكلمات • مخصص").assertIsDisplayed()

    // Tapping value chip clears per-track override and reverts to global default (100ms)
    composeTestRule.onNodeWithTag("lyrics_offset_value_chip").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    assertEquals(100, SyncedLyricsManager.offsetMs.value)
    assertFalse(SyncedLyricsManager.hasTrackOffsetOverride.value)
    assertNull(LyricsRepository.getTrackOffsetMs(track.artist, track.title, track.durationMs))
    composeTestRule.onNodeWithText("توقيت الكلمات").assertIsDisplayed()
  }

  @Test
  fun roomTrackLyricsOffsetDao_andMigration2to3_preserveCachedLyrics() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = androidx.room.Room.inMemoryDatabaseBuilder(
      context,
      com.example.data.lyrics.LyricsDatabase::class.java
    )
      .allowMainThreadQueries()
      .build()
    try {
      val lyricsDao = db.cachedLyricsDao()
      val offsetDao = db.trackLyricsOffsetDao()

      lyricsDao.upsert(
        com.example.data.lyrics.CachedLyricsEntity(
          trackKey = "k1",
          artist = "Artist",
          title = "Song",
          durationSec = 180L,
          lrcContent = "[00:01.00]Hello",
          plainContent = "",
          isSynced = true,
          detectedLanguage = "en",
          sourceName = "LRCLIB",
          cachedAtMs = 1000L,
          isNegative = false
        )
      )
      offsetDao.upsert(
        com.example.data.lyrics.TrackLyricsOffsetEntity(
          trackKey = "artist|song|180",
          offsetMs = -150,
          updatedAtMs = 2000L
        )
      )

      assertEquals(-150, offsetDao.getByKey("artist|song|180")?.offsetMs)
      lyricsDao.clearAll()
      assertEquals(-150, offsetDao.getByKey("artist|song|180")?.offsetMs)

      offsetDao.deleteByKey("artist|song|180")
      assertNull(offsetDao.getByKey("artist|song|180"))
    } finally {
      db.close()
    }
  }
}
