package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import com.example.model.UserProfile
import com.example.model.WeatherSnapshot
import com.example.ui.screens.WeatherWidgetType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Dispatcher for the single active full-screen heavy hero scene per widget.
 */
@Composable
fun WidgetHeroScene(
  type: WeatherWidgetType,
  weather: WeatherSnapshot,
  profile: UserProfile,
  entryProgress: Float,
  isAnimating: Boolean,
  focusedHourIndex: Int? = null,
  scrubSunMinutes: Int? = null,
  modifier: Modifier = Modifier,
) {
  val focusedHour = focusedHourIndex?.let { weather.hourly24.getOrNull(it) }
  when (type) {
    WeatherWidgetType.WIND -> WindHeroScene(
      directionDeg = focusedHour?.windDirectionDeg ?: weather.windDirectionDeg,
      windSpeedKmh = focusedHour?.windSpeedKmh ?: weather.windSpeedKmh,
      windGustsKmh = focusedHour?.windGustsKmh ?: weather.windGustsKmh,
      entryProgress = entryProgress,
      isAnimating = isAnimating,
      modifier = modifier,
    )
    WeatherWidgetType.UV -> UvHeroScene(
      uvIndex = focusedHour?.uvIndex ?: weather.uvIndex,
      entryProgress = entryProgress,
      isAnimating = isAnimating,
      modifier = modifier,
    )
    WeatherWidgetType.PRESSURE -> PressureHeroScene(
      pressureHpa = weather.pressureHpa,
      entryProgress = entryProgress,
      isAnimating = isAnimating,
      modifier = modifier,
    )
    WeatherWidgetType.RAIN -> RainHeroScene(
      rainProb = focusedHour?.rainProbability ?: weather.rainProbCurrent,
      rainMm = focusedHour?.rainMm ?: weather.rainMmCurrent,
      entryProgress = entryProgress,
      isAnimating = isAnimating,
      modifier = modifier,
    )
    WeatherWidgetType.HUMIDITY -> HumidityHeroScene(
      humidityPercent = weather.humidityPercent,
      entryProgress = entryProgress,
      isAnimating = isAnimating,
      modifier = modifier,
    )
    WeatherWidgetType.APPARENT_TEMP -> ApparentTempHeroScene(
      realTempC = focusedHour?.tempC ?: weather.currentTempC,
      apparentTempC = focusedHour?.apparentTempC ?: weather.apparentTempC,
      personalTempC = (focusedHour?.apparentTempC ?: weather.apparentTempC) + profile.personalThermalOffsetC,
      entryProgress = entryProgress,
      isAnimating = isAnimating,
      modifier = modifier,
    )
    WeatherWidgetType.SUN -> SunHeroScene(
      sunriseMinutes = weather.sunriseMinutes,
      sunsetMinutes = weather.sunsetMinutes,
      currentMinutes = scrubSunMinutes ?: weather.currentMinutes,
      entryProgress = entryProgress,
      isAnimating = isAnimating,
      modifier = modifier,
    )
    WeatherWidgetType.VISIBILITY -> VisibilityHeroScene(
      visibilityKm = weather.visibilityKm,
      entryProgress = entryProgress,
      isAnimating = isAnimating,
      modifier = modifier,
    )
  }
}

private data class BubbleSeed(val x: Float, val phase: Float, val radius: Float, val speed: Float)

/**
 * Priority 5 — HUMIDITY:
 * - Rising water level filling a sculpted glass vessel to [humidityPercent]% with dual waves,
 *   24 rising bubbles, and 14 delicate condensation droplets on the upper glass.
 */
