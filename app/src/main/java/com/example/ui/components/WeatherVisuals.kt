package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.toPath
import com.example.model.WeatherConditionKind
import com.example.ui.theme.CloudyHeroBg
import com.example.ui.theme.CloudySkyBottom
import com.example.ui.theme.CloudySkyTop
import com.example.ui.theme.FogHeroBg
import com.example.ui.theme.FogSkyBottom
import com.example.ui.theme.FogSkyTop
import com.example.ui.theme.NightHeroBg
import com.example.ui.theme.NightSkyBottom
import com.example.ui.theme.NightSkyTop
import com.example.ui.theme.RainHeroBg
import com.example.ui.theme.RainSkyBottom
import com.example.ui.theme.RainSkyTop
import com.example.ui.theme.StormHeroBg
import com.example.ui.theme.StormSkyBottom
import com.example.ui.theme.StormSkyTop
import com.example.ui.theme.SunHeroBg
import com.example.ui.theme.SunSkyBottom
import com.example.ui.theme.SunSkyTop
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Returns system weather emoji matching WMO code and day/night state (C3).
 */
fun weatherEmojiFor(weatherCode: Int, isDay: Boolean): String =
  when (weatherCode) {
    0 -> if (isDay) "☀️" else "🌙"
    1 -> if (isDay) "🌤️" else "🌙"
    2 -> if (isDay) "⛅" else "☁️"
    3 -> "☁️"
    45, 48 -> "🌫️"
    51, 53, 55, 80, 81, 82 -> "🌦️"
    56, 57, 61, 63, 65, 66, 67 -> "🌧️"
    71, 73, 75, 77, 85, 86 -> "🌨️"
    95, 96, 99 -> "⛈️"
    else -> if (isDay) "🌤️" else "🌙"
  }

fun isSnowWeatherCode(weatherCode: Int): Boolean =
  weatherCode in setOf(71, 73, 75, 77, 85, 86)

private enum class DayPhase { DAWN, DAY, DUSK, NIGHT }

private fun dayPhaseFromMinutes(minutes: Int): DayPhase {
  val hour = (minutes / 60).coerceIn(0, 23)
  return when (hour) {
    in 5..7 -> DayPhase.DAWN
    in 8..16 -> DayPhase.DAY
    in 17..19 -> DayPhase.DUSK
    else -> DayPhase.NIGHT
  }
}

private fun rememberStaticNoiseBitmap(): ImageBitmap {
  val size = 128
  val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
  val rng = Random(4207)
  val pixels = IntArray(size * size)
  for (i in pixels.indices) {
    val shade = if (rng.nextBoolean()) 255 else 0
    val alpha = rng.nextInt(4, 14) // subtle grain, ~2-5% opacity
    pixels[i] = (alpha shl 24) or (shade shl 16) or (shade shl 8) or shade
  }
  bmp.setPixels(pixels, 0, size, 0, 0, size, size)
  return bmp.asImageBitmap()
}

/**
 * Single Canvas layer background per screen (C2):
 * Keeps concentric circles and layers:
 * 1. Time-of-day derived vertical gradient
 * 2. 3 soft cloud/organic layers with slow parallax linked to scroll
 * 3. Condition-specific ambient effects (<60 particles total, no blur)
 * 4. Cached static grain (noise) bitmap
 * 5. Soft edge vignette
 * Pauses all animations when off-screen, app paused, or system animations disabled.
 */
