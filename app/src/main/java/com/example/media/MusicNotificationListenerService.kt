package com.example.media

import android.app.Notification
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.example.data.CapsuleSettingsManager
import com.example.island.CallManager
import com.example.island.CallPhase
import com.example.island.IslandStateManager
import com.example.service.FloatingCapsuleService
import com.example.service.OverlayCapsuleService

class MusicNotificationListenerService : NotificationListenerService() {

  private var mediaSessionManager: MediaSessionManager? = null
  private var currentController: MediaController? = null
  private var sessionComponent: ComponentName? = null
  private var activeMediaPackages: Set<String> = emptySet()
  private var lastChildNotificationByPkg: MutableMap<String, Long> = mutableMapOf()
  private val cachedAppLabels = mutableMapOf<String, String>()
  @Volatile private var metadataDirtyForArt: Boolean = true
  private var lastOverlayReviveAttemptMs: Long = 0L

  private fun ensureOverlayServiceAliveIfNeeded() {
    val now = SystemClock.elapsedRealtime()
    if (now - lastOverlayReviveAttemptMs < 15_000L) return
    lastOverlayReviveAttemptMs = now
    if (FloatingCapsuleService.isConnected.value || OverlayCapsuleService.isRunning.value) return
    OverlayCapsuleService.tryStartOverlayService(
      context = this,
      action = OverlayCapsuleService.ACTION_RESTORE_CAPSULE
    )
  }

  private fun isNotificationMediaRelated(
    pkg: String,
    notif: Notification?,
    extras: android.os.Bundle?
  ): Boolean {
    if (currentController == null) return true
    if (notif?.category == Notification.CATEGORY_TRANSPORT || notif?.category == "transport") return true
    if (extras != null) {
      if (extras.containsKey(Notification.EXTRA_MEDIA_SESSION) ||
        extras.containsKey("android.mediaSession") ||
        extras.getString(Notification.EXTRA_TEMPLATE)?.contains("MediaStyle", ignoreCase = true) == true
      ) {
        return true
      }
    }
    if (pkg.isNotBlank()) {
      if (pkg == currentController?.packageName ||
        pkg in activeMediaPackages ||
        isDedicatedMediaPackage(pkg.lowercase())
      ) {
        return true
      }
    }
    return false
  }

  private fun resolveCachedAppName(pkg: String, fallback: String): String {
    if (pkg.isBlank()) return fallback
    cachedAppLabels[pkg]?.let { return it }
    val resolved = try {
      val appInfo = packageManager.getApplicationInfo(pkg, 0)
      packageManager.getApplicationLabel(appInfo).toString()
    } catch (_: Exception) {
      fallback
    }
    if (resolved != fallback) {
      cachedAppLabels[pkg] = resolved
    }
    return resolved
  }

  private val sessionCallback = object : MediaController.Callback() {
    override fun onPlaybackStateChanged(state: PlaybackState?) {
      super.onPlaybackStateChanged(state)
      syncCurrentSession()
    }

    override fun onMetadataChanged(metadata: MediaMetadata?) {
      super.onMetadataChanged(metadata)
      metadataDirtyForArt = true
      syncCurrentSession()
    }

    override fun onExtrasChanged(extras: android.os.Bundle?) {
      super.onExtrasChanged(extras)
      syncCurrentSession()
    }

    override fun onSessionDestroyed() {
      super.onSessionDestroyed()
      currentController = null
      MediaSessionHolder.updateActiveController(null)
      refreshActiveSessions()
    }
  }

