package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Shared accent + deep tinted background palette for each weather widget so Home visuals,
 * Bottom Sheet, and Full-Screen views maintain one cohesive identity.
 */
data class WidgetVisualPalette(
  val accent: Color,
  val secondaryAccent: Color,
  val deepBg: Color,
  val elevatedSurface: Color,
)

fun widgetPaletteFor(key: String): WidgetVisualPalette {
  val baseDark = Color(0xFF0B1018)
  val baseSurface = Color(0xFF141C28)
  val (accent, secondary) = when (key) {
    "RAIN" -> Color(0xFF63C5FF) to Color(0xFF2B8EDB)
    "WIND" -> Color(0xFF9ACBFF) to Color(0xFF67E8F9)
    "UV" -> Color(0xFFFFCA28) to Color(0xFFFF8A3D)
    "HUMIDITY" -> Color(0xFF7AD7F0) to Color(0xFF38BDF8)
    "PRESSURE" -> Color(0xFFC4B5FD) to Color(0xFF8B5CF6)
    "VISIBILITY" -> Color(0xFFA5D6A7) to Color(0xFF6EE7B7)
    "APPARENT_TEMP" -> Color(0xFFFFB74D) to Color(0xFF64B5F6)
    "SUN" -> Color(0xFFFFD54F) to Color(0xFFFF9E64)
    else -> Color(0xFF9ACBFF) to Color(0xFF63C5FF)
  }
  return WidgetVisualPalette(
    accent = accent,
    secondaryAccent = secondary,
    deepBg = lerp(baseDark, accent, 0.085f),
    elevatedSurface = lerp(baseSurface, accent, 0.07f),
  )
}

/**
 * Two-layer Home widget mini visuals (EB1 + EB2 + B1):
 * - Layer 1 (Entry): driven by [entryProgress] (0f..1f spring with slight bounce) each time the
 *   widget enters the viewport.
 * - Layer 2 (Ambient): driven by the single shared [ambientPhase] (0f..1f) clock from Home.
 *   Static readings NEVER spin or oscillate as if changing (EB2); continuous motion is strictly
 *   ambient or proportional to the real reading.
 */

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RainMiniVisual(
  rainProb: Int,
  modifier: Modifier = Modifier,
  animationsEnabled: Boolean = true,
  isResumed: Boolean = true,
  ambientPhase: Float = 0f,
  entryProgress: Float = 1f,
) {
  val targetFraction = (rainProb / 100f).coerceIn(0f, 1f).coerceAtLeast(0.05f)
  val entryScaled = (targetFraction * entryProgress.coerceIn(0f, 1.08f)).coerceIn(0.04f, 1f)
  val animatedProgress by animateFloatAsState(
    targetValue = entryScaled,
    animationSpec = ClimaMotion.spatialSpring(dampingRatio = 0.8f, stiffness = 260f),
    label = "rainProgress",
  )
  val runLoop = animationsEnabled && isResumed && rainProb > 0
  val waveAmp = if (runLoop) {
    0.72f + 0.28f * (0.5f + 0.5f * sin(ambientPhase * 2f * PI).toFloat())
  } else {
    if (rainProb > 0) 0.8f else 0.15f
  }
  LinearWavyProgressIndicator(
    progress = { animatedProgress },
    modifier = modifier,
    color = Color(0xFF63C5FF),
    trackColor = Color(0xFF63C5FF).copy(alpha = 0.22f),
    amplitude = { if (it > 0.05f) waveAmp else 0.15f },
    wavelength = 22.dp,
  )
}

