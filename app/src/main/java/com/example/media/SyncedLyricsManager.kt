package com.example.media

import android.content.Context
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

object SyncedLyricsManager {
  private const val TAG = "SyncedLyricsManager"
  const val SYNC_INTERVAL_MS = 120L
  const val MIN_OFFSET_MS = -500
  const val MAX_OFFSET_MS = 500
  const val MIN_LINE_ANIM_MS = 140
  const val MAX_LINE_ANIM_MS = 320

  private val stateLock = Any()
  private val requestCounter = AtomicLong(0L)
  private var dispatcher: CoroutineDispatcher = Dispatchers.Default
  private var scope: CoroutineScope = CoroutineScope(SupervisorJob() + dispatcher)

  private val _currentLyricLine = MutableStateFlow<String?>(null)
  val currentLyricLine: StateFlow<String?> = _currentLyricLine.asStateFlow()

  private val _currentLineIndex = MutableStateFlow(-1)
  val currentLineIndex: StateFlow<Int> = _currentLineIndex.asStateFlow()

  private val _hasSyncedLyrics = MutableStateFlow(false)
  val hasSyncedLyrics: StateFlow<Boolean> = _hasSyncedLyrics.asStateFlow()

  private val _isSynced = MutableStateFlow(false)
  val isSynced: StateFlow<Boolean> = _isSynced.asStateFlow()

  private val _isLoading = MutableStateFlow(false)
  val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

  private val _lyricsLines = MutableStateFlow<List<LyricLine>>(emptyList())
  val lyricsLines: StateFlow<List<LyricLine>> = _lyricsLines.asStateFlow()

  private val _isAutoHidden = MutableStateFlow(false)
  val isAutoHidden: StateFlow<Boolean> = _isAutoHidden.asStateFlow()

  private val _uiState = MutableStateFlow<LyricsUiState>(LyricsUiState.Idle)
  val uiState: StateFlow<LyricsUiState> = _uiState.asStateFlow()

  private val _offsetMs = MutableStateFlow(0)
  val offsetMs: StateFlow<Int> = _offsetMs.asStateFlow()

  private val _hasTrackOffsetOverride = MutableStateFlow(false)
  val hasTrackOffsetOverride: StateFlow<Boolean> = _hasTrackOffsetOverride.asStateFlow()

  private val _nextLineAnimDurationMs = MutableStateFlow(260)
  val nextLineAnimDurationMs: StateFlow<Int> = _nextLineAnimDurationMs.asStateFlow()

  private val _detectedLanguage = MutableStateFlow("und")
  val detectedLanguage: StateFlow<String> = _detectedLanguage.asStateFlow()

  private val _lyricsSource = MutableStateFlow("LRCLIB")
  val lyricsSource: StateFlow<String> = _lyricsSource.asStateFlow()

  private val activeConsumers = mutableSetOf<String>()
  private val autoHiddenReasons = mutableSetOf<String>()
  private val offsetRequestCounter = AtomicLong(0L)
  private var isFeatureEnabled: Boolean = true
  private var globalOffsetMs: Int = 0
  private var currentTrack: MediaTrackInfo? = null
  private var currentTrackKey: String? = null
  private var lastLoadedTrackKey: String? = null
  private var lastLoadedResult: LyricsResult = LyricsResult.EMPTY
  private var hasFetchedForCurrentKey: Boolean = false
  private var activeRequestId: Long = 0L
  private var activeOffsetRequestId: Long = 0L
  private var fetchJob: Job? = null
  private var offsetLoadJob: Job? = null
  private var syncJob: Job? = null

  internal val isSyncLoopRunning: Boolean
    get() = synchronized(stateLock) { syncJob?.isActive == true }

  internal val activeConsumerCount: Int
    get() = synchronized(stateLock) { activeConsumers.size }

  fun initialize(context: Context) {
    LyricsRepository.initialize(context.applicationContext)
  }

  /**
   * Updates the global fallback offset (used when the active track has no saved per-track override).
   */
  fun setOffsetMs(offsetMs: Int) {
    val clamped = offsetMs.coerceIn(MIN_OFFSET_MS, MAX_OFFSET_MS)
    synchronized(stateLock) {
      globalOffsetMs = clamped
      if (_hasTrackOffsetOverride.value) return
      if (_offsetMs.value == clamped) return
      _offsetMs.value = clamped
      updateCurrentLineLocked()
    }
  }

