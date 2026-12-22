package com.example.service

import android.app.Service
import android.content.Context
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.dp
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.data.CapsuleSettings
import com.example.data.CapsuleSettingsManager
import com.example.engine.CapsuleEngineBridge
import com.example.engine.EngineEventType
import com.example.engine.EnginePriority
import com.example.engine.ServiceCoordinatorKind
import com.example.island.IslandStateManager
import com.example.media.MediaSessionHolder
import com.example.media.MediaTrackInfo
import com.example.media.SyncedLyricsManager
import com.example.ui.capsule.AppToCapsuleMorphOverlay
import com.example.ui.capsule.CapsuleMode
import com.example.ui.capsule.DynamicCapsuleView
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Shared window, morph overlay, and state-observation coordinator used by both
 * [FloatingCapsuleService] (Accessibility) and [OverlayCapsuleService] (Foreground Overlay).
 * Synchronizes UI/window transitions with the hybrid Rust [CapsuleEngineBridge].
 */
class CapsuleWindowCoordinator(
  private val service: Service,
  private val tag: String,
  private val coordinatorKind: ServiceCoordinatorKind,
  private val windowType: Int,
  private val yieldToAccessibility: Boolean,
  private val requireDrawOverlaysPermission: Boolean,
  private val onStopServiceRequested: () -> Unit,
  private val onNotificationStateChanged: (isDismissed: Boolean, track: MediaTrackInfo?) -> Unit
) {

  private var windowManager: WindowManager? = null
  private var floatingView: ComposeView? = null
  private var lifecycleOwner: FloatingLifecycleOwner? = null
  private var windowParams: WindowManager.LayoutParams? = null
  private var morphView: ComposeView? = null
  private var morphParams: WindowManager.LayoutParams? = null
  private var isMorphAttached = false
  private var isViewAttached = false

  private val powerManager: PowerManager? by lazy {
    service.getSystemService(Context.POWER_SERVICE) as? PowerManager
  }

  private val _capsuleMode = MutableStateFlow(CapsuleMode.MINI)
  val capsuleMode: StateFlow<CapsuleMode> = _capsuleMode.asStateFlow()

  private val _isDismissedToNotification = MutableStateFlow(false)
  val isDismissedToNotification: StateFlow<Boolean> = _isDismissedToNotification.asStateFlow()

  private var dismissedEventSeq: Long = 0L
  private var dismissedPlayingTrackKey: String? = null

  private val _isLandscape = MutableStateFlow(false)
  private val _postCollapseGraceActive = MutableStateFlow(false)
  private val _isExpandedWindowLocked = MutableStateFlow(false)

  private var serviceJob: Job? = null
  private var serviceScope: CoroutineScope? = null
  private var pendingCollapseDetachJob: Job? = null
  private var pendingExpandCommitJob: Job? = null
  private var pendingWindowShrinkJob: Job? = null
  private var postCollapseGraceJob: Job? = null

  private var desiredCapsuleMode: CapsuleMode = CapsuleMode.MINI
  private var lastObservedMode: CapsuleMode = CapsuleMode.MINI
  private var lastExpandedAtMs: Long = 0L
  private var lastAppliedLayoutY: Int? = null

  private val overlayFlags: Int
    get() = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
      WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
      WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
      WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
      WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS

  fun start() {
    _isLandscape.value = service.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    serviceJob?.cancel()
    val job = SupervisorJob()
    serviceJob = job
    serviceScope = CoroutineScope(Dispatchers.Main + job)

    IslandStateManager.initialize(service)
    val settings = CapsuleSettingsManager.getInstance(service).settings.value
    SyncedLyricsManager.initialize(service)
    SyncedLyricsManager.setOffsetMs(settings.lyricsOffsetMs)
    CapsuleEngineBridge.updateConfig(settings)
    CapsuleEngineBridge.notifyServiceRestarted(coordinatorKind)
    CapsuleEngineBridge.notifyCoordinatorState(coordinatorKind, true)
    val screenOn = powerManager?.isInteractive != false
    SyncedLyricsManager.setAutoHidden(
      reason = "overlay_env",
      hidden = settings.autoHideLyricsInGamesOrLock && (!screenOn || _isLandscape.value)
    )
    CapsuleEngineBridge.dispatch(
      type = EngineEventType.SCREEN_ORIENTATION_CHANGED,
      flagBits = (if (screenOn) 1 else 0) or (if (_isLandscape.value) 2 else 0)
    )

    lifecycleOwner?.destroy()
    lifecycleOwner = FloatingLifecycleOwner().apply { start() }
    windowManager = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    initFloatingCapsule()
    initMorphOverlay()
    observeState()
  }

  fun onConfigurationChanged(newConfig: Configuration) {
    val landscape = newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE
    _isLandscape.value = landscape
    val screenOn = powerManager?.isInteractive != false
    val latestSettings = CapsuleSettingsManager.getInstance(service).settings.value
    SyncedLyricsManager.setAutoHidden(
      reason = "overlay_env",
      hidden = latestSettings.autoHideLyricsInGamesOrLock && (!screenOn || landscape)
    )
    CapsuleEngineBridge.dispatch(
      type = EngineEventType.SCREEN_ORIENTATION_CHANGED,
      flagBits = (if (screenOn) 1 else 0) or (if (landscape) 2 else 0)
    )

    val attachedView = floatingView
    val params = windowParams
    if (_isExpandedWindowLocked.value && isViewAttached && attachedView != null && attachedView.isAttachedToWindow && params != null) {
      val updatedWidth = calculateExpandedWindowWidthPx()
      if (params.width != updatedWidth) {
        params.width = updatedWidth
        try {
          windowManager?.updateViewLayout(attachedView, params)
        } catch (e: Exception) {
          Log.e(tag, "Error updating expanded width on config change", e)
        }
      }
    }
  }

  fun dismissToNotification() {
    pendingCollapseDetachJob?.cancel()
    pendingCollapseDetachJob = null
    pendingExpandCommitJob?.cancel()
    pendingExpandCommitJob = null
    pendingWindowShrinkJob?.cancel()
    pendingWindowShrinkJob = null
    desiredCapsuleMode = CapsuleMode.MINI
    _isExpandedWindowLocked.value = false
    windowParams?.width = WindowManager.LayoutParams.WRAP_CONTENT
    cancelPostCollapseGrace()

    val curTrack = MediaSessionHolder.currentTrack.value
    val settings = CapsuleSettingsManager.getInstance(service).settings.value
    IslandStateManager.onCapsuleSwipedDismissed(
      trackInfo = curTrack,
      settings = settings
    )
    CapsuleEngineBridge.dispatch(
      type = EngineEventType.CAPSULE_DISMISSED,
      priority = EnginePriority.HIGH
    )

    dismissedEventSeq = IslandStateManager.activityEventSeq.value
    dismissedPlayingTrackKey = curTrack?.takeIf { it.isPlaying }?.let { "${it.packageName}|${it.title}|${it.artist}" }
    _isDismissedToNotification.value = true
    if (_capsuleMode.value == CapsuleMode.EXPANDED) {
      _capsuleMode.value = CapsuleMode.MINI
    }
    lastObservedMode = CapsuleMode.MINI
    detachView()
    onNotificationStateChanged(true, curTrack)
  }

  fun restoreFromNotification() {
    dismissedPlayingTrackKey = null
    _isDismissedToNotification.value = false
    val track = MediaSessionHolder.currentTrack.value
    CapsuleEngineBridge.dispatch(
      type = EngineEventType.CAPSULE_RESTORED,
      priority = EnginePriority.HIGH,
      flagBits = if (_capsuleMode.value == CapsuleMode.EXPANDED) 1 else 0
    )
    onNotificationStateChanged(false, track)
  }

  fun currentIsDismissedToNotification(): Boolean = _isDismissedToNotification.value

  fun destroy() {
    SyncedLyricsManager.setAutoHidden("overlay_env", false)
    CapsuleEngineBridge.notifyCoordinatorState(coordinatorKind, false)
    cancelPostCollapseGrace()
    pendingExpandCommitJob?.cancel()
    pendingExpandCommitJob = null
    pendingWindowShrinkJob?.cancel()
    pendingWindowShrinkJob = null
    _isExpandedWindowLocked.value = false
    pendingCollapseDetachJob?.cancel()
    pendingCollapseDetachJob = null
    serviceJob?.cancel()
    serviceJob = null
    serviceScope = null
    detachMorphView()
    detachView()
    runCatching { floatingView?.disposeComposition() }
    lifecycleOwner?.destroy()
    lifecycleOwner = null
    morphView = null
    morphParams = null
    floatingView = null
    windowManager = null
    windowParams = null
  }

  private fun calculateYPosition(settings: CapsuleSettings): Int {
    val density = service.resources.displayMetrics.density
    val baseCutoutY = (12 * density).toInt()
    val userOffset = (settings.notchOffsetYDp * density).toInt()
    return baseCutoutY + userOffset
  }

  private fun calculateExpandedWindowWidthPx(): Int {
    val dm = service.resources.displayMetrics
    val density = dm.density.coerceAtLeast(1f)
    val configWidthDp = service.resources.configuration.screenWidthDp.takeIf { it > 0 }?.toFloat()
      ?: (dm.widthPixels / density)
    val desiredCapsuleWidthDp = (configWidthDp - 12f).coerceIn(344f, 392f)
    val windowWidthDp = desiredCapsuleWidthDp + 12f
    return (windowWidthDp * density).toInt().coerceIn(1, dm.widthPixels.coerceAtLeast(1))
  }

  private fun releaseExpandedWindowWidth() {
    if (!_isExpandedWindowLocked.value && windowParams?.width == WindowManager.LayoutParams.WRAP_CONTENT) {
      return
    }
    _isExpandedWindowLocked.value = false
    val params = windowParams ?: return
    params.width = WindowManager.LayoutParams.WRAP_CONTENT
    val attachedView = floatingView
    if (isViewAttached && attachedView != null && attachedView.isAttachedToWindow) {
      try {
        windowManager?.updateViewLayout(attachedView, params)
      } catch (e: Exception) {
        Log.e(tag, "Error restoring mini window width", e)
      }
    }
  }

  private fun startPostCollapseGrace() {
    val scope = serviceScope ?: return
    postCollapseGraceJob?.cancel()
    _postCollapseGraceActive.value = true
    postCollapseGraceJob = scope.launch {
      delay(3000L)
      _postCollapseGraceActive.value = false
      postCollapseGraceJob = null
    }
  }

  private fun cancelPostCollapseGrace() {
    postCollapseGraceJob?.cancel()
    postCollapseGraceJob = null
    if (_postCollapseGraceActive.value) {
      _postCollapseGraceActive.value = false
    }
  }

  private fun initFloatingCapsule() {
    val settings = CapsuleSettingsManager.getInstance(service).settings.value

    windowParams = WindowManager.LayoutParams(
      WindowManager.LayoutParams.WRAP_CONTENT,
      WindowManager.LayoutParams.WRAP_CONTENT,
      windowType,
      overlayFlags,
      PixelFormat.TRANSLUCENT
    ).apply {
      gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
          WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        } else {
          WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
      }
      y = calculateYPosition(settings)
    }

    floatingView = ComposeView(service).apply {
      setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
      lifecycleOwner?.let { owner ->
        setViewTreeLifecycleOwner(owner)
        setViewTreeViewModelStoreOwner(owner)
        setViewTreeSavedStateRegistryOwner(owner)
      }

      setOnTouchListener { _, event ->
        if (event.action == MotionEvent.ACTION_OUTSIDE && _capsuleMode.value == CapsuleMode.EXPANDED) {
          val elapsedSinceExpand = SystemClock.elapsedRealtime() - lastExpandedAtMs
          if (elapsedSinceExpand >= 180L) {
            setMode(CapsuleMode.MINI)
          }
        }
        false
      }

      setContent {
        val currentMode by capsuleMode.collectAsState()
        val track by MediaSessionHolder.currentTrack.collectAsState()
        val currentSettings by CapsuleSettingsManager.getInstance(service).settings.collectAsState()
        val isPostCollapseHold by _postCollapseGraceActive.collectAsState()
        val isExpandedWindowLocked by _isExpandedWindowLocked.collectAsState()

        MyApplicationTheme(
          darkTheme = true,
          appThemeIndex = currentSettings.appThemeIndex,
          customSettings = currentSettings
        ) {
          Box(
            modifier = (if (isExpandedWindowLocked) Modifier.fillMaxWidth() else Modifier.wrapContentSize())
              .padding(horizontal = 6.dp),
            contentAlignment = Alignment.TopCenter
          ) {
            DynamicCapsuleView(
              trackInfo = track,
              settings = currentSettings,
              mode = currentMode,
              onModeChange = { newMode -> setMode(newMode) },
              onDismissToNotification = { dismissToNotification() },
              isPostCollapseMusicHold = isPostCollapseHold
            )
          }
        }
      }
    }
  }

  private fun initMorphOverlay() {
    morphParams = WindowManager.LayoutParams(
      WindowManager.LayoutParams.MATCH_PARENT,
      WindowManager.LayoutParams.MATCH_PARENT,
      windowType,
      WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
      PixelFormat.TRANSLUCENT
    ).apply {
      gravity = Gravity.TOP or Gravity.START
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
          WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        } else {
          WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
      }
    }
  }

  private fun buildMorphComposeView(): ComposeView {
    return ComposeView(service).apply {
      setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
      lifecycleOwner?.let { owner ->
        setViewTreeLifecycleOwner(owner)
        setViewTreeViewModelStoreOwner(owner)
        setViewTreeSavedStateRegistryOwner(owner)
      }

      setContent {
        val currentMorph by IslandStateManager.appMorphState.collectAsState()
        val currentSettings by CapsuleSettingsManager.getInstance(service).settings.collectAsState()
        val morph = currentMorph
        if (morph != null && !morph.isPreview && currentSettings.enableAppMorphAnimation) {
          MyApplicationTheme(
            darkTheme = true,
            appThemeIndex = currentSettings.appThemeIndex,
            customSettings = currentSettings
          ) {
            Box(modifier = Modifier.fillMaxSize()) {
              AppToCapsuleMorphOverlay(
                morphState = morph,
                settings = currentSettings,
                targetYOffsetPx = calculateYPosition(currentSettings),
                onDockImpact = { IslandStateManager.notifyMorphDockImpact() },
                onAnimationFinished = { IslandStateManager.clearAppMorphAnimation(morph.seq) }
              )
            }
          }
        }
      }
    }
  }

  private fun observeState() {
    val scope = serviceScope ?: return
    val settingsManager = CapsuleSettingsManager.getInstance(service)

    scope.launch {
      settingsManager.settings.collect { latestSettings ->
        CapsuleEngineBridge.updateConfig(latestSettings)
      }
    }

    val islandTriggers = combine(
      IslandStateManager.activeCard,
      combine(IslandStateManager.timerState, IslandStateManager.sleepTimerState, IslandStateManager.focusState) { _, _, _ -> Unit },
      IslandStateManager.downloadState,
      IslandStateManager.flashlightState,
      combine(IslandStateManager.ringerState, IslandStateManager.prayerState, IslandStateManager.suppressedCards) { _, _, _ -> Unit }
    ) { _, _, _, _, _ -> Unit }

    val extraTriggers = combine(
      IslandStateManager.batteryState,
      IslandStateManager.bluetoothState,
      IslandStateManager.activeNotification,
      IslandStateManager.navigationState,
      combine(
        IslandStateManager.privacyState,
        IslandStateManager.weatherState,
        IslandStateManager.stepsState,
        IslandStateManager.compassState,
        combine(
          IslandStateManager.deliveryState,
          IslandStateManager.footballState
        ) { _, _ -> Unit }
      ) { _, _, _, _, _ -> Unit }
    ) { _, _, _, _, _ -> Unit }

    val statusTriggers = combine(
      extraTriggers,
      IslandStateManager.networkState,
      IslandStateManager.volumeState,
      IslandStateManager.activityEventSeq,
      combine(_isLandscape, FloatingCapsuleService.isConnected, _postCollapseGraceActive) { l, acc, grace ->
        CoordinatorStatusSnapshot(
          eventSeq = 0L,
          isLandscape = l,
          accessibilityConnected = acc,
          postCollapseGraceActive = grace
        )
      }
    ) { _, _, _, eventSeq, env ->
      env.copy(eventSeq = eventSeq)
    }

    scope.launch {
      combine(
        MediaSessionHolder.currentTrack,
        settingsManager.settings,
        IslandStateManager.callState,
        _isDismissedToNotification,
        combine(islandTriggers, statusTriggers, _capsuleMode) { _, status, mode -> Pair(status, mode) }
      ) { track, settings, callState, isDismissed, (status, currentMode) ->
        val hasActivity = IslandStateManager.hasRenderableActivity(track, settings)
        val effectiveHasActivity = hasActivity || status.postCollapseGraceActive
        val isExpanded = currentMode == CapsuleMode.EXPANDED
        val currentPlayingKey = track?.takeIf { it.isPlaying }?.let { "${it.packageName}|${it.title}|${it.artist}" }

        var shouldClearDismissed = false
        var shouldResetTrackKey = false
        if (isDismissed) {
          if (currentPlayingKey == null) {
            shouldResetTrackKey = true
          }
          val newEventArrived = status.eventSeq > dismissedEventSeq
          val newMusicStarted = currentPlayingKey != null && currentPlayingKey != dismissedPlayingTrackKey
          val incomingCall = callState.isActive && callState.isIncoming
          val allEnded = !hasActivity && !isExpanded

          if (incomingCall || newEventArrived || newMusicStarted || allEnded) {
            shouldClearDismissed = true
            shouldResetTrackKey = true
          }
        }

        val effectivelyDismissed = isDismissed && !shouldClearDismissed
        val allowedInOrientation = IslandStateManager.shouldShowInOrientation(
          isLandscape = status.isLandscape,
          hideInLandscape = settings.hideInLandscape,
          hasActiveCall = callState.isActive
        )
        val canOverlay = !requireDrawOverlaysPermission || Settings.canDrawOverlays(service)
        val blockedByAccessibility = yieldToAccessibility && status.accessibilityConnected
        val shouldShow = !blockedByAccessibility &&
          canOverlay &&
          IslandStateManager.shouldCapsuleRemainVisible(
            hasActivity = effectiveHasActivity,
            isExpanded = isExpanded,
            showWhenIdle = settings.showWhenIdle,
            serviceEnabled = settings.serviceEnabled,
            effectivelyDismissed = effectivelyDismissed,
            allowedInOrientation = allowedInOrientation
          )

        CoordinatorCapsuleUiState(
          track = track,
          settings = settings,
          shouldShow = shouldShow,
          isDismissed = effectivelyDismissed,
          rawHasActivity = hasActivity,
          shouldClearDismissed = shouldClearDismissed,
          shouldResetTrackKey = shouldResetTrackKey
        )
      }.collect { state ->
        if (state.shouldResetTrackKey) {
          dismissedPlayingTrackKey = null
        }
        if (state.shouldClearDismissed && _isDismissedToNotification.value) {
          _isDismissedToNotification.value = false
          CapsuleEngineBridge.dispatch(
            type = EngineEventType.CAPSULE_RESTORED,
            priority = EnginePriority.NORMAL
          )
        }
        val track = state.track
        val settings = state.settings
        val shouldShow = state.shouldShow
        val isDismissed = state.isDismissed
        val currentMode = _capsuleMode.value
        IslandStateManager.onObservedMediaPlayback(
          trackInfo = track,
          isExpanded = currentMode == CapsuleMode.EXPANDED,
          settings = settings
        )

        if (yieldToAccessibility && (!settings.serviceEnabled || !Settings.canDrawOverlays(service))) {
          cancelPostCollapseGrace()
          pendingCollapseDetachJob?.cancel()
          pendingCollapseDetachJob = null
          detachView()
          onStopServiceRequested()
          return@collect
        }

        val justCollapsedFromExpanded = lastObservedMode == CapsuleMode.EXPANDED && currentMode == CapsuleMode.MINI
        lastObservedMode = currentMode

        val blockedByAccessibility = yieldToAccessibility && FloatingCapsuleService.isConnected.value
        if (!settings.serviceEnabled || state.rawHasActivity || isDismissed || currentMode == CapsuleMode.EXPANDED || blockedByAccessibility) {
          cancelPostCollapseGrace()
        } else if (justCollapsedFromExpanded && postCollapseGraceJob?.isActive != true) {
          startPostCollapseGrace()
        }

        if (shouldShow) {
          pendingCollapseDetachJob?.cancel()
          pendingCollapseDetachJob = null
          if (!isViewAttached) {
            attachView()
          }
        } else if (isViewAttached) {
          if (!settings.serviceEnabled || isDismissed || blockedByAccessibility) {
            pendingCollapseDetachJob?.cancel()
            pendingCollapseDetachJob = null
            if (_capsuleMode.value == CapsuleMode.EXPANDED) {
              _capsuleMode.value = CapsuleMode.MINI
              CapsuleEngineBridge.dispatch(type = EngineEventType.CAPSULE_COLLAPSED)
            }
            detachView()
          } else if (justCollapsedFromExpanded && pendingCollapseDetachJob?.isActive != true) {
            pendingCollapseDetachJob = scope.launch {
              delay(230L)
              if (_capsuleMode.value == CapsuleMode.MINI) {
                detachView()
              }
            }
          } else if (pendingCollapseDetachJob?.isActive != true) {
            detachView()
          }
        }

        val attachedView = floatingView
        if (isViewAttached && attachedView != null && attachedView.isAttachedToWindow) {
          val targetY = calculateYPosition(settings)
          if (targetY != lastAppliedLayoutY) {
            windowParams?.y = targetY
            windowParams?.let { params ->
              try {
                windowManager?.updateViewLayout(attachedView, params)
                lastAppliedLayoutY = targetY
              } catch (e: Exception) {
                Log.e(tag, "Error updating window layout", e)
              }
            }
          }
        }

        onNotificationStateChanged(isDismissed && settings.serviceEnabled, track)
      }
    }

    // Display full-screen App-to-Capsule Morph overlay over apps when triggered
    scope.launch {
      combine(
        IslandStateManager.appMorphState,
        settingsManager.settings,
        _isLandscape,
        FloatingCapsuleService.isConnected
      ) { morph, settings, isLandscape, accessibilityConnected ->
        val allowedInOrient = !isLandscape || !settings.hideInLandscape
        val blockedByAccessibility = yieldToAccessibility && accessibilityConnected
        val canOverlay = !requireDrawOverlaysPermission || Settings.canDrawOverlays(service)
        morph != null &&
          !morph.isPreview &&
          !blockedByAccessibility &&
          canOverlay &&
          settings.serviceEnabled &&
          settings.enableAppMorphAnimation &&
          allowedInOrient
      }.distinctUntilChanged().collect { shouldShowMorph ->
        if (shouldShowMorph) {
          attachMorphView()
        } else {
          detachMorphView()
        }
      }
    }

    // Adaptive UsageStats morph monitor for gesture home transitions
    scope.launch {
      while (true) {
        val settings = settingsManager.settings.value
        val track = MediaSessionHolder.currentTrack.value
        val hasMultiCandidate = settings.enableMultiAppMorph && IslandStateManager.hasMultiAppMorphCandidate()
        val screenInteractive = powerManager?.isInteractive != false
        val blockedByAccessibility = yieldToAccessibility && FloatingCapsuleService.isConnected.value
        val canOverlay = !requireDrawOverlaysPermission || Settings.canDrawOverlays(service)
        val shouldPollUsage = screenInteractive &&
          !blockedByAccessibility &&
          canOverlay &&
          settings.serviceEnabled &&
          settings.enableAppMorphAnimation &&
          (track != null || hasMultiCandidate) &&
          IslandStateManager.hasUsageAccessPermission(service)

        if (shouldPollUsage) {
          IslandStateManager.pollUsageEventsForMorph(service)
          delay(if (track?.isPlaying == true || hasMultiCandidate) 180L else 500L)
        } else {
          delay(900L)
        }
      }
    }
  }

  private fun setMode(mode: CapsuleMode) {
    desiredCapsuleMode = mode
    val previousMode = _capsuleMode.value
    val settings = CapsuleSettingsManager.getInstance(service).settings.value
    val targetY = calculateYPosition(settings)

    if (mode == CapsuleMode.EXPANDED) {
      pendingWindowShrinkJob?.cancel()
      pendingWindowShrinkJob = null
      pendingCollapseDetachJob?.cancel()
      pendingCollapseDetachJob = null
      pendingExpandCommitJob?.cancel()
      pendingExpandCommitJob = null

      lastExpandedAtMs = SystemClock.elapsedRealtime()
      cancelPostCollapseGrace()
      CapsuleEngineBridge.dispatch(
        type = EngineEventType.CAPSULE_EXPANDED,
        priority = EnginePriority.HIGH
      )

      val expandedWidthPx = calculateExpandedWindowWidthPx()
      val params = windowParams
      val attachedView = floatingView
      val needsWidthLock = !_isExpandedWindowLocked.value ||
        params?.width != expandedWidthPx ||
        lastAppliedLayoutY != targetY

      _isExpandedWindowLocked.value = true
      if (params != null && needsWidthLock) {
        params.width = expandedWidthPx
        params.y = targetY
        if (isViewAttached && attachedView != null && attachedView.isAttachedToWindow) {
          try {
            windowManager?.updateViewLayout(attachedView, params)
            lastAppliedLayoutY = targetY
          } catch (e: Exception) {
            Log.e(tag, "Error locking expanded window width", e)
          }
        }
      }

      if (previousMode == CapsuleMode.EXPANDED) return
      if (isViewAttached && attachedView != null && attachedView.isAttachedToWindow && needsWidthLock) {
        pendingExpandCommitJob = serviceScope?.launch {
          // Wait one vsync frame after locking WindowManager width to prevent expand jitter.
          delay(16L)
          if (desiredCapsuleMode == CapsuleMode.EXPANDED) {
            _capsuleMode.value = CapsuleMode.EXPANDED
          }
          pendingExpandCommitJob = null
        }
      } else {
        _capsuleMode.value = CapsuleMode.EXPANDED
      }
      return
    }

    pendingExpandCommitJob?.cancel()
    pendingExpandCommitJob = null
    if (previousMode != CapsuleMode.MINI) {
      _capsuleMode.value = CapsuleMode.MINI
      CapsuleEngineBridge.dispatch(
        type = EngineEventType.CAPSULE_COLLAPSED,
        priority = EnginePriority.HIGH
      )
      val curTrack = MediaSessionHolder.currentTrack.value
      val blockedByAccessibility = yieldToAccessibility && FloatingCapsuleService.isConnected.value
      if (!IslandStateManager.hasRenderableActivity(curTrack, settings) &&
        !_isDismissedToNotification.value &&
        !blockedByAccessibility
      ) {
        startPostCollapseGrace()
      }
    }

    windowParams?.let { params ->
      if (lastAppliedLayoutY != targetY) {
        params.y = targetY
        try {
          val attachedView = floatingView
          if (isViewAttached && attachedView != null && attachedView.isAttachedToWindow) {
            windowManager?.updateViewLayout(attachedView, params)
            lastAppliedLayoutY = targetY
          }
        } catch (e: Exception) {
          Log.e(tag, "Error updating mode in WindowManager", e)
        }
      }
    }

    if (_isExpandedWindowLocked.value) {
      pendingWindowShrinkJob?.cancel()
      pendingWindowShrinkJob = serviceScope?.launch {
        delay(300L)
        if (desiredCapsuleMode == CapsuleMode.MINI && _capsuleMode.value == CapsuleMode.MINI) {
          releaseExpandedWindowWidth()
        }
        pendingWindowShrinkJob = null
      }
    }
  }

  private fun attachView() {
    val view = floatingView ?: return
    val params = windowParams ?: return
    if (isViewAttached && !view.isAttachedToWindow) {
      isViewAttached = false
    }
    if (!isViewAttached && (!requireDrawOverlaysPermission || Settings.canDrawOverlays(service))) {
      try {
        val targetY = calculateYPosition(CapsuleSettingsManager.getInstance(service).settings.value)
        params.y = targetY
        params.width = if (_isExpandedWindowLocked.value || _capsuleMode.value == CapsuleMode.EXPANDED) {
          calculateExpandedWindowWidthPx()
        } else {
          WindowManager.LayoutParams.WRAP_CONTENT
        }
        windowManager?.addView(view, params)
        isViewAttached = true
        lastAppliedLayoutY = targetY
      } catch (e: Exception) {
        if (view.isAttachedToWindow) {
          isViewAttached = true
        }
        Log.e(tag, "Error adding capsule view to WindowManager", e)
      }
    }
  }

  private fun detachView() {
    pendingExpandCommitJob?.cancel()
    pendingExpandCommitJob = null
    pendingWindowShrinkJob?.cancel()
    pendingWindowShrinkJob = null
    desiredCapsuleMode = CapsuleMode.MINI
    _isExpandedWindowLocked.value = false
    windowParams?.width = WindowManager.LayoutParams.WRAP_CONTENT
    val view = floatingView ?: return
    if (isViewAttached) {
      try {
        windowManager?.removeView(view)
      } catch (e: Exception) {
        Log.e(tag, "Error removing capsule view from WindowManager", e)
      } finally {
        isViewAttached = false
        lastAppliedLayoutY = null
      }
    }
  }

  private fun attachMorphView() {
    val params = morphParams ?: return
    if (isMorphAttached && morphView?.isAttachedToWindow == false) {
      detachMorphView()
    }
    if (!isMorphAttached && (!requireDrawOverlaysPermission || Settings.canDrawOverlays(service))) {
      try {
        val view = buildMorphComposeView()
        morphView = view
        windowManager?.addView(view, params)
        isMorphAttached = true
      } catch (e: Exception) {
        Log.e(tag, "Error adding morph overlay view to WindowManager", e)
        morphView = null
        isMorphAttached = false
      }
    }
  }

  private fun detachMorphView() {
    val view = morphView
    if (isMorphAttached && view != null) {
      try {
        windowManager?.removeView(view)
      } catch (e: Exception) {
        Log.e(tag, "Error removing morph overlay view from WindowManager", e)
      } finally {
        runCatching { view.disposeComposition() }
        morphView = null
        isMorphAttached = false
      }
    } else if (view != null) {
      runCatching { view.disposeComposition() }
      morphView = null
      isMorphAttached = false
    }
  }
}

private data class CoordinatorCapsuleUiState(
  val track: MediaTrackInfo?,
  val settings: CapsuleSettings,
  val shouldShow: Boolean,
  val isDismissed: Boolean,
  val rawHasActivity: Boolean = false,
  val shouldClearDismissed: Boolean = false,
  val shouldResetTrackKey: Boolean = false
)

private data class CoordinatorStatusSnapshot(
  val eventSeq: Long,
  val isLandscape: Boolean,
  val accessibilityConnected: Boolean,
  val postCollapseGraceActive: Boolean
)
