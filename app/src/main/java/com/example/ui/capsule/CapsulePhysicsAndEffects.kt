package com.example.ui.capsule

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.media.MediaTrackInfo
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure calculation helpers for capsule physics & reactive effects (also verified via unit tests).
 */
fun computeMagneticTetherFraction(dragPx: Float, snapThresholdPx: Float): Float {
  val denom = snapThresholdPx.coerceAtLeast(1f)
  return (abs(dragPx) / denom).coerceIn(0f, 1.45f)
}

fun shouldSnapMagneticDualSwitch(dragPx: Float, snapThresholdPx: Float): Boolean {
  return abs(dragPx) >= snapThresholdPx.coerceAtLeast(1f)
}

fun resolveMusicTrackChangeKey(trackInfo: MediaTrackInfo?): String {
  if (trackInfo == null) return ""
  val title = trackInfo.title.trim()
  val artist = trackInfo.artist.trim()
  if (title.isBlank() && artist.isBlank()) return ""
  return "$title|$artist"
}

fun computeTiltNormalizedOffset(
  rollRad: Float,
  pitchRad: Float,
  maxTiltRad: Float = 0.55f
): Offset {
  if (!rollRad.isFinite() || !pitchRad.isFinite() || !maxTiltRad.isFinite()) {
    return Offset.Zero
  }
  val safeMax = maxTiltRad.coerceAtLeast(0.1f)
  val x = (rollRad / safeMax).coerceIn(-1f, 1f)
  val y = (pitchRad / safeMax).coerceIn(-1f, 1f)
  return if (x.isFinite() && y.isFinite()) Offset(x, y) else Offset.Zero
}

fun hasGyroscopeSensor(context: Context): Boolean {
  val sensorManager = context.applicationContext?.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    ?: context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    ?: return false
  return sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null
}

/**
 * Tracks smoothed device tilt (-1f..1f on X and Y) when a hardware gyroscope is present.
 * Gracefully stays at Offset.Zero and skips listener registration when disabled or lacking a gyroscope.
 */
@Composable
fun rememberDeviceTiltOffset(enabled: Boolean): State<Offset> {
  val context = LocalContext.current
  val tiltState = remember { mutableStateOf(Offset.Zero) }

  DisposableEffect(enabled, context) {
    if (!enabled) {
      tiltState.value = Offset.Zero
      return@DisposableEffect onDispose {}
    }

    val sensorManager = context.applicationContext?.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
      ?: context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager

    if (sensorManager == null || sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE) == null) {
      tiltState.value = Offset.Zero
      return@DisposableEffect onDispose {}
    }

    val gameRot = sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
    val rotVec = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    val accel = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    val chosenSensor = gameRot ?: rotVec ?: accel

    if (chosenSensor == null) {
      tiltState.value = Offset.Zero
      return@DisposableEffect onDispose {}
    }

    var baselineRoll: Float? = null
    var baselinePitch: Float? = null
    var smoothX = 0f
    var smoothY = 0f
    val rotMatrix = FloatArray(9)
    val orientation = FloatArray(3)

    val listener = object : SensorEventListener {
      override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || event.values.size < 3) return
        val rawPitch: Float
        val rawRoll: Float
        if (event.sensor.type == Sensor.TYPE_GAME_ROTATION_VECTOR || event.sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
          SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
          SensorManager.getOrientation(rotMatrix, orientation)
          rawPitch = orientation[1]
          rawRoll = orientation[2]
        } else {
          val ax = event.values[0]
          val ay = event.values[1]
          val az = event.values[2]
          val norm = sqrt((ax * ax + ay * ay + az * az).toDouble()).toFloat().coerceAtLeast(0.01f)
          rawRoll = atan2(-ax.toDouble(), az.toDouble()).toFloat()
          rawPitch = atan2(ay.toDouble(), (norm * 0.85f).toDouble()).toFloat()
        }

        if (!rawRoll.isFinite() || !rawPitch.isFinite()) return

        if (baselineRoll == null || baselinePitch == null) {
          baselineRoll = rawRoll
          baselinePitch = rawPitch
          return
        }

        // Gently adapt baseline so holding the phone at any comfortable angle still centers shimmer
        val baseR = baselineRoll!!
        val baseP = baselinePitch!!
        baselineRoll = baseR + (rawRoll - baseR) * 0.015f
        baselinePitch = baseP + (rawPitch - baseP) * 0.015f

        val normalized = computeTiltNormalizedOffset(
          rollRad = rawRoll - baseR,
          pitchRad = rawPitch - baseP,
          maxTiltRad = 0.48f
        )
        val nextX = smoothX + (normalized.x - smoothX) * 0.18f
        val nextY = smoothY + (normalized.y - smoothY) * 0.18f
        if (!nextX.isFinite() || !nextY.isFinite()) return
        smoothX = nextX
        smoothY = nextY
        tiltState.value = Offset(smoothX, smoothY)
      }

      override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    val registered = try {
      sensorManager.registerListener(listener, chosenSensor, SensorManager.SENSOR_DELAY_UI)
    } catch (_: Exception) {
      false
    }

    onDispose {
      if (registered) {
        try {
          sensorManager.unregisterListener(listener)
        } catch (_: Exception) {}
      }
      tiltState.value = Offset.Zero
    }
  }

  return tiltState
}

