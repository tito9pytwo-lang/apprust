package com.example.ui.capsule

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.DeliveryDining
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.FreeBreakfast
import androidx.compose.material.icons.filled.Grain
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mosque
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Thunderstorm
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.example.island.BatteryState
import com.example.island.BluetoothState
import com.example.island.CompassState
import com.example.island.FootballLeague
import com.example.island.DeliveryState
import com.example.island.FocusState
import com.example.island.FootballEventType
import com.example.island.FootballMatchEvent
import com.example.island.FootballMatchPhase
import com.example.island.FootballScoringSide
import com.example.island.FootballState
import com.example.island.HourlyWeatherItem
import com.example.island.PrayerTimesCalculator
import com.example.island.PrayerTimesState
import com.example.island.StepsState
import com.example.island.WeatherRepository
import com.example.island.WeatherState
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import com.example.ui.theme.RealmeGreen
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

fun weatherIconAndColor(weatherCode: Int, isDay: Boolean = true, isWarning: Boolean = false): Pair<ImageVector, Color> {
  return when {
    weatherCode >= 95 -> Pair(Icons.Default.Thunderstorm, if (isWarning) Color(0xFFFFB300) else Color(0xFFFF9800))
    weatherCode in listOf(71, 73, 75, 77, 85, 86) -> Pair(Icons.Default.AcUnit, Color(0xFF81D4FA))
    weatherCode in listOf(51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82) -> Pair(
      Icons.Default.WaterDrop,
      if (isWarning) Color(0xFF38BDF8) else Color(0xFF4FC3F7)
    )
    weatherCode in listOf(2, 3, 45, 48) -> Pair(
      Icons.Default.Cloud,
      if (isWarning) Color(0xFFFFB300) else Color(0xFFB0BEC5)
    )
    isWarning -> Pair(Icons.Default.Warning, Color(0xFFFFB300))
    !isDay -> Pair(Icons.Default.NightsStay, Color(0xFF90CAF9))
    else -> Pair(Icons.Default.WbSunny, Color(0xFFFFD54F))
  }
}

// =======================
// 1. BLUETOOTH MINI + EXPANDED
// =======================

@Composable
fun MiniBluetoothContent(
  bluetooth: BluetoothState,
  accentColor: Color
) {
  val btColor = when {
    bluetooth.batteryPct in 0..20 -> Color(0xFFFF453A)
    bluetooth.batteryPct in 21..100 -> RealmeGreen
    else -> Color(0xFF4285F4)
  }

  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween
  ) {
    Row(
      modifier = Modifier.weight(1f),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Box(
        modifier = Modifier
          .size(28.dp)
          .clip(CircleShape)
          .background(accentColor.copy(alpha = 0.20f)),
        contentAlignment = Alignment.Center
      ) {
        Icon(Icons.Default.Headphones, contentDescription = null, tint = accentColor, modifier = Modifier.size(16.dp))
      }
      MarqueeFadingText(
        text = bluetooth.deviceName,
        color = TextPrimary,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold
      )
    }

    Spacer(modifier = Modifier.width(8.dp))

    Box(
      modifier = Modifier
        .clip(RoundedCornerShape(10.dp))
        .background(btColor.copy(alpha = 0.18f))
        .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
      ) {
        if (bluetooth.batteryPct in 0..100) {
          Icon(Icons.Default.BatteryStd, contentDescription = null, tint = btColor, modifier = Modifier.size(13.dp))
          Text(
            text = "${bluetooth.batteryPct}%",
            color = btColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold
          )
        } else {
          Icon(Icons.Default.BluetoothConnected, contentDescription = null, tint = btColor, modifier = Modifier.size(13.dp))
          Text("متصل", color = btColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
      }
    }
  }
}

@Composable
fun ExpandedBluetoothView(
  bluetooth: BluetoothState,
  accentColor: Color,
  context: Context,
  onOpenSettings: () -> Unit
) {
  val hasBattery = bluetooth.batteryPct in 0..100
  val pctColor = when {
    !hasBattery -> Color(0xFF4285F4)
    bluetooth.batteryPct <= 20 -> Color(0xFFFF453A)
    bluetooth.batteryPct <= 50 -> Color(0xFFFFB74D)
    else -> RealmeGreen
  }

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 6.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Row(
        modifier = Modifier.weight(1f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        Box(
          modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(pctColor.copy(alpha = 0.18f))
            .border(1.5.dp, pctColor.copy(alpha = 0.7f), CircleShape),
          contentAlignment = Alignment.Center
        ) {
          Icon(Icons.Default.Headphones, contentDescription = null, tint = pctColor, modifier = Modifier.size(25.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = if (bluetooth.isConnected) "جهاز بلوتوث متصل" else "سماعة بلوتوث",
            color = TextSecondary,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          MarqueeFadingText(
            text = bluetooth.deviceName,
            color = TextPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold
          )
        }
      }

      if (hasBattery) {
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = "${bluetooth.batteryPct}%",
          color = pctColor,
          fontSize = 24.sp,
          fontWeight = FontWeight.ExtraBold
        )
      }
    }

    if (hasBattery) {
      LinearProgressIndicator(
        progress = { (bluetooth.batteryPct / 100f).coerceIn(0f, 1f) },
        modifier = Modifier
          .fillMaxWidth()
          .height(7.dp)
          .clip(CircleShape),
        color = pctColor,
        trackColor = Color(0xFF222834)
      )
    } else {
      Text(
        text = "نسبة البطارية غير متوفرة من هذه السماعة أو نظام الهاتف حالياً.",
        color = TextMuted,
        fontSize = 11.sp
      )
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically
    ) {
      Box(
        modifier = Modifier
          .clip(CircleShape)
          .background(accentColor.copy(alpha = 0.18f))
          .clickable {
            try {
              val intent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
              context.startActivity(intent)
            } catch (_: Exception) {}
            onOpenSettings()
          }
          .padding(horizontal = 14.dp, vertical = 7.dp)
      ) {
        Text("إعدادات البلوتوث", color = accentColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
      }

      Text(
        text = if (hasBattery) "شحن السماعة المباشر" else "صوت لاسلكي",
        color = TextSecondary,
        fontSize = 11.sp
      )
    }
  }
}

// =======================
// 2. LIVE WEATHER MINI + EXPANDED (Inspired by Screenshot 1)
// =======================

@Composable
fun MiniWeatherContent(weatherState: WeatherState) {
  val (icon, tint) = weatherIconAndColor(
    weatherCode = weatherState.weatherCode,
    isDay = weatherState.isDay,
    isWarning = weatherState.isWarning
  )
  val ambientTransition = rememberInfiniteTransition(label = "mini_weather_ambient")
  val iconPulse by ambientTransition.animateFloat(
    initialValue = 0.94f,
    targetValue = 1.08f,
    animationSpec = infiniteRepeatable(tween(1800), RepeatMode.Reverse),
    label = "mini_weather_pulse"
  )

  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween
  ) {
    Row(
      modifier = Modifier.weight(1f),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Box(
        modifier = Modifier
          .size(28.dp)
          .clip(CircleShape)
          .background(tint.copy(alpha = if (weatherState.isWarning) 0.92f else 0.22f)),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = icon,
          contentDescription = weatherState.conditionAr,
          tint = if (weatherState.isWarning) Color.Black else tint,
          modifier = Modifier
            .size(16.dp)
            .graphicsLayer {
              scaleX = iconPulse
              scaleY = iconPulse
            }
        )
      }

      val label = buildString {
        append(
          when {
            !weatherState.isLoaded && weatherState.isLoading -> "جارٍ جلب الطقس"
            !weatherState.isLoaded -> "الطقس المباشر"
            else -> weatherState.conditionAr.ifBlank { "الطقس" }
          }
        )
        if (weatherState.cityName.isNotBlank()) {
          append(" • ")
          append(weatherState.cityName)
        }
      }
      MarqueeFadingText(
        text = label,
        color = TextPrimary,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold
      )
    }

    Spacer(modifier = Modifier.width(8.dp))

    Text(
      text = if (weatherState.isLoaded) "${weatherState.temperatureC}°" else "--°",
      color = tint,
      fontSize = 14.sp,
      fontWeight = FontWeight.ExtraBold
    )
  }
}

@Composable
fun ExpandedWeatherView(
  weatherState: WeatherState,
  onRefresh: () -> Unit
) {
  val (icon, iconColor) = weatherIconAndColor(
    weatherCode = weatherState.weatherCode,
    isDay = weatherState.isDay,
    isWarning = weatherState.isWarning
  )

  // Continuous living animations so weather always feels alive without needing manual Refresh clicks
  val weatherAmbient = rememberInfiniteTransition(label = "expanded_weather_ambient")
  val iconFloatY by weatherAmbient.animateFloat(
    initialValue = -2.2f,
    targetValue = 2.2f,
    animationSpec = infiniteRepeatable(tween(2200), RepeatMode.Reverse),
    label = "weather_float_y"
  )
  val iconBreath by weatherAmbient.animateFloat(
    initialValue = 0.95f,
    targetValue = 1.07f,
    animationSpec = infiniteRepeatable(tween(2000), RepeatMode.Reverse),
    label = "weather_breath"
  )
  val loadingSpin by weatherAmbient.animateFloat(
    initialValue = 0f,
    targetValue = 360f,
    animationSpec = infiniteRepeatable(tween(950, easing = LinearEasing), RepeatMode.Restart),
    label = "weather_refresh_spin"
  )

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("expanded_weather_view"),
    verticalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    // Top location, date, wind/humidity & refresh button
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Row(
        modifier = Modifier.weight(1f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
      ) {
        Icon(Icons.Default.LocationOn, contentDescription = null, tint = iconColor, modifier = Modifier.size(14.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = weatherState.cityName.ifBlank { "الطقس المباشر" },
            color = TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          if (weatherState.dateLabel.isNotBlank()) {
            Text(weatherState.dateLabel, color = TextMuted, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }
      }

      Spacer(modifier = Modifier.width(6.dp))

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        Row(
          modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .padding(horizontal = 7.dp, vertical = 3.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
          Icon(Icons.Default.WaterDrop, contentDescription = null, tint = Color(0xFF4FC3F7), modifier = Modifier.size(11.dp))
          Text("${weatherState.humidityPct}%", color = TextSecondary, fontSize = 10.sp)
          Icon(Icons.Default.Air, contentDescription = null, tint = Color(0xFF90CAF9), modifier = Modifier.size(11.dp))
          Text("${weatherState.windSpeedKmh}", color = TextSecondary, fontSize = 10.sp)
        }

        Box(
          modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.1f))
            .clickable(onClick = onRefresh),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = Icons.Default.Refresh,
            contentDescription = "تحديث الطقس",
            tint = iconColor,
            modifier = Modifier
              .size(15.dp)
              .graphicsLayer {
                rotationZ = if (weatherState.isLoading) loadingSpin else 0f
              }
          )
        }
      }
    }

    // Real-time clock tick so the sun/moon arc advances automatically with device/city time
    var clockNowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(weatherState.sunriseText, weatherState.sunsetText, weatherState.utcOffsetSeconds) {
      clockNowMs = System.currentTimeMillis()
      while (isActive) {
        delay(15_000L)
        clockNowMs = System.currentTimeMillis()
      }
    }
    val hasSolarTimes = weatherState.sunriseText.isNotBlank() && weatherState.sunsetText.isNotBlank()
    val liveSolar = if (hasSolarTimes) {
      WeatherRepository.computeLiveSolarState(
        sunriseTextOrIso = weatherState.sunriseText,
        sunsetTextOrIso = weatherState.sunsetText,
        utcOffsetSeconds = weatherState.utcOffsetSeconds,
        nowMs = clockNowMs
      )
    } else {
      WeatherRepository.LiveSolarInfo(
        progress = weatherState.sunriseProgress,
        isDayNow = weatherState.isDay
      )
    }

    // Centerpiece Solar Horizon Arc + Sunrise/Sunset + Big Temperature
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(84.dp),
      contentAlignment = Alignment.Center
    ) {
      SolarArcCanvas(
        progress = liveSolar.progress,
        isDay = liveSolar.isDayNow,
        modifier = Modifier
          .fillMaxWidth()
          .height(78.dp)
      )

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 4.dp)
          .align(Alignment.BottomCenter),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom
      ) {
        Column(
          modifier = Modifier.widthIn(min = 44.dp),
          horizontalAlignment = Alignment.Start
        ) {
          Text("الشروق", color = TextMuted, fontSize = 9.sp, maxLines = 1)
          Text(weatherState.sunriseText.ifBlank { "06:00" }, color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }

        Column(
          modifier = Modifier
            .weight(1f)
            .padding(horizontal = 6.dp),
          horizontalAlignment = Alignment.CenterHorizontally
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(
              imageVector = icon,
              contentDescription = null,
              tint = iconColor,
              modifier = Modifier
                .size(18.dp)
                .graphicsLayer {
                  translationY = iconFloatY
                  scaleX = iconBreath
                  scaleY = iconBreath
                }
            )
            Text(
              text = if (weatherState.isLoaded) "${weatherState.temperatureC}°C" else if (weatherState.isLoading) "..." else "--°C",
              color = Color.White,
              fontSize = 21.sp,
              fontWeight = FontWeight.ExtraBold,
              maxLines = 1
            )
          }
          val subtitle = buildString {
            append(
              when {
                weatherState.isLoaded -> weatherState.conditionAr
                weatherState.isLoading -> "جاري تحديث الطقس تلقائياً..."
                !weatherState.errorMessage.isNullOrBlank() -> weatherState.errorMessage!!
                else -> "الطقس التلقائي"
              }
            )
            if (liveSolar.remainingLabelAr.isNotBlank() && weatherState.isLoaded) {
              append(" • ")
              append(liveSolar.remainingLabelAr)
            }
          }
          Text(
            text = subtitle,
            color = iconColor,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }

        Column(
          modifier = Modifier.widthIn(min = 44.dp),
          horizontalAlignment = Alignment.End
        ) {
          Text("الغروب", color = TextMuted, fontSize = 9.sp, maxLines = 1)
          Text(weatherState.sunsetText.ifBlank { "18:00" }, color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
      }
    }

    // Bottom Hourly Forecast Strip (high-contrast, full unclipped icons & temperatures)
    if (weatherState.hourlyForecast.isNotEmpty()) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .testTag("weather_hourly_strip")
          .clip(RoundedCornerShape(14.dp))
          .background(Color(0xFF131824))
          .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
          .padding(horizontal = 6.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
      ) {
        weatherState.hourlyForecast.take(6).forEach { item ->
          HourlyForecastSlot(item, modifier = Modifier.weight(1f))
        }
      }
    }
  }
}

