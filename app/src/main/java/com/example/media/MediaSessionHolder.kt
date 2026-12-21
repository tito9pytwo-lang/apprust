package com.example.media

import android.content.Context
import android.media.MediaMetadata
import android.media.Rating
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.SystemClock
import android.util.Log
import com.example.engine.CapsuleEngineBridge
import com.example.engine.EngineEventType
import com.example.engine.EnginePriority
import com.example.island.IslandStateManager
import kotlinx.coroutines.CoroutineExceptionHandler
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
import java.util.Locale

data class FavoriteStatus(
  val isSupported: Boolean = false,
  val isLiked: Boolean = false
)

data class ToggleLikeResult(
  val supported: Boolean,
  val newLikedState: Boolean?,
  val messageAr: String
)

data class RepeatToggleResult(
  val mode: Int,
  val usedNativeAction: Boolean,
  val messageAr: String
)

object MediaSessionHolder {
  private const val TAG = "MediaSessionHolder"

  const val REPEAT_MODE_OFF = 0
  const val REPEAT_MODE_ALL = 1
  const val REPEAT_MODE_ONE = 2
  private const val AUTO_REPEAT_COOLDOWN_MS = 3_200L
  private const val MANUAL_SKIP_GRACE_MS = 4_000L
  private const val PRE_END_SEEK_WINDOW_MS = 1_800L
  private const val MIN_REPEATABLE_DURATION_MS = 5_000L

  private val _currentTrack = MutableStateFlow<MediaTrackInfo?>(null)
  val currentTrack: StateFlow<MediaTrackInfo?> = _currentTrack.asStateFlow()

  private val _isListenerConnected = MutableStateFlow(false)
  val isListenerConnected: StateFlow<Boolean> = _isListenerConnected.asStateFlow()

  private val _repeatMode = MutableStateFlow(REPEAT_MODE_OFF)
  val repeatMode: StateFlow<Int> = _repeatMode.asStateFlow()

  private var activeController: MediaController? = null
  private var activeControllerTokenId: Long = 0L
  private var isDemoMode: Boolean = false

  private data class LockedTrackIdentity(
    val packageName: String,
    val title: String,
    val artist: String,
    val durationMs: Long
  ) {
    fun matches(track: MediaTrackInfo?): Boolean {
      if (track == null) return false
      if (packageName != track.packageName) return false
      if (title.isBlank() || track.title.isBlank()) return false
      return title.equals(track.title, ignoreCase = true) &&
        artist.equals(track.artist, ignoreCase = true)
    }
  }

  private var repeatLockedTrack: LockedTrackIdentity? = null
  private var lastObservedTrack: MediaTrackInfo? = null
  private var lastAutoRepeatTriggerElapsedMs: Long = 0L
  private var manualSkipGraceUntilElapsedMs: Long = 0L
  private var staleEndGuardUntilElapsedMs: Long = 0L

  @Volatile
  var lastMediaInteractionElapsedMs: Long = 0L
    private set

  @Volatile
  var lastMediaInteractionPackage: String = ""
    private set

  @Volatile
  var lastActiveMediaPackage: String = ""
    private set

  fun markMediaInteraction(packageName: String = activeController?.packageName ?: _currentTrack.value?.packageName.orEmpty()) {
    lastMediaInteractionElapsedMs = SystemClock.elapsedRealtime()
    if (packageName.isNotBlank()) {
      lastMediaInteractionPackage = packageName
      lastActiveMediaPackage = packageName
    }
  }