/**
 * Draws a magnetic elastic tether filament between the primary capsule and dragged secondary pill.
 */
fun DrawScope.drawMagneticDualTether(
  anchorX: Float,
  pillCenterX: Float,
  midY: Float,
  pillRadiusPx: Float,
  pullFraction: Float,
  primaryColor: Color,
  secondaryColor: Color,
  fillColor: Color
) {
  val clampedPull = pullFraction.coerceIn(0f, 1.45f)
  if (clampedPull <= 0.02f) return
  val dirSign = if (pillCenterX >= anchorX) 1f else -1f
  val pillEdgeX = pillCenterX - dirSign * (pillRadiusPx * 0.42f)
  val span = pillEdgeX - anchorX
  if (abs(span) < 4f) return

  val waistX = (anchorX + pillEdgeX) * 0.5f
  val endHalfH = (pillRadiusPx * 0.72f).coerceAtLeast(4.dp.toPx())
  val pinchRatio = (1f - clampedPull * 0.58f).coerceIn(0.20f, 0.78f)
  val waistHalfH = (endHalfH * pinchRatio).coerceAtLeast(2.dp.toPx())

  val ctrl1X = anchorX + (waistX - anchorX) * 0.55f
  val ctrl2X = pillEdgeX + (waistX - pillEdgeX) * 0.55f

  val path = Path().apply {
    moveTo(anchorX, midY - endHalfH)
    cubicTo(ctrl1X, midY - endHalfH * 0.85f, ctrl1X, midY - waistHalfH, waistX, midY - waistHalfH)
    cubicTo(ctrl2X, midY - waistHalfH, ctrl2X, midY - endHalfH * 0.85f, pillEdgeX, midY - endHalfH)
    lineTo(pillEdgeX, midY + endHalfH)
    cubicTo(ctrl2X, midY + endHalfH * 0.85f, ctrl2X, midY + waistHalfH, waistX, midY + waistHalfH)
    cubicTo(ctrl1X, midY + waistHalfH, ctrl1X, midY + endHalfH * 0.85f, anchorX, midY + endHalfH)
    close()
  }

  val minX = minOf(anchorX, pillEdgeX)
  val maxX = maxOf(anchorX, pillEdgeX)
  drawPath(path = path, color = fillColor.copy(alpha = 0.88f))
  drawPath(
    path = path,
    brush = Brush.horizontalGradient(
      colors = listOf(
        primaryColor.copy(alpha = 0.34f * clampedPull.coerceAtMost(1f)),
        Color.White.copy(alpha = 0.24f * clampedPull.coerceAtMost(1f)),
        secondaryColor.copy(alpha = 0.38f * clampedPull.coerceAtMost(1f))
      ),
      startX = minX,
      endX = maxX
    )
  )

  val energyAlpha = (0.38f + 0.52f * clampedPull.coerceAtMost(1f)).coerceIn(0f, 0.95f)
  val rimBrush = Brush.horizontalGradient(
    colors = listOf(
      primaryColor.copy(alpha = energyAlpha),
      Color(0xFFFFF4E0).copy(alpha = energyAlpha),
      secondaryColor.copy(alpha = energyAlpha)
    ),
    startX = minX,
    endX = maxX
  )
  drawPath(
    path = path,
    brush = rimBrush,
    style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round)
  )

  // Tension node core right at waist (intensifies near snap threshold)
  if (size.width <= 2f || size.height <= 2f) return
  val nodeRadius = (3.5.dp.toPx() + 5.dp.toPx() * clampedPull.coerceAtMost(1.2f)).coerceAtLeast(1f)
  drawCircle(
    brush = Brush.radialGradient(
      colors = listOf(
        Color.White.copy(alpha = 0.65f * clampedPull.coerceAtMost(1f)),
        secondaryColor.copy(alpha = 0.45f * clampedPull.coerceAtMost(1f)),
        Color.Transparent
      ),
      center = Offset(waistX, midY),
      radius = nodeRadius
    ),
    radius = nodeRadius,
    center = Offset(waistX, midY)
  )
}

