package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.CapsuleSettingsManager
import com.example.engine.ServiceCoordinatorKind
import com.example.island.IslandStateManager
import com.example.media.MediaSessionHolder
import com.example.media.MediaTrackInfo
import com.example.ui.capsule.CapsuleMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class FloatingCapsuleService : AccessibilityService() {

  private var coordinator: CapsuleWindowCoordinator? = null
  private val fallbackMode = MutableStateFlow(CapsuleMode.MINI)
  private val fallbackDismissed = MutableStateFlow(false)

  val capsuleMode: StateFlow<CapsuleMode>
    get() = coordinator?.capsuleMode ?: fallbackMode.asStateFlow()

  val isDismissedToNotification: StateFlow<Boolean>
    get() = coordinator?.isDismissedToNotification ?: fallbackDismissed.asStateFlow()

  private var lastNotificationRenderKey: AccessibilityNotificationRenderKey? = null
  private var actionReceiverRegistered = false
  @Volatile private var isStopRequested = false

  private val actionReceiver = object : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
      when (intent?.action) {
        ACTION_STOP_SERVICE -> {
          isStopRequested = true
          CapsuleSettingsManager.getInstance(this@FloatingCapsuleService).updateServiceEnabled(false)
          cancelNotification()
        }
        ACTION_RESTORE_CAPSULE -> {
          isStopRequested = false
          restoreFromNotification()
        }
        ACTION_TOGGLE_PLAY_PAUSE -> {
          MediaSessionHolder.togglePlayPause()
        }
      }
    }
  }

  override fun onServiceConnected() {
    super.onServiceConnected()
    isStopRequested = false
    _isConnected.value = true

    createNotificationChannel()
    registerNotificationActionReceiver()

    coordinator?.destroy()
    coordinator = CapsuleWindowCoordinator(
      service = this,
      tag = TAG,
      coordinatorKind = ServiceCoordinatorKind.ACCESSIBILITY,
      windowType = OVERLAY_WINDOW_TYPE,
      yieldToAccessibility = false,
      requireDrawOverlaysPermission = false,
      onStopServiceRequested = { cancelNotification() },
      onNotificationStateChanged = { isDismissed, track ->
        updateNotification(isDismissed, track)
      }
    ).also { it.start() }
  }

  override fun onAccessibilityEvent(event: AccessibilityEvent?) {
    // Inspect only foreground package switches for App-to-Capsule Morph; window content is never accessed.
    if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
      IslandStateManager.onAccessibilityWindowPackageChanged(
        context = this,
        packageName = event.packageName?.toString(),
        windowClassName = event.className?.toString()
      )
    }
  }

  override fun onInterrupt() {
    // No accessibility feedback streams are needed.
  }

  override fun onConfigurationChanged(newConfig: Configuration) {
    super.onConfigurationChanged(newConfig)
    coordinator?.onConfigurationChanged(newConfig)
  }

  fun dismissToNotification() {
    coordinator?.dismissToNotification()
  }

  fun restoreFromNotification() {
    coordinator?.restoreFromNotification()
  }

  private fun registerNotificationActionReceiver() {
    if (actionReceiverRegistered) return
    val filter = IntentFilter().apply {
      addAction(ACTION_STOP_SERVICE)
      addAction(ACTION_RESTORE_CAPSULE)
      addAction(ACTION_TOGGLE_PLAY_PAUSE)
    }
    ContextCompat.registerReceiver(
      this,
      actionReceiver,
      filter,
      ContextCompat.RECEIVER_NOT_EXPORTED
    )
    actionReceiverRegistered = true
  }

  private fun unregisterNotificationActionReceiver() {
    if (!actionReceiverRegistered) return
    try {
      unregisterReceiver(actionReceiver)
    } catch (e: Exception) {
      Log.w(TAG, "Receiver already unregistered", e)
    } finally {
      actionReceiverRegistered = false
    }
  }

  private fun buildDismissedNotification(track: MediaTrackInfo? = null): Notification {
    val restoreIntent = Intent(ACTION_RESTORE_CAPSULE).setPackage(packageName)
    val restorePendingIntent = PendingIntent.getBroadcast(
      this, 101, restoreIntent,
      PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    val openAppIntent = Intent(this, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val openAppPendingIntent = PendingIntent.getActivity(
      this, 0, openAppIntent,
      PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    val stopIntent = Intent(ACTION_STOP_SERVICE).setPackage(packageName)
    val stopPendingIntent = PendingIntent.getBroadcast(
      this, 1, stopIntent,
      PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    val title: String
    val text: String
    if (track != null) {
      title = "🎵 ${track.title}"
      text = "${track.artist.ifEmpty { "Dynamic Capsule" }} • اضغط للاستعادة إلى الشاشة"
    } else {
      title = "Dynamic Capsule"
      text = "تم نقل الكبسولة إلى الإشعارات • اضغط للاستعادة"
    }

    val builder = NotificationCompat.Builder(this, CHANNEL_ID)
      .setContentTitle(title)
      .setContentText(text)
      .setSmallIcon(R.mipmap.ic_launcher)
      .setContentIntent(restorePendingIntent)
      .setOngoing(true)
      .setPriority(NotificationCompat.PRIORITY_LOW)
      .addAction(
        android.R.drawable.ic_menu_upload,
        "إظهار الكبسولة",
        restorePendingIntent
      )
      .addAction(
        android.R.drawable.ic_menu_preferences,
        "الإعدادات",
        openAppPendingIntent
      )

    if (track != null) {
      val toggleIntent = Intent(ACTION_TOGGLE_PLAY_PAUSE).setPackage(packageName)
      val togglePendingIntent = PendingIntent.getBroadcast(
        this, 102, toggleIntent,
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
      )
      val playPauseIcon = if (track.isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
      val playPauseTitle = if (track.isPlaying) "إيقاف مؤقت" else "تشغيل"
      builder.addAction(playPauseIcon, playPauseTitle, togglePendingIntent)
    }

    builder.addAction(android.R.drawable.ic_menu_close_clear_cancel, "إخفاء", stopPendingIntent)

    return builder.build()
  }

  private fun buildNotificationRenderKey(
    isDismissed: Boolean,
    track: MediaTrackInfo?
  ): AccessibilityNotificationRenderKey {
    return if (isDismissed && track != null) {
      AccessibilityNotificationRenderKey(
        isDismissed = true,
        title = track.title,
        artist = track.artist,
        isPlaying = track.isPlaying
      )
    } else {
      AccessibilityNotificationRenderKey(
        isDismissed = isDismissed,
        title = "",
        artist = "",
        isPlaying = false
      )
    }
  }

  private fun updateNotification(isDismissed: Boolean, track: MediaTrackInfo? = null) {
    val key = buildNotificationRenderKey(isDismissed, track)
    if (key == lastNotificationRenderKey) return
    try {
      val manager = getSystemService(NotificationManager::class.java) ?: return
      if (isDismissed) {
        manager.notify(NOTIFICATION_ID, buildDismissedNotification(track))
      } else {
        manager.cancel(NOTIFICATION_ID)
      }
      lastNotificationRenderKey = key
    } catch (e: Exception) {
      Log.e(TAG, "Error updating notification", e)
    }
  }

  private fun cancelNotification() {
    try {
      getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
      lastNotificationRenderKey = AccessibilityNotificationRenderKey(
        isDismissed = false,
        title = "",
        artist = "",
        isPlaying = false
      )
    } catch (e: Exception) {
      Log.e(TAG, "Error canceling notification", e)
    }
  }

  private fun createNotificationChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val channel = NotificationChannel(
        CHANNEL_ID,
        "Dynamic Capsule Notifications",
        NotificationManager.IMPORTANCE_LOW
      ).apply {
        description = "Restore capsule actions when swiped to notifications"
        setShowBadge(false)
      }
      val manager = getSystemService(NotificationManager::class.java)
      manager?.createNotificationChannel(channel)
    }
  }

  private fun cleanupResources() {
    _isConnected.value = false
    coordinator?.destroy()
    coordinator = null
    unregisterNotificationActionReceiver()
    cancelNotification()
    lastNotificationRenderKey = null
  }

  private fun startFallbackOverlayIfNeeded() {
    if (isStopRequested) return
    OverlayCapsuleService.tryStartOverlayService(
      context = applicationContext,
      action = OverlayCapsuleService.ACTION_RESTORE_CAPSULE
    )
  }

  override fun onUnbind(intent: Intent?): Boolean {
    cleanupResources()
    startFallbackOverlayIfNeeded()
    return super.onUnbind(intent)
  }

  override fun onDestroy() {
    cleanupResources()
    startFallbackOverlayIfNeeded()
    super.onDestroy()
  }

  companion object {
    private const val TAG = "FloatingCapsuleService"
    private const val CHANNEL_ID = "dynamic_capsule_channel"
    private const val NOTIFICATION_ID = 2001
    const val OVERLAY_WINDOW_TYPE = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
    const val ACTION_STOP_SERVICE = "com.example.action.STOP_SERVICE"
    const val ACTION_RESTORE_CAPSULE = "com.example.action.RESTORE_CAPSULE"
    const val ACTION_TOGGLE_PLAY_PAUSE = "com.example.action.TOGGLE_PLAY_PAUSE"

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    fun isAccessibilityServiceEnabled(context: Context): Boolean {
      if (_isConnected.value) return true

      val expectedFull = ComponentName(context, FloatingCapsuleService::class.java).flattenToString()
      val expectedShort = ComponentName(context, FloatingCapsuleService::class.java).flattenToShortString()
      val serviceClassName = FloatingCapsuleService::class.java.name

      try {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        val enabledServices = am?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        if (enabledServices != null) {
          val foundInManager = enabledServices.any { info ->
            val id = info.id ?: ""
            val svcInfo = info.resolveInfo?.serviceInfo
            id.equals(expectedFull, ignoreCase = true) ||
              id.equals(expectedShort, ignoreCase = true) ||
              (svcInfo?.packageName == context.packageName && svcInfo?.name == serviceClassName)
          }
          if (foundInManager) return true
        }
      } catch (e: Exception) {
        Log.w(TAG, "Failed querying AccessibilityManager", e)
      }

      return try {
        val enabledSetting = Settings.Secure.getString(
          context.contentResolver,
          Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        enabledSetting.split(':').any { entry ->
          val trimmed = entry.trim()
          trimmed.equals(expectedFull, ignoreCase = true) ||
            trimmed.equals(expectedShort, ignoreCase = true)
        }
      } catch (e: Exception) {
        Log.w(TAG, "Failed reading ENABLED_ACCESSIBILITY_SERVICES", e)
        false
      }
    }

    fun openAccessibilitySettings(context: Context) {
      val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
        if (context !is Activity) {
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      }
      try {
        context.startActivity(intent)
      } catch (e: Exception) {
        Log.e(TAG, "Failed to open Accessibility Settings", e)
      }
    }
  }
}

private data class AccessibilityNotificationRenderKey(
  val isDismissed: Boolean,
  val title: String,
  val artist: String,
  val isPlaying: Boolean
)