  private val scopeExceptionHandler = CoroutineExceptionHandler { _, throwable ->
    Log.e(TAG, "Uncaught exception in MediaSessionHolder scope", throwable)
  }
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main + scopeExceptionHandler)
  private var progressTickerJob: Job? = null
  private var likeResyncJob: Job? = null
  private var pendingRevertJob: Job? = null

  fun setListenerConnected(connected: Boolean) {
    _isListenerConnected.value = connected
  }

  fun updateActiveController(controller: MediaController?) {
    if (isDemoMode && controller != null) {
      isDemoMode = false
    }
    val prevPkg = activeController?.packageName
    val nextPkg = controller?.packageName
    activeController = controller
    activeControllerTokenId = controller?.let {
      runCatching { System.identityHashCode(it.sessionToken).toLong() }.getOrDefault(0L)
    } ?: 0L
    if (controller == null && !isDemoMode) {
      likeResyncJob?.cancel()
      pendingRevertJob?.cancel()
      repeatLockedTrack = null
      lastObservedTrack = null
      staleEndGuardUntilElapsedMs = 0L
      _repeatMode.value = REPEAT_MODE_OFF
      _currentTrack.value = null
      stopTicker()
      SyncedLyricsManager.onTrackUpdated(null)
      IslandStateManager.onObservedMediaPlayback(null)
      CapsuleEngineBridge.dispatch(
        type = EngineEventType.MUSIC_STOPPED,
        priority = EnginePriority.HIGH
      )
    } else if (!prevPkg.isNullOrBlank() && !nextPkg.isNullOrBlank() && prevPkg != nextPkg) {
      pendingRevertJob?.cancel()
      repeatLockedTrack = null
      lastObservedTrack = null
      staleEndGuardUntilElapsedMs = 0L
      _repeatMode.value = REPEAT_MODE_OFF
    }
  }

  fun updateTrackInfo(rawTrackInfo: MediaTrackInfo?) {
    if (isDemoMode && rawTrackInfo != null) {
      isDemoMode = false
    }
    val now = SystemClock.elapsedRealtime()
    val prevTrack = lastObservedTrack ?: _currentTrack.value
    val trackInfo = if (rawTrackInfo != null &&
      _repeatMode.value == REPEAT_MODE_ONE &&
      rawTrackInfo.durationMs >= MIN_REPEATABLE_DURATION_MS
    ) {
      if (now < staleEndGuardUntilElapsedMs &&
        repeatLockedTrack?.matches(rawTrackInfo) == true &&
        rawTrackInfo.currentPositionMs > (rawTrackInfo.durationMs / 2L)
      ) {
        rawTrackInfo.copy(
          currentPositionMs = 0L,
          isPlaying = true,
          lastUpdateTime = now
        )
      } else {
        if (rawTrackInfo.currentPositionMs <= (rawTrackInfo.durationMs / 2L)) {
          staleEndGuardUntilElapsedMs = 0L
        }
        rawTrackInfo
      }
    } else {
      rawTrackInfo
    }

    if (trackInfo != null && _repeatMode.value == REPEAT_MODE_ONE) {
      val locked = repeatLockedTrack
      val inManualSkipGrace = now <= manualSkipGraceUntilElapsedMs
      if (locked == null || inManualSkipGrace) {
        if (trackInfo.title.isNotBlank() && trackInfo.title != "Unknown Track") {
          repeatLockedTrack = LockedTrackIdentity(
            packageName = trackInfo.packageName,
            title = trackInfo.title,
            artist = trackInfo.artist,
            durationMs = trackInfo.durationMs
          )
        }
      } else if (locked.packageName == trackInfo.packageName && !locked.matches(trackInfo)) {
        // Track changed while Repeat One was active.
        val prevWasNearEnd = isTrackNearEnd(prevTrack)
        val cooldownReady = lastAutoRepeatTriggerElapsedMs <= 0L ||
          (now - lastAutoRepeatTriggerElapsedMs) >= AUTO_REPEAT_COOLDOWN_MS
        if (prevTrack != null && locked.matches(prevTrack) && prevWasNearEnd && cooldownReady) {
          // Player auto-advanced at song end — bring it back to repeat the locked track.
          lastAutoRepeatTriggerElapsedMs = now
          triggerRevertToPreviousTrack(trackInfo.packageName)
        } else {
          // User skipped manually inside the player app mid-song -> follow user's newly chosen song.
          repeatLockedTrack = LockedTrackIdentity(
            packageName = trackInfo.packageName,
            title = trackInfo.title,
            artist = trackInfo.artist,
            durationMs = trackInfo.durationMs
          )
        }
      }
    }

    val trackChanged = trackInfo != null && (
      prevTrack == null ||
        !prevTrack.title.equals(trackInfo.title, ignoreCase = true) ||
        !prevTrack.artist.equals(trackInfo.artist, ignoreCase = true) ||
        prevTrack.packageName != trackInfo.packageName
      )
    if (trackChanged && trackInfo != null) {
      markMediaInteraction(trackInfo.packageName)
    } else if (trackInfo != null && trackInfo.packageName.isNotBlank()) {
      lastActiveMediaPackage = trackInfo.packageName
    }

    lastObservedTrack = trackInfo
    _currentTrack.value = trackInfo
    SyncedLyricsManager.onTrackUpdated(trackInfo)
    IslandStateManager.onObservedMediaPlayback(trackInfo)
    dispatchMediaSnapshotToEngine(prevTrack, trackInfo)
    if (trackInfo?.isPlaying == true) {
      startTicker()
    } else {
      stopTicker()
    }
  }

  private fun buildMediaFlagBits(track: MediaTrackInfo): Int {
    var bits = 0
    if (track.isPlaying) bits = bits or 1
    if (track.canSeek) bits = bits or 2
    if (track.isFavorite) bits = bits or 4
    val speedMilli = (track.playbackSpeed * 1000f).toInt().coerceIn(250, 4000)
    bits = bits or ((speedMilli and 0xFFFF) shl 8)
    bits = bits or ((_repeatMode.value and 0xF) shl 24)
    return bits
  }

  private fun dispatchMediaSnapshotToEngine(prevTrack: MediaTrackInfo?, nextTrack: MediaTrackInfo?) {
    if (nextTrack == null) {
      if (prevTrack != null) {
        CapsuleEngineBridge.dispatch(
          type = EngineEventType.MUSIC_STOPPED,
          priority = EnginePriority.HIGH
        )
      }
      return
    }
    val trackChanged = prevTrack != null && (
      !prevTrack.title.equals(nextTrack.title, ignoreCase = true) ||
        !prevTrack.artist.equals(nextTrack.artist, ignoreCase = true) ||
        prevTrack.packageName != nextTrack.packageName
      )
    when {
      prevTrack == null -> {
        CapsuleEngineBridge.dispatch(
          type = EngineEventType.MUSIC_STARTED,
          priority = EnginePriority.HIGH,
          arg0 = nextTrack.currentPositionMs,
          arg1 = nextTrack.durationMs,
          arg2 = activeControllerTokenId,
          flagBits = buildMediaFlagBits(nextTrack),
          strA = nextTrack.packageName,
          strB = nextTrack.appName,
          strC = nextTrack.title,
          strD = nextTrack.artist
        )
      }
      trackChanged -> {
        CapsuleEngineBridge.dispatch(
          type = EngineEventType.TRACK_CHANGED,
          priority = EnginePriority.HIGH,
          arg0 = nextTrack.currentPositionMs,
          arg1 = nextTrack.durationMs,
          arg2 = activeControllerTokenId,
          flagBits = buildMediaFlagBits(nextTrack),
          strA = nextTrack.packageName,
          strB = nextTrack.appName,
          strC = nextTrack.title,
          strD = nextTrack.artist
        )
      }
      !prevTrack.isPlaying && nextTrack.isPlaying -> {
        CapsuleEngineBridge.dispatch(
          type = EngineEventType.MUSIC_RESUMED,
          priority = EnginePriority.HIGH,
          arg0 = nextTrack.currentPositionMs,
          arg1 = nextTrack.durationMs,
          arg2 = activeControllerTokenId,
          flagBits = buildMediaFlagBits(nextTrack),
          strA = nextTrack.packageName,
          strB = nextTrack.appName,
          strC = nextTrack.title,
          strD = nextTrack.artist
        )
      }
      prevTrack.isPlaying && !nextTrack.isPlaying -> {
        CapsuleEngineBridge.dispatch(
          type = EngineEventType.MUSIC_PAUSED,
          priority = EnginePriority.HIGH,
          arg0 = nextTrack.currentPositionMs
        )
      }
      else -> {
        CapsuleEngineBridge.dispatch(
          type = EngineEventType.PLAYBACK_PROGRESS,
          priority = EnginePriority.LOW,
          arg0 = nextTrack.currentPositionMs,
          arg1 = nextTrack.durationMs,
          arg2 = activeControllerTokenId
        )
      }
    }
  }

  private fun tokenizeActionDescriptor(actionId: String, name: String): String {
    val splitCamel = "$actionId $name".replace(Regex("([a-z])([A-Z])"), "$1 $2")
    return splitCamel.replace(Regex("[_\\-./:]"), " ").lowercase(Locale.US)
  }

  internal fun isLikeCustomActionDescriptor(actionId: String, name: String): Boolean {
    val tokens = tokenizeActionDescriptor(actionId, name)
    if (tokens.isBlank()) return false

    val excludedTokens = listOf(
      "dislike", "thumb down", "thumbs down", "thumbsdown", "downvote",
      "shuffle", "repeat", "queue", "sleep", "speed", "forward", "rewind",
      "replay", "skip", "share", "cast", "لم يعجبني", "عدم الإعجاب", "عشوائي", "تكرار"
    )
    if (excludedTokens.any { tokens.contains(it) }) return false

    val positivePhrases = listOf(
      "heart", "favorite", "favourite", "thumb up", "thumbs up", "thumbsup",
      "upvote", "liked songs", "to collection", "from collection",
      "your library", "from library", "to library",
      "إعجاب", "أعجبني", "المفضلة", "تفضيل"
    )
    if (positivePhrases.any { tokens.contains(it) }) return true

    return Regex("""\b(like|unlike|liked|love|unlove|fav|unfav|save|unsave|saved)\b""")
      .containsMatchIn(tokens)
  }

  internal fun inferLikedFromCustomActionDescriptor(actionId: String, name: String): Boolean? {
    if (!isLikeCustomActionDescriptor(actionId, name)) return null
    val tokens = tokenizeActionDescriptor(actionId, name)

    val explicitlyUnlikedMarkers = listOf(
      "unselected", "unfilled", "not liked", "not saved", "not added", "outline", "غير مفضلة"
    )
    if (explicitlyUnlikedMarkers.any { tokens.contains(it) }) return false

    val cleaned = tokens
      .replace("liked songs", " ")
      .replace("add to", " ")
      .replace("save to", " ")

    val likedMarkers = listOf(
      "remove", "unlike", "unfav", "unheart", "unsave", "undo",
      "in collection", "in library", "added", "already liked", "is liked",
      "selected", "filled", "heart on", "thumb on", "like on", "liked true",
      "إزالة", "حذف", "إلغاء الإعجاب", "تم الإعجاب"
    )
    if (likedMarkers.any { cleaned.contains(it) }) return true

    return false
  }

  internal fun inferLikedFromRating(userRating: Rating?): Boolean? {
    if (userRating == null) return null
    if (!userRating.isRated) return false
    return when (userRating.ratingStyle) {
      Rating.RATING_HEART -> userRating.hasHeart()
      Rating.RATING_THUMB_UP_DOWN -> userRating.isThumbUp
      Rating.RATING_3_STARS, Rating.RATING_4_STARS, Rating.RATING_5_STARS -> userRating.starRating > 0f
      Rating.RATING_PERCENTAGE -> userRating.percentRating > 0f
      else -> null
    }
  }

  internal fun resolveFavoriteStatusFromSignals(
    customActions: List<Pair<String, String>>,
    ratingType: Int,
    userRating: Rating?
  ): FavoriteStatus {
    val matchedAction = customActions.firstOrNull { (id, name) ->
      isLikeCustomActionDescriptor(id, name)
    }
    val hasCustomLike = matchedAction != null
    val supportsRatingApi = ratingType != Rating.RATING_NONE
    if (!hasCustomLike && !supportsRatingApi) {
      return FavoriteStatus(isSupported = false, isLiked = false)
    }

    val customLiked = matchedAction?.let { (id, name) ->
      inferLikedFromCustomActionDescriptor(id, name)
    }
    val ratingLiked = inferLikedFromRating(userRating)

    val effectiveLiked = when {
      customLiked == true -> true
      ratingLiked != null -> ratingLiked
      customLiked != null -> customLiked
      else -> false
    }
    return FavoriteStatus(isSupported = true, isLiked = effectiveLiked)
  }

  fun resolveFavoriteStatus(controller: MediaController?): FavoriteStatus {
    if (controller == null) return FavoriteStatus()
    val customActions = controller.playbackState?.customActions.orEmpty().map { ca ->
      (ca.action ?: "") to (ca.name?.toString() ?: "")
    }
    val ratingType = runCatching { controller.ratingType }.getOrDefault(Rating.RATING_NONE)
    val userRating = runCatching {
      controller.metadata?.getRating(MediaMetadata.METADATA_KEY_USER_RATING)
    }.getOrNull()
    return resolveFavoriteStatusFromSignals(customActions, ratingType, userRating)
  }

  private fun findLikeCustomAction(controller: MediaController): PlaybackState.CustomAction? {
    val actions = controller.playbackState?.customActions ?: return null
    return actions.firstOrNull { ca ->
      isLikeCustomActionDescriptor(ca.action ?: "", ca.name?.toString() ?: "")
    }
  }

  private fun buildRatingForToggle(ratingType: Int, targetLiked: Boolean): Rating? {
    return when (ratingType) {
      Rating.RATING_HEART -> Rating.newHeartRating(targetLiked)
      Rating.RATING_THUMB_UP_DOWN -> Rating.newThumbRating(targetLiked)
      Rating.RATING_3_STARS -> Rating.newStarRating(Rating.RATING_3_STARS, if (targetLiked) 3f else 0f)
      Rating.RATING_4_STARS -> Rating.newStarRating(Rating.RATING_4_STARS, if (targetLiked) 4f else 0f)
      Rating.RATING_5_STARS -> Rating.newStarRating(Rating.RATING_5_STARS, if (targetLiked) 5f else 0f)
      Rating.RATING_PERCENTAGE -> Rating.newPercentageRating(if (targetLiked) 100f else 0f)
      else -> null
    }
  }

  fun refreshFavoriteStateFromController() {
    if (isDemoMode) return
    val controller = activeController ?: return
    val cur = _currentTrack.value ?: return
    val status = resolveFavoriteStatus(controller)
    if (cur.isFavoriteSupported != status.isSupported || cur.isFavorite != status.isLiked) {
      _currentTrack.value = cur.copy(
        isFavoriteSupported = status.isSupported,
        isFavorite = status.isLiked
      )
    }
  }

  private fun schedulePostLikeResync(controller: MediaController) {
    likeResyncJob?.cancel()
    likeResyncJob = scope.launch {
      delay(350L)
      if (activeController === controller) refreshFavoriteStateFromController()
      delay(700L)
      if (activeController === controller) refreshFavoriteStateFromController()
    }
  }

  fun toggleFavoriteOnActiveSession(): ToggleLikeResult {
    if (isDemoMode) {
      return ToggleLikeResult(
        supported = false,
        newLikedState = null,
        messageAr = "زر الإعجاب غير مدعوم في وضع المعاينة"
      )
    }
    val controller = activeController ?: return ToggleLikeResult(
      supported = false,
      newLikedState = null,
      messageAr = "لا يوجد مشغل موسيقى نشط حالياً"
    )
    val curTrack = _currentTrack.value
    val appLabel = curTrack?.appName?.takeIf { it.isNotBlank() } ?: "التطبيق"
    val currentStatus = resolveFavoriteStatus(controller)
    val customAction = findLikeCustomAction(controller)

    if (customAction != null) {
      return try {
        controller.transportControls?.sendCustomAction(customAction, customAction.extras)
        val nextLiked = !currentStatus.isLiked
        if (curTrack != null) {
          _currentTrack.value = curTrack.copy(
            isFavoriteSupported = true,
            isFavorite = nextLiked
          )
        }
        schedulePostLikeResync(controller)
        ToggleLikeResult(
          supported = true,
          newLikedState = nextLiked,
          messageAr = if (nextLiked) "تمت الإضافة إلى المفضلة في $appLabel" else "تمت الإزالة من المفضلة في $appLabel"
        )
      } catch (e: Exception) {
        Log.e(TAG, "sendCustomAction like error", e)
        ToggleLikeResult(
          supported = false,
          newLikedState = null,
          messageAr = "تعذر إرسال أمر الإعجاب إلى $appLabel"
        )
      }
    }

    val ratingType = runCatching { controller.ratingType }.getOrDefault(Rating.RATING_NONE)
    val nextLiked = !currentStatus.isLiked
    val targetRating = buildRatingForToggle(ratingType, nextLiked)
    if (ratingType != Rating.RATING_NONE && targetRating != null) {
      return try {
        controller.transportControls?.setRating(targetRating)
        if (curTrack != null) {
          _currentTrack.value = curTrack.copy(
            isFavoriteSupported = true,
            isFavorite = nextLiked
          )
        }
        schedulePostLikeResync(controller)
        ToggleLikeResult(
          supported = true,
          newLikedState = nextLiked,
          messageAr = if (nextLiked) "تمت الإضافة إلى المفضلة في $appLabel" else "تمت الإزالة من المفضلة في $appLabel"
        )
      } catch (e: Exception) {
        Log.e(TAG, "setRating error", e)
        ToggleLikeResult(
          supported = false,
          newLikedState = null,
          messageAr = "تعذر إرسال التقييم إلى $appLabel"
        )
      }
    }

    if (curTrack != null && (curTrack.isFavoriteSupported || curTrack.isFavorite)) {
      _currentTrack.value = curTrack.copy(isFavoriteSupported = false, isFavorite = false)
    }
    return ToggleLikeResult(
      supported = false,
      newLikedState = null,
      messageAr = "زر الإعجاب غير مدعوم في $appLabel"
    )
  }

  internal fun isRepeatCustomActionDescriptor(actionId: String, name: String): Boolean {
    val tokens = tokenizeActionDescriptor(actionId, name)
    if (tokens.isBlank()) return false

    val excludedTokens = listOf(
      "shuffle", "like", "heart", "favorite", "favourite", "thumb",
      "skip", "next", "prev", "forward", "rewind", "sleep", "speed",
      "replay 10", "replay 15", "replay 30", "replay 5", "replay10", "replay15", "replay30",
      "عشوائي", "إعجاب", "مفضلة"
    )
    if (excludedTokens.any { tokens.contains(it) }) return false

    if (tokens.contains("تكرار") || tokens.contains("اعادة تشغيل") || tokens.contains("إعادة تشغيل")) {
      return true
    }
    return Regex("""\b(repeat|repeat_mode|repeat_one|repeat_all|loop)\b""")
      .containsMatchIn(tokens)
  }

  internal fun inferRepeatModeFromCustomActionDescriptor(actionId: String, name: String): Int? {
    if (!isRepeatCustomActionDescriptor(actionId, name)) return null
    val tokens = tokenizeActionDescriptor(actionId, name)
    if (tokens.contains("off") || tokens.contains("none") || tokens.contains("disable") ||
      tokens.contains("disabled") || tokens.contains("إيقاف") || tokens.contains("ايقاف") || tokens.contains("معطل")
    ) {
      return REPEAT_MODE_OFF
    }
    if (Regex("""\b(one|single|track|song)\b""").containsMatchIn(tokens) ||
      tokens.contains("واحدة") || tokens.contains("أغنية") || tokens.contains("اغنيه")
    ) {
      return REPEAT_MODE_ONE
    }
    if (Regex("""\b(all|queue|playlist|list|on)\b""").containsMatchIn(tokens) ||
      tokens.contains("الكل") || tokens.contains("قائمة")
    ) {
      return REPEAT_MODE_ALL
    }
    return null
  }

  private fun findRepeatCustomAction(controller: MediaController): PlaybackState.CustomAction? {
    val actions = controller.playbackState?.customActions ?: return null
    return actions.firstOrNull { ca ->
      isRepeatCustomActionDescriptor(ca.action ?: "", ca.name?.toString() ?: "")
    }
  }

  private fun isTrackNearEnd(track: MediaTrackInfo?): Boolean {
    if (track == null || track.durationMs < MIN_REPEATABLE_DURATION_MS) return false
    val estimated = track.getEstimatedPositionMs()
    val remaining = track.durationMs - estimated
    val fraction = estimated.toFloat() / track.durationMs.toFloat()
    return remaining <= 8_000L || fraction >= 0.85f
  }

  fun cycleRepeatMode(): RepeatToggleResult {
    val curMode = _repeatMode.value
    val curTrack = _currentTrack.value

    if (isDemoMode) {
      val nextMode = if (curMode == REPEAT_MODE_OFF) REPEAT_MODE_ONE else REPEAT_MODE_OFF
      _repeatMode.value = nextMode
      lastAutoRepeatTriggerElapsedMs = 0L
      repeatLockedTrack = if (nextMode == REPEAT_MODE_ONE && curTrack != null) {
        LockedTrackIdentity(curTrack.packageName, curTrack.title, curTrack.artist, curTrack.durationMs)
      } else {
        null
      }
      return RepeatToggleResult(
        mode = nextMode,
        usedNativeAction = false,
        messageAr = if (nextMode == REPEAT_MODE_ONE) "تم تفعيل تكرار الأغنية الحالية 🔂" else "تم إيقاف التكرار"
      )
    }

    val controller = activeController ?: return RepeatToggleResult(
      mode = REPEAT_MODE_OFF,
      usedNativeAction = false,
      messageAr = "لا يوجد مشغل موسيقى نشط حالياً"
    )

    val repeatAction = findRepeatCustomAction(controller)
    var sentNative = false
    val nextMode = if (repeatAction != null) {
      // First press always enters Repeat One so single-song loop is active immediately.
      val desired = when (curMode) {
        REPEAT_MODE_OFF -> REPEAT_MODE_ONE
        REPEAT_MODE_ONE -> REPEAT_MODE_ALL
        else -> REPEAT_MODE_OFF
      }
      val inferredNative = inferRepeatModeFromCustomActionDescriptor(
        repeatAction.action ?: "",
        repeatAction.name?.toString() ?: ""
      )
      if (inferredNative != desired) {
        sentNative = try {
          controller.transportControls?.sendCustomAction(repeatAction, repeatAction.extras)
          true
        } catch (e: Exception) {
          Log.e(TAG, "sendCustomAction repeat error", e)
          false
        }
      }
      desired
    } else {
      // Players without native Repeat CustomAction go directly Off <-> Repeat Current Track (Repeat One).
      if (curMode == REPEAT_MODE_OFF) REPEAT_MODE_ONE else REPEAT_MODE_OFF
    }

    _repeatMode.value = nextMode
    lastAutoRepeatTriggerElapsedMs = 0L
    manualSkipGraceUntilElapsedMs = 0L
    staleEndGuardUntilElapsedMs = 0L
    pendingRevertJob?.cancel()

    repeatLockedTrack = if (nextMode == REPEAT_MODE_ONE && curTrack != null && curTrack.title.isNotBlank()) {
      LockedTrackIdentity(curTrack.packageName, curTrack.title, curTrack.artist, curTrack.durationMs)
    } else {
      null
    }

    val appLabel = curTrack?.appName?.takeIf { it.isNotBlank() } ?: "التطبيق"
    val canControlLoop = sentNative || canSeek() || canSkipPrevious() || (controller.playbackState?.actions ?: 0L) == 0L
    val message = when (nextMode) {
      REPEAT_MODE_ONE -> {
        if (canControlLoop) {
          "تم تفعيل تكرار الأغنية الحالية 🔂"
        } else {
          "التكرار مقيد من $appLabel — سيتم التكرار عند التوفر"
        }
      }
      REPEAT_MODE_ALL -> "تم تفعيل تكرار القائمة 🔁"
      else -> "تم إيقاف التكرار"
    }

    if (curTrack?.isPlaying == true) {
      startTicker()
    }
    return RepeatToggleResult(mode = nextMode, usedNativeAction = sentNative, messageAr = message)
  }

  internal fun shouldAutoRepeatAtPosition(
    repeatMode: Int,
    track: MediaTrackInfo?,
    estimatedPosMs: Long,
    nowElapsedMs: Long
  ): Boolean {
    if (repeatMode != REPEAT_MODE_ONE || track == null || !track.isPlaying) return false
    if (track.durationMs < MIN_REPEATABLE_DURATION_MS) return false
    if (lastAutoRepeatTriggerElapsedMs > 0L && nowElapsedMs - lastAutoRepeatTriggerElapsedMs < AUTO_REPEAT_COOLDOWN_MS) return false
    return estimatedPosMs >= (track.durationMs - PRE_END_SEEK_WINDOW_MS)
  }

  private fun restartCurrentTrackFromBeginning(track: MediaTrackInfo, ensurePlay: Boolean = true) {
    val now = SystemClock.elapsedRealtime()
    lastAutoRepeatTriggerElapsedMs = now
    staleEndGuardUntilElapsedMs = now + 1_800L

    if (isDemoMode) {
      val restarted = track.copy(
        currentPositionMs = 0L,
        isPlaying = true,
        lastUpdateTime = now
      )
      lastObservedTrack = restarted
      _currentTrack.value = restarted
      IslandStateManager.onObservedMediaPlayback(restarted)
      return
    }

    val controller = activeController ?: return
    try {
      val actions = controller.playbackState?.actions ?: 0L
      val allowSeek = (actions and PlaybackState.ACTION_SEEK_TO) != 0L || actions == 0L
      if (allowSeek) {
        controller.transportControls?.seekTo(0L)
        if (ensurePlay && controller.playbackState?.state != PlaybackState.STATE_PLAYING) {
          controller.transportControls?.play()
        }
        val restarted = track.copy(
          currentPositionMs = 0L,
          isPlaying = true,
          lastUpdateTime = now
        )
        lastObservedTrack = restarted
        _currentTrack.value = restarted
        startTicker()
      } else if ((actions and PlaybackState.ACTION_SKIP_TO_PREVIOUS) != 0L) {
        controller.transportControls?.skipToPrevious()
        if (ensurePlay && controller.playbackState?.state != PlaybackState.STATE_PLAYING) {
          controller.transportControls?.play()
        }
        val restarted = track.copy(
          currentPositionMs = 0L,
          isPlaying = true,
          lastUpdateTime = now
        )
        lastObservedTrack = restarted
        _currentTrack.value = restarted
        startTicker()
      }
    } catch (e: Exception) {
      Log.e(TAG, "restartCurrentTrackFromBeginning error", e)
    }
  }

  private fun triggerRevertToPreviousTrack(expectedPackage: String) {
    val controller = activeController ?: return
    val actions = controller.playbackState?.actions ?: 0L
    if ((actions and PlaybackState.ACTION_SKIP_TO_PREVIOUS) == 0L && actions != 0L) return

    pendingRevertJob?.cancel()
    pendingRevertJob = scope.launch {
      try {
        if (activeController?.packageName != expectedPackage || _repeatMode.value != REPEAT_MODE_ONE) return@launch
        staleEndGuardUntilElapsedMs = SystemClock.elapsedRealtime() + 1_800L
        activeController?.transportControls?.skipToPrevious()
        delay(320L)
        val cur = _currentTrack.value
        val curController = activeController
        if (curController != null && curController.packageName == expectedPackage && _repeatMode.value == REPEAT_MODE_ONE) {
          val curActions = curController.playbackState?.actions ?: 0L
          val allowSeek = (curActions and PlaybackState.ACTION_SEEK_TO) != 0L || curActions == 0L
          if (allowSeek && (cur?.currentPositionMs ?: 0L) > 2_500L) {
            curController.transportControls?.seekTo(0L)
          }
          if (curController.playbackState?.state != PlaybackState.STATE_PLAYING) {
            curController.transportControls?.play()
          }
        }
      } catch (e: Exception) {
        Log.e(TAG, "triggerRevertToPreviousTrack error", e)
      }
    }
  }

  /**
   * Called by NotificationListenerService when a controller transitions to paused/stopped near track end.
   * Returns true if Repeat One caught the end and restarted playback so the service preserves the session.
   */
  fun tryRepeatBeforeSessionStop(
    controller: MediaController?,
    state: PlaybackState?,
    metadata: MediaMetadata?
  ): Boolean {
    if (_repeatMode.value != REPEAT_MODE_ONE || controller == null || isDemoMode) return false
    val st = state?.state ?: return false
    if (st != PlaybackState.STATE_PAUSED &&
      st != PlaybackState.STATE_STOPPED &&
      st != PlaybackState.STATE_NONE &&
      st != PlaybackState.STATE_ERROR
    ) return false

    val durationMs = (metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L)
      .takeIf { it > 0L }
      ?: _currentTrack.value?.durationMs
      ?: 0L
    if (durationMs < MIN_REPEATABLE_DURATION_MS) return false

    val estimatedPos = _currentTrack.value
      ?.takeIf { it.packageName == controller.packageName }
      ?.getEstimatedPositionMs()
      ?: 0L
    val effectivePos = maxOf(state.position, estimatedPos)
    val now = SystemClock.elapsedRealtime()
    if (effectivePos < durationMs - 4_500L) return false
    if (lastAutoRepeatTriggerElapsedMs > 0L && now - lastAutoRepeatTriggerElapsedMs < AUTO_REPEAT_COOLDOWN_MS) return true

    val cur = _currentTrack.value ?: MediaTrackInfo(
      title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "",
      artist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: "",
      durationMs = durationMs,
      currentPositionMs = effectivePos,
      isPlaying = false,
      packageName = controller.packageName ?: ""
    )
    activeController = controller
    restartCurrentTrackFromBeginning(cur, ensurePlay = true)
    return true
  }

  private fun startTicker() {
    progressTickerJob?.cancel()
    progressTickerJob = scope.launch {
      while (isActive) {
        val preCurrent = _currentTrack.value
        val preRemaining = if (preCurrent != null && preCurrent.durationMs >= MIN_REPEATABLE_DURATION_MS) {
          preCurrent.durationMs - preCurrent.getEstimatedPositionMs()
        } else {
          Long.MAX_VALUE
        }
        val stepDelay = if (_repeatMode.value == REPEAT_MODE_ONE && preRemaining in 0L..5_500L) 250L else 1000L
        delay(stepDelay)

        val current = _currentTrack.value ?: break
        if (!current.isPlaying) break
        val now = SystemClock.elapsedRealtime()
        val estimated = current.getEstimatedPositionMs()

        if (shouldAutoRepeatAtPosition(_repeatMode.value, current, estimated, now)) {
          restartCurrentTrackFromBeginning(current, ensurePlay = true)
          continue
        }

        val updated = current.copy(
          currentPositionMs = estimated,
          lastUpdateTime = now
        )
        lastObservedTrack = updated
        _currentTrack.value = updated
        CapsuleEngineBridge.dispatch(
          type = EngineEventType.PLAYBACK_PROGRESS,
          priority = EnginePriority.LOW,
          arg0 = estimated,
          arg1 = current.durationMs,
          arg2 = activeControllerTokenId
        )
      }
    }
  }

  private fun stopTicker() {
    progressTickerJob?.cancel()
    progressTickerJob = null
  }

  fun canSeek(): Boolean {
    if (isDemoMode) return true
    val actions = activeController?.playbackState?.actions ?: 0L
    return (actions and PlaybackState.ACTION_SEEK_TO) != 0L
  }

  fun canSkipNext(): Boolean {
    if (isDemoMode) return true
    val actions = activeController?.playbackState?.actions ?: 0L
    return (actions and PlaybackState.ACTION_SKIP_TO_NEXT) != 0L
  }

  fun canSkipPrevious(): Boolean {
    if (isDemoMode) return true
    val actions = activeController?.playbackState?.actions ?: 0L
    return (actions and PlaybackState.ACTION_SKIP_TO_PREVIOUS) != 0L
  }

  fun play() {
    markMediaInteraction()
    if (isDemoMode) {
      val cur = _currentTrack.value ?: return
      val updated = cur.copy(isPlaying = true, lastUpdateTime = SystemClock.elapsedRealtime())
      lastObservedTrack = updated
      _currentTrack.value = updated
      SyncedLyricsManager.onTrackUpdated(updated)
      CapsuleEngineBridge.dispatch(
        type = EngineEventType.MUSIC_RESUMED,
        priority = EnginePriority.HIGH,
        arg0 = updated.currentPositionMs,
        arg1 = updated.durationMs,
        arg2 = 0L,
        flagBits = buildMediaFlagBits(updated),
        strA = updated.packageName,
        strB = updated.appName,
        strC = updated.title,
        strD = updated.artist
      )
      startTicker()
      return
    }
    val controller = activeController ?: return
    try {
      val actions = controller.playbackState?.actions ?: 0L
      if ((actions and PlaybackState.ACTION_PLAY) != 0L || actions == 0L) {
        controller.transportControls?.play()
      } else if ((actions and PlaybackState.ACTION_PLAY_PAUSE) != 0L) {
        controller.dispatchMediaButtonEvent(
          android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_MEDIA_PLAY)
        )
        controller.dispatchMediaButtonEvent(
          android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_MEDIA_PLAY)
        )
      } else {
        controller.transportControls?.play()
      }
    } catch (e: Exception) {
      Log.e(TAG, "play() error", e)
    }
  }

  fun pause() {
    markMediaInteraction()
    val cur = _currentTrack.value
    if (cur != null) {
      val updated = cur.copy(
        isPlaying = false,
        currentPositionMs = cur.getEstimatedPositionMs(),
        lastUpdateTime = SystemClock.elapsedRealtime()
      )
      lastObservedTrack = updated
      _currentTrack.value = updated
      stopTicker()
      SyncedLyricsManager.onTrackUpdated(updated)
      IslandStateManager.onObservedMediaPlayback(updated)
      CapsuleEngineBridge.dispatch(
        type = EngineEventType.MUSIC_PAUSED,
        priority = EnginePriority.HIGH,
        arg0 = updated.currentPositionMs
      )
    }
    if (isDemoMode) return
    try {
      activeController?.transportControls?.pause()
    } catch (e: Exception) {
      Log.e(TAG, "pause() error", e)
    }
  }

  fun togglePlayPause() {
    val cur = _currentTrack.value
    if (cur?.isPlaying == true) {
      pause()
    } else {
      play()
    }
  }

  fun skipToNext() {
    markMediaInteraction()
    manualSkipGraceUntilElapsedMs = SystemClock.elapsedRealtime() + MANUAL_SKIP_GRACE_MS
    if (isDemoMode) {
      val cur = _currentTrack.value ?: return
      val nextTrack = cur.copy(
        title = "Neon Skyline",
        artist = "Realme Sound Lab",
        currentPositionMs = 0L,
        durationMs = 210000L,
        isPlaying = true,
        lastUpdateTime = SystemClock.elapsedRealtime()
      )
      if (_repeatMode.value == REPEAT_MODE_ONE) {
        repeatLockedTrack = LockedTrackIdentity(nextTrack.packageName, nextTrack.title, nextTrack.artist, nextTrack.durationMs)
      }
      lastObservedTrack = nextTrack
      _currentTrack.value = nextTrack
      SyncedLyricsManager.onTrackUpdated(nextTrack)
      IslandStateManager.onObservedMediaPlayback(nextTrack)
      return
    }
    val controller = activeController ?: return
    val actions = controller.playbackState?.actions ?: 0L
    if ((actions and PlaybackState.ACTION_SKIP_TO_NEXT) == 0L) {
      Log.w(TAG, "skipToNext not permitted by active media player (e.g. Spotify Free restriction)")
      return
    }
    try {
      controller.transportControls?.skipToNext()
    } catch (e: Exception) {
      Log.e(TAG, "skipToNext() error", e)
    }
  }

  fun skipToPrevious() {
    markMediaInteraction()
    manualSkipGraceUntilElapsedMs = SystemClock.elapsedRealtime() + MANUAL_SKIP_GRACE_MS
    if (isDemoMode) {
      val cur = _currentTrack.value ?: return
      val prevTrack = cur.copy(
        title = "Pulse Horizon",
        artist = "Realme Sound Lab",
        currentPositionMs = 0L,
        durationMs = 195000L,
        isPlaying = true,
        lastUpdateTime = SystemClock.elapsedRealtime()
      )
      if (_repeatMode.value == REPEAT_MODE_ONE) {
        repeatLockedTrack = LockedTrackIdentity(prevTrack.packageName, prevTrack.title, prevTrack.artist, prevTrack.durationMs)
      }
      lastObservedTrack = prevTrack
      _currentTrack.value = prevTrack
      SyncedLyricsManager.onTrackUpdated(prevTrack)
      IslandStateManager.onObservedMediaPlayback(prevTrack)
      return
    }
    val controller = activeController ?: return
    val actions = controller.playbackState?.actions ?: 0L
    if ((actions and PlaybackState.ACTION_SKIP_TO_PREVIOUS) == 0L) {
      Log.w(TAG, "skipToPrevious not permitted by active media player")
      return
    }
    try {
      controller.transportControls?.skipToPrevious()
    } catch (e: Exception) {
      Log.e(TAG, "skipToPrevious() error", e)
    }
  }

  fun seekTo(positionMs: Long) {
    markMediaInteraction()
    if (isDemoMode) {
      val cur = _currentTrack.value ?: return
      val updated = cur.copy(
        currentPositionMs = positionMs,
        lastUpdateTime = SystemClock.elapsedRealtime()
      )
      _currentTrack.value = updated
      SyncedLyricsManager.onSeekPositionChanged(positionMs, updated.lastUpdateTime)
      return
    }
    val controller = activeController ?: return
    val actions = controller.playbackState?.actions ?: 0L
    if ((actions and PlaybackState.ACTION_SEEK_TO) == 0L) {
      Log.w(TAG, "seekTo not permitted by active media player (e.g. Spotify Free does not allow seeking)")
      return
    }
    try {
      controller.transportControls?.seekTo(positionMs)
      val cur = _currentTrack.value
      if (cur != null) {
        val updated = cur.copy(
          currentPositionMs = positionMs,
          lastUpdateTime = SystemClock.elapsedRealtime()
        )
        _currentTrack.value = updated
        SyncedLyricsManager.onSeekPositionChanged(positionMs, updated.lastUpdateTime)
      }
    } catch (e: Exception) {
      Log.e(TAG, "seekTo() error", e)
    }
  }

  fun startDemoTrack() {
    isDemoMode = true
    val demo = MediaTrackInfo(
      title = "Realme Cyber Pulse",
      artist = "Dynamic Sound Lab",
      album = "Mini Capsule Beats",
      durationMs = 225000L, // 3m 45s
      currentPositionMs = 45000L, // 0m 45s
      isPlaying = true,
      packageName = "com.spotify.music",
      appName = "Spotify Demo",
      playbackSpeed = 1.0f,
      lastUpdateTime = SystemClock.elapsedRealtime()
    )
    lastObservedTrack = demo
    _currentTrack.value = demo
    SyncedLyricsManager.onTrackUpdated(demo)
    CapsuleEngineBridge.dispatch(
      type = EngineEventType.MUSIC_STARTED,
      priority = EnginePriority.HIGH,
      arg0 = demo.currentPositionMs,
      arg1 = demo.durationMs,
      arg2 = 0L,
      flagBits = buildMediaFlagBits(demo),
      strA = demo.packageName,
      strB = demo.appName,
      strC = demo.title,
      strD = demo.artist
    )
    startTicker()
  }

  fun startLongTitleDemoTrack() {
    isDemoMode = true
    val demo = MediaTrackInfo(
      title = "Living Life, In The Night (Official Extended Mix) - Real-time Marquee Scrolling",
      artist = "Cheriimoya, Sierra Kidd & Dynamic Sound International Studio",
      album = "Night Vibes 2026",
      durationMs = 284000L,
      currentPositionMs = 92000L,
      isPlaying = true,
      packageName = "com.spotify.music",
      appName = "Spotify",
      playbackSpeed = 1.0f,
      lastUpdateTime = SystemClock.elapsedRealtime()
    )
    lastObservedTrack = demo
    _currentTrack.value = demo
    SyncedLyricsManager.onTrackUpdated(demo)
    CapsuleEngineBridge.dispatch(
      type = EngineEventType.MUSIC_STARTED,
      priority = EnginePriority.HIGH,
      arg0 = demo.currentPositionMs,
      arg1 = demo.durationMs,
      arg2 = 0L,
      flagBits = buildMediaFlagBits(demo),
      strA = demo.packageName,
      strB = demo.appName,
      strC = demo.title,
      strD = demo.artist
    )
    startTicker()
  }

  fun stopDemoTrack() {
    if (isDemoMode) {
      isDemoMode = false
      _repeatMode.value = REPEAT_MODE_OFF
      repeatLockedTrack = null
      lastObservedTrack = null
      pendingRevertJob?.cancel()
      _currentTrack.value = null
      stopTicker()
      SyncedLyricsManager.onTrackUpdated(null)
      IslandStateManager.onObservedMediaPlayback(null)
      CapsuleEngineBridge.dispatch(
        type = EngineEventType.MUSIC_STOPPED,
        priority = EnginePriority.HIGH
      )
    }
  }

  internal fun resetForTesting() {
    isDemoMode = false
    activeController = null
    activeControllerTokenId = 0L
    _repeatMode.value = REPEAT_MODE_OFF
    repeatLockedTrack = null
    lastObservedTrack = null
    lastAutoRepeatTriggerElapsedMs = 0L
    manualSkipGraceUntilElapsedMs = 0L
    staleEndGuardUntilElapsedMs = 0L
    lastMediaInteractionElapsedMs = 0L
    lastActiveMediaPackage = ""
    pendingRevertJob?.cancel()
    likeResyncJob?.cancel()
    stopTicker()
    SyncedLyricsManager.resetForTesting()
    _currentTrack.value = null
  }
}