@Composable
fun ClimaBackgroundCanvas(
  conditionKind: WeatherConditionKind,
  weatherCode: Int,
  currentMinutes: Int,
  isDarkTheme: Boolean,
  animationsEnabled: Boolean,
  isResumed: Boolean = true,
  isActive: Boolean = true,
  scrollProgressProvider: () -> Float = { 0f },
  modifier: Modifier = Modifier,
) {
  val isSnow = isSnowWeatherCode(weatherCode)
  val (baseTop, baseBottom, accentColor) = when (conditionKind) {
    WeatherConditionKind.CLEAR_DAY -> Triple(SunSkyTop, SunSkyBottom, SunHeroBg)
    WeatherConditionKind.PARTLY_CLOUDY -> Triple(SunSkyTop, CloudySkyBottom, Color(0xFF64B5F6))
    WeatherConditionKind.CLOUDY -> Triple(CloudySkyTop, CloudySkyBottom, CloudyHeroBg)
    WeatherConditionKind.RAIN -> if (isSnow) {
      Triple(Color(0xFF152538), Color(0xFF283E57), Color(0xFFD8ECFF))
    } else {
      Triple(RainSkyTop, RainSkyBottom, RainHeroBg)
    }
    WeatherConditionKind.STORM -> Triple(StormSkyTop, StormSkyBottom, StormHeroBg)
    WeatherConditionKind.FOG -> Triple(FogSkyTop, FogSkyBottom, FogHeroBg)
    WeatherConditionKind.CLEAR_NIGHT -> Triple(NightSkyTop, NightSkyBottom, NightHeroBg)
  }

  val phase = dayPhaseFromMinutes(currentMinutes)
  val phaseTop = when (phase) {
    DayPhase.DAWN -> lerp(baseTop, SunHeroBg, 0.16f)
    DayPhase.DAY -> baseTop
    DayPhase.DUSK -> lerp(baseTop, Color(0xFF8C5362), 0.22f)
    DayPhase.NIGHT -> lerp(baseTop, Color.Black, 0.26f)
  }
  val phaseMid = lerp(phaseTop, baseBottom, 0.52f)
  val phaseBottom = when (phase) {
    DayPhase.DAWN -> lerp(baseBottom, Color(0xFF3E4A68), 0.24f)
    DayPhase.DAY -> baseBottom
    DayPhase.DUSK -> lerp(baseBottom, Color(0xFF35284A), 0.24f)
    DayPhase.NIGHT -> lerp(baseBottom, Color.Black, 0.22f)
  }

  val resolvedTop = if (isDarkTheme) phaseTop else phaseTop.copy(alpha = 0.94f)
  val resolvedMid = if (isDarkTheme) phaseMid else lerp(phaseMid, Color(0xFF8FAAD0), 0.18f)
  val resolvedBottom = if (isDarkTheme) phaseBottom else Color(0xFFE6EEF8)

  val noiseBitmap = remember { rememberStaticNoiseBitmap() }

  val starSpecs = remember {
    val rng = Random(108)
    List(22) {
      Triple(rng.nextFloat(), rng.nextFloat() * 0.62f, rng.nextFloat() * 2f + 1.4f)
    }
  }
  val dropSpecs = remember {
    val rng = Random(209)
    List(28) { idx ->
      Triple(rng.nextFloat(), rng.nextFloat(), idx < 14) // x, yOffset, isNearLayer
    }
  }
  val snowSpecs = remember {
    val rng = Random(311)
    List(26) {
      Triple(rng.nextFloat(), rng.nextFloat(), rng.nextFloat() * 2.5f + 2f)
    }
  }

  val shouldAnimate = animationsEnabled && isResumed && isActive
  val drift: Float
  val flashPulse: Float
  if (shouldAnimate) {
    val transition = rememberInfiniteTransition(label = "bgDrift")
    val driftVal by transition.animateFloat(
      initialValue = 0f,
      targetValue = 1f,
      animationSpec = infiniteRepeatable(
        animation = tween(durationMillis = 12000, easing = LinearEasing),
        repeatMode = RepeatMode.Restart,
      ),
      label = "bgPhase",
    )
    val flashVal by transition.animateFloat(
      initialValue = 0f,
      targetValue = 1f,
      animationSpec = infiniteRepeatable(
        animation = tween(durationMillis = 5200, easing = LinearEasing),
        repeatMode = RepeatMode.Restart,
      ),
      label = "stormFlash",
    )
    drift = driftVal
    flashPulse = flashVal
  } else {
    drift = 0.35f
    flashPulse = 0f
  }

  val waveDrift = sin(drift * 2f * PI).toFloat()

  Canvas(modifier = modifier.fillMaxSize()) {
    val w = size.width
    val h = size.height
    val scrollP = scrollProgressProvider().coerceIn(0f, 1f)

    // 1. Subtle time-of-day derived vertical gradient
    drawRect(
      brush = Brush.verticalGradient(
        0.0f to resolvedTop,
        0.55f to resolvedMid,
        1.0f to resolvedBottom,
      ),
    )

    // Existing concentric ambient circles (preserved)
    val circleCenter = Offset(w * (0.78f + waveDrift * 0.03f), h * (0.14f - scrollP * 0.05f))
    drawCircle(
      color = accentColor.copy(alpha = if (conditionKind == WeatherConditionKind.CLEAR_DAY) 0.14f else 0.08f),
      radius = w * 0.42f,
      center = circleCenter,
    )
    drawCircle(
      color = accentColor.copy(alpha = if (conditionKind == WeatherConditionKind.CLEAR_DAY) 0.08f else 0.045f),
      radius = w * 0.62f,
      center = circleCenter,
    )

    // 2. Organic multi-puff cloud layers with slow drift + scroll parallax (E3)
    val cloudHighlight = lerp(resolvedTop, Color.White, if (isDarkTheme) 0.16f else 0.28f)
    val cloudShadow = lerp(resolvedMid, Color.Black, if (isDarkTheme) 0.14f else 0.06f)
    drawOrganicCloudCluster(
      center = Offset(w * (0.18f + waveDrift * 0.045f), h * (0.16f - scrollP * 0.06f)),
      width = w * 0.78f,
      height = h * 0.14f,
      highlightColor = cloudHighlight.copy(alpha = 0.09f),
      shadowColor = cloudShadow.copy(alpha = 0.05f),
    )
    drawOrganicCloudCluster(
      center = Offset(w * (0.78f - waveDrift * 0.05f), h * (0.31f - scrollP * 0.10f)),
      width = w * 0.86f,
      height = h * 0.16f,
      highlightColor = cloudHighlight.copy(alpha = 0.075f),
      shadowColor = cloudShadow.copy(alpha = 0.04f),
    )
    drawOrganicCloudCluster(
      center = Offset(w * (0.26f + waveDrift * 0.03f), h * (0.56f - scrollP * 0.14f)),
      width = w * 0.82f,
      height = h * 0.15f,
      highlightColor = cloudHighlight.copy(alpha = 0.055f),
      shadowColor = cloudShadow.copy(alpha = 0.03f),
    )

    // 3. Weather-specific atmospheric layers (capped <60 particles, no blur)
    when (conditionKind) {
      WeatherConditionKind.CLEAR_DAY, WeatherConditionKind.PARTLY_CLOUDY -> {
        val sunCenter = Offset(w * (0.80f + waveDrift * 0.02f), h * (0.14f - scrollP * 0.04f))
        // Soft radial halo
        drawCircle(
          brush = Brush.radialGradient(
            colors = listOf(accentColor.copy(alpha = 0.24f), Color.Transparent),
            center = sunCenter,
            radius = w * 0.56f,
          ),
          radius = w * 0.56f,
          center = sunCenter,
        )
        // Soft rotating light rays
        rotate(degrees = drift * 36f, pivot = sunCenter) {
          for (i in 0 until 6) {
            val angle = (i * 60.0) * PI / 180.0
            val rInner = w * 0.12f
            val rOuter = w * 0.58f
            drawLine(
              color = accentColor.copy(alpha = 0.06f),
              start = Offset(
                sunCenter.x + (rInner * cos(angle)).toFloat(),
                sunCenter.y + (rInner * sin(angle)).toFloat(),
              ),
              end = Offset(
                sunCenter.x + (rOuter * cos(angle)).toFloat(),
                sunCenter.y + (rOuter * sin(angle)).toFloat(),
              ),
              strokeWidth = w * 0.045f,
              cap = StrokeCap.Round,
            )
          }
        }
      }
      WeatherConditionKind.RAIN -> {
        if (isSnow) {
          snowSpecs.forEachIndexed { idx, (xf, yf, radius) ->
            val y = ((yf + drift * 0.85f) % 1f) * h * 0.92f
            val x = (xf * w + sin(drift * 2f * PI + idx).toFloat() * 14f).coerceIn(0f, w)
            drawCircle(
              color = Color.White.copy(alpha = 0.22f + (idx % 3) * 0.07f),
              radius = radius,
              center = Offset(x, y),
            )
          }
        } else {
          // Two-depth slanted rain drops + subtle glass sheen
          dropSpecs.forEach { (xf, yf, isNear) ->
            val speed = if (isNear) 1.0f else 0.65f
            val len = if (isNear) 58f else 34f
            val strokeW = if (isNear) 3.0f else 1.8f
            val alpha = if (isNear) 0.20f else 0.10f
            val y = ((yf + drift * speed * 2f) % 1f) * h * 0.92f
            val x = (xf * w)
            drawLine(
              color = accentColor.copy(alpha = alpha),
              start = Offset(x, y),
              end = Offset(x - len * 0.34f, y + len),
              strokeWidth = strokeW,
              cap = StrokeCap.Round,
            )
          }
          // Subtle diagonal glass sheen
          drawLine(
            color = Color.White.copy(alpha = 0.035f),
            start = Offset(w * 0.12f, 0f),
            end = Offset(w * 0.56f, h * 0.72f),
            strokeWidth = w * 0.16f,
          )
        }
      }
      WeatherConditionKind.STORM -> {
        dropSpecs.take(24).forEach { (xf, yf, isNear) ->
          val speed = if (isNear) 1.3f else 0.8f
          val len = if (isNear) 64f else 36f
          val y = ((yf + drift * speed * 2f) % 1f) * h * 0.92f
          val x = xf * w
          drawLine(
            color = accentColor.copy(alpha = if (isNear) 0.22f else 0.12f),
            start = Offset(x, y),
            end = Offset(x - len * 0.42f, y + len),
            strokeWidth = if (isNear) 3.0f else 1.8f,
            cap = StrokeCap.Round,
          )
        }
        // Soft sporadic sheet flash around 0.84..0.90 of cycle
        val flashAlpha = when (flashPulse) {
          in 0.82f..0.85f -> ((flashPulse - 0.82f) / 0.03f) * 0.16f
          in 0.85f..0.91f -> ((0.91f - flashPulse) / 0.06f) * 0.16f
          else -> 0f
        }
        if (flashAlpha > 0f) {
          drawRect(
            brush = Brush.verticalGradient(
              colors = listOf(Color(0xFFE3E9FF).copy(alpha = flashAlpha), Color.Transparent),
              startY = 0f,
              endY = h * 0.65f,
            ),
          )
        }
      }
      WeatherConditionKind.FOG, WeatherConditionKind.CLOUDY -> {
        val isFog = conditionKind == WeatherConditionKind.FOG
        val puffHighlight = lerp(resolvedTop, Color.White, if (isFog) 0.26f else 0.18f)
        val puffShadow = lerp(resolvedBottom, Color.Black, if (isFog) 0.08f else 0.12f)
        val clusters = listOf(
          Triple(0.24f, 0.13f, 0.88f),
          Triple(0.74f, 0.22f, 0.82f),
          Triple(0.32f, 0.36f, 0.94f),
          Triple(0.72f, 0.49f, 0.80f),
          Triple(0.28f, 0.64f, 0.90f),
        )
        clusters.forEachIndexed { idx, (xf, yf, scaleW) ->
          val dir = if (idx % 2 == 0) 1f else -1f
          val x = w * xf + waveDrift * (24f + idx * 5f) * dir
          val y = h * (yf - scrollP * (0.04f + idx * 0.014f))
          drawOrganicCloudCluster(
            center = Offset(x, y),
            width = w * scaleW,
            height = h * (if (isFog) 0.13f else 0.15f),
            highlightColor = puffHighlight.copy(alpha = if (isFog) 0.105f else 0.075f),
            shadowColor = puffShadow.copy(alpha = if (isFog) 0.045f else 0.04f),
          )
        }
      }
      WeatherConditionKind.CLEAR_NIGHT -> {
        starSpecs.forEachIndexed { idx, (xf, yf, r) ->
          val twinkle = 0.5f + 0.5f * sin((drift * 2f * PI) + idx * 1.37).toFloat()
          val alpha = 0.14f + 0.42f * twinkle
          drawCircle(
            color = Color(0xFFDCE7FF).copy(alpha = alpha),
            radius = r,
            center = Offset(w * xf, h * (yf - scrollP * 0.05f)),
          )
        }
      }
    }

    // 4. Cached static grain (noise) tiled across screen at very low alpha
    val tile = noiseBitmap.width
    val cols = (w / tile).toInt() + 1
    val rows = (h / tile).toInt() + 1
    for (row in 0..rows) {
      for (col in 0..cols) {
        drawImage(
          image = noiseBitmap,
          dstOffset = IntOffset(col * tile, row * tile),
          dstSize = IntSize(tile, tile),
          alpha = 0.55f,
        )
      }
    }

    // 5. Soft edge vignette
    drawRect(
      brush = Brush.radialGradient(
        colors = listOf(Color.Transparent, Color.Black.copy(alpha = if (isDarkTheme) 0.28f else 0.12f)),
        center = Offset(w / 2f, h * 0.40f),
        radius = maxOf(w, h) * 0.85f,
      ),
    )
  }
}

