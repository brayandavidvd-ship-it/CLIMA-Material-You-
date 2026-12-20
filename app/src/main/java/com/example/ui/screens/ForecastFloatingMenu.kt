package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.example.data.ai.ContextualAiPrompts
import com.example.data.ai.ContextualAiStore
import com.example.data.remote.GeminiAdvisorRepository
import com.example.model.DailyForecastItem
import com.example.model.HourlyForecastItem
import com.example.model.TemperatureUnit
import com.example.model.UserProfile
import com.example.model.WeatherCodeMapper
import com.example.model.WeatherSnapshot
import com.example.model.WindUnit
import com.example.ui.components.ClimaMotion
import com.example.ui.components.ContextualAiResponseCard
import com.example.ui.components.ContextualAiUiState
import com.example.ui.components.WeatherConditionIcon
import com.example.ui.components.staggeredViewportEntry
import com.example.ui.theme.LocalClimaTokens
import com.example.ui.theme.OutfitFontFamily
import com.example.util.UnitFormatter
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

sealed interface ForecastMenuTarget {
  val key: String
  val anchorRectInWindow: Rect?

  data class Hour(
    val item: HourlyForecastItem,
    override val anchorRectInWindow: Rect?,
  ) : ForecastMenuTarget {
    override val key: String get() = "hour_${item.isoTime}"
  }

  data class Day(
    val item: DailyForecastItem,
    override val anchorRectInWindow: Rect?,
  ) : ForecastMenuTarget {
    override val key: String get() = "day_${item.isoDate}"
  }
}

