package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Exact approved flat geometric palette (ZERO gradients, ZERO shadows).
 */
private object HeroModelPalette {
  val SunMain = Color(0xFFFFC83D)
  val SunRays = Color(0xFFFFB020)
  val SunCore = Color(0xFFFFE08A)
  val CloudLight = Color(0xFFE8EEF7)
  val CloudBack = Color(0xFF9FB0C9)
  val RainCloud = Color(0xFFC9D6EA)
  val RainDrop = Color(0xFF5BB6FF)
  val StormCloud = Color(0xFF8294AE)
  val StormBolt = Color(0xFFFFD23F)
  val SnowCloud = Color(0xFFDCE6F4)
  val SnowFlake = Color(0xFFFFFFFF)
  val FogCloud = Color(0xFFB8C5D9)
  val FogBand = Color(0xFF8FA3BF)
  val Moon = Color(0xFFF2E6B8)
  val Star = Color(0xFFFFF5CC)
}

enum class HeroWeatherModelKind {
  SUNNY,
  PARTLY_CLOUDY,
  CLOUDY,
  DRIZZLE,       // Composed: rain cloud + 3 smaller slower drops
  RAIN,
  SHOWERS,       // Composed: rain cloud + 4 drops + small sun peeking behind
  STORM,
  SNOW,
  SLEET_HAIL,    // Composed: snow cloud + flakes + drops
  FOG,
  NIGHT_CLEAR,
  NIGHT_CLOUDY,  // Composed: crescent moon peeking behind front cloud
}

fun heroWeatherModelFor(weatherCode: Int, isDay: Boolean): HeroWeatherModelKind =
  when (weatherCode) {
    0 -> if (isDay) HeroWeatherModelKind.SUNNY else HeroWeatherModelKind.NIGHT_CLEAR
    1, 2 -> if (isDay) HeroWeatherModelKind.PARTLY_CLOUDY else HeroWeatherModelKind.NIGHT_CLOUDY
    3 -> if (isDay) HeroWeatherModelKind.CLOUDY else HeroWeatherModelKind.NIGHT_CLOUDY
    45, 48 -> HeroWeatherModelKind.FOG
    51, 53, 55, 56, 57 -> HeroWeatherModelKind.DRIZZLE
    61, 63, 65, 66, 67 -> HeroWeatherModelKind.RAIN
    80, 81, 82 -> HeroWeatherModelKind.SHOWERS
    71, 73, 75 -> HeroWeatherModelKind.SNOW
    77, 85, 86 -> HeroWeatherModelKind.SLEET_HAIL
    95, 96, 99 -> HeroWeatherModelKind.STORM
    else -> if (isDay) HeroWeatherModelKind.PARTLY_CLOUDY else HeroWeatherModelKind.NIGHT_CLOUDY
  }

/**
 * Animated flat geometric weather model replacing the hero emoji (C3).
 * - Crossfades with spring bounce on condition changes.
 * - Single shared infinite transition only runs while visible & app resumed.
 */