@Composable
private fun HourlyForecastSlot(
  item: HourlyWeatherItem,
  modifier: Modifier = Modifier
) {
  val hourNum = item.hourLabel.take(2).toIntOrNull() ?: 12
  val slotIsDay = hourNum in 6..18
  val (icon, tint) = weatherIconAndColor(item.weatherCode, isDay = slotIsDay)
  Column(
    modifier = modifier,
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(3.dp)
  ) {
    Text(
      text = item.hourLabel,
      color = Color(0xFFB4BED2),
      fontSize = 10.sp,
      fontWeight = FontWeight.Medium,
      maxLines = 1
    )
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = tint,
      modifier = Modifier.size(16.dp)
    )
    Text(
      text = "${item.tempC}°",
      color = Color.White,
      fontSize = 11.sp,
      fontWeight = FontWeight.ExtraBold,
      maxLines = 1
    )
  }
}

@Composable
fun SolarArcCanvas(
  progress: Float,
  isDay: Boolean,
  modifier: Modifier = Modifier
) {
  val clamped = progress.coerceIn(0f, 1f)
  val animatedPos by animateFloatAsState(
    targetValue = clamped,
    animationSpec = tween(durationMillis = 700),
    label = "sun_arc_pos"
  )
  val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

  // Continuous living solar/lunar animation (sunbeams, halo breathing, twinkling night stars)
  val skyTransition = rememberInfiniteTransition(label = "solar_arc_living")
  val haloPulse by skyTransition.animateFloat(
    initialValue = 0.88f,
    targetValue = 1.22f,
    animationSpec = infiniteRepeatable(tween(1900), RepeatMode.Reverse),
    label = "solar_halo_pulse"
  )
  val raySpin by skyTransition.animateFloat(
    initialValue = 0f,
    targetValue = (2f * PI).toFloat(),
    animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Restart),
    label = "solar_ray_spin"
  )
  val arcSweep by skyTransition.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(tween(3400, easing = LinearEasing), RepeatMode.Restart),
    label = "solar_arc_sweep"
  )

  Canvas(modifier = modifier) {
    // Match Sunrise ("الشروق") -> Sunset ("الغروب") labels horizontally according to layout direction
    val startX = if (isRtl) size.width * 0.86f else size.width * 0.14f
    val endX = if (isRtl) size.width * 0.14f else size.width * 0.86f
    val midX = (startX + endX) / 2f
    val baseY = size.height * 0.78f
    // Exact quadratic Bezier apex y(0.5) = 0.5*(baseY + ctrlY) -> solve ctrlY = 2*desiredPeakY - baseY
    val desiredPeakY = 12.dp.toPx().coerceAtMost(baseY * 0.34f)
    val ctrlY = (2f * desiredPeakY) - baseY

    val fullArcPath = Path().apply {
      moveTo(startX, baseY)
      quadraticTo(midX, ctrlY, endX, baseY)
    }

    val arcBaseColor = if (isDay) Color(0xFF473A18) else Color(0xFF213046)
    val arcGlowColor = if (isDay) Color(0xFFFFD54F) else Color(0xFF81D4FA)

    // Remaining track as clean subtle dashed horizon curve
    drawPath(
      path = fullArcPath,
      color = arcBaseColor.copy(alpha = 0.85f),
      style = Stroke(
        width = 2.6.dp.toPx(),
        cap = StrokeCap.Round,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()), 0f)
      )
    )

    // Evaluate celestial orb point along quadratic bezier curve
    val t = animatedPos.coerceIn(0f, 1f)
    val oneMinusT = 1f - t
    val sunX = (oneMinusT * oneMinusT * startX) + (2f * oneMinusT * t * midX) + (t * t * endX)
    val sunY = (oneMinusT * oneMinusT * baseY) + (2f * oneMinusT * t * ctrlY) + (t * t * baseY)

    // Exact traversed arc: daytime [0..t] (Sunrise -> Sun), nighttime [t..1] in reverse (Sunset -> Moon)
    if (isDay && t > 0.005f) {
      val subCtrlX = startX + t * (midX - startX)
      val subCtrlY = baseY + t * (ctrlY - baseY)
      val elapsedPath = Path().apply {
        moveTo(startX, baseY)
        quadraticTo(subCtrlX, subCtrlY, sunX, sunY)
      }
      val shimmerX = startX + (endX - startX) * arcSweep
      drawPath(
        path = elapsedPath,
        brush = Brush.horizontalGradient(
          colors = listOf(arcGlowColor.copy(alpha = 0.55f), arcGlowColor, arcGlowColor.copy(alpha = 0.78f)),
          startX = shimmerX - size.width * 0.35f,
          endX = shimmerX + size.width * 0.35f
        ),
        style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round)
      )
    } else if (!isDay && t < 0.995f) {
      val nightFrac = (1f - t).coerceIn(0f, 1f)
      val subCtrlX = endX + nightFrac * (midX - endX)
      val subCtrlY = baseY + nightFrac * (ctrlY - baseY)
      val elapsedNightPath = Path().apply {
        moveTo(endX, baseY)
        quadraticTo(subCtrlX, subCtrlY, sunX, sunY)
      }
      val shimmerX = endX + (startX - endX) * arcSweep
      drawPath(
        path = elapsedNightPath,
        brush = Brush.horizontalGradient(
          colors = listOf(arcGlowColor.copy(alpha = 0.55f), arcGlowColor, arcGlowColor.copy(alpha = 0.78f)),
          startX = shimmerX - size.width * 0.35f,
          endX = shimmerX + size.width * 0.35f
        ),
        style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round)
      )
    }

    // Sunrise & Sunset anchor markers (highlight active departure horizon)
    drawCircle(
      color = if (isDay) arcGlowColor.copy(alpha = 0.85f) else arcBaseColor,
      radius = 2.6.dp.toPx(),
      center = Offset(startX, baseY)
    )
    drawCircle(
      color = if (!isDay) arcGlowColor.copy(alpha = 0.85f) else arcBaseColor,
      radius = 2.6.dp.toPx(),
      center = Offset(endX, baseY)
    )

    // Twinkling stars in night sky mode
    if (!isDay) {
      val starPoints = listOf(
        Offset(size.width * 0.22f, size.height * 0.24f),
        Offset(size.width * 0.38f, size.height * 0.14f),
        Offset(size.width * 0.65f, size.height * 0.18f),
        Offset(size.width * 0.78f, size.height * 0.30f)
      )
      starPoints.forEachIndexed { idx, pt ->
        val twinkle = (0.35f + 0.55f * (0.5f + 0.5f * sin(raySpin * 2f + idx * 1.4f))).coerceIn(0.2f, 0.9f)
        drawCircle(
          color = Color(0xFFB3E5FC).copy(alpha = twinkle),
          radius = 1.5.dp.toPx(),
          center = pt
        )
      }
    }

    val haloColor = if (isDay) Color(0xFFFFD54F) else Color(0xFF81D4FA)
    val haloRadius = (15.dp.toPx() * haloPulse).coerceAtLeast(1f)
    drawCircle(
      brush = Brush.radialGradient(
        colors = listOf(haloColor.copy(alpha = 0.52f), Color.Transparent),
        center = Offset(sunX, sunY),
        radius = haloRadius
      ),
      radius = haloRadius,
      center = Offset(sunX, sunY)
    )

    if (isDay) {
      val innerR = 6.8.dp.toPx()
      val outerR = 9.8.dp.toPx()
      for (i in 0 until 8) {
        val a = raySpin + (i * PI.toFloat() / 4f)
        drawLine(
          color = haloColor.copy(alpha = 0.82f),
          start = Offset(sunX + cos(a) * innerR, sunY + sin(a) * innerR),
          end = Offset(sunX + cos(a) * outerR, sunY + sin(a) * outerR),
          strokeWidth = 1.4.dp.toPx(),
          cap = StrokeCap.Round
        )
      }
      drawCircle(
        color = haloColor,
        radius = 5.4.dp.toPx(),
        center = Offset(sunX, sunY)
      )
      drawCircle(
        color = Color(0xFFFFF8E1),
        radius = 2.6.dp.toPx(),
        center = Offset(sunX, sunY)
      )
    } else {
      // Crisp night crescent moon
      val moonR = 5.6.dp.toPx()
      drawCircle(
        color = haloColor,
        radius = moonR,
        center = Offset(sunX, sunY)
      )
      drawCircle(
        color = Color(0xFF0E1420),
        radius = moonR * 0.78f,
        center = Offset(sunX + moonR * 0.42f, sunY - moonR * 0.25f)
      )
    }
  }
}

// =======================
// 3. STEP COUNTER & DISTANCE MINI + EXPANDED (Inspired by Screenshot 2)
// =======================

@Composable
fun MiniStepsContent(stepsState: StepsState) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween
  ) {
    Row(
      modifier = Modifier.weight(1f),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      WindingStepPathCanvas(
        progress = stepsState.goalFraction,
        color = RealmeGreen,
        strokeWidth = 2.6.dp,
        modifier = Modifier.size(width = 34.dp, height = 18.dp)
      )
      Text(
        text = "${stepsState.steps} خطوة",
        color = TextPrimary,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1
      )
    }

    Text(
      text = String.format(Locale.US, "%.2f Km", stepsState.distanceKm),
      color = RealmeGreen,
      fontSize = 12.sp,
      fontWeight = FontWeight.ExtraBold
    )
  }
}

@Composable
private fun AnimatedMilestoneStar(
  unlocked: Boolean,
  modifier: Modifier = Modifier
) {
  var celebrateBounce by remember { mutableStateOf(false) }
  var prevUnlocked by remember { mutableStateOf(unlocked) }

  LaunchedEffect(unlocked) {
    if (unlocked && !prevUnlocked) {
      celebrateBounce = true
      delay(480)
      celebrateBounce = false
    }
    prevUnlocked = unlocked
  }

  val starScale by animateFloatAsState(
    targetValue = when {
      celebrateBounce -> 1.48f
      unlocked -> 1.12f
      else -> 0.92f
    },
    animationSpec = spring(
      dampingRatio = 0.36f,
      stiffness = Spring.StiffnessMediumLow
    ),
    label = "step_star_unlock_scale"
  )
  val starTint by animateColorAsState(
    targetValue = if (unlocked) RealmeGreen else Color(0xFF333B4A),
    animationSpec = tween(durationMillis = 320),
    label = "step_star_unlock_tint"
  )
  val haloAlpha by animateFloatAsState(
    targetValue = when {
      celebrateBounce -> 0.55f
      unlocked -> 0.20f
      else -> 0f
    },
    animationSpec = tween(durationMillis = 320),
    label = "step_star_halo"
  )

  Box(
    modifier = modifier.size(20.dp),
    contentAlignment = Alignment.Center
  ) {
    if (haloAlpha > 0.01f) {
      Box(
        modifier = Modifier
          .size(18.dp)
          .clip(CircleShape)
          .background(RealmeGreen.copy(alpha = haloAlpha))
      )
    }
    Icon(
      imageVector = Icons.Default.Star,
      contentDescription = if (unlocked) "نجمة مكتسبة" else "نجمة قادمة",
      tint = starTint,
      modifier = Modifier
        .size(15.dp)
        .graphicsLayer {
          scaleX = starScale
          scaleY = starScale
          rotationZ = if (celebrateBounce) 14f else 0f
        }
    )
  }
}