/**
 * Draws a diagonal specular sheen shifted smoothly across the capsule surface by device tilt.
 */
fun DrawScope.drawTiltGyroSpecular(
  tilt: Offset,
  accentColor: Color,
  capsuleAlpha: Float,
  isExpanded: Boolean
) {
  if (!size.width.isFinite() || !size.height.isFinite() || size.width <= 0f || size.height <= 0f) return
  if (!tilt.x.isFinite() || !tilt.y.isFinite() || !capsuleAlpha.isFinite()) return

  val safeTiltX = tilt.x.coerceIn(-1.5f, 1.5f)
  val safeTiltY = tilt.y.coerceIn(-1.5f, 1.5f)
  val tiltMag = sqrt(safeTiltX * safeTiltX + safeTiltY * safeTiltY).coerceIn(0f, 1.3f)
  val cx = size.width * (0.50f + safeTiltX * 0.36f)
  val cy = size.height * (0.42f + safeTiltY * 0.32f)
  val bandHalfW = (size.height * (if (isExpanded) 0.55f else 0.95f)).coerceAtLeast(24.dp.toPx())
  if (!cx.isFinite() || !cy.isFinite() || !bandHalfW.isFinite()) return

  val start = Offset(cx - bandHalfW, cy - size.height * 0.55f)
  val end = Offset(cx + bandHalfW, cy + size.height * 0.55f)
  if (!start.x.isFinite() || !start.y.isFinite() || !end.x.isFinite() || !end.y.isFinite()) return
  if ((end - start).getDistance() < 1f) return

  val intensity = ((0.06f + 0.14f * tiltMag) * capsuleAlpha).coerceIn(0f, 0.24f)

  drawRect(
    brush = Brush.linearGradient(
      colors = listOf(
        Color.Transparent,
        Color.White.copy(alpha = intensity),
        accentColor.copy(alpha = intensity * 0.45f),
        Color.Transparent
      ),
      start = start,
      end = end
    )
  )

  if (tiltMag > 0.08f) {
    val specularRadius = (bandHalfW * 1.15f).coerceAtLeast(1f)
    if (specularRadius.isFinite() && specularRadius >= 1f) {
      drawCircle(
        brush = Brush.radialGradient(
          colors = listOf(
            Color.White.copy(alpha = (0.14f * tiltMag * capsuleAlpha).coerceIn(0f, 0.20f)),
            Color.Transparent
          ),
          center = Offset(cx, cy),
          radius = specularRadius
        ),
        radius = specularRadius,
        center = Offset(cx, cy)
      )
    }
  }
}

/**
 * Draws rising plasma surge waves & micro sparks during Turbo / HyperOS charging.
 */