@Composable
fun HeroWeatherModel(
  weatherCode: Int,
  isDay: Boolean,
  animationsEnabled: Boolean,
  isResumed: Boolean,
  isVisible: Boolean,
  modifier: Modifier = Modifier,
) {
  val kind = heroWeatherModelFor(weatherCode, isDay)
  val runLoop = animationsEnabled && isResumed && isVisible

  val clock: Float = if (runLoop) {
    val inf = rememberInfiniteTransition(label = "heroModelClock")
    val t by inf.animateFloat(
      initialValue = 0f,
      targetValue = 1f,
      animationSpec = infiniteRepeatable(
        animation = tween(durationMillis = 12000, easing = LinearEasing),
        repeatMode = RepeatMode.Restart,
      ),
      label = "heroModelPhase",
    )
    t
  } else {
    0f
  }

  AnimatedContent(
    targetState = kind,
    transitionSpec = {
      if (animationsEnabled) {
        (fadeIn(ClimaMotion.effectsSpring()) + scaleIn(
          initialScale = 0.62f,
          animationSpec = ClimaMotion.spatialSpring(dampingRatio = 0.56f, stiffness = 280f),
        )) togetherWith (fadeOut(tween(180)) + scaleOut(targetScale = 0.72f))
      } else {
        fadeIn(tween(0)) togetherWith fadeOut(tween(0))
      }
    },
    label = "heroModelSwap",
    modifier = modifier,
  ) { activeKind ->
    Canvas(modifier = Modifier.fillMaxSize()) {
      val w = size.width
      val h = size.height
      // Derived cycle clocks from single 12s master phase
      val slowCycle = clock                          // 12s
      val midCycle = (clock * 2f) % 1f               // 6s
      val rainCycle = (clock * 8f) % 1f              // 1.5s
      val stormCycle = (clock * 4f) % 1f             // 3.0s
      val fogCycle = (clock * 3f) % 1f               // 4.0s
      val waveSlow = sin(slowCycle * 2f * PI).toFloat()
      val waveMid = sin(midCycle * 2f * PI).toFloat()

      when (activeKind) {
        HeroWeatherModelKind.SUNNY -> drawFlatSun(
          center = Offset(w * 0.5f, h * 0.5f),
          radius = minOf(w, h) * 0.22f,
          rayRotDeg = slowCycle * 360f,
          haloScale = 1f + waveMid * 0.07f,
          coreScale = 1f + waveMid * 0.08f,
        )

        HeroWeatherModelKind.PARTLY_CLOUDY -> {
          drawFlatSun(
            center = Offset(w * 0.36f, h * 0.34f),
            radius = minOf(w, h) * 0.14f,
            rayRotDeg = slowCycle * 360f,
            haloScale = 1f + waveMid * 0.06f,
            coreScale = 1f + waveMid * 0.06f,
            includeHalo = false,
          )
          drawFlatCloud(
            topLeft = Offset(w * 0.26f + waveMid * w * 0.04f, h * 0.42f),
            width = w * 0.62f,
            height = h * 0.32f,
            color = HeroModelPalette.CloudLight,
          )
        }

        HeroWeatherModelKind.CLOUDY -> {
          drawFlatCloud(
            topLeft = Offset(w * 0.40f - waveMid * w * 0.045f, h * 0.22f),
            width = w * 0.48f,
            height = h * 0.25f,
            color = HeroModelPalette.CloudBack,
          )
          drawFlatCloud(
            topLeft = Offset(w * 0.12f + waveMid * w * 0.045f, h * 0.42f),
            width = w * 0.66f,
            height = h * 0.34f,
            color = HeroModelPalette.CloudLight,
          )
        }

        HeroWeatherModelKind.DRIZZLE -> {
          drawFlatCloud(
            topLeft = Offset(w * 0.18f + waveSlow * w * 0.02f, h * 0.20f),
            width = w * 0.64f,
            height = h * 0.33f,
            color = HeroModelPalette.RainCloud,
          )
          drawFlatDrops(
            w = w,
            h = h,
            progress = (rainCycle * 0.75f) % 1f,
            count = 3,
            small = true,
          )
        }

        HeroWeatherModelKind.RAIN -> {
          drawFlatCloud(
            topLeft = Offset(w * 0.18f + waveSlow * w * 0.025f, h * 0.20f),
            width = w * 0.64f,
            height = h * 0.33f,
            color = HeroModelPalette.RainCloud,
          )
          drawFlatDrops(w = w, h = h, progress = rainCycle, count = 4, small = false)
        }

        HeroWeatherModelKind.SHOWERS -> {
          drawFlatSun(
            center = Offset(w * 0.34f, h * 0.26f),
            radius = minOf(w, h) * 0.115f,
            rayRotDeg = slowCycle * 360f,
            haloScale = 1f,
            coreScale = 1f + waveMid * 0.05f,
            includeHalo = false,
          )
          drawFlatCloud(
            topLeft = Offset(w * 0.20f + waveSlow * w * 0.02f, h * 0.24f),
            width = w * 0.64f,
            height = h * 0.32f,
            color = HeroModelPalette.RainCloud,
          )
          drawFlatDrops(w = w, h = h, progress = rainCycle, count = 4, small = false)
        }

        HeroWeatherModelKind.STORM -> {
          drawFlatCloud(
            topLeft = Offset(w * 0.18f + waveSlow * w * 0.018f, h * 0.16f),
            width = w * 0.64f,
            height = h * 0.32f,
            color = HeroModelPalette.StormCloud,
          )
          val flashAlpha = when {
            !runLoop -> 1f
            stormCycle in 0.70f..0.76f -> 1f
            stormCycle in 0.76f..0.82f -> 0.35f
            stormCycle in 0.82f..0.88f -> 1f
            else -> 0.48f
          }
          drawFlatBolt(w = w, h = h, alpha = flashAlpha)
          drawFlatStormDrops(w = w, h = h, progress = rainCycle)
        }

        HeroWeatherModelKind.SNOW -> {
          drawFlatCloud(
            topLeft = Offset(w * 0.18f + waveSlow * w * 0.02f, h * 0.20f),
            width = w * 0.64f,
            height = h * 0.33f,
            color = HeroModelPalette.SnowCloud,
          )
          drawFlatSnow(w = w, h = h, progress = (clock * 3f) % 1f, count = 5)
        }

        HeroWeatherModelKind.SLEET_HAIL -> {
          drawFlatCloud(
            topLeft = Offset(w * 0.18f + waveSlow * w * 0.02f, h * 0.20f),
            width = w * 0.64f,
            height = h * 0.33f,
            color = HeroModelPalette.SnowCloud,
          )
          drawFlatDrops(w = w, h = h, progress = rainCycle, count = 2, small = true)
          drawFlatSnow(w = w, h = h, progress = (clock * 3f) % 1f, count = 3)
        }

        HeroWeatherModelKind.FOG -> {
          drawFlatCloud(
            topLeft = Offset(w * 0.20f + waveSlow * w * 0.025f, h * 0.18f),
            width = w * 0.60f,
            height = h * 0.30f,
            color = HeroModelPalette.FogCloud,
          )
          val bands = listOf(
            Triple(0.56f, 0.56f, sin(fogCycle * 2f * PI).toFloat() * w * 0.06f),
            Triple(0.68f, 0.44f, sin((fogCycle * 2f * PI) + 1.8).toFloat() * w * 0.08f),
            Triple(0.80f, 0.50f, sin((fogCycle * 2f * PI) + 3.4).toFloat() * w * 0.05f),
          )
          val bandH = h * 0.072f
          bands.forEach { (yf, wf, dx) ->
            val bw = w * wf
            drawRoundRect(
              color = HeroModelPalette.FogBand,
              topLeft = Offset((w - bw) / 2f + dx, h * yf),
              size = Size(bw, bandH),
              cornerRadius = CornerRadius(bandH / 2f, bandH / 2f),
            )
          }
        }

        HeroWeatherModelKind.NIGHT_CLEAR -> drawFlatNightMoonAndStars(
          w = w,
          h = h,
          center = Offset(w * 0.5f, h * 0.54f),
          radius = minOf(w, h) * 0.26f,
          haloScale = 1f + waveMid * 0.07f,
          twinklePhase = clock * 4f,
          runLoop = runLoop,
        )

        HeroWeatherModelKind.NIGHT_CLOUDY -> {
          drawFlatNightMoonAndStars(
            w = w,
            h = h,
            center = Offset(w * 0.38f, h * 0.36f),
            radius = minOf(w, h) * 0.19f,
            haloScale = 1f + waveMid * 0.05f,
            twinklePhase = clock * 4f,
            runLoop = runLoop,
          )
          drawFlatCloud(
            topLeft = Offset(w * 0.24f + waveMid * w * 0.04f, h * 0.43f),
            width = w * 0.64f,
            height = h * 0.32f,
            color = HeroModelPalette.CloudBack,
          )
        }
      }
    }
  }
}