@Composable
fun ExpandedStepsView(
  stepsState: StepsState,
  onCycleGoal: () -> Unit,
  onTogglePause: () -> Unit,
  onResetToday: () -> Unit
) {
  val frac = stepsState.goalFraction
  val starsCount = when {
    frac >= 1f -> 4
    frac >= 0.75f -> 3
    frac >= 0.50f -> 2
    frac >= 0.25f -> 1
    else -> 0
  }

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("expanded_steps_view"),
    verticalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    // Top Header: Title + Original 4 Animated Milestone Stars (bounce + glow on unlock)
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        Icon(Icons.AutoMirrored.Filled.DirectionsRun, contentDescription = null, tint = RealmeGreen, modifier = Modifier.size(16.dp))
        Text("خطوات اليوم", color = RealmeGreen, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
      }

      Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for (i in 1..4) {
          AnimatedMilestoneStar(unlocked = i <= starsCount)
        }
      }
    }

    // Hero 3-column metrics + glowing winding S-path center graphic
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(vertical = 2.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      // Left: Steps + Duration
      Column(
        modifier = Modifier.weight(1f),
        horizontalAlignment = Alignment.CenterHorizontally
      ) {
        Icon(Icons.Default.Timer, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(15.dp))
        Text(
          text = "${stepsState.steps}",
          color = Color.White,
          fontSize = 19.sp,
          fontWeight = FontWeight.ExtraBold
        )
        Text(
          text = if (stepsState.activeSeconds > 0) stepsState.formatActiveDuration() else "الخطوات اليوم",
          color = TextMuted,
          fontSize = 10.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }

      // Center: Neon green winding step progress path
      WindingStepPathCanvas(
        progress = stepsState.goalFraction,
        color = RealmeGreen,
        strokeWidth = 5.5.dp,
        modifier = Modifier.size(width = 88.dp, height = 46.dp)
      )

      // Right: Distance + Calories + Goal
      Column(
        modifier = Modifier.weight(1f),
        horizontalAlignment = Alignment.CenterHorizontally
      ) {
        Icon(Icons.AutoMirrored.Filled.DirectionsRun, contentDescription = null, tint = RealmeGreen, modifier = Modifier.size(15.dp))
        Text(
          text = String.format(Locale.US, "%.2f Km", stepsState.distanceKm),
          color = Color.White,
          fontSize = 16.sp,
          fontWeight = FontWeight.ExtraBold,
          maxLines = 1
        )
        Text(
          text = "${stepsState.caloriesKcal} سعرة • هدف ${stepsState.dailyGoal}",
          color = TextMuted,
          fontSize = 10.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
    }

    if (!stepsState.hasHardwareSensor) {
      Text(
        text = "لا يتوفر مستشعر خطوات مدمج في هذا الجهاز",
        color = Color(0xFFFFB74D),
        fontSize = 10.sp
      )
    }

    // Bottom Controls: Change Goal, Primary Green Pill Reset/Status, Pause/Resume
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center
    ) {
      Box(
        modifier = Modifier
          .size(34.dp)
          .clip(CircleShape)
          .background(Color(0xFF1F242E))
          .clickable(onClick = onCycleGoal),
        contentAlignment = Alignment.Center
      ) {
        Icon(Icons.Default.Flag, contentDescription = "تغيير الهدف", tint = TextPrimary, modifier = Modifier.size(16.dp))
      }

      Spacer(modifier = Modifier.width(12.dp))

      Box(
        modifier = Modifier
          .clip(CircleShape)
          .background(RealmeGreen)
          .clickable(onClick = onResetToday)
          .padding(horizontal = 24.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
      ) {
        Text(
          text = "تصفير اليوم",
          color = Color.Black,
          fontSize = 12.sp,
          fontWeight = FontWeight.ExtraBold
        )
      }

      Spacer(modifier = Modifier.width(12.dp))

      Box(
        modifier = Modifier
          .size(34.dp)
          .clip(CircleShape)
          .background(Color(0xFF1F242E))
          .clickable(onClick = onTogglePause),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = if (stepsState.isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
          contentDescription = if (stepsState.isPaused) "استئناف العد" else "إيقاف مؤقت",
          tint = TextPrimary,
          modifier = Modifier.size(16.dp)
        )
      }
    }
  }
}

@Composable
fun WindingStepPathCanvas(
  progress: Float,
  color: Color,
  strokeWidth: Dp,
  modifier: Modifier = Modifier
) {
  val animFrac by animateFloatAsState(
    targetValue = progress.coerceIn(0f, 1f),
    animationSpec = tween(durationMillis = 550),
    label = "step_path_progress"
  )

  Canvas(modifier = modifier) {
    val pad = strokeWidth.toPx() * 1.4f
    val w = (size.width - pad * 2).coerceAtLeast(10f)
    val h = (size.height - pad * 2).coerceAtLeast(8f)
    val left = pad
    val top = pad
    val bottom = pad + h

    val fullPath = Path().apply {
      moveTo(left, bottom)
      lineTo(left, top + h * 0.25f)
      cubicTo(left, top, left + w * 0.33f, top, left + w * 0.33f, top + h * 0.35f)
      lineTo(left + w * 0.33f, bottom - h * 0.2f)
      cubicTo(left + w * 0.33f, bottom, left + w * 0.67f, bottom, left + w * 0.67f, bottom - h * 0.35f)
      lineTo(left + w * 0.67f, top + h * 0.25f)
      cubicTo(left + w * 0.67f, top, left + w, top, left + w, top + h * 0.4f)
      lineTo(left + w, bottom)
    }

    // Track path
    drawPath(
      path = fullPath,
      color = Color(0xFF282E3A),
      style = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    // Progress sub-path via PathMeasure
    val measure = PathMeasure()
    measure.setPath(fullPath, false)
    val activePath = Path()
    val stopDist = measure.length * animFrac.coerceAtLeast(0.06f)
    measure.getSegment(0f, stopDist, activePath, true)

    drawPath(
      path = activePath,
      color = color,
      style = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    // Start & end node dots
    val nodeR = (strokeWidth.toPx() * 0.85f).coerceAtLeast(2.5f)
    drawCircle(color = color, radius = nodeR, center = Offset(left, bottom))
    drawCircle(
      color = if (animFrac >= 0.99f) color else Color(0xFF3E4759),
      radius = nodeR,
      center = Offset(left + w, bottom)
    )
  }
}

// =======================
// 4. EXTRA REAL FEATURES: COMPASS + POMODORO FOCUS
// =======================

@Composable
fun MiniCompassContent(compass: CompassState, accentColor: Color) {
  val qiblaGreen = Color(0xFF10B981)
  val qiblaGold = Color(0xFFFBBF24)
  val tint = if (compass.isFacingQibla) qiblaGreen else accentColor
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.weight(1f)
    ) {
      Box(
        modifier = Modifier
          .size(28.dp)
          .clip(CircleShape)
          .background(tint.copy(alpha = 0.22f)),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = if (compass.isFacingQibla) Icons.Default.Mosque else Icons.Default.Explore,
          contentDescription = "البوصلة والقبلة",
          tint = tint,
          modifier = Modifier.size(16.dp)
        )
      }
      Text(
        text = if (compass.isFacingQibla) "متجه للقبلة ✓" else "${compass.directionAr} • قبلة ${compass.qiblaBearingDeg.toInt()}°",
        color = if (compass.isFacingQibla) qiblaGreen else TextPrimary,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
    }

    Box(
      modifier = Modifier
        .clip(RoundedCornerShape(8.dp))
        .background((if (compass.isFacingQibla) qiblaGreen else qiblaGold).copy(alpha = 0.16f))
        .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
      Text(
        text = "${compass.azimuthDeg.toInt()}°",
        color = if (compass.isFacingQibla) qiblaGreen else qiblaGold,
        fontSize = 12.sp,
        fontWeight = FontWeight.ExtraBold
      )
    }
  }
}

@Composable
fun ExpandedCompassView(
  compass: CompassState,
  accentColor: Color,
  onStopCompass: () -> Unit
) {
  val qiblaGreen = Color(0xFF10B981)
  val qiblaGold = Color(0xFFFBBF24)
  val diffToQibla = PrayerTimesCalculator.shortestAngularDiffDeg(compass.qiblaBearingDeg, compass.azimuthDeg)
  val absDiff = abs(diffToQibla).roundToInt()

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween
  ) {
    Row(
      modifier = Modifier.weight(1f),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Canvas(modifier = Modifier.size(66.dp)) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = size.minDimension / 2f - 4f
        drawCircle(
          color = if (compass.isFacingQibla) qiblaGreen.copy(alpha = 0.55f) else Color(0xFF1E2532),
          radius = radius,
          style = Stroke(width = 3.dp.toPx())
        )
        // Magnetic North needle
        val northRad = Math.toRadians((-compass.azimuthDeg).toDouble() - 90.0)
        val northX = center.x + (cos(northRad) * (radius - 7f)).toFloat()
        val northY = center.y + (sin(northRad) * (radius - 7f)).toFloat()
        val southX = center.x - (cos(northRad) * (radius * 0.42f)).toFloat()
        val southY = center.y - (sin(northRad) * (radius * 0.42f)).toFloat()
        drawLine(color = Color(0xFFFF453A), start = center, end = Offset(northX, northY), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
        drawLine(color = TextSecondary, start = center, end = Offset(southX, southY), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)

        // Kaaba Qibla indicator needle (relative to phone heading)
        val qiblaRelRad = Math.toRadians((compass.qiblaBearingDeg - compass.azimuthDeg).toDouble() - 90.0)
        val qx = center.x + (cos(qiblaRelRad) * (radius - 4f)).toFloat()
        val qy = center.y + (sin(qiblaRelRad) * (radius - 4f)).toFloat()
        val qColor = if (compass.isFacingQibla) qiblaGreen else qiblaGold
        drawLine(color = qColor, start = center, end = Offset(qx, qy), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(color = qColor, radius = 4.5.dp.toPx(), center = Offset(qx, qy))
        drawCircle(color = Color.White, radius = 3.5.dp.toPx(), center = center)
      }

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp)
      ) {
        Text(
          text = if (compass.hasSensor) "${compass.azimuthDeg.toInt()}° ${compass.directionAr}" else "غير مدعوم",
          color = TextPrimary,
          fontSize = 18.sp,
          fontWeight = FontWeight.ExtraBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        Text(
          text = if (!compass.hasSensor) {
            "زاوية القبلة: ${compass.qiblaBearingDeg.toInt()}°"
          } else if (compass.isFacingQibla) {
            "متجه نحو القبلة ✓ (${compass.qiblaBearingDeg.toInt()}°)"
          } else {
            val turnDir = if (diffToQibla > 0f) "يميناً" else "يساراً"
            "القبلة ${compass.qiblaBearingDeg.toInt()}° • أدر $turnDir $absDiff°"
          },
          color = if (compass.isFacingQibla) qiblaGreen else qiblaGold,
          fontSize = 11.5.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        Text(
          text = if (compass.hasSensor) "الأحمر: الشمال • الذهبي: القبلة" else "لا يتوفر مستشعر بوصلة",
          color = TextSecondary,
          fontSize = 10.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
    }

    Spacer(modifier = Modifier.width(8.dp))

    Box(
      modifier = Modifier
        .clip(CircleShape)
        .background(Color(0xFF2C2F38))
        .clickable(onClick = onStopCompass)
        .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
      Text("إغلاق", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
  }
}

@Composable
fun MiniFocusContent(focus: FocusState) {
  val color = if (focus.isBreak) Color(0xFF00E5FF) else Color(0xFFFF6E6E)
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Box(
        modifier = Modifier
          .size(28.dp)
          .clip(CircleShape)
          .background(color.copy(alpha = 0.2f)),
        contentAlignment = Alignment.Center
      ) {
        Icon(Icons.Default.CenterFocusStrong, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
      }
      Text(
        text = if (focus.isBreak) "استراحة تركيز" else "جلسة تركيز",
        color = TextPrimary,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold
      )
    }
    Text(
      text = focus.formatRemaining(),
      color = color,
      fontSize = 13.sp,
      fontWeight = FontWeight.ExtraBold
    )
  }
}

@Composable
fun ExpandedFocusView(
  focus: FocusState,
  onTogglePause: () -> Unit,
  onStartFocus: (Int, Boolean) -> Unit,
  onCancel: () -> Unit
) {
  val color = if (focus.isBreak) Color(0xFF00E5FF) else Color(0xFFFF6E6E)
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 4.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Row(
        modifier = Modifier.weight(1f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Box(
          modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = 0.2f)),
          contentAlignment = Alignment.Center
        ) {
          Icon(Icons.Default.CenterFocusStrong, contentDescription = null, tint = color, modifier = Modifier.size(24.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = when {
              !focus.isActive -> "مؤقت التركيز (Pomodoro)"
              focus.isBreak -> "وقت الاستراحة"
              else -> "جلسة التركيز العميق"
            },
            color = TextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          Text(
            text = if (focus.isActive) "ركّز على مهامك بدون تشتيت" else "ابدأ جلسة 25 دقيقة أو استراحة",
            color = TextSecondary,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }

      if (focus.isActive) {
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = focus.formatRemaining(),
          color = color,
          fontSize = 22.sp,
          fontWeight = FontWeight.ExtraBold
        )
      }
    }

    if (focus.isActive) {
      val frac = if (focus.totalSeconds > 0) (focus.remainingSeconds.toFloat() / focus.totalSeconds).coerceIn(0f, 1f) else 0f
      LinearProgressIndicator(
        progress = { frac },
        modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
        color = color,
        trackColor = Color(0xFF222834)
      )
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        Box(
          modifier = Modifier
            .clip(CircleShape)
            .background(color)
            .clickable(onClick = onTogglePause)
            .padding(horizontal = 24.dp, vertical = 8.dp)
        ) {
          Text(if (focus.isRunning) "إيقاف مؤقت" else "استئناف", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Box(
          modifier = Modifier
            .clip(CircleShape)
            .background(Color(0xFF2C2F38))
            .clickable(onClick = onCancel)
            .padding(horizontal = 24.dp, vertical = 8.dp)
        ) {
          Text("إنهاء", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
      }
    } else {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(Triple(25, false, "25د تركيز"), Triple(50, false, "50د عميق"), Triple(5, true, "5د راحة")).forEach { (m, brk, lbl) ->
          Box(
            modifier = Modifier
              .weight(1f)
              .clip(RoundedCornerShape(12.dp))
              .background(Color(0xFF1F242E))
              .clickable { onStartFocus(m, brk) }
              .padding(vertical = 10.dp),
            contentAlignment = Alignment.Center
          ) {
            Text(lbl, color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold)
          }
        }
      }
    }
  }
}

// =======================
// 5. DELIVERY ORDERS TRACKING (MINI + EXPANDED)
// =======================

@Composable
fun MiniDeliveryContent(delivery: DeliveryState) {
  val deliveryTint = Color(0xFFFF9F0A)
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween
  ) {
    Row(
      modifier = Modifier.weight(1f),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Box(
        modifier = Modifier
          .size(28.dp)
          .clip(CircleShape)
          .background(deliveryTint.copy(alpha = 0.22f)),
        contentAlignment = Alignment.Center
      ) {
        Icon(Icons.Default.DeliveryDining, contentDescription = null, tint = deliveryTint, modifier = Modifier.size(16.dp))
      }
      MarqueeFadingText(
        text = delivery.statusTitle.ifBlank { delivery.appName },
        color = TextPrimary,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold
      )
    }

    if (delivery.etaText.isNotBlank() || delivery.progressPct in 0..100) {
      Spacer(modifier = Modifier.width(6.dp))
      Box(
        modifier = Modifier
          .clip(RoundedCornerShape(8.dp))
          .background(deliveryTint.copy(alpha = 0.20f))
          .padding(horizontal = 7.dp, vertical = 2.dp)
      ) {
        Text(
          text = delivery.etaText.ifBlank { "${delivery.progressPct}%" },
          color = deliveryTint,
          fontSize = 10.sp,
          fontWeight = FontWeight.ExtraBold,
          maxLines = 1
        )
      }
    }
  }
}

@Composable
fun ExpandedDeliveryView(
  delivery: DeliveryState,
  onOpenApp: () -> Unit,
  onDismiss: () -> Unit
) {
  val deliveryTint = Color(0xFFFF9F0A)
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("expanded_delivery_view")
      .padding(vertical = 4.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Row(
        modifier = Modifier.weight(1f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Box(
          modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(deliveryTint.copy(alpha = 0.20f))
            .border(1.2.dp, deliveryTint.copy(alpha = 0.6f), CircleShape),
          contentAlignment = Alignment.Center
        ) {
          Icon(Icons.Default.DeliveryDining, contentDescription = null, tint = deliveryTint, modifier = Modifier.size(24.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = delivery.appName.ifBlank { "طلب توصيل" },
            color = deliveryTint,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
          )
          MarqueeFadingText(
            text = delivery.statusTitle.ifBlank { "تتبع الطلب مباشر" },
            color = TextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.ExtraBold
          )
          if (delivery.detailText.isNotBlank()) {
            Text(
              text = delivery.detailText,
              color = TextSecondary,
              fontSize = 11.sp,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis
            )
          }
        }
      }

      if (delivery.etaText.isNotBlank()) {
        Box(
          modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(deliveryTint.copy(alpha = 0.18f))
            .padding(horizontal = 9.dp, vertical = 5.dp)
        ) {
          Text(
            text = delivery.etaText,
            color = deliveryTint,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold
          )
        }
      }
    }

    if (delivery.progressPct in 0..100) {
      LinearProgressIndicator(
        progress = { (delivery.progressPct / 100f).coerceIn(0f, 1f) },
        modifier = Modifier
          .fillMaxWidth()
          .height(6.dp)
          .clip(CircleShape),
        color = deliveryTint,
        trackColor = Color(0xFF222834)
      )
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      if (delivery.packageName.isNotBlank()) {
        Box(
          modifier = Modifier
            .weight(1f)
            .clip(CircleShape)
            .background(deliveryTint)
            .clickable(onClick = onOpenApp)
            .padding(vertical = 8.dp),
          contentAlignment = Alignment.Center
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
          ) {
            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = Color.Black, modifier = Modifier.size(14.dp))
            Text("فتح التطبيق", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
          }
        }
      }

      Box(
        modifier = Modifier
          .weight(1f)
          .clip(CircleShape)
          .background(Color(0xFF2C2F38))
          .clickable(onClick = onDismiss)
          .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
      ) {
        Text("إخفاء", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
      }
    }
  }
}

// =======================
// 6. LIVE FOOTBALL MATCH RESULTS (MINI + EXPANDED)
// =======================

@Composable
fun TeamCrestBadge(
  logoUrl: String,
  teamName: String,
  abbrev: String,
  accentColor: Color,
  size: Dp,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val density = LocalDensity.current
  val targetPx = remember(size, density) { with(density) { size.roundToPx().coerceAtLeast(32) } }
  val monogram = remember(abbrev, teamName) {
    abbrev.ifBlank { teamName.trim().take(2) }.take(3).uppercase(Locale.US)
  }

  Box(
    modifier = modifier
      .size(size)
      .clip(CircleShape)
      .background(Color.White.copy(alpha = 0.09f))
      .border(1.dp, accentColor.copy(alpha = 0.40f), CircleShape),
    contentAlignment = Alignment.Center
  ) {
    if (logoUrl.isNotBlank()) {
      val imageRequest = remember(logoUrl, targetPx, context) {
        ImageRequest.Builder(context)
          .data(logoUrl)
          .size(targetPx)
          .crossfade(false)
          .build()
      }
      val painter = rememberAsyncImagePainter(model = imageRequest)
      Image(
        painter = painter,
        contentDescription = teamName,
        contentScale = ContentScale.Fit,
        modifier = Modifier
          .size(size - 6.dp)
          .clip(CircleShape)
      )
      if (painter.state !is AsyncImagePainter.State.Success) {
        Text(
          text = monogram,
          color = accentColor,
          fontSize = (size.value * 0.28f).coerceIn(8f, 13f).sp,
          fontWeight = FontWeight.ExtraBold,
          maxLines = 1
        )
      }
    } else {
      Text(
        text = monogram,
        color = accentColor,
        fontSize = (size.value * 0.28f).coerceIn(8f, 13f).sp,
        fontWeight = FontWeight.ExtraBold,
        maxLines = 1
      )
    }
  }
}

internal fun scopeEventToMatch(
  activeEvent: FootballMatchEvent?,
  matchId: String?
): FootballMatchEvent? {
  if (activeEvent == null) return null
  if (matchId.isNullOrBlank()) return activeEvent
  return activeEvent.takeIf { it.matchId == matchId }
}

internal fun resolveExpandedGoalFxCenterXFraction(
  scoringSide: FootballScoringSide?,
  isRtl: Boolean
): Float = when (scoringSide) {
  FootballScoringSide.HOME -> if (isRtl) 0.78f else 0.22f
  FootballScoringSide.AWAY -> if (isRtl) 0.22f else 0.78f
  FootballScoringSide.BOTH, null -> 0.50f
}

internal fun resolveMiniGoalFxCenterXFraction(
  scoringSide: FootballScoringSide?,
  isRtl: Boolean
): Float = when (scoringSide) {
  FootballScoringSide.HOME -> if (isRtl) 0.90f else 0.10f
  FootballScoringSide.AWAY -> if (isRtl) 0.64f else 0.36f
  FootballScoringSide.BOTH, null -> 0.50f
}

internal fun clampCanvasParticleOffset(
  x: Float,
  y: Float,
  width: Float,
  height: Float,
  padX: Float = 6f,
  padY: Float = 6f
): Offset? {
  if (width <= padX * 2f || height <= padY * 2f) return null
  return Offset(
    x = x.coerceIn(padX, width - padX),
    y = y.coerceIn(padY, height - padY)
  )
}

@Composable
fun MiniFootballContent(footballState: FootballState) {
  val match = footballState.currentMatch
  val scopedEvent = scopeEventToMatch(footballState.activeEvent, match?.id)
  val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
  val liveColor = Color(0xFFFF453A)
  val goalGold = Color(0xFFFFD60A)
  val halftimeCyan = Color(0xFF38BDF8)
  val stoppedAmber = Color(0xFFFF9F0A)
  val pitchGreen = RealmeGreen

  val animTransition = rememberInfiniteTransition(label = "mini_football_fx")
  val fxProgressState = animTransition.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Restart),
    label = "mini_fx_progress"
  )
  val pulseAlphaState = animTransition.animateFloat(
    initialValue = 0.45f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
    label = "mini_pulse_alpha"
  )

  val eventType = scopedEvent?.type
  val phase = match?.matchPhase ?: FootballMatchPhase.SCHEDULED
  val isGoalBanner = eventType == FootballEventType.GOAL
  val isGoalDisallowedBanner = eventType == FootballEventType.GOAL_DISALLOWED
  val isKickoffSoonFx = eventType == FootballEventType.KICKOFF_SOON || eventType == FootballEventType.KICKOFF || match?.isPreMatchSoon == true
  val isStoppedFx = eventType == FootballEventType.STOPPED || phase == FootballMatchPhase.STOPPED
  val isHalftimeFx = eventType == FootballEventType.HALFTIME || phase == FootballMatchPhase.HALFTIME
  val isFinishedFx = eventType == FootballEventType.FULL_TIME || phase == FootballMatchPhase.FINISHED

  val homeScoredFx = isGoalBanner &&
    (scopedEvent?.scoringSide == FootballScoringSide.HOME || scopedEvent?.scoringSide == FootballScoringSide.BOTH || scopedEvent?.scoringSide == null)
  val awayScoredFx = isGoalBanner &&
    (scopedEvent?.scoringSide == FootballScoringSide.AWAY || scopedEvent?.scoringSide == FootballScoringSide.BOTH || scopedEvent?.scoringSide == null)
  val homeAffectedDisallowed = isGoalDisallowedBanner &&
    (scopedEvent?.scoringSide == FootballScoringSide.HOME || scopedEvent?.scoringSide == FootballScoringSide.BOTH)
  val awayAffectedDisallowed = isGoalDisallowedBanner &&
    (scopedEvent?.scoringSide == FootballScoringSide.AWAY || scopedEvent?.scoringSide == FootballScoringSide.BOTH)

  val homeGoalBounce by animateFloatAsState(
    targetValue = when {
      homeScoredFx -> 1.18f
      homeAffectedDisallowed -> 0.88f
      else -> 1f
    },
    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
    label = "mini_home_bounce"
  )
  val awayGoalBounce by animateFloatAsState(
    targetValue = when {
      awayScoredFx -> 1.18f
      awayAffectedDisallowed -> 0.88f
      else -> 1f
    },
    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
    label = "mini_away_bounce"
  )

  Box(modifier = Modifier.fillMaxWidth()) {
    // Background celebratory / VAR / phase FX canvas
    if (isGoalBanner || isGoalDisallowedBanner || isFinishedFx || isStoppedFx || isHalftimeFx || isKickoffSoonFx) {
      Canvas(
        modifier = Modifier
          .fillMaxWidth()
          .height(28.dp)
          .align(Alignment.Center)
      ) {
        if (size.width <= 12f || size.height <= 8f) return@Canvas
        val fxProgress = fxProgressState.value
        val pulseAlpha = pulseAlphaState.value
        when {
          isGoalBanner -> {
            // Radial golden-green goal celebration sparks centered strictly on scoring team crest
            val centerXFrac = resolveMiniGoalFxCenterXFraction(scopedEvent?.scoringSide, isRtl)
            val center = Offset(size.width * centerXFrac, size.height * 0.5f)
            val maxR = (size.width * 0.34f * fxProgress).coerceAtLeast(0f)
            drawCircle(
              color = goalGold.copy(alpha = (1f - fxProgress) * 0.38f),
              radius = maxR,
              center = center,
              style = Stroke(width = 2.dp.toPx())
            )
            for (i in 0 until 7) {
              val angle = (i * 51.4f + fxProgress * 90f) * (PI / 180.0)
              val dist = (6f + fxProgress * 30f)
              val sx = center.x + (cos(angle) * dist).toFloat()
              val sy = center.y + (sin(angle) * dist * 0.45f).toFloat()
              clampCanvasParticleOffset(sx, sy, size.width, size.height, padX = 4f, padY = 2f)?.let { pt ->
                drawCircle(
                  color = (if (i % 2 == 0) goalGold else pitchGreen).copy(alpha = (1f - fxProgress) * 0.88f),
                  radius = 2.dp.toPx(),
                  center = pt
                )
              }
            }
          }
          isGoalDisallowedBanner -> {
            // VAR crimson review scan sweep + contracting cancel ring on disallowed team side
            val centerXFrac = resolveMiniGoalFxCenterXFraction(scopedEvent?.scoringSide, isRtl)
            drawRect(color = liveColor.copy(alpha = pulseAlpha * 0.16f))
            val scanX = fxProgress * size.width
            drawLine(
              color = liveColor.copy(alpha = 0.78f),
              start = Offset(scanX, 0f),
              end = Offset(scanX, size.height),
              strokeWidth = 2.dp.toPx()
            )
            val contractR = ((1f - fxProgress) * size.height * 0.6f).coerceAtLeast(2f)
            drawCircle(
              color = liveColor.copy(alpha = (1f - fxProgress) * 0.55f),
              radius = contractR,
              center = Offset(size.width * centerXFrac, size.height * 0.5f),
              style = Stroke(width = 1.6.dp.toPx())
            )
          }
          isKickoffSoonFx -> {
            drawRect(
              color = stoppedAmber.copy(alpha = pulseAlpha * 0.14f)
            )
          }
          isFinishedFx -> {
            // Sweeping gold full-time shimmer
            val beamX = (fxProgress * 1.4f - 0.2f) * size.width
            drawRect(
              brush = Brush.horizontalGradient(
                colors = listOf(Color.Transparent, goalGold.copy(alpha = 0.20f), Color.Transparent),
                startX = beamX - 40f,
                endX = beamX + 40f
              )
            )
          }
          isStoppedFx -> {
            drawRect(
              color = stoppedAmber.copy(alpha = pulseAlpha * 0.14f)
            )
          }
          isHalftimeFx -> {
            val waveOffset = fxProgress * 2f * PI.toFloat()
            val yWave = size.height - 2.dp.toPx() + sin(waveOffset) * 1.5f
            drawLine(
              color = halftimeCyan.copy(alpha = 0.45f),
              start = Offset(0f, yWave),
              end = Offset(size.width, yWave),
              strokeWidth = 1.5.dp.toPx()
            )
          }
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      if (match != null) {
        Row(
          modifier = Modifier.weight(1f),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
          TeamCrestBadge(
            logoUrl = match.homeLogoUrl,
            teamName = match.homeTeam,
            abbrev = match.homeAbbrev,
            accentColor = when {
              homeAffectedDisallowed -> liveColor
              homeScoredFx -> goalGold
              else -> pitchGreen
            },
            size = 22.dp,
            modifier = Modifier.graphicsLayer {
              scaleX = homeGoalBounce
              scaleY = homeGoalBounce
              translationX = if (homeAffectedDisallowed) sin(fxProgressState.value * 8f * PI).toFloat() * 3.5f else 0f
            }
          )
          // Render scores in explicit Row order so homeScore always stays next to home crest in both RTL & LTR
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
          ) {
            AnimatedContent(
              targetState = match.homeScore,
              transitionSpec = {
                (slideInVertically { if (homeAffectedDisallowed) it else -it } + fadeIn() + scaleIn(initialScale = 0.85f))
                  .togetherWith(slideOutVertically { if (homeAffectedDisallowed) -it else it } + fadeOut())
              },
              label = "mini_home_score_pop"
            ) { score ->
              Text(
                text = "$score",
                color = when {
                  homeAffectedDisallowed -> liveColor
                  homeScoredFx -> goalGold
                  else -> Color.White
                },
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
              )
            }
            Text(
              text = "-",
              color = TextMuted,
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
              maxLines = 1
            )
            AnimatedContent(
              targetState = match.awayScore,
              transitionSpec = {
                (slideInVertically { if (awayAffectedDisallowed) it else -it } + fadeIn() + scaleIn(initialScale = 0.85f))
                  .togetherWith(slideOutVertically { if (awayAffectedDisallowed) -it else it } + fadeOut())
              },
              label = "mini_away_score_pop"
            ) { score ->
              Text(
                text = "$score",
                color = when {
                  awayAffectedDisallowed -> liveColor
                  awayScoredFx -> goalGold
                  else -> Color.White
                },
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
              )
            }
          }
          TeamCrestBadge(
            logoUrl = match.awayLogoUrl,
            teamName = match.awayTeam,
            abbrev = match.awayAbbrev,
            accentColor = when {
              awayAffectedDisallowed -> liveColor
              awayScoredFx -> goalGold
              else -> Color(0xFF64D2FF)
            },
            size = 22.dp,
            modifier = Modifier.graphicsLayer {
              scaleX = awayGoalBounce
              scaleY = awayGoalBounce
              translationX = if (awayAffectedDisallowed) sin(fxProgressState.value * 8f * PI).toFloat() * 3.5f else 0f
            }
          )
          MarqueeFadingText(
            text = when {
              isGoalDisallowedBanner && scopedEvent != null -> "✖ VAR إلغاء هدف! ${scopedEvent.subtitleAr}"
              isGoalBanner && scopedEvent != null -> "⚽ هدف! ${scopedEvent.subtitleAr}"
              isKickoffSoonFx && scopedEvent != null -> "⏰ ${scopedEvent.titleAr} • ${match.homeTeam} × ${match.awayTeam}"
              else -> "${match.homeTeam} × ${match.awayTeam}"
            },
            color = when {
              isGoalDisallowedBanner -> liveColor
              isGoalBanner -> goalGold
              isKickoffSoonFx -> stoppedAmber
              else -> TextSecondary
            },
            fontSize = 10.5.sp,
            fontWeight = if (isGoalBanner || isGoalDisallowedBanner || isKickoffSoonFx) FontWeight.ExtraBold else FontWeight.SemiBold,
            modifier = Modifier.weight(1f)
          )
        }
        Spacer(modifier = Modifier.width(6.dp))

        val pillPulseColor = when {
          isGoalDisallowedBanner -> liveColor
          isKickoffSoonFx || isStoppedFx -> stoppedAmber
          else -> null
        }
        val staticPillBg = when {
          isGoalDisallowedBanner -> Color.Transparent
          isGoalBanner -> goalGold.copy(alpha = 0.24f)
          isKickoffSoonFx -> Color.Transparent
          isStoppedFx -> Color.Transparent
          isHalftimeFx -> halftimeCyan.copy(alpha = 0.20f)
          isFinishedFx -> goalGold.copy(alpha = 0.16f)
          phase == FootballMatchPhase.LIVE_PLAY -> liveColor.copy(alpha = 0.22f)
          else -> pitchGreen.copy(alpha = 0.18f)
        }
        val pillTextColor = when {
          isGoalDisallowedBanner -> liveColor
          isGoalBanner -> goalGold
          isKickoffSoonFx -> stoppedAmber
          isStoppedFx -> stoppedAmber
          isHalftimeFx -> halftimeCyan
          isFinishedFx -> goalGold
          phase == FootballMatchPhase.LIVE_PLAY -> liveColor
          else -> pitchGreen
        }
        val pillLabel = when {
          isGoalDisallowedBanner -> "VAR إلغاء"
          isGoalBanner -> "⚽ هدف"
          isKickoffSoonFx -> "⏰ قريباً"
          isStoppedFx -> "⚠ ${match.minuteOrStatus}"
          isHalftimeFx -> "☕ استراحة"
          isFinishedFx -> "🏁 ${match.minuteOrStatus}"
          phase == FootballMatchPhase.LIVE_PLAY -> "● ${match.formattedLiveTime()}"
          else -> match.minuteOrStatus
        }

        Box(
          modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(staticPillBg)
            .drawBehind {
              if (pillPulseColor != null) {
                val mult = if (isGoalDisallowedBanner) 0.24f else 0.22f
                drawRect(color = pillPulseColor.copy(alpha = mult * pulseAlphaState.value))
              }
            }
            .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
          Text(
            text = pillLabel,
            color = pillTextColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1
          )
        }
      } else {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Icon(Icons.Default.SportsSoccer, contentDescription = null, tint = pitchGreen, modifier = Modifier.size(16.dp))
          Text(
            text = when {
              footballState.isLoading -> "جارٍ جلب نتائج المباريات..."
              !footballState.errorMessage.isNullOrBlank() -> footballState.errorMessage
              else -> footballState.leagueNameAr
            },
            color = TextPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }
    }
  }
}

@Composable
fun ExpandedFootballView(
  footballState: FootballState,
  onPrevMatch: () -> Unit,
  onNextMatch: () -> Unit,
  onRefresh: () -> Unit,
  onSelectLeague: (String) -> Unit = {},
  horizontalControlTracker: HorizontalControlGestureTracker? = null
) {
  val match = footballState.currentMatch
  val scopedEvent = scopeEventToMatch(footballState.activeEvent, match?.id)
  val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
  var showLeaguePicker by remember { mutableStateOf(false) }
  val pitchGreen = RealmeGreen
  val liveColor = Color(0xFFFF453A)
  val goalGold = Color(0xFFFFD60A)
  val halftimeCyan = Color(0xFF38BDF8)
  val stoppedAmber = Color(0xFFFF9F0A)

  val infiniteFx = rememberInfiniteTransition(label = "expanded_football_fx")
  val livePulseState = infiniteFx.animateFloat(
    initialValue = 0.35f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
    label = "live_dot_alpha"
  )
  val fxCycleState = infiniteFx.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart),
    label = "expanded_fx_cycle"
  )

  val eventType = scopedEvent?.type
  val phase = match?.matchPhase ?: FootballMatchPhase.SCHEDULED
  val isGoal = eventType == FootballEventType.GOAL
  val isGoalDisallowed = eventType == FootballEventType.GOAL_DISALLOWED
  val isStopped = eventType == FootballEventType.STOPPED || phase == FootballMatchPhase.STOPPED
  val isHalftime = eventType == FootballEventType.HALFTIME || phase == FootballMatchPhase.HALFTIME
  val isFinished = eventType == FootballEventType.FULL_TIME || phase == FootballMatchPhase.FINISHED

  val homeScored = isGoal &&
    (scopedEvent?.scoringSide == FootballScoringSide.HOME || scopedEvent?.scoringSide == FootballScoringSide.BOTH || scopedEvent?.scoringSide == null)
  val awayScored = isGoal &&
    (scopedEvent?.scoringSide == FootballScoringSide.AWAY || scopedEvent?.scoringSide == FootballScoringSide.BOTH || scopedEvent?.scoringSide == null)
  val homeDisallowed = isGoalDisallowed &&
    (scopedEvent?.scoringSide == FootballScoringSide.HOME || scopedEvent?.scoringSide == FootballScoringSide.BOTH)
  val awayDisallowed = isGoalDisallowed &&
    (scopedEvent?.scoringSide == FootballScoringSide.AWAY || scopedEvent?.scoringSide == FootballScoringSide.BOTH)

  val homeScale by animateFloatAsState(
    targetValue = when {
      homeScored -> 1.18f
      homeDisallowed -> 0.88f
      else -> 1f
    },
    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
    label = "exp_home_goal_scale"
  )
  val awayScale by animateFloatAsState(
    targetValue = when {
      awayScored -> 1.18f
      awayDisallowed -> 0.88f
      else -> 1f
    },
    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
    label = "exp_away_goal_scale"
  )

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("expanded_football_view")
      .padding(vertical = 2.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    // Top bar: Interactive League Switcher Pill + Live/Match count + Refresh button
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Row(
        modifier = Modifier.weight(1f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        Row(
          modifier = Modifier
            .testTag("football_league_switcher_pill")
            .clip(RoundedCornerShape(10.dp))
            .background(if (showLeaguePicker) pitchGreen.copy(alpha = 0.22f) else pitchGreen.copy(alpha = 0.12f))
            .border(
              width = 1.dp,
              color = if (showLeaguePicker) pitchGreen else pitchGreen.copy(alpha = 0.40f),
              shape = RoundedCornerShape(10.dp)
            )
            .clickable { showLeaguePicker = !showLeaguePicker }
            .padding(horizontal = 8.dp, vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          Icon(Icons.Default.SportsSoccer, contentDescription = null, tint = pitchGreen, modifier = Modifier.size(14.dp))
          Text(
            text = footballState.leagueNameAr,
            color = pitchGreen,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          Icon(
            imageVector = if (showLeaguePicker) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
            contentDescription = "تبديل البطولة",
            tint = pitchGreen,
            modifier = Modifier.size(15.dp)
          )
        }
        if (footballState.matches.size > 1) {
          Text(
            text = "(${footballState.selectedIndex + 1}/${footballState.matches.size})",
            color = TextMuted,
            fontSize = 10.sp,
            maxLines = 1
          )
        }
      }
      Spacer(modifier = Modifier.width(6.dp))

      Box(
        modifier = Modifier
          .size(30.dp)
          .clip(CircleShape)
          .background(Color.White.copy(alpha = 0.10f))
          .clickable(onClick = onRefresh),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = Icons.Default.Refresh,
          contentDescription = "تحديث المباريات",
          tint = TextPrimary,
          modifier = Modifier.size(16.dp)
        )
      }
    }

    // Expandable quick league & tournament switcher row
    AnimatedVisibility(
      visible = showLeaguePicker,
      enter = fadeIn(tween(180)) + expandVertically(tween(200)),
      exit = fadeOut(tween(140)) + shrinkVertically(tween(160))
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .testTag("football_league_picker_row")
          .protectHorizontalControlGesture(horizontalControlTracker, enabled = showLeaguePicker)
          .horizontalScroll(rememberScrollState())
          .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        FootballLeague.entries.forEach { league ->
          val isSelected = footballState.leagueCode == league.code
          Box(
            modifier = Modifier
              .clip(RoundedCornerShape(9.dp))
              .background(if (isSelected) pitchGreen.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.08f))
              .border(
                width = 1.dp,
                color = if (isSelected) pitchGreen else Color.White.copy(alpha = 0.14f),
                shape = RoundedCornerShape(9.dp)
              )
              .clickable {
                showLeaguePicker = false
                if (!isSelected) {
                  onSelectLeague(league.code)
                }
              }
              .padding(horizontal = 10.dp, vertical = 5.dp)
          ) {
            Text(
              text = league.labelAr,
              color = if (isSelected) pitchGreen else TextPrimary,
              fontSize = 10.5.sp,
              fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
              maxLines = 1
            )
          }
        }
      }
    }

    // Event Alert / Celebration / VAR Disallowed Banner
    AnimatedVisibility(
      visible = scopedEvent != null,
      enter = fadeIn(tween(220)) + expandVertically() + scaleIn(initialScale = 0.92f),
      exit = fadeOut(tween(180)) + shrinkVertically() + scaleOut(targetScale = 0.94f)
    ) {
      scopedEvent?.let { ev ->
        val (bannerAccent, bannerIcon) = when (ev.type) {
          FootballEventType.GOAL -> goalGold to Icons.Default.SportsSoccer
          FootballEventType.GOAL_DISALLOWED -> liveColor to Icons.Default.Cancel
          FootballEventType.FULL_TIME -> goalGold to Icons.Default.EmojiEvents
          FootballEventType.STOPPED -> stoppedAmber to Icons.Default.Warning
          FootballEventType.HALFTIME -> halftimeCyan to Icons.Default.FreeBreakfast
          FootballEventType.KICKOFF_SOON -> stoppedAmber to Icons.Default.Alarm
          FootballEventType.KICKOFF -> liveColor to Icons.Default.SportsSoccer
        }
        val isBannerPulsing = ev.type == FootballEventType.STOPPED || ev.type == FootballEventType.GOAL_DISALLOWED
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .testTag("football_event_banner")
            .clip(RoundedCornerShape(12.dp))
            .background(if (isBannerPulsing) Color.Transparent else bannerAccent.copy(alpha = 0.18f))
            .drawBehind {
              if (isBannerPulsing) {
                drawRect(color = bannerAccent.copy(alpha = 0.18f * livePulseState.value + 0.08f))
              }
            }
            .border(1.dp, bannerAccent.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Icon(
              imageVector = bannerIcon,
              contentDescription = ev.titleAr,
              tint = bannerAccent,
              modifier = Modifier
                .size(16.dp)
                .graphicsLayer {
                  if (ev.type == FootballEventType.GOAL || ev.type == FootballEventType.GOAL_DISALLOWED) {
                    val pulse = 1f + 0.16f * sin(fxCycleState.value * 2f * PI).toFloat()
                    scaleX = pulse
                    scaleY = pulse
                  }
                }
            )
            Text(
              text = "${ev.titleAr} • ${ev.subtitleAr}",
              color = bannerAccent,
              fontSize = 11.sp,
              fontWeight = FontWeight.ExtraBold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f)
            )
          }
        }
      }
    }

    if (match != null) {
      val cardBorderColor = when {
        isGoalDisallowed -> liveColor.copy(alpha = 0.72f)
        isGoal -> goalGold.copy(alpha = 0.65f)
        isStopped -> stoppedAmber.copy(alpha = 0.62f)
        isHalftime -> halftimeCyan.copy(alpha = 0.48f)
        isFinished -> goalGold.copy(alpha = 0.36f)
        else -> Color.White.copy(alpha = 0.10f)
      }

      val homeWinner = isFinished && match.homeScore > match.awayScore
      val awayWinner = isFinished && match.awayScore > match.homeScore

      // Scoreboard center card with animated FX backdrop
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 108.dp)
          .clip(RoundedCornerShape(16.dp))
          .background(Color.White.copy(alpha = 0.06f))
          .border(1.dp, cardBorderColor, RoundedCornerShape(16.dp))
      ) {
        // Animated Canvas overlay for Goal / VAR Disallowed / Full-Time / Stopped / Halftime / Live Play
        Canvas(modifier = Modifier.matchParentSize()) {
          if (size.width <= 16f || size.height <= 16f) return@Canvas
          val fxCycle = fxCycleState.value
          val livePulse = livePulseState.value
          when {
            isGoal -> {
              // Expanding goal shockwaves + celebration particles strictly centered on actual scoring team side (RTL/LTR aware)
              val cx = size.width * resolveExpandedGoalFxCenterXFraction(scopedEvent?.scoringSide, isRtl)
              val cy = size.height * 0.45f
              for (ring in 0..1) {
                val p = (fxCycle + ring * 0.5f) % 1f
                val ringR = (p * size.width * 0.48f).coerceAtLeast(0f)
                drawCircle(
                  color = goalGold.copy(alpha = (1f - p) * 0.35f),
                  radius = ringR,
                  center = Offset(cx, cy),
                  style = Stroke(width = 2.dp.toPx())
                )
              }
              for (i in 0 until 10) {
                val ang = (i * 36f + fxCycle * 120f) * (PI / 180.0)
                val dist = 16f + fxCycle * (size.width * 0.35f)
                val px = cx + (cos(ang) * dist).toFloat()
                val py = cy + (sin(ang) * dist * 0.55f).toFloat()
                clampCanvasParticleOffset(px, py, size.width, size.height, padX = 6f, padY = 6f)?.let { pt ->
                  drawCircle(
                    color = (if (i % 2 == 0) goalGold else pitchGreen).copy(alpha = (1f - fxCycle) * 0.8f),
                    radius = 2.5.dp.toPx(),
                    center = pt
                  )
                }
              }
            }
            isGoalDisallowed -> {
              // Crimson VAR screen scan + shrinking cancel ripple + subtle X cross strictly on disallowed side (RTL/LTR aware)
              val cx = size.width * resolveExpandedGoalFxCenterXFraction(scopedEvent?.scoringSide, isRtl)
              val cy = size.height * 0.45f
              drawRect(color = liveColor.copy(alpha = livePulse * 0.12f))
              val sweepY = fxCycle * size.height
              drawLine(
                color = liveColor.copy(alpha = 0.65f),
                start = Offset(0f, sweepY),
                end = Offset(size.width, sweepY),
                strokeWidth = 2.dp.toPx()
              )
              val shrinkR = ((1f - fxCycle) * size.width * 0.26f).coerceAtLeast(4f)
              drawCircle(
                color = liveColor.copy(alpha = (1f - fxCycle) * 0.55f),
                radius = shrinkR,
                center = Offset(cx, cy),
                style = Stroke(width = 2.5.dp.toPx())
              )
              val xLen = 14.dp.toPx() * (0.7f + 0.3f * livePulse)
              drawLine(
                color = liveColor.copy(alpha = 0.55f),
                start = Offset(cx - xLen, cy - xLen),
                end = Offset(cx + xLen, cy + xLen),
                strokeWidth = 2.5.dp.toPx(),
                cap = StrokeCap.Round
              )
              drawLine(
                color = liveColor.copy(alpha = 0.55f),
                start = Offset(cx + xLen, cy - xLen),
                end = Offset(cx - xLen, cy + xLen),
                strokeWidth = 2.5.dp.toPx(),
                cap = StrokeCap.Round
              )
            }
            isStopped -> {
              val margin = 14.dp.toPx()
              if (size.width > margin * 2f) {
                drawLine(
                  color = stoppedAmber.copy(alpha = livePulse * 0.85f),
                  start = Offset(margin, size.height - 3.dp.toPx()),
                  end = Offset(size.width - margin, size.height - 3.dp.toPx()),
                  strokeWidth = 2.5.dp.toPx(),
                  cap = StrokeCap.Round
                )
              }
            }
            isHalftime -> {
              if (size.width > 32f) {
                val wavePath = Path()
                val baseY = size.height - 5.dp.toPx()
                val step = 12f
                var x = 16f
                wavePath.moveTo(x, baseY)
                while (x <= size.width - 16f) {
                  val y = baseY + sin((x / 36f) + fxCycle * 2f * PI.toFloat()) * 2.2f
                  wavePath.lineTo(x, y)
                  x += step
                }
                drawPath(
                  path = wavePath,
                  color = halftimeCyan.copy(alpha = 0.65f),
                  style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                )
              }
            }
            isFinished -> {
              // Golden final whistle shimmer beam across card
              val beamX = (fxCycle * 1.4f - 0.2f) * size.width
              drawRect(
                brush = Brush.horizontalGradient(
                  colors = listOf(Color.Transparent, goalGold.copy(alpha = 0.14f), Color.Transparent),
                  startX = beamX - 50f,
                  endX = beamX + 50f
                )
              )
            }
            phase == FootballMatchPhase.LIVE_PLAY -> {
              val margin = 16.dp.toPx()
              if (size.width > margin * 2f) {
                val maxEnd = size.width - margin
                val sweepX = fxCycle * size.width
                val barStart = (sweepX - 36f).coerceIn(margin, maxEnd)
                val barEnd = (sweepX + 36f).coerceIn(barStart, maxEnd)
                drawLine(
                  color = pitchGreen.copy(alpha = 0.22f),
                  start = Offset(margin, size.height - 3.dp.toPx()),
                  end = Offset(maxEnd, size.height - 3.dp.toPx()),
                  strokeWidth = 2.dp.toPx(),
                  cap = StrokeCap.Round
                )
                drawLine(
                  color = pitchGreen.copy(alpha = 0.85f),
                  start = Offset(barStart, size.height - 3.dp.toPx()),
                  end = Offset(barEnd, size.height - 3.dp.toPx()),
                  strokeWidth = 2.5.dp.toPx(),
                  cap = StrokeCap.Round
                )
              }
            }
          }
        }

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
          ) {
            TeamCrestBadge(
              logoUrl = match.homeLogoUrl,
              teamName = match.homeTeam,
              abbrev = match.homeAbbrev,
              accentColor = when {
                homeDisallowed -> liveColor
                homeScored -> goalGold
                homeWinner -> goalGold
                else -> pitchGreen
              },
              size = 38.dp,
              modifier = Modifier.graphicsLayer {
                scaleX = homeScale
                scaleY = homeScale
                translationX = if (homeDisallowed) sin(fxCycleState.value * 8f * PI).toFloat() * 5f else 0f
              }
            )
            Text(
              text = match.homeTeam,
              color = when {
                homeDisallowed -> liveColor
                homeScored || homeWinner -> goalGold
                else -> TextPrimary
              },
              fontSize = 11.5.sp,
              fontWeight = if (homeScored || homeDisallowed) FontWeight.ExtraBold else FontWeight.Bold,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
              textAlign = TextAlign.Center
            )
          }

          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
              .widthIn(min = 82.dp)
              .padding(horizontal = 6.dp)
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              AnimatedContent(
                targetState = match.homeScore,
                transitionSpec = {
                  (slideInVertically { if (homeDisallowed) it else -it } + fadeIn() + scaleIn(initialScale = 0.7f))
                    .togetherWith(slideOutVertically { if (homeDisallowed) -it else it } + fadeOut())
                },
                label = "home_score_anim"
              ) { score ->
                Text(
                  text = "$score",
                  color = when {
                    homeDisallowed -> liveColor
                    homeScored -> goalGold
                    else -> Color.White
                  },
                  fontSize = 22.sp,
                  fontWeight = FontWeight.ExtraBold
                )
              }
              Text(
                text = "-",
                color = TextMuted,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
              )
              AnimatedContent(
                targetState = match.awayScore,
                transitionSpec = {
                  (slideInVertically { if (awayDisallowed) it else -it } + fadeIn() + scaleIn(initialScale = 0.7f))
                    .togetherWith(slideOutVertically { if (awayDisallowed) -it else it } + fadeOut())
                },
                label = "away_score_anim"
              ) { score ->
                Text(
                  text = "$score",
                  color = when {
                    awayDisallowed -> liveColor
                    awayScored -> goalGold
                    else -> Color.White
                  },
                  fontSize = 22.sp,
                  fontWeight = FontWeight.ExtraBold
                )
              }
            }

            val statusBg = when {
              isStopped -> stoppedAmber.copy(alpha = 0.22f)
              isHalftime -> halftimeCyan.copy(alpha = 0.20f)
              isFinished -> goalGold.copy(alpha = 0.16f)
              phase == FootballMatchPhase.LIVE_PLAY -> liveColor.copy(alpha = 0.20f)
              else -> pitchGreen.copy(alpha = 0.18f)
            }
            val statusFg = when {
              isStopped -> stoppedAmber
              isHalftime -> halftimeCyan
              isFinished -> goalGold
              phase == FootballMatchPhase.LIVE_PLAY -> liveColor
              else -> pitchGreen
            }
            val statusText = when (phase) {
              FootballMatchPhase.LIVE_PLAY -> "مباشر ${match.formattedLiveTime()}"
              FootballMatchPhase.HALFTIME -> "استراحة"
              FootballMatchPhase.STOPPED -> match.minuteOrStatus
              FootballMatchPhase.FINISHED -> match.minuteOrStatus
              FootballMatchPhase.SCHEDULED -> match.minuteOrStatus
            }

            Box(
              modifier = Modifier
                .clip(CircleShape)
                .background(statusBg)
                .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
              ) {
                when (phase) {
                  FootballMatchPhase.LIVE_PLAY -> {
                    Box(
                      modifier = Modifier
                        .size(6.dp)
                        .graphicsLayer { alpha = livePulseState.value }
                        .clip(CircleShape)
                        .background(liveColor)
                    )
                  }
                  FootballMatchPhase.STOPPED -> {
                    Icon(
                      imageVector = Icons.Default.PauseCircle,
                      contentDescription = null,
                      tint = stoppedAmber,
                      modifier = Modifier
                        .size(11.dp)
                        .graphicsLayer { alpha = livePulseState.value }
                    )
                  }
                  FootballMatchPhase.HALFTIME -> {
                    Icon(
                      imageVector = Icons.Default.FreeBreakfast,
                      contentDescription = null,
                      tint = halftimeCyan,
                      modifier = Modifier.size(11.dp)
                    )
                  }
                  FootballMatchPhase.FINISHED -> {
                    Icon(
                      imageVector = Icons.Default.EmojiEvents,
                      contentDescription = null,
                      tint = goalGold,
                      modifier = Modifier.size(11.dp)
                    )
                  }
                  FootballMatchPhase.SCHEDULED -> Unit
                }
                Text(
                  text = statusText,
                  color = statusFg,
                  fontSize = 10.sp,
                  fontWeight = FontWeight.ExtraBold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
              }
            }
          }

          Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
          ) {
            TeamCrestBadge(
              logoUrl = match.awayLogoUrl,
              teamName = match.awayTeam,
              abbrev = match.awayAbbrev,
              accentColor = when {
                awayDisallowed -> liveColor
                awayScored -> goalGold
                awayWinner -> goalGold
                else -> Color(0xFF64D2FF)
              },
              size = 38.dp,
              modifier = Modifier.graphicsLayer {
                scaleX = awayScale
                scaleY = awayScale
                translationX = if (awayDisallowed) sin(fxCycleState.value * 8f * PI).toFloat() * 5f else 0f
              }
            )
            Text(
              text = match.awayTeam,
              color = when {
                awayDisallowed -> liveColor
                awayScored || awayWinner -> goalGold
                else -> TextPrimary
              },
              fontSize = 11.5.sp,
              fontWeight = if (awayScored || awayDisallowed) FontWeight.ExtraBold else FontWeight.Bold,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
              textAlign = TextAlign.Center
            )
          }
        }
      }

      // Match navigation controls if > 1 match
      if (footballState.matches.size > 1) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.Center
        ) {
          Box(
            modifier = Modifier
              .size(34.dp)
              .clip(CircleShape)
              .background(Color(0xFF1F242E))
              .clickable(onClick = onPrevMatch),
            contentAlignment = Alignment.Center
          ) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "المباراة السابقة", tint = TextPrimary, modifier = Modifier.size(18.dp))
          }
          Spacer(modifier = Modifier.width(16.dp))
          Text(
            text = "تبديل المباراة",
            color = TextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
          )
          Spacer(modifier = Modifier.width(16.dp))
          Box(
            modifier = Modifier
              .size(34.dp)
              .clip(CircleShape)
              .background(Color(0xFF1F242E))
              .clickable(onClick = onNextMatch),
            contentAlignment = Alignment.Center
          ) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "المباراة التالية", tint = TextPrimary, modifier = Modifier.size(18.dp))
          }
        }
      }
    } else {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(14.dp))
          .background(Color.White.copy(alpha = 0.05f))
          .padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Text(
          text = when {
            footballState.isLoading -> "جارٍ تحميل نتائج ${footballState.leagueNameAr}..."
            !footballState.errorMessage.isNullOrBlank() -> footballState.errorMessage
            else -> "لا توجد مباريات معروضة حالياً"
          },
          color = TextSecondary,
          fontSize = 12.sp,
          textAlign = TextAlign.Center
        )
        Box(
          modifier = Modifier
            .clip(CircleShape)
            .background(pitchGreen)
            .clickable(onClick = onRefresh)
            .padding(horizontal = 18.dp, vertical = 7.dp)
        ) {
          Text("تحديث الآن", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
        }
      }
    }
  }
}