@Composable
fun HumidityHeroScene(
  humidityPercent: Int,
  entryProgress: Float,
  isAnimating: Boolean,
  modifier: Modifier = Modifier,
) {
  val timeState = rememberHeroSceneTimeSec(isAnimating)
  val bubbles = remember {
    val rng = Random(2047)
    List(24) {
      BubbleSeed(
        x = 0.08f + rng.nextFloat() * 0.84f,
        phase = rng.nextFloat(),
        radius = 2.8f + rng.nextFloat() * 6.0f,
        speed = 0.22f + rng.nextFloat() * 0.35f,
      )
    }
  }
  val droplets = remember {
    val rng = Random(5193)
    List(14) { Offset(0.08f + rng.nextFloat() * 0.84f, 0.08f + rng.nextFloat() * 0.42f) }
  }

  Canvas(modifier = modifier.fillMaxSize()) {
    val t = timeState.floatValue
    val w = size.width
    val h = size.height
    val tankW = minOf(w * 0.56f, 240f)
    val tankH = h * 0.68f
    val left = (w - tankW) / 2f
    val top = (h - tankH) * 0.56f
    val tankPath = Path().apply {
      addRoundRect(
        RoundRect(
          left = left,
          top = top,
          right = left + tankW,
          bottom = top + tankH,
          cornerRadius = CornerRadius(42f, 42f),
        ),
      )
    }

    val frac = (humidityPercent / 100f).coerceIn(0.05f, 1f) * entryProgress.coerceIn(0f, 1f)
    val levelY = top + tankH * (1f - frac)

    drawCircle(
      brush = Brush.radialGradient(
        colors = listOf(Color(0xFF38BDF8).copy(alpha = 0.20f), Color.Transparent),
        center = Offset(w / 2f, h * 0.56f),
        radius = tankW * 0.95f,
      ),
      radius = tankW * 0.95f,
      center = Offset(w / 2f, h * 0.56f),
    )

    clipPath(tankPath) {
      // Back wave
      val backWave = Path().apply {
        moveTo(left, top + tankH)
        lineTo(left, levelY)
        val steps = 26
        for (i in 0..steps) {
          val x = left + (i.toFloat() / steps) * tankW
          val y = levelY + sin(i * 0.45f - t * 2.1f) * 8f - 4f
          lineTo(x, y)
        }
        lineTo(left + tankW, top + tankH)
        close()
      }
      drawPath(backWave, color = Color(0xFF38BDF8).copy(alpha = 0.34f))

      // Front wave
      val frontWave = Path().apply {
        moveTo(left, top + tankH)
        lineTo(left, levelY)
        val steps = 26
        for (i in 0..steps) {
          val x = left + (i.toFloat() / steps) * tankW
          val y = levelY + sin(i * 0.55f + t * 2.8f) * 7f
          lineTo(x, y)
        }
        lineTo(left + tankW, top + tankH)
        close()
      }
      drawPath(
        path = frontWave,
        brush = Brush.verticalGradient(
          colors = listOf(Color(0xFF7AD7F0).copy(alpha = 0.90f), Color(0xFF0E7490).copy(alpha = 0.90f)),
          startY = levelY,
          endY = top + tankH,
        ),
      )

      // 24 rising bubbles inside the water column
      val waterHeight = (top + tankH - levelY).coerceAtLeast(10f)
      bubbles.forEach { b ->
        val p = (b.phase + t * b.speed) % 1f
        val bx = left + b.x * tankW + sin(t * 2.4f + b.phase * 12f) * 5f
        val by = top + tankH - p * waterHeight
        if (by > levelY + 8f) {
          drawCircle(
            color = Color.White.copy(alpha = 0.28f * (1f - p * 0.5f)),
            radius = b.radius,
            center = Offset(bx, by),
          )
        }
      }

      // 14 subtle condensation droplets inside upper glass
      val condAlpha = ((humidityPercent / 100f) * 0.45f * entryProgress).coerceIn(0.08f, 0.45f)
      droplets.forEach { d ->
        val dx = left + d.x * tankW
        val dy = top + d.y * tankH
        if (dy < levelY - 12f) {
          drawCircle(color = Color(0xFFE0F7FA).copy(alpha = condAlpha), radius = 3.6f, center = Offset(dx, dy))
        }
      }
    }

    drawPath(
      path = tankPath,
      color = Color(0xFF7AD7F0).copy(alpha = 0.48f),
      style = Stroke(width = 4f),
    )
    // Glass sheen highlight
    drawLine(
      color = Color.White.copy(alpha = 0.22f),
      start = Offset(left + 20f, top + 28f),
      end = Offset(left + 20f, top + tankH * 0.55f),
      strokeWidth = 6f,
      cap = StrokeCap.Round,
    )
  }
}