/**
 * Draws an organic multi-puff cloud/mist cluster using overlapping soft radial-gradient puffs
 * (zero blur cost, derived tones, soft feathered edges).
 */
private fun DrawScope.drawOrganicCloudCluster(
  center: Offset,
  width: Float,
  height: Float,
  highlightColor: Color,
  shadowColor: Color,
) {
  // Subtle underside shadow puff for atmospheric depth
  val shadowCenter = Offset(center.x, center.y + height * 0.26f)
  val shadowRadius = width * 0.42f
  drawCircle(
    brush = Brush.radialGradient(
      colors = listOf(shadowColor, Color.Transparent),
      center = shadowCenter,
      radius = shadowRadius,
    ),
    radius = shadowRadius,
    center = shadowCenter,
  )

  // Overlapping puffs forming an irregular, natural cloud silhouette
  val puffs = listOf(
    Triple(-0.30f, 0.08f, 0.28f),
    Triple(-0.10f, -0.14f, 0.34f),
    Triple(0.14f, -0.06f, 0.30f),
    Triple(0.32f, 0.10f, 0.26f),
    Triple(0.02f, 0.12f, 0.32f),
  )
  puffs.forEach { (ox, oy, rf) ->
    val puffCenter = Offset(center.x + width * ox, center.y + height * oy)
    val r = maxOf(width * rf, height * 0.85f)
    drawCircle(
      brush = Brush.radialGradient(
        colors = listOf(highlightColor, highlightColor.copy(alpha = highlightColor.alpha * 0.38f), Color.Transparent),
        center = puffCenter,
        radius = r,
      ),
      radius = r,
      center = puffCenter,
    )
  }
}