fun DrawScope.drawTurboChargingSurge(
  phase: Float,
  chargeTierIndex: Int,
  primaryColor: Color,
  secondaryColor: Color,
  isExpanded: Boolean
) {
  val tierBoost = when {
    chargeTierIndex >= 2 -> 1.0f
    chargeTierIndex == 1 -> 0.78f
    else -> 0.55f
  }
  val surgeCount = if (chargeTierIndex >= 2) 10 else 6

  // Upward plasma wave veil
  val waveCenterY = size.height * (1.15f - ((phase * 1.35f) % 1.35f))
  drawRect(
    brush = Brush.verticalGradient(
      colors = listOf(
        Color.Transparent,
        primaryColor.copy(alpha = 0.14f * tierBoost),
        secondaryColor.copy(alpha = 0.08f * tierBoost),
        Color.Transparent
      ),
      startY = waveCenterY - size.height * 0.45f,
      endY = waveCenterY + size.height * 0.45f
    )
  )

  // Rising energy sparks
  for (i in 0 until surgeCount) {
    val t = ((phase * 1.3f + i * (1f / surgeCount)) % 1f)
    val env = sin(t * PI).toFloat().coerceIn(0f, 1f)
    val xFrac = ((i + 0.5f) / surgeCount.toFloat())
    val driftX = sin((t * 2f * PI + i).toDouble()).toFloat() * (if (isExpanded) 6.dp.toPx() else 3.dp.toPx())
    val sparkX = size.width * xFrac + driftX
    val sparkY = size.height * (1f - t)
    val sparkColor = if (i % 2 == 0) primaryColor else secondaryColor
    val sparkR = (1.5f + (i % 3) * 0.55f).dp.toPx() * tierBoost

    drawCircle(
      color = sparkColor.copy(alpha = 0.55f * env * tierBoost),
      radius = sparkR,
      center = Offset(sparkX, sparkY)
    )
    if (i % 2 == 0) {
      drawLine(
        color = Color.White.copy(alpha = 0.35f * env * tierBoost),
        start = Offset(sparkX, sparkY),
        end = Offset(sparkX, (sparkY + 6.dp.toPx()).coerceAtMost(size.height)),
        strokeWidth = 1.1.dp.toPx(),
        cap = StrokeCap.Round
      )
    }
  }
}

/**
 * Draws expanding concentric emerald/gold Adhan ripple rings around the Prayer capsule.
 */
fun DrawScope.drawPrayerRippleAura(
  phase: Float,
  accentColor: Color,
  isPreAdhan: Boolean
) {
  val center = Offset(size.width * 0.5f, size.height * 0.5f)
  val maxR = maxOf(size.width * 0.55f, size.height * 0.9f)
  val intensity = if (isPreAdhan) 1.0f else 0.72f

  for (ring in 0..2) {
    val t = ((phase + ring * 0.33f) % 1f)
    val alpha = ((1f - t).pow(1.4f) * 0.28f * intensity).coerceIn(0f, 0.38f)
    if (alpha > 0.01f) {
      drawCircle(
        color = accentColor.copy(alpha = alpha),
        radius = (size.minDimension * 0.22f) + (maxR * t),
        center = center,
        style = Stroke(width = (1.8f - 0.9f * t).dp.toPx())
      )
    }
  }
}

/**
 * Draws an expanding crossfade ripple wave when switching tracks.
 */
fun DrawScope.drawTrackCrossfadeRipple(
  progress: Float,
  accentColor: Color,
  center: Offset = Offset(size.width * 0.5f, size.height * 0.5f)
) {
  val t = progress.coerceIn(0f, 1f)
  if (t <= 0.005f || t >= 0.995f) return
  val fade = (1f - t).pow(1.25f)
  val radius = (size.minDimension * 0.38f) + (size.minDimension * 0.85f * t)
  drawCircle(
    color = accentColor.copy(alpha = (0.65f * fade).coerceIn(0f, 0.75f)),
    radius = radius,
    center = center,
    style = Stroke(width = (2.4f - 1.4f * t).dp.toPx())
  )
}