private fun DrawScope.drawFlatSun(
  center: Offset,
  radius: Float,
  rayRotDeg: Float,
  haloScale: Float,
  coreScale: Float,
  includeHalo: Boolean = true,
) {
  if (includeHalo) {
    drawCircle(
      color = HeroModelPalette.SunMain.copy(alpha = 0.20f),
      radius = radius * 1.48f * haloScale,
      center = center,
    )
  }
  rotate(degrees = rayRotDeg, pivot = center) {
    val rayInner = radius * 1.28f
    val rayOuter = radius * 1.78f
    val strokeW = radius * 0.24f
    for (i in 0 until 8) {
      val rad = (i * 45.0) * PI / 180.0
      drawLine(
        color = HeroModelPalette.SunRays,
        start = Offset(
          center.x + (rayInner * cos(rad)).toFloat(),
          center.y + (rayInner * sin(rad)).toFloat(),
        ),
        end = Offset(
          center.x + (rayOuter * cos(rad)).toFloat(),
          center.y + (rayOuter * sin(rad)).toFloat(),
        ),
        strokeWidth = strokeW,
        cap = StrokeCap.Round,
      )
    }
  }
  drawCircle(color = HeroModelPalette.SunMain, radius = radius, center = center)
  drawCircle(color = HeroModelPalette.SunCore, radius = radius * 0.56f * coreScale, center = center)
}