/**
 * Large organic shape using MaterialShapes + Morph (C4a).
 * Preserves Cookie9Sided for PARTLY_CLOUDY ("mayormente despejado") and morphs smoothly
 * (~650-800ms spring) when weather condition changes.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HeroOrganicBackdrop(
  conditionKind: WeatherConditionKind,
  animationsEnabled: Boolean,
  isResumed: Boolean = true,
  isVisible: Boolean = true,
  modifier: Modifier = Modifier,
) {
  val targetPolygon = remember(conditionKind) { polygonForCondition(conditionKind) }
  var previousPolygon by remember { mutableStateOf(targetPolygon) }
  val morphProgress = remember { Animatable(1f) }
  val currentMorph = remember(previousPolygon, targetPolygon) {
    Morph(previousPolygon, targetPolygon)
  }

  LaunchedEffect(targetPolygon, animationsEnabled) {
    if (previousPolygon != targetPolygon) {
      if (!animationsEnabled) {
        morphProgress.snapTo(1f)
      } else {
        morphProgress.snapTo(0f)
        morphProgress.animateTo(
          targetValue = 1f,
          animationSpec = ClimaMotion.morphSpring(),
        )
      }
      previousPolygon = targetPolygon
    }
  }

  val shouldAnimateLoop = animationsEnabled && isResumed && isVisible
  val pulseScale: Float
  val slowRotation: Float
  if (shouldAnimateLoop) {
    val infinite = rememberInfiniteTransition(label = "heroShapeMotion")
    val s by infinite.animateFloat(
      initialValue = 0.97f,
      targetValue = 1.03f,
      animationSpec = infiniteRepeatable(
        animation = tween(durationMillis = 4800),
        repeatMode = RepeatMode.Reverse,
      ),
      label = "heroScale",
    )
    val r by infinite.animateFloat(
      initialValue = 0f,
      targetValue = 360f,
      animationSpec = infiniteRepeatable(
        animation = tween(durationMillis = 36000, easing = LinearEasing),
        repeatMode = RepeatMode.Restart,
      ),
      label = "heroRotate",
    )
    pulseScale = s
    slowRotation = r
  } else {
    pulseScale = 1f
    slowRotation = 0f
  }

  val fillColor = when (conditionKind) {
    WeatherConditionKind.CLEAR_DAY -> SunHeroBg.copy(alpha = 0.28f)
    WeatherConditionKind.PARTLY_CLOUDY -> Color(0xFF64B5F6).copy(alpha = 0.25f)
    WeatherConditionKind.CLOUDY -> CloudyHeroBg.copy(alpha = 0.26f)
    WeatherConditionKind.RAIN -> RainHeroBg.copy(alpha = 0.25f)
    WeatherConditionKind.STORM -> StormHeroBg.copy(alpha = 0.30f)
    WeatherConditionKind.FOG -> FogHeroBg.copy(alpha = 0.26f)
    WeatherConditionKind.CLEAR_NIGHT -> NightHeroBg.copy(alpha = 0.30f)
  }
  val strokeColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)

  Box(
    modifier = modifier
      .graphicsLayer {
        scaleX = pulseScale
        scaleY = pulseScale
        rotationZ = slowRotation
      }
      .drawWithCache {
        val androidPath = android.graphics.Path()
        val matrix = android.graphics.Matrix()
        onDrawBehind {
          androidPath.reset()
          currentMorph.toPath(morphProgress.value, androidPath)
          matrix.reset()
          val side = minOf(size.width, size.height)
          matrix.setScale(side, side)
          matrix.postTranslate((size.width - side) / 2f, (size.height - side) / 2f)
          androidPath.transform(matrix)
          val composePath = androidPath.asComposePath()
          drawPath(path = composePath, color = fillColor)
          drawPath(
            path = composePath,
            color = strokeColor,
            style = Stroke(width = 3.5f),
          )
        }
      },
  )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun polygonForCondition(kind: WeatherConditionKind): RoundedPolygon =
  when (kind) {
    WeatherConditionKind.CLEAR_DAY -> MaterialShapes.Sunny
    WeatherConditionKind.PARTLY_CLOUDY -> MaterialShapes.Cookie9Sided // preserved for "mayormente despejado"
    WeatherConditionKind.CLOUDY -> MaterialShapes.ClamShell
    WeatherConditionKind.RAIN -> MaterialShapes.Cookie6Sided
    WeatherConditionKind.STORM -> MaterialShapes.SoftBurst
    WeatherConditionKind.FOG -> MaterialShapes.Pill
    WeatherConditionKind.CLEAR_NIGHT -> MaterialShapes.Cookie12Sided
  }

/**
 * Custom geometric Canvas weather icons with clearly visible ambient motion (C4).
 * Uses [sharedClockSec] when provided (single shared clock across hourly/daily strips)
 * so we do not spawn dozens of independent infinite transitions.
 * Loops only run when animate && animationsEnabled && isResumed.
 */
