package com.example.ui.components

import android.graphics.Matrix
import android.graphics.Path as AndroidPath
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.toPath
import com.example.ui.theme.LocalClimaTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Custom Expressive pull-to-refresh container (D1) built with existing
 * androidx.graphics.shapes (RoundedPolygon + Morph) and MaterialShapes.
 *
 * - Activates ONLY when vertical drag starts at the top of the home list and no overlay is open.
 * - Does not intercept horizontal gestures (Hourly/Daily10 carousels).
 * - Content translates smoothly down up to 110dp; threshold is 90dp with haptic feedback.
 * - Indicator stays visible for at least 700ms when refreshing, then shrinks/fades with spring.
 * - Ignores new pulls while refreshing.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ClimaPullToRefreshBox(
  enabled: Boolean,
  animationsEnabled: Boolean,
  isResumed: Boolean,
  canPullFromTop: () -> Boolean,
  onRefresh: suspend () -> Unit,
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) {
  val density = LocalDensity.current
  val tokens = LocalClimaTokens.current
  val haptics = LocalHapticFeedback.current
  val scope = rememberCoroutineScope()

  val maxDragPx = with(density) { 110.dp.toPx() }
  val thresholdPx = with(density) { 90.dp.toPx() }
  val restingIndicatorOffsetPx = with(density) { 78.dp.toPx() }

  var isRefreshing by remember { mutableStateOf(false) }
  var rawPullPx by remember { mutableFloatStateOf(0f) }
  var crossedThreshold by remember { mutableStateOf(false) }
  val offsetAnim = remember { Animatable(0f) }
  val indicatorVisibility = remember { Animatable(0f) }

  val latestEnabled by rememberUpdatedState(enabled)
  val latestCanPull by rememberUpdatedState(canPullFromTop)
  val latestOnRefresh by rememberUpdatedState(onRefresh)

  val triggerRefresh: () -> Unit = {
    if (!isRefreshing) {
      isRefreshing = true
      scope.launch {
        val startedAt = System.currentTimeMillis()
        launch {
          indicatorVisibility.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = 360f))
        }
        launch {
          offsetAnim.animateTo(
            targetValue = restingIndicatorOffsetPx,
            animationSpec = if (animationsEnabled) {
              ClimaMotion.spatialSpring(dampingRatio = 0.80f, stiffness = 320f)
            } else {
              tween(0)
            },
          )
        }
        try {
          latestOnRefresh()
        } finally {
          val elapsed = System.currentTimeMillis() - startedAt
          val remaining = (700L - elapsed).coerceAtLeast(0L)
          if (remaining > 0L) delay(remaining)

          rawPullPx = 0f
          crossedThreshold = false
          val hideJob = launch {
            indicatorVisibility.animateTo(
              targetValue = 0f,
              animationSpec = if (animationsEnabled) {
                spring(dampingRatio = 0.82f, stiffness = 360f)
              } else {
                tween(0)
              },
            )
          }
          offsetAnim.animateTo(
            targetValue = 0f,
            animationSpec = if (animationsEnabled) {
              ClimaMotion.spatialSpring(dampingRatio = 0.84f, stiffness = 320f)
            } else {
              tween(0)
            },
          )
          hideJob.join()
          haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          isRefreshing = false
        }
      }
    }
  }

  val nestedScrollConnection = remember {
    object : NestedScrollConnection {
      override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (!latestEnabled || source != NestedScrollSource.UserInput || isRefreshing) {
          return Offset.Zero
        }
        // If user pushes back up while pulled down, absorb pull first before scrolling list.
        if (rawPullPx > 0f && available.y < 0f) {
          val consumedY = available.y.coerceAtLeast(-rawPullPx)
          rawPullPx = (rawPullPx + consumedY).coerceAtLeast(0f)
          val damped = rawPullPx.coerceAtMost(maxDragPx)
          val progress = (damped / thresholdPx).coerceIn(0f, 1f)
          if (damped < thresholdPx) crossedThreshold = false
          scope.launch {
            offsetAnim.snapTo(damped)
            indicatorVisibility.snapTo(progress)
          }
          return Offset(0f, consumedY)
        }
        return Offset.Zero
      }

      override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
      ): Offset {
        if (!latestEnabled || source != NestedScrollSource.UserInput || isRefreshing) {
          return Offset.Zero
        }
        if (!latestCanPull()) return Offset.Zero
        // Only activate on downward vertical drag (never horizontal carousels).
        if (available.y <= 0f || abs(available.x) > abs(available.y)) {
          return Offset.Zero
        }
        val resistance = 0.62f * (1f - (rawPullPx / (maxDragPx * 2.2f)).coerceIn(0f, 0.55f))
        val next = (rawPullPx + available.y * resistance).coerceIn(0f, maxDragPx)
        rawPullPx = next
        val progress = (next / thresholdPx).coerceIn(0f, 1f)
        if (!crossedThreshold && next >= thresholdPx) {
          crossedThreshold = true
          haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        } else if (crossedThreshold && next < thresholdPx) {
          crossedThreshold = false
        }
        scope.launch {
          offsetAnim.snapTo(next)
          indicatorVisibility.snapTo(progress)
        }
        return Offset(0f, available.y)
      }

      override suspend fun onPreFling(available: Velocity): Velocity {
        if (isRefreshing || rawPullPx <= 0f) return Velocity.Zero
        if (rawPullPx >= thresholdPx && latestEnabled) {
          triggerRefresh()
        } else {
          rawPullPx = 0f
          crossedThreshold = false
          scope.launch {
            indicatorVisibility.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = 400f))
          }
          scope.launch {
            offsetAnim.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = 360f))
          }
        }
        return available.copy(x = 0f)
      }
    }
  }

  val pullFraction = (offsetAnim.value / thresholdPx).coerceIn(0f, 1.25f)
  val vis = indicatorVisibility.value.coerceIn(0f, 1f)

  // Continuous morphing clock runs ONLY while refreshing & visible & resumed.
  val morphProgress: Float
  val spinDegrees: Float
  if (isRefreshing && animationsEnabled && isResumed) {
    val inf = rememberInfiniteTransition(label = "expressivePtr")
    val mp by inf.animateFloat(
      initialValue = 0f,
      targetValue = 4f,
      animationSpec = infiniteRepeatable(
        animation = tween(durationMillis = 2800, easing = LinearEasing),
        repeatMode = RepeatMode.Restart,
      ),
      label = "ptrMorphPhase",
    )
    val rot by inf.animateFloat(
      initialValue = 0f,
      targetValue = 360f,
      animationSpec = infiniteRepeatable(
        animation = tween(durationMillis = 2200, easing = LinearEasing),
        repeatMode = RepeatMode.Restart,
      ),
      label = "ptrSpin",
    )
    morphProgress = mp
    spinDegrees = rot
  } else {
    morphProgress = (pullFraction * 1.4f).coerceIn(0f, 1.4f)
    spinDegrees = pullFraction * 220f
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .nestedScroll(nestedScrollConnection),
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .graphicsLayer {
          translationY = offsetAnim.value
        },
    ) {
      content()
    }

    if (vis > 0.01f || isRefreshing) {
      val indicatorOffsetY = (offsetAnim.value * 0.5f - with(density) { 24.dp.toPx() })
        .coerceAtLeast(with(density) { 10.dp.toPx() })

      Surface(
        shape = CircleShape,
        color = tokens.opaqueCardBg.copy(alpha = 0.96f),
        shadowElevation = (6f * vis).dp,
        modifier = Modifier
          .align(Alignment.TopCenter)
          .statusBarsPadding()
          .padding(top = 56.dp)
          .offset { IntOffset(0, indicatorOffsetY.roundToInt()) }
          .size(48.dp)
          .graphicsLayer {
            val s = 0.45f + 0.55f * vis
            scaleX = s
            scaleY = s
            alpha = vis
          }
          .testTag("pull_to_refresh_indicator"),
      ) {
        Box(contentAlignment = Alignment.Center) {
          MorphingRefreshShape(
            morphPhase = morphProgress,
            rotationDegrees = spinDegrees,
            color = Color.White,
            modifier = Modifier
              .size(28.dp)
              .graphicsLayer {
                val innerScale = if (isRefreshing) 1f else (0.55f + 0.45f * pullFraction.coerceIn(0f, 1f))
                scaleX = innerScale
                scaleY = innerScale
              },
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MorphingRefreshShape(
  morphPhase: Float,
  rotationDegrees: Float,
  color: Color,
  modifier: Modifier = Modifier,
) {
  val morphs = remember {
    val shapes: List<RoundedPolygon> = listOf(
      MaterialShapes.Circle,
      MaterialShapes.Cookie6Sided,
      MaterialShapes.Sunny,
      MaterialShapes.Cookie12Sided,
    )
    List(shapes.size) { i ->
      Morph(shapes[i], shapes[(i + 1) % shapes.size])
    }
  }
  val androidPath = remember { AndroidPath() }
  val matrix = remember { Matrix() }

  Canvas(
    modifier = modifier.graphicsLayer {
      rotationZ = rotationDegrees
    },
  ) {
    val wrapped = ((morphPhase % morphs.size) + morphs.size) % morphs.size
    val idx = wrapped.toInt().coerceIn(0, morphs.lastIndex)
    val frac = wrapped - idx
    androidPath.reset()
    morphs[idx].toPath(frac, androidPath)
    matrix.reset()
    matrix.setScale(size.width, size.height)
    androidPath.transform(matrix)
    drawPath(path = androidPath.asComposePath(), color = color)
  }
}
