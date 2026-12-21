package com.example.service

import android.app.AlarmManager
import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.CapsuleSettingsManager
import com.example.engine.ServiceCoordinatorKind
import com.example.media.MediaSessionHolder
import com.example.media.MediaTrackInfo
import com.example.ui.capsule.CapsuleMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Standard Foreground Overlay Service powered by SYSTEM_ALERT_WINDOW (TYPE_APPLICATION_OVERLAY).
 * Ensures the Dynamic Capsule floats over all apps as soon as the user grants
 * "Display over other apps", without requiring Accessibility Service activation.
 * Automatically yields if FloatingCapsuleService (AccessibilityService) is active.
 */
class OverlayCapsuleService : Service() {

  private var coordinator: CapsuleWindowCoordinator? = null
  private val fallbackMode = MutableStateFlow(CapsuleMode.MINI)

  val capsuleMode: StateFlow<CapsuleMode>
    get() = coordinator?.capsuleMode ?: fallbackMode.asStateFlow()

  private var lastNotificationRenderKey: OverlayNotificationRenderKey? = null
  private var actionReceiverRegistered = false
  @Volatile private var isExplicitStop = false

  private val actionReceiver = object : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
      when (intent?.action) {
        ACTION_STOP_SERVICE -> {
          isExplicitStop = true
          CapsuleSettingsManager.getInstance(this@OverlayCapsuleService).updateServiceEnabled(false)
          stopSelf()
        }
        ACTION_RESTORE_CAPSULE -> {
          isExplicitStop = false
          restoreFromNotification()
        }
        ACTION_TOGGLE_PLAY_PAUSE -> {
          MediaSessionHolder.togglePlayPause()
        }
      }
    }
  }

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onCreate() {
    super.onCreate()
    isExplicitStop = false
    _isRunning.value = true

    createNotificationChannel()
    if (!promoteToForeground()) {
      stopSelf()
      return
    }
    registerNotificationActionReceiver()

    coordinator?.destroy()
    coordinator = CapsuleWindowCoordinator(
      service = this,
      tag = TAG,
      coordinatorKind = ServiceCoordinatorKind.OVERLAY,
      windowType = overlayWindowType,
      yieldToAccessibility = true,
      requireDrawOverlaysPermission = true,
      onStopServiceRequested = { stopSelf() },
      onNotificationStateChanged = { isDismissed, track ->
        updateNotification(isDismissed, track)
      }
    ).also { it.start() }
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    val settings = CapsuleSettingsManager.getInstance(this).settings.value
    if (!Settings.canDrawOverlays(this) || !settings.serviceEnabled) {
      isExplicitStop = true
      stopSelf()
      return START_NOT_STICKY
    }
    isExplicitStop = false
    if (intent?.action == ACTION_RESTORE_CAPSULE) {
      restoreFromNotification()
    }
    if (!promoteToForeground()) {
      stopSelf()
      return START_NOT_STICKY
    }
    return START_STICKY
  }

  override fun onTaskRemoved(rootIntent: Intent?) {
    super.onTaskRemoved(rootIntent)
    if (isExplicitStop) return
    // Android 15 (API 35+) enforces stricter background specialUse foreground service start rules.
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) return
    val settings = CapsuleSettingsManager.getInstance(this).settings.value
    if (!settings.serviceEnabled || !Settings.canDrawOverlays(this) || FloatingCapsuleService.isConnected.value) {
      return
    }
    try {
      val restartIntent = Intent(applicationContext, OverlayCapsuleService::class.java).apply {
        action = ACTION_RESTORE_CAPSULE
      }
      val pendingIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        PendingIntent.getForegroundService(
          applicationContext,
          2025,
          restartIntent,
          PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
        )
      } else {
        PendingIntent.getService(
          applicationContext,
          2025,
          restartIntent,
          PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
        )
      }
      val am = getSystemService(Context.ALARM_SERVICE) as? AlarmManager
      am?.set(
        AlarmManager.ELAPSED_REALTIME,
        SystemClock.elapsedRealtime() + 800L,
        pendingIntent
      )
    } catch (e: Exception) {
      Log.w(TAG, "Failed scheduling overlay restart onTaskRemoved", e)
    }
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

  private fun promoteToForeground(): Boolean {
    return try {
      val isDismissed = coordinator?.currentIsDismissedToNotification() ?: false
      val track = MediaSessionHolder.currentTrack.value
      val renderKey = buildNotificationRenderKey(isDismissed, track)
      val notification = buildServiceNotification(
        isDismissed = isDismissed,
        track = track
      )
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        ServiceCompat.startForeground(
          this,
          NOTIFICATION_ID,
          notification,
          ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        )
      } else {
        startForeground(NOTIFICATION_ID, notification)
      }
      lastNotificationRenderKey = renderKey
      true
    } catch (e: Exception) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        e is ForegroundServiceStartNotAllowedException
      ) {
        Log.w(TAG, "ForegroundServiceStartNotAllowedException in promoteToForeground", e)
      } else {
        Log.e(TAG, "Failed starting foreground notification", e)
      }
      false
    }
  }

  private val overlayWindowType: Int
    get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
    } else {
      @Suppress("DEPRECATION")
      WindowManager.LayoutParams.TYPE_PHONE
    }

  private fun createNotificationChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val channel = NotificationChannel(
        CHANNEL_ID,
        "Dynamic Capsule Overlay",
        NotificationManager.IMPORTANCE_LOW
      ).apply {
        description = "Keeps Dynamic Capsule active above other applications"
        setShowBadge(false)
      }
      val manager = getSystemService(NotificationManager::class.java)
      manager?.createNotificationChannel(channel)
    }
  }

  private fun buildServiceNotification(isDismissed: Boolean, track: MediaTrackInfo?): Notification {
    val restoreIntent = Intent(ACTION_RESTORE_CAPSULE).setPackage(packageName)
    val restorePendingIntent = PendingIntent.getBroadcast(
      this, 201, restoreIntent,
      PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    val openAppIntent = Intent(this, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val openAppPendingIntent = PendingIntent.getActivity(
      this, 200, openAppIntent,
      PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    val stopIntent = Intent(ACTION_STOP_SERVICE).setPackage(packageName)
    val stopPendingIntent = PendingIntent.getBroadcast(
      this, 202, stopIntent,
      PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    val title: String
    val text: String
    if (isDismissed && track != null) {
      title = "🎵 ${track.title}"
      text = "${track.artist.ifEmpty { "Dynamic Capsule" }} • اضغط للاستعادة إلى الشاشة"
    } else if (isDismissed) {
      title = "Dynamic Capsule"
      text = "تم نقل الكبسولة إلى الإشعارات • اضغط للاستعادة"
    } else {
      title = "Dynamic Capsule نشط"
      text = "الكبسولة التفاعلية تعمل فوق التطبيقات"
    }

    val builder = NotificationCompat.Builder(this, CHANNEL_ID)
      .setContentTitle(title)
      .setContentText(text)
      .setSmallIcon(R.mipmap.ic_launcher)
      .setContentIntent(if (isDismissed) restorePendingIntent else openAppPendingIntent)
      .setOngoing(true)
      .setPriority(NotificationCompat.PRIORITY_LOW)

    if (isDismissed) {
      builder.addAction(android.R.drawable.ic_menu_upload, "إظهار الكبسولة", restorePendingIntent)
      if (track != null) {
        val toggleIntent = Intent(ACTION_TOGGLE_PLAY_PAUSE).setPackage(packageName)
        val togglePendingIntent = PendingIntent.getBroadcast(
          this, 203, toggleIntent,
          PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val icon = if (track.isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        val label = if (track.isPlaying) "إيقاف مؤقت" else "تشغيل"
        builder.addAction(icon, label, togglePendingIntent)
      }
    } else {
      builder.addAction(android.R.drawable.ic_menu_preferences, "الإعدادات", openAppPendingIntent)
    }

    builder.addAction(android.R.drawable.ic_menu_close_clear_cancel, "إيقاف", stopPendingIntent)
    return builder.build()
  }

  private fun buildNotificationRenderKey(
    isDismissed: Boolean,
    track: MediaTrackInfo?
  ): OverlayNotificationRenderKey {
    return if (isDismissed && track != null) {
      OverlayNotificationRenderKey(
        isDismissed = true,
        title = track.title,
        artist = track.artist,
        isPlaying = track.isPlaying
      )
    } else {
      OverlayNotificationRenderKey(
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
      manager.notify(NOTIFICATION_ID, buildServiceNotification(isDismissed, track))
      lastNotificationRenderKey = key
    } catch (e: Exception) {
      Log.e(TAG, "Error updating overlay notification", e)
    }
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
    } catch (_: Exception) {
    } finally {
      actionReceiverRegistered = false
    }
  }

  override fun onDestroy() {
    _isRunning.value = false
    coordinator?.destroy()
    coordinator = null
    lastNotificationRenderKey = null
    unregisterNotificationActionReceiver()
    super.onDestroy()
  }

  companion object {
    private const val TAG = "OverlayCapsuleService"
    private const val CHANNEL_ID = "dynamic_capsule_overlay_channel"
    private const val NOTIFICATION_ID = 2002
    const val ACTION_STOP_SERVICE = "com.example.overlay.action.STOP_SERVICE"
    const val ACTION_RESTORE_CAPSULE = "com.example.overlay.action.RESTORE_CAPSULE"
    const val ACTION_TOGGLE_PLAY_PAUSE = "com.example.overlay.action.TOGGLE_PLAY_PAUSE"

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    /**
     * Starts [OverlayCapsuleService] safely with Android 15 (API 35) `specialUse` FGS guards
     * and [ForegroundServiceStartNotAllowedException] handling.
     */
    fun tryStartOverlayService(
      context: Context,
      action: String = ACTION_RESTORE_CAPSULE,
      fromBootCompleted: Boolean = false
    ): Boolean {
      val appContext = context.applicationContext
      if (FloatingCapsuleService.isConnected.value) return false
      if (!Settings.canDrawOverlays(appContext)) return false
      val settings = CapsuleSettingsManager.getInstance(appContext).settings.value
      if (!settings.serviceEnabled) return false

      // Android 15 prohibits starting specialUse foreground services directly from BOOT_COMPLETED.
      if (fromBootCompleted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
        Log.i(TAG, "Skipping BOOT_COMPLETED specialUse FGS start on Android 15+")
        return false
      }

      val intent = Intent(appContext, OverlayCapsuleService::class.java).apply {
        this.action = action
      }
      return try {
        ContextCompat.startForegroundService(appContext, intent)
        true
      } catch (e: Exception) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
          e is ForegroundServiceStartNotAllowedException
        ) {
          Log.w(TAG, "ForegroundServiceStartNotAllowedException suppressed for action=$action", e)
        } else {
          Log.w(TAG, "Failed starting OverlayCapsuleService for action=$action", e)
        }
        false
      }
    }
  }
}

private data class OverlayNotificationRenderKey(
  val isDismissed: Boolean,
  val title: String,
  val artist: String,
  val isPlaying: Boolean
)