  /**
   * Sets and persists a per-track sync offset override for the currently playing track.
   */
  fun setCurrentTrackOffsetMs(offsetMs: Int) {
    val clamped = offsetMs.coerceIn(MIN_OFFSET_MS, MAX_OFFSET_MS)
    synchronized(stateLock) {
      cancelOffsetLoadLocked()
      val track = currentTrack
      if (track != null) {
        LyricsRepository.saveTrackOffsetMs(track.artist, track.title, track.durationMs, clamped)
        _hasTrackOffsetOverride.value = true
      } else {
        globalOffsetMs = clamped
        _hasTrackOffsetOverride.value = false
      }
      if (_offsetMs.value != clamped) {
        _offsetMs.value = clamped
        updateCurrentLineLocked()
      }
    }
  }

  /**
   * Clears any saved per-track offset for the currently playing track and reverts to the global default.
   */
  fun resetCurrentTrackOffsetMs() {
    synchronized(stateLock) {
      cancelOffsetLoadLocked()
      val track = currentTrack
      val target = if (track != null) {
        LyricsRepository.clearTrackOffsetMs(track.artist, track.title, track.durationMs)
        _hasTrackOffsetOverride.value = false
        globalOffsetMs
      } else {
        globalOffsetMs = 0
        _hasTrackOffsetOverride.value = false
        0
      }
      if (_offsetMs.value != target) {
        _offsetMs.value = target
        updateCurrentLineLocked()
      }
    }
  }

  fun findActiveLineIndex(lines: List<LyricLine>, positionMs: Long): Int {
    if (lines.isEmpty() || lines[0].timeMs < 0L || positionMs < lines[0].timeMs) return -1
    var low = 0
    var high = lines.lastIndex
    var bestIndex = -1
    while (low <= high) {
      val mid = (low + high) ushr 1
      val t = lines[mid].timeMs
      if (t >= 0L && t <= positionMs) {
        bestIndex = mid
        low = mid + 1
      } else if (t < 0L) {
        low = mid + 1
      } else {
        high = mid - 1
      }
    }
    return bestIndex
  }

  fun findActiveLine(lines: List<LyricLine>, positionMs: Long): String? {
    val idx = findActiveLineIndex(lines, positionMs)
    return if (idx in lines.indices) lines[idx].text else null
  }

  fun computeLineAnimDurationMs(lines: List<LyricLine>, activeIndex: Int): Int {
    if (activeIndex !in lines.indices) return 260
    val nextIndex = activeIndex + 1
    if (nextIndex !in lines.indices) return 280
    val currentTime = lines[activeIndex].timeMs
    val nextTime = lines[nextIndex].timeMs
    if (currentTime < 0L || nextTime <= currentTime) return 260
    val deltaMs = (nextTime - currentTime).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    // Bind animation duration to real gap to next line, capped cleanly within 140..320ms
    return (deltaMs / 4).coerceIn(MIN_LINE_ANIM_MS, MAX_LINE_ANIM_MS)
  }

  /**
   * Estimates the active line index for unsynced/plain lyrics using playback progress
   * weighted by line text length so UI panels can animate smoothly when no LRC exists.
   */
  fun estimatePlainLineIndex(lines: List<LyricLine>, positionMs: Long, durationMs: Long): Int {
    if (lines.isEmpty() || durationMs <= 0L || positionMs < 0L) return -1
    if (lines.size == 1) return 0
    val introMs = if (durationMs >= 25_000L) (durationMs * 0.04f).toLong().coerceIn(0L, 6_000L) else 0L
    val outroMs = if (durationMs >= 25_000L) (durationMs * 0.04f).toLong().coerceIn(0L, 8_000L) else 0L
    val usableMs = (durationMs - introMs - outroMs).coerceAtLeast(1_000L)
    if (positionMs <= introMs) return 0

    val weights = DoubleArray(lines.size) { idx ->
      lines[idx].text.trim().length.coerceIn(10, 60).toDouble()
    }
    val totalWeight = weights.sum().coerceAtLeast(1.0)
    val progress = ((positionMs - introMs).toDouble() / usableMs.toDouble()).coerceIn(0.0, 0.9999)
    val targetWeight = progress * totalWeight
    var acc = 0.0
    for (i in weights.indices) {
      acc += weights[i]
      if (targetWeight <= acc) return i
    }
    return lines.lastIndex
  }

  fun computeEstimatedPlainAnimDurationMs(lines: List<LyricLine>, activeIndex: Int, durationMs: Long): Int {
    if (activeIndex !in lines.indices || durationMs <= 0L) return 260
    val totalWeight = lines.sumOf { it.text.trim().length.coerceIn(10, 60) }.coerceAtLeast(1)
    val lineWeight = lines[activeIndex].text.trim().length.coerceIn(10, 60)
    val lineSpanMs = (durationMs.toDouble() * (lineWeight.toDouble() / totalWeight.toDouble())).toInt()
    return (lineSpanMs / 4).coerceIn(MIN_LINE_ANIM_MS, MAX_LINE_ANIM_MS)
  }

