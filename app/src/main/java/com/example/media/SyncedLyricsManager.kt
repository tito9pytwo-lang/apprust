package com.example.media

import android.os.SystemClock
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

object SyncedLyricsManager {
  const val SYNC_INTERVAL_MS = 250L

  private val stateLock = Any()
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

  private val activeConsumers = mutableSetOf<String>()
  private val autoHiddenReasons = mutableSetOf<String>()
  private var isFeatureEnabled: Boolean = true
  private var currentTrack: MediaTrackInfo? = null
  private var currentTrackKey: String? = null
  private var lastLoadedTrackKey: String? = null
  private var lastLoadedResult: LyricsResult = LyricsResult.EMPTY
  private var hasFetchedForCurrentKey: Boolean = false
  private var fetchJob: Job? = null
  private var syncJob: Job? = null

  internal val isSyncLoopRunning: Boolean
    get() = synchronized(stateLock) { syncJob?.isActive == true }

  internal val activeConsumerCount: Int
    get() = synchronized(stateLock) { activeConsumers.size }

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

  fun setAutoHidden(reason: String, hidden: Boolean) {
    synchronized(stateLock) {
      val changed = if (hidden) autoHiddenReasons.add(reason) else autoHiddenReasons.remove(reason)
      if (!changed) return
      val nowHidden = autoHiddenReasons.isNotEmpty()
      _isAutoHidden.value = nowHidden
      if (nowHidden) {
        stopSyncLoopLocked()
        fetchJob?.cancel()
        fetchJob = null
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
        fetchJob?.cancel()
        fetchJob = null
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
      LyricsRepository.removeFromCache(track.artist, track.title)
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
        fetchJob?.cancel()
        fetchJob = null
        _isLoading.value = false
        currentTrack = null
        currentTrackKey = null
        hasFetchedForCurrentKey = false
        _lyricsLines.value = emptyList()
        _hasSyncedLyrics.value = false
        _isSynced.value = false
        _currentLyricLine.value = null
        _currentLineIndex.value = -1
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

      val newKey = LyricsRepository.buildCacheKey(track.artist, track.title)
      val trackChanged = newKey != currentTrackKey
      currentTrack = track

      if (trackChanged) {
        stopSyncLoopLocked()
        fetchJob?.cancel()
        fetchJob = null
        _isLoading.value = false
        currentTrackKey = newKey
        hasFetchedForCurrentKey = false

        // Restore immediately if we just loaded this exact track (e.g. brief session flicker on seek)
        val cached = LyricsRepository.getCachedResult(track.artist, track.title)
          ?: if (lastLoadedTrackKey == newKey && lastLoadedResult.isNotEmpty) lastLoadedResult else null

        if (cached != null) {
          applyResultLocked(newKey, cached)
        } else {
          _lyricsLines.value = emptyList()
          _hasSyncedLyrics.value = false
          _isSynced.value = false
          _currentLyricLine.value = null
          _currentLineIndex.value = -1
          ensureFetchIfEligibleLocked()
        }
      } else {
        // Same track: never clear already-loaded lyrics!
        if (_lyricsLines.value.isEmpty()) {
          val cached = LyricsRepository.getCachedResult(track.artist, track.title)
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
      // Safety net: restore cached lines if a concurrent flicker emptied state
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
  }

  private fun ensureFetchIfEligibleLocked(bypassCache: Boolean = false) {
    if (!isFeatureEnabled || activeConsumers.isEmpty() || autoHiddenReasons.isNotEmpty()) return
    val track = currentTrack ?: return
    val expectedKey = currentTrackKey ?: return
    if (!bypassCache && (hasFetchedForCurrentKey || fetchJob?.isActive == true)) return

    if (!bypassCache) {
      val cached = LyricsRepository.getCachedResult(track.artist, track.title)
      if (cached != null) {
        applyResultLocked(expectedKey, cached)
        updateCurrentLineLocked()
        reconcileSyncLoopLocked()
        return
      }
    }

    fetchJob?.cancel()
    _isLoading.value = true
    val artist = track.artist
    val title = track.title
    val durationMs = track.durationMs
    fetchJob = scope.launch {
      val result = LyricsRepository.fetchLyricsResult(artist, title, durationMs, bypassCache = bypassCache)
      synchronized(stateLock) {
        if (currentTrackKey != expectedKey) return@synchronized
        fetchJob = null
        applyResultLocked(expectedKey, result)
        updateCurrentLineLocked()
        reconcileSyncLoopLocked()
      }
    }
  }

  private fun updateCurrentLineLocked() {
    if (!isFeatureEnabled || autoHiddenReasons.isNotEmpty()) {
      _currentLyricLine.value = null
      return
    }
    val track = currentTrack
    val lines = _lyricsLines.value
    if (track == null || lines.isEmpty() || !_isSynced.value) {
      _currentLyricLine.value = null
      _currentLineIndex.value = -1
      return
    }
    val posMs = track.getEstimatedPositionMs()
    val idx = findActiveLineIndex(lines, posMs)
    _currentLineIndex.value = idx
    _currentLyricLine.value = if (idx in lines.indices) lines[idx].text else null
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
      fetchJob?.cancel()
      fetchJob = null
      _isLoading.value = false
      dispatcher = testDispatcher
      scope = CoroutineScope(SupervisorJob() + testDispatcher)
    }
  }

  internal fun resetForTesting() {
    synchronized(stateLock) {
      stopSyncLoopLocked()
      fetchJob?.cancel()
      fetchJob = null
      activeConsumers.clear()
      autoHiddenReasons.clear()
      _isAutoHidden.value = false
      isFeatureEnabled = true
      currentTrack = null
      currentTrackKey = null
      lastLoadedTrackKey = null
      lastLoadedResult = LyricsResult.EMPTY
      hasFetchedForCurrentKey = false
      _isLoading.value = false
      _isSynced.value = false
      _lyricsLines.value = emptyList()
      _hasSyncedLyrics.value = false
      _currentLyricLine.value = null
      _currentLineIndex.value = -1
    }
    LyricsRepository.clearCache()
    LyricsRepository.customFetcher = null
    LyricsRepository.customResultFetcher = null
    LyricsRepository.clockMsProvider = { System.currentTimeMillis() }
  }
}