@Composable
fun WindCompassMiniVisual(
  directionDeg: Int,
  modifier: Modifier = Modifier,
  windSpeedKmh: Double = 10.0,
  windGustsKmh: Double = windSpeedKmh,
  animationsEnabled: Boolean = true,
  isResumed: Boolean = true,
  ambientPhase: Float = 0f,
  entryProgress: Float = 1f,
) {
  // EB2: Needle points to the REAL direction. It arrives with entry spring, then ONLY exhibits
  // light tremor proportional to gust excess (zero continuous pendulum swaying).
  val gustExcess = (windGustsKmh - windSpeedKmh).coerceAtLeast(0.0).toFloat()
  val tremorAmpDeg = (gustExcess / 20f).coerceIn(0f, 1f) * 2.8f
  val tremorDeg = if (animationsEnabled && isResumed && tremorAmpDeg > 0.05f) {
    val fast = ambientPhase * 2f * PI
    (sin(fast * 7.0) * 0.65 + sin(fast * 13.0 + 1.1) * 0.35).toFloat() * tremorAmpDeg
  } else {
    0f
  }
  // Flow speed strictly proportional to real wind speed (~2 km/h nearly still, ~26+ km/h brisk).
  val flowCycles = when {
    windSpeedKmh < 3.0 -> 0.22f
    windSpeedKmh < 12.0 -> 0.7f
    windSpeedKmh < 24.0 -> 1.45f
    else -> 2.3f
  }
  val entryAngleOffset = (1f - entryProgress) * -42f

  Canvas(modifier = modifier) {
    val cx = size.width * 0.32f
    val cy = size.height / 2f
    val r = minOf(size.height * 0.44f, size.width * 0.24f).coerceAtLeast(10f)
    val accent = Color(0xFF9ACBFF)

    // Subtle compass ring
    drawCircle(
      color = accent.copy(alpha = 0.24f),
      radius = r,
      center = Offset(cx, cy),
      style = Stroke(width = 3.5f),
    )
    // Tiny north tick
    drawLine(
      color = accent.copy(alpha = 0.55f),
      start = Offset(cx, cy - r - 2f),
      end = Offset(cx, cy - r + 4f),
      strokeWidth = 2.5f,
      cap = StrokeCap.Round,
    )
    // Direction needle fixed at real angle + entry settle + gust tremor
    rotate(degrees = directionDeg.toFloat() + entryAngleOffset + tremorDeg, pivot = Offset(cx, cy)) {
      val arrow = Path().apply {
        moveTo(cx, cy - r * 0.74f)
        lineTo(cx + r * 0.36f, cy + r * 0.46f)
        lineTo(cx, cy + r * 0.18f)
        lineTo(cx - r * 0.36f, cy + r * 0.46f)
        close()
      }
      drawPath(arrow, color = accent)
    }

    // 4 subtle flow lines drifting in the wind's direction on the right side (proportional speed)
    val flowLeft = cx + r + 10f
    val flowWidth = (size.width - flowLeft - 2f).coerceAtLeast(0f)
    if (flowWidth > 18f) {
      val dirFactor = if (sin(directionDeg * PI / 180.0) >= -0.2) 1f else -1f
      val travelBase = if (animationsEnabled && isResumed) {
        (ambientPhase * flowCycles) % 1f
      } else {
        0.4f
      }
      val lineCount = 4
      val lineSpacing = size.height / (lineCount + 1f)
      val entryAlpha = entryProgress.coerceIn(0f, 1f)
      for (i in 0 until lineCount) {
        val y = lineSpacing * (i + 1f)
        val phaseShift = (travelBase + i * 0.27f) % 1f
        val normPos = if (dirFactor >= 0f) phaseShift else 1f - phaseShift
        val segLen = flowWidth * (0.28f + 0.14f * ((windSpeedKmh / 30.0).toFloat().coerceIn(0f, 1f)))
        val startX = flowLeft + normPos * (flowWidth - segLen * 0.55f) - segLen * 0.2f
        val clampedStart = startX.coerceIn(flowLeft, flowLeft + flowWidth)
        val clampedEnd = (startX + segLen).coerceIn(flowLeft, flowLeft + flowWidth)
        if (clampedEnd - clampedStart > 4f) {
          val fade = sin(phaseShift * PI).toFloat().coerceIn(0f, 1f)
          val baseAlpha = (0.18f + 0.48f * fade) * entryAlpha * (if (windSpeedKmh < 3.0) 0.55f else 1f)
          drawLine(
            color = Color(0xFF9ACBFF).copy(alpha = baseAlpha),
            start = Offset(clampedStart, y),
            end = Offset(clampedEnd, y),
            strokeWidth = 3f,
            cap = StrokeCap.Round,
          )
        }
      }
    }
  }
}

