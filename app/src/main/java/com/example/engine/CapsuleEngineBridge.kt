package com.example.engine

import android.util.Log
import com.example.data.CapsuleSettings
import com.example.island.IslandActiveCard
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

/**
 * Thread-safe Kotlin coordinator bridge to the Rust `capsule_core` engine.
 * - Executes all event queuing, deduplication, prioritization, cancellation, and state arbitration
 *   inside the native Rust engine when `libcapsule_core.so` is loaded.
 * - Provides an automatic minimal JVM mirror fallback ONLY for host JVM / Robolectric unit tests
 *   where Android ABI `.so` files cannot be loaded.
 */
object CapsuleEngineBridge {
  private const val TAG = "CapsuleEngineBridge"

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private val lock = Any()
  private val sequenceGenerator = AtomicLong(1L)

  @Volatile
  private var nativeHandle: Long = 0L

  @Volatile
  private var tickJob: Job? = null

  private val _snapshot = MutableStateFlow(EngineSnapshot())
  val snapshot: StateFlow<EngineSnapshot> = _snapshot.asStateFlow()

  private val _diagnostics = MutableStateFlow(
    EngineDiagnostics(nativeLoaded = NativeCapsuleEngine.isNativeLoaded)
  )
  val diagnostics: StateFlow<EngineDiagnostics> = _diagnostics.asStateFlow()

  // Lightweight fallback state for host JVM/Robolectric tests only (when NativeCapsuleEngine.isNativeLoaded == false)
  private var jvmTotalEvents = 0L
  private var jvmStateVersion = 1L
  private var jvmRestartCount = 0L
  private var jvmSuppressedMask = 0L
  private var jvmCoordinator = ServiceCoordinatorKind.NONE

  init {
    ensureNativeInitialized()
  }

  private fun ensureNativeInitialized() {
    if (!NativeCapsuleEngine.isNativeLoaded || nativeHandle != 0L) return
    synchronized(lock) {
      if (nativeHandle == 0L && NativeCapsuleEngine.isNativeLoaded) {
        nativeHandle = runCatching { NativeCapsuleEngine.nativeCreateEngine() }.getOrDefault(0L)
        if (nativeHandle != 0L) {
          val initialArr = runCatching {
            NativeCapsuleEngine.nativePollSnapshot(nativeHandle, 0L, System.currentTimeMillis())
          }.getOrNull()
          if (initialArr != null) {
            _snapshot.value = EngineSnapshot.fromLongArray(initialArr)
          }
          refreshDiagnosticsLocked()
          Log.i(TAG, "Rust CapsuleEngine 2.0 initialized (handle=$nativeHandle)")
        }
      }
    }
  }

  fun nextSequence(): Long = sequenceGenerator.getAndIncrement()

  fun updateConfig(settings: CapsuleSettings, nowMs: Long = System.currentTimeMillis()): EngineSnapshot {
    ensureNativeInitialized()
    val packed = settings.toPackedEngineConfig()
    synchronized(lock) {
      if (nativeHandle != 0L) {
        val snapArr = runCatching {
          NativeCapsuleEngine.nativeUpdateConfig(nativeHandle, packed, nowMs)
        }.getOrNull()
        if (snapArr != null) {
          applySnapshotArrayLocked(snapArr)
        }
        refreshDiagnosticsLocked()
      } else {
        val cur = _snapshot.value
        _snapshot.value = cur.copy(
          stateVersion = ++jvmStateVersion,
          openAnimStyle = settings.openAnimationIndex.coerceIn(0, 4),
          auraStyle = settings.auraAnimationIndex.coerceIn(0, 4),
          visualizerStyle = settings.visualizerStyleIndex.coerceIn(0, 4)
        )
      }
      return _snapshot.value
    }
  }

  fun dispatch(
    type: EngineEventType,
    priority: EnginePriority = EnginePriority.AUTO,
    timestampMs: Long = System.currentTimeMillis(),
    sourceSeq: Long = nextSequence(),
    arg0: Long = 0L,
    arg1: Long = 0L,
    arg2: Long = 0L,
    flagBits: Int = 0,
    strA: String? = null,
    strB: String? = null,
    strC: String? = null,
    strD: String? = null
  ): EngineSnapshot {
    ensureNativeInitialized()
    synchronized(lock) {
      if (nativeHandle != 0L) {
        val snapArr = runCatching {
          NativeCapsuleEngine.nativeDispatchEvent(
            handle = nativeHandle,
            eventType = type.code,
            priority = priority.code,
            timestampMs = timestampMs,
            sourceSeq = sourceSeq,
            arg0 = arg0,
            arg1 = arg1,
            arg2 = arg2,
            flagBits = flagBits,
            strA = strA,
            strB = strB,
            strC = strC,
            strD = strD
          )
        }.getOrNull()
        if (snapArr != null) {
          applySnapshotArrayLocked(snapArr)
        }
        refreshDiagnosticsLocked()
      } else {
        applyJvmFallbackLocked(type, arg0, flagBits)
      }
      val snap = _snapshot.value
      ensureTickerIfNeededLocked(snap)
      return snap
    }
  }

  fun tick(nowMs: Long = System.currentTimeMillis()): EngineSnapshot? {
    synchronized(lock) {
      if (nativeHandle == 0L) return null
      val snapArr = runCatching {
        NativeCapsuleEngine.nativeTick(nativeHandle, nowMs)
      }.getOrNull() ?: return null
      val parsed = applySnapshotArrayLocked(snapArr)
      refreshDiagnosticsLocked()
      ensureTickerIfNeededLocked(parsed)
      return parsed
    }
  }

