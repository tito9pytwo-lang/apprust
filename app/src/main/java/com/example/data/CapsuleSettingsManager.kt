package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.example.island.FootballRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray

class CapsuleSettingsManager private constructor(context: Context) {

  private val prefs: SharedPreferences =
    context.applicationContext.getSharedPreferences("dynamic_capsule_prefs", Context.MODE_PRIVATE)

  private val _settings: MutableStateFlow<CapsuleSettings>

  init {
    applyDefaultThemeMigrationIfNeeded()
    _settings = MutableStateFlow(loadSettings())
  }

  val settings: StateFlow<CapsuleSettings> = _settings.asStateFlow()

  private fun applyDefaultThemeMigrationIfNeeded() {
    if (prefs.getBoolean(KEY_USER_DEFAULT_THEME_MIGRATED, false)) return
    val editor = prefs.edit()
      .putBoolean(KEY_USER_DEFAULT_THEME_MIGRATED, true)
      .putInt(KEY_APP_THEME, 9)
      .putInt(KEY_ACCENT_COLOR, 7)
      .putBoolean(KEY_USE_CUSTOM_COLORS, false)
      .putInt(KEY_NOTCH_OFFSET_Y, 9)
      .putInt(KEY_CAPSULE_WIDTH, 240)
      .putInt(KEY_CAPSULE_HEIGHT, 46)
      .putInt(KEY_MORPH_STYLE, 3)
      .putBoolean(KEY_CAPSULE_TRANSPARENT, false)
      .putInt(KEY_CAPSULE_OPACITY, 100)
      .putInt(KEY_OPEN_ANIMATION, 1)
    CustomColorSlot.entries.forEach { editor.remove(it.key) }
    editor.apply()
  }