@Composable
fun UvArcMiniVisual(
  uvIndex: Double,
  modifier: Modifier = Modifier,
  animationsEnabled: Boolean = true,
  isResumed: Boolean = true,
  ambientPhase: Float = 0f,
  entryProgress: Float = 1f,
) {
  val fraction = (uvIndex / 11.0).toFloat().coerceIn(0f, 1f)
  val dotColor = when {
    uvIndex < 3.0 -> Color(0xFF66BB6A)
    uvIndex < 6.0 -> Color(0xFFFFCA28)
    uvIndex < 8.0 -> Color(0xFFFF9800)
    else -> Color(0xFFEF5350)
  }
  // Halo breathes wider and faster at higher UV readings (B1)
  val uvIntensity = (uvIndex / 10.0).toFloat().coerceIn(0.1f, 1f)
  val breathFreq = when {
    uvIndex < 3.0 -> 1f
    uvIndex < 6.0 -> 2f
    uvIndex < 8.0 -> 3f
    else -> 4f
  }
  val pulse = if (animationsEnabled && isResumed) {
    0.5f + 0.5f * sin(ambientPhase * 2f * PI * breathFreq).toFloat()
  } else 0.45f

  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    val stroke = 7f
    val arcSize = Size(w * 0.80f, h * 1.18f)
    val topLeft = Offset(w * 0.10f, h * 0.22f)
    val targetSweep = 180f * fraction.coerceAtLeast(0.06f)
    val sweep = (targetSweep * entryProgress).coerceIn(4f, 180f)

    drawArc(
      color = Color.White.copy(alpha = 0.18f),
      startAngle = 180f,
      sweepAngle = 180f,
      useCenter = false,
      topLeft = topLeft,
      size = arcSize,
      style = Stroke(width = stroke, cap = StrokeCap.Round),
    )
    drawArc(
      color = dotColor.copy(alpha = 0.88f + 0.12f * pulse),
      startAngle = 180f,
      sweepAngle = sweep,
      useCenter = false,
      topLeft = topLeft,
      size = arcSize,
      style = Stroke(width = stroke, cap = StrokeCap.Round),
    )

    val angleRad = (180.0 + sweep) * PI / 180.0
    val cx = topLeft.x + arcSize.width / 2f
    val cy = topLeft.y + arcSize.height / 2f
    val tip = Offset(
      cx + (arcSize.width / 2f * cos(angleRad)).toFloat(),
      cy + (arcSize.height / 2f * sin(angleRad)).toFloat(),
    )
    val haloMax = 10f + 14f * uvIntensity
    val haloRadius = (7f + haloMax * pulse) * entryProgress.coerceIn(0f, 1f)
    if (haloRadius > 2f) {
      drawCircle(
        brush = Brush.radialGradient(
          colors = listOf(
            dotColor.copy(alpha = (0.34f + 0.24f * uvIntensity) * (0.65f + 0.35f * pulse)),
            dotColor.copy(alpha = 0f),
          ),
          center = tip,
          radius = haloRadius,
        ),
        radius = haloRadius,
        center = tip,
      )
    }
    drawCircle(
      color = dotColor,
      radius = 5.5f,
      center = tip,
    )
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HumidityMiniVisual(
  humidityPercent: Int,
  modifier: Modifier = Modifier,
  animationsEnabled: Boolean = true,
  isResumed: Boolean = true,
  ambientPhase: Float = 0f,
  entryProgress: Float = 1f,
) {
  val targetFrac = (humidityPercent / 100f).coerceIn(0.05f, 1f)
  val animatedFrac by animateFloatAsState(
    targetValue = (targetFrac * entryProgress.coerceIn(0f, 1.08f)).coerceIn(0.04f, 1f),
    animationSpec = ClimaMotion.spatialSpring(dampingRatio = 0.8f, stiffness = 260f),
    label = "humidityProgress",
  )
  val waveAmp = if (animationsEnabled && isResumed) {
    0.58f + 0.34f * (0.5f + 0.5f * sin(ambientPhase * 2f * PI + 0.8).toFloat())
  } else {
    0.7f
  }
  LinearWavyProgressIndicator(
    progress = { animatedFrac },
    modifier = modifier,
    color = Color(0xFF7AD7F0),
    trackColor = Color(0xFF7AD7F0).copy(alpha = 0.20f),
    amplitude = { waveAmp },
    wavelength = 24.dp,
  )
}

@Composable
fun PressureMiniVisual(
  pressureHpa: Double,
  modifier: Modifier = Modifier,
  animationsEnabled: Boolean = true,
  isResumed: Boolean = true,
  ambientPhase: Float = 0f,
  entryProgress: Float = 1f,
) {
  val frac = ((pressureHpa - 980.0) / 60.0).toFloat().coerceIn(0f, 1f)
  // EB2: tiny micro-oscillation only (no large fake swings) + honest stability band chevron arrow.
  val microOscillation = if (animationsEnabled && isResumed) {
    sin(ambientPhase * 2f * PI * 2.0 + 1.4).toFloat() * 0.9f
  } else 0f
  val bandDirection = when {
    pressureHpa >= 1016.0 -> -1f // Up arrow (estable / alta)
    pressureHpa < 1005.0 -> 1f   // Down arrow (baja)
    else -> 0f                   // Flat (moderada)
  }
  val arrowShift = if (animationsEnabled && isResumed) {
    sin(ambientPhase * 2f * PI).toFloat() * 3.5f * (if (bandDirection == 0f) 0f else bandDirection)
  } else 0f

  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    val cx = w * 0.40f
    val cy = h * 0.82f
    val r = minOf(w * 0.34f, h * 0.72f).coerceAtLeast(12f)
    val accent = Color(0xFFD1C4E9)

    drawArc(
      color = Color(0xFFB39DDB).copy(alpha = 0.26f),
      startAngle = 190f,
      sweepAngle = 160f,
      useCenter = false,
      topLeft = Offset(cx - r, cy - r),
      size = Size(r * 2f, r * 2f),
      style = Stroke(width = 6f, cap = StrokeCap.Round),
    )
    val animatedFrac = (frac * entryProgress).coerceIn(0f, 1.04f)
    drawArc(
      color = accent.copy(alpha = 0.72f),
      startAngle = 190f,
      sweepAngle = (160f * animatedFrac).coerceIn(0f, 160f),
      useCenter = false,
      topLeft = Offset(cx - r, cy - r),
      size = Size(r * 2f, r * 2f),
      style = Stroke(width = 6f, cap = StrokeCap.Round),
    )
    val angleRad = ((190f + 160f * animatedFrac + microOscillation) * PI / 180.0)
    drawLine(
      color = accent,
      start = Offset(cx, cy),
      end = Offset(
        cx + (r * 0.86f * cos(angleRad)).toFloat(),
        cy + (r * 0.86f * sin(angleRad)).toFloat(),
      ),
      strokeWidth = 5f,
      cap = StrokeCap.Round,
    )
    drawCircle(color = accent, radius = 5f, center = Offset(cx, cy))

    // Subtle shifting stability-band chevron indicator on the right
    val arrowX = w * 0.82f
    val arrowY = h * 0.52f + arrowShift
    val chevronAlpha = (0.48f + 0.36f * (0.5f + 0.5f * sin(ambientPhase * 2f * PI).toFloat())) *
      entryProgress.coerceIn(0f, 1f)
    val arrowColor = when {
      pressureHpa >= 1016.0 -> Color(0xFFAED581)
      pressureHpa < 1005.0 -> Color(0xFFFFAB91)
      else -> accent
    }.copy(alpha = chevronAlpha)

    if (bandDirection == 0f) {
      drawLine(
        color = arrowColor,
        start = Offset(arrowX - 8f, arrowY),
        end = Offset(arrowX + 8f, arrowY),
        strokeWidth = 4f,
        cap = StrokeCap.Round,
      )
    } else {
      val path = Path().apply {
        val dy = if (bandDirection < 0f) -6f else 6f
        moveTo(arrowX - 7f, arrowY - dy * 0.5f)
        lineTo(arrowX, arrowY + dy)
        lineTo(arrowX + 7f, arrowY - dy * 0.5f)
      }
      drawPath(
        path = path,
        color = arrowColor,
        style = Stroke(width = 4f, cap = StrokeCap.Round, join = StrokeJoin.Round),
      )
    }
  }
}

