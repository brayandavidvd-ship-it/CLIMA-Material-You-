package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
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
import androidx.compose.ui.util.lerp
import com.example.data.ai.ContextualAiPrompts
import com.example.data.ai.ContextualAiStore
import com.example.data.remote.GeminiAdvisorRepository
import com.example.model.GeminiModel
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
import com.example.util.UnitFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Anchored floating container-transform menu for all 8 detail widgets (C1).
 *
 * Rules enforced:
 * - Dynamic wrap-content height measured via onSizeChanged (EC2: zero empty space when !hasApiKey).
 * - Opens expanding from the tapped widget card rect; closes back into the same rect.
 * - Full-screen view opens ONLY via the explicit ↗ button (vertical swipe does NOT expand).
 * - Returning from full-screen (back, predictive back, swipe down, or collapse button) cancels
 *   heavy animation immediately and morphs smoothly back to this floating menu.
 * - Handles EC1 ShortTextResult.Incomplete and stores finishReason in v2 cache.
 */
@Composable
fun WidgetFloatingMenuOverlay(
  type: WeatherWidgetType,
  originRectInWindow: Rect?,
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
  ambientPhase: Float = 0f,
  topObstacleBottomInWindow: Float? = null,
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
  var dragOffsetY by remember { mutableFloatStateOf(0f) }

  val openProgress = remember { Animatable(if (animationsEnabled) 0f else 1f) }
  val expandProgress = remember { Animatable(0f) }
  var isExpandedTarget by remember { mutableStateOf(false) }
  var isExitingFullscreen by remember { mutableStateOf(false) }
  var predictiveBackFrac by remember { mutableFloatStateOf(0f) }
  val palette = remember(type) { widgetPaletteFor(type.name) }

  val widgetQueryId = "widget_${type.name}"
  val dataFingerprint = remember(type, weather, profile, tempUnit, windUnit) {
    ContextualAiPrompts.widgetFingerprint(type.name, weather, profile, tempUnit, windUnit)
  }
  val aiPrompt = remember(type, weather, profile, tempUnit, windUnit) {
    ContextualAiPrompts.buildWidgetPrompt(type.name, type.titleEs, weather, profile, tempUnit, windUnit)
  }

  // Synchronous in-memory hydration so frame 1 is always exact (zero flash after restart or switch)
  var aiState by remember(widgetQueryId, dataFingerprint, hasApiKey) {
    mutableStateOf<ContextualAiUiState>(
      if (!hasApiKey) {
        ContextualAiUiState.Idle
      } else {
        store.get(widgetQueryId, dataFingerprint)?.let { cached ->
          ContextualAiUiState.Success(text = cached.text, fromCache = true)
        } ?: ContextualAiUiState.Idle
      },
    )
  }

  // ED1: Measure exact content height hidden (alpha=0) before deciding direction or opening.
  // Keep measured height across AI state changes so dynamic growth springs smoothly without resetting.
  var measuredMenuHeightPx by remember(type) { mutableFloatStateOf(0f) }
  var lockedPlacement by remember(type) { mutableStateOf<Int?>(null) } // 1 = above, -1 = below, 0 = center
  val animTargetTop = remember(type) { Animatable(0f) }
  val animTargetH = remember(type) { Animatable(0f) }
  var hasAnchoredOnce by remember(type) { mutableStateOf(false) }
  val isInitialMeasured = measuredMenuHeightPx > 0f

  val askAi: () -> Unit = {
    if (hasApiKey && apiKey.isNotBlank()) {
      val qId = widgetQueryId
      val fp = dataFingerprint
      val prompt = aiPrompt
      aiState = ContextualAiUiState.Loading
      scope.launch {
        when (val result = geminiRepo.fetchShortText(apiKey, prompt, maxChars = 640, preferredModel = geminiModel)) {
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
    dragOffsetY = 0f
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

  val collapseToMenu: () -> Unit = {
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

  // Predictive Back from full-screen returns smoothly to this floating menu
  PredictiveBackHandler(enabled = isOpen && (isExpandedTarget || expandProgress.value > 0.12f)) { progressFlow ->
    isExitingFullscreen = true
    try {
      progressFlow.collect { backEvent ->
        predictiveBackFrac = backEvent.progress.coerceIn(0f, 1f)
      }
      collapseToMenu()
    } catch (_: CancellationException) {
      predictiveBackFrac = 0f
      isExitingFullscreen = false
    }
  }

  // Normal Back when floating menu is open
  BackHandler(enabled = isOpen && !isExpandedTarget && expandProgress.value <= 0.12f) {
    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    onRequestClose()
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
          animationSpec = ClimaMotion.spatialSpring(dampingRatio = 0.78f, stiffness = 290f),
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
        openProgress.snapTo(0f)
      } else {
        openProgress.animateTo(
          targetValue = 0f,
          animationSpec = ClimaMotion.spatialSpring(dampingRatio = 0.88f, stiffness = 360f),
        )
      }
      isExitingFullscreen = false
      onDismissComplete()
    }
  }

  val p = openProgress.value
  val ep = expandProgress.value.coerceIn(0f, 1f)
  val scrimAlpha = (p * 0.44f + ep * 0.48f).coerceIn(0f, 0.92f)
  val menuContentAlpha = (((p - 0.18f) / 0.65f).coerceIn(0f, 1f)) * (1f - (ep / 0.42f).coerceIn(0f, 1f))
  val fullContentAlpha = ((ep - 0.14f) / 0.60f).coerceIn(0f, 1f)
  val runMenuAnimations = animationsEnabled && isResumed && isOpen && ep < 0.2f

  BoxWithConstraints(
    modifier = Modifier
      .fillMaxSize()
      .onGloballyPositioned { overlayWindowPos = it.positionInWindow() }
      .testTag("widget_floating_overlay"),
  ) {
    val fullW = with(density) { maxWidth.toPx() }
    val fullH = with(density) { maxHeight.toPx() }
    val safeMarginPx = with(density) { 14.dp.toPx() }
    val verticalMarginPx = with(density) { 12.dp.toPx() }
    val statusBarTopPx = WindowInsets.statusBars.getTop(density).toFloat()
    val navBarBottomPx = WindowInsets.navigationBars.getBottom(density).toFloat()
    val safeTopPx = if (topObstacleBottomInWindow != null) {
      val capsuleBottomLocal = (topObstacleBottomInWindow - overlayWindowPos.y).coerceAtLeast(statusBarTopPx)
      capsuleBottomLocal + with(density) { 6.dp.toPx() }
    } else {
      statusBarTopPx + verticalMarginPx
    }
    val safeBottomPx = navBarBottomPx + verticalMarginPx
    val availableBetweenBoundsPx = (fullH - safeTopPx - safeBottomPx).coerceAtLeast(with(density) { 180.dp.toPx() })
    val maxAllowedMenuH = minOf(fullH * 0.80f, availableBetweenBoundsPx)
    val maxAllowedMenuHDp = with(density) { maxAllowedMenuH.toDp() }
    val gapPx = with(density) { 10.dp.toPx() }
    val targetMenuW = (fullW - safeMarginPx * 2f).coerceAtMost(with(density) { 384.dp.toPx() })
    val isScrollable = isInitialMeasured && measuredMenuHeightPx > maxAllowedMenuH + 1f
    val effectiveMenuH = measuredMenuHeightPx.coerceAtMost(maxAllowedMenuH)

    val startRect = if (originRectInWindow != null) {
      Rect(
        left = originRectInWindow.left - overlayWindowPos.x,
        top = originRectInWindow.top - overlayWindowPos.y,
        right = originRectInWindow.right - overlayWindowPos.x,
        bottom = originRectInWindow.bottom - overlayWindowPos.y,
      )
    } else {
      val fallbackW = fullW * 0.44f
      val fallbackH = with(density) { 150.dp.toPx() }
      Rect(
        left = (fullW - fallbackW) / 2f,
        top = fullH * 0.50f,
        right = (fullW + fallbackW) / 2f,
        bottom = fullH * 0.50f + fallbackH,
      )
    }

    // Decide placement direction ONCE after real height is measured (never flips later!)
    if (isInitialMeasured && lockedPlacement == null) {
      val spaceAbove = startRect.top - safeTopPx
      val spaceBelow = (fullH - safeBottomPx) - startRect.bottom
      lockedPlacement = when {
        spaceAbove >= effectiveMenuH + gapPx -> 1
        spaceBelow >= effectiveMenuH + gapPx -> -1
        else -> 0
      }
    }

    val desiredLeft = (startRect.center.x - targetMenuW / 2f)
      .coerceIn(safeMarginPx, (fullW - targetMenuW - safeMarginPx).coerceAtLeast(safeMarginPx))
    val desiredTopRaw = when (lockedPlacement ?: 0) {
      1 -> startRect.top - effectiveMenuH - gapPx
      -1 -> startRect.bottom + gapPx
      else -> startRect.center.y - effectiveMenuH / 2f
    }
    val desiredTopGoal = desiredTopRaw
      .coerceIn(safeTopPx, (fullH - safeBottomPx - effectiveMenuH).coerceAtLeast(safeTopPx))

    // Snap while hidden on first measure; spring smoothly on subsequent AI expansion (no jumps!)
    LaunchedEffect(isInitialMeasured, desiredTopGoal, effectiveMenuH, animationsEnabled) {
      if (!isInitialMeasured) return@LaunchedEffect
      if (!hasAnchoredOnce || !animationsEnabled) {
        animTargetTop.snapTo(desiredTopGoal)
        animTargetH.snapTo(effectiveMenuH)
        hasAnchoredOnce = true
      } else {
        val spec = ClimaMotion.spatialSpring<Float>(dampingRatio = 0.82f, stiffness = 300f)
        launch { animTargetTop.animateTo(desiredTopGoal, spec) }
        launch { animTargetH.animateTo(effectiveMenuH, spec) }
      }
    }

    val settledTop = if (hasAnchoredOnce) animTargetTop.value else desiredTopGoal
    val settledH = if (hasAnchoredOnce) animTargetH.value else effectiveMenuH.coerceAtLeast(48f)

    val clampedP = p.coerceIn(0f, 1.06f)
    val menuLeft = lerp(startRect.left, desiredLeft, clampedP)
    val menuTop = lerp(startRect.top, settledTop + dragOffsetY, clampedP)
    val menuWidth = lerp(startRect.width, targetMenuW, clampedP).coerceAtLeast(48f)
    val menuHeight = lerp(startRect.height, settledH, clampedP).coerceAtLeast(48f)

    // Continuous morph: floating menu rect -> full-screen (0, 0, fullW, fullH)
    val animLeft = lerp(menuLeft, 0f, ep)
    val animTop = lerp(menuTop, 0f, ep)
    val animWidth = lerp(menuWidth, fullW, ep).coerceAtLeast(48f)
    val animHeight = lerp(menuHeight, fullH, ep).coerceAtLeast(48f)

    val backScale = 1f - predictiveBackFrac * 0.10f
    val backCorner = (predictiveBackFrac * 30f).dp
    val baseCorner = lerp(lerp(24.dp, 30.dp, p.coerceIn(0f, 1f)), 0.dp, ep)
    val resolvedCorner = maxOf(baseCorner, backCorner)
    val containerColor = lerpColor(tokens.opaqueCardBg.copy(alpha = 1f), palette.deepBg, ep)
    val isVisibleToUser = isInitialMeasured

    // Dimmed Scrim — only absorbs taps while open so closing doesn't swallow taps
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(Color.Black.copy(alpha = if (isVisibleToUser) scrimAlpha else 0f))
        .then(
          if (isOpen && ep < 0.5f) {
            Modifier.pointerInput(Unit) {
              detectTapGestures {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onRequestClose()
              }
            }
          } else {
            Modifier
          },
        ),
    )

    val surfaceSizeModifier = if (!isInitialMeasured) {
      Modifier
        .width(with(density) { targetMenuW.toDp() })
        .wrapContentHeight()
        .heightIn(max = maxAllowedMenuHDp)
    } else {
      Modifier
        .width(with(density) { animWidth.toDp() })
        .height(with(density) { animHeight.toDp() })
    }

    Surface(
      shape = RoundedCornerShape(resolvedCorner),
      color = containerColor,
      contentColor = tokens.onCardPrimary,
      shadowElevation = if (isVisibleToUser) lerp(14.dp, 0.dp, ep) else 0.dp,
      tonalElevation = 0.dp,
      border = if (isVisibleToUser && ep < 0.9f) {
        BorderStroke(1.dp, Color.White.copy(alpha = (0.14f * (1f - ep)).coerceIn(0f, 0.14f)))
      } else {
        null
      },
      modifier = Modifier
        .offset { IntOffset(animLeft.roundToInt(), animTop.roundToInt()) }
        .then(surfaceSizeModifier)
        .graphicsLayer {
          alpha = if (isVisibleToUser) 1f else 0f
          scaleX = backScale
          scaleY = backScale
        },
    ) {
      Box(
        contentAlignment = Alignment.TopCenter,
        modifier = Modifier
          .then(if (ep > 0.001f) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
          .clipToBounds(),
      ) {
        // FLOATING MENU LAYER (no swipe-to-expand; ONLY ↗ button expands to full-screen)
        if (ep < 0.5f) {
          val menuScroll = rememberScrollState()
          val showBottomFade = isScrollable && menuScroll.canScrollForward
          val bottomFadeAlpha by animateFloatAsState(
            targetValue = if (showBottomFade) 1f else 0f,
            animationSpec = tween(durationMillis = if (animationsEnabled) 180 else 0),
            label = "widgetMenuScrollFade",
          )
          Box(
            modifier = Modifier
              .requiredWidth(with(density) { targetMenuW.toDp() })
              .clipToBounds(),
          ) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .then(
                  if (!isScrollable) {
                    Modifier.pointerInput(Unit) {
                      detectVerticalDragGestures(
                        onVerticalDrag = { _, dragAmount ->
                          dragOffsetY = (dragOffsetY + dragAmount * 0.85f).coerceIn(-160f, 180f)
                        },
                        onDragEnd = {
                          if (abs(dragOffsetY) > 72f) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onRequestClose()
                          } else {
                            dragOffsetY = 0f
                          }
                        },
                        onDragCancel = { dragOffsetY = 0f },
                      )
                    }
                  } else {
                    Modifier
                  },
                )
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
                      if (abs(hPx - measuredMenuHeightPx) > 1f) {
                        measuredMenuHeightPx = hPx
                      }
                    }
                  }
                  .padding(horizontal = 20.dp, vertical = 16.dp)
                  .graphicsLayer { alpha = menuContentAlpha },
                verticalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                // Header row: title + explicit ↗ expand + ✕ close
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .staggeredViewportEntry(0, animationsEnabled, stepDelayMs = 35L, translationOffsetPx = 14f),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text(
                    text = type.titleEs,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = tokens.onCardPrimary,
                    modifier = Modifier.weight(1f),
                  )
                  IconButton(
                    onClick = {
                      haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                      expandToFullscreen()
                    },
                    modifier = Modifier
                      .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                      .testTag("widget_floating_expand"),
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
                      .testTag("widget_floating_close"),
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.Close,
                      contentDescription = "Cerrar",
                      tint = tokens.onCardSecondary,
                      modifier = Modifier.size(20.dp),
                    )
                  }
                }

                // Local widget details body
                Column(
                  modifier = Modifier
                    .fillMaxWidth()
                    .staggeredViewportEntry(1, animationsEnabled, stepDelayMs = 35L, translationOffsetPx = 16f),
                  verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  WidgetFloatingBodyContent(
                    type = type,
                    weather = weather,
                    profile = profile,
                    tempUnit = tempUnit,
                    windUnit = windUnit,
                    runInnerAnimations = runMenuAnimations,
                    isResumed = isResumed,
                    ambientPhase = ambientPhase,
                  )
                }

                // EC2: AI block completely omitted when !hasApiKey (zero blank gap or spacer!)
                if (hasApiKey) {
                  if (aiState is ContextualAiUiState.Idle) {
                    FilledTonalButton(
                      onClick = askAi,
                      shape = RoundedCornerShape(22.dp),
                      modifier = Modifier
                        .fillMaxWidth()
                        .sizeIn(minHeight = 48.dp)
                        .staggeredViewportEntry(2, animationsEnabled, stepDelayMs = 35L, translationOffsetPx = 14f)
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
                      modifier = Modifier.staggeredViewportEntry(2, animationsEnabled, stepDelayMs = 35L, translationOffsetPx = 14f),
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
                  .graphicsLayer { alpha = bottomFadeAlpha * menuContentAlpha }
                  .background(
                    Brush.verticalGradient(
                      colors = listOf(Color.Transparent, fadeBase),
                    ),
                  ),
              )
            }
          }
        }

        // FULL-SCREEN WIDGET LAYER (morphs smoothly when ↗ is pressed)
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
            onCloseToSheet = collapseToMenu,
            modifier = Modifier
              .fillMaxSize()
              .graphicsLayer { alpha = fullContentAlpha },
          )
        }
      }
    }
  }
}

