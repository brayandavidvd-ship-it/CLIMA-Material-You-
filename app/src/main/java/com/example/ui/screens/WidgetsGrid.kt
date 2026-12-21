package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.example.data.ai.ContextualAiPrompts
import com.example.data.ai.ContextualAiStore
import com.example.data.remote.GeminiAdvisorRepository
import com.example.model.TemperatureUnit
import com.example.model.UserProfile
import com.example.model.WeatherSnapshot
import com.example.model.WindUnit
import com.example.ui.components.ApparentTempMiniVisual
import com.example.ui.components.ClimaMotion
import com.example.ui.components.ContextualAiResponseCard
import com.example.ui.components.ContextualAiUiState
import com.example.ui.components.HumidityMiniVisual
import com.example.ui.components.PressureMiniVisual
import com.example.ui.components.RainMiniVisual
import com.example.ui.components.SunArcMiniVisual
import com.example.ui.components.UvArcMiniVisual
import com.example.ui.components.VisibilityMiniVisual
import com.example.ui.components.WindCompassMiniVisual
import com.example.ui.components.staggeredViewportEntry
import com.example.ui.components.widgetPaletteFor
import com.example.ui.theme.LocalClimaTokens
import com.example.ui.theme.OutfitFontFamily
import com.example.util.UnitFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

enum class WeatherWidgetType(val titleEs: String) {
  RAIN("Lluvia"),
  WIND("Viento"),
  UV("Índice UV"),
  HUMIDITY("Humedad"),
  PRESSURE("Presión"),
  VISIBILITY("Visibilidad"),
  APPARENT_TEMP("Sensación térmica"),
  SUN("Amanecer y atardecer"),
}

/**
 * Smoothly morphs any CornerBasedShape (preserving asymmetric resting corners) toward
 * [targetCorner] (e.g., 40dp) when pressed, with zero jump on press/release.
 */
private class MorphedCornerShape(
  private val baseShape: Shape,
  private val targetCorner: Dp,
  private val fractionProvider: () -> Float,
) : Shape {
  override fun createOutline(
    size: Size,
    layoutDirection: LayoutDirection,
    density: Density,
  ): Outline {
    val f = fractionProvider().coerceIn(0f, 1f)
    if (f <= 0.001f || baseShape !is CornerBasedShape) {
      return baseShape.createOutline(size, layoutDirection, density)
    }
    val targetPx = with(density) { targetCorner.toPx() }
    val ts = lerp(baseShape.topStart.toPx(size, density), targetPx, f)
    val te = lerp(baseShape.topEnd.toPx(size, density), targetPx, f)
    val be = lerp(baseShape.bottomEnd.toPx(size, density), targetPx, f)
    val bs = lerp(baseShape.bottomStart.toPx(size, density), targetPx, f)
    return RoundedCornerShape(
      topStart = ts,
      topEnd = te,
      bottomEnd = be,
      bottomStart = bs,
    ).createOutline(size, layoutDirection, density)
  }
}

/**
 * Home weather widget card (A2):
 * - Displays local data only (no AI line, zero empty gaps, zero automatic API calls).
 * - Staggered entrance on every viewport entry.
 * - Subtle shared-clock micro-animation across ALL 8 widgets via [ambientPhase].
 */