// =======================
// 7. PRAYER TIMES & QIBLA (ISLAMIC CAPSULE)
// =======================

@Composable
fun MiniPrayerContent(
  prayerState: PrayerTimesState
) {
  val jade = Color(0xFF10B981)
  val gold = Color(0xFFFBBF24)
  val accent = if (prayerState.isPreAdhanAlert) gold else jade

  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween
  ) {
    Row(
      modifier = Modifier.weight(1f),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Box(
        modifier = Modifier
          .size(30.dp)
          .clip(CircleShape)
          .background(accent.copy(alpha = if (prayerState.isPreAdhanAlert) 0.24f else 0.18f)),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = Icons.Default.Mosque,
          contentDescription = "مواقيت الصلاة",
          tint = accent,
          modifier = Modifier.size(16.dp)
        )
      }
      MarqueeFadingText(
        text = when {
          prayerState.isPreAdhanAlert && prayerState.isFriday && prayerState.nextPrayerNameAr == "الجمعة" ->
            "اقترب وقت صلاة الجمعة • ${prayerState.nextPrayerTimeFormatted}"
          prayerState.isPreAdhanAlert ->
            "اقترب أذان ${prayerState.nextPrayerNameAr} • ${prayerState.nextPrayerTimeFormatted}"
          prayerState.isFriday && prayerState.nextPrayerNameAr == "الجمعة" ->
            "صلاة الجمعة ${prayerState.nextPrayerTimeFormatted} • ${prayerState.cityName}"
          else ->
            "${prayerState.nextPrayerNameAr} ${prayerState.nextPrayerTimeFormatted} • ${prayerState.cityName}"
        },
        color = TextPrimary,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.weight(1f)
      )
    }

    Spacer(modifier = Modifier.width(6.dp))
    Box(
      modifier = Modifier
        .clip(RoundedCornerShape(8.dp))
        .background(accent.copy(alpha = 0.18f))
        .padding(horizontal = 7.dp, vertical = 2.dp)
    ) {
      Text(
        text = prayerState.remainingLabel.ifBlank { prayerState.nextPrayerTimeFormatted },
        color = accent,
        fontSize = 10.5.sp,
        fontWeight = FontWeight.ExtraBold,
        maxLines = 1
      )
    }
  }
}