@Composable
fun WeatherConditionIcon(
  weatherCode: Int,
  isDay: Boolean,
  modifier: Modifier = Modifier,
  animate: Boolean = false,
  animationsEnabled: Boolean = true,
  isResumed: Boolean = true,
  sharedClockSec: Float? = null,
) {
  val runLoop = animate && animationsEnabled && isResumed
  val timeSec: Float = when {
    !runLoop -> 0f
    sharedClockSec != null -> sharedClockSec
    else -> {
      val inf = rememberInfiniteTransition(label = "iconMicro")
      val p by inf.animateFloat(
        initialValue = 0f,
        targetValue = 12f,
        animationSpec = infiniteRepeatable(
          animation = tween(durationMillis = 12000, easing = LinearEasing),
          repeatMode = RepeatMode.Restart,
        ),
        label = "iconClockSec",
      )
      p
    }
  }

  val twoPi = (2.0 * PI).toFloat()
  val cloudWave5s = sin(timeSec * twoPi / 5.0f)
  val sunPulse = 1f + sin(timeSec * twoPi / 3.2f) * 0.07f
  val sunDeg = (timeSec / 9.0f) * 360f
  val starWave = 0.5f + 0.5f * sin(timeSec * twoPi / 2.4f)
  val moonHaloWave = 0.5f + 0.5f * sin(timeSec * twoPi / 3.6f)
  val rainPhase = (timeSec / 1.4f) % 1f
  val snowPhase = (timeSec / 3.2f) % 1f
  val stormCycle = (timeSec / 3.0f) % 1f
  val stormFlash = when {
    !runLoop -> 0f
    stormCycle in 0.78f..0.82f -> 1f
    stormCycle in 0.85f..0.89f -> 0.85f
    else -> 0f
  }

  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    val baseSize = minOf(w, h)
    val strokeW = (baseSize * 0.085f).coerceAtLeast(2f)
    // Scale ±4..5dp drift proportionally to icon size (~12–14% of width on 36–38dp icons)
    val cloudDriftX = if (runLoop) cloudWave5s * baseSize * 0.13f else 0f

    when (weatherCode) {
      0 -> if (isDay) {
        drawGeometricSun(
          w = w,
          h = h,
          strokeW = strokeW,
          rayRotationDeg = if (runLoop) sunDeg else 0f,
          pulseScale = if (runLoop) sunPulse else 1f,
        )
      } else {
        drawGeometricMoon(
          w = w,
          h = h,
          starAlpha = if (runLoop) 0.25f + 0.75f * starWave else 1f,
          haloPulse = if (runLoop) moonHaloWave else 0.3f,
          timeSec = if (runLoop) timeSec else 0f,
        )
      }
      1, 2 -> {
        if (isDay) {
          drawGeometricSun(
            w = w * 0.62f,
            h = h * 0.62f,
            strokeW = strokeW * 0.8f,
            offset = Offset(w * 0.30f, -h * 0.02f),
            rayRotationDeg = if (runLoop) sunDeg else 0f,
            pulseScale = if (runLoop) sunPulse else 1f,
          )
        } else {
          drawGeometricMoon(
            w = w * 0.60f,
            h = h * 0.60f,
            offset = Offset(w * 0.34f, -h * 0.02f),
            starAlpha = if (runLoop) 0.30f + 0.70f * starWave else 1f,
            haloPulse = if (runLoop) moonHaloWave else 0.3f,
            timeSec = if (runLoop) timeSec else 0f,
          )
        }
        drawGeometricCloud(
          w,
          h,
          Offset(cloudDriftX, h * 0.15f),
          Color(0xFFE3EEF9),
        )
      }
      3 -> {
        // Back puff drifts counter-phase slightly for clear depth
        drawGeometricCloud(
          w * 0.72f,
          h * 0.72f,
          Offset(w * 0.24f - cloudDriftX * 0.55f, h * 0.02f),
          Color(0xFF9EB4CE),
        )
        drawGeometricCloud(
          w,
          h,
          Offset(cloudDriftX, h * 0.12f),
          Color(0xFFC5D5E8),
        )
      }
      45, 48 -> drawFogLines(
        w = w,
        h = h,
        strokeW = strokeW,
        timeSec = if (runLoop) timeSec else 0f,
      )
      51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> {
        drawGeometricCloud(w, h * 0.80f, Offset(cloudDriftX * 0.4f, 0f), Color(0xFF9EC5E8))
        drawRainDrops(w, h, strokeW, progress = if (runLoop) rainPhase else 0.2f)
      }
      71, 73, 75, 77, 85, 86 -> {
        drawGeometricCloud(w, h * 0.80f, Offset(cloudDriftX * 0.4f, 0f), Color(0xFFD5E9FF))
        drawSnowDots(w, h, progress = if (runLoop) snowPhase else 0.2f, timeSec = if (runLoop) timeSec else 0f)
      }
      95, 96, 99 -> {
        val cloudColor = if (stormFlash > 0f) lerp(Color(0xFF8CA5C9), Color(0xFFDCE8FF), stormFlash * 0.45f) else Color(0xFF8CA5C9)
        val shiverX = if (stormFlash > 0f) sin(timeSec * 60f) * w * 0.03f else 0f
        drawGeometricCloud(w, h * 0.78f, Offset(cloudDriftX * 0.35f + shiverX, 0f), cloudColor)
        val boltColor = if (stormFlash > 0f) Color(0xFFFFF59D) else Color(0xFFFFD54F)
        val boltAlpha = if (runLoop) (0.72f + stormFlash * 0.28f).coerceIn(0f, 1f) else 1f
        drawStormBolt(w, h, boltAlpha, boltColor)
      }
      else -> drawGeometricCloud(w, h, Offset(cloudDriftX, 0f), Color(0xFFCFE0F5))
    }
  }
}