private fun DrawScope.drawFlatCloud(
  topLeft: Offset,
  width: Float,
  height: Float,
  color: Color,
) {
  val baseH = height * 0.58f
  val baseTop = topLeft.y + height - baseH
  drawRoundRect(
    color = color,
    topLeft = Offset(topLeft.x, baseTop),
    size = Size(width, baseH),
    cornerRadius = CornerRadius(baseH / 2f, baseH / 2f),
  )
  // Left puff
  drawCircle(
    color = color,
    radius = height * 0.34f,
    center = Offset(topLeft.x + width * 0.30f, baseTop + baseH * 0.14f),
  )
  // Main center-right dome
  drawCircle(
    color = color,
    radius = height * 0.48f,
    center = Offset(topLeft.x + width * 0.55f, baseTop - baseH * 0.04f),
  )
  // Right small puff
  drawCircle(
    color = color,
    radius = height * 0.30f,
    center = Offset(topLeft.x + width * 0.78f, baseTop + baseH * 0.22f),
  )
}

private fun DrawScope.drawFlatDrops(
  w: Float,
  h: Float,
  progress: Float,
  count: Int,
  small: Boolean,
) {
  val xs = when (count) {
    2 -> listOf(0.36f, 0.64f)
    3 -> listOf(0.30f, 0.50f, 0.70f)
    else -> listOf(0.24f, 0.42f, 0.60f, 0.78f)
  }
  val dropLen = if (small) h * 0.11f else h * 0.145f
  val strokeW = if (small) w * 0.042f else w * 0.056f
  xs.forEachIndexed { idx, xf ->
    val p = (progress + idx * 0.24f) % 1f
    val startY = h * (0.56f + p * 0.28f)
    val startX = w * xf - p * w * 0.05f
    val alpha = (1f - p * 0.85f).coerceIn(0.15f, 1f)
    drawLine(
      color = HeroModelPalette.RainDrop.copy(alpha = alpha),
      start = Offset(startX, startY),
      end = Offset(startX - w * 0.032f, startY + dropLen),
      strokeWidth = strokeW,
      cap = StrokeCap.Round,
    )
  }
}

private fun DrawScope.drawFlatStormDrops(w: Float, h: Float, progress: Float) {
  val anchors = listOf(0.24f to 0.0f, 0.76f to 0.48f)
  anchors.forEach { (xf, phaseShift) ->
    val p = (progress + phaseShift) % 1f
    val sy = h * (0.54f + p * 0.28f)
    val alpha = (1f - p * 0.85f).coerceIn(0.15f, 1f)
    drawLine(
      color = HeroModelPalette.RainDrop.copy(alpha = alpha),
      start = Offset(w * xf, sy),
      end = Offset(w * xf - w * 0.026f, sy + h * 0.12f),
      strokeWidth = w * 0.052f,
      cap = StrokeCap.Round,
    )
  }
}

