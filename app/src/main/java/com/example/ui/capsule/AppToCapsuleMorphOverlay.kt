package com.example.ui.capsule

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeliveryDining
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import com.example.data.CapsuleSettings
import com.example.island.AppToCapsuleMorphState
import com.example.island.MorphActivityKind
import com.example.media.AlbumColorExtractor
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

private val MorphSuctionEasing = CubicBezierEasing(0.22f, 0.88f, 0.24f, 1.0f)

@Composable
fun AppToCapsuleMorphOverlay(
  morphState: AppToCapsuleMorphState,
  settings: CapsuleSettings,
  targetYOffsetPx: Int,
  onDockImpact: () -> Unit,
  onAnimationFinished: () -> Unit,
  modifier: Modifier = Modifier
) {
  val latestOnImpact by rememberUpdatedState(onDockImpact)
  val latestOnFinished by rememberUpdatedState(onAnimationFinished)

  val progressAnim = remember(morphState.seq) { Animatable(0f) }
  var impactNotified by remember(morphState.seq) { mutableStateOf(false) }

  LaunchedEffect(morphState.seq) {
    impactNotified = false
    progressAnim.snapTo(0f)
    progressAnim.animateTo(
      targetValue = 1f,
      animationSpec = tween(
        durationMillis = morphState.durationTotalMs.toInt().coerceIn(700, 1800),
        easing = LinearEasing
      )
    )
    if (!impactNotified) {
      impactNotified = true
      latestOnImpact()
    }
    latestOnFinished()
  }

  val rawT = progressAnim.value.coerceIn(0f, 1f)
  LaunchedEffect(rawT >= 0.78f, morphState.seq) {
    if (rawT >= 0.78f && !impactNotified) {
      impactNotified = true
      latestOnImpact()
    }
  }

  val baseAccent = settings.effectiveAccentColor
  val kindAccentOverride = morphState.accentColorOverrideArgb?.let { Color(it) }
  val accentColor = remember(
    morphState.albumArt,
    morphState.kind,
    morphState.accentColorOverrideArgb,
    settings.enableDynamicAlbumColors,
    baseAccent
  ) {
    when {
      morphState.kind != MorphActivityKind.MUSIC && kindAccentOverride != null -> kindAccentOverride
      settings.enableDynamicAlbumColors && morphState.albumArt != null ->
        AlbumColorExtractor.extractAccentColor(morphState.albumArt, baseAccent)
      else -> baseAccent
    }
  }
  val brandAccent = remember(morphState.sourcePackage, morphState.kind, morphState.accentColorOverrideArgb, accentColor) {
    when (morphState.kind) {
      MorphActivityKind.NAVIGATION -> kindAccentOverride ?: Color(0xFF4285F4)
      MorphActivityKind.TIMER -> kindAccentOverride ?: Color(0xFFFFB74D)
      MorphActivityKind.RECORDER -> Color(0xFFFF453A)
      MorphActivityKind.DELIVERY -> kindAccentOverride ?: Color(0xFFFF9F0A)
      MorphActivityKind.MUSIC -> when {
        morphState.sourcePackage.contains("spotify", ignoreCase = true) -> Color(0xFF1DB954)
        morphState.sourcePackage.contains("youtube", ignoreCase = true) -> Color(0xFFFF2E4C)
        morphState.sourcePackage.contains("anghami", ignoreCase = true) -> Color(0xFFB33CFF)
        morphState.sourcePackage.contains("apple", ignoreCase = true) -> Color(0xFFFC3C44)
        else -> accentColor
      }
    }
  }

  val kindIcon = remember(morphState.kind) {
    when (morphState.kind) {
      MorphActivityKind.MUSIC -> Icons.Default.MusicNote
      MorphActivityKind.NAVIGATION -> Icons.Default.Navigation
      MorphActivityKind.TIMER -> Icons.Default.HourglassTop
      MorphActivityKind.RECORDER -> Icons.Default.Mic
      MorphActivityKind.DELIVERY -> Icons.Default.DeliveryDining
    }
  }
  val morphStatusLabel = remember(morphState.kind) {
    when (morphState.kind) {
      MorphActivityKind.MUSIC -> "جارٍ السحب إلى الكبسولة..."
      MorphActivityKind.NAVIGATION -> "جارٍ سحب الملاحة..."
      MorphActivityKind.TIMER -> "جارٍ سحب المؤقت..."
      MorphActivityKind.RECORDER -> "جارٍ سحب التسجيل..."
      MorphActivityKind.DELIVERY -> "جارٍ سحب التوصيل..."
    }
  }

  val morphStyle = settings.morphStyleIndex.coerceIn(0, 3)
  val density = LocalDensity.current

  BoxWithConstraints(
    modifier = modifier
      .fillMaxSize()
      .testTag("app_to_capsule_morph_overlay")
  ) {
    val screenW = maxWidth
    val screenH = maxHeight
    val targetTopYDp = with(density) { targetYOffsetPx.toDp() }

    // 3 synchronized choreography segments:
    // 1) Suction & collapse of app UI (0.00 -> 0.44)
    // 2) Capsule flight & element convergence (0.44 -> 0.80)
    // 3) Dock ripple & handoff to live DynamicCapsuleView (0.80 -> 1.00)
    val motionT = MorphSuctionEasing.transform((rawT / 0.80f).coerceIn(0f, 1f))
    val suctionPhase = (rawT / 0.44f).coerceIn(0f, 1f)
    val flightPhase = ((rawT - 0.36f) / 0.44f).coerceIn(0f, 1f)
    val handoffAlpha = if (rawT <= 0.80f) {
      1f
    } else {
      (1f - ((rawT - 0.80f) / 0.20f)).coerceIn(0f, 1f)
    }
    val scrimAlpha = when {
      rawT < 0.16f -> (rawT / 0.16f) * 0.34f
      rawT < 0.78f -> 0.34f * (1f - ((rawT - 0.16f) / 0.62f))
      else -> 0f
    }

    val startWidth = minOf(screenW * 0.88f, 356.dp)
    val startHeight = minOf(screenH * 0.46f, 316.dp)
    val endWidth = 236.dp
    val endHeight = settings.capsuleHeightDp.dp

    val curWidth = lerp(startWidth, endWidth, motionT)
    val curHeight = lerp(startHeight, endHeight, motionT)
    val curCorner = lerp(32.dp, 24.dp, motionT)

    // Center-screen origin -> exact top-center capsule dock target
    val startTopYDp = ((screenH - startHeight) * 0.42f).coerceAtLeast(targetTopYDp + 72.dp)
    val curTopYDp = lerp(startTopYDp, targetTopYDp, motionT)

    // Morph style physics:
    // 0: Liquid Suction | 1: Magnetic Vortex Spin | 2: 3D Glass Fold | 3: Particle Scatter Burst
    val flightStretch = sin(motionT * PI).toFloat()
    val scaleX = when (morphStyle) {
      1 -> 1f - 0.08f * flightStretch
      2 -> 1f - 0.03f * flightStretch
      3 -> 1f - 0.11f * flightStretch
      else -> 1f - 0.055f * flightStretch
    }
    val scaleY = when (morphStyle) {
      1 -> 1f - 0.04f * flightStretch
      2 -> 1f + 0.04f * flightStretch
      3 -> 1f + 0.09f * flightStretch
      else -> 1f + 0.075f * flightStretch
    }
    val rotZDeg = if (morphStyle == 1) -14f * flightStretch else 0f
    val rotXDeg = if (morphStyle == 2) 28f * flightStretch else 0f

    // Content crossfade: Expanded card UI fades out smoothly as compact capsule UI fades in
    val appControlsAlpha = (1f - (rawT / 0.46f).pow(1.25f)).coerceIn(0f, 1f)
    val miniCapsuleContentAlpha = ((rawT - 0.32f) / 0.36f).coerceIn(0f, 1f)

    val artSize = lerp(92.dp, 28.dp, motionT)
    val artCorner = lerp(22.dp, 8.dp, motionT)

    val progressFraction = if (morphState.durationMs > 0L) {
      (morphState.currentPositionMs.toFloat() / morphState.durationMs.toFloat()).coerceIn(0.06f, 0.96f)
    } else {
      0.42f
    }

    // 1. Subtle radial suction backdrop scrim + style-specific VFX (Comet / Vortex / 3D Beam / Particles)
    Canvas(modifier = Modifier.fillMaxSize()) {
      if (scrimAlpha > 0.005f) {
        drawRect(color = Color.Black.copy(alpha = scrimAlpha))
      }

      val centerX = size.width / 2f
      val curTopPx = with(density) { curTopYDp.toPx() }
      val curHeightPx = with(density) { curHeight.toPx() }
      val curWidthPx = with(density) { curWidth.toPx() }
      val curCenterY = curTopPx + curHeightPx / 2f
      val endWPx = with(density) { endWidth.toPx() }
      val endHPx = with(density) { endHeight.toPx() }
      val targetTopPx = with(density) { targetTopYDp.toPx() }
      val dockCenterY = targetTopPx + endHPx / 2f

      when (morphStyle) {
        1 -> {
          // Magnetic Vortex Spin: orbiting spiral glow arcs + energy nodes converging upward
          if (rawT in 0.06f..0.86f) {
            val vortexEnv = sin(((rawT - 0.06f) / 0.80f).coerceIn(0f, 1f) * PI).toFloat()
            val orbitRadiusX = curWidthPx * 0.56f
            val orbitRadiusY = curHeightPx * 0.62f
            val baseAngle = rawT * 520f
            for (ring in 0..1) {
              val ringScale = 1f + ring * 0.18f
              val rx = orbitRadiusX * ringScale
              val ry = orbitRadiusY * ringScale
              drawArc(
                brush = Brush.sweepGradient(
                  colors = listOf(Color.Transparent, accentColor.copy(alpha = 0.72f * vortexEnv), brandAccent.copy(alpha = 0.45f * vortexEnv), Color.Transparent),
                  center = Offset(centerX, curCenterY)
                ),
                startAngle = baseAngle + ring * 180f,
                sweepAngle = 135f,
                useCenter = false,
                topLeft = Offset(centerX - rx, curCenterY - ry),
                size = Size(rx * 2f, ry * 2f),
                style = Stroke(width = (3.2f - ring * 1f).dp.toPx(), cap = StrokeCap.Round)
              )
            }
            for (orb in 0 until 6) {
              val theta = Math.toRadians((baseAngle + orb * 60f).toDouble())
              val orbX = centerX + (cos(theta).toFloat() * orbitRadiusX * 0.92f)
              val orbY = curCenterY + (sin(theta).toFloat() * orbitRadiusY * 0.72f)
              drawCircle(
                color = (if (orb % 2 == 0) accentColor else brandAccent).copy(alpha = 0.85f * vortexEnv),
                radius = (4.5f - (orb % 2) * 1.3f).dp.toPx(),
                center = Offset(orbX, orbY)
              )
            }
          }
        }
        2 -> {
          // 3D Glass Fold: luminous vertical reflection ribbon rising with perspective fold
          if (rawT in 0.08f..0.86f) {
            val foldEnv = sin(((rawT - 0.08f) / 0.78f).coerceIn(0f, 1f) * PI).toFloat()
            val beamWidth = curWidthPx * 0.96f
            val beamHeight = curHeightPx * 1.45f
            drawRoundRect(
              brush = Brush.linearGradient(
                colors = listOf(
                  Color.Transparent,
                  Color.White.copy(alpha = 0.22f * foldEnv),
                  accentColor.copy(alpha = 0.28f * foldEnv),
                  Color.Transparent
                ),
                start = Offset(centerX - beamWidth / 2f, curCenterY - beamHeight * 0.35f),
                end = Offset(centerX + beamWidth / 2f, curCenterY + beamHeight * 0.65f)
              ),
              topLeft = Offset(centerX - beamWidth / 2f, curCenterY - beamHeight * 0.3f),
              size = Size(beamWidth, beamHeight),
              cornerRadius = CornerRadius(curWidthPx * 0.22f, curWidthPx * 0.22f)
            )
          }
        }
        3 -> {
          // Particle Scatter Burst: 14 glowing sparks bursting outward & snapping into capsule dock
          if (rawT in 0.05f..0.90f) {
            val scatterProgress = ((rawT - 0.05f) / 0.85f).coerceIn(0f, 1f)
            val scatterArc = sin(scatterProgress * PI).toFloat()
            val spreadDist = with(density) { 126.dp.toPx() } * scatterArc
            for (i in 0 until 14) {
              val angleRad = (i * (2.0 * PI / 14.0)) + (scatterProgress * 1.35)
              val dirX = cos(angleRad).toFloat()
              val dirY = sin(angleRad).toFloat()
              val originX = centerX + dirX * (curWidthPx * 0.42f * (1f - scatterProgress))
              val originY = curCenterY + dirY * (curHeightPx * 0.38f * (1f - scatterProgress))
              val pX = originX + dirX * spreadDist + (centerX - originX) * scatterProgress
              val pY = originY + dirY * spreadDist * 0.68f + (dockCenterY - originY) * scatterProgress.pow(1.15f)
              val pAlpha = (sin(scatterProgress * PI).toFloat() * 0.95f).coerceIn(0f, 1f)
              val pRadius = with(density) { (3.8f - (i % 3) * 0.8f).dp.toPx() }
              drawCircle(
                color = if (i % 3 == 0) Color.White.copy(alpha = pAlpha * 0.85f)
                else if (i % 2 == 0) accentColor.copy(alpha = pAlpha)
                else brandAccent.copy(alpha = pAlpha),
                radius = pRadius,
                center = Offset(pX, pY)
              )
            }
          }
        }
        else -> {
          // 0: Classic Liquid Suction comet trail below ascending capsule
          if (rawT in 0.10f..0.84f) {
            val trailIntensity = sin(((rawT - 0.10f) / 0.74f).coerceIn(0f, 1f) * PI).toFloat()
            val trailLength = curHeightPx * (1.2f + 1.8f * flightPhase)
            drawRoundRect(
              brush = Brush.verticalGradient(
                colors = listOf(
                  accentColor.copy(alpha = 0.28f * trailIntensity),
                  brandAccent.copy(alpha = 0.14f * trailIntensity),
                  Color.Transparent
                ),
                startY = curCenterY,
                endY = curCenterY + trailLength
              ),
              topLeft = Offset(centerX - curWidthPx * 0.36f, curCenterY),
              size = Size(curWidthPx * 0.72f, trailLength),
              cornerRadius = CornerRadius(curWidthPx * 0.3f, curWidthPx * 0.3f)
            )
          }
        }
      }

      // Magnetic dock ripple at impact (0.74 -> 1.00)
      if (rawT >= 0.74f) {
        val rippleT = ((rawT - 0.74f) / 0.26f).coerceIn(0f, 1f)
        val rippleAlpha = (1f - rippleT) * 0.75f
        val expandX = endWPx * (0.28f * rippleT)
        val expandY = endHPx * (0.65f * rippleT)
        val rippleW = endWPx + expandX
        val rippleH = endHPx + expandY
        drawRoundRect(
          color = accentColor.copy(alpha = rippleAlpha),
          topLeft = Offset(
            centerX - rippleW / 2f,
            targetTopPx + endHPx / 2f - rippleH / 2f
          ),
          size = Size(rippleW, rippleH),
          cornerRadius = CornerRadius(rippleH / 2f, rippleH / 2f),
          style = Stroke(width = (3.5f - 2.2f * rippleT).dp.toPx())
        )
      }
    }

    // 2. Morphing App-to-Capsule Card
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(top = curTopYDp),
      contentAlignment = Alignment.TopCenter
    ) {
      Surface(
        modifier = Modifier
          .testTag("app_morph_pill_surface")
          .width(curWidth)
          .height(curHeight)
          .graphicsLayer {
            this.scaleX = scaleX
            this.scaleY = scaleY
            this.rotationZ = rotZDeg
            this.rotationX = rotXDeg
            if (morphStyle == 2) {
              this.cameraDistance = 12f * density.density
            }
            this.alpha = handoffAlpha
          }
          .shadow(
            elevation = lerp(28.dp, 18.dp, motionT),
            shape = RoundedCornerShape(curCorner),
            spotColor = accentColor.copy(alpha = 0.58f),
            ambientColor = brandAccent.copy(alpha = 0.32f)
          )
          .clip(RoundedCornerShape(curCorner))
          .background(Color(0xFF0E0D11))
          .background(
            Brush.verticalGradient(
              colors = listOf(
                brandAccent.copy(alpha = 0.22f * (1f - motionT * 0.55f)),
                Color(0xFF0E0D11),
                accentColor.copy(alpha = 0.14f)
              )
            )
          )
          .border(
            width = 1.25.dp,
            brush = Brush.linearGradient(
              colors = listOf(
                accentColor.copy(alpha = 0.78f),
                brandAccent.copy(alpha = 0.55f),
                Color.White.copy(alpha = 0.24f)
              )
            ),
            shape = RoundedCornerShape(curCorner)
          ),
        color = Color.Transparent,
        shape = RoundedCornerShape(curCorner)
      ) {
        Box(modifier = Modifier.fillMaxSize()) {
          // Specular diagonal glass sweep for 3D Glass Fold style
          if (morphStyle == 2 && rawT in 0.08f..0.85f) {
            val sweepPos = ((rawT - 0.08f) / 0.77f).coerceIn(0f, 1f)
            Box(
              modifier = Modifier
                .fillMaxSize()
                .background(
                  Brush.linearGradient(
                    colors = listOf(
                      Color.Transparent,
                      Color.White.copy(alpha = 0.16f * sin(sweepPos * PI).toFloat()),
                      Color.Transparent
                    ),
                    start = Offset(sweepPos * 600f - 200f, 0f),
                    end = Offset(sweepPos * 600f + 160f, 360f)
                  )
                )
            )
          }

          // Compact Dynamic Capsule layout fading IN as the card locks into its docked size
          if (miniCapsuleContentAlpha > 0.02f) {
            Row(
              modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 6.dp)
                .alpha(miniCapsuleContentAlpha),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                MorphActivityThumbnail(
                  morphState = morphState,
                  kindIcon = kindIcon,
                  accentColor = accentColor,
                  size = 28.dp,
                  cornerRadius = 8.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = morphState.trackTitle,
                    color = TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                  Text(
                    text = morphState.trackArtist,
                    color = TextSecondary,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                }
              }

              Spacer(modifier = Modifier.width(6.dp))

              when (morphState.kind) {
                MorphActivityKind.MUSIC -> {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                  ) {
                    Text(
                      text = formatMorphTime(morphState.currentPositionMs),
                      color = accentColor,
                      fontSize = 11.sp,
                      fontWeight = FontWeight.Bold
                    )
                    MiniWaveformVisualizer(
                      isPlaying = true,
                      color = accentColor,
                      styleIndex = settings.visualizerStyleIndex,
                      barCount = 4,
                      width = 18.dp,
                      height = 14.dp
                    )
                  }
                }
                MorphActivityKind.RECORDER -> {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                  ) {
                    Box(
                      modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFFF453A))
                    )
                    Text(
                      text = morphState.badgeText.ifBlank { "REC" },
                      color = Color(0xFFFF453A),
                      fontSize = 11.sp,
                      fontWeight = FontWeight.ExtraBold
                    )
                  }
                }
                else -> {
                  Box(
                    modifier = Modifier
                      .clip(RoundedCornerShape(8.dp))
                      .background(accentColor.copy(alpha = 0.20f))
                      .padding(horizontal = 7.dp, vertical = 2.dp)
                  ) {
                    Text(
                      text = morphState.badgeText.ifBlank { morphState.sourceAppName },
                      color = accentColor,
                      fontSize = 11.sp,
                      fontWeight = FontWeight.ExtraBold,
                      maxLines = 1
                    )
                  }
                }
              }
            }
          }

          // Expanded App Card layout collapsing seamlessly into the pill
          if (appControlsAlpha > 0.02f) {
            Column(
              modifier = Modifier
                .fillMaxSize()
                .padding(
                  horizontal = lerp(20.dp, 12.dp, suctionPhase),
                  vertical = lerp(18.dp, 8.dp, suctionPhase)
                )
                .alpha(appControlsAlpha),
              verticalArrangement = Arrangement.SpaceBetween
            ) {
              // Top App Source Pill + Live Indicator
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Row(
                  modifier = Modifier
                    .clip(CircleShape)
                    .background(brandAccent.copy(alpha = 0.18f))
                    .border(1.dp, brandAccent.copy(alpha = 0.45f), CircleShape)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                  Icon(
                    imageVector = kindIcon,
                    contentDescription = null,
                    tint = brandAccent,
                    modifier = Modifier.size(13.dp)
                  )
                  Text(
                    text = morphState.sourceAppName.ifBlank { "Dynamic Capsule" },
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                  )
                }

                Icon(
                  imageVector = if (morphState.kind == MorphActivityKind.MUSIC) Icons.Default.GraphicEq else kindIcon,
                  contentDescription = null,
                  tint = accentColor,
                  modifier = Modifier.size(18.dp)
                )
              }

              // Middle Art/Icon + Primary Activity Info
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
              ) {
                MorphActivityThumbnail(
                  morphState = morphState,
                  kindIcon = kindIcon,
                  accentColor = accentColor,
                  size = artSize,
                  cornerRadius = artCorner
                )

                Column(
                  modifier = Modifier.weight(1f),
                  verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                  Text(
                    text = morphState.trackTitle,
                    color = TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                  )
                  Text(
                    text = morphState.trackArtist,
                    color = TextSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                  Text(
                    text = morphStatusLabel,
                    color = accentColor.copy(alpha = 0.90f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                  )
                }
              }

              // Bottom Telemetry / Progress & Controls collapsing into capsule
              if (morphState.kind == MorphActivityKind.MUSIC) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                      modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                    ) {
                      Box(
                        modifier = Modifier
                          .fillMaxWidth(progressFraction)
                          .height(5.dp)
                          .clip(CircleShape)
                          .background(Brush.horizontalGradient(listOf(brandAccent, accentColor)))
                      )
                    }
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                      Text(
                        text = formatMorphTime(morphState.currentPositionMs),
                        color = accentColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                      )
                      Text(
                        text = formatMorphTime(morphState.durationMs.takeIf { it > 0L } ?: 200_000L),
                        color = TextSecondary,
                        fontSize = 11.sp
                      )
                    }
                  }

                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Icon(
                      imageVector = Icons.Default.SkipPrevious,
                      contentDescription = null,
                      tint = Color.White.copy(alpha = 0.85f),
                      modifier = Modifier.size(28.dp)
                    )
                    Box(
                      modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(accentColor),
                      contentAlignment = Alignment.Center
                    ) {
                      Icon(
                        imageVector = if (morphState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(26.dp)
                      )
                    }
                    Icon(
                      imageVector = Icons.Default.SkipNext,
                      contentDescription = null,
                      tint = Color.White.copy(alpha = 0.85f),
                      modifier = Modifier.size(28.dp)
                    )
                  }
                }
              } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  if (morphState.kind == MorphActivityKind.TIMER || morphState.kind == MorphActivityKind.DELIVERY) {
                    Box(
                      modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                    ) {
                      Box(
                        modifier = Modifier
                          .fillMaxWidth(progressFraction)
                          .height(6.dp)
                          .clip(CircleShape)
                          .background(Brush.horizontalGradient(listOf(brandAccent, accentColor)))
                      )
                    }
                  }
                  Row(
                    modifier = Modifier
                      .fillMaxWidth()
                      .clip(RoundedCornerShape(14.dp))
                      .background(accentColor.copy(alpha = 0.16f))
                      .border(1.dp, accentColor.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                      .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                  ) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                      Icon(
                        imageVector = if (morphState.kind == MorphActivityKind.TIMER) Icons.Default.Timer else kindIcon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                      )
                      Text(
                        text = when (morphState.kind) {
                          MorphActivityKind.NAVIGATION -> "تتبع المسار بالخلفية"
                          MorphActivityKind.TIMER -> "استمرار العد داخل الكبسولة"
                          MorphActivityKind.RECORDER -> "التسجيل مستمر بأمان"
                          MorphActivityKind.DELIVERY -> "متابعة مباشرة للطلب"
                          MorphActivityKind.MUSIC -> ""
                        },
                        color = TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                      )
                    }
                    Text(
                      text = morphState.badgeText.ifBlank { "نشط" },
                      color = accentColor,
                      fontSize = 14.sp,
                      fontWeight = FontWeight.ExtraBold
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun MorphActivityThumbnail(
  morphState: AppToCapsuleMorphState,
  kindIcon: ImageVector,
  accentColor: Color,
  size: androidx.compose.ui.unit.Dp,
  cornerRadius: androidx.compose.ui.unit.Dp
) {
  val shape = RoundedCornerShape(cornerRadius)
  if (morphState.albumArt != null) {
    Image(
      bitmap = morphState.albumArt.asImageBitmap(),
      contentDescription = morphState.trackTitle,
      contentScale = ContentScale.Crop,
      modifier = Modifier
        .size(size)
        .clip(shape)
        .border(1.dp, accentColor.copy(alpha = 0.78f), shape)
    )
  } else {
    Box(
      modifier = Modifier
        .size(size)
        .clip(shape)
        .background(
          Brush.linearGradient(
            listOf(
              accentColor.copy(alpha = 0.35f),
              Color(0xFF1A1D28)
            )
          )
        )
        .border(1.dp, accentColor.copy(alpha = 0.65f), shape),
      contentAlignment = Alignment.Center
    ) {
      Icon(
        imageVector = kindIcon,
        contentDescription = null,
        tint = accentColor,
        modifier = Modifier.size(size * 0.52f)
      )
    }
  }
}

private fun formatMorphTime(ms: Long): String {
  val totalSeconds = (ms.coerceAtLeast(0L) / 1000L).toInt()
  val mins = totalSeconds / 60
  val secs = totalSeconds % 60
  return String.format(Locale.US, "%d:%02d", mins, secs)
}