  fun setAutoHidden(reason: String, hidden: Boolean) {
    synchronized(stateLock) {
      val changed = if (hidden) autoHiddenReasons.add(reason) else autoHiddenReasons.remove(reason)
      if (!changed) return
      val nowHidden = autoHiddenReasons.isNotEmpty()
      _isAutoHidden.value = nowHidden
      if (nowHidden) {
        stopSyncLoopLocked()
        cancelFetchLocked()
        _isLoading.value = false
        _currentLyricLine.value = null
      } else {
        ensureFetchIfEligibleLocked()
        updateCurrentLineLocked()
        reconcileSyncLoopLocked()
      }
    }
  }

  fun setFeatureEnabled(enabled: Boolean) {
    synchronized(stateLock) {
      if (isFeatureEnabled == enabled) return
      isFeatureEnabled = enabled
      if (!enabled) {
        stopSyncLoopLocked()
        cancelFetchLocked()
        _isLoading.value = false
        _currentLyricLine.value = null
        _currentLineIndex.value = -1
      } else {
        ensureFetchIfEligibleLocked()
        updateCurrentLineLocked()
        reconcileSyncLoopLocked()
      }
    }
  }

  fun setCapsuleConsumerActive(consumerId: String, active: Boolean) {
    synchronized(stateLock) {
      val changed = if (active) activeConsumers.add(consumerId) else activeConsumers.remove(consumerId)
      if (!changed) return
      if (activeConsumers.isEmpty()) {
        stopSyncLoopLocked()
      } else {
        ensureFetchIfEligibleLocked()
        updateCurrentLineLocked()
        reconcileSyncLoopLocked()
      }
    }
  }

  fun retryFetch() {
    synchronized(stateLock) {
      val track = currentTrack ?: return
      LyricsRepository.removeFromCache(track.artist, track.title, track.durationMs, track.album)
      hasFetchedForCurrentKey = false
      lastLoadedTrackKey = null
      lastLoadedResult = LyricsResult.EMPTY
      ensureFetchIfEligibleLocked(bypassCache = true)
    }
  }

  fun onTrackUpdated(track: MediaTrackInfo?) {
    synchronized(stateLock) {
      if (track == null) {
        stopSyncLoopLocked()
        cancelFetchLocked()
        cancelOffsetLoadLocked()
        _isLoading.value = false
        currentTrack = null
        currentTrackKey = null
        hasFetchedForCurrentKey = false
        _hasTrackOffsetOverride.value = false
        _offsetMs.value = globalOffsetMs
        _lyricsLines.value = emptyList()
        _hasSyncedLyrics.value = false
        _isSynced.value = false
        _currentLyricLine.value = null
        _currentLineIndex.value = -1
        _detectedLanguage.value = "und"
        _lyricsSource.value = "LRCLIB"
        _uiState.value = LyricsUiState.Idle
        return
      }

      val isUnknownPlaceholder = track.title.isBlank() ||
        track.title.equals("Unknown Track", ignoreCase = true)
      val prevTrack = currentTrack
      // Guard against transient blank/"Unknown Track" metadata flickers during seeking/buffering
      if (isUnknownPlaceholder && prevTrack != null && prevTrack.packageName == track.packageName && _lyricsLines.value.isNotEmpty()) {
        currentTrack = prevTrack.copy(
          isPlaying = track.isPlaying,
          currentPositionMs = if (track.currentPositionMs > 0L) track.currentPositionMs else prevTrack.currentPositionMs,
          lastUpdateTime = track.lastUpdateTime
        )
        updateCurrentLineLocked()
        reconcileSyncLoopLocked()
        return
      }

      val newKey = LyricsRepository.buildTrackKey(
        mediaId = track.mediaId,
        artist = track.artist,
        title = track.title,
        durationMs = track.durationMs
      )
      val trackChanged = newKey != currentTrackKey
      currentTrack = track

      if (trackChanged) {
        stopSyncLoopLocked()
        cancelFetchLocked()
        cancelOffsetLoadLocked()
        _isLoading.value = false
        currentTrackKey = newKey
        hasFetchedForCurrentKey = false
        resolveTrackOffsetLocked(newKey, track)

        val cached = LyricsRepository.getCachedResult(track.artist, track.title, track.durationMs, track.album)
          ?: if (lastLoadedTrackKey == newKey && lastLoadedResult.isNotEmpty) lastLoadedResult else null

        if (cached != null) {
          applyResultLocked(newKey, cached)
        } else {
          _lyricsLines.value = emptyList()
          _hasSyncedLyrics.value = false
          _isSynced.value = false
          _currentLyricLine.value = null
          _currentLineIndex.value = -1
          _detectedLanguage.value = "und"
          _uiState.value = LyricsUiState.Idle
          ensureFetchIfEligibleLocked()
        }
      } else {
        if (_lyricsLines.value.isEmpty()) {
          val cached = LyricsRepository.getCachedResult(track.artist, track.title, track.durationMs, track.album)
            ?: if (lastLoadedTrackKey == newKey && lastLoadedResult.isNotEmpty) lastLoadedResult else null
          if (cached != null && cached.isNotEmpty) {
            applyResultLocked(newKey, cached)
          } else if (!hasFetchedForCurrentKey) {
            ensureFetchIfEligibleLocked()
          }
        }
      }

      updateCurrentLineLocked()
      reconcileSyncLoopLocked()
    }
  }