/**
 * Floating anchored container-transform mini menu for "Por horas" and "10 días" capsules (A3).
 * - Opens expanding from the tapped capsule rect with Expressive spring + morph.
 * - Morphs/glides smoothly to a new capsule when tapped while open (without closing).
 * - Closes on outside tap, vertical swipe, or predictive back (BackHandler).
 * - Shows local summary template always, plus optional "Preguntar a la IA" (only with API key)
 *   rendered with ContextualAiResponseCard (A5) and cached in ContextualAiStore (E1).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ForecastFloatingMenuOverlay(
  target: ForecastMenuTarget,
  isOpen: Boolean,
  weather: WeatherSnapshot,
  profile: UserProfile,
  tempUnit: TemperatureUnit,
  windUnit: WindUnit,
  hasApiKey: Boolean,
  apiKey: String,
  animationsEnabled: Boolean,
  isResumed: Boolean,
  visibleHourBounds: Map<String, Pair<HourlyForecastItem, Rect>>,
  visibleDayBounds: Map<String, Pair<DailyForecastItem, Rect>>,
  hourlyViewportRect: Rect? = null,
  dailyViewportRect: Rect? = null,
  sharedIconClock: Float? = null,
  onSwitchTarget: (ForecastMenuTarget) -> Unit,
  onRequestClose: () -> Unit,
  onDismissComplete: () -> Unit,
) {
  val context = LocalContext.current
  val density = LocalDensity.current
  val tokens = LocalClimaTokens.current
  val haptics = LocalHapticFeedback.current
  val scope = rememberCoroutineScope()
  val store = remember(context) { ContextualAiStore.getInstance(context) }
  val geminiRepo = remember { GeminiAdvisorRepository() }

  var overlayWindowPos by remember { mutableStateOf(Offset.Zero) }
  var dragOffsetY by remember { mutableFloatStateOf(0f) }

  val openProgress = remember { Animatable(if (animationsEnabled) 0f else 1f) }
  val animLeft = remember { Animatable(0f) }
  val animTop = remember { Animatable(0f) }
  val animWidth = remember { Animatable(0f) }
  val animHeight = remember { Animatable(0f) }
  var hasPositionedOnce by remember { mutableStateOf(false) }

  var aiState by remember { mutableStateOf<ContextualAiUiState>(ContextualAiUiState.Idle) }

  val maxWindForDay: (DailyForecastItem) -> Double? = remember(weather.hourly24) {
    { day ->
      weather.hourly24
        .filter { it.isoTime.startsWith(day.isoDate) }
        .maxOfOrNull { it.windSpeedKmh }
    }
  }

  val queryInfo = remember(target, weather, profile, tempUnit, windUnit) {
    when (target) {
      is ForecastMenuTarget.Hour -> {
        val fp = ContextualAiPrompts.hourFingerprint(target.item, weather, profile, tempUnit, windUnit)
        val prompt = ContextualAiPrompts.buildHourPrompt(target.item, weather, profile, tempUnit, windUnit)
        Triple(target.key, fp, prompt)
      }
      is ForecastMenuTarget.Day -> {
        val maxWind = maxWindForDay(target.item)
        val sunrise = extractTimeHHmm(target.item.sunriseIso)
        val sunset = extractTimeHHmm(target.item.sunsetIso)
        val fp = ContextualAiPrompts.dayFingerprint(target.item, weather, maxWind, profile, tempUnit, windUnit)
        val prompt = ContextualAiPrompts.buildDayPrompt(target.item, weather, maxWind, sunrise, sunset, profile, tempUnit, windUnit)
        Triple(target.key, fp, prompt)
      }
    }
  }

  val (queryId, dataFingerprint, aiPrompt) = queryInfo

  // Load cached response instantaneously whenever target changes (E1 + A5)
  LaunchedEffect(queryId, dataFingerprint, hasApiKey) {
    if (!hasApiKey) {
      aiState = ContextualAiUiState.Idle
    } else {
      val cached = store.get(queryId, dataFingerprint)
      aiState = if (cached != null) {
        ContextualAiUiState.Success(text = cached.text, fromCache = true)
      } else {
        ContextualAiUiState.Idle
      }
    }
  }

  val askAi: () -> Unit = {
    if (hasApiKey && apiKey.isNotBlank()) {
      val activeQueryId = queryId
      val activeFingerprint = dataFingerprint
      val activePrompt = aiPrompt
      aiState = ContextualAiUiState.Loading
      scope.launch {
        when (val result = geminiRepo.fetchShortText(apiKey, activePrompt, maxChars = 640)) {
          is GeminiAdvisorRepository.ShortTextResult.Success -> {
            store.put(activeQueryId, activeFingerprint, result.text, result.finishReason)
            if (queryId == activeQueryId && dataFingerprint == activeFingerprint) {
              aiState = ContextualAiUiState.Success(text = result.text, fromCache = false)
            }
          }
          is GeminiAdvisorRepository.ShortTextResult.Incomplete -> {
            if (queryId == activeQueryId && dataFingerprint == activeFingerprint) {
              aiState = ContextualAiUiState.Error(
                messageEs = "La respuesta llegó incompleta. Toca Reintentar.",
                canRetry = true,
              )
            }
          }
          GeminiAdvisorRepository.ShortTextResult.QuotaExceeded -> {
            aiState = ContextualAiUiState.Error(
              messageEs = "Se alcanzó el límite temporal de tu clave de Gemini.",
              canRetry = true,
            )
          }
          GeminiAdvisorRepository.ShortTextResult.InvalidOrAuthError -> {
            aiState = ContextualAiUiState.Error(
              messageEs = "Tu clave de Gemini no es válida. Revísala en Ajustes.",
              canRetry = false,
            )
          }
          GeminiAdvisorRepository.ShortTextResult.TransientError -> {
            aiState = ContextualAiUiState.Error(
              messageEs = "Sin conexión o error al consultar la IA.",
              canRetry = true,
            )
          }
        }
      }
    }
  }

  BackHandler(enabled = isOpen) {
    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    onRequestClose()
  }

  LaunchedEffect(isOpen, animationsEnabled) {
    if (isOpen) {
      dragOffsetY = 0f
      if (!animationsEnabled) {
        openProgress.snapTo(1f)
      } else {
        openProgress.animateTo(
          targetValue = 1f,
          animationSpec = ClimaMotion.spatialSpring(dampingRatio = 0.78f, stiffness = 290f),
        )
      }
    } else {
      if (!animationsEnabled) {
        openProgress.snapTo(0f)
      } else {
        openProgress.animateTo(
          targetValue = 0f,
          animationSpec = ClimaMotion.spatialSpring(dampingRatio = 0.88f, stiffness = 360f),
        )
      }
      onDismissComplete()
    }
  }

  BoxWithConstraints(
    modifier = Modifier
      .fillMaxSize()
      .onGloballyPositioned { overlayWindowPos = it.positionInWindow() }
      .testTag("forecast_floating_menu_overlay"),
  ) {
    val fullW = with(density) { maxWidth.toPx() }
    val fullH = with(density) { maxHeight.toPx() }
    val sideMarginPx = with(density) { 16.dp.toPx() }
    val topSafePx = with(density) { 86.dp.toPx() }
    val bottomSafePx = with(density) { 28.dp.toPx() }
    val gapPx = with(density) { 10.dp.toPx() }

    val latestTarget by rememberUpdatedState(target)
    val latestHourBounds by rememberUpdatedState(visibleHourBounds)
    val latestDayBounds by rememberUpdatedState(visibleDayBounds)
    val latestHourViewport by rememberUpdatedState(hourlyViewportRect)
    val latestDayViewport by rememberUpdatedState(dailyViewportRect)
    val latestOverlayPos by rememberUpdatedState(overlayWindowPos)

    // EC2: Measure real content height dynamically so NO empty blank gap appears without API key,
    // and cards with multi-line AI responses grow freely without clipping!
    var measuredContentHeightPx by remember { mutableFloatStateOf(0f) }
    val maxAllowedH = (fullH - topSafePx - bottomSafePx).coerceAtLeast(with(density) { 180.dp.toPx() })
    val fallbackEstimateH = with(density) {
      when {
        !hasApiKey -> if (target is ForecastMenuTarget.Hour) 216.dp else 224.dp
        aiState is ContextualAiUiState.Success -> 340.dp
        aiState is ContextualAiUiState.Loading -> 290.dp
        aiState is ContextualAiUiState.Error -> 300.dp
        else -> 268.dp
      }.toPx()
    }
    val desiredW = (fullW - sideMarginPx * 2f).coerceAtMost(with(density) { 380.dp.toPx() })
    val desiredH = (if (measuredContentHeightPx > 10f) measuredContentHeightPx else fallbackEstimateH)
      .coerceIn(with(density) { 140.dp.toPx() }, maxAllowedH)

    val anchorLocal = target.anchorRectInWindow?.let { r ->
      Rect(
        left = r.left - overlayWindowPos.x,
        top = r.top - overlayWindowPos.y,
        right = r.right - overlayWindowPos.x,
        bottom = r.bottom - overlayWindowPos.y,
      )
    } ?: Rect(
      left = (fullW - with(density) { 72.dp.toPx() }) / 2f,
      top = fullH * 0.48f,
      right = (fullW + with(density) { 72.dp.toPx() }) / 2f,
      bottom = fullH * 0.48f + with(density) { 120.dp.toPx() },
    )

    val spaceAbove = anchorLocal.top - topSafePx - gapPx
    val spaceBelow = (fullH - bottomSafePx) - anchorLocal.bottom - gapPx
    val placeAbove = spaceAbove >= desiredH || spaceAbove >= spaceBelow

    val targetTopPx = if (placeAbove) {
      (anchorLocal.top - gapPx - desiredH).coerceIn(topSafePx, (fullH - bottomSafePx - desiredH).coerceAtLeast(topSafePx))
    } else {
      (anchorLocal.bottom + gapPx).coerceIn(topSafePx, (fullH - bottomSafePx - desiredH).coerceAtLeast(topSafePx))
    }
    val targetLeftPx = (anchorLocal.center.x - desiredW / 2f)
      .coerceIn(sideMarginPx, (fullW - sideMarginPx - desiredW).coerceAtLeast(sideMarginPx))

    // Smoothly glide/morph to new bounds when switching capsules or when AI content expands
    LaunchedEffect(target.key, targetLeftPx, targetTopPx, desiredW, desiredH, animationsEnabled) {
      if (!hasPositionedOnce || !animationsEnabled) {
        animLeft.snapTo(targetLeftPx)
        animTop.snapTo(targetTopPx)
        animWidth.snapTo(desiredW)
        animHeight.snapTo(desiredH)
        hasPositionedOnce = true
      } else {
        val spec = ClimaMotion.spatialSpring<Float>(dampingRatio = 0.78f, stiffness = 310f)
        launch { animLeft.animateTo(targetLeftPx, spec) }
        launch { animTop.animateTo(targetTopPx, spec) }
        launch { animWidth.animateTo(desiredW, spec) }
        launch { animHeight.animateTo(desiredH, spec) }
      }
    }

    val p = openProgress.value
    val scrimAlpha = (p * 0.34f).coerceIn(0f, 0.34f)
    val contentAlpha = ((p - 0.16f) / 0.65f).coerceIn(0f, 1f)

    val drawLeft = lerp(anchorLocal.left, animLeft.value, p.coerceIn(0f, 1.04f))
    val drawTop = lerp(anchorLocal.top, animTop.value, p.coerceIn(0f, 1.04f)) + dragOffsetY
    val drawW = lerp(anchorLocal.width, animWidth.value, p.coerceIn(0f, 1.04f)).coerceAtLeast(56f)
    val drawH = lerp(anchorLocal.height, animHeight.value, p.coerceIn(0f, 1.04f)).coerceAtLeast(56f)
    val swipeFade = (1f - abs(dragOffsetY) / 260f).coerceIn(0.45f, 1f)

    // EC3: Light scrim — ONLY intercepts taps while open; clips every capsule hit rect to its
    // real visible LazyRow viewport so edge/far cards switch reliably in ANY order!
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(Color.Black.copy(alpha = scrimAlpha))
        .then(
          if (isOpen) {
            Modifier.pointerInput(Unit) {
              detectTapGestures { localTap ->
                val windowTap = Offset(localTap.x + latestOverlayPos.x, localTap.y + latestOverlayPos.y)
                val curTarget = latestTarget
                val hourClip = latestHourViewport
                val hitHour = latestHourBounds.values.firstOrNull { (_, rect) ->
                  val effective = if (hourClip != null) rect.intersect(hourClip) else rect
                  effective.width > 8f && effective.height > 8f && effective.contains(windowTap)
                }
                if (hitHour != null) {
                  val nextKey = "hour_${hitHour.first.isoTime}"
                  if (nextKey != curTarget.key) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val clippedAnchor = if (hourClip != null) hitHour.second.intersect(hourClip) else hitHour.second
                    onSwitchTarget(ForecastMenuTarget.Hour(hitHour.first, clippedAnchor))
                  }
                  return@detectTapGestures
                }
                val dayClip = latestDayViewport
                val hitDay = latestDayBounds.values.firstOrNull { (_, rect) ->
                  val effective = if (dayClip != null) rect.intersect(dayClip) else rect
                  effective.width > 8f && effective.height > 8f && effective.contains(windowTap)
                }
                if (hitDay != null) {
                  val nextKey = "day_${hitDay.first.isoDate}"
                  if (nextKey != curTarget.key) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val clippedAnchor = if (dayClip != null) hitDay.second.intersect(dayClip) else hitDay.second
                    onSwitchTarget(ForecastMenuTarget.Day(hitDay.first, clippedAnchor))
                  }
                  return@detectTapGestures
                }
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onRequestClose()
              }
            }
          } else {
            Modifier
          },
        ),
    )

    // Floating Menu Card (wraps content cleanly inside maxAllowedH)
    Surface(
      shape = RoundedCornerShape(30.dp),
      color = tokens.opaqueCardBg.copy(alpha = 1f),
      contentColor = tokens.onCardPrimary,
      shadowElevation = 12.dp,
      tonalElevation = 0.dp,
      border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
      modifier = Modifier
        .offset { IntOffset(drawLeft.roundToInt(), drawTop.roundToInt()) }
        .width(with(density) { drawW.toDp() })
        .heightIn(max = with(density) { maxAllowedH.toDp() })
        .wrapContentHeight()
        .graphicsLayer { alpha = swipeFade }
        .pointerInput(isOpen) {
          if (!isOpen) return@pointerInput
          detectVerticalDragGestures(
            onDragEnd = {
              if (abs(dragOffsetY) > 120f) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onRequestClose()
              } else {
                dragOffsetY = 0f
              }
            },
            onDragCancel = { dragOffsetY = 0f },
            onVerticalDrag = { _, dragAmount ->
              dragOffsetY = (dragOffsetY + dragAmount).coerceIn(-180f, 180f)
            },
          )
        }
        .testTag("forecast_floating_menu_card"),
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .onSizeChanged { measuredContentHeightPx = it.height.toFloat() }
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 18.dp, vertical = 14.dp)
          .graphicsLayer { alpha = contentAlpha },
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        // Subtle drag handle
        Box(
          modifier = Modifier
            .align(Alignment.CenterHorizontally)
            .width(34.dp)
            .height(4.dp)
            .background(Color.White.copy(alpha = 0.25f), RoundedCornerShape(2.dp)),
        )

        AnimatedContent(
          targetState = target,
          transitionSpec = {
            if (animationsEnabled) {
              fadeIn(tween(180)) togetherWith fadeOut(tween(140))
            } else {
              fadeIn(tween(0)) togetherWith fadeOut(tween(0))
            }
          },
          label = "forecastMenuContent",
        ) { activeTarget ->
          Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            when (activeTarget) {
              is ForecastMenuTarget.Hour -> {
                val h = activeTarget.item
                val condLabel = WeatherCodeMapper.toSpanishLabel(h.weatherCode, h.isDay)
                val localSummary = buildHourLocalSummary(h, condLabel, tempUnit, windUnit)

                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .staggeredViewportEntry(0, animationsEnabled, stepDelayMs = 35L, translationOffsetPx = 14f),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                  WeatherConditionIcon(
                    weatherCode = h.weatherCode,
                    isDay = h.isDay,
                    animate = isOpen,
                    animationsEnabled = animationsEnabled,
                    isResumed = isResumed,
                    sharedClockSec = sharedIconClock,
                    modifier = Modifier.size(72.dp),
                  )
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = h.hourLabel,
                      style = MaterialTheme.typography.titleMedium,
                      color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                      text = UnitFormatter.formatTempWithUnit(h.tempC, tempUnit),
                      fontFamily = OutfitFontFamily,
                      fontWeight = FontWeight.Bold,
                      fontSize = 30.sp,
                      color = tokens.onCardPrimary,
                    )
                    Text(
                      text = condLabel,
                      style = MaterialTheme.typography.bodySmall,
                      color = tokens.onCardSecondary,
                    )
                  }
                }

                FlowRow(
                  modifier = Modifier
                    .fillMaxWidth()
                    .staggeredViewportEntry(1, animationsEnabled, stepDelayMs = 35L, translationOffsetPx = 14f),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  MenuMetricChip("Sensación ${UnitFormatter.formatTemp(h.apparentTempC, tempUnit)}")
                  MenuMetricChip("Lluvia ${h.rainProbability}%")
                  MenuMetricChip("Viento ${UnitFormatter.formatWind(h.windSpeedKmh, windUnit)}")
                }

                Text(
                  text = localSummary,
                  style = MaterialTheme.typography.bodySmall,
                  color = tokens.onCardSecondary,
                  modifier = Modifier.staggeredViewportEntry(2, animationsEnabled, stepDelayMs = 35L, translationOffsetPx = 14f),
                )
              }

              is ForecastMenuTarget.Day -> {
                val d = activeTarget.item
                val condLabel = WeatherCodeMapper.toSpanishLabel(d.weatherCode, isDay = true)
                val maxWind = maxWindForDay(d)
                val sunriseShort = extractTimeHHmm(d.sunriseIso)
                val sunsetShort = extractTimeHHmm(d.sunsetIso)
                val localSummary = buildDayLocalSummary(d, condLabel, maxWind, sunriseShort, sunsetShort, tempUnit, windUnit)

                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .staggeredViewportEntry(0, animationsEnabled, stepDelayMs = 35L, translationOffsetPx = 14f),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                  WeatherConditionIcon(
                    weatherCode = d.weatherCode,
                    isDay = true,
                    animate = isOpen,
                    animationsEnabled = animationsEnabled,
                    isResumed = isResumed,
                    sharedClockSec = sharedIconClock,
                    modifier = Modifier.size(72.dp),
                  )
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = d.dayLabel,
                      style = MaterialTheme.typography.titleMedium,
                      color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                      text = "${UnitFormatter.formatTemp(d.tempMaxC, tempUnit)} / ${UnitFormatter.formatTemp(d.tempMinC, tempUnit)}",
                      fontFamily = OutfitFontFamily,
                      fontWeight = FontWeight.Bold,
                      fontSize = 28.sp,
                      color = tokens.onCardPrimary,
                    )
                    Text(
                      text = condLabel,
                      style = MaterialTheme.typography.bodySmall,
                      color = tokens.onCardSecondary,
                    )
                  }
                }

                FlowRow(
                  modifier = Modifier
                    .fillMaxWidth()
                    .staggeredViewportEntry(1, animationsEnabled, stepDelayMs = 35L, translationOffsetPx = 14f),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  MenuMetricChip("Lluvia ${d.rainProbabilityMax}%")
                  if (maxWind != null) {
                    MenuMetricChip("Viento ${UnitFormatter.formatWind(maxWind, windUnit)}")
                  } else {
                    MenuMetricChip("UV máx ${String.format(Locale.US, "%.0f", d.uvIndexMax)}")
                  }
                  if (!sunriseShort.isNullOrBlank() && !sunsetShort.isNullOrBlank()) {
                    MenuMetricChip("$sunriseShort – $sunsetShort")
                  }
                }

                Text(
                  text = localSummary,
                  style = MaterialTheme.typography.bodySmall,
                  color = tokens.onCardSecondary,
                  modifier = Modifier.staggeredViewportEntry(2, animationsEnabled, stepDelayMs = 35L, translationOffsetPx = 14f),
                )
              }
            }
          }
        }

        // Optional AI section: ONLY composed when API key is configured (no gap without key)
        if (hasApiKey) {
          if (aiState is ContextualAiUiState.Idle) {
            FilledTonalButton(
              onClick = askAi,
              shape = RoundedCornerShape(20.dp),
              modifier = Modifier
                .fillMaxWidth()
                .sizeIn(minHeight = 48.dp)
                .testTag("forecast_menu_ask_ai_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(Modifier.width(8.dp))
              Text("Preguntar a la IA")
            }
          } else {
            ContextualAiResponseCard(
              state = aiState,
              animationsEnabled = animationsEnabled,
              isResumed = isResumed,
              isVisible = isOpen,
              onRetry = askAi,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun MenuMetricChip(label: String) {
  val tokens = LocalClimaTokens.current
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = tokens.opaqueCardElevatedBg,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = tokens.onCardPrimary,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
    )
  }
}

private fun extractTimeHHmm(iso: String): String? {
  val idx = iso.indexOf('T')
  if (idx == -1 || idx + 6 > iso.length) return null
  return iso.substring(idx + 1, idx + 6)
}

private fun buildHourLocalSummary(
  h: HourlyForecastItem,
  conditionLabel: String,
  tempUnit: TemperatureUnit,
  windUnit: WindUnit,
): String {
  val rainPart = if (h.rainProbability >= 40) {
    "alta probabilidad de lluvia (${h.rainProbability}%)"
  } else if (h.rainProbability >= 20) {
    "posible llovizna (${h.rainProbability}%)"
  } else {
    "baja probabilidad de lluvia (${h.rainProbability}%)"
  }
  val windPart = if (h.windSpeedKmh >= 22.0) {
    "y viento moderado de ${UnitFormatter.formatWind(h.windSpeedKmh, windUnit)}"
  } else {
    "con viento ligero (${UnitFormatter.formatWind(h.windSpeedKmh, windUnit)})"
  }
  return "$conditionLabel con sensación de ${UnitFormatter.formatTempWithUnit(h.apparentTempC, tempUnit)}, $rainPart $windPart."
}

private fun buildDayLocalSummary(
  d: DailyForecastItem,
  conditionLabel: String,
  maxWindKmh: Double?,
  sunriseShort: String?,
  sunsetShort: String?,
  tempUnit: TemperatureUnit,
  windUnit: WindUnit,
): String {
  val rainPart = if (d.rainProbabilityMax >= 40) {
    "Probabilidad de lluvia alta (${d.rainProbabilityMax}%)."
  } else {
    "Probabilidad máxima de lluvia de ${d.rainProbabilityMax}%."
  }
  val windPart = maxWindKmh?.let { " Viento hasta ${UnitFormatter.formatWind(it, windUnit)}." } ?: ""
  val sunPart = if (!sunriseShort.isNullOrBlank() && !sunsetShort.isNullOrBlank()) {
    " Luz solar de $sunriseShort a $sunsetShort."
  } else ""
  return "$conditionLabel entre ${UnitFormatter.formatTemp(d.tempMinC, tempUnit)} y ${UnitFormatter.formatTemp(d.tempMaxC, tempUnit)}. $rainPart$windPart$sunPart"
}