@Composable
fun WeatherWidgetCard(
  type: WeatherWidgetType,
  weather: WeatherSnapshot,
  profile: UserProfile,
  tempUnit: TemperatureUnit,
  windUnit: WindUnit,
  shape: Shape,
  animationsEnabled: Boolean,
  staggerIndex: Int = 0,
  isResumed: Boolean = true,
  ambientPhase: Float = 0f,
  homeViewportRect: Rect? = null,
  onClickWithBounds: (Rect?) -> Unit,
  modifier: Modifier = Modifier,
) {
  val tokens = LocalClimaTokens.current
  val haptics = LocalHapticFeedback.current
  var cardBounds by remember { mutableStateOf<Rect?>(null) }

  // EC4: Compute real vertical visibility fraction inside the home LazyColumn viewport.
  val visibleFraction = remember(cardBounds, homeViewportRect) {
    val cb = cardBounds
    val vp = homeViewportRect
    if (cb == null || vp == null || cb.height <= 0f) {
      0f
    } else {
      val overlapTop = maxOf(cb.top, vp.top)
      val overlapBottom = minOf(cb.bottom, vp.bottom)
      ((overlapBottom - overlapTop).coerceAtLeast(0f) / cb.height).coerceIn(0f, 1f)
    }
  }

  var hasEnteredViewport by remember { mutableStateOf(false) }
  LaunchedEffect(visibleFraction) {
    if (!hasEnteredViewport && visibleFraction >= 0.40f) {
      hasEnteredViewport = true
    } else if (hasEnteredViewport && visibleFraction <= 0.01f) {
      hasEnteredViewport = false
    }
  }

  val interactionSource = remember { MutableInteractionSource() }
  val isPressed by interactionSource.collectIsPressedAsState()
  val pressScale by animateFloatAsState(
    targetValue = if (isPressed && animationsEnabled) 0.97f else 1f,
    animationSpec = ClimaMotion.spatialSpring(dampingRatio = 0.65f, stiffness = 500f),
    label = "widgetPressScale",
  )
  val cornerMorphFraction by animateFloatAsState(
    targetValue = if (isPressed && animationsEnabled) 1f else 0f,
    animationSpec = ClimaMotion.spatialSpring(dampingRatio = 0.70f, stiffness = 460f),
    label = "widgetPressCorner",
  )
  val morphedShape = remember(shape) {
    MorphedCornerShape(
      baseShape = shape,
      targetCorner = 40.dp,
      fractionProvider = { cornerMorphFraction },
    )
  }

  // EC4: Entry spring drives card reveal + needles/arcs/bars + counting numbers ONLY once >=40% visible,
  // and resets to 0f when scrolled completely out of screen so it replays cleanly every time.
  val entryAnim = remember { Animatable(if (animationsEnabled) 0f else 1f) }
  LaunchedEffect(hasEnteredViewport, animationsEnabled, type) {
    if (!animationsEnabled) {
      entryAnim.snapTo(1f)
    } else if (hasEnteredViewport) {
      entryAnim.snapTo(0f)
      val waitMs = (staggerIndex.coerceIn(0, 3)) * 70L
      if (waitMs > 0L) delay(waitMs)
      entryAnim.animateTo(
        targetValue = 1f,
        animationSpec = ClimaMotion.spatialSpring(dampingRatio = 0.72f, stiffness = 115f),
      )
    } else {
      entryAnim.snapTo(0f)
    }
  }
  val entryP = entryAnim.value
  val countFrac = entryP.coerceIn(0f, 1f)
  val isAmbientActive = animationsEnabled && isResumed && visibleFraction > 0.02f
  val effectiveAmbientPhase = if (isAmbientActive) ambientPhase else 0f

  val primaryValue = when (type) {
    WeatherWidgetType.RAIN -> UnitFormatter.formatRainProb((weather.rainProbCurrent * countFrac).roundToInt())
    WeatherWidgetType.WIND -> UnitFormatter.formatWind(weather.windSpeedKmh * countFrac, windUnit)
    WeatherWidgetType.UV -> "${UnitFormatter.formatUv(weather.uvIndex * countFrac)} · ${UnitFormatter.formatUvCategoryEs(weather.uvIndex)}"
    WeatherWidgetType.HUMIDITY -> UnitFormatter.formatHumidity((weather.humidityPercent * countFrac).roundToInt())
    WeatherWidgetType.PRESSURE -> UnitFormatter.formatPressure(980.0 + (weather.pressureHpa - 980.0) * countFrac)
    WeatherWidgetType.VISIBILITY -> UnitFormatter.formatVisibility(weather.visibilityKm * countFrac, windUnit)
    WeatherWidgetType.APPARENT_TEMP -> UnitFormatter.formatTemp(
      (weather.apparentTempC + profile.personalThermalOffsetC) * countFrac,
      tempUnit,
    )
    WeatherWidgetType.SUN -> "${weather.sunriseLabel} / ${weather.sunsetLabel}"
  }

  val secondarySubtitle = when (type) {
    WeatherWidgetType.RAIN -> "${UnitFormatter.formatRainMm(weather.rainMmCurrent)} actuales"
    WeatherWidgetType.WIND -> "Ráfagas ${UnitFormatter.formatWind(weather.windGustsKmh, windUnit)} · ${UnitFormatter.formatWindDirectionEs(weather.windDirectionDeg)}"
    WeatherWidgetType.UV -> "Máximo hoy ${UnitFormatter.formatUv(weather.daily10.firstOrNull()?.uvIndexMax ?: weather.uvIndex)}"
    WeatherWidgetType.HUMIDITY -> if (weather.humidityPercent >= 70) "Ambiente húmedo" else if (weather.humidityPercent <= 35) "Ambiente seco" else "Confortable"
    WeatherWidgetType.PRESSURE -> if (weather.pressureHpa >= 1016.0) "Estable / alta" else "Moderada"
    WeatherWidgetType.VISIBILITY -> if (weather.visibilityKm >= 10.0) "Cielo claro" else "Visibilidad reducida"
    WeatherWidgetType.APPARENT_TEMP -> if (profile.personalThermalOffsetC != 0) {
      "Real ${UnitFormatter.formatTemp(weather.apparentTempC, tempUnit)} (${if (profile.personalThermalOffsetC > 0) "+" else ""}${profile.personalThermalOffsetC}°)"
    } else {
      "Temp. real ${UnitFormatter.formatTemp(weather.currentTempC, tempUnit)}"
    }
    WeatherWidgetType.SUN -> if (weather.currentMinutes in weather.sunriseMinutes..weather.sunsetMinutes) "Día en curso" else "Horario nocturno"
  }

  Surface(
    onClick = {
      haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
      onClickWithBounds(cardBounds)
    },
    interactionSource = interactionSource,
    shape = morphedShape,
    color = tokens.opaqueCardBg,
    modifier = modifier
      .fillMaxWidth()
      .onGloballyPositioned { coords ->
        cardBounds = coords.boundsInWindow()
      }
      .graphicsLayer {
        val reveal = if (animationsEnabled) entryP.coerceIn(0f, 1.05f) else 1f
        val revealClamped = reveal.coerceIn(0f, 1f)
        alpha = 0.25f + 0.75f * revealClamped
        translationY = (1f - revealClamped) * 28f
        val entryScale = 0.94f + 0.06f * reveal
        scaleX = pressScale * entryScale
        scaleY = pressScale * entryScale
      }
      .testTag("widget_card_${type.name.lowercase()}"),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        text = type.titleEs,
        style = if (type == WeatherWidgetType.SUN) {
          MaterialTheme.typography.labelLarge.copy(
            fontSize = 11.5.sp,
            lineHeight = 14.sp,
            letterSpacing = (-0.2).sp,
          )
        } else {
          MaterialTheme.typography.labelLarge
        },
        color = tokens.onCardSecondary,
        maxLines = if (type == WeatherWidgetType.SUN) 2 else 1,
        overflow = TextOverflow.Ellipsis,
      )

      Text(
        text = primaryValue,
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = if (type == WeatherWidgetType.SUN || type == WeatherWidgetType.UV) 20.sp else 26.sp,
        color = tokens.onCardPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )

      when (type) {
        WeatherWidgetType.RAIN -> RainMiniVisual(
          rainProb = weather.rainProbCurrent,
          modifier = Modifier.fillMaxWidth().height(26.dp),
          animationsEnabled = isAmbientActive,
          isResumed = isResumed,
          ambientPhase = effectiveAmbientPhase,
          entryProgress = entryP,
        )
        WeatherWidgetType.WIND -> WindCompassMiniVisual(
          directionDeg = weather.windDirectionDeg,
          windSpeedKmh = weather.windSpeedKmh,
          windGustsKmh = weather.windGustsKmh,
          modifier = Modifier.fillMaxWidth().height(34.dp),
          animationsEnabled = isAmbientActive,
          isResumed = isResumed,
          ambientPhase = effectiveAmbientPhase,
          entryProgress = entryP,
        )
        WeatherWidgetType.UV -> UvArcMiniVisual(
          uvIndex = weather.uvIndex,
          modifier = Modifier.fillMaxWidth().height(32.dp),
          animationsEnabled = isAmbientActive,
          isResumed = isResumed,
          ambientPhase = effectiveAmbientPhase,
          entryProgress = entryP,
        )
        WeatherWidgetType.HUMIDITY -> HumidityMiniVisual(
          humidityPercent = weather.humidityPercent,
          modifier = Modifier.fillMaxWidth().height(22.dp),
          animationsEnabled = isAmbientActive,
          isResumed = isResumed,
          ambientPhase = effectiveAmbientPhase,
          entryProgress = entryP,
        )
        WeatherWidgetType.PRESSURE -> PressureMiniVisual(
          pressureHpa = weather.pressureHpa,
          modifier = Modifier.fillMaxWidth().height(32.dp),
          animationsEnabled = isAmbientActive,
          isResumed = isResumed,
          ambientPhase = effectiveAmbientPhase,
          entryProgress = entryP,
        )
        WeatherWidgetType.VISIBILITY -> VisibilityMiniVisual(
          visibilityKm = weather.visibilityKm,
          modifier = Modifier.fillMaxWidth().height(28.dp),
          animationsEnabled = isAmbientActive,
          isResumed = isResumed,
          ambientPhase = effectiveAmbientPhase,
          entryProgress = entryP,
        )
        WeatherWidgetType.APPARENT_TEMP -> ApparentTempMiniVisual(
          apparentC = weather.apparentTempC,
          personalC = weather.apparentTempC + profile.personalThermalOffsetC,
          modifier = Modifier.fillMaxWidth().height(26.dp),
          animationsEnabled = isAmbientActive,
          isResumed = isResumed,
          ambientPhase = effectiveAmbientPhase,
          entryProgress = entryP,
        )
        WeatherWidgetType.SUN -> SunArcMiniVisual(
          sunriseMinutes = weather.sunriseMinutes,
          sunsetMinutes = weather.sunsetMinutes,
          currentMinutes = weather.currentMinutes,
          modifier = Modifier.fillMaxWidth().height(34.dp),
          animationsEnabled = isAmbientActive,
          isResumed = isResumed,
          ambientPhase = effectiveAmbientPhase,
          entryProgress = entryP,
        )
      }

      Text(
        text = secondarySubtitle,
        style = MaterialTheme.typography.bodySmall,
        color = tokens.onCardSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

/**
 * Container Transform detail overlay (C1 + A4 + A5):
 * - Always displays local widget data & visual.
 * - Shows "Preguntar a la IA" button ONLY when API key is configured.
 * - Fetches & caches responses in the independent ContextualAiStore keyed by
 *   (widgetId + dataFingerprint) so future full-screen widget views share the same answer.
 */
@Composable
fun WidgetDetailContainerOverlay(
  type: WeatherWidgetType,
  originRectInWindow: Rect?,
  isOpen: Boolean,
  weather: WeatherSnapshot,
  profile: UserProfile,
  tempUnit: TemperatureUnit,
  windUnit: WindUnit,
  hasApiKey: Boolean,
  apiKey: String,
  animationsEnabled: Boolean,
  isResumed: Boolean,
  ambientPhase: Float = 0f,
  onRequestClose: () -> Unit,
  onDismissComplete: () -> Unit,
) {
  val context = LocalContext.current
  val tokens = LocalClimaTokens.current
  val density = LocalDensity.current
  val haptics = LocalHapticFeedback.current
  val scope = rememberCoroutineScope()
  val store = remember(context) { ContextualAiStore.getInstance(context) }
  val geminiRepo = remember { GeminiAdvisorRepository() }

  var overlayWindowPos by remember { mutableStateOf(Offset.Zero) }
  val progress = remember { Animatable(if (animationsEnabled) 0f else 1f) }
  // B2: Continuous sheet -> full-screen progress (0f = bottom sheet, 1f = full-screen view)
  val expandProgress = remember { Animatable(0f) }
  var isExpandedTarget by remember { mutableStateOf(false) }
  var isExitingFullscreen by remember { mutableStateOf(false) }
  var predictiveBackFrac by remember { mutableFloatStateOf(0f) }
  var aiState by remember { mutableStateOf<ContextualAiUiState>(ContextualAiUiState.Idle) }
  val palette = remember(type) { widgetPaletteFor(type.name) }

  val widgetQueryId = "widget_${type.name}"
  val dataFingerprint = remember(type, weather, profile, tempUnit, windUnit) {
    ContextualAiPrompts.widgetFingerprint(type.name, weather, profile, tempUnit, windUnit)
  }
  val aiPrompt = remember(type, weather, profile, tempUnit, windUnit) {
    ContextualAiPrompts.buildWidgetPrompt(type.name, type.titleEs, weather, profile, tempUnit, windUnit)
  }

  LaunchedEffect(widgetQueryId, dataFingerprint, hasApiKey) {
    if (!hasApiKey) {
      aiState = ContextualAiUiState.Idle
    } else {
      val cached = store.get(widgetQueryId, dataFingerprint)
      aiState = if (cached != null) {
        ContextualAiUiState.Success(text = cached.text, fromCache = true)
      } else {
        ContextualAiUiState.Idle
      }
    }
  }

  val askAi: () -> Unit = {
    if (hasApiKey && apiKey.isNotBlank()) {
      val qId = widgetQueryId
      val fp = dataFingerprint
      val prompt = aiPrompt
      aiState = ContextualAiUiState.Loading
      scope.launch {
        when (val result = geminiRepo.fetchShortText(apiKey, prompt, maxChars = 640)) {
          is GeminiAdvisorRepository.ShortTextResult.Success -> {
            store.put(qId, fp, result.text, result.finishReason)
            if (widgetQueryId == qId && dataFingerprint == fp) {
              aiState = ContextualAiUiState.Success(text = result.text, fromCache = false)
            }
          }
          is GeminiAdvisorRepository.ShortTextResult.Incomplete -> {
            if (widgetQueryId == qId && dataFingerprint == fp) {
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

  val expandToFullscreen: () -> Unit = {
    isExitingFullscreen = false
    isExpandedTarget = true
    scope.launch {
      if (!animationsEnabled) {
        expandProgress.snapTo(1f)
      } else {
        expandProgress.animateTo(
          targetValue = 1f,
          animationSpec = ClimaMotion.spatialSpring(dampingRatio = 0.78f, stiffness = 240f),
        )
      }
      haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
  }

  val collapseToSheet: () -> Unit = {
    isExitingFullscreen = true
    isExpandedTarget = false
    scope.launch {
      predictiveBackFrac = 0f
      if (!animationsEnabled) {
        expandProgress.snapTo(0f)
      } else {
        expandProgress.animateTo(
          targetValue = 0f,
          animationSpec = ClimaMotion.spatialSpring(dampingRatio = 0.86f, stiffness = 310f),
        )
      }
      isExitingFullscreen = false
      haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
  }

  // Predictive Back when full-screen is open: scales (~0.90) & rounds corners following gesture,
  // then returns smoothly to the widget bottom sheet (user-confirmed choice).
  PredictiveBackHandler(enabled = isOpen && (isExpandedTarget || expandProgress.value > 0.12f)) { progressFlow ->
    isExitingFullscreen = true
    try {
      progressFlow.collect { backEvent ->
        predictiveBackFrac = backEvent.progress.coerceIn(0f, 1f)
      }
      collapseToSheet()
    } catch (_: CancellationException) {
      predictiveBackFrac = 0f
      isExitingFullscreen = false
    }
  }

  // Normal Back when only the bottom sheet is open
  BackHandler(enabled = isOpen && !isExpandedTarget && expandProgress.value <= 0.12f) {
    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    onRequestClose()
  }

  LaunchedEffect(isOpen, animationsEnabled) {
    if (isOpen) {
      if (!animationsEnabled) {
        progress.snapTo(1f)
      } else {
        progress.animateTo(
          targetValue = 1f,
          animationSpec = ClimaMotion.spatialSpring(dampingRatio = 0.78f, stiffness = 270f),
        )
      }
    } else {
      isExitingFullscreen = true
      predictiveBackFrac = 0f
      if (expandProgress.value > 0f) {
        expandProgress.snapTo(0f)
      }
      isExpandedTarget = false
      if (!animationsEnabled) {
        progress.snapTo(0f)
      } else {
        progress.animateTo(
          targetValue = 0f,
          animationSpec = ClimaMotion.spatialSpring(dampingRatio = 0.88f, stiffness = 360f),
        )
      }
      isExitingFullscreen = false
      onDismissComplete()
    }
  }

  val p = progress.value
  val ep = expandProgress.value.coerceIn(0f, 1f)
  val scrimAlpha = (p * 0.56f + ep * 0.38f).coerceIn(0f, 0.94f)
  val sheetContentAlpha = (((p - 0.22f) / 0.65f).coerceIn(0f, 1f)) * (1f - (ep / 0.42f).coerceIn(0f, 1f))
  val fullContentAlpha = ((ep - 0.14f) / 0.60f).coerceIn(0f, 1f)
  val runInnerAnimations = animationsEnabled && isResumed && isOpen && ep < 0.2f

  BoxWithConstraints(
    modifier = Modifier
      .fillMaxSize()
      .onGloballyPositioned { overlayWindowPos = it.positionInWindow() }
      .testTag("widget_detail_overlay"),
  ) {
    val fullW = with(density) { maxWidth.toPx() }
    val fullH = with(density) { maxHeight.toPx() }
    val targetSheetH = when (type) {
      WeatherWidgetType.RAIN -> (fullH * 0.66f).coerceAtLeast(with(density) { 440.dp.toPx() })
      WeatherWidgetType.WIND -> (fullH * 0.62f).coerceAtLeast(with(density) { 420.dp.toPx() })
      else -> (fullH * 0.50f).coerceAtLeast(with(density) { 350.dp.toPx() })
    }.coerceAtMost(fullH * 0.84f)

    val startRect = if (originRectInWindow != null) {
      Rect(
        left = originRectInWindow.left - overlayWindowPos.x,
        top = originRectInWindow.top - overlayWindowPos.y,
        right = originRectInWindow.right - overlayWindowPos.x,
        bottom = originRectInWindow.bottom - overlayWindowPos.y,
      )
    } else {
      val fallbackW = fullW * 0.45f
      val fallbackH = with(density) { 160.dp.toPx() }
      Rect(
        left = (fullW - fallbackW) / 2f,
        top = fullH * 0.55f,
        right = (fullW + fallbackW) / 2f,
        bottom = fullH * 0.55f + fallbackH,
      )
    }

    val clampedP = p.coerceIn(0f, 1.06f)
    val sheetLeft = lerp(startRect.left, 0f, clampedP)
    val sheetTop = lerp(startRect.top, fullH - targetSheetH, clampedP)
    val sheetWidth = lerp(startRect.width, fullW, clampedP).coerceAtLeast(48f)
    val sheetHeight = lerp(startRect.height, targetSheetH, clampedP).coerceAtLeast(48f)

    // Progress-driven interpolation from bottom sheet -> full-screen container
    val animLeft = lerp(sheetLeft, 0f, ep)
    val animTop = lerp(sheetTop, 0f, ep)
    val animWidth = lerp(sheetWidth, fullW, ep).coerceAtLeast(48f)
    val animHeight = lerp(sheetHeight, fullH, ep).coerceAtLeast(48f)

    val backScale = 1f - predictiveBackFrac * 0.10f
    val backCorner = (predictiveBackFrac * 32f).dp
    val baseTopCorner = lerp(lerp(28.dp, 34.dp, p.coerceIn(0f, 1f)), 0.dp, ep)
    val baseBottomCorner = lerp(lerp(28.dp, 0.dp, p.coerceIn(0f, 1f)), 0.dp, ep)
    val containerColor = lerpColor(tokens.opaqueCardBg.copy(alpha = 1f), palette.deepBg, ep)
    val dragThresholdPx = (fullH - targetSheetH).coerceAtLeast(180f)

    // Dimmed Scrim
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(Color.Black.copy(alpha = scrimAlpha))
        .clickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = null,
          enabled = isOpen && ep < 0.5f,
          onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onRequestClose()
          },
        ),
    )

    // Single Transforming Container Surface (Card -> Bottom Sheet -> Full-Screen)
    Surface(
      shape = RoundedCornerShape(
        topStart = maxOf(baseTopCorner, backCorner),
        topEnd = maxOf(baseTopCorner, backCorner),
        bottomEnd = maxOf(baseBottomCorner, backCorner),
        bottomStart = maxOf(baseBottomCorner, backCorner),
      ),
      color = containerColor,
      contentColor = tokens.onCardPrimary,
      modifier = Modifier
        .offset { IntOffset(animLeft.roundToInt(), animTop.roundToInt()) }
        .width(with(density) { animWidth.toDp() })
        .height(with(density) { animHeight.toDp() })
        .graphicsLayer {
          scaleX = backScale
          scaleY = backScale
        },
    ) {
      Box(modifier = Modifier.fillMaxSize()) {
        // BOTTOM SHEET LAYER (visible when ep < 0.45f)
        if (ep < 0.5f) {
          Column(
            modifier = Modifier
              .fillMaxSize()
              .pointerInput(dragThresholdPx) {
                var accumUp = 0f
                detectVerticalDragGestures(
                  onDragStart = { accumUp = 0f },
                  onVerticalDrag = { _, dragAmount ->
                    if (dragAmount < 0f || expandProgress.value > 0f) {
                      accumUp = (accumUp - dragAmount).coerceAtLeast(0f)
                      val nextFrac = (accumUp / dragThresholdPx).coerceIn(0f, 1f)
                      scope.launch { expandProgress.snapTo(nextFrac) }
                    }
                  },
                  onDragEnd = {
                    val cur = expandProgress.value
                    if (cur >= 0.30f) {
                      expandToFullscreen()
                    } else if (cur > 0f) {
                      scope.launch {
                        expandProgress.animateTo(
                          targetValue = 0f,
                          animationSpec = ClimaMotion.spatialSpring(dampingRatio = 0.8f, stiffness = 320f),
                        )
                      }
                    }
                  },
                  onDragCancel = {
                    if (expandProgress.value > 0f && !isExpandedTarget) {
                      scope.launch {
                        expandProgress.animateTo(
                          targetValue = 0f,
                          animationSpec = ClimaMotion.spatialSpring(dampingRatio = 0.8f, stiffness = 320f),
                        )
                      }
                    }
                  },
                )
              }
              .verticalScroll(rememberScrollState())
              .navigationBarsPadding()
              .padding(horizontal = 24.dp, vertical = 18.dp)
              .graphicsLayer { alpha = sheetContentAlpha },
            verticalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            // Pull handle (also visually hints swipe-up expansion)
            Box(
              modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .width(42.dp)
                .height(4.dp)
                .background(Color.White.copy(alpha = 0.32f), RoundedCornerShape(2.dp)),
            )

            Row(
              modifier = Modifier
                .fillMaxWidth()
                .staggeredViewportEntry(0, animationsEnabled, stepDelayMs = 40L, translationOffsetPx = 18f),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = type.titleEs,
                style = MaterialTheme.typography.headlineMedium,
                color = tokens.onCardPrimary,
                modifier = Modifier.weight(1f),
              )
              // Discreet expand-to-fullscreen button (confirmed user choice)
              IconButton(
                onClick = {
                  haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  expandToFullscreen()
                },
                modifier = Modifier
                  .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                  .testTag("widget_detail_expand"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.OpenInFull,
                  contentDescription = "Ampliar a pantalla completa",
                  tint = palette.accent,
                  modifier = Modifier.size(20.dp),
                )
              }
              IconButton(
                onClick = {
                  haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  onRequestClose()
                },
                modifier = Modifier
                  .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                  .testTag("widget_detail_close"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Close,
                  contentDescription = "Cerrar",
                  tint = tokens.onCardSecondary,
                )
              }
            }

            Column(
              modifier = Modifier
                .fillMaxWidth()
                .staggeredViewportEntry(1, animationsEnabled, stepDelayMs = 40L, translationOffsetPx = 22f),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              when (type) {
                WeatherWidgetType.RAIN -> {
                  RainMiniVisual(
                    rainProb = weather.rainProbCurrent,
                    modifier = Modifier.fillMaxWidth().height(20.dp),
                    animationsEnabled = runInnerAnimations,
                    isResumed = isResumed,
                    ambientPhase = ambientPhase,
                  )
                  Text(
                    text = "Probabilidad y lluvia en las próximas 12 horas",
                    style = MaterialTheme.typography.titleSmall,
                    color = tokens.onCardSecondary,
                  )
                  weather.hourly24.take(12).chunked(4).forEach { rowItems ->
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      rowItems.forEach { h ->
                        Surface(
                          shape = RoundedCornerShape(18.dp),
                          color = tokens.opaqueCardElevatedBg,
                          modifier = Modifier.weight(1f),
                        ) {
                          Column(
                            modifier = Modifier.padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                          ) {
                            Text(h.hourLabel, style = MaterialTheme.typography.labelSmall, color = tokens.onCardSecondary)
                            Text("${h.rainProbability}%", style = MaterialTheme.typography.titleMedium, color = Color(0xFF7AD7F0))
                            Text(String.format(Locale.US, "%.1f mm", h.rainMm), style = MaterialTheme.typography.labelSmall, color = tokens.onCardSecondary)
                          }
                        }
                      }
                    }
                  }
                }
                WeatherWidgetType.WIND -> {
                  WindCompassMiniVisual(
                    directionDeg = weather.windDirectionDeg,
                    windSpeedKmh = weather.windSpeedKmh,
                    windGustsKmh = weather.windGustsKmh,
                    modifier = Modifier.fillMaxWidth().height(42.dp),
                    animationsEnabled = runInnerAnimations,
                    isResumed = isResumed,
                    ambientPhase = ambientPhase,
                  )
                  Text(
                    text = "Velocidad ${UnitFormatter.formatWind(weather.windSpeedKmh, windUnit)} · Ráfagas ${UnitFormatter.formatWind(weather.windGustsKmh, windUnit)} (${UnitFormatter.formatWindDirectionEs(weather.windDirectionDeg)})",
                    style = MaterialTheme.typography.bodyLarge,
                    color = tokens.onCardPrimary,
                  )
                  Text(
                    text = "Ráfagas próximas horas",
                    style = MaterialTheme.typography.titleSmall,
                    color = tokens.onCardSecondary,
                  )
                  weather.hourly24.take(6).forEach { h ->
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                      Text(h.hourLabel, style = MaterialTheme.typography.bodyMedium, color = tokens.onCardSecondary)
                      Text(
                        text = "${UnitFormatter.formatWind(h.windSpeedKmh, windUnit)} · ráfagas ${UnitFormatter.formatWind(h.windGustsKmh, windUnit)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.onCardPrimary,
                      )
                    }
                  }
                }
                WeatherWidgetType.UV -> {
                  val peakHour = weather.hourly24.maxByOrNull { it.uvIndex }
                  val maxUv = weather.daily10.firstOrNull()?.uvIndexMax ?: weather.uvIndex
                  UvArcMiniVisual(
                    uvIndex = weather.uvIndex,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    animationsEnabled = runInnerAnimations,
                    isResumed = isResumed,
                    ambientPhase = ambientPhase,
                  )
                  Text(
                    text = "Índice actual: ${UnitFormatter.formatUv(weather.uvIndex)} (${UnitFormatter.formatUvCategoryEs(weather.uvIndex)})",
                    style = MaterialTheme.typography.bodyLarge,
                  )
                  Text(
                    text = "Pico esperado: ${UnitFormatter.formatUv(maxUv)} alrededor de las ${peakHour?.hourLabel ?: "13:00"}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.onCardSecondary,
                  )
                }
                WeatherWidgetType.HUMIDITY -> {
                  HumidityMiniVisual(
                    humidityPercent = weather.humidityPercent,
                    modifier = Modifier.fillMaxWidth().height(20.dp),
                    animationsEnabled = runInnerAnimations,
                    isResumed = isResumed,
                    ambientPhase = ambientPhase,
                  )
                  Text("Humedad relativa actual: ${UnitFormatter.formatHumidity(weather.humidityPercent)}", style = MaterialTheme.typography.bodyLarge)
                  Text(
                    text = "Una humedad alta reduce la evaporación del sudor y hace sentir el calor o el frío húmedo con más intensidad.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.onCardSecondary,
                  )
                }
                WeatherWidgetType.PRESSURE -> {
                  PressureMiniVisual(
                    pressureHpa = weather.pressureHpa,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    animationsEnabled = runInnerAnimations,
                    isResumed = isResumed,
                    ambientPhase = ambientPhase,
                  )
                  Text("Presión a nivel del mar: ${UnitFormatter.formatPressure(weather.pressureHpa)}", style = MaterialTheme.typography.bodyLarge)
                  Text(
                    text = "Valores sobre 1016 hPa suelen acompañar estabilidad atmosférica; descensos rápidos anticipan frentes o lluvia.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.onCardSecondary,
                  )
                }
                WeatherWidgetType.VISIBILITY -> {
                  VisibilityMiniVisual(
                    visibilityKm = weather.visibilityKm,
                    modifier = Modifier.fillMaxWidth().height(42.dp),
                    animationsEnabled = runInnerAnimations,
                    isResumed = isResumed,
                    ambientPhase = ambientPhase,
                  )
                  Text("Alcance visual estimado: ${UnitFormatter.formatVisibility(weather.visibilityKm, windUnit)}", style = MaterialTheme.typography.bodyLarge)
                  Text(
                    text = "Útil si manejas, vas en moto o sales temprano con neblina.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.onCardSecondary,
                  )
                }
                WeatherWidgetType.APPARENT_TEMP -> {
                  val personalC = weather.apparentTempC + profile.personalThermalOffsetC
                  ApparentTempMiniVisual(
                    apparentC = weather.apparentTempC,
                    personalC = personalC,
                    modifier = Modifier.fillMaxWidth().height(28.dp),
                    animationsEnabled = runInnerAnimations,
                    isResumed = isResumed,
                    ambientPhase = ambientPhase,
                  )
                  Text(
                    text = "Sensación térmica real: ${UnitFormatter.formatTempWithUnit(weather.apparentTempC, tempUnit)}",
                    style = MaterialTheme.typography.bodyLarge,
                  )
                  Text(
                    text = "Tu sensación personal ajustada: ${UnitFormatter.formatTempWithUnit(personalC, tempUnit)} (ajuste ${if (profile.personalThermalOffsetC >= 0) "+" else ""}${profile.personalThermalOffsetC} °C)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.onCardSecondary,
                  )
                }
                WeatherWidgetType.SUN -> {
                  Text(
                    text = "Amanecer a las ${weather.sunriseLabel} · Atardecer a las ${weather.sunsetLabel}",
                    style = MaterialTheme.typography.bodyLarge,
                  )
                  SunArcMiniVisual(
                    sunriseMinutes = weather.sunriseMinutes,
                    sunsetMinutes = weather.sunsetMinutes,
                    currentMinutes = weather.currentMinutes,
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    animationsEnabled = runInnerAnimations,
                    isResumed = isResumed,
                    ambientPhase = ambientPhase,
                  )
                }
              }
            }

            // On-demand AI button / animated response (A4 + A5): ONLY shown when API key is configured
            if (hasApiKey) {
              Spacer(Modifier.height(2.dp))
              if (aiState is ContextualAiUiState.Idle) {
                FilledTonalButton(
                  onClick = askAi,
                  shape = RoundedCornerShape(22.dp),
                  modifier = Modifier
                    .fillMaxWidth()
                    .sizeIn(minHeight = 48.dp)
                    .staggeredViewportEntry(2, animationsEnabled, stepDelayMs = 40L, translationOffsetPx = 18f)
                    .testTag("widget_detail_ask_ai_button"),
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
                  isVisible = isOpen && ep < 0.4f,
                  onRetry = askAi,
                  modifier = Modifier.staggeredViewportEntry(2, animationsEnabled, stepDelayMs = 40L, translationOffsetPx = 18f),
                )
              }
            }

            Spacer(Modifier.heightIn(min = 8.dp))
          }
        }

        // FULL-SCREEN WIDGET LAYER (cross-fades & morphs seamlessly as ep approaches 1f)
        if (ep > 0.04f) {
          WidgetFullScreenView(
            type = type,
            weather = weather,
            profile = profile,
            tempUnit = tempUnit,
            windUnit = windUnit,
            hasApiKey = hasApiKey,
            aiState = aiState,
            onAskAi = askAi,
            animationsEnabled = animationsEnabled,
            isResumed = isResumed,
            expandProgress = ep,
            isExiting = isExitingFullscreen,
            onCloseToSheet = collapseToSheet,
            modifier = Modifier
              .fillMaxSize()
              .graphicsLayer { alpha = fullContentAlpha },
          )
        }
      }
    }
  }
}