@Composable
private fun WidgetFloatingBodyContent(
  type: WeatherWidgetType,
  weather: WeatherSnapshot,
  profile: UserProfile,
  tempUnit: TemperatureUnit,
  windUnit: WindUnit,
  runInnerAnimations: Boolean,
  isResumed: Boolean,
  ambientPhase: Float,
) {
  val tokens = LocalClimaTokens.current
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
      weather.hourly24.take(8).chunked(4).forEach { rowItems ->
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          rowItems.forEach { h ->
            Surface(
              shape = RoundedCornerShape(16.dp),
              color = tokens.opaqueCardElevatedBg,
              modifier = Modifier.weight(1f),
            ) {
              Column(
                modifier = Modifier.padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                Text(h.hourLabel, style = MaterialTheme.typography.labelSmall, color = tokens.onCardSecondary)
                Text(UnitFormatter.formatRainProb(h.rainProbability), style = MaterialTheme.typography.titleSmall, color = Color(0xFF7AD7F0))
                Text(UnitFormatter.formatRainMm(h.rainMm), style = MaterialTheme.typography.labelSmall, color = tokens.onCardSecondary)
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
        modifier = Modifier.fillMaxWidth().height(40.dp),
        animationsEnabled = runInnerAnimations,
        isResumed = isResumed,
        ambientPhase = ambientPhase,
      )
      Text(
        text = "Velocidad ${UnitFormatter.formatWind(weather.windSpeedKmh, windUnit)} · Ráfagas ${UnitFormatter.formatWind(weather.windGustsKmh, windUnit)} (${UnitFormatter.formatWindDirectionEs(weather.windDirectionDeg)})",
        style = MaterialTheme.typography.bodyMedium,
        color = tokens.onCardPrimary,
      )
      weather.hourly24.take(4).forEach { h ->
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(h.hourLabel, style = MaterialTheme.typography.bodySmall, color = tokens.onCardSecondary)
          Text(
            text = "${UnitFormatter.formatWind(h.windSpeedKmh, windUnit)} · ráfagas ${UnitFormatter.formatWind(h.windGustsKmh, windUnit)}",
            style = MaterialTheme.typography.bodySmall,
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
        modifier = Modifier.fillMaxWidth().height(44.dp),
        animationsEnabled = runInnerAnimations,
        isResumed = isResumed,
        ambientPhase = ambientPhase,
      )
      Text(
        text = "Índice actual: ${UnitFormatter.formatUv(weather.uvIndex)} (${UnitFormatter.formatUvCategoryEs(weather.uvIndex)})",
        style = MaterialTheme.typography.bodyMedium,
        color = tokens.onCardPrimary,
      )
      Text(
        text = "Pico esperado: ${UnitFormatter.formatUv(maxUv)} alrededor de las ${peakHour?.hourLabel ?: "13:00"}",
        style = MaterialTheme.typography.bodySmall,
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
      Text(
        text = "Humedad relativa actual: ${UnitFormatter.formatHumidity(weather.humidityPercent)}",
        style = MaterialTheme.typography.bodyMedium,
        color = tokens.onCardPrimary,
      )
      Text(
        text = "Una humedad alta reduce la evaporación del sudor y hace sentir el calor o el frío húmedo con más intensidad.",
        style = MaterialTheme.typography.bodySmall,
        color = tokens.onCardSecondary,
      )
    }
    WeatherWidgetType.PRESSURE -> {
      PressureMiniVisual(
        pressureHpa = weather.pressureHpa,
        modifier = Modifier.fillMaxWidth().height(44.dp),
        animationsEnabled = runInnerAnimations,
        isResumed = isResumed,
        ambientPhase = ambientPhase,
      )
      Text(
        text = "Presión a nivel del mar: ${UnitFormatter.formatPressure(weather.pressureHpa)}",
        style = MaterialTheme.typography.bodyMedium,
        color = tokens.onCardPrimary,
      )
      Text(
        text = "Valores sobre 1016 hPa suelen acompañar estabilidad atmosférica; descensos rápidos anticipan frentes o lluvia.",
        style = MaterialTheme.typography.bodySmall,
        color = tokens.onCardSecondary,
      )
    }
    WeatherWidgetType.VISIBILITY -> {
      VisibilityMiniVisual(
        visibilityKm = weather.visibilityKm,
        modifier = Modifier.fillMaxWidth().height(38.dp),
        animationsEnabled = runInnerAnimations,
        isResumed = isResumed,
        ambientPhase = ambientPhase,
      )
      Text(
        text = "Alcance visual estimado: ${UnitFormatter.formatVisibility(weather.visibilityKm, windUnit)}",
        style = MaterialTheme.typography.bodyMedium,
        color = tokens.onCardPrimary,
      )
      Text(
        text = "Útil si manejas, vas en moto o sales temprano con neblina.",
        style = MaterialTheme.typography.bodySmall,
        color = tokens.onCardSecondary,
      )
    }
    WeatherWidgetType.APPARENT_TEMP -> {
      val personalC = weather.apparentTempC + profile.personalThermalOffsetC
      ApparentTempMiniVisual(
        apparentC = weather.apparentTempC,
        personalC = personalC,
        modifier = Modifier.fillMaxWidth().height(26.dp),
        animationsEnabled = runInnerAnimations,
        isResumed = isResumed,
        ambientPhase = ambientPhase,
      )
      Text(
        text = "Sensación térmica real: ${UnitFormatter.formatTempWithUnit(weather.apparentTempC, tempUnit)}",
        style = MaterialTheme.typography.bodyMedium,
        color = tokens.onCardPrimary,
      )
      Text(
        text = "Tu sensación personal ajustada: ${UnitFormatter.formatTempWithUnit(personalC, tempUnit)} (ajuste ${if (profile.personalThermalOffsetC >= 0) "+" else ""}${profile.personalThermalOffsetC} °C)",
        style = MaterialTheme.typography.bodySmall,
        color = tokens.onCardSecondary,
      )
    }
    WeatherWidgetType.SUN -> {
      Text(
        text = "Amanecer a las ${weather.sunriseLabel} · Atardecer a las ${weather.sunsetLabel}",
        style = MaterialTheme.typography.bodyMedium,
        color = tokens.onCardPrimary,
      )
      SunArcMiniVisual(
        sunriseMinutes = weather.sunriseMinutes,
        sunsetMinutes = weather.sunsetMinutes,
        currentMinutes = weather.currentMinutes,
        modifier = Modifier.fillMaxWidth().height(50.dp),
        animationsEnabled = runInnerAnimations,
        isResumed = isResumed,
        ambientPhase = ambientPhase,
      )
    }
  }
}