private fun DrawScope.drawGeometricSun(
  w: Float,
  h: Float,
  strokeW: Float,
  offset: Offset = Offset.Zero,
  rayRotationDeg: Float = 0f,
  pulseScale: Float = 1f,
) {
  val center = Offset(offset.x + w / 2f, offset.y + h / 2f)
  val baseR = minOf(w, h) * 0.25f
  val r = baseR * pulseScale
  drawCircle(color = Color(0xFFFFC14D).copy(alpha = 0.20f), radius = r * 1.38f, center = center)
  drawCircle(color = Color(0xFFFFC14D), radius = r, center = center)
  val rayInner = baseR * 1.30f
  val rayOuter = baseR * (1.72f + (pulseScale - 1f) * 1.4f)
  rotate(degrees = rayRotationDeg, pivot = center) {
    for (i in 0 until 8) {
      val angle = (i * 45.0) * PI / 180.0
      drawLine(
        color = Color(0xFFFFD57A),
        start = Offset(
          center.x + (rayInner * cos(angle)).toFloat(),
          center.y + (rayInner * sin(angle)).toFloat(),
        ),
        end = Offset(
          center.x + (rayOuter * cos(angle)).toFloat(),
          center.y + (rayOuter * sin(angle)).toFloat(),
        ),
        strokeWidth = strokeW,
        cap = StrokeCap.Round,
      )
    }
  }
}