/**
 * Priority 6 — APPARENT TEMP:
 * - Sculptural thermometer with rising mercury + subtle heat/cold shimmer waves.
 */
@Composable
fun ApparentTempHeroScene(
  realTempC: Double,
  apparentTempC: Double,
  personalTempC: Double,
  entryProgress: Float,
  isAnimating: Boolean,
  modifier: Modifier = Modifier,
) {
  val timeState = rememberHeroSceneTimeSec(isAnimating)
  val isWarm = personalTempC >= 20.0
  val mercuryColor = when {
    personalTempC >= 28.0 -> Color(0xFFFF7043)
    personalTempC >= 20.0 -> Color(0xFFFFB74D)
    personalTempC >= 12.0 -> Color(0xFFAED581)
    else -> Color(0xFF64B5F6)
  }

  Canvas(modifier = modifier.fillMaxSize()) {
    val t = timeState.floatValue
    val cx = size.width * 0.5f
    val h = size.height
    val tubeW = 36f
    val tubeTop = h * 0.16f
    val bulbY = h * 0.78f
    val bulbR = 42f
    val tubeH = (bulbY - tubeTop).coerceAtLeast(80f)

    // Subtle heat/cold waves flanking the thermometer
    for (wIdx in 0..3) {
      val side = if (wIdx % 2 == 0) -1f else 1f
      val dist = 68f + (wIdx / 2) * 44f
      val wavePath = Path()
      val steps = 20
      for (s in 0..steps) {
        val fracY = s.toFloat() / steps
        val y = tubeTop + 14f + fracY * (tubeH - 28f)
        val x = cx + side * dist + sin(fracY * 8f - t * (if (isWarm) 3.4f else 1.8f) + wIdx) * 8f
        if (s == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
      }
      drawPath(
        path = wavePath,
        color = mercuryColor.copy(alpha = (0.20f + 0.10f * sin(t * 2f + wIdx)) * entryProgress.coerceIn(0f, 1f)),
        style = Stroke(width = 3.5f, cap = StrokeCap.Round),
      )
    }

    // Thermometer bulb halo
    drawCircle(
      brush = Brush.radialGradient(
        colors = listOf(mercuryColor.copy(alpha = 0.34f), Color.Transparent),
        center = Offset(cx, bulbY),
        radius = bulbR * 2.2f,
      ),
      radius = bulbR * 2.2f,
      center = Offset(cx, bulbY),
    )

    // Glass tube outline
    drawRoundRect(
      color = Color.White.copy(alpha = 0.14f),
      topLeft = Offset(cx - tubeW / 2f, tubeTop),
      size = Size(tubeW, tubeH),
      cornerRadius = CornerRadius(tubeW / 2f, tubeW / 2f),
    )
    drawRoundRect(
      color = Color.White.copy(alpha = 0.36f),
      topLeft = Offset(cx - tubeW / 2f, tubeTop),
      size = Size(tubeW, tubeH),
      cornerRadius = CornerRadius(tubeW / 2f, tubeW / 2f),
      style = Stroke(width = 3.5f),
    )

    // Mercury mapping (-5°C .. 42°C)
    fun tempY(temp: Double): Float {
      val f = ((temp + 5.0) / 47.0).toFloat().coerceIn(0.08f, 0.94f)
      return bulbY - bulbR * 0.45f - (tubeH - bulbR * 0.7f) * f
    }

    val personalTopY = bulbY - (bulbY - tempY(personalTempC)) * entryProgress.coerceIn(0f, 1f)
    drawRoundRect(
      brush = Brush.verticalGradient(
        colors = listOf(mercuryColor, lerp(mercuryColor, Color(0xFF1565C0), 0.35f)),
        startY = personalTopY,
        endY = bulbY,
      ),
      topLeft = Offset(cx - tubeW * 0.30f, personalTopY),
      size = Size(tubeW * 0.60f, (bulbY - personalTopY).coerceAtLeast(12f)),
      cornerRadius = CornerRadius(tubeW * 0.3f, tubeW * 0.3f),
    )
    drawCircle(color = mercuryColor, radius = bulbR * 0.76f, center = Offset(cx, bulbY))
    drawCircle(color = Color.White.copy(alpha = 0.35f), radius = bulbR * 0.24f, center = Offset(cx - 10f, bulbY - 10f))

    // Comparison tick markers for real & apparent temp
    val realY = tempY(realTempC)
    val apparentY = tempY(apparentTempC)
    drawLine(
      color = Color.White.copy(alpha = 0.72f),
      start = Offset(cx - tubeW * 0.95f, realY),
      end = Offset(cx - tubeW * 0.56f, realY),
      strokeWidth = 3.5f,
      cap = StrokeCap.Round,
    )
    drawLine(
      color = Color(0xFF64B5F6).copy(alpha = 0.85f),
      start = Offset(cx + tubeW * 0.56f, apparentY),
      end = Offset(cx + tubeW * 0.95f, apparentY),
      strokeWidth = 3.5f,
      cap = StrokeCap.Round,
    )
  }
}

/**
 * Priority 7 — SUNRISE / SUNSET:
 * - Expansive solar dome arc with dynamic sky tint by solar elevation, glowing trail,
 *   and breathing sun (or serene moon at night).
 */
@Composable
fun SunHeroScene(
  sunriseMinutes: Int,
  sunsetMinutes: Int,
  currentMinutes: Int,
  entryProgress: Float,
  isAnimating: Boolean,
  modifier: Modifier = Modifier,
) {
  val timeState = rememberHeroSceneTimeSec(isAnimating)
  val span = (sunsetMinutes - sunriseMinutes).coerceAtLeast(60)
  val rawProgress = ((currentMinutes - sunriseMinutes).toFloat() / span.toFloat()).coerceIn(0f, 1f)
  val isDaytime = currentMinutes in sunriseMinutes..sunsetMinutes
  val elevation = sin(rawProgress * PI).toFloat().coerceIn(0f, 1f)

  Canvas(modifier = modifier.fillMaxSize()) {
    val t = timeState.floatValue
    val w = size.width
    val h = size.height
    val horizonY = h * 0.76f
    val arcW = w * 0.78f
    val arcH = h * 0.92f
    val left = (w - arcW) / 2f
    val top = horizonY - arcH / 2f

    // Subtle elevation-aware sky glow
    val skyTint = when {
      !isDaytime -> Color(0xFF3949AB)
      elevation < 0.28f -> Color(0xFFFF7043)
      else -> Color(0xFFFFD54F)
    }
    drawCircle(
      brush = Brush.radialGradient(
        colors = listOf(skyTint.copy(alpha = 0.22f), Color.Transparent),
        center = Offset(w / 2f, horizonY - 20f),
        radius = w * 0.58f,
      ),
      radius = w * 0.58f,
      center = Offset(w / 2f, horizonY - 20f),
    )

    // Horizon line
    drawLine(
      color = Color.White.copy(alpha = 0.26f),
      start = Offset(w * 0.06f, horizonY),
      end = Offset(w * 0.94f, horizonY),
      strokeWidth = 3f,
      cap = StrokeCap.Round,
    )

    // Base solar arc track
    drawArc(
      color = Color.White.copy(alpha = 0.16f),
      startAngle = 180f,
      sweepAngle = 180f,
      useCenter = false,
      topLeft = Offset(left, top),
      size = Size(arcW, arcH),
      style = Stroke(width = 5f, cap = StrokeCap.Round),
    )

    // Glowing traversed light trail
    val animFrac = (rawProgress * entryProgress).coerceIn(0f, 1f)
    drawArc(
      color = skyTint.copy(alpha = 0.88f),
      startAngle = 180f,
      sweepAngle = 180f * animFrac,
      useCenter = false,
      topLeft = Offset(left, top),
      size = Size(arcW, arcH),
      style = Stroke(width = 7f, cap = StrokeCap.Round),
    )

    // Orb coordinates
    val angleRad = (180.0 + 180.0 * animFrac) * PI / 180.0
    val cx = left + arcW / 2f
    val cy = top + arcH / 2f
    val orbCenter = Offset(
      cx + (arcW / 2f * cos(angleRad)).toFloat(),
      cy + (arcH / 2f * sin(angleRad)).toFloat(),
    )
    val pulse = 0.5f + 0.5f * sin(t * 2.2f)
    val haloR = 38f + 16f * pulse
    drawCircle(
      brush = Brush.radialGradient(
        colors = listOf(skyTint.copy(alpha = 0.44f + 0.18f * pulse), Color.Transparent),
        center = orbCenter,
        radius = haloR,
      ),
      radius = haloR,
      center = orbCenter,
    )
    drawCircle(
      color = if (isDaytime) Color(0xFFFFF176) else Color(0xFFC5CAE9),
      radius = 18f,
      center = orbCenter,
    )
  }
}

private data class FogPuffSeed(val x: Float, val y: Float, val r: Float, val speed: Float)

/**
 * Priority 8 — VISIBILITY:
 * - 3 layered mountain horizon silhouettes whose crispness scales with [visibilityKm].
 * - 18 drifting organic fog puffs whose density is inversely proportional to visibility.
 */
@Composable
fun VisibilityHeroScene(
  visibilityKm: Double,
  entryProgress: Float,
  isAnimating: Boolean,
  modifier: Modifier = Modifier,
) {
  val timeState = rememberHeroSceneTimeSec(isAnimating)
  val clarity = (visibilityKm / 18.0).toFloat().coerceIn(0.10f, 1f)
  val fogDensity = (1f - clarity).coerceIn(0.05f, 0.85f)
  val puffs = remember {
    val rng = Random(3191)
    List(18) {
      FogPuffSeed(
        x = rng.nextFloat(),
        y = 0.34f + rng.nextFloat() * 0.48f,
        r = 70f + rng.nextFloat() * 88f,
        speed = 0.025f + rng.nextFloat() * 0.045f,
      )
    }
  }

  Canvas(modifier = modifier.fillMaxSize()) {
    val t = timeState.floatValue
    val w = size.width
    val h = size.height

    // 3 mountain ridge layers — distant layers fade into haze when visibility drops
    val layerConfigs = listOf(
      Triple(0.56f, Color(0xFF3E6358).copy(alpha = 0.25f + 0.45f * clarity), 0.14f),
      Triple(0.66f, Color(0xFF2E5448).copy(alpha = 0.38f + 0.46f * clarity), 0.11f),
      Triple(0.76f, Color(0xFF1F3E35).copy(alpha = 0.65f + 0.30f * clarity), 0.08f),
    )
    layerConfigs.forEachIndexed { idx, (baseYFrac, color, amp) ->
      val path = Path().apply {
        moveTo(0f, h)
        val steps = 16
        for (i in 0..steps) {
          val fx = i.toFloat() / steps
          val ridge = sin(fx * 5.2f + idx * 1.9f) * amp * 0.6f + cos(fx * 11f + idx * 0.8f) * amp * 0.25f
          val y = h * (baseYFrac - ridge)
          lineTo(fx * w, y)
        }
        lineTo(w, h)
        close()
      }
      drawPath(path, color = color)
    }

    // 18 drifting organic fog puffs proportional to haze density
    puffs.forEach { p ->
      val px = ((p.x + t * p.speed) % 1.3f - 0.15f) * w
      val py = p.y * h
      drawCircle(
        brush = Brush.radialGradient(
          colors = listOf(
            Color(0xFFDCEEE2).copy(alpha = fogDensity * 0.42f * entryProgress.coerceIn(0f, 1f)),
            Color.Transparent,
          ),
          center = Offset(px, py),
          radius = p.r,
        ),
        radius = p.r,
        center = Offset(px, py),
      )
    }
  }
}
