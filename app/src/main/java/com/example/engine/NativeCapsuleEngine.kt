package com.example.engine

import android.util.Log

/**
 * Direct JNI binding to the Rust `capsule_core` native library (`libcapsule_core.so`).
 * All method signatures and JNI symbol names match `rust/capsule_core/src/jni_bridge.rs`.
 */
object NativeCapsuleEngine {
  private const val TAG = "NativeCapsuleEngine"

  @Volatile
  var isNativeLoaded: Boolean = false
    private set

  @Volatile
  var loadError: String? = null
    private set

  init {
    try {
      System.loadLibrary("capsule_core")
      isNativeLoaded = true
    } catch (e: UnsatisfiedLinkError) {
      // Expected inside host JVM/Robolectric unit tests where Android ABI .so files cannot dlopen.
      isNativeLoaded = false
      loadError = e.message
      Log.w(TAG, "Native capsule_core library not loaded in current environment: ${e.message}")
    } catch (e: Throwable) {
      isNativeLoaded = false
      loadError = e.message
      Log.e(TAG, "Unexpected error loading capsule_core library", e)
    }
  }

  @JvmStatic
  external fun nativeCreateEngine(): Long

  @JvmStatic
  external fun nativeDestroyEngine(handle: Long)

  @JvmStatic
  external fun nativeUpdateConfig(
    handle: Long,
    configArr: LongArray,
    nowMs: Long
  ): LongArray?

  @JvmStatic
  external fun nativeDispatchEvent(
    handle: Long,
    eventType: Int,
    priority: Int,
    timestampMs: Long,
    sourceSeq: Long,
    arg0: Long,
    arg1: Long,
    arg2: Long,
    flagBits: Int,
    strA: String?,
    strB: String?,
    strC: String?,
    strD: String?
  ): LongArray?

  @JvmStatic
  external fun nativeTick(handle: Long, nowMs: Long): LongArray?

  @JvmStatic
  external fun nativePollSnapshot(
    handle: Long,
    lastSeenVersion: Long,
    nowMs: Long
  ): LongArray?

  @JvmStatic
  external fun nativeGetDiagnostics(handle: Long): LongArray?
}