@Composable
fun VisibilityMiniVisual(
  visibilityKm: Double,
  modifier: Modifier = Modifier,
  animationsEnabled: Boolean = true,
  isResumed: Boolean = true,
  ambientPhase: Float = 0f,
  entryProgress: Float = 1f,
) {
  val activeBars = when {
    visibilityKm >= 16.0 -> 4
    visibilityKm >= 9.0 -> 3
    visibilityKm >= 4.0 -> 2
    else -> 1
  }
  // Fog density inversely proportional to visibility km (B1)
  val fogDensity = (1f - (visibilityKm / 18.0).toFloat()).coerceIn(0.06f, 0.72f)
  val drift = if (animationsEnabled && isResumed) ambientPhase else 0.35f

  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    val barW = w / 7.5f
    val gap = barW * 0.52f
    val startX = 2f
    for (i in 0 until 4) {
      // Staggered wave entrance from left to right
      val localEntry = ((entryProgress * 1.45f) - i * 0.14f).coerceIn(0f, 1.08f)
      val barH = (h * (0.34f + i * 0.18f)) * localEntry.coerceIn(0.08f, 1.08f)
      val x = startX + i * (barW + gap)
      val color = if (i < activeBars) Color(0xFFA5D6A7) else Color.White.copy(alpha = 0.18f)
      drawRoundRect(
        color = color,
        topLeft = Offset(x, (h - barH).coerceAtLeast(0f)),
        size = Size(barW, barH.coerceAtMost(h)),
        cornerRadius = CornerRadius(barW / 2f, barW / 2f),
      )
    }

    // Drifting fog band over the visual (barely visible at high km, denser when hazy)
    clipRect(0f, 0f, w, h) {
      val fogCenter1 = ((drift * w * 1.4f) - w * 0.2f)
      val fogRadius1 = w * 0.42f
      drawCircle(
        brush = Brush.radialGradient(
          colors = listOf(
            Color(0xFFDCEFE0).copy(alpha = fogDensity * 0.65f),
            Color.Transparent,
          ),
          center = Offset(fogCenter1, h * 0.55f),
          radius = fogRadius1,
        ),
        radius = fogRadius1,
        center = Offset(fogCenter1, h * 0.55f),
      )
      val fogCenter2 = w - (((drift + 0.45f) % 1f) * w * 1.3f - w * 0.15f)
      val fogRadius2 = w * 0.34f
      drawCircle(
        brush = Brush.radialGradient(
          colors = listOf(
            Color(0xFFE6F4E8).copy(alpha = fogDensity * 0.48f),
            Color.Transparent,
          ),
          center = Offset(fogCenter2, h * 0.32f),
          radius = fogRadius2,
        ),
        radius = fogRadius2,
        center = Offset(fogCenter2, h * 0.32f),
      )
    }
  }
}

