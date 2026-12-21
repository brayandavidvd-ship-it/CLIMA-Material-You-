package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBars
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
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
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.example.data.ai.ContextualAiPrompts
import com.example.data.ai.ContextualAiStore
import com.example.data.remote.GeminiAdvisorRepository
import com.example.model.DailyForecastItem
import com.example.model.GeminiModel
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
  geminiModel: GeminiModel = GeminiModel.FLASH_LITE,
  animationsEnabled: Boolean,
  isResumed: Boolean,
  visibleHourBounds: Map<String, Pair<HourlyForecastItem, Rect>>,
  visibleDayBounds: Map<String, Pair<DailyForecastItem, Rect>>,
  hourlyViewportRect: Rect? = null,
  dailyViewportRect: Rect? = null,
  topObstacleBottomInWindow: Float? = null,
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

  // Synchronous in-memory hydration so frame 1 is always exact (zero flash of stale state)
  var aiState by remember(queryId, dataFingerprint, hasApiKey) {
    mutableStateOf<ContextualAiUiState>(
      if (!hasApiKey) {
        ContextualAiUiState.Idle
      } else {
        store.get(queryId, dataFingerprint)?.let { cached ->
          ContextualAiUiState.Success(text = cached.text, fromCache = true)
        } ?: ContextualAiUiState.Idle
      },
    )
  }

  val askAi: () -> Unit = {
    if (hasApiKey && apiKey.isNotBlank()) {
      val activeQueryId = queryId
      val activeFingerprint = dataFingerprint
      val activePrompt = aiPrompt
      aiState = ContextualAiUiState.Loading
      scope.launch {
        when (val result = geminiRepo.fetchShortText(apiKey, activePrompt, maxChars = 640, preferredModel = geminiModel)) {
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

  // ED1: Measure exact content height hidden (alpha=0) before deciding direction or starting open animation.
  var measuredContentHeightPx by remember { mutableFloatStateOf(0f) }
  var lockedPlaceAbove by remember { mutableStateOf<Boolean?>(null) }
  val isInitialMeasured = measuredContentHeightPx > 0f

  // Symmetric spring curve for smooth, identical open and close motion
  val openCloseSpec = remember {
    ClimaMotion.spatialSpring<Float>(dampingRatio = 0.84f, stiffness = 320f)
  }

  LaunchedEffect(isOpen, isInitialMeasured, animationsEnabled) {
    if (isOpen) {
      if (!isInitialMeasured && animationsEnabled) return@LaunchedEffect
      dragOffsetY = 0f
      if (!animationsEnabled) {
        openProgress.snapTo(1f)
      } else {
        openProgress.animateTo(
          targetValue = 1f,
          animationSpec = openCloseSpec,
        )
      }
    } else {
      if (!animationsEnabled) {
        openProgress.snapTo(0f)
      } else {
        openProgress.animateTo(
          targetValue = 0f,
          animationSpec = openCloseSpec,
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
    val verticalMarginPx = with(density) { 12.dp.toPx() }
    val statusBarTopPx = WindowInsets.statusBars.getTop(density).toFloat()
    val navBarBottomPx = WindowInsets.navigationBars.getBottom(density).toFloat()
    val topSafePx = if (topObstacleBottomInWindow != null) {
      val capsuleBottomLocal = (topObstacleBottomInWindow - overlayWindowPos.y).coerceAtLeast(statusBarTopPx)
      capsuleBottomLocal + with(density) { 6.dp.toPx() }
    } else {
      statusBarTopPx + verticalMarginPx
    }
    val bottomSafePx = navBarBottomPx + verticalMarginPx
    val gapPx = with(density) { 10.dp.toPx() }

    val latestTarget by rememberUpdatedState(target)
    val latestHourBounds by rememberUpdatedState(visibleHourBounds)
    val latestDayBounds by rememberUpdatedState(visibleDayBounds)
    val latestHourViewport by rememberUpdatedState(hourlyViewportRect)
    val latestDayViewport by rememberUpdatedState(dailyViewportRect)
    val latestOverlayPos by rememberUpdatedState(overlayWindowPos)

    val availableBetweenBoundsPx = (fullH - topSafePx - bottomSafePx).coerceAtLeast(with(density) { 180.dp.toPx() })
    val maxAllowedH = minOf(fullH * 0.80f, availableBetweenBoundsPx)
    val desiredW = (fullW - sideMarginPx * 2f).coerceAtMost(with(density) { 380.dp.toPx() })
    val desiredWDp = with(density) { desiredW.toDp() }
    val isScrollable = isInitialMeasured && measuredContentHeightPx > maxAllowedH + 1f
    val desiredH = measuredContentHeightPx.coerceAtMost(maxAllowedH).coerceAtLeast(48f)

    // Always resolve the live visible capsule rect first so closing matches real scroll/position
    val liveAnchorInWindow = when (target) {
      is ForecastMenuTarget.Hour -> {
        val raw = visibleHourBounds[target.item.isoTime]?.second ?: target.anchorRectInWindow
        if (raw != null && hourlyViewportRect != null) {
          val clipped = raw.intersect(hourlyViewportRect)
          if (clipped.width > 8f && clipped.height > 8f) clipped else raw
        } else {
          raw
        }
      }
      is ForecastMenuTarget.Day -> {
        val raw = visibleDayBounds[target.item.isoDate]?.second ?: target.anchorRectInWindow
        if (raw != null && dailyViewportRect != null) {
          val clipped = raw.intersect(dailyViewportRect)
          if (clipped.width > 8f && clipped.height > 8f) clipped else raw
        } else {
          raw
        }
      }
    }

    val anchorLocal = liveAnchorInWindow?.let { r ->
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

    // Decide placement direction ONCE after real height is measured (never flips during AI growth!)
    if (isInitialMeasured && lockedPlaceAbove == null) {
      val spaceAbove = anchorLocal.top - topSafePx - gapPx
      val spaceBelow = (fullH - bottomSafePx) - anchorLocal.bottom - gapPx
      lockedPlaceAbove = spaceAbove >= desiredH || spaceAbove >= spaceBelow
    }
    val placeAbove = lockedPlaceAbove ?: true

    val targetTopPx = if (placeAbove) {
      (anchorLocal.top - gapPx - desiredH).coerceIn(topSafePx, (fullH - bottomSafePx - desiredH).coerceAtLeast(topSafePx))
    } else {
      (anchorLocal.bottom + gapPx).coerceIn(topSafePx, (fullH - bottomSafePx - desiredH).coerceAtLeast(topSafePx))
    }
    val targetLeftPx = (anchorLocal.center.x - desiredW / 2f)
      .coerceIn(sideMarginPx, (fullW - sideMarginPx - desiredW).coerceAtLeast(sideMarginPx))

    // Snap while hidden on first measure; glide/morph smoothly with spring when switching capsules or AI grows
    LaunchedEffect(isInitialMeasured, target.key, targetLeftPx, targetTopPx, desiredW, desiredH, animationsEnabled) {
      if (!isInitialMeasured) return@LaunchedEffect
      if (!hasPositionedOnce || !animationsEnabled) {
        animLeft.snapTo(targetLeftPx)
        animTop.snapTo(targetTopPx)
        animWidth.snapTo(desiredW)
        animHeight.snapTo(desiredH)
        hasPositionedOnce = true
      } else {
        val spec = ClimaMotion.spatialSpring<Float>(dampingRatio = 0.80f, stiffness = 310f)
        launch { animLeft.animateTo(targetLeftPx, spec) }
        launch { animTop.animateTo(targetTopPx, spec) }
        launch { animWidth.animateTo(desiredW, spec) }
        launch { animHeight.animateTo(desiredH, spec) }
      }
    }

    val p = openProgress.value
    val clampedP = p.coerceIn(0f, 1.04f)
    val shapeP = p.coerceIn(0f, 1f)
    val isVisibleToUser = isInitialMeasured
    val scrimAlpha = if (isVisibleToUser) (shapeP * 0.34f).coerceIn(0f, 0.34f) else 0f
    // Fade inner content out before the container collapses tightly onto the capsule
    val contentAlpha = if (isVisibleToUser) ((shapeP - 0.34f) / 0.56f).coerceIn(0f, 1f) else 0f

    val capsuleCorner = if (target is ForecastMenuTarget.Hour) 24.dp else 32.dp
    val resolvedCorner = lerp(capsuleCorner, 30.dp, shapeP)

    val drawLeft = lerp(anchorLocal.left, if (hasPositionedOnce) animLeft.value else targetLeftPx, clampedP)
    val drawTop = lerp(anchorLocal.top, (if (hasPositionedOnce) animTop.value else targetTopPx) + dragOffsetY, clampedP)
    val drawW = lerp(anchorLocal.width, if (hasPositionedOnce) animWidth.value else desiredW, clampedP).coerceAtLeast(24f)
    val drawH = lerp(anchorLocal.height, if (hasPositionedOnce) animHeight.value else desiredH, clampedP).coerceAtLeast(24f)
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

    // Floating Menu Card:
    // - Uses wrapContentHeight ONLY when resting open so dynamic AI text expands freely.
    // - Uses exact interpolated drawW x drawH while opening/closing with clipped, fixed-width
    //   inner layout so text/chips never re-wrap or stretch the card downward on close!
    val surfaceSizeModifier = if (!isInitialMeasured) {
      Modifier
        .width(desiredWDp)
        .wrapContentHeight()
        .heightIn(max = with(density) { maxAllowedH.toDp() })
    } else {
      Modifier
        .width(with(density) { drawW.toDp() })
        .height(with(density) { drawH.toDp() })
    }

    Surface(
      shape = RoundedCornerShape(resolvedCorner),
      color = tokens.opaqueCardBg.copy(alpha = 1f),
      contentColor = tokens.onCardPrimary,
      shadowElevation = if (isVisibleToUser) lerp(2.dp, 12.dp, shapeP) else 0.dp,
      tonalElevation = 0.dp,
      border = if (isVisibleToUser) BorderStroke(1.dp, Color.White.copy(alpha = 0.12f * shapeP)) else null,
      modifier = Modifier
        .offset { IntOffset(drawLeft.roundToInt(), drawTop.roundToInt()) }
        .then(surfaceSizeModifier)
        .graphicsLayer { alpha = if (isVisibleToUser) swipeFade else 0f }
        .pointerInput(isOpen, isScrollable) {
          if (!isOpen || isScrollable) return@pointerInput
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
      val menuScroll = rememberScrollState()
      val showBottomFade = isScrollable && menuScroll.canScrollForward
      val bottomFadeAlpha by animateFloatAsState(
        targetValue = if (showBottomFade) 1f else 0f,
        animationSpec = tween(durationMillis = if (animationsEnabled) 180 else 0),
        label = "forecastMenuScrollFade",
      )
      Box(
        contentAlignment = Alignment.TopCenter,
        modifier = Modifier
          .fillMaxWidth()
          .clipToBounds(),
      ) {
        Column(
          modifier = Modifier
            .requiredWidth(desiredWDp)
            .verticalScroll(menuScroll, enabled = isScrollable),
        ) {
          // Inner Column measured INSIDE verticalScroll so Constraints.Infinity always yields
          // the true natural content height regardless of animated Surface height!
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .onSizeChanged { size ->
                if (size.height > 0) {
                  val hPx = size.height.toFloat()
                  if (abs(hPx - measuredContentHeightPx) > 1f) {
                    measuredContentHeightPx = hPx
                  }
                }
              }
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
                    MenuMetricChip("UV máx ${UnitFormatter.formatUv(d.uvIndexMax)}")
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

        if (bottomFadeAlpha > 0.01f) {
          val fadeBase = tokens.opaqueCardBg.copy(alpha = 1f)
          Box(
            modifier = Modifier
              .align(Alignment.BottomCenter)
              .fillMaxWidth()
              .height(36.dp)
              .graphicsLayer { alpha = bottomFadeAlpha * contentAlpha }
              .background(
                Brush.verticalGradient(
                  colors = listOf(Color.Transparent, fadeBase),
                ),
              ),
          )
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