  fun onSeekPositionChanged(positionMs: Long, elapsedRealtimeMs: Long = SystemClock.elapsedRealtime()) {
    synchronized(stateLock) {
      val track = currentTrack ?: return
      currentTrack = track.copy(
        currentPositionMs = positionMs.coerceAtLeast(0L),
        lastUpdateTime = elapsedRealtimeMs
      )
      val key = currentTrackKey
      if (_lyricsLines.value.isEmpty() && key != null && lastLoadedTrackKey == key && lastLoadedResult.isNotEmpty) {
        applyResultLocked(key, lastLoadedResult)
      }
      updateCurrentLineLocked()
      reconcileSyncLoopLocked()
    }
  }

  private fun applyResultLocked(key: String, result: LyricsResult) {
    hasFetchedForCurrentKey = true
    _isLoading.value = false
    if (result.isNotEmpty) {
      lastLoadedTrackKey = key
      lastLoadedResult = result
    }
    _lyricsLines.value = result.lines
    _isSynced.value = result.isSynced && result.isNotEmpty
    _hasSyncedLyrics.value = result.isSynced && result.isNotEmpty
    _detectedLanguage.value = result.languageCode.ifBlank { "und" }
    _lyricsSource.value = result.source.ifBlank { "LRCLIB" }
    _uiState.value = result.toUiState()
  }

  private fun cancelFetchLocked() {
    activeRequestId = requestCounter.incrementAndGet()
    fetchJob?.cancel()
    fetchJob = null
  }

  private fun cancelOffsetLoadLocked() {
    activeOffsetRequestId = offsetRequestCounter.incrementAndGet()
    offsetLoadJob?.cancel()
    offsetLoadJob = null
  }

  private fun resolveTrackOffsetLocked(expectedKey: String, track: MediaTrackInfo) {
    val cachedOffset = LyricsRepository.getTrackOffsetMs(track.artist, track.title, track.durationMs)
    if (cachedOffset != null) {
      _hasTrackOffsetOverride.value = true
      _offsetMs.value = cachedOffset
      return
    }
    _hasTrackOffsetOverride.value = false
    _offsetMs.value = globalOffsetMs
    val offsetReqId = activeOffsetRequestId
    val artist = track.artist
    val title = track.title
    val durationMs = track.durationMs
    offsetLoadJob = scope.launch {
      val loaded = LyricsRepository.loadTrackOffsetMs(artist, title, durationMs)
      synchronized(stateLock) {
        if (offsetReqId != activeOffsetRequestId || currentTrackKey != expectedKey || _hasTrackOffsetOverride.value) {
          return@synchronized
        }
        offsetLoadJob = null
        if (loaded != null) {
          _hasTrackOffsetOverride.value = true
          if (_offsetMs.value != loaded) {
            _offsetMs.value = loaded
            updateCurrentLineLocked()
          }
        }
      }
    }
  }

