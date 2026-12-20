package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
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
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Shared frame-rate clock for the single active full-screen hero scene.
 * Immediately cancels frame callbacks when [isAnimating] becomes false (collapse, exit, background,
 * or system animator duration scale == 0).
 */
@Composable
fun rememberHeroSceneTimeSec(isAnimating: Boolean): FloatState {
  val timeSec = remember { mutableFloatStateOf(0f) }
  LaunchedEffect(isAnimating) {
    if (!isAnimating) return@LaunchedEffect
    var lastNs = 0L
    while (true) {
      withFrameNanos { frameNs ->
        if (lastNs != 0L) {
          val dt = ((frameNs - lastNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
          timeSec.floatValue += dt
        }
        lastNs = frameNs
      }
    }
  }
  return timeSec
}

private data class WindSeed(val x: Float, val y: Float, val len: Float, val speedMul: Float, val alpha: Float)

/**
 * Priority 1 — WIND:
 * - Large expressive compass/vane arriving at real direction with gust-only tremor (EB2).
 * - 72 directional flow particles/lines streaming strictly along [directionDeg] at speed scaled by
 *   [windSpeedKmh].
 */
@Composable
fun WindHeroScene(
  directionDeg: Int,
  windSpeedKmh: Double,
  windGustsKmh: Double,
  entryProgress: Float,
  isAnimating: Boolean,
  modifier: Modifier = Modifier,
) {
  val timeState = rememberHeroSceneTimeSec(isAnimating)
  val textMeasurer = rememberTextMeasurer()
  val seeds = remember {
    val rng = Random(4021)
    List(72) {
      WindSeed(
        x = rng.nextFloat(),
        y = rng.nextFloat(),
        len = 24f + rng.nextFloat() * 58f,
        speedMul = 0.65f + rng.nextFloat() * 0.9f,
        alpha = 0.16f + rng.nextFloat() * 0.42f,
      )
    }
  }

  val speedPxPerSec = (18f + (windSpeedKmh.toFloat().coerceIn(0f, 65f) * 5.2f))
  val gustExcess = (windGustsKmh - windSpeedKmh).coerceAtLeast(0.0).toFloat()
  val tremorAmp = (gustExcess / 22f).coerceIn(0f, 1f) * 4.0f
  val dirRad = ((directionDeg - 90) * PI / 180.0)
  val dx = cos(dirRad).toFloat()
  val dy = sin(dirRad).toFloat()

  Canvas(modifier = modifier.fillMaxSize()) {
    val t = timeState.floatValue
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    val cy = h * 0.52f
    val radius = minOf(w, h) * 0.34f

    // 72 directional streamlines moving along the real wind angle
    val travelDist = t * speedPxPerSec
    for (i in seeds.indices) {
      val s = seeds[i]
      val rawX = (s.x * w + dx * travelDist * s.speedMul) % (w + 160f)
      val rawY = (s.y * h + dy * travelDist * s.speedMul) % (h + 160f)
      val px = if (rawX < -80f) rawX + w + 160f else rawX - 80f
      val py = if (rawY < -80f) rawY + h + 160f else rawY - 80f
      val segLen = s.len * (0.55f + 0.7f * (windSpeedKmh.toFloat() / 35f).coerceIn(0f, 1f))
      drawLine(
        color = Color(0xFF9ACBFF).copy(alpha = s.alpha * entryProgress.coerceIn(0f, 1f)),
        start = Offset(px, py),
        end = Offset(px + dx * segLen, py + dy * segLen),
        strokeWidth = 2.6f,
        cap = StrokeCap.Round,
      )
    }

    // Soft radial focus behind compass
    drawCircle(
      brush = Brush.radialGradient(
        colors = listOf(Color(0xFF67E8F9).copy(alpha = 0.16f), Color.Transparent),
        center = Offset(cx, cy),
        radius = radius * 1.55f,
      ),
      radius = radius * 1.55f,
      center = Offset(cx, cy),
    )

    // Compass outer dial + degree ticks
    drawCircle(
      color = Color(0xFF9ACBFF).copy(alpha = 0.24f),
      radius = radius,
      center = Offset(cx, cy),
      style = Stroke(width = 4f),
    )
    drawCircle(
      color = Color.White.copy(alpha = 0.08f),
      radius = radius * 0.78f,
      center = Offset(cx, cy),
      style = Stroke(width = 2f),
    )
    for (deg in 0 until 360 step 15) {
      val rad = (deg - 90) * PI / 180.0
      val isMajor = deg % 90 == 0
      val inner = radius * if (isMajor) 0.84f else 0.91f
      drawLine(
        color = if (isMajor) Color(0xFF9ACBFF).copy(alpha = 0.85f) else Color.White.copy(alpha = 0.26f),
        start = Offset(cx + (inner * cos(rad)).toFloat(), cy + (inner * sin(rad)).toFloat()),
        end = Offset(cx + (radius * cos(rad)).toFloat(), cy + (radius * sin(rad)).toFloat()),
        strokeWidth = if (isMajor) 4f else 2f,
        cap = StrokeCap.Round,
      )
    }

    // Cardinal labels N / E / S / O
    val labelStyle = TextStyle(color = Color.White.copy(alpha = 0.72f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    val labels = listOf("N" to -90.0, "E" to 0.0, "S" to 90.0, "O" to 180.0)
    labels.forEach { (txt, deg) ->
      val rad = deg * PI / 180.0
      val measured = textMeasurer.measure(txt, labelStyle)
      val lx = cx + ((radius + 20f) * cos(rad)).toFloat() - measured.size.width / 2f
      val ly = cy + ((radius + 20f) * sin(rad)).toFloat() - measured.size.height / 2f
      drawText(measured, topLeft = Offset(lx, ly))
    }

    // Fixed direction vane with spring arrival and gust-only tremor
    val tremor = if (isAnimating && tremorAmp > 0.05f) {
      (sin(t * 11f) * 0.6f + sin(t * 19f + 1.2f) * 0.4f) * tremorAmp
    } else 0f
    val arrivalOffset = (1f - entryProgress) * -55f
    rotate(degrees = directionDeg.toFloat() + arrivalOffset + tremor, pivot = Offset(cx, cy)) {
      val tail = Path().apply {
        moveTo(cx, cy + radius * 0.68f)
        lineTo(cx + radius * 0.14f, cy + radius * 0.1f)
        lineTo(cx - radius * 0.14f, cy + radius * 0.1f)
        close()
      }
      drawPath(tail, color = Color.White.copy(alpha = 0.32f))

      val nose = Path().apply {
        moveTo(cx, cy - radius * 0.74f)
        lineTo(cx + radius * 0.22f, cy + radius * 0.14f)
        lineTo(cx, cy - radius * 0.06f)
        lineTo(cx - radius * 0.22f, cy + radius * 0.14f)
        close()
      }
      drawPath(
        nose,
        brush = Brush.verticalGradient(
          colors = listOf(Color(0xFF67E8F9), Color(0xFF9ACBFF)),
          startY = cy - radius * 0.74f,
          endY = cy + radius * 0.14f,
        ),
      )
    }
    drawCircle(color = Color(0xFF0E1622), radius = 11f, center = Offset(cx, cy))
    drawCircle(color = Color(0xFF9ACBFF), radius = 6.5f, center = Offset(cx, cy))
  }
}

/**
 * Priority 2 — UV INDEX:
 * - Large glowing sun with pulsing concentric halos and rotating rays proportional to UV.
 * - 5-band segmented UV ring highlighting the current UV category.
 */
@Composable
fun UvHeroScene(
  uvIndex: Double,
  entryProgress: Float,
  isAnimating: Boolean,
  modifier: Modifier = Modifier,
) {
  val timeState = rememberHeroSceneTimeSec(isAnimating)
  val uvIntensity = (uvIndex / 11.0).toFloat().coerceIn(0.08f, 1f)
  val activeColor = uvColorFor(uvIndex)
  val segmentColors = listOf(
    Color(0xFF66BB6A),
    Color(0xFFFFCA28),
    Color(0xFFFF9800),
    Color(0xFFEF5350),
    Color(0xFFAB47BC),
  )

  Canvas(modifier = modifier.fillMaxSize()) {
    val t = timeState.floatValue
    val cx = size.width * 0.5f
    val cy = size.height * 0.52f
    val ringR = minOf(size.width, size.height) * 0.36f
    val pulseSpeed = 1.6f + uvIntensity * 2.8f
    val pulse = 0.5f + 0.5f * sin(t * pulseSpeed)

    // Pulsing solar halos (radial gradients — zero RenderEffect blur)
    val haloOuterR = ringR * (0.95f + 0.30f * uvIntensity + 0.14f * pulse)
    drawCircle(
      brush = Brush.radialGradient(
        colors = listOf(
          activeColor.copy(alpha = 0.28f + 0.18f * uvIntensity),
          activeColor.copy(alpha = 0.08f),
          Color.Transparent,
        ),
        center = Offset(cx, cy),
        radius = haloOuterR,
      ),
      radius = haloOuterR,
      center = Offset(cx, cy),
    )

    // Rotating solar rays
    val rayCount = 16
    val rotDeg = t * (6f + uvIntensity * 14f)
    rotate(degrees = rotDeg, pivot = Offset(cx, cy)) {
      val innerR = ringR * 0.44f
      for (i in 0 until rayCount) {
        val rad = (i * (360f / rayCount)) * PI / 180.0
        val extra = if (i % 2 == 0) 0.18f + 0.10f * pulse else 0.08f
        val outerR = ringR * (0.58f + extra * uvIntensity)
        drawLine(
          color = activeColor.copy(alpha = if (i % 2 == 0) 0.62f else 0.32f),
          start = Offset(cx + (innerR * cos(rad)).toFloat(), cy + (innerR * sin(rad)).toFloat()),
          end = Offset(cx + (outerR * cos(rad)).toFloat(), cy + (outerR * sin(rad)).toFloat()),
          strokeWidth = if (i % 2 == 0) 5f else 3f,
          cap = StrokeCap.Round,
        )
      }
    }

    // Core sun orb
    val orbR = ringR * (0.34f + 0.04f * pulse) * entryProgress.coerceIn(0.4f, 1.04f)
    drawCircle(
      brush = Brush.radialGradient(
        colors = listOf(Color(0xFFFFF8E1), activeColor),
        center = Offset(cx - orbR * 0.2f, cy - orbR * 0.2f),
        radius = orbR * 1.4f,
      ),
      radius = orbR,
      center = Offset(cx, cy),
    )

    // Segmented 5-band UV ring (240° sweep)
    val startBase = 150f
    val totalSweep = 240f
    val gap = 6f
    val segSweep = (totalSweep - gap * (segmentColors.size - 1)) / segmentColors.size
    val activeIdx = when {
      uvIndex < 3.0 -> 0
      uvIndex < 6.0 -> 1
      uvIndex < 8.0 -> 2
      uvIndex < 11.0 -> 3
      else -> 4
    }
    segmentColors.forEachIndexed { idx, color ->
      val segStart = startBase + idx * (segSweep + gap)
      drawArc(
        color = color.copy(alpha = if (idx <= activeIdx) 0.92f else 0.24f),
        startAngle = segStart,
        sweepAngle = segSweep,
        useCenter = false,
        topLeft = Offset(cx - ringR, cy - ringR),
        size = Size(ringR * 2f, ringR * 2f),
        style = Stroke(width = if (idx == activeIdx) 14f else 9f, cap = StrokeCap.Round),
      )
    }

    // Current UV position marker along the 240° arc
    val frac = (uvIndex / 13.0).toFloat().coerceIn(0f, 1f) * entryProgress.coerceIn(0f, 1f)
    val angleRad = (startBase + totalSweep * frac) * PI / 180.0
    val marker = Offset(
      cx + (ringR * cos(angleRad)).toFloat(),
      cy + (ringR * sin(angleRad)).toFloat(),
    )
    drawCircle(color = activeColor.copy(alpha = 0.36f), radius = 18f, center = marker)
    drawCircle(color = Color.White, radius = 9.5f, center = marker)
    drawCircle(color = activeColor, radius = 5f, center = marker)
  }
}

/**
 * Priority 3 — PRESSURE:
 * - Large manometer/barometer gauge (980..1040 hPa) with graduated ticks, spring-inertia needle,
 *   and honest stability band indicator arrow.
 */
@Composable
fun PressureHeroScene(
  pressureHpa: Double,
  entryProgress: Float,
  isAnimating: Boolean,
  modifier: Modifier = Modifier,
) {
  val timeState = rememberHeroSceneTimeSec(isAnimating)
  val textMeasurer = rememberTextMeasurer()
  val targetFrac = ((pressureHpa - 980.0) / 60.0).toFloat().coerceIn(0f, 1f)
  val bandColor = when {
    pressureHpa >= 1016.0 -> Color(0xFFAED581)
    pressureHpa < 1005.0 -> Color(0xFFFFAB91)
    else -> Color(0xFFC4B5FD)
  }

  Canvas(modifier = modifier.fillMaxSize()) {
    val t = timeState.floatValue
    val cx = size.width * 0.5f
    val cy = size.height * 0.62f
    val r = minOf(size.width * 0.40f, size.height * 0.52f)
    val startDeg = 160f
    val sweepDeg = 220f

    // Subtle atmospheric ring glow
    drawCircle(
      brush = Brush.radialGradient(
        colors = listOf(bandColor.copy(alpha = 0.16f), Color.Transparent),
        center = Offset(cx, cy),
        radius = r * 1.25f,
      ),
      radius = r * 1.25f,
      center = Offset(cx, cy),
    )

    // Base track arc
    drawArc(
      color = Color.White.copy(alpha = 0.12f),
      startAngle = startDeg,
      sweepAngle = sweepDeg,
      useCenter = false,
      topLeft = Offset(cx - r, cy - r),
      size = Size(r * 2f, r * 2f),
      style = Stroke(width = 16f, cap = StrokeCap.Round),
    )
    // Stability colored bands
    val lowEnd = (1005f - 980f) / 60f
    val highStart = (1016f - 980f) / 60f
    drawArc(
      color = Color(0xFFFFAB91).copy(alpha = 0.6f),
      startAngle = startDeg,
      sweepAngle = sweepDeg * lowEnd,
      useCenter = false,
      topLeft = Offset(cx - r, cy - r),
      size = Size(r * 2f, r * 2f),
      style = Stroke(width = 10f, cap = StrokeCap.Round),
    )
    drawArc(
      color = Color(0xFFC4B5FD).copy(alpha = 0.6f),
      startAngle = startDeg + sweepDeg * lowEnd,
      sweepAngle = sweepDeg * (highStart - lowEnd),
      useCenter = false,
      topLeft = Offset(cx - r, cy - r),
      size = Size(r * 2f, r * 2f),
      style = Stroke(width = 10f, cap = StrokeCap.Round),
    )
    drawArc(
      color = Color(0xFFAED581).copy(alpha = 0.65f),
      startAngle = startDeg + sweepDeg * highStart,
      sweepAngle = sweepDeg * (1f - highStart),
      useCenter = false,
      topLeft = Offset(cx - r, cy - r),
      size = Size(r * 2f, r * 2f),
      style = Stroke(width = 10f, cap = StrokeCap.Round),
    )

    // Graduated ticks (980..1040 every 2 hPa)
    for (hpa in 980..1040 step 2) {
      val f = (hpa - 980) / 60f
      val rad = (startDeg + f * sweepDeg) * PI / 180.0
      val isMajor = hpa % 10 == 0
      val inner = r * if (isMajor) 0.78f else 0.85f
      val outer = r * 0.92f
      drawLine(
        color = if (isMajor) Color.White.copy(alpha = 0.78f) else Color.White.copy(alpha = 0.28f),
        start = Offset(cx + (inner * cos(rad)).toFloat(), cy + (inner * sin(rad)).toFloat()),
        end = Offset(cx + (outer * cos(rad)).toFloat(), cy + (outer * sin(rad)).toFloat()),
        strokeWidth = if (isMajor) 3.5f else 2f,
        cap = StrokeCap.Round,
      )
      if (isMajor && hpa in listOf(980, 1000, 1020, 1040)) {
        val style = TextStyle(color = Color.White.copy(alpha = 0.62f), fontSize = 11.sp, fontWeight = FontWeight.Medium)
        val measured = textMeasurer.measure("$hpa", style)
        val tx = cx + (r * 0.63f * cos(rad)).toFloat() - measured.size.width / 2f
        val ty = cy + (r * 0.63f * sin(rad)).toFloat() - measured.size.height / 2f
        drawText(measured, topLeft = Offset(tx, ty))
      }
    }

    // Needle with spring entry + tiny micro-oscillation only (EB2)
    val micro = if (isAnimating) sin(t * 2.2f) * 0.85f else 0f
    val animFrac = (targetFrac * entryProgress).coerceIn(0f, 1.03f)
    val needleRad = (startDeg + sweepDeg * animFrac + micro) * PI / 180.0
    val tip = Offset(cx + (r * 0.76f * cos(needleRad)).toFloat(), cy + (r * 0.76f * sin(needleRad)).toFloat())
    val tail = Offset(cx - (r * 0.16f * cos(needleRad)).toFloat(), cy - (r * 0.16f * sin(needleRad)).toFloat())
    drawLine(
      color = bandColor,
      start = tail,
      end = tip,
      strokeWidth = 7f,
      cap = StrokeCap.Round,
    )
    drawCircle(color = Color(0xFF141826), radius = 16f, center = Offset(cx, cy))
    drawCircle(color = bandColor, radius = 9f, center = Offset(cx, cy))

    // Subtle shifting stability-band chevron beneath the dial center
    val dir = when {
      pressureHpa >= 1016.0 -> -1f
      pressureHpa < 1005.0 -> 1f
      else -> 0f
    }
    val ay = cy + r * 0.34f + if (isAnimating) sin(t * 2.4f) * 3.5f * dir else 0f
    if (dir == 0f) {
      drawLine(
        color = bandColor.copy(alpha = 0.85f),
        start = Offset(cx - 14f, ay),
        end = Offset(cx + 14f, ay),
        strokeWidth = 4.5f,
        cap = StrokeCap.Round,
      )
    } else {
      val path = Path().apply {
        val dy = dir * 10f
        moveTo(cx - 12f, ay - dy * 0.4f)
        lineTo(cx, ay + dy)
        lineTo(cx + 12f, ay - dy * 0.4f)
      }
      drawPath(
        path = path,
        color = bandColor.copy(alpha = 0.88f),
        style = Stroke(width = 4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
      )
    }
  }
}

private data class RainDropSeed(val x: Float, val y: Float, val layer: Int, val speed: Float, val length: Float)

/**
 * Priority 4 — RAIN:
 * - 3 depth-layer falling drops (96 total) with splash ripples on the ground line.
 * - Accumulating column/glass filling smoothly to [rainProb]% with living animated waves.
 * - When [rainProb] == 0 and [rainMm] <= 0.0, displays serene dry clouds with ZERO falling drops.
 */
@Composable
fun RainHeroScene(
  rainProb: Int,
  rainMm: Double,
  entryProgress: Float,
  isAnimating: Boolean,
  modifier: Modifier = Modifier,
) {
  val timeState = rememberHeroSceneTimeSec(isAnimating)
  val isRaining = rainProb > 0 || rainMm > 0.0
  val drops = remember {
    val rng = Random(8813)
    List(96) { idx ->
      val layer = idx % 3 // 0 far, 1 mid, 2 near
      RainDropSeed(
        x = rng.nextFloat(),
        y = rng.nextFloat(),
        layer = layer,
        speed = when (layer) {
          0 -> 0.55f + rng.nextFloat() * 0.2f
          1 -> 0.85f + rng.nextFloat() * 0.25f
          else -> 1.25f + rng.nextFloat() * 0.35f
        },
        length = when (layer) {
          0 -> 14f
          1 -> 22f
          else -> 32f
        },
      )
    }
  }
  val intensity = (maxOf(rainProb / 100f, (rainMm / 6.0).toFloat())).coerceIn(0f, 1f)
  val activeDropCount = if (isRaining) (18 + (78 * intensity).toInt()).coerceAtMost(96) else 0

  Canvas(modifier = modifier.fillMaxSize()) {
    val t = timeState.floatValue
    val w = size.width
    val h = size.height
    val groundY = h * 0.86f

    // Accumulating glass column on the right side
    val colW = minOf(w * 0.20f, 92f)
    val colH = h * 0.56f
    val colLeft = w * 0.68f
    val colTop = groundY - colH
    val vesselPath = Path().apply {
      addRoundRect(
        androidx.compose.ui.geometry.RoundRect(
          left = colLeft,
          top = colTop,
          right = colLeft + colW,
          bottom = colTop + colH,
          cornerRadius = CornerRadius(24f, 24f),
        ),
      )
    }

    // Soft organic clouds along the top
    val driftX = if (isAnimating) sin(t * 0.45f) * 14f else 0f
    val cloudColor = if (isRaining) Color(0xFF47607A) else Color(0xFF7FA6C7)
    val puffs = listOf(
      Triple(0.18f, 0.22f, 64f),
      Triple(0.28f, 0.19f, 76f),
      Triple(0.39f, 0.23f, 58f),
      Triple(0.72f, 0.20f, 62f),
    )
    puffs.forEachIndexed { idx, (fx, fy, fr) ->
      val px = w * fx + driftX * (if (idx % 2 == 0) 1f else -0.7f)
      val py = h * fy
      drawCircle(
        brush = Brush.radialGradient(
          colors = listOf(cloudColor.copy(alpha = 0.52f), Color.Transparent),
          center = Offset(px, py),
          radius = fr * 1.45f,
        ),
        radius = fr * 1.45f,
        center = Offset(px, py),
      )
    }

    // Falling raindrops across 3 depth layers (only if raining)
    for (i in 0 until activeDropCount) {
      val d = drops[i]
      val fallRange = (groundY - h * 0.16f).coerceAtLeast(100f)
      val cycle = (d.y + t * d.speed * (0.65f + intensity * 0.9f)) % 1f
      val px = (d.x * w * 0.94f) + (cycle * -14f)
      val py = h * 0.16f + cycle * fallRange
      val layerAlpha = when (d.layer) {
        0 -> 0.24f
        1 -> 0.44f
        else -> 0.72f
      } * entryProgress.coerceIn(0f, 1f)
      val stroke = when (d.layer) {
        0 -> 1.8f
        1 -> 2.6f
        else -> 3.6f
      }
      drawLine(
        color = Color(0xFF7AD7F0).copy(alpha = layerAlpha),
        start = Offset(px, py),
        end = Offset(px - 3f, py + d.length),
        strokeWidth = stroke,
        cap = StrokeCap.Round,
      )
      // Tiny splash ripple near ground
      if (cycle > 0.94f && d.layer >= 1) {
        val sp = ((cycle - 0.94f) / 0.06f).coerceIn(0f, 1f)
        drawOval(
          color = Color(0xFF7AD7F0).copy(alpha = (1f - sp) * 0.45f),
          topLeft = Offset(px - 10f * sp, groundY - 3f * sp),
          size = Size(20f * sp, 6f * sp),
          style = Stroke(width = 1.8f),
        )
      }
    }

    // Ground horizon line
    drawLine(
      color = Color(0xFF63C5FF).copy(alpha = 0.22f),
      start = Offset(w * 0.08f, groundY),
      end = Offset(w * 0.92f, groundY),
      strokeWidth = 2.5f,
      cap = StrokeCap.Round,
    )

    // Accumulating glass container fill with living wave
    clipPath(vesselPath) {
      val fillFrac = (rainProb / 100f).coerceIn(0f, 1f) * entryProgress.coerceIn(0f, 1f)
      val fillTop = colTop + colH * (1f - fillFrac)
      if (fillFrac > 0.01f) {
        val wavePath = Path().apply {
          moveTo(colLeft, colTop + colH)
          lineTo(colLeft, fillTop)
          val steps = 18
          val amp = if (isRaining) 4.5f + 5f * intensity else 1.5f
          for (s in 0..steps) {
            val sx = colLeft + (s.toFloat() / steps) * colW
            val sy = fillTop + sin(s * 0.55f + t * 3.8f) * amp
            lineTo(sx, sy)
          }
          lineTo(colLeft + colW, colTop + colH)
          close()
        }
        drawPath(
          path = wavePath,
          brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF63C5FF).copy(alpha = 0.9f), Color(0xFF1E5F9E).copy(alpha = 0.85f)),
            startY = fillTop,
            endY = colTop + colH,
          ),
        )
      }
    }
    drawPath(
      path = vesselPath,
      color = Color(0xFF9ACBFF).copy(alpha = 0.42f),
      style = Stroke(width = 3.5f),
    )
    // Graduation ticks on glass column
    for (g in 1..3) {
      val ty = colTop + colH * (g / 4f)
      drawLine(
        color = Color.White.copy(alpha = 0.28f),
        start = Offset(colLeft + 8f, ty),
        end = Offset(colLeft + 22f, ty),
        strokeWidth = 2.5f,
        cap = StrokeCap.Round,
      )
    }
  }
}