@Composable
fun ApparentTempMiniVisual(
  apparentC: Double,
  personalC: Double,
  modifier: Modifier = Modifier,
  animationsEnabled: Boolean = true,
  isResumed: Boolean = true,
  ambientPhase: Float = 0f,
  entryProgress: Float = 1f,
) {
  val diff = (personalC - apparentC).toFloat()
  val pulse = if (animationsEnabled && isResumed) {
    0.5f + 0.5f * sin(ambientPhase * 2f * PI).toFloat()
  } else 0.5f

  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    val midY = h * 0.52f
    drawLine(
      color = Color.White.copy(alpha = 0.22f),
      start = Offset(4f, midY),
      end = Offset(w - 4f, midY),
      strokeWidth = 6f,
      cap = StrokeCap.Round,
    )
    // Neutral center reference tick
    drawLine(
      color = Color.White.copy(alpha = 0.34f),
      start = Offset(w * 0.5f, midY - 6f),
      end = Offset(w * 0.5f, midY + 6f),
      strokeWidth = 2.5f,
      cap = StrokeCap.Round,
    )

    val centerX = w * 0.5f
    val targetShift = (diff / 6f).coerceIn(-1f, 1f) * (w * 0.38f)
    val shift = targetShift * entryProgress
    val color = when {
      diff < 0f -> Color(0xFF64B5F6)
      diff > 0f -> Color(0xFFFFB74D)
      else -> Color(0xFFAED581)
    }
    val dotCenter = Offset(centerX + shift, midY)

    // Two expanding heat/cold ripples from the active marker (B1)
    val entryAlpha = entryProgress.coerceIn(0f, 1f)
    if (animationsEnabled && isResumed && entryAlpha > 0.2f) {
      for (rIdx in 0..1) {
        val rp = (ambientPhase + rIdx * 0.5f) % 1f
        val rippleR = 7f + rp * 20f
        val rippleAlpha = (1f - rp) * 0.42f * entryAlpha
        drawCircle(
          color = color.copy(alpha = rippleAlpha),
          radius = rippleR,
          center = dotCenter,
          style = Stroke(width = 2.2f),
        )
      }
    } else {
      drawCircle(
        color = color.copy(alpha = 0.24f),
        radius = 12f,
        center = dotCenter,
      )
    }
    drawCircle(color = color, radius = 7.5f + 1.0f * pulse, center = dotCenter)
  }
}