  private fun ensureFetchIfEligibleLocked(bypassCache: Boolean = false) {
    if (!isFeatureEnabled || activeConsumers.isEmpty() || autoHiddenReasons.isNotEmpty()) return
    val track = currentTrack ?: return
    val expectedKey = currentTrackKey ?: return
    if (!bypassCache && (hasFetchedForCurrentKey || fetchJob?.isActive == true)) return

    if (!bypassCache) {
      val cached = LyricsRepository.getCachedResult(track.artist, track.title, track.durationMs, track.album)
      if (cached != null) {
        applyResultLocked(expectedKey, cached)
        updateCurrentLineLocked()
        reconcileSyncLoopLocked()
        return
      }
    }

    cancelFetchLocked()
    val requestId = activeRequestId
    _isLoading.value = true
    _uiState.value = LyricsUiState.Loading(expectedKey)
    val artist = track.artist
    val title = track.title
    val album = track.album
    val durationMs = track.durationMs
    fetchJob = scope.launch {
      try {
        val result = LyricsRepository.fetchLyricsResult(artist, title, durationMs, bypassCache = bypassCache, album = album)
        synchronized(stateLock) {
          if (requestId != activeRequestId || currentTrackKey != expectedKey) {
            Log.d(TAG, "Discarded stale lyrics result for key=$expectedKey reqId=$requestId")
            return@synchronized
          }
          fetchJob = null
          applyResultLocked(expectedKey, result)
          updateCurrentLineLocked()
          reconcileSyncLoopLocked()
        }
      } catch (ce: CancellationException) {
        Log.d(TAG, "Lyrics fetch cancelled for key=$expectedKey reqId=$requestId")
        throw ce
      }
    }
  }

  private fun updateCurrentLineLocked() {
    if (!isFeatureEnabled || autoHiddenReasons.isNotEmpty()) {
      _currentLyricLine.value = null
      return
    }
    val track = currentTrack
    val originalLines = _lyricsLines.value
    if (track == null || originalLines.isEmpty() || !_isSynced.value) {
      _currentLyricLine.value = null
      _currentLineIndex.value = -1
      return
    }
    val effectivePosMs = (track.getEstimatedPositionMs() + _offsetMs.value).coerceAtLeast(0L)
    val idx = findActiveLineIndex(originalLines, effectivePosMs)
    _currentLineIndex.value = idx
    _nextLineAnimDurationMs.value = computeLineAnimDurationMs(originalLines, idx)
    _currentLyricLine.value = if (idx in originalLines.indices) originalLines[idx].text else null
  }

  private fun reconcileSyncLoopLocked() {
    val shouldRun = isFeatureEnabled &&
      autoHiddenReasons.isEmpty() &&
      activeConsumers.isNotEmpty() &&
      currentTrack?.isPlaying == true &&
      _isSynced.value &&
      _lyricsLines.value.isNotEmpty()

    if (!shouldRun) {
      stopSyncLoopLocked()
      return
    }

    if (syncJob?.isActive == true) return

    syncJob = scope.launch {
      while (isActive) {
        synchronized(stateLock) {
          val stillShouldRun = isFeatureEnabled &&
            autoHiddenReasons.isEmpty() &&
            activeConsumers.isNotEmpty() &&
            currentTrack?.isPlaying == true &&
            _isSynced.value &&
            _lyricsLines.value.isNotEmpty()
          if (!stillShouldRun) {
            syncJob = null
            return@launch
          }
          updateCurrentLineLocked()
        }
        delay(SYNC_INTERVAL_MS)
      }
    }
  }

  private fun stopSyncLoopLocked() {
    syncJob?.cancel()
    syncJob = null
  }

  internal fun configureForTesting(testDispatcher: CoroutineDispatcher) {
    synchronized(stateLock) {
      stopSyncLoopLocked()
      cancelFetchLocked()
      cancelOffsetLoadLocked()
      _isLoading.value = false
      dispatcher = testDispatcher
      scope = CoroutineScope(SupervisorJob() + testDispatcher)
    }
  }

  internal fun resetForTesting() {
    synchronized(stateLock) {
      stopSyncLoopLocked()
      cancelFetchLocked()
      cancelOffsetLoadLocked()
      dispatcher = Dispatchers.Default
      scope = CoroutineScope(SupervisorJob() + dispatcher)
      activeConsumers.clear()
      autoHiddenReasons.clear()
      _isAutoHidden.value = false
      isFeatureEnabled = true
      globalOffsetMs = 0
      currentTrack = null
      currentTrackKey = null
      lastLoadedTrackKey = null
      lastLoadedResult = LyricsResult.EMPTY
      hasFetchedForCurrentKey = false
      _offsetMs.value = 0
      _hasTrackOffsetOverride.value = false
      _nextLineAnimDurationMs.value = 260
      _detectedLanguage.value = "und"
      _lyricsSource.value = "LRCLIB"
      _uiState.value = LyricsUiState.Idle
      _isLoading.value = false
      _isSynced.value = false
      _lyricsLines.value = emptyList()
      _hasSyncedLyrics.value = false
      _currentLyricLine.value = null
      _currentLineIndex.value = -1
    }
    LyricsRepository.clearCache()
    LyricsRepository.clearTrackOffsetsForTesting()
    LyricsRepository.customFetcher = null
    LyricsRepository.customResultFetcher = null
    LyricsRepository.clockMsProvider = { System.currentTimeMillis() }
  }
}
