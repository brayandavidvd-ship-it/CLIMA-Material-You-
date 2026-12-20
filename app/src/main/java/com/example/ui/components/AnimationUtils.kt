package com.example.ui.components

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay

object ClimaMotion {
  /** Expressive spatial spring for position, scale, and shape morphing. */
  fun <T> spatialSpring(
    dampingRatio: Float = 0.72f,
    stiffness: Float = 380f,
  ) = spring<T>(dampingRatio = dampingRatio, stiffness = stiffness)

  /** Expressive morph spring tuned for ~650-800ms hero silhouette morphing. */
  fun morphSpring() = spring<Float>(dampingRatio = 0.74f, stiffness = 170f)

  /** Expressive effects spring for alpha and color transitions (no overshoot). */
  fun <T> effectsSpring(
    stiffness: Float = 420f,
  ) = spring<T>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = stiffness)
}

@Composable
fun rememberSystemAnimationsEnabled(): Boolean {
  val context = LocalContext.current
  return remember(context) {
    val scale = runCatching {
      Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
      )
    }.getOrDefault(1f)
    scale > 0f
  }
}

/**
 * Tracks whether the host Lifecycle is currently RESUMED so all continuous animations pause
 * automatically when the app moves to the background.
 */
@Composable
fun rememberIsAppResumed(): Boolean {
  val lifecycleOwner = LocalLifecycleOwner.current
  var isResumed by remember(lifecycleOwner) {
    mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
  }
  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, _ ->
      isResumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
    }
  }
  return isResumed
}

/**
 * Plays an expressive graphicsLayer entrance animation ONCE per widget key when it enters
 * composition/viewport, and skips straight to final state if already seen or if system animations
 * are disabled.
 */
@Composable
fun Modifier.oneShotWidgetReveal(
  key: String,
  revealedKeys: MutableSet<String>,
  animationsEnabled: Boolean,
): Modifier {
  val alreadyRevealed = key in revealedKeys || !animationsEnabled
  val progress = remember(key) { Animatable(if (alreadyRevealed) 1f else 0f) }

  LaunchedEffect(key, animationsEnabled) {
    if (key !in revealedKeys) {
      if (!animationsEnabled) {
        progress.snapTo(1f)
        revealedKeys.add(key)
      } else {
        progress.animateTo(
          targetValue = 1f,
          animationSpec = ClimaMotion.spatialSpring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessMediumLow,
          ),
        )
        revealedKeys.add(key)
      }
    }
  }

  return this.graphicsLayer {
    val p = progress.value
    alpha = p
    val scale = 0.92f + 0.08f * p
    scaleX = scale
    scaleY = scale
    translationY = (1f - p) * 28f
  }
}

/**
 * Staggered entrance animation that runs once each time an item enters the viewport/composition
 * (e.g., inside LazyRow / LazyColumn), respecting system animator duration scale.
 */
@Composable
fun Modifier.staggeredViewportEntry(
  staggerIndex: Int,
  animationsEnabled: Boolean,
  stepDelayMs: Long = 40L,
  translationOffsetPx: Float = 26f,
): Modifier {
  val progress = remember { Animatable(if (animationsEnabled) 0f else 1f) }
  LaunchedEffect(animationsEnabled) {
    if (!animationsEnabled) {
      progress.snapTo(1f)
    } else {
      val clampedDelay = (staggerIndex.coerceIn(0, 7)) * stepDelayMs
      if (clampedDelay > 0L) delay(clampedDelay)
      progress.animateTo(
        targetValue = 1f,
        animationSpec = ClimaMotion.spatialSpring(
          dampingRatio = 0.78f,
          stiffness = 340f,
        ),
      )
    }
  }
  return this.graphicsLayer {
    val p = progress.value
    alpha = p.coerceIn(0f, 1f)
    val s = 0.93f + 0.07f * p
    scaleX = s
    scaleY = s
    translationY = (1f - p) * translationOffsetPx
  }
}

/**
 * Tracks pressed scale (~0.97) and corner radius morph (28dp -> 40dp) with expressive spring return.
 */
data class PressMorphState(
  val interactionSource: MutableInteractionSource,
  val scale: State<Float>,
  val cornerRadius: State<Dp>,
)

@Composable
fun rememberPressMorphState(
  animationsEnabled: Boolean,
  idleCorner: Dp = 28.dp,
  pressedCorner: Dp = 40.dp,
  pressedScale: Float = 0.97f,
): PressMorphState {
  val interactionSource = remember { MutableInteractionSource() }
  val isPressed by interactionSource.collectIsPressedAsState()
  val scale = animateFloatAsState(
    targetValue = if (isPressed && animationsEnabled) pressedScale else 1f,
    animationSpec = ClimaMotion.spatialSpring(dampingRatio = 0.65f, stiffness = 500f),
    label = "pressScale",
  )
  val corner = animateDpAsState(
    targetValue = if (isPressed && animationsEnabled) pressedCorner else idleCorner,
    animationSpec = ClimaMotion.spatialSpring(dampingRatio = 0.70f, stiffness = 460f),
    label = "pressCorner",
  )
  return PressMorphState(interactionSource, scale, corner)
}