  fun getDiagnosticsSnapshot(): EngineDiagnostics {
    synchronized(lock) {
      refreshDiagnosticsLocked()
      return _diagnostics.value
    }
  }

  fun notifyCoordinatorState(coordinator: ServiceCoordinatorKind, connected: Boolean) {
    dispatch(
      type = EngineEventType.ACTIVE_COORDINATOR_CHANGED,
      priority = EnginePriority.HIGH,
      arg0 = coordinator.code.toLong(),
      flagBits = if (connected) 1 else 0
    )
  }

  fun notifyServiceRestarted(coordinator: ServiceCoordinatorKind) {
    dispatch(
      type = EngineEventType.SERVICE_RESTARTED,
      priority = EnginePriority.CRITICAL,
      arg0 = coordinator.code.toLong()
    )
  }

  fun resetForTesting() {
    synchronized(lock) {
      tickJob?.cancel()
      tickJob = null
      if (nativeHandle != 0L) {
        runCatching { NativeCapsuleEngine.nativeDestroyEngine(nativeHandle) }
        nativeHandle = 0L
      }
      jvmTotalEvents = 0L
      jvmStateVersion = 1L
      jvmRestartCount = 0L
      jvmSuppressedMask = 0L
      jvmCoordinator = ServiceCoordinatorKind.NONE
      _snapshot.value = EngineSnapshot()
      ensureNativeInitialized()
    }
  }

  private fun applySnapshotArrayLocked(arr: LongArray): EngineSnapshot {
    val parsed = EngineSnapshot.fromLongArray(arr)
    _snapshot.value = parsed
    return parsed
  }

  private fun refreshDiagnosticsLocked() {
    if (nativeHandle != 0L) {
      val diagArr = runCatching { NativeCapsuleEngine.nativeGetDiagnostics(nativeHandle) }.getOrNull()
      _diagnostics.value = EngineDiagnostics.fromLongArray(diagArr, nativeLoaded = true)
    } else {
      _diagnostics.value = EngineDiagnostics(
        stateVersion = jvmStateVersion,
        totalEnqueued = jvmTotalEvents,
        serviceRestartCount = jvmRestartCount,
        activeCoordinatorCode = jvmCoordinator.code,
        nativeLoaded = false
      )
    }
  }

  private fun ensureTickerIfNeededLocked(snap: EngineSnapshot) {
    if (!NativeCapsuleEngine.isNativeLoaded) return
    val needsTick = snap.hasPendingTimedState()
    if (!needsTick) {
      tickJob?.cancel()
      tickJob = null
      return
    }
    if (tickJob?.isActive == true) return
    tickJob = scope.launch {
      while (isActive) {
        delay(250L)
        val cur = _snapshot.value
        if (!cur.hasPendingTimedState()) {
          synchronized(lock) {
            if (!_snapshot.value.hasPendingTimedState()) {
              tickJob = null
            }
          }
          break
        }
        tick(System.currentTimeMillis())
      }
    }
  }

  private fun applyJvmFallbackLocked(type: EngineEventType, arg0: Long, flagBits: Int) {
    jvmTotalEvents++
    val cur = _snapshot.value
    var next = cur.copy(stateVersion = ++jvmStateVersion)
    when (type) {
      EngineEventType.CAPSULE_EXPANDED -> next = next.copy(
        mode = EngineCapsuleVisibilityMode.EXPANDED,
        capsuleVisible = true,
        isExpanded = true
      )
      EngineEventType.CAPSULE_COLLAPSED -> next = next.copy(
        mode = EngineCapsuleVisibilityMode.MINI,
        isExpanded = false
      )
      EngineEventType.CAPSULE_DISMISSED -> next = next.copy(
        mode = EngineCapsuleVisibilityMode.DISMISSED_TO_NOTIFICATION,
        capsuleVisible = false,
        isExpanded = false
      )
      EngineEventType.CAPSULE_RESTORED -> next = next.copy(
        mode = if ((flagBits and 1) != 0) EngineCapsuleVisibilityMode.EXPANDED else EngineCapsuleVisibilityMode.MINI,
        capsuleVisible = true,
        isExpanded = (flagBits and 1) != 0
      )
      EngineEventType.SERVICE_RESTARTED -> {
        jvmRestartCount++
        next = next.copy(serviceRestartCount = jvmRestartCount)
      }
      EngineEventType.ACTIVE_COORDINATOR_CHANGED -> {
        val candidate = ServiceCoordinatorKind.fromCode(arg0.toInt())
        val connected = (flagBits and 1) != 0
        jvmCoordinator = when {
          connected && (candidate == ServiceCoordinatorKind.ACCESSIBILITY || jvmCoordinator == ServiceCoordinatorKind.NONE) -> candidate
          !connected && jvmCoordinator == candidate -> ServiceCoordinatorKind.NONE
          else -> jvmCoordinator
        }
        next = next.copy(activeCoordinator = jvmCoordinator)
      }
      EngineEventType.CARD_SUPPRESSED -> {
        val cardOrdinal = arg0.toInt()
        if (cardOrdinal in IslandActiveCard.entries.indices) {
          val bit = 1L shl cardOrdinal
          jvmSuppressedMask = if ((flagBits and 1) != 0) jvmSuppressedMask or bit else jvmSuppressedMask and bit.inv()
          next = next.copy(suppressedMask = jvmSuppressedMask)
        }
      }
      else -> Unit
    }
    _snapshot.value = next
    refreshDiagnosticsLocked()
  }
}