@Composable
fun ExpandedPrayerView(
  prayerState: PrayerTimesState,
  onRefresh: () -> Unit,
  onOpenQibla: () -> Unit
) {
  val jade = Color(0xFF10B981)
  val gold = Color(0xFFFBBF24)
  val accent = if (prayerState.isPreAdhanAlert) gold else jade

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("expanded_prayer_view")
      .padding(vertical = 1.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    // Header: City + Friday badge + Qibla Shortcut + Refresh
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.weight(1f)
      ) {
        Icon(Icons.Default.Mosque, contentDescription = "مواقيت الصلاة", tint = jade, modifier = Modifier.size(16.dp))
        Text(
          text = "مواقيت الصلاة • ${prayerState.cityName}",
          color = TextPrimary,
          fontSize = 12.sp,
          fontWeight = FontWeight.ExtraBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f, fill = false)
        )
        if (prayerState.isFriday) {
          Box(
            modifier = Modifier
              .clip(RoundedCornerShape(6.dp))
              .background(gold.copy(alpha = 0.18f))
              .border(1.dp, gold.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
              .padding(horizontal = 5.dp, vertical = 1.dp)
          ) {
            Text(
              text = "الجمعة",
              color = gold,
              fontSize = 9.sp,
              fontWeight = FontWeight.ExtraBold,
              maxLines = 1
            )
          }
        }
      }
      Spacer(modifier = Modifier.width(6.dp))

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        Box(
          modifier = Modifier
            .testTag("open_qibla_from_prayer_button")
            .clip(CircleShape)
            .background(gold.copy(alpha = 0.16f))
            .border(1.dp, gold.copy(alpha = 0.45f), CircleShape)
            .clickable(onClick = onOpenQibla)
            .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            Icon(Icons.Default.Explore, contentDescription = "القبلة", tint = gold, modifier = Modifier.size(12.dp))
            Text(
              text = "القبلة ${prayerState.qiblaBearingDeg.toInt()}°",
              color = gold,
              fontSize = 10.sp,
              fontWeight = FontWeight.ExtraBold
            )
          }
        }

        Box(
          modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.10f))
            .clickable(onClick = onRefresh),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = Icons.Default.Refresh,
            contentDescription = "تحديث المواقيت",
            tint = TextPrimary,
            modifier = Modifier.size(15.dp)
          )
        }
      }
    }

    // Next Prayer Countdown Hero Banner
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(14.dp))
        .background(
          Brush.horizontalGradient(
            listOf(accent.copy(alpha = 0.22f), Color.White.copy(alpha = 0.05f))
          )
        )
        .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
        .padding(horizontal = 12.dp, vertical = 7.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = when {
            prayerState.isPreAdhanAlert && prayerState.isFriday && prayerState.nextPrayerNameAr == "الجمعة" -> "تنبيه قرب صلاة الجمعة"
            prayerState.isPreAdhanAlert -> "تنبيه قرب الأذان"
            prayerState.isFriday && prayerState.nextPrayerNameAr == "الجمعة" -> "صلاة الجمعة المباركة"
            else -> "الصلاة القادمة"
          },
          color = accent,
          fontSize = 10.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        Text(
          text = "${prayerState.nextPrayerNameAr} • ${prayerState.nextPrayerTimeFormatted}",
          color = TextPrimary,
          fontSize = 14.5.sp,
          fontWeight = FontWeight.ExtraBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
      Spacer(modifier = Modifier.width(8.dp))
      Box(
        modifier = Modifier
          .clip(RoundedCornerShape(10.dp))
          .background(accent.copy(alpha = 0.22f))
          .padding(horizontal = 10.dp, vertical = 4.dp)
      ) {
        Text(
          text = prayerState.remainingLabel.ifBlank { "--" },
          color = accent,
          fontSize = 11.5.sp,
          fontWeight = FontWeight.ExtraBold
        )
      }
    }

    // 2x3 Prayer Grid (Fajr, Sunrise, Dhuhr/Jumuah + Asr, Maghrib, Isha)
    val rows = prayerState.prayers.chunked(3)
    Column(
      modifier = Modifier.testTag("prayer_times_grid"),
      verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      rows.forEach { rowItems ->
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          rowItems.forEach { item ->
            val isJumuahCard = prayerState.isFriday && item.key == "dhuhr"
            val itemAccent = if (isJumuahCard) gold else jade
            val bg = when {
              item.isNext -> itemAccent.copy(alpha = 0.20f)
              isJumuahCard -> gold.copy(alpha = 0.09f)
              item.isPassed -> Color.White.copy(alpha = 0.03f)
              else -> Color.White.copy(alpha = 0.07f)
            }
            val border = when {
              item.isNext -> itemAccent.copy(alpha = 0.65f)
              isJumuahCard -> gold.copy(alpha = 0.35f)
              else -> Color.White.copy(alpha = 0.08f)
            }
            Column(
              modifier = Modifier
                .weight(1f)
                .testTag("prayer_tile_${item.key}")
                .clip(RoundedCornerShape(11.dp))
                .background(bg)
                .border(1.dp, border, RoundedCornerShape(11.dp))
                .padding(vertical = 5.dp, horizontal = 4.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
              Text(
                text = item.nameAr,
                color = when {
                  item.isNext -> itemAccent
                  isJumuahCard -> gold
                  item.isPassed -> TextMuted
                  else -> TextSecondary
                },
                fontSize = 10.sp,
                fontWeight = if (item.isNext || isJumuahCard) FontWeight.ExtraBold else FontWeight.SemiBold,
                maxLines = 1
              )
              Text(
                text = item.timeFormatted,
                color = if (item.isNext) TextPrimary else if (item.isPassed) TextMuted else TextPrimary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
              )
            }
          }
        }
      }
    }
  }
}