  private fun loadSettings(): CapsuleSettings {
    return CapsuleSettings(
      serviceEnabled = prefs.getBoolean(KEY_SERVICE_ENABLED, true),
      notchOffsetYDp = prefs.getInt(KEY_NOTCH_OFFSET_Y, 9),
      capsuleWidthDp = prefs.getInt(KEY_CAPSULE_WIDTH, 240),
      capsuleHeightDp = prefs.getInt(KEY_CAPSULE_HEIGHT, 46),
      accentColorIndex = prefs.getInt(KEY_ACCENT_COLOR, 7),
      autoCollapseSeconds = prefs.getInt(KEY_AUTO_COLLAPSE, 0),
      showWhenIdle = prefs.getBoolean(KEY_SHOW_WHEN_IDLE, false),
      hapticFeedback = prefs.getBoolean(KEY_HAPTIC, true),
      enableSwipeTabSwitch = prefs.getBoolean(KEY_SWIPE_TAB_SWITCH, true),
      enableBatteryAlerts = prefs.getBoolean(KEY_BATTERY_ALERTS, true),
      enableCallAlerts = prefs.getBoolean(KEY_CALL_ALERTS, true),
      enableTimer = prefs.getBoolean(KEY_TIMER, true),
      enableNotifications = prefs.getBoolean(KEY_NOTIFICATIONS, true),
      enableBluetoothAlerts = prefs.getBoolean(KEY_BLUETOOTH_ALERTS, true),
      enableFlashlightAlert = prefs.getBoolean(KEY_FLASHLIGHT_ALERT, true),
      enableRingerAlerts = prefs.getBoolean(KEY_RINGER_ALERTS, true),
      enableDownloadProgress = prefs.getBoolean(KEY_DOWNLOAD_PROGRESS, true),
      enableNavigationAlerts = prefs.getBoolean(KEY_NAVIGATION_ALERTS, true),
      enablePrivacyAlerts = prefs.getBoolean(KEY_PRIVACY_ALERTS, true),
      enableDualCapsule = prefs.getBoolean(KEY_DUAL_CAPSULE, true),
      enableDynamicAlbumColors = prefs.getBoolean(KEY_DYNAMIC_ALBUM_COLORS, true),
      enableSyncedLyrics = prefs.getBoolean(KEY_SYNCED_LYRICS, true),
      autoHideLyricsInGamesOrLock = prefs.getBoolean(KEY_AUTO_HIDE_LYRICS_GAMES_LOCK, true),
      lyricsOffsetMs = prefs.getInt(KEY_LYRICS_OFFSET_MS, 0).coerceIn(-500, 500),
      enableAppMorphAnimation = prefs.getBoolean(KEY_APP_MORPH_ANIMATION, true),
      morphStyleIndex = prefs.getInt(KEY_MORPH_STYLE, 3).coerceIn(0, 3),
      enableMultiAppMorph = prefs.getBoolean(KEY_MULTI_APP_MORPH, true),
      enableGoalCelebrationBurst = prefs.getBoolean(KEY_GOAL_CELEBRATION_BURST, true),
      enableDynamicEdgeGlow = prefs.getBoolean(KEY_DYNAMIC_EDGE_GLOW, true),
      enableMagneticDualPhysics = prefs.getBoolean(KEY_MAGNETIC_DUAL_PHYSICS, true),
      enableTiltGyroShimmer = prefs.getBoolean(KEY_TILT_GYRO_SHIMMER, true),
      enableTurboChargeSurge = prefs.getBoolean(KEY_TURBO_CHARGE_SURGE, true),
      enableVinylMusicSpin = prefs.getBoolean(KEY_VINYL_MUSIC_SPIN, true),
      enablePrayerRippleAura = prefs.getBoolean(KEY_PRAYER_RIPPLE_AURA, true),
      capsuleStyleIndex = prefs.getInt(KEY_CAPSULE_STYLE, 0).coerceIn(0, 10),
      capsuleTransparent = prefs.getBoolean(KEY_CAPSULE_TRANSPARENT, false),
      capsuleOpacityPercent = prefs.getInt(KEY_CAPSULE_OPACITY, 100).coerceIn(40, 100),
      openAnimationIndex = prefs.getInt(KEY_OPEN_ANIMATION, 1),
      auraAnimationIndex = prefs.getInt(KEY_AURA_ANIMATION, 0),
      visualizerStyleIndex = prefs.getInt(KEY_VISUALIZER_STYLE, 0),
      hideInLandscape = prefs.getBoolean(KEY_HIDE_IN_LANDSCAPE, true),
      enableNetworkAlerts = prefs.getBoolean(KEY_NETWORK_ALERTS, true),
      enableVolumeAlerts = prefs.getBoolean(KEY_VOLUME_ALERTS, true),
      enableAlarmSync = prefs.getBoolean(KEY_ALARM_SYNC, true),
      enableStepsCounter = prefs.getBoolean(KEY_STEPS_COUNTER, true),
      pinStepsInCapsule = prefs.getBoolean(KEY_PIN_STEPS, false),
      enableWeatherAlerts = prefs.getBoolean(KEY_WEATHER_ALERTS, true),
      pinWeatherInCapsule = prefs.getBoolean(KEY_PIN_WEATHER, false),
      weatherCityQuery = prefs.getString(KEY_WEATHER_CITY, "") ?: "",
      weatherCityDisplayAlias = prefs.getString(KEY_WEATHER_CITY_ALIAS, "") ?: "",
      weatherCityLat = readOptionalDouble(KEY_WEATHER_CITY_LAT),
      weatherCityLon = readOptionalDouble(KEY_WEATHER_CITY_LON),
      enableCompass = prefs.getBoolean(KEY_COMPASS, true),
      enableFocusTimer = prefs.getBoolean(KEY_FOCUS_TIMER, true),
      enableDeliveryAlerts = prefs.getBoolean(KEY_DELIVERY_ALERTS, true),
      enableFootballScores = prefs.getBoolean(KEY_FOOTBALL_SCORES, true),
      footballLeagueCode = prefs.getString(KEY_FOOTBALL_LEAGUE, "uefa.champions") ?: "uefa.champions",
      pinFootballInCapsule = prefs.getBoolean(KEY_PIN_FOOTBALL, false),
      enablePreMatchReminder = prefs.getBoolean(KEY_PRE_MATCH_REMINDER, true),
      footballReminderMinutes = prefs.getInt(KEY_FOOTBALL_REMINDER_MINUTES, 15).coerceIn(5, 60),
      favoriteFootballTeam = prefs.getString(KEY_FAVORITE_FOOTBALL_TEAM, "") ?: "",
      favoriteFootballTeams = loadFavoriteFootballTeams(
        legacySingle = prefs.getString(KEY_FAVORITE_FOOTBALL_TEAM, "") ?: ""
      ),
      focusFavoriteFootball = prefs.getBoolean(KEY_FOCUS_FAVORITE_FOOTBALL, true),
      enablePrayerAlerts = prefs.getBoolean(KEY_PRAYER_ALERTS, true),
      pinPrayerInCapsule = prefs.getBoolean(KEY_PIN_PRAYER, false),
      prayerReminderMinutes = prefs.getInt(KEY_PRAYER_REMINDER_MINUTES, 15).coerceIn(5, 45),
      prayerOffsetFajr = prefs.getInt(KEY_PRAYER_OFFSET_FAJR, 0).coerceIn(-60, 60),
      prayerOffsetSunrise = prefs.getInt(KEY_PRAYER_OFFSET_SUNRISE, 0).coerceIn(-60, 60),
      prayerOffsetDhuhr = prefs.getInt(KEY_PRAYER_OFFSET_DHUHR, 0).coerceIn(-60, 60),
      prayerOffsetAsr = prefs.getInt(KEY_PRAYER_OFFSET_ASR, 0).coerceIn(-60, 60),
      prayerOffsetMaghrib = prefs.getInt(KEY_PRAYER_OFFSET_MAGHRIB, 0).coerceIn(-60, 60),
      prayerOffsetIsha = prefs.getInt(KEY_PRAYER_OFFSET_ISHA, 0).coerceIn(-60, 60),
      appThemeIndex = prefs.getInt(KEY_APP_THEME, 9).coerceIn(0, 14),
      useCustomColors = prefs.getBoolean(KEY_USE_CUSTOM_COLORS, false),
      customBackgroundColor = readOptionalColor(CustomColorSlot.BACKGROUND),
      customSurfaceColor = readOptionalColor(CustomColorSlot.SURFACE),
      customElevatedColor = readOptionalColor(CustomColorSlot.ELEVATED),
      customPrimaryColor = readOptionalColor(CustomColorSlot.PRIMARY),
      customSecondaryColor = readOptionalColor(CustomColorSlot.SECONDARY),
      customTextPrimaryColor = readOptionalColor(CustomColorSlot.TEXT_PRIMARY),
      customTextSecondaryColor = readOptionalColor(CustomColorSlot.TEXT_SECONDARY),
      customCapsuleBgColor = readOptionalColor(CustomColorSlot.CAPSULE_BG),
      excludedPackages = prefs.getStringSet(KEY_EXCLUDED_PACKAGES, emptySet())?.toSet() ?: emptySet(),
      githubUpdateRepo = prefs.getString(KEY_GITHUB_UPDATE_REPO, "") ?: "",
      autoCheckUpdatesOnLaunch = prefs.getBoolean(KEY_AUTO_CHECK_UPDATES, true)
    )
  }

  private fun readOptionalColor(slot: CustomColorSlot): Int? {
    return if (prefs.contains(slot.key)) prefs.getInt(slot.key, 0) else null
  }

  private fun readOptionalDouble(key: String): Double? {
    return if (prefs.contains(key)) Double.fromBits(prefs.getLong(key, 0L)) else null
  }