private fun DrawScope.drawGeometricMoon(
  w: Float,
  h: Float,
  offset: Offset = Offset.Zero,
  starAlpha: Float = 1f,
  haloPulse: Float = 0.3f,
  timeSec: Float = 0f,
) {
  val cx = offset.x + w * 0.46f
  val cy = offset.y + h * 0.52f
  val r = minOf(w, h) * 0.29f
  // Subtle pulsing halo behind the crescent
  drawCircle(
    color = Color(0xFFD5E1FF).copy(alpha = 0.10f + 0.14f * haloPulse),
    radius = r * (1.32f + 0.18f * haloPulse),
    center = Offset(cx, cy),
  )
  val path = Path().apply {
    addOval(Rect(cx - r, cy - r, cx + r, cy + r))
  }
  val cutout = Path().apply {
    addOval(Rect(cx - r * 0.35f, cy - r * 1.15f, cx + r * 1.25f, cy + r * 0.55f))
  }
  val crescent = Path.combine(PathOperation.Difference, path, cutout)
  drawPath(crescent, color = Color(0xFFD5E1FF))
  // Twinkling stars in offset phases
  val s1 = (0.25f + 0.75f * (0.5f + 0.5f * sin(timeSec * 2.8f))).coerceIn(0.2f, 1f)
  val s2 = (0.25f + 0.75f * (0.5f + 0.5f * sin(timeSec * 3.4f + 2.1f))).coerceIn(0.2f, 1f)
  drawCircle(
    color = Color(0xFFFFDF8E).copy(alpha = (if (timeSec == 0f) starAlpha else s1).coerceIn(0.2f, 1f)),
    radius = r * 0.16f,
    center = Offset(offset.x + w * 0.78f, offset.y + h * 0.25f),
  )
  drawCircle(
    color = Color(0xFFFFF2C2).copy(alpha = (if (timeSec == 0f) 0.75f else s2).coerceIn(0.2f, 1f)),
    radius = r * 0.10f,
    center = Offset(offset.x + w * 0.18f, offset.y + h * 0.26f),
  )
}