// =======================
// 8. XIAOMI HYPEROS CHARGING & BATTERY TELEMETRY
// =======================

@Composable
fun MiniXiaomiBatteryContent(
  batteryState: BatteryState,
  enableTurboSurge: Boolean = true
) {
  val hyperCyan = Color(0xFF00E5FF)
  val turboGreen = Color(0xFF00E676)
  val lowRed = Color(0xFFFF453A)
  val saveAmber = Color(0xFFFFB74D)

  val primaryColor = when {
    batteryState.isLowAlert -> lowRed
    batteryState.isPowerSaveMode && !batteryState.isCharging -> saveAmber
    batteryState.isCharging && batteryState.chargeTierIndex >= 2 -> hyperCyan
    batteryState.isCharging -> turboGreen
    else -> turboGreen
  }
  val secondaryColor = if (batteryState.chargeTierIndex >= 2) turboGreen else hyperCyan

  val anim = rememberInfiniteTransition(label = "mini_xiaomi_charge")
  val sweepFrac by anim.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(tween(1300, easing = LinearEasing), RepeatMode.Restart),
    label = "charge_sweep"
  )
  val boltPulse by anim.animateFloat(
    initialValue = 0.65f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
    label = "bolt_pulse"
  )

  val statusLabel = when {
    batteryState.isLowAlert -> "بطارية منخفضة"
    batteryState.isFullAlert -> "اكتمل الشحن"
    batteryState.isPowerSaveMode && !batteryState.isCharging -> "توفير الطاقة"
    batteryState.isCharging && batteryState.chargingWatts >= 0.5f ->
      String.format(Locale.US, "%.1f W", batteryState.chargingWatts)
    else -> ""
  }

  Box(modifier = Modifier.fillMaxWidth()) {
    if (batteryState.isCharging) {
      Canvas(
        modifier = Modifier
          .fillMaxWidth()
          .height(30.dp)
          .align(Alignment.Center)
      ) {
        val beamX = (sweepFrac * 1.4f - 0.2f) * size.width
        drawRect(
          brush = Brush.horizontalGradient(
            colors = listOf(Color.Transparent, primaryColor.copy(alpha = 0.22f), Color.Transparent),
            startX = beamX - 42f,
            endX = beamX + 42f
          )
        )
        if (enableTurboSurge) {
          drawTurboChargingSurge(
            phase = sweepFrac,
            chargeTierIndex = batteryState.chargeTierIndex,
            primaryColor = primaryColor,
            secondaryColor = secondaryColor,
            isExpanded = false
          )
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Row(
        modifier = Modifier.weight(1f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
      ) {
        Box(
          modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(primaryColor.copy(alpha = 0.22f)),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = when {
              batteryState.isLowAlert -> Icons.Default.BatteryAlert
              batteryState.isCharging -> Icons.Default.Bolt
              else -> Icons.Default.BatteryChargingFull
            },
            contentDescription = statusLabel.ifBlank { "${batteryState.percentage}%" },
            tint = primaryColor.copy(alpha = if (batteryState.isCharging) boltPulse else 1f),
            modifier = Modifier.size(17.dp)
          )
        }
        if (statusLabel.isNotBlank()) {
          MarqueeFadingText(
            text = statusLabel,
            color = TextPrimary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.weight(1f)
          )
        }
      }

      Text(
        text = "${batteryState.percentage}%",
        color = primaryColor,
        fontSize = 13.sp,
        fontWeight = FontWeight.ExtraBold
      )
    }
  }
}

@Composable
fun ExpandedXiaomiBatteryView(
  batteryState: BatteryState,
  enableTurboSurge: Boolean = true
) {
  val hyperCyan = Color(0xFF00E5FF)
  val turboGreen = Color(0xFF00E676)
  val lowRed = Color(0xFFFF453A)
  val saveAmber = Color(0xFFFFB74D)

  val primaryColor = when {
    batteryState.isLowAlert -> lowRed
    batteryState.isPowerSaveMode && !batteryState.isCharging -> saveAmber
    batteryState.isCharging && batteryState.chargeTierIndex >= 2 -> hyperCyan
    batteryState.isCharging -> turboGreen
    else -> turboGreen
  }
  val secondaryColor = if (batteryState.chargeTierIndex >= 2) turboGreen else hyperCyan

  val anim = rememberInfiniteTransition(label = "expanded_xiaomi_charge")
  val ringSpin by anim.animateFloat(
    initialValue = 0f,
    targetValue = 360f,
    animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
    label = "ring_spin"
  )
  val pulseWave by anim.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Restart),
    label = "pulse_wave"
  )

  val headlineText = when {
    batteryState.isLowAlert -> "بطارية منخفضة"
    batteryState.isFullAlert -> "اكتمل الشحن 100%"
    batteryState.isPowerSaveMode && !batteryState.isCharging -> "وضع توفير الطاقة"
    else -> null
  }

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("expanded_xiaomi_battery_view")
      .padding(vertical = 2.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    // Top Xiaomi Turbo Charge Arc + Large Wattage & Percentage
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(16.dp))
        .background(
          Brush.horizontalGradient(
            listOf(primaryColor.copy(alpha = 0.14f), Color.White.copy(alpha = 0.04f))
          )
        )
        .drawBehind {
          if (batteryState.isCharging && enableTurboSurge) {
            drawTurboChargingSurge(
              phase = pulseWave,
              chargeTierIndex = batteryState.chargeTierIndex,
              primaryColor = primaryColor,
              secondaryColor = secondaryColor,
              isExpanded = true
            )
          }
        }
        .border(1.dp, primaryColor.copy(alpha = 0.38f), RoundedCornerShape(16.dp))
        .padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Row(
        modifier = Modifier.weight(1f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        // Animated HyperOS Charging Turbine Ring
        Box(
          modifier = Modifier.size(68.dp),
          contentAlignment = Alignment.Center
        ) {
          Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeW = 4.5.dp.toPx()
            val d = size.minDimension - strokeW
            val tl = Offset(strokeW / 2f, strokeW / 2f)
            val arcSz = Size(d, d)

            if (batteryState.isCharging) {
              drawCircle(
                color = primaryColor.copy(alpha = (1f - pulseWave) * 0.30f),
                radius = (size.minDimension / 2f) * (0.68f + 0.32f * pulseWave),
                style = Stroke(width = 1.5.dp.toPx())
              )
            }
            drawArc(
              color = Color.White.copy(alpha = 0.12f),
              startAngle = 0f,
              sweepAngle = 360f,
              useCenter = false,
              topLeft = tl,
              size = arcSz,
              style = Stroke(width = strokeW)
            )
            val pctSweep = (batteryState.percentage / 100f).coerceIn(0f, 1f) * 360f
            drawArc(
              brush = Brush.sweepGradient(listOf(primaryColor, secondaryColor, primaryColor)),
              startAngle = if (batteryState.isCharging) ringSpin else -90f,
              sweepAngle = if (batteryState.isCharging) pctSweep.coerceAtLeast(60f) else pctSweep,
              useCenter = false,
              topLeft = tl,
              size = arcSz,
              style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )
          }

          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
              imageVector = if (batteryState.isLowAlert) Icons.Default.BatteryAlert else Icons.Default.Bolt,
              contentDescription = null,
              tint = primaryColor,
              modifier = Modifier.size(16.dp)
            )
            Text(
              text = "${batteryState.percentage}%",
              color = Color.White,
              fontSize = 14.sp,
              fontWeight = FontWeight.ExtraBold
            )
          }
        }

        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
          if (headlineText != null) {
            Text(
              text = headlineText,
              color = primaryColor,
              fontSize = 14.sp,
              fontWeight = FontWeight.ExtraBold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
          Text(
            text = when {
              batteryState.isCharging && batteryState.chargingWatts >= 0.5f ->
                String.format(Locale.US, "%.1f W", batteryState.chargingWatts)
              batteryState.isLowAlert -> "يرجى التوصيل بالشاحن"
              batteryState.isCharging -> "-- W"
              else -> "${batteryState.percentage}%"
            },
            color = TextPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1
          )
        }
      }
    }

    // 3 Real Telemetry Chips: Current (mA), Voltage (V), Temperature (°C)
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      XiaomiTelemetryChip(
        label = "التيار",
        value = if (batteryState.currentMa > 0) "${batteryState.currentMa} mA" else "--",
        tint = primaryColor,
        modifier = Modifier.weight(1f)
      )
      XiaomiTelemetryChip(
        label = "الجهد",
        value = if (batteryState.voltageV > 0f) String.format(Locale.US, "%.2f V", batteryState.voltageV) else "--",
        tint = secondaryColor,
        modifier = Modifier.weight(1f)
      )
      XiaomiTelemetryChip(
        label = "الحرارة",
        value = if (batteryState.temperatureC > 0f) String.format(Locale.US, "%.1f°C", batteryState.temperatureC) else "--",
        tint = if (batteryState.temperatureC >= 41f) lowRed else Color(0xFFFFB74D),
        modifier = Modifier.weight(1f)
      )
    }
  }
}

@Composable
private fun XiaomiTelemetryChip(
  label: String,
  value: String,
  tint: Color,
  modifier: Modifier = Modifier
) {
  Column(
    modifier = modifier
      .clip(RoundedCornerShape(12.dp))
      .background(Color.White.copy(alpha = 0.06f))
      .border(1.dp, tint.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
      .padding(vertical = 7.dp, horizontal = 6.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(2.dp)
  ) {
    Text(text = label, color = TextSecondary, fontSize = 10.sp)
    Text(
      text = value,
      color = TextPrimary,
      fontSize = 11.5.sp,
      fontWeight = FontWeight.ExtraBold,
      maxLines = 1
    )
  }
}