  private val sessionsChangedListener =
    MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
      updateActiveControllerFromList(controllers)
    }

  override fun onCreate() {
    super.onCreate()
    sessionComponent = ComponentName(this, MusicNotificationListenerService::class.java)
    mediaSessionManager = getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
    IslandStateManager.initialize(this)
  }

  override fun onListenerConnected() {
    super.onListenerConnected()
    MediaSessionHolder.setListenerConnected(true)
    ensureOverlayServiceAliveIfNeeded()
    try {
      sessionComponent?.let { comp ->
        mediaSessionManager?.addOnActiveSessionsChangedListener(sessionsChangedListener, comp)
        refreshActiveSessions()
      }
      syncExistingNotifications()
    } catch (e: SecurityException) {
      Log.e(TAG, "SecurityException registering session listener", e)
    } catch (e: Exception) {
      Log.e(TAG, "Error registering session listener", e)
    }
  }

  private fun syncExistingNotifications() {
    try {
      val currentNotifs = activeNotifications ?: return
      for (sbn in currentNotifs) {
        val pkg = sbn?.packageName ?: continue
        if (pkg == packageName) continue
        val notif = sbn.notification ?: continue
        val extras = notif.extras ?: continue
        val settings = CapsuleSettingsManager.getInstance(this).settings.value
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString() ?: ""
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString() ?: ""

        if (settings.enableTimer && handleClockTimerNotification(sbn, notif, extras, pkg, title, text, subText, bigText)) {
          continue
        }
        if (settings.enableNavigationAlerts && handleNavigationNotification(sbn, notif, pkg, title, text, subText)) {
          continue
        }
        if (settings.enableDeliveryAlerts && handleDeliveryNotification(sbn, notif, extras, pkg, title, text, subText, bigText)) {
          continue
        }
        if (settings.enablePrivacyAlerts && handleVoiceRecorderNotification(sbn, notif, extras, pkg, title, text)) {
          continue
        }
        if (settings.enableDownloadProgress) {
          handleDownloadProgressNotification(sbn, notif, extras, pkg, title, text)
        }
      }
    } catch (e: Exception) {
      Log.w(TAG, "Could not sync existing notifications", e)
    }
  }

  override fun onListenerDisconnected() {
    super.onListenerDisconnected()
    MediaSessionHolder.setListenerConnected(false)
    cleanupController()
    try {
      mediaSessionManager?.removeOnActiveSessionsChangedListener(sessionsChangedListener)
    } catch (e: Exception) {
      Log.e(TAG, "Error removing session listener", e)
    }
  }

  override fun onNotificationPosted(sbn: StatusBarNotification?) {
    super.onNotificationPosted(sbn)
    if (sbn == null) return

    val pkg = sbn.packageName ?: ""
    if (pkg == packageName) return

    val notif = sbn.notification ?: return
    val extras = notif.extras ?: return

    ensureOverlayServiceAliveIfNeeded()
    if (isNotificationMediaRelated(pkg, notif, extras)) {
      refreshActiveSessions()
    }

    val settings = CapsuleSettingsManager.getInstance(this).settings.value

    val appDisplayName = resolveCachedAppName(pkg, pkg)
    val (title, text) = extractNotificationTitleAndText(notif, extras, appDisplayName)

    val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString() ?: ""
    val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString() ?: ""

    // Explicit check: Only end call state when the notification actually belongs to a call/dialer/comm context
    val isMissedOrEndedCall = isCallTerminationNotification(
      pkg = pkg,
      category = notif.category,
      title = title,
      text = text,
      hasActiveCall = IslandStateManager.callState.value.isActive,
      subText = subText
    )

    if (isMissedOrEndedCall) {
      IslandStateManager.endCall()
      return
    }

    var ansIntent: PendingIntent? = null
    var decIntent: PendingIntent? = null

    // 1. Check CallStyle Extras (Android 12+)
    val callTypeExtra = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      @Suppress("DEPRECATION")
      ansIntent = extras.getParcelable(Notification.EXTRA_ANSWER_INTENT)
      @Suppress("DEPRECATION")
      decIntent = extras.getParcelable(Notification.EXTRA_DECLINE_INTENT)
        ?: extras.getParcelable(Notification.EXTRA_HANG_UP_INTENT)
      extras.getInt(Notification.EXTRA_CALL_TYPE, -1)
    } else {
      -1
    }

    // 2. Scan Actions carefully (ignore Mute / Speaker / Video / Reply-with-SMS utility actions)
    val actions = notif.actions ?: emptyArray()
    for (action in actions) {
      val t = action.title?.toString()?.lowercase()?.trim() ?: ""
      val isUtilityAction = t.contains("mute") || t.contains("speaker") ||
        t.contains("bluetooth") || t.contains("audio") || t.contains("video") ||
        t.contains("camera") || t.contains("hold") || t.contains("record") ||
        t.contains("message") || t.contains("sms") || t.contains("reply") ||
        t.contains("كتم") || t.contains("صامت") || t.contains("مكبر") ||
        t.contains("سماعة") || t.contains("بلوتوث") || t.contains("فيديو") ||
        t.contains("كاميرا") || t.contains("تعليق") || t.contains("رسالة")
      if (isUtilityAction) continue

      val isDeclineTitle = t.contains("decline") || t.contains("reject") || t.contains("رفض") ||
        t.contains("hang") || t.contains("انهاء") || t.contains("إنهاء") ||
        t.contains("cancel") || t.contains("إلغاء") || t.contains("الغاء") ||
        t.contains("dismiss") || t.contains("end") || t.contains("قطع") ||
        t.contains("تجاهل") || t.contains("إغلاق") || t.contains("اغلاق")

      val isAnswerTitle = !isDeclineTitle && (
        t.contains("answer") || t.contains("accept") || t.contains("pickup") || t.contains("pick up") ||
          t.contains("اجابة") || t.contains("إجابة") || t.contains("قبول") || t.contains("موافقة") ||
          (t.contains("رد") && !t.contains("عدم") && !t.contains("لم"))
        )

      if (isAnswerTitle && ansIntent == null) {
        ansIntent = action.actionIntent
      } else if (isDeclineTitle && decIntent == null) {
        decIntent = action.actionIntent
      }
    }

    // Only infer missing Decline button from a 2-action incoming CallStyle notification;
    // NEVER infer an Answer button from an outgoing/ongoing call's utility action (e.g. Speaker/Mute).
    val isExplicitIncomingExtra = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
      callTypeExtra == Notification.CallStyle.CALL_TYPE_INCOMING
    if (actions.size >= 2 && ansIntent != null && decIntent == null && isExplicitIncomingExtra) {
      decIntent = actions.firstOrNull { action ->
        val t = action.title?.toString()?.lowercase()?.trim() ?: ""
        action.actionIntent != ansIntent && !t.contains("message") && !t.contains("رسالة")
      }?.actionIntent
    }

    val isCallCategory = notif.category == Notification.CATEGORY_CALL
    val lowerPkg = pkg.lowercase()
    val isKnownPhoneApp = lowerPkg.contains("dialer") ||
      lowerPkg.contains("telecom") ||
      lowerPkg.contains("incall") ||
      lowerPkg.contains("phone")
    val isKnownVoipApp = isCommOrVoipPackage(lowerPkg)
    val hasCallActions = ansIntent != null || decIntent != null
    val isOngoingEvent = (notif.flags and Notification.FLAG_ONGOING_EVENT) != 0

    val isRealActiveCall = (isCallCategory && (hasCallActions || isOngoingEvent)) ||
      (isKnownPhoneApp && hasCallActions) ||
      (isKnownVoipApp && isOngoingEvent && hasCallActions)

    if (settings.enableCallAlerts && isRealActiveCall) {
      CallManager.setCallNotificationIntents(ansIntent, decIntent)

      val usesChronometer = extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER, false)
      val existingCall = IslandStateManager.callState.value
      val sameNotificationCall = existingCall.isActive &&
        (existingCall.notificationKey.isBlank() || existingCall.notificationKey == sbn.key)
      val prevPhase = if (sameNotificationCall) existingCall.phase else null

      val phase = classifyCallPhase(
        callTypeExtra = callTypeExtra,
        hasAnswerIntent = ansIntent != null,
        hasDeclineIntent = decIntent != null,
        isTelephonyRinging = IslandStateManager.isTelephonyRinging(),
        usesChronometer = usesChronometer,
        isOngoingEvent = isOngoingEvent,
        title = title,
        text = text,
        subText = subText,
        bigText = bigText,
        previousPhase = prevPhase
      )

      val callerName = if (title.isNotBlank()) title else {
        if (phase == CallPhase.INCOMING_RINGING) "Incoming Call" else "مكالمة صادرة"
      }
      val callerNumber = if (text.isNotBlank()) text else "Mobile"

      if (phase == CallPhase.ONGOING && existingCall.isActive && existingCall.phase != CallPhase.ONGOING) {
        // Transition cleanly from INCOMING_RINGING or OUTGOING_RINGING into answered ONGOING call
        IslandStateManager.startCall(
          caller = callerName,
          number = callerNumber,
          isIncoming = false,
          phase = CallPhase.ONGOING,
          packageName = pkg,
          notificationKey = sbn.key
        )
      } else {
        IslandStateManager.startCall(
          caller = callerName,
          number = callerNumber,
          isIncoming = (phase == CallPhase.INCOMING_RINGING),
          phase = phase,
          packageName = pkg,
          notificationKey = sbn.key
        )
      }
      return
    }

    // 2. Real Clock Timer & Stopwatch Interception
    if (settings.enableTimer && handleClockTimerNotification(sbn, notif, extras, pkg, title, text, subText, bigText)) {
      return
    }

    // 3. Real Live Navigation (Google Maps / Waze notifications, zero API required)
    if (settings.enableNavigationAlerts && handleNavigationNotification(sbn, notif, pkg, title, text, subText)) {
      return
    }

    // 3b. Real Delivery Orders & Ride-Delivery Tracking (Talabat, HungerStation, Jahez, Careem, Noon, Aramex, etc.)
    if (settings.enableDeliveryAlerts && handleDeliveryNotification(sbn, notif, extras, pkg, title, text, subText, bigText)) {
      return
    }

    // 4. Real Voice Recorder Ongoing Notification
    if (settings.enablePrivacyAlerts && handleVoiceRecorderNotification(sbn, notif, extras, pkg, title, text)) {
      return
    }

    // 5. Real System / App Download & Install Progress
    if (settings.enableDownloadProgress && handleDownloadProgressNotification(sbn, notif, extras, pkg, title, text)) {
      return
    }

    // 5b. Real System Hotspot / Tethering Notification Fallback
    if (settings.enableNetworkAlerts && (pkg == "com.android.systemui" || pkg == "android" || pkg.contains("tether"))) {
      val combinedLower = "$title $text".lowercase()
      if (combinedLower.contains("hotspot") || combinedLower.contains("نقطة الاتصال") || combinedLower.contains("tethering")) {
        IslandStateManager.notifyHotspotFromSystemNotification(true)
        return
      }
    }

    // 6. App message notifications (respect excludedPackages, exclude ongoing services and track-change playback notifications)
    val templateExtra = extras.getString(Notification.EXTRA_TEMPLATE)
    val hasMediaSessionExtra = extras.containsKey(Notification.EXTRA_MEDIA_SESSION) ||
      extras.containsKey("android.mediaSession")
    val hasMessagingExtras = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
      extras.containsKey(Notification.EXTRA_MESSAGES) ||
        templateExtra?.contains("MessagingStyle", ignoreCase = true) == true
    } else {
      templateExtra?.contains("MessagingStyle", ignoreCase = true) == true
    }
    val actionTitles = actions.mapNotNull { it.title?.toString() }
    val activeTrack = MediaSessionHolder.currentTrack.value
    val knownMediaPkgs = activeMediaPackages + listOfNotNull(
      currentController?.packageName,
      activeTrack?.packageName?.takeIf { it.isNotBlank() },
      MediaSessionHolder.lastActiveMediaPackage.takeIf { it.isNotBlank() }
    )
    val elapsedSinceMedia = if (MediaSessionHolder.lastMediaInteractionElapsedMs > 0L) {
      (SystemClock.elapsedRealtime() - MediaSessionHolder.lastMediaInteractionElapsedMs).coerceAtLeast(0L)
    } else {
      Long.MAX_VALUE
    }
    val suppressAsMediaNotif = shouldSuppressMediaAppNotification(
      pkg = pkg,
      category = notif.category,
      templateExtra = templateExtra,
      hasMediaSessionExtra = hasMediaSessionExtra,
      hasMessagingExtras = hasMessagingExtras,
      title = title,
      text = text,
      actionTitles = actionTitles,
      activeTrack = activeTrack,
      activeMediaPackages = knownMediaPkgs,
      elapsedSinceMediaInteractionMs = elapsedSinceMedia,
      lastMediaInteractionPackage = MediaSessionHolder.lastMediaInteractionPackage
    )
    val isGroupSummary = (notif.flags and Notification.FLAG_GROUP_SUMMARY) != 0
    val nowMs = SystemClock.elapsedRealtime()
    val recentChildFromSamePkg = isGroupSummary &&
      ((lastChildNotificationByPkg[pkg] ?: 0L).let { it > 0L && nowMs - it <= 1_800L })

    if (settings.enableNotifications &&
      !suppressAsMediaNotif &&
      !recentChildFromSamePkg &&
      notif.category != Notification.CATEGORY_SERVICE &&
      !isOngoingEvent &&
      !settings.excludedPackages.contains(pkg)
    ) {
      if (title.isNotBlank() || text.isNotBlank()) {
        if (!isGroupSummary) {
          lastChildNotificationByPkg[pkg] = nowMs
        }
        val safeTitle = title.ifBlank { appDisplayName }
        val safeText = text.ifBlank { safeTitle }
        IslandStateManager.postNotificationEvent(appDisplayName, safeTitle, safeText, pkg, notif.contentIntent)
      }
    }
  }

  private fun handleClockTimerNotification(
    sbn: StatusBarNotification,
    notif: Notification,
    extras: android.os.Bundle,
    pkg: String,
    title: String,
    text: String,
    subText: String,
    bigText: String
  ): Boolean {
    val lowerPkg = pkg.lowercase()
    val isClockPkg = lowerPkg.contains("deskclock") ||
      lowerPkg.contains("alarmclock") ||
      lowerPkg.contains("clockpackage") ||
      lowerPkg.contains(".clock") ||
      lowerPkg.contains("clock") ||
      lowerPkg.contains("timer") ||
      lowerPkg.contains("stopwatch")
    val isAlarmCat = notif.category == Notification.CATEGORY_ALARM || notif.category == "stopwatch"
    if (!isClockPkg && !isAlarmCat) return false

    val combined = "$title $text $subText $bigText ${notif.tickerText ?: ""}".lowercase()
    val channelId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) (notif.channelId ?: "").lowercase() else ""

    // Ignore upcoming alarm reminders ("Upcoming alarm at 7:00 AM") so they don't pretend to be a timer
    val isUpcomingAlarm = combined.contains("upcoming alarm") ||
      combined.contains("next alarm") ||
      combined.contains("منبه قادم") ||
      combined.contains("المنبه القادم") ||
      combined.contains("المنبه التالي") ||
      channelId.contains("upcoming")
    if (isUpcomingAlarm) return false

    val showChronometer = extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER, false)
    val isCountDownExtra = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
      extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN, false)
    } else false

    var pauseResumeIntent: PendingIntent? = null
    var cancelIntent: PendingIntent? = null
    var hasResumeAction = false
    var hasPauseAction = false

    val actions = notif.actions ?: emptyArray()
    for (action in actions) {
      val t = action.title?.toString()?.lowercase() ?: ""
      when {
        t.contains("pause") || t.contains("إيقاف مؤقت") || t.contains("ايقاف مؤقت") -> {
          hasPauseAction = true
          pauseResumeIntent = action.actionIntent
        }
        t.contains("resume") || t.contains("start") || t.contains("استئناف") || t.contains("متابعة") || t.contains("تشغيل") -> {
          hasResumeAction = true
          pauseResumeIntent = action.actionIntent
        }
        t.contains("cancel") || t.contains("delete") || t.contains("stop") || t.contains("dismiss") ||
          t.contains("إلغاء") || t.contains("الغاء") || t.contains("حذف") || t.contains("إيقاف") || t.contains("ايقاف") -> {
          if (cancelIntent == null) cancelIntent = action.actionIntent
        }
      }
    }

    val isStopwatch = channelId.contains("stopwatch") ||
      combined.contains("stopwatch") ||
      combined.contains("ساعة إيقاف") ||
      combined.contains("ساعة الإيقاف")

    val hasTimerKeywords = channelId.contains("timer") ||
      combined.contains("timer") ||
      combined.contains("countdown") ||
      combined.contains("مؤقت") ||
      combined.contains("المؤقت") ||
      combined.contains("عد تنازلي") ||
      combined.contains("متبقي") ||
      combined.contains("remaining") ||
      combined.contains("time's up") ||
      combined.contains("انتهى الوقت")

    val parsedSeconds = parseDurationSeconds(title, allowWordUnits = hasTimerKeywords)
      ?: parseDurationSeconds(text, allowWordUnits = hasTimerKeywords)
      ?: parseDurationSeconds(subText, allowWordUnits = hasTimerKeywords)
      ?: parseDurationSeconds(bigText, allowWordUnits = hasTimerKeywords)
      ?: parseDurationSeconds(notif.tickerText?.toString() ?: "", allowWordUnits = hasTimerKeywords)

    val now = System.currentTimeMillis()
    val notifWhen = notif.`when`
    val whenIsFuture = notifWhen > now + 500L

    val looksLikeTimerOrStopwatch = isCountDownExtra ||
      isStopwatch ||
      hasTimerKeywords ||
      whenIsFuture ||
      (showChronometer && (hasPauseAction || hasResumeAction || cancelIntent != null)) ||
      ((hasPauseAction || hasResumeAction) && parsedSeconds != null)

    if (!looksLikeTimerOrStopwatch) return false

    val isPausedText = combined.contains("paused") || combined.contains("متوقف مؤقت") || combined.contains("موقوف")
    val isRunning = when {
      hasResumeAction -> false
      isPausedText -> false
      hasPauseAction -> true
      showChronometer -> true
      else -> true
    }

    if (isStopwatch) {
      val elapsed = if (isRunning && notifWhen in 1L..now) {
        ((now - notifWhen) / 1000L).toInt().coerceAtLeast(0)
      } else {
        parsedSeconds ?: 0
      }
      IslandStateManager.updateExternalTimer(
        key = sbn.key,
        pkg = pkg,
        title = title.ifBlank { "ساعة الإيقاف" },
        remainingSeconds = 0,
        targetEndTimeMs = 0L,
        isRunning = isRunning,
        isStopwatch = true,
        elapsedSeconds = elapsed,
        pauseResumeIntent = pauseResumeIntent,
        cancelIntent = cancelIntent
      )
      return true
    }

    // Countdown Timer
    val targetEndMs: Long
    val remainingSec: Int
    if (isRunning && (isCountDownExtra || whenIsFuture) && notifWhen > now) {
      targetEndMs = notifWhen
      remainingSec = ((notifWhen - now + 500L) / 1000L).toInt().coerceAtLeast(0)
    } else if (parsedSeconds != null) {
      remainingSec = parsedSeconds
      targetEndMs = if (isRunning) now + parsedSeconds * 1000L else 0L
    } else {
      return false
    }

    val displayTitle = when {
      title.isNotBlank() && parseDurationSeconds(title, allowWordUnits = false) == null -> title
      text.isNotBlank() && parseDurationSeconds(text, allowWordUnits = false) == null -> text
      else -> "مؤقت الساعة"
    }

    IslandStateManager.updateExternalTimer(
      key = sbn.key,
      pkg = pkg,
      title = displayTitle,
      remainingSeconds = remainingSec,
      targetEndTimeMs = targetEndMs,
      isRunning = isRunning,
      isStopwatch = false,
      elapsedSeconds = 0,
      pauseResumeIntent = pauseResumeIntent,
      cancelIntent = cancelIntent
    )
    return true
  }

  private fun parseDurationSeconds(raw: String, allowWordUnits: Boolean = false): Int? {
    if (raw.isBlank()) return null
    val normalized = normalizeDigits(raw)
      .replace(Regex("[\\u200E\\u200F\\u202A-\\u202E\\u2066-\\u2069]"), "")
    // Match H:MM:SS or MM:SS safely even next to Arabic text
    val colonRegex = Regex("""(?<!\d)(\d{1,2}):(\d{2})(?::(\d{2}))?(?!\d)""")
    colonRegex.find(normalized)?.let { match ->
      val p1 = match.groupValues[1].toIntOrNull() ?: return@let
      val p2 = match.groupValues[2].toIntOrNull() ?: return@let
      val p3 = match.groupValues.getOrNull(3)?.takeIf { it.isNotEmpty() }?.toIntOrNull()
      return if (p3 != null) {
        p1 * 3600 + p2 * 60 + p3
      } else {
        p1 * 60 + p2
      }
    }
    if (allowWordUnits) {
      var total = 0
      var found = false
      val hourMatch = Regex("""(\d+)\s*(?:h|hr|hrs|hour|hours|ساعة|ساعات|س)\b""", RegexOption.IGNORE_CASE).find(normalized)
      val minMatch = Regex("""(\d+)\s*(?:m|min|mins|minute|minutes|دقيقة|دقائق|د)\b""", RegexOption.IGNORE_CASE).find(normalized)
      val secMatch = Regex("""(\d+)\s*(?:s|sec|secs|second|seconds|ثانية|ثوان|ثواني|ث)\b""", RegexOption.IGNORE_CASE).find(normalized)
      hourMatch?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { total += it * 3600; found = true }
      minMatch?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { total += it * 60; found = true }
      secMatch?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { total += it; found = true }
      if (found && total > 0) return total
    }
    return null
  }

  private fun normalizeDigits(input: String): String {
    val sb = StringBuilder(input.length)
    for (ch in input) {
      when (ch) {
        in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
        in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
        else -> sb.append(ch)
      }
    }
    return sb.toString()
  }

  private fun handleDownloadProgressNotification(
    sbn: StatusBarNotification,
    notif: Notification,
    extras: android.os.Bundle,
    pkg: String,
    title: String,
    text: String
  ): Boolean {
    if (notif.category == Notification.CATEGORY_CALL || notif.category == Notification.CATEGORY_TRANSPORT) {
      return false
    }
    val max = extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0)
    val progress = extras.getInt(Notification.EXTRA_PROGRESS, -1)
    val indeterminate = extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false)

    if (max <= 0 || progress < 0) return false

    if (progress >= max && !indeterminate) {
      IslandStateManager.clearDownloadProgress(sbn.key)
      return true
    }

    val appName = try {
      val appInfo = packageManager.getApplicationInfo(pkg, 0)
      packageManager.getApplicationLabel(appInfo).toString()
    } catch (e: Exception) {
      pkg
    }

    IslandStateManager.updateDownloadProgress(
      key = sbn.key,
      appName = appName,
      title = title.ifBlank { text.ifBlank { "جارٍ التنزيل..." } },
      progress = progress,
      max = max,
      indeterminate = indeterminate,
      pkg = pkg,
      contentIntent = notif.contentIntent
    )
    return true
  }

  private fun handleNavigationNotification(
    sbn: StatusBarNotification,
    notif: Notification,
    pkg: String,
    title: String,
    text: String,
    subText: String
  ): Boolean {
    val isNavPkg = pkg == "com.google.android.apps.maps" || pkg == "com.waze"
    val isNavCategory = notif.category == Notification.CATEGORY_NAVIGATION
    if (!isNavPkg && !isNavCategory) return false

    val isOngoing = (notif.flags and Notification.FLAG_ONGOING_EVENT) != 0
    var stopIntent: PendingIntent? = null
    val actions = notif.actions ?: emptyArray()
    for (action in actions) {
      val t = action.title?.toString()?.lowercase() ?: ""
      if (t.contains("exit") || t.contains("stop") || t.contains("إنهاء") || t.contains("خروج") || t.contains("إيقاف")) {
        stopIntent = action.actionIntent
        break
      }
    }

    if (!isNavCategory && !isOngoing && stopIntent == null) return false
    if (title.isBlank() && text.isBlank()) return false

    val directionBitmap = extractNotificationLargeBitmap(notif)
    val appName = try {
      val appInfo = packageManager.getApplicationInfo(pkg, 0)
      packageManager.getApplicationLabel(appInfo).toString()
    } catch (e: Exception) {
      "Maps"
    }

    IslandStateManager.updateNavigation(
      key = sbn.key,
      pkg = pkg,
      appName = appName,
      instruction = title,
      distanceOrStreet = text,
      etaText = subText,
      directionIcon = directionBitmap,
      contentIntent = notif.contentIntent,
      stopIntent = stopIntent
    )
    return true
  }

  private fun handleDeliveryNotification(
    sbn: StatusBarNotification,
    notif: Notification,
    extras: android.os.Bundle,
    pkg: String,
    title: String,
    text: String,
    subText: String,
    bigText: String
  ): Boolean {
    if (notif.category == Notification.CATEGORY_CALL || notif.category == Notification.CATEGORY_TRANSPORT) {
      return false
    }
    val lowerPkg = pkg.lowercase()
    val deliveryPackages = listOf(
      "talabat", "hungerstation", "jahez", "toyou", "mrsool", "marsool",
      "careem", "ubereats", "deliveroo", "glovo", "doordash", "grubhub",
      "noon", "amazon", "aramex", "dhl", "fedex", "smsa", "naqel",
      "toters", "elmenus", "otlob", "thechefz", "shgardi", "indrive"
    )
    val isKnownDeliveryPkg = deliveryPackages.any { lowerPkg.contains(it) }

    val combined = "$title $text $subText $bigText".lowercase()
    val deliveryKeywords = listOf(
      "في الطريق", "جاري التوصيل", "توصيل طلب", "تحضير طلبك", "تم استلام طلب",
      "وصل المندوب", "مندوب التوصيل", "يقترب المندوب", "شحنتك", "خارج للتوصيل",
      "طلبك جاهز", "سيصل خلال", "الكابتن في الطريق",
      "out for delivery", "on the way", "preparing your order", "order is being prepared",
      "driver is heading", "courier", "order arrived", "arriving in", "picked up your order",
      "heading to you", "tracking order"
    )
    val hasDeliveryKeywords = deliveryKeywords.any { combined.contains(it) }
    val isOngoing = (notif.flags and Notification.FLAG_ONGOING_EVENT) != 0

    if (!isKnownDeliveryPkg && !(hasDeliveryKeywords && (isOngoing || combined.contains("دقيق") || combined.contains("min")))) {
      return false
    }
    if (isKnownDeliveryPkg && !hasDeliveryKeywords && !isOngoing) {
      // Ignore promotional ads from delivery apps
      return false
    }
    if (title.isBlank() && text.isBlank()) return false

    val normalized = normalizeDigits("$title $text $subText")
    val etaMatch = Regex("""(\d{1,3})\s*(?:min|mins|minute|minutes|دقيقة|دقائق|د)""", RegexOption.IGNORE_CASE).find(normalized)
    val etaText = if (etaMatch != null) {
      "خلال ${etaMatch.groupValues[1]} د"
    } else if (subText.isNotBlank() && subText.length <= 22) {
      subText
    } else {
      ""
    }

    val max = extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0)
    val progress = extras.getInt(Notification.EXTRA_PROGRESS, -1)
    val progressPct = if (max > 0 && progress >= 0) ((progress * 100f) / max).toInt().coerceIn(0, 100) else -1

    val appName = try {
      val appInfo = packageManager.getApplicationInfo(pkg, 0)
      packageManager.getApplicationLabel(appInfo).toString()
    } catch (_: Exception) {
      "توصيل الطلب"
    }

    IslandStateManager.updateDeliveryOrder(
      key = sbn.key,
      pkg = pkg,
      appName = appName,
      statusTitle = title.ifBlank { "تتبع الطلب" },
      detailText = bigText.ifBlank { text }.ifBlank { "طلبك قيد المتابعة الآن" },
      etaText = etaText,
      progressPct = progressPct,
      contentIntent = notif.contentIntent
    )
    return true
  }

  private fun handleVoiceRecorderNotification(
    sbn: StatusBarNotification,
    notif: Notification,
    extras: android.os.Bundle,
    pkg: String,
    title: String,
    text: String
  ): Boolean {
    val lowerPkg = pkg.lowercase()
    val isAudioRecorderPkg = lowerPkg.contains("soundrecorder") ||
      lowerPkg.contains("voicerecorder") ||
      lowerPkg.contains("audiorecorder") ||
      lowerPkg == "com.google.android.apps.recorder" ||
      (lowerPkg.contains("recorder") && !lowerPkg.contains("screen"))
    if (!isAudioRecorderPkg) return false

    val isOngoing = (notif.flags and Notification.FLAG_ONGOING_EVENT) != 0
    val showChronometer = extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER, false)
    if (!isOngoing && !showChronometer) return false

    var pauseIntent: PendingIntent? = null
    var stopIntent: PendingIntent? = null
    var hasResume = false
    val actions = notif.actions ?: emptyArray()
    for (action in actions) {
      val t = action.title?.toString()?.lowercase() ?: ""
      when {
        t.contains("pause") || t.contains("إيقاف مؤقت") -> pauseIntent = action.actionIntent
        t.contains("resume") || t.contains("استئناف") -> {
          hasResume = true
          pauseIntent = action.actionIntent
        }
        t.contains("stop") || t.contains("save") || t.contains("done") ||
          t.contains("إيقاف") || t.contains("حفظ") || t.contains("إنهاء") -> {
          if (stopIntent == null) stopIntent = action.actionIntent
        }
      }
    }

    val combined = "$title $text".lowercase()
    val isRunning = !hasResume && !combined.contains("paused") && !combined.contains("متوقف")
    val now = System.currentTimeMillis()
    val elapsed = if (isRunning && notif.`when` in 1L..now) {
      ((now - notif.`when`) / 1000L).toInt().coerceAtLeast(0)
    } else {
      parseDurationSeconds(text) ?: parseDurationSeconds(title) ?: 0
    }

    val appName = try {
      val appInfo = packageManager.getApplicationInfo(pkg, 0)
      packageManager.getApplicationLabel(appInfo).toString()
    } catch (e: Exception) {
      "مسجل الصوت"
    }

    IslandStateManager.updateVoiceRecorder(
      key = sbn.key,
      pkg = pkg,
      appName = appName,
      title = title.ifBlank { "تسجيل صوتي جارٍ" },
      elapsedSeconds = elapsed,
      isRunning = isRunning,
      pauseIntent = pauseIntent,
      stopIntent = stopIntent
    )
    return true
  }

  private fun extractNotificationLargeBitmap(notif: Notification): Bitmap? {
    return try {
      val drawable: Drawable? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        notif.getLargeIcon()?.loadDrawable(this)
      } else null

      val rawBitmap: Bitmap? = when {
        drawable is BitmapDrawable -> drawable.bitmap
        drawable != null -> {
          val w = drawable.intrinsicWidth.coerceIn(24, 96)
          val h = drawable.intrinsicHeight.coerceIn(24, 96)
          val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
          val canvas = Canvas(bmp)
          drawable.setBounds(0, 0, w, h)
          drawable.draw(canvas)
          bmp
        }
        else -> {
          @Suppress("DEPRECATION")
          notif.extras?.getParcelable(Notification.EXTRA_LARGE_ICON)
        }
      }
      rawBitmap?.let {
        if (it.width > 96 || it.height > 96) {
          Bitmap.createScaledBitmap(it, 72, 72, true)
        } else it
      }
    } catch (e: Exception) {
      null
    }
  }

  override fun onNotificationRemoved(sbn: StatusBarNotification?) {
    super.onNotificationRemoved(sbn)
    if (sbn != null) {
      val notif = sbn.notification
      val pkg = sbn.packageName ?: ""
      val activeCall = IslandStateManager.callState.value
      val matchesTrackedCallKey = activeCall.isActive &&
        activeCall.notificationKey.isNotBlank() &&
        activeCall.notificationKey == sbn.key
      val isDialerPkg = pkg.contains("dialer") ||
        pkg.contains("telecom") ||
        pkg.contains("incall") ||
        pkg.contains("phone")
      val isCallCategory = notif?.category == Notification.CATEGORY_CALL || isDialerPkg
      if (matchesTrackedCallKey || isCallCategory) {
        val isActiveCallCellular = isDialerPkg || activeCall.packageName.let {
          it.contains("dialer") || it.contains("telecom") || it.contains("incall") || it.contains("phone")
        }
        // End VoIP call immediately when its tracked notification is removed; for GSM keep if OFFHOOK.
        if ((matchesTrackedCallKey && !isActiveCallCellular) || !IslandStateManager.isTelephonyActive()) {
          IslandStateManager.endCall()
        }
      }

      // Clear real Clock Timer, Navigation, Delivery, Voice Recorder, or Download progress if removed
      IslandStateManager.cancelExternalTimer(sbn.key)
      IslandStateManager.clearDownloadProgress(sbn.key)
      IslandStateManager.clearNavigation(sbn.key)
      IslandStateManager.clearDeliveryOrder(sbn.key)
      IslandStateManager.clearVoiceRecorder(sbn.key)

      val nExtras = notif?.extras
      val removedTitle = nExtras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.lowercase() ?: ""
      val removedText = nExtras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.lowercase() ?: ""
      if ((pkg == "com.android.systemui" || pkg == "android" || pkg.contains("tether")) &&
        (removedTitle.contains("hotspot") || removedText.contains("hotspot") ||
          removedTitle.contains("نقطة الاتصال") || removedText.contains("نقطة الاتصال"))
      ) {
        val settings = CapsuleSettingsManager.getInstance(this).settings.value
        if (settings.enableNetworkAlerts) {
          IslandStateManager.notifyHotspotFromSystemNotification(false)
        }
      }
      val notifPkg = sbn.packageName ?: ""
      if (isNotificationMediaRelated(notifPkg, notif, notif?.extras)) {
        refreshActiveSessions()
      }
    } else {
      refreshActiveSessions()
    }
  }

  private fun refreshActiveSessions() {
    try {
      sessionComponent?.let { comp ->
        val controllers = mediaSessionManager?.getActiveSessions(comp)
        updateActiveControllerFromList(controllers)
      }
    } catch (e: SecurityException) {
      Log.e(TAG, "Permission denied fetching active sessions", e)
    } catch (e: Exception) {
      Log.e(TAG, "Error fetching active sessions", e)
    }
  }

  private fun updateActiveControllerFromList(controllers: List<MediaController>?) {
    activeMediaPackages = controllers.orEmpty().mapNotNull { it.packageName?.takeIf { p -> p.isNotBlank() } }.toSet()
    val selectedController = selectPreferredController(
      controllers = controllers,
      currentController = currentController,
      lastActiveMediaPackage = MediaSessionHolder.lastActiveMediaPackage,
      cachedTrack = MediaSessionHolder.currentTrack.value
    )

    if (selectedController != null) {
      if (!isSameController(selectedController, currentController)) {
        cleanupController()
        currentController = selectedController
        metadataDirtyForArt = true
        try {
          currentController?.registerCallback(sessionCallback)
        } catch (e: Exception) {
          Log.e(TAG, "Error registering callback", e)
        }
        MediaSessionHolder.updateActiveController(selectedController)
      }
      syncCurrentSession()
    } else {
      val curCtrl = currentController
      val curStateObj = runCatching { curCtrl?.playbackState }.getOrNull()
      val curState = curStateObj?.state
      if (isLivePlaybackState(curState) || isRetainablePausedState(curState)) {
        syncCurrentSession()
      } else if (MediaSessionHolder.tryRepeatBeforeSessionStop(curCtrl, curStateObj, runCatching { curCtrl?.metadata }.getOrNull())) {
        return
      } else {
        cleanupController()
        MediaSessionHolder.updateActiveController(null)
        MediaSessionHolder.updateTrackInfo(null)
      }
    }
  }

  private fun syncCurrentSession() {
    val controller = currentController ?: return
    val state = try {
      controller.playbackState
    } catch (e: Exception) {
      Log.w(TAG, "Dead or inaccessible MediaController playbackState", e)
      cleanupController()
      MediaSessionHolder.updateActiveController(null)
      refreshActiveSessions()
      return
    }
    val metadata = runCatching { controller.metadata }.getOrNull()
    val stateCode = state?.state

    val isPlaying = stateCode == PlaybackState.STATE_PLAYING
    val retainSession = isLivePlaybackState(stateCode) || isRetainablePausedState(stateCode)
    if (!retainSession) {
      if (MediaSessionHolder.tryRepeatBeforeSessionStop(controller, state, metadata)) {
        return
      }
      cleanupController()
      MediaSessionHolder.updateActiveController(null)
      MediaSessionHolder.updateTrackInfo(null)
      return
    }
    if (!isPlaying && stateCode != PlaybackState.STATE_BUFFERING && MediaSessionHolder.tryRepeatBeforeSessionStop(controller, state, metadata)) {
      return
    }

    val pkg = runCatching { controller.packageName }.getOrNull() ?: ""
    val cachedSamePkg = MediaSessionHolder.currentTrack.value?.takeIf { it.packageName == pkg }

    val title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
      ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
      ?: cachedSamePkg?.title?.takeIf { it.isNotBlank() }
      ?: "Unknown Track"

    val artist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
      ?: metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
      ?: metadata?.getString(MediaMetadata.METADATA_KEY_AUTHOR)
      ?: cachedSamePkg?.artist?.takeIf { it.isNotBlank() }
      ?: "Unknown Artist"

    val album = metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM)
      ?: cachedSamePkg?.album
      ?: ""
    val durationMs = (metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L)
      .takeIf { it > 0L }
      ?: cachedSamePkg?.durationMs
      ?: 0L

    val sameTrackIdentity = cachedSamePkg != null &&
      cachedSamePkg.title == title &&
      cachedSamePkg.artist == artist &&
      cachedSamePkg.album == album
    val albumArt = if (!metadataDirtyForArt && sameTrackIdentity && cachedSamePkg?.albumArt != null) {
      cachedSamePkg.albumArt
    } else {
      metadataDirtyForArt = false
      runCatching {
        metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
          ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_ART)
          ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
      }.getOrNull() ?: cachedSamePkg?.albumArt
    }

    val currentPosition = state?.position ?: cachedSamePkg?.currentPositionMs ?: 0L
    val speed = if (state != null && state.playbackSpeed > 0f) state.playbackSpeed else 1.0f

    val actions = state?.actions ?: 0L
    val canSeek = (actions and PlaybackState.ACTION_SEEK_TO) != 0L
    val canSkipNext = (actions and PlaybackState.ACTION_SKIP_TO_NEXT) != 0L
    val canSkipPrev = (actions and PlaybackState.ACTION_SKIP_TO_PREVIOUS) != 0L

    val appName = resolveCachedAppName(pkg, cachedSamePkg?.appName?.takeIf { it.isNotBlank() } ?: pkg)

    val now = SystemClock.elapsedRealtime()
    val rawUpdateTime = state?.lastPositionUpdateTime ?: 0L
    val validUpdateTime = if (rawUpdateTime in (now - 60_000L)..now) {
      rawUpdateTime
    } else {
      now
    }

    val favoriteStatus = MediaSessionHolder.resolveFavoriteStatus(controller)

    val mediaId = metadata?.getString(MediaMetadata.METADATA_KEY_MEDIA_ID)?.trim().orEmpty()
    val trackInfo = MediaTrackInfo(
      title = title,
      artist = artist,
      album = album,
      durationMs = durationMs,
      currentPositionMs = currentPosition,
      isPlaying = isPlaying,
      albumArt = albumArt,
      packageName = pkg,
      appName = appName,
      playbackSpeed = speed,
      lastUpdateTime = validUpdateTime,
      canSeek = canSeek,
      canSkipNext = canSkipNext,
      canSkipPrevious = canSkipPrev,
      isFavoriteSupported = favoriteStatus.isSupported,
      isFavorite = favoriteStatus.isLiked,
      mediaId = mediaId
    )

    MediaSessionHolder.updateTrackInfo(trackInfo)
  }

  private fun cleanupController() {
    runCatching { currentController?.unregisterCallback(sessionCallback) }
    currentController = null
    metadataDirtyForArt = true
  }

  override fun onDestroy() {
    super.onDestroy()
    cleanupController()
  }

  companion object {
    private const val TAG = "MusicNotifListener"
    private const val MEDIA_NOTIF_SUPPRESS_WINDOW_MS = 5_000L

    internal fun isLivePlaybackState(state: Int?): Boolean {
      return state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING
    }

    internal fun isRetainablePausedState(state: Int?): Boolean {
      return state == PlaybackState.STATE_PAUSED ||
        state == PlaybackState.STATE_CONNECTING ||
        state == PlaybackState.STATE_FAST_FORWARDING ||
        state == PlaybackState.STATE_REWINDING ||
        state == PlaybackState.STATE_SKIPPING_TO_PREVIOUS ||
        state == PlaybackState.STATE_SKIPPING_TO_NEXT ||
        state == PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM
    }

    internal fun isSameController(a: MediaController?, b: MediaController?): Boolean {
      if (a === b) return true
      if (a == null || b == null) return false
      return runCatching { a.sessionToken == b.sessionToken }.getOrDefault(false)
    }

    internal fun hasResumableTrackInfo(
      controller: MediaController,
      cachedTrack: MediaTrackInfo?
    ): Boolean {
      val metadata = controller.metadata
      val metaTitle = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
        ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
      val pkg = controller.packageName.orEmpty()
      val hasTitle = !metaTitle.isNullOrBlank() ||
        (pkg.isNotBlank() && cachedTrack?.packageName == pkg && cachedTrack.title.isNotBlank())
      if (!hasTitle) return false
      val actions = controller.playbackState?.actions ?: 0L
      val canResume = actions == 0L ||
        (actions and (PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PLAY_PAUSE)) != 0L
      return canResume
    }

    internal fun selectPreferredController(
      controllers: List<MediaController>?,
      currentController: MediaController?,
      lastActiveMediaPackage: String,
      cachedTrack: MediaTrackInfo?
    ): MediaController? {
      if (controllers.isNullOrEmpty()) return null

      // 1. Always prefer a currently playing or buffering session
      controllers.firstOrNull { isLivePlaybackState(it.playbackState?.state) }?.let { return it }

      // 2. Retain the existing active controller when paused/reconnecting/seeking so user can resume from capsule
      if (currentController != null) {
        val retainedExisting = controllers.firstOrNull { ctrl ->
          isSameController(ctrl, currentController) &&
            isRetainablePausedState(ctrl.playbackState?.state)
        }
        if (retainedExisting != null) return retainedExisting
      }

      // 3. Otherwise pick a controllable paused media session (preferring last active or dedicated music app)
      val pausedCandidates = controllers.filter { ctrl ->
        isRetainablePausedState(ctrl.playbackState?.state) && hasResumableTrackInfo(ctrl, cachedTrack)
      }
      if (pausedCandidates.isEmpty()) return null

      if (lastActiveMediaPackage.isNotBlank()) {
        pausedCandidates.firstOrNull { it.packageName == lastActiveMediaPackage }?.let { return it }
      }
      pausedCandidates.firstOrNull {
        val lower = it.packageName.orEmpty().lowercase()
        isDedicatedMediaPackage(lower)
      }?.let { return it }
      return pausedCandidates.firstOrNull()
    }

    private fun isDedicatedMediaPackage(lowerPkg: String): Boolean {
      return lowerPkg.contains("spotify") ||
        lowerPkg.contains("music") ||
        lowerPkg.contains("youtube") ||
        lowerPkg.contains("soundcloud") ||
        lowerPkg.contains("anghami") ||
        lowerPkg.contains("deezer") ||
        lowerPkg.contains("tidal") ||
        lowerPkg.contains("musicolet") ||
        lowerPkg.contains("poweramp") ||
        lowerPkg.contains("vlc") ||
        lowerPkg.contains("aimp") ||
        lowerPkg.contains("audiomack") ||
        lowerPkg.contains("audible") ||
        lowerPkg.contains("podcast") ||
        lowerPkg.contains("shazam") ||
        lowerPkg.contains("foobar") ||
        lowerPkg.contains("jetaudio") ||
        lowerPkg.contains("blackplayer") ||
        lowerPkg.contains("phonograph") ||
        lowerPkg.contains("symfonium") ||
        lowerPkg.contains("plexamp") ||
        lowerPkg.contains("retro") ||
        lowerPkg.contains("square") ||
        lowerPkg.contains("player")
    }

    internal fun extractNotificationTitleAndText(
      notif: Notification,
      extras: android.os.Bundle,
      fallbackAppName: String = ""
    ): Pair<String, String> {
      var latestMessageText = ""
      var latestMessageSender = ""
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        @Suppress("DEPRECATION")
        val rawMessages = extras.getParcelableArray(Notification.EXTRA_MESSAGES)
        if (!rawMessages.isNullOrEmpty()) {
          for (idx in rawMessages.lastIndex downTo 0) {
            val msgBundle = rawMessages[idx] as? android.os.Bundle ?: continue
            val msgText = msgBundle.getCharSequence("text")?.toString()?.trim().orEmpty()
            val msgSender = msgBundle.getCharSequence("sender")?.toString()?.trim().orEmpty()
            if (msgText.isNotBlank() || msgSender.isNotBlank()) {
              latestMessageText = msgText
              latestMessageSender = msgSender
              break
            }
          }
        }
      }

      val title = sequenceOf(
        extras.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
        extras.getCharSequence(Notification.EXTRA_TITLE_BIG)?.toString(),
        extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString(),
        latestMessageSender,
        fallbackAppName
      ).firstOrNull { !it.isNullOrBlank() }?.trim().orEmpty()

      val inboxSummary = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
        ?.mapNotNull { it?.toString()?.trim()?.takeIf { line -> line.isNotBlank() } }
        ?.take(2)
        ?.joinToString(" • ")
        .orEmpty()

      val text = sequenceOf(
        extras.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
        extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString(),
        latestMessageText,
        inboxSummary,
        extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString(),
        extras.getCharSequence(Notification.EXTRA_SUMMARY_TEXT)?.toString(),
        notif.tickerText?.toString()
      ).firstOrNull { !it.isNullOrBlank() }?.trim().orEmpty()

      return title to text
    }

    internal fun shouldSuppressMediaAppNotification(
      pkg: String,
      category: String?,
      templateExtra: String?,
      hasMediaSessionExtra: Boolean,
      hasMessagingExtras: Boolean,
      title: String,
      text: String,
      actionTitles: List<String> = emptyList(),
      activeTrack: MediaTrackInfo? = null,
      activeMediaPackages: Set<String> = emptySet(),
      elapsedSinceMediaInteractionMs: Long = Long.MAX_VALUE,
      lastMediaInteractionPackage: String = ""
    ): Boolean {
      if (category == Notification.CATEGORY_TRANSPORT || category == "transport") {
        return true
      }
      if (hasMediaSessionExtra || templateExtra?.contains("MediaStyle", ignoreCase = true) == true) {
        return true
      }

      if (pkg.isBlank()) return false
      val isNonPlaybackCategory = category == Notification.CATEGORY_MESSAGE ||
        category == Notification.CATEGORY_EMAIL ||
        category == Notification.CATEGORY_SOCIAL ||
        category == Notification.CATEGORY_CALL ||
        category == Notification.CATEGORY_ALARM ||
        category == Notification.CATEGORY_REMINDER ||
        category == Notification.CATEGORY_EVENT ||
        category == Notification.CATEGORY_PROMO ||
        category == Notification.CATEGORY_RECOMMENDATION ||
        category == Notification.CATEGORY_ERROR ||
        hasMessagingExtras
      if (isNonPlaybackCategory) return false

      val matchesCurrentTrackPkg = activeTrack != null && activeTrack.packageName == pkg
      val isDedicatedActiveMediaPkg = pkg in activeMediaPackages && isDedicatedMediaPackage(pkg.lowercase())
      if (!matchesCurrentTrackPkg && !isDedicatedActiveMediaPkg) {
        return false
      }

      val combinedLower = "$title $text".lowercase()
      val trackTitle = activeTrack?.title?.trim().orEmpty()
      val trackArtist = activeTrack?.artist?.trim().orEmpty()
      val matchesCurrentTrack = (trackTitle.length >= 2 && combinedLower.contains(trackTitle.lowercase())) ||
        (trackArtist.length >= 2 && combinedLower.contains(trackArtist.lowercase()))
      if (matchesCurrentTrack) return true

      val hasTransportAction = actionTitles.any { raw ->
        val t = raw.lowercase().trim()
        t == "play" || t == "pause" || t == "next" || t == "previous" || t == "prev" ||
          t.contains("skip") || t == "تشغيل" || t == "إيقاف" || t == "التالي" || t == "السابق"
      }
      if (hasTransportAction) return true

      val interactionMatchesPkg = lastMediaInteractionPackage.isBlank() ||
        lastMediaInteractionPackage == pkg ||
        matchesCurrentTrackPkg
      if (interactionMatchesPkg && elapsedSinceMediaInteractionMs in 0L..MEDIA_NOTIF_SUPPRESS_WINDOW_MS) {
        return true
      }

      return false
    }

    private fun isCommOrVoipPackage(lowerPkg: String): Boolean {
      return lowerPkg.contains("whatsapp") ||
        lowerPkg.contains("telegram") ||
        lowerPkg.contains("challegram") ||
        lowerPkg.contains("orca") ||
        lowerPkg.contains("messenger") ||
        lowerPkg.contains("mlite") ||
        lowerPkg.contains("instagram") ||
        lowerPkg.contains("snapchat") ||
        lowerPkg.contains("viber") ||
        lowerPkg.contains("skype") ||
        lowerPkg.contains("discord") ||
        lowerPkg.contains("signal") ||
        lowerPkg.contains("imo") ||
        lowerPkg.contains("botim") ||
        lowerPkg.contains("zoom") ||
        lowerPkg.contains("teams") ||
        lowerPkg.contains("meet") ||
        lowerPkg.contains("tachyon")
    }

    private val arabicDiacriticsRegex = Regex("[\u064B-\u065F\u0670]")

    private fun normalizeCallText(raw: String): String {
      return arabicDiacriticsRegex.replace(raw.lowercase(), "")
        .replace('أ', 'ا')
        .replace('إ', 'ا')
        .replace('آ', 'ا')
    }

    internal fun classifyCallPhase(
      callTypeExtra: Int,
      hasAnswerIntent: Boolean,
      hasDeclineIntent: Boolean,
      isTelephonyRinging: Boolean,
      usesChronometer: Boolean,
      isOngoingEvent: Boolean,
      title: String,
      text: String,
      subText: String = "",
      bigText: String = "",
      previousPhase: CallPhase? = null
    ): CallPhase {
      val combined = normalizeCallText("$title $text $subText $bigText")

      // 1. Explicit INCOMING markers (cellular ring, CALL_TYPE_INCOMING, Answer button, or incoming phrasing)
      val textIndicatesIncoming =
        combined.contains("incoming call") ||
        combined.contains("incoming voice") ||
        combined.contains("incoming video") ||
        combined.contains("incoming audio") ||
        combined.contains("is calling you") ||
        combined.contains("wants to") ||
        combined.contains("مكالمة واردة") ||
        combined.contains("مكالمة صوتية واردة") ||
        combined.contains("مكالمة مرئية واردة") ||
        combined.contains("يتصل بك") ||
        combined.contains("تتصل بك")

      val callTypeIncoming = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        callTypeExtra == Notification.CallStyle.CALL_TYPE_INCOMING
      val callTypeOngoing = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        callTypeExtra == Notification.CallStyle.CALL_TYPE_ONGOING

      if (isTelephonyRinging || callTypeIncoming || hasAnswerIntent || textIndicatesIncoming) {
        return CallPhase.INCOMING_RINGING
      }

      // 2. Explicit OUTGOING / DIALING / RINGING recipient markers (must precede chronometer check
      // because some VoIP apps leave chronometer enabled or CALL_TYPE_ONGOING while dialing).
      val textIndicatesOutgoing =
        combined.contains("dialing") ||
        combined.contains("dialling") ||
        combined.contains("outgoing") ||
        combined.contains("calling") ||
        combined.contains("contacting") ||
        combined.contains("inviting") ||
        combined.contains("connecting") ||
        combined.contains("waiting for") ||
        combined.contains("ringing") ||
        combined.contains("requesting") ||
        combined.contains("جاري الاتصال") ||
        combined.contains("يجري الاتصال") ||
        combined.contains("يتم الاتصال") ||
        combined.contains("بدء الاتصال") ||
        combined.contains("مكالمة صادرة") ||
        combined.contains("اتصال صادر") ||
        combined.contains("جاري الرنين") ||
        combined.contains("رنين") ||
        combined.contains("ينتظر الرد") ||
        combined.contains("في انتظار الرد") ||
        combined.contains("جاري التوصيل") ||
        combined.contains("يرن")

      if (textIndicatesOutgoing) {
        return CallPhase.OUTGOING_RINGING
      }

      // 3. Explicit ONGOING / CONNECTED markers (chronometer active, ongoing phrasing, clock mm:ss, or answered transition)
      val sanitizedConn = combined
        .replace("not connected", " ")
        .replace("disconnected", " ")
        .replace("غير متصل", " ")
      val hasClockDuration = Regex("""\b\d{1,2}:\d{2}\b""").containsMatchIn(combined)
      val textIndicatesOngoing =
        combined.contains("ongoing") ||
        combined.contains("in call") ||
        combined.contains("active call") ||
        combined.contains("on call") ||
        sanitizedConn.contains("connected") ||
        combined.contains("مكالمة جارية") ||
        combined.contains("جارية") ||
        combined.contains("مكالمة نشطة") ||
        sanitizedConn.contains("متصل") ||
        hasClockDuration

      if (usesChronometer || textIndicatesOngoing) {
        return CallPhase.ONGOING
      }

      // If previous state was INCOMING_RINGING and Answer intent disappeared alongside CALL_TYPE_ONGOING, user answered
      if (previousPhase == CallPhase.INCOMING_RINGING && (callTypeOngoing || (hasDeclineIntent && isOngoingEvent))) {
        return CallPhase.ONGOING
      }

      // If previous state was already ONGOING and a silent refresh omits status text, stay ONGOING
      if (previousPhase == CallPhase.ONGOING) {
        return CallPhase.ONGOING
      }

      // Otherwise a new call without an Answer button and without chronometer/ongoing signal is outgoing dialing
      return CallPhase.OUTGOING_RINGING
    }

    internal fun isCallTerminationNotification(
      pkg: String,
      category: String?,
      title: String,
      text: String,
      hasActiveCall: Boolean,
      subText: String = ""
    ): Boolean {
      if (category == Notification.CATEGORY_MISSED_CALL || category == "missed_call") {
        return true
      }
      if (category == Notification.CATEGORY_MESSAGE || category == Notification.CATEGORY_EMAIL) {
        return false
      }
      val lowerPkg = pkg.lowercase()
      val combined = normalizeCallText("$title $text $subText")

      val explicitCallPhrase =
        combined.contains("missed call") ||
        combined.contains("call ended") ||
        combined.contains("call cancelled") ||
        combined.contains("call canceled") ||
        combined.contains("call declined") ||
        combined.contains("no answer") ||
        combined.contains("unanswered") ||
        combined.contains("مكالمة لم يرد") ||
        combined.contains("لم يتم الرد") ||
        combined.contains("لم يرد عليها") ||
        combined.contains("مكالمة فائتة") ||
        combined.contains("مكالمة مفقودة") ||
        combined.contains("انتهت المكالمة") ||
        combined.contains("تم الغاء المكالمة") ||
        combined.contains("مكالمة ملغاة")

      if (explicitCallPhrase) return true

      val isDialerOrPhoneApp = lowerPkg.contains("dialer") ||
        lowerPkg.contains("telecom") ||
        lowerPkg.contains("incall") ||
        lowerPkg.contains("phone") ||
        lowerPkg.contains("contacts")

      val isCommOrVoipApp = isDialerOrPhoneApp || isCommOrVoipPackage(lowerPkg)

      val isCallCategory = category == Notification.CATEGORY_CALL

      val genericEndOrDecline =
        combined.contains("missed") ||
        combined.contains("ended") ||
        combined.contains("انتهت") ||
        combined.contains("declined") ||
        combined.contains("مرفوضة") ||
        combined.contains("busy") ||
        combined.contains("مشغول") ||
        combined.contains("cancelled") ||
        combined.contains("canceled") ||
        combined.contains("ملغاة") ||
        combined.contains("لم يرد")

      val allowVoipCategory = category == null || isCallCategory
      return genericEndOrDecline && (
        isCallCategory ||
          isDialerOrPhoneApp ||
          (hasActiveCall && isCommOrVoipApp && allowVoipCategory)
        )
    }
  }
}