private fun DrawScope.drawGeometricCloud(
  w: Float,
  h: Float,
  offset: Offset,
  color: Color,
) {
  val baseHeight = h * 0.36f
  val baseTop = offset.y + h * 0.42f
  drawRoundRect(
    color = color,
    topLeft = Offset(offset.x + w * 0.14f, baseTop),
    size = Size(w * 0.72f, baseHeight),
    cornerRadius = CornerRadius(baseHeight / 2f, baseHeight / 2f),
  )
  drawCircle(
    color = color,
    radius = w * 0.20f,
    center = Offset(offset.x + w * 0.44f, baseTop),
  )
  drawCircle(
    color = color,
    radius = w * 0.14f,
    center = Offset(offset.x + w * 0.65f, baseTop + h * 0.04f),
  )
}

private fun DrawScope.drawFogLines(w: Float, h: Float, strokeW: Float, timeSec: Float = 0f) {
  val color = Color(0xFFBACAD9)
  val twoPi = (2.0 * PI).toFloat()
  val lines = listOf(
    Triple(0.30f, 3.6f, 0.13f),
    Triple(0.50f, 5.0f, -0.15f),
    Triple(0.70f, 4.2f, 0.11f),
  )
  lines.forEachIndexed { idx, (yFrac, period, amp) ->
    val dx = if (timeSec == 0f) 0f else sin(timeSec * twoPi / period) * w * amp
    val startX = (if (idx == 1) w * 0.12f else w * 0.20f) + dx
    val endX = (if (idx == 1) w * 0.88f else w * 0.80f) + dx
    drawLine(
      color = color.copy(alpha = 0.92f - idx * 0.16f),
      start = Offset(startX, h * yFrac),
      end = Offset(endX, h * yFrac),
      strokeWidth = strokeW * 1.15f,
      cap = StrokeCap.Round,
    )
  }
}

private fun DrawScope.drawRainDrops(w: Float, h: Float, strokeW: Float, progress: Float = 0f) {
  val color = Color(0xFF63C5FF)
  val xs = listOf(0.24f, 0.42f, 0.60f, 0.78f)
  xs.forEachIndexed { idx, xf ->
    val dropPhase = (progress + idx * 0.25f) % 1f
    val topY = h * (0.58f + dropPhase * 0.30f)
    val fadeIn = (dropPhase / 0.18f).coerceIn(0f, 1f)
    val fadeOut = ((1f - dropPhase) / 0.25f).coerceIn(0f, 1f)
    val alpha = minOf(fadeIn, fadeOut).coerceIn(0.15f, 1f)
    drawLine(
      color = color.copy(alpha = alpha),
      start = Offset(w * xf, topY),
      end = Offset(w * xf - w * 0.06f, topY + h * 0.16f),
      strokeWidth = strokeW * 0.95f,
      cap = StrokeCap.Round,
    )
  }
}

private fun DrawScope.drawSnowDots(w: Float, h: Float, progress: Float = 0f, timeSec: Float = 0f) {
  val color = Color(0xFFE6F3FF)
  val twoPi = (2.0 * PI).toFloat()
  listOf(0.26f to 0.0f, 0.44f to 0.35f, 0.62f to 0.65f, 0.76f to 0.18f).forEachIndexed { idx, (xf, offset) ->
    val p = (progress + offset) % 1f
    val xDrift = sin((timeSec * twoPi / 2.6f) + idx * 1.4f) * w * 0.08f
    val y = h * (0.60f + p * 0.32f)
    val fadeIn = (p / 0.18f).coerceIn(0f, 1f)
    val fadeOut = ((1f - p) / 0.24f).coerceIn(0f, 1f)
    drawCircle(
      color = color.copy(alpha = minOf(fadeIn, fadeOut).coerceIn(0.2f, 1f)),
      radius = minOf(w, h) * 0.055f,
      center = Offset(w * xf + xDrift, y),
    )
  }
}

private fun DrawScope.drawStormBolt(
  w: Float,
  h: Float,
  alpha: Float = 1f,
  color: Color = Color(0xFFFFD54F),
) {
  val path = Path().apply {
    moveTo(w * 0.54f, h * 0.56f)
    lineTo(w * 0.40f, h * 0.75f)
    lineTo(w * 0.52f, h * 0.75f)
    lineTo(w * 0.43f, h * 0.96f)
    lineTo(w * 0.64f, h * 0.71f)
    lineTo(w * 0.51f, h * 0.71f)
    close()
  }
  drawPath(
    path = path,
    color = color.copy(alpha = alpha),
  )
}