  fun updateServiceEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_SERVICE_ENABLED, enabled).apply()
    _settings.value = _settings.value.copy(serviceEnabled = enabled)
  }

  fun updateNotchOffsetY(offset: Int) {
    prefs.edit().putInt(KEY_NOTCH_OFFSET_Y, offset).apply()
    _settings.value = _settings.value.copy(notchOffsetYDp = offset)
  }

  fun updateCapsuleWidth(width: Int) {
    prefs.edit().putInt(KEY_CAPSULE_WIDTH, width).apply()
    _settings.value = _settings.value.copy(capsuleWidthDp = width)
  }

  fun updateCapsuleHeight(height: Int) {
    prefs.edit().putInt(KEY_CAPSULE_HEIGHT, height).apply()
    _settings.value = _settings.value.copy(capsuleHeightDp = height)
  }

  fun updateAccentColorIndex(index: Int) {
    val safe = index.coerceIn(0, 12)
    prefs.edit().putInt(KEY_ACCENT_COLOR, safe).apply()
    _settings.value = _settings.value.copy(accentColorIndex = safe)
  }

  fun updateAutoCollapseSeconds(seconds: Int) {
    prefs.edit().putInt(KEY_AUTO_COLLAPSE, seconds).apply()
    _settings.value = _settings.value.copy(autoCollapseSeconds = seconds)
  }

  fun updateShowWhenIdle(show: Boolean) {
    prefs.edit().putBoolean(KEY_SHOW_WHEN_IDLE, show).apply()
    _settings.value = _settings.value.copy(showWhenIdle = show)
  }

  fun toggleFeature(featureKey: String, enabled: Boolean) {
    prefs.edit().putBoolean(featureKey, enabled).apply()
    _settings.value = when (featureKey) {
      KEY_BATTERY_ALERTS -> _settings.value.copy(enableBatteryAlerts = enabled)
      KEY_CALL_ALERTS -> _settings.value.copy(enableCallAlerts = enabled)
      KEY_TIMER -> _settings.value.copy(enableTimer = enabled)
      KEY_NOTIFICATIONS -> _settings.value.copy(enableNotifications = enabled)
      KEY_BLUETOOTH_ALERTS -> _settings.value.copy(enableBluetoothAlerts = enabled)
      KEY_FLASHLIGHT_ALERT -> _settings.value.copy(enableFlashlightAlert = enabled)
      KEY_RINGER_ALERTS -> _settings.value.copy(enableRingerAlerts = enabled)
      KEY_DOWNLOAD_PROGRESS -> _settings.value.copy(enableDownloadProgress = enabled)
      KEY_NAVIGATION_ALERTS -> _settings.value.copy(enableNavigationAlerts = enabled)
      KEY_PRIVACY_ALERTS -> _settings.value.copy(enablePrivacyAlerts = enabled)
      KEY_DUAL_CAPSULE -> _settings.value.copy(enableDualCapsule = enabled)
      KEY_DYNAMIC_ALBUM_COLORS -> _settings.value.copy(enableDynamicAlbumColors = enabled)
      KEY_SYNCED_LYRICS -> _settings.value.copy(enableSyncedLyrics = enabled)
      KEY_AUTO_HIDE_LYRICS_GAMES_LOCK -> _settings.value.copy(autoHideLyricsInGamesOrLock = enabled)
      KEY_APP_MORPH_ANIMATION -> _settings.value.copy(enableAppMorphAnimation = enabled)
      KEY_MULTI_APP_MORPH -> _settings.value.copy(enableMultiAppMorph = enabled)
      KEY_GOAL_CELEBRATION_BURST -> _settings.value.copy(enableGoalCelebrationBurst = enabled)
      KEY_DYNAMIC_EDGE_GLOW -> _settings.value.copy(enableDynamicEdgeGlow = enabled)
      KEY_MAGNETIC_DUAL_PHYSICS -> _settings.value.copy(enableMagneticDualPhysics = enabled)
      KEY_TILT_GYRO_SHIMMER -> _settings.value.copy(enableTiltGyroShimmer = enabled)
      KEY_TURBO_CHARGE_SURGE -> _settings.value.copy(enableTurboChargeSurge = enabled)
      KEY_VINYL_MUSIC_SPIN -> _settings.value.copy(enableVinylMusicSpin = enabled)
      KEY_PRAYER_RIPPLE_AURA -> _settings.value.copy(enablePrayerRippleAura = enabled)
      KEY_HIDE_IN_LANDSCAPE -> _settings.value.copy(hideInLandscape = enabled)
      KEY_NETWORK_ALERTS -> _settings.value.copy(enableNetworkAlerts = enabled)
      KEY_VOLUME_ALERTS -> _settings.value.copy(enableVolumeAlerts = enabled)
      KEY_ALARM_SYNC -> _settings.value.copy(enableAlarmSync = enabled)
      KEY_STEPS_COUNTER -> _settings.value.copy(enableStepsCounter = enabled)
      KEY_PIN_STEPS -> _settings.value.copy(pinStepsInCapsule = enabled)
      KEY_WEATHER_ALERTS -> _settings.value.copy(enableWeatherAlerts = enabled)
      KEY_PIN_WEATHER -> _settings.value.copy(pinWeatherInCapsule = enabled)
      KEY_COMPASS -> _settings.value.copy(enableCompass = enabled)
      KEY_FOCUS_TIMER -> _settings.value.copy(enableFocusTimer = enabled)
      KEY_DELIVERY_ALERTS -> _settings.value.copy(enableDeliveryAlerts = enabled)
      KEY_FOOTBALL_SCORES -> _settings.value.copy(enableFootballScores = enabled)
      KEY_PIN_FOOTBALL -> _settings.value.copy(pinFootballInCapsule = enabled)
      KEY_PRE_MATCH_REMINDER -> _settings.value.copy(enablePreMatchReminder = enabled)
      KEY_FOCUS_FAVORITE_FOOTBALL -> _settings.value.copy(focusFavoriteFootball = enabled)
      KEY_PRAYER_ALERTS -> _settings.value.copy(enablePrayerAlerts = enabled)
      KEY_PIN_PRAYER -> _settings.value.copy(pinPrayerInCapsule = enabled)
      KEY_AUTO_CHECK_UPDATES -> _settings.value.copy(autoCheckUpdatesOnLaunch = enabled)
      KEY_HAPTIC -> _settings.value.copy(hapticFeedback = enabled)
      KEY_SWIPE_TAB_SWITCH -> _settings.value.copy(enableSwipeTabSwitch = enabled)
      else -> _settings.value
    }
  }

  fun updateLyricsOffsetMs(offsetMs: Int) {
    val clamped = offsetMs.coerceIn(-500, 500)
    prefs.edit().putInt(KEY_LYRICS_OFFSET_MS, clamped).apply()
    _settings.value = _settings.value.copy(lyricsOffsetMs = clamped)
  }

  fun updateFootballLeagueCode(code: String) {
    val clean = code.trim().ifBlank { "uefa.champions" }
    prefs.edit().putString(KEY_FOOTBALL_LEAGUE, clean).apply()
    _settings.value = _settings.value.copy(footballLeagueCode = clean)
  }

  fun updateFootballReminderMinutes(minutes: Int) {
    val safe = minutes.coerceIn(5, 60)
    prefs.edit().putInt(KEY_FOOTBALL_REMINDER_MINUTES, safe).apply()
    _settings.value = _settings.value.copy(footballReminderMinutes = safe)
  }

  private fun loadFavoriteFootballTeams(legacySingle: String): List<String> {
    val raw = prefs.getString(KEY_FAVORITE_FOOTBALL_TEAMS, null)
    val loaded = mutableListOf<String>()
    if (!raw.isNullOrBlank()) {
      runCatching {
        val arr = JSONArray(raw)
        for (i in 0 until arr.length()) {
          val item = arr.optString(i, "").trim()
          if (item.isNotBlank() && loaded.none { FootballRepository.areSameTeam(it, item) }) {
            loaded.add(item)
          }
        }
      }
    }
    val legacyClean = legacySingle.trim()
    if (loaded.isEmpty() && legacyClean.isNotBlank()) {
      loaded.add(legacyClean)
    }
    return loaded
  }

  private fun saveFavoriteFootballTeams(teams: List<String>) {
    val arr = JSONArray()
    teams.forEach { arr.put(it) }
    val primary = teams.firstOrNull().orEmpty()
    prefs.edit()
      .putString(KEY_FAVORITE_FOOTBALL_TEAMS, arr.toString())
      .putString(KEY_FAVORITE_FOOTBALL_TEAM, primary)
      .apply()
    _settings.value = _settings.value.copy(
      favoriteFootballTeam = primary,
      favoriteFootballTeams = teams
    )
  }

  fun updateFavoriteFootballTeam(team: String) {
    val clean = team.trim()
    val updated = if (clean.isBlank()) emptyList() else listOf(clean)
    saveFavoriteFootballTeams(updated)
  }

  fun addFavoriteFootballTeam(team: String): Boolean {
    val clean = team.trim()
    if (clean.isBlank()) return false
    val current = _settings.value.effectiveFavoriteFootballTeams
    if (current.any { FootballRepository.areSameTeam(it, clean) }) {
      return false
    }
    val updated = (listOf(clean) + current).take(25)
    saveFavoriteFootballTeams(updated)
    return true
  }

  fun removeFavoriteFootballTeam(team: String): Boolean {
    val clean = team.trim()
    if (clean.isBlank()) return false
    val current = _settings.value.effectiveFavoriteFootballTeams
    val updated = current.filterNot { it.equals(clean, ignoreCase = true) || FootballRepository.areSameTeam(it, clean) }
    if (updated.size == current.size) return false
    saveFavoriteFootballTeams(updated)
    return true
  }

  fun clearFavoriteFootballTeams() {
    saveFavoriteFootballTeams(emptyList())
  }

  fun updatePrayerReminderMinutes(minutes: Int) {
    val safe = minutes.coerceIn(5, 45)
    prefs.edit().putInt(KEY_PRAYER_REMINDER_MINUTES, safe).apply()
    _settings.value = _settings.value.copy(prayerReminderMinutes = safe)
  }

  fun updatePrayerTimeOffset(prayerKey: String, offsetMinutes: Int) {
    val safe = offsetMinutes.coerceIn(-60, 60)
    val prefKey = when (prayerKey) {
      "fajr" -> KEY_PRAYER_OFFSET_FAJR
      "sunrise" -> KEY_PRAYER_OFFSET_SUNRISE
      "dhuhr" -> KEY_PRAYER_OFFSET_DHUHR
      "asr" -> KEY_PRAYER_OFFSET_ASR
      "maghrib" -> KEY_PRAYER_OFFSET_MAGHRIB
      "isha" -> KEY_PRAYER_OFFSET_ISHA
      else -> return
    }
    prefs.edit().putInt(prefKey, safe).apply()
    val cur = _settings.value
    _settings.value = when (prayerKey) {
      "fajr" -> cur.copy(prayerOffsetFajr = safe)
      "sunrise" -> cur.copy(prayerOffsetSunrise = safe)
      "dhuhr" -> cur.copy(prayerOffsetDhuhr = safe)
      "asr" -> cur.copy(prayerOffsetAsr = safe)
      "maghrib" -> cur.copy(prayerOffsetMaghrib = safe)
      "isha" -> cur.copy(prayerOffsetIsha = safe)
      else -> cur
    }
  }

  fun resetPrayerTimeOffsets() {
    prefs.edit()
      .remove(KEY_PRAYER_OFFSET_FAJR)
      .remove(KEY_PRAYER_OFFSET_SUNRISE)
      .remove(KEY_PRAYER_OFFSET_DHUHR)
      .remove(KEY_PRAYER_OFFSET_ASR)
      .remove(KEY_PRAYER_OFFSET_MAGHRIB)
      .remove(KEY_PRAYER_OFFSET_ISHA)
      .apply()
    _settings.value = _settings.value.copy(
      prayerOffsetFajr = 0,
      prayerOffsetSunrise = 0,
      prayerOffsetDhuhr = 0,
      prayerOffsetAsr = 0,
      prayerOffsetMaghrib = 0,
      prayerOffsetIsha = 0
    )
  }

  fun updateWeatherCityQuery(city: String) {
    val clean = city.trim()
    val editor = prefs.edit().putString(KEY_WEATHER_CITY, clean)
    editor.remove(KEY_WEATHER_CITY_LAT).remove(KEY_WEATHER_CITY_LON)
    if (clean.isEmpty()) {
      editor.remove(KEY_WEATHER_CITY_ALIAS)
    }
    editor.apply()
    _settings.value = _settings.value.copy(
      weatherCityQuery = clean,
      weatherCityLat = null,
      weatherCityLon = null,
      weatherCityDisplayAlias = if (clean.isEmpty()) "" else _settings.value.weatherCityDisplayAlias
    )
  }

  fun updateWeatherCitySelection(
    query: String,
    lat: Double?,
    lon: Double?,
    displayAlias: String = ""
  ) {
    val cleanQuery = query.trim()
    val cleanAlias = displayAlias.trim()
    val editor = prefs.edit()
      .putString(KEY_WEATHER_CITY, cleanQuery)
      .putString(KEY_WEATHER_CITY_ALIAS, cleanAlias)
    if (lat != null && lon != null) {
      editor.putLong(KEY_WEATHER_CITY_LAT, lat.toBits())
      editor.putLong(KEY_WEATHER_CITY_LON, lon.toBits())
    } else {
      editor.remove(KEY_WEATHER_CITY_LAT).remove(KEY_WEATHER_CITY_LON)
    }
    editor.apply()
    _settings.value = _settings.value.copy(
      weatherCityQuery = cleanQuery,
      weatherCityDisplayAlias = cleanAlias,
      weatherCityLat = lat,
      weatherCityLon = lon
    )
  }

  fun renameWeatherCityDisplay(alias: String) {
    val clean = alias.trim()
    prefs.edit().putString(KEY_WEATHER_CITY_ALIAS, clean).apply()
    _settings.value = _settings.value.copy(weatherCityDisplayAlias = clean)
  }

  fun clearWeatherCity() {
    prefs.edit()
      .remove(KEY_WEATHER_CITY)
      .remove(KEY_WEATHER_CITY_ALIAS)
      .remove(KEY_WEATHER_CITY_LAT)
      .remove(KEY_WEATHER_CITY_LON)
      .apply()
    _settings.value = _settings.value.copy(
      weatherCityQuery = "",
      weatherCityDisplayAlias = "",
      weatherCityLat = null,
      weatherCityLon = null
    )
  }

  fun updateCapsuleStyleIndex(index: Int) {
    val safe = index.coerceIn(0, 10)
    prefs.edit().putInt(KEY_CAPSULE_STYLE, safe).apply()
    _settings.value = _settings.value.copy(capsuleStyleIndex = safe)
  }

  fun updateCapsuleTransparent(transparent: Boolean) {
    prefs.edit().putBoolean(KEY_CAPSULE_TRANSPARENT, transparent).apply()
    _settings.value = _settings.value.copy(capsuleTransparent = transparent)
  }

  fun updateCapsuleOpacityPercent(percent: Int) {
    val safe = percent.coerceIn(40, 100)
    prefs.edit().putInt(KEY_CAPSULE_OPACITY, safe).apply()
    _settings.value = _settings.value.copy(capsuleOpacityPercent = safe)
  }

  fun updateOpenAnimationIndex(index: Int) {
    val safe = index.coerceIn(0, 4)
    prefs.edit().putInt(KEY_OPEN_ANIMATION, safe).apply()
    _settings.value = _settings.value.copy(openAnimationIndex = safe)
  }

  fun updateAuraAnimationIndex(index: Int) {
    val safe = index.coerceIn(0, 4)
    prefs.edit().putInt(KEY_AURA_ANIMATION, safe).apply()
    _settings.value = _settings.value.copy(auraAnimationIndex = safe)
  }

  fun updateVisualizerStyleIndex(index: Int) {
    val safe = index.coerceIn(0, 3)
    prefs.edit().putInt(KEY_VISUALIZER_STYLE, safe).apply()
    _settings.value = _settings.value.copy(visualizerStyleIndex = safe)
  }

  fun updateMorphStyleIndex(index: Int) {
    val safe = index.coerceIn(0, 3)
    prefs.edit().putInt(KEY_MORPH_STYLE, safe).apply()
    _settings.value = _settings.value.copy(morphStyleIndex = safe)
  }

  fun updateAppThemeIndex(index: Int) {
    val safe = index.coerceIn(0, 14)
    prefs.edit().putInt(KEY_APP_THEME, safe).apply()
    _settings.value = _settings.value.copy(appThemeIndex = safe)
  }

  fun updateUseCustomColors(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_USE_CUSTOM_COLORS, enabled).apply()
    _settings.value = _settings.value.copy(useCustomColors = enabled)
  }

  fun updateCustomColor(slot: CustomColorSlot, colorArgb: Int?, enableCustom: Boolean = true) {
    val editor = prefs.edit()
    if (colorArgb != null) {
      editor.putInt(slot.key, colorArgb)
      if (enableCustom) editor.putBoolean(KEY_USE_CUSTOM_COLORS, true)
    } else {
      editor.remove(slot.key)
    }
    editor.apply()

    val cur = _settings.value
    val nextEnable = if (colorArgb != null && enableCustom) true else cur.useCustomColors
    _settings.value = when (slot) {
      CustomColorSlot.BACKGROUND -> cur.copy(useCustomColors = nextEnable, customBackgroundColor = colorArgb)
      CustomColorSlot.SURFACE -> cur.copy(useCustomColors = nextEnable, customSurfaceColor = colorArgb)
      CustomColorSlot.ELEVATED -> cur.copy(useCustomColors = nextEnable, customElevatedColor = colorArgb)
      CustomColorSlot.PRIMARY -> cur.copy(useCustomColors = nextEnable, customPrimaryColor = colorArgb)
      CustomColorSlot.SECONDARY -> cur.copy(useCustomColors = nextEnable, customSecondaryColor = colorArgb)
      CustomColorSlot.TEXT_PRIMARY -> cur.copy(useCustomColors = nextEnable, customTextPrimaryColor = colorArgb)
      CustomColorSlot.TEXT_SECONDARY -> cur.copy(useCustomColors = nextEnable, customTextSecondaryColor = colorArgb)
      CustomColorSlot.CAPSULE_BG -> cur.copy(useCustomColors = nextEnable, customCapsuleBgColor = colorArgb)
    }
  }

  fun resetAllCustomColors() {
    val editor = prefs.edit().putBoolean(KEY_USE_CUSTOM_COLORS, false)
    CustomColorSlot.entries.forEach { editor.remove(it.key) }
    editor.apply()
    _settings.value = _settings.value.copy(
      useCustomColors = false,
      customBackgroundColor = null,
      customSurfaceColor = null,
      customElevatedColor = null,
      customPrimaryColor = null,
      customSecondaryColor = null,
      customTextPrimaryColor = null,
      customTextSecondaryColor = null,
      customCapsuleBgColor = null
    )
  }

  fun setPackageExcluded(packageName: String, excluded: Boolean) {
    val updated = _settings.value.excludedPackages.toMutableSet()
    if (excluded) updated.add(packageName) else updated.remove(packageName)
    val immutable = updated.toSet()
    prefs.edit().putStringSet(KEY_EXCLUDED_PACKAGES, immutable).apply()
    _settings.value = _settings.value.copy(excludedPackages = immutable)
  }

  fun clearExcludedPackages() {
    prefs.edit().putStringSet(KEY_EXCLUDED_PACKAGES, emptySet()).apply()
    _settings.value = _settings.value.copy(excludedPackages = emptySet())
  }

  fun updateGithubUpdateRepo(repo: String) {
    val normalized = com.example.update.GitHubUpdateManager.normalizeRepo(repo)
    prefs.edit().putString(KEY_GITHUB_UPDATE_REPO, normalized).apply()
    _settings.value = _settings.value.copy(githubUpdateRepo = normalized)
  }

  fun importAllSettings(imported: CapsuleSettings) {
    val teamsArr = JSONArray()
    imported.effectiveFavoriteFootballTeams.forEach { teamsArr.put(it) }
    val primaryTeam = imported.effectiveFavoriteFootballTeams.firstOrNull().orEmpty()

    val editor = prefs.edit()
      .putBoolean(KEY_SERVICE_ENABLED, imported.serviceEnabled)
      .putInt(KEY_NOTCH_OFFSET_Y, imported.notchOffsetYDp)
      .putInt(KEY_CAPSULE_WIDTH, imported.capsuleWidthDp)
      .putInt(KEY_CAPSULE_HEIGHT, imported.capsuleHeightDp)
      .putInt(KEY_ACCENT_COLOR, imported.accentColorIndex)
      .putInt(KEY_AUTO_COLLAPSE, imported.autoCollapseSeconds)
      .putBoolean(KEY_SHOW_WHEN_IDLE, imported.showWhenIdle)
      .putBoolean(KEY_HAPTIC, imported.hapticFeedback)
      .putBoolean(KEY_SWIPE_TAB_SWITCH, imported.enableSwipeTabSwitch)
      .putBoolean(KEY_BATTERY_ALERTS, imported.enableBatteryAlerts)
      .putBoolean(KEY_CALL_ALERTS, imported.enableCallAlerts)
      .putBoolean(KEY_TIMER, imported.enableTimer)
      .putBoolean(KEY_NOTIFICATIONS, imported.enableNotifications)
      .putBoolean(KEY_BLUETOOTH_ALERTS, imported.enableBluetoothAlerts)
      .putBoolean(KEY_FLASHLIGHT_ALERT, imported.enableFlashlightAlert)
      .putBoolean(KEY_RINGER_ALERTS, imported.enableRingerAlerts)
      .putBoolean(KEY_DOWNLOAD_PROGRESS, imported.enableDownloadProgress)
      .putBoolean(KEY_NAVIGATION_ALERTS, imported.enableNavigationAlerts)
      .putBoolean(KEY_PRIVACY_ALERTS, imported.enablePrivacyAlerts)
      .putBoolean(KEY_DUAL_CAPSULE, imported.enableDualCapsule)
      .putBoolean(KEY_DYNAMIC_ALBUM_COLORS, imported.enableDynamicAlbumColors)
      .putBoolean(KEY_SYNCED_LYRICS, imported.enableSyncedLyrics)
      .putBoolean(KEY_AUTO_HIDE_LYRICS_GAMES_LOCK, imported.autoHideLyricsInGamesOrLock)
      .putInt(KEY_LYRICS_OFFSET_MS, imported.lyricsOffsetMs.coerceIn(-500, 500))
      .putBoolean(KEY_APP_MORPH_ANIMATION, imported.enableAppMorphAnimation)
      .putInt(KEY_MORPH_STYLE, imported.morphStyleIndex.coerceIn(0, 3))
      .putBoolean(KEY_MULTI_APP_MORPH, imported.enableMultiAppMorph)
      .putBoolean(KEY_GOAL_CELEBRATION_BURST, imported.enableGoalCelebrationBurst)
      .putBoolean(KEY_DYNAMIC_EDGE_GLOW, imported.enableDynamicEdgeGlow)
      .putBoolean(KEY_MAGNETIC_DUAL_PHYSICS, imported.enableMagneticDualPhysics)
      .putBoolean(KEY_TILT_GYRO_SHIMMER, imported.enableTiltGyroShimmer)
      .putBoolean(KEY_TURBO_CHARGE_SURGE, imported.enableTurboChargeSurge)
      .putBoolean(KEY_VINYL_MUSIC_SPIN, imported.enableVinylMusicSpin)
      .putBoolean(KEY_PRAYER_RIPPLE_AURA, imported.enablePrayerRippleAura)
      .putInt(KEY_CAPSULE_STYLE, imported.capsuleStyleIndex.coerceIn(0, 10))
      .putBoolean(KEY_CAPSULE_TRANSPARENT, imported.capsuleTransparent)
      .putInt(KEY_CAPSULE_OPACITY, imported.capsuleOpacityPercent.coerceIn(40, 100))
      .putInt(KEY_OPEN_ANIMATION, imported.openAnimationIndex.coerceIn(0, 4))
      .putInt(KEY_AURA_ANIMATION, imported.auraAnimationIndex.coerceIn(0, 4))
      .putInt(KEY_VISUALIZER_STYLE, imported.visualizerStyleIndex.coerceIn(0, 3))
      .putBoolean(KEY_HIDE_IN_LANDSCAPE, imported.hideInLandscape)
      .putBoolean(KEY_NETWORK_ALERTS, imported.enableNetworkAlerts)
      .putBoolean(KEY_VOLUME_ALERTS, imported.enableVolumeAlerts)
      .putBoolean(KEY_ALARM_SYNC, imported.enableAlarmSync)
      .putBoolean(KEY_STEPS_COUNTER, imported.enableStepsCounter)
      .putBoolean(KEY_PIN_STEPS, imported.pinStepsInCapsule)
      .putBoolean(KEY_WEATHER_ALERTS, imported.enableWeatherAlerts)
      .putBoolean(KEY_PIN_WEATHER, imported.pinWeatherInCapsule)
      .putString(KEY_WEATHER_CITY, imported.weatherCityQuery)
      .putString(KEY_WEATHER_CITY_ALIAS, imported.weatherCityDisplayAlias)
      .putBoolean(KEY_COMPASS, imported.enableCompass)
      .putBoolean(KEY_FOCUS_TIMER, imported.enableFocusTimer)
      .putBoolean(KEY_DELIVERY_ALERTS, imported.enableDeliveryAlerts)
      .putBoolean(KEY_FOOTBALL_SCORES, imported.enableFootballScores)
      .putString(KEY_FOOTBALL_LEAGUE, imported.footballLeagueCode.ifBlank { "uefa.champions" })
      .putBoolean(KEY_PIN_FOOTBALL, imported.pinFootballInCapsule)
      .putBoolean(KEY_PRE_MATCH_REMINDER, imported.enablePreMatchReminder)
      .putInt(KEY_FOOTBALL_REMINDER_MINUTES, imported.footballReminderMinutes.coerceIn(5, 60))
      .putString(KEY_FAVORITE_FOOTBALL_TEAM, primaryTeam)
      .putString(KEY_FAVORITE_FOOTBALL_TEAMS, teamsArr.toString())
      .putBoolean(KEY_FOCUS_FAVORITE_FOOTBALL, imported.focusFavoriteFootball)
      .putBoolean(KEY_PRAYER_ALERTS, imported.enablePrayerAlerts)
      .putBoolean(KEY_PIN_PRAYER, imported.pinPrayerInCapsule)
      .putInt(KEY_PRAYER_REMINDER_MINUTES, imported.prayerReminderMinutes.coerceIn(5, 45))
      .putInt(KEY_PRAYER_OFFSET_FAJR, imported.prayerOffsetFajr.coerceIn(-60, 60))
      .putInt(KEY_PRAYER_OFFSET_SUNRISE, imported.prayerOffsetSunrise.coerceIn(-60, 60))
      .putInt(KEY_PRAYER_OFFSET_DHUHR, imported.prayerOffsetDhuhr.coerceIn(-60, 60))
      .putInt(KEY_PRAYER_OFFSET_ASR, imported.prayerOffsetAsr.coerceIn(-60, 60))
      .putInt(KEY_PRAYER_OFFSET_MAGHRIB, imported.prayerOffsetMaghrib.coerceIn(-60, 60))
      .putInt(KEY_PRAYER_OFFSET_ISHA, imported.prayerOffsetIsha.coerceIn(-60, 60))
      .putInt(KEY_APP_THEME, imported.appThemeIndex.coerceIn(0, 14))
      .putBoolean(KEY_USE_CUSTOM_COLORS, imported.useCustomColors)
      .putStringSet(KEY_EXCLUDED_PACKAGES, imported.excludedPackages.toSet())
      .putString(KEY_GITHUB_UPDATE_REPO, com.example.update.GitHubUpdateManager.normalizeRepo(imported.githubUpdateRepo))
      .putBoolean(KEY_AUTO_CHECK_UPDATES, imported.autoCheckUpdatesOnLaunch)

    if (imported.weatherCityLat != null && imported.weatherCityLon != null) {
      editor.putLong(KEY_WEATHER_CITY_LAT, imported.weatherCityLat.toBits())
      editor.putLong(KEY_WEATHER_CITY_LON, imported.weatherCityLon.toBits())
    } else {
      editor.remove(KEY_WEATHER_CITY_LAT).remove(KEY_WEATHER_CITY_LON)
    }

    CustomColorSlot.entries.forEach { slot ->
      val col = imported.customColorFor(slot)
      if (col != null) {
        editor.putInt(slot.key, col)
      } else {
        editor.remove(slot.key)
      }
    }

    editor.apply()
    _settings.value = imported.copy(
      favoriteFootballTeam = primaryTeam,
      favoriteFootballTeams = imported.effectiveFavoriteFootballTeams
    )
  }

  companion object {
    private const val KEY_SERVICE_ENABLED = "service_enabled"
    private const val KEY_NOTCH_OFFSET_Y = "notch_offset_y"
    private const val KEY_CAPSULE_WIDTH = "capsule_width"
    private const val KEY_CAPSULE_HEIGHT = "capsule_height"
    private const val KEY_ACCENT_COLOR = "accent_color"
    private const val KEY_AUTO_COLLAPSE = "auto_collapse"
    private const val KEY_SHOW_WHEN_IDLE = "show_when_idle"
    const val KEY_HAPTIC = "haptic"
    const val KEY_SWIPE_TAB_SWITCH = "enable_swipe_tab_switch"

    const val KEY_BATTERY_ALERTS = "enable_battery_alerts"
    const val KEY_CALL_ALERTS = "enable_call_alerts"
    const val KEY_TIMER = "enable_timer"
    const val KEY_NOTIFICATIONS = "enable_notifications"
    const val KEY_BLUETOOTH_ALERTS = "enable_bluetooth_alerts"
    const val KEY_FLASHLIGHT_ALERT = "enable_flashlight_alert"
    const val KEY_RINGER_ALERTS = "enable_ringer_alerts"
    const val KEY_DOWNLOAD_PROGRESS = "enable_download_progress"
    const val KEY_NAVIGATION_ALERTS = "enable_navigation_alerts"
    const val KEY_PRIVACY_ALERTS = "enable_privacy_alerts"
    const val KEY_DUAL_CAPSULE = "enable_dual_capsule"
    const val KEY_DYNAMIC_ALBUM_COLORS = "enable_dynamic_album_colors"
    const val KEY_SYNCED_LYRICS = "enable_synced_lyrics"
    const val KEY_AUTO_HIDE_LYRICS_GAMES_LOCK = "auto_hide_lyrics_games_lock"
    const val KEY_LYRICS_OFFSET_MS = "lyrics_offset_ms"
    const val KEY_APP_MORPH_ANIMATION = "enable_app_morph_animation"
    const val KEY_MULTI_APP_MORPH = "enable_multi_app_morph"
    const val KEY_GOAL_CELEBRATION_BURST = "enable_goal_celebration_burst"
    const val KEY_DYNAMIC_EDGE_GLOW = "enable_dynamic_edge_glow"
    const val KEY_MAGNETIC_DUAL_PHYSICS = "enable_magnetic_dual_physics"
    const val KEY_TILT_GYRO_SHIMMER = "enable_tilt_gyro_shimmer"
    const val KEY_TURBO_CHARGE_SURGE = "enable_turbo_charge_surge"
    const val KEY_VINYL_MUSIC_SPIN = "enable_vinyl_music_spin"
    const val KEY_PRAYER_RIPPLE_AURA = "enable_prayer_ripple_aura"
    private const val KEY_MORPH_STYLE = "morph_style_index"
    const val KEY_HIDE_IN_LANDSCAPE = "hide_in_landscape"
    const val KEY_NETWORK_ALERTS = "enable_network_alerts"
    const val KEY_VOLUME_ALERTS = "enable_volume_alerts"
    const val KEY_ALARM_SYNC = "enable_alarm_sync"
    const val KEY_STEPS_COUNTER = "enable_steps_counter"
    const val KEY_PIN_STEPS = "pin_steps_in_capsule"
    const val KEY_WEATHER_ALERTS = "enable_weather_alerts"
    const val KEY_PIN_WEATHER = "pin_weather_in_capsule"
    const val KEY_COMPASS = "enable_compass"
    const val KEY_FOCUS_TIMER = "enable_focus_timer"
    const val KEY_DELIVERY_ALERTS = "enable_delivery_alerts"
    const val KEY_FOOTBALL_SCORES = "enable_football_scores"
    const val KEY_PIN_FOOTBALL = "pin_football_in_capsule"
    const val KEY_PRE_MATCH_REMINDER = "enable_pre_match_reminder"
    const val KEY_FOCUS_FAVORITE_FOOTBALL = "focus_favorite_football"
    private const val KEY_FOOTBALL_REMINDER_MINUTES = "football_reminder_minutes"
    private const val KEY_FAVORITE_FOOTBALL_TEAM = "favorite_football_team"
    private const val KEY_FAVORITE_FOOTBALL_TEAMS = "favorite_football_teams"
    const val KEY_PRAYER_ALERTS = "enable_prayer_alerts"
    const val KEY_PIN_PRAYER = "pin_prayer_in_capsule"
    private const val KEY_PRAYER_REMINDER_MINUTES = "prayer_reminder_minutes"
    private const val KEY_PRAYER_OFFSET_FAJR = "prayer_offset_fajr"
    private const val KEY_PRAYER_OFFSET_SUNRISE = "prayer_offset_sunrise"
    private const val KEY_PRAYER_OFFSET_DHUHR = "prayer_offset_dhuhr"
    private const val KEY_PRAYER_OFFSET_ASR = "prayer_offset_asr"
    private const val KEY_PRAYER_OFFSET_MAGHRIB = "prayer_offset_maghrib"
    private const val KEY_PRAYER_OFFSET_ISHA = "prayer_offset_isha"
    private const val KEY_FOOTBALL_LEAGUE = "football_league_code"
    private const val KEY_WEATHER_CITY = "weather_city_query"
    private const val KEY_WEATHER_CITY_ALIAS = "weather_city_display_alias"
    private const val KEY_WEATHER_CITY_LAT = "weather_city_lat"
    private const val KEY_WEATHER_CITY_LON = "weather_city_lon"
    private const val KEY_CAPSULE_STYLE = "capsule_style_index"
    private const val KEY_CAPSULE_TRANSPARENT = "capsule_transparent"
    private const val KEY_CAPSULE_OPACITY = "capsule_opacity_percent"
    private const val KEY_OPEN_ANIMATION = "open_animation_index"
    private const val KEY_AURA_ANIMATION = "aura_animation_index"
    private const val KEY_VISUALIZER_STYLE = "visualizer_style_index"
    private const val KEY_APP_THEME = "app_theme_index"
    private const val KEY_USER_DEFAULT_THEME_MIGRATED = "user_default_theme_abyssal_migrated_v1"
    private const val KEY_USE_CUSTOM_COLORS = "use_custom_colors"
    private const val KEY_EXCLUDED_PACKAGES = "excluded_notif_packages"
    private const val KEY_GITHUB_UPDATE_REPO = "github_update_repo"
    const val KEY_AUTO_CHECK_UPDATES = "auto_check_updates_on_launch"

    @Volatile
    private var INSTANCE: CapsuleSettingsManager? = null

    fun getInstance(context: Context): CapsuleSettingsManager {
      return INSTANCE ?: synchronized(this) {
        INSTANCE ?: CapsuleSettingsManager(context).also { INSTANCE = it }
      }
    }
  }
}