@Composable
fun SunArcMiniVisual(
  sunriseMinutes: Int,
  sunsetMinutes: Int,
  currentMinutes: Int,
  modifier: Modifier = Modifier,
  animationsEnabled: Boolean = true,
  isResumed: Boolean = true,
  ambientPhase: Float = 0f,
  entryProgress: Float = 1f,
) {
  val span = (sunsetMinutes - sunriseMinutes).coerceAtLeast(60)
  val targetProgress = ((currentMinutes - sunriseMinutes).toFloat() / span.toFloat()).coerceIn(0f, 1f)
  val currentArcProgress = (targetProgress * entryProgress).coerceIn(0f, 1f)
  val isDaytime = currentMinutes in sunriseMinutes..sunsetMinutes
  val pulse = if (animationsEnabled && isResumed) {
    0.5f + 0.5f * sin(ambientPhase * 2f * PI).toFloat()
  } else 0.5f

  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    val horizonY = h * 0.80f
    drawLine(
      color = Color.White.copy(alpha = 0.24f),
      start = Offset(0f, horizonY),
      end = Offset(w, horizonY),
      strokeWidth = 3f,
      cap = StrokeCap.Round,
    )
    val arcW = w * 0.86f
    val arcH = h * 1.15f
    val left = (w - arcW) / 2f
    val top = horizonY - arcH / 2f
    drawArc(
      color = Color(0xFFFFCA64).copy(alpha = 0.24f),
      startAngle = 180f,
      sweepAngle = 180f,
      useCenter = false,
      topLeft = Offset(left, top),
      size = Size(arcW, arcH),
      style = Stroke(width = 4.5f, cap = StrokeCap.Round),
    )
    // Traversed glowing trail arc
    drawArc(
      color = if (isDaytime) Color(0xFFFFD54F).copy(alpha = 0.85f) else Color(0xFF9FA8DA).copy(alpha = 0.55f),
      startAngle = 180f,
      sweepAngle = 180f * currentArcProgress,
      useCenter = false,
      topLeft = Offset(left, top),
      size = Size(arcW, arcH),
      style = Stroke(width = 5f, cap = StrokeCap.Round),
    )
    val angleRad = (180.0 + 180.0 * currentArcProgress) * PI / 180.0
    val cx = left + arcW / 2f
    val cy = top + arcH / 2f
    val sunCenter = Offset(
      cx + ((arcW / 2f) * cos(angleRad)).toFloat(),
      cy + ((arcH / 2f) * sin(angleRad)).toFloat(),
    )
    val markerColor = if (isDaytime) Color(0xFFFFD54F) else Color(0xFF9FA8DA)
    val haloRadius = 15f + 7f * pulse
    drawCircle(
      brush = Brush.radialGradient(
        colors = listOf(
          markerColor.copy(alpha = 0.36f + 0.20f * pulse),
          Color.Transparent,
        ),
        center = sunCenter,
        radius = haloRadius,
      ),
      radius = haloRadius,
      center = sunCenter,
    )
    drawCircle(
      color = markerColor,
      radius = 8.0f + 0.8f * pulse,
      center = sunCenter,
    )
  }
}