private fun DrawScope.drawFlatBolt(w: Float, h: Float, alpha: Float) {
  val path = Path().apply {
    moveTo(w * 0.56f, h * 0.44f)
    lineTo(w * 0.38f, h * 0.67f)
    lineTo(w * 0.51f, h * 0.67f)
    lineTo(w * 0.42f, h * 0.90f)
    lineTo(w * 0.66f, h * 0.61f)
    lineTo(w * 0.52f, h * 0.61f)
    close()
  }
  drawPath(path = path, color = HeroModelPalette.StormBolt.copy(alpha = alpha))
}

private fun DrawScope.drawFlatSnow(
  w: Float,
  h: Float,
  progress: Float,
  count: Int,
) {
  val xs = if (count == 3) listOf(0.32f, 0.50f, 0.68f) else listOf(0.24f, 0.38f, 0.52f, 0.66f, 0.78f)
  val r = minOf(w, h) * 0.042f
  xs.forEachIndexed { idx, xf ->
    val p = (progress + idx * 0.19f) % 1f
    val sway = sin((p * 2f * PI) + idx * 1.4).toFloat() * w * 0.036f
    val y = h * (0.56f + p * 0.30f)
    val alpha = (1f - p * 0.75f).coerceIn(0.22f, 1f)
    drawCircle(
      color = HeroModelPalette.SnowFlake.copy(alpha = alpha),
      radius = r * (0.85f + (idx % 2) * 0.25f),
      center = Offset(w * xf + sway, y),
    )
  }
}

private fun DrawScope.drawFlatNightMoonAndStars(
  w: Float,
  h: Float,
  center: Offset,
  radius: Float,
  haloScale: Float,
  twinklePhase: Float,
  runLoop: Boolean,
) {
  drawCircle(
    color = HeroModelPalette.Moon.copy(alpha = 0.16f),
    radius = radius * 1.46f * haloScale,
    center = center,
  )
  val outer = Path().apply {
    addOval(Rect(center.x - radius, center.y - radius, center.x + radius, center.y + radius))
  }
  val cutout = Path().apply {
    addOval(
      Rect(
        center.x - radius * 0.22f,
        center.y - radius * 1.08f,
        center.x + radius * 1.30f,
        center.y + radius * 0.52f,
      ),
    )
  }
  val crescent = Path.combine(PathOperation.Difference, outer, cutout)
  drawPath(crescent, color = HeroModelPalette.Moon)

  val stars = listOf(
    Triple(0.22f, 0.28f, radius * 0.24f),
    Triple(0.79f, 0.26f, radius * 0.28f),
    Triple(0.84f, 0.64f, radius * 0.19f),
  )
  stars.forEachIndexed { idx, (xf, yf, sr) ->
    val alpha = if (runLoop) {
      0.32f + 0.68f * (0.5f + 0.5f * sin(twinklePhase * 2f * PI + idx * 2.1).toFloat())
    } else 0.9f
    drawFourPointStar(
      center = Offset(w * xf, h * yf),
      outerRadius = sr,
      color = HeroModelPalette.Star.copy(alpha = alpha),
    )
  }
}

private fun DrawScope.drawFourPointStar(center: Offset, outerRadius: Float, color: Color) {
  val inner = outerRadius * 0.28f
  val path = Path().apply {
    moveTo(center.x, center.y - outerRadius)
    lineTo(center.x + inner, center.y - inner)
    lineTo(center.x + outerRadius, center.y)
    lineTo(center.x + inner, center.y + inner)
    lineTo(center.x, center.y + outerRadius)
    lineTo(center.x - inner, center.y + inner)
    lineTo(center.x - outerRadius, center.y)
    lineTo(center.x - inner, center.y - inner)
    close()
  }
  drawPath(path, color = color)
}
