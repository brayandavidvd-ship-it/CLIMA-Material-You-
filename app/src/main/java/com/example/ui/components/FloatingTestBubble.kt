package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Close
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.debug.DebugOverrideState
import com.example.ui.ClimaUiState
import com.example.ui.screens.TestModeControlsContent
import com.example.ui.theme.LocalClimaTokens
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Floating draggable test-mode bubble (C2).
 *
 * - Mounted ONLY when uiState.debugAvailable is true (never visible otherwise).
 * - Starts collapsed in bottom-right corner above the navigation bar (user-confirmed choice).
 * - Freely draggable; snaps smoothly with a spring to nearest left/right edge and remembers
 *   its normalized position across screens via rememberSaveable.
 * - Never intercepts touches outside its own bubble/panel bounds.
 * - Opens a compact anchored panel containing ALL existing test mode controls via
 *   TestModeControlsContent (zero duplication with SettingsScreen).
 */
@Composable
fun FloatingTestBubble(
  uiState: ClimaUiState,
  onUpdateDebugOverride: ((DebugOverrideState) -> DebugOverrideState) -> Unit,
  onDisableTestMode: () -> Unit,
  modifier: Modifier = Modifier,
) {
  if (!uiState.debugAvailable) return

  val tokens = LocalClimaTokens.current
  val density = LocalDensity.current
  val haptics = LocalHapticFeedback.current
  val scope = rememberCoroutineScope()
  val animationsEnabled = rememberSystemAnimationsEnabled()

  var isExpanded by rememberSaveable { mutableStateOf(false) }
  // Saved normalized position: defaults to right edge (1f), bottom (1f)
  var savedOnRightEdge by rememberSaveable { mutableStateOf(true) }
  var savedYFraction by rememberSaveable { mutableFloatStateOf(1f) }

  BoxWithConstraints(
    modifier = modifier
      .fillMaxSize()
      .statusBarsPadding()
      .navigationBarsPadding(),
  ) {
    val marginPx = with(density) { 14.dp.toPx() }
    val bubblePx = with(density) { 48.dp.toPx() }
    val maxWPx = with(density) { maxWidth.toPx() }
    val maxHPx = with(density) { maxHeight.toPx() }
    val minXPx = marginPx
    val maxXPx = (maxWPx - bubblePx - marginPx).coerceAtLeast(minXPx)
    val minYPx = marginPx
    val maxYPx = (maxHPx - bubblePx - marginPx).coerceAtLeast(minYPx)

    val offsetX = remember { Animatable(if (savedOnRightEdge) maxXPx else minXPx) }
    val offsetY = remember { Animatable(minYPx + (maxYPx - minYPx) * savedYFraction) }
    var isDragging by remember { mutableStateOf(false) }

    LaunchedEffect(maxXPx, maxYPx, savedOnRightEdge, savedYFraction) {
      if (!isDragging) {
        offsetX.snapTo(if (savedOnRightEdge) maxXPx else minXPx)
        offsetY.snapTo((minYPx + (maxYPx - minYPx) * savedYFraction).coerceIn(minYPx, maxYPx))
      }
    }

    // Collapsed 48dp circular bubble — does NOT add any scrim or full-screen touch absorber
    AnimatedVisibility(
      visible = !isExpanded,
      enter = fadeIn() + scaleIn(initialScale = 0.7f),
      exit = fadeOut() + scaleOut(targetScale = 0.7f),
      modifier = Modifier
        .offset { IntOffset(offsetX.value.roundToInt(), offsetY.value.roundToInt()) }
        .testTag("floating_test_bubble"),
    ) {
      Surface(
        onClick = {
          haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          isExpanded = true
        },
        shape = CircleShape,
        color = if (uiState.debugState.enabled) {
          MaterialTheme.colorScheme.primary
        } else {
          tokens.opaqueCardElevatedBg.copy(alpha = 0.96f)
        },
        contentColor = if (uiState.debugState.enabled) {
          MaterialTheme.colorScheme.onPrimary
        } else {
          tokens.onCardPrimary
        },
        shadowElevation = 8.dp,
        border = BorderStroke(
          width = 1.dp,
          color = Color.White.copy(alpha = if (uiState.debugState.enabled) 0.35f else 0.16f),
        ),
        modifier = Modifier
          .size(48.dp)
          .pointerInput(maxXPx, maxYPx, animationsEnabled) {
            detectDragGestures(
              onDragStart = {
                isDragging = true
              },
              onDrag = { change, dragAmount ->
                change.consume()
                scope.launch {
                  offsetX.snapTo((offsetX.value + dragAmount.x).coerceIn(minXPx, maxXPx))
                  offsetY.snapTo((offsetY.value + dragAmount.y).coerceIn(minYPx, maxYPx))
                }
              },
              onDragEnd = {
                isDragging = false
                val midX = (minXPx + maxXPx) / 2f
                val snapRight = offsetX.value >= midX
                val targetX = if (snapRight) maxXPx else minXPx
                savedOnRightEdge = snapRight
                savedYFraction = if (maxYPx > minYPx) {
                  ((offsetY.value - minYPx) / (maxYPx - minYPx)).coerceIn(0f, 1f)
                } else {
                  1f
                }
                scope.launch {
                  if (!animationsEnabled) {
                    offsetX.snapTo(targetX)
                  } else {
                    offsetX.animateTo(
                      targetValue = targetX,
                      animationSpec = ClimaMotion.spatialSpring(dampingRatio = 0.72f, stiffness = 360f),
                    )
                  }
                }
              },
              onDragCancel = {
                isDragging = false
                val targetX = if (savedOnRightEdge) maxXPx else minXPx
                scope.launch { offsetX.animateTo(targetX) }
              },
            )
          },
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Rounded.BugReport,
            contentDescription = "Abrir panel de pruebas",
            modifier = Modifier.size(22.dp),
          )
        }
      }
    }

    // Expanded compact panel anchored near the bubble & strictly clamped inside safe screen bounds
    val panelWidthDp = (maxWidth - 28.dp).coerceAtMost(332.dp)
    val panelWidthPx = with(density) { panelWidthDp.toPx() }
    val estimatedPanelHPx = with(density) { 320.dp.toPx() }.coerceAtMost(maxHPx - marginPx * 2f)
    val panelXPx = if (savedOnRightEdge) {
      (maxWPx - panelWidthPx - marginPx).coerceAtLeast(marginPx)
    } else {
      marginPx
    }
    val panelYPx = offsetY.value
      .let { by ->
        if (by + estimatedPanelHPx > maxHPx - marginPx) {
          maxHPx - marginPx - estimatedPanelHPx
        } else {
          by
        }
      }
      .coerceIn(minYPx, (maxHPx - marginPx - with(density) { 120.dp.toPx() }).coerceAtLeast(minYPx))

    AnimatedVisibility(
      visible = isExpanded,
      enter = fadeIn() + scaleIn(initialScale = 0.85f),
      exit = fadeOut() + scaleOut(targetScale = 0.85f),
      modifier = Modifier
        .offset { IntOffset(panelXPx.roundToInt(), panelYPx.roundToInt()) }
        .testTag("floating_test_panel"),
    ) {
      Surface(
        shape = RoundedCornerShape(26.dp),
        color = tokens.opaqueCardBg.copy(alpha = 0.98f),
        contentColor = tokens.onCardPrimary,
        shadowElevation = 14.dp,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
        modifier = Modifier
          .width(panelWidthDp)
          .heightIn(max = (maxHeight - 28.dp).coerceAtLeast(220.dp)),
      ) {
        androidx.compose.foundation.layout.Column(modifier = Modifier.fillMaxWidth()) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(start = 16.dp, end = 4.dp, top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Panel de pruebas",
              style = MaterialTheme.typography.labelLarge,
              color = tokens.onCardSecondary,
            )
            IconButton(
              onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                isExpanded = false
              },
              modifier = Modifier
                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                .testTag("floating_test_panel_close"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Contraer panel de pruebas",
                tint = tokens.onCardSecondary,
                modifier = Modifier.size(20.dp),
              )
            }
          }

          TestModeControlsContent(
            debugState = uiState.debugState,
            showDisableButton = uiState.testModeUnlocked || !BuildConfig.DEBUG,
            onUpdateDebugOverride = onUpdateDebugOverride,
            onDisableTestMode = {
              isExpanded = false
              onDisableTestMode()
            },
            modifier = Modifier
              .fillMaxWidth()
              .verticalScroll(rememberScrollState())
              .padding(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 16.dp),
          )
        }
      }
    }
  }
}
