package com.example.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalClimaTokens
import kotlinx.coroutines.delay

sealed interface ContextualAiUiState {
  data object Idle : ContextualAiUiState
  data object Loading : ContextualAiUiState
  data class Success(val text: String, val fromCache: Boolean) : ContextualAiUiState
  data class Error(val messageEs: String, val canRetry: Boolean) : ContextualAiUiState
}

/**
 * Reusable animated "mini respuesta de IA" component (A5):
 * - While Loading: pulsing/rotating sparkle icon + animated shimmering border + wavy indicator.
 * - On fresh Success: spring-expands card and reveals words (~25ms/word, capped at ~1.5s total)
 *   with gentle fade & upward motion.
 * - On cached Success: appears immediately with a brief subtle entrance (no long reveal).
 * - On Error: short Spanish message + optional "Reintentar" button.
 * - All loops pause automatically when not visible, app paused, or system animations disabled.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ContextualAiResponseCard(
  state: ContextualAiUiState,
  animationsEnabled: Boolean,
  isResumed: Boolean,
  isVisible: Boolean,
  onRetry: () -> Unit,
  modifier: Modifier = Modifier,
) {
  if (state is ContextualAiUiState.Idle) return

  val tokens = LocalClimaTokens.current
  val primaryColor = MaterialTheme.colorScheme.primary
  val tertiaryColor = MaterialTheme.colorScheme.tertiary
  val runLoops = animationsEnabled && isResumed && isVisible && state is ContextualAiUiState.Loading

  val shimmerOffset: Float
  val sparkleScale: Float
  val sparkleRotation: Float
  if (runLoops) {
    val inf = rememberInfiniteTransition(label = "contextualAiLoop")
    val sh by inf.animateFloat(
      initialValue = 0f,
      targetValue = 1f,
      animationSpec = infiniteRepeatable(
        animation = tween(durationMillis = 1500, easing = LinearEasing),
        repeatMode = RepeatMode.Restart,
      ),
      label = "shimmerBorder",
    )
    val sc by inf.animateFloat(
      initialValue = 0.88f,
      targetValue = 1.18f,
      animationSpec = infiniteRepeatable(
        animation = tween(durationMillis = 850),
        repeatMode = RepeatMode.Reverse,
      ),
      label = "sparklePulse",
    )
    val rot by inf.animateFloat(
      initialValue = -18f,
      targetValue = 18f,
      animationSpec = infiniteRepeatable(
        animation = tween(durationMillis = 1100),
        repeatMode = RepeatMode.Reverse,
      ),
      label = "sparkleRotate",
    )
    shimmerOffset = sh
    sparkleScale = sc
    sparkleRotation = rot
  } else {
    shimmerOffset = 0.5f
    sparkleScale = 1f
    sparkleRotation = 0f
  }

  val cardEntrance = remember { Animatable(if (animationsEnabled) 0f else 1f) }
  LaunchedEffect(state is ContextualAiUiState.Success, (state as? ContextualAiUiState.Success)?.text, animationsEnabled) {
    if (!animationsEnabled) {
      cardEntrance.snapTo(1f)
    } else {
      cardEntrance.snapTo(0.86f)
      cardEntrance.animateTo(
        targetValue = 1f,
        animationSpec = ClimaMotion.spatialSpring(dampingRatio = 0.78f, stiffness = 360f),
      )
    }
  }

  val cornerRadius by animateDpAsState(
    targetValue = when (state) {
      ContextualAiUiState.Loading -> 32.dp
      is ContextualAiUiState.Success -> 20.dp
      is ContextualAiUiState.Error -> 20.dp
      ContextualAiUiState.Idle -> 28.dp
    },
    animationSpec = ClimaMotion.spatialSpring(dampingRatio = 0.76f, stiffness = 300f),
    label = "contextualAiCornerMorph",
  )
  val shape = RoundedCornerShape(cornerRadius)

  Surface(
    shape = shape,
    color = tokens.opaqueHighlightBg,
    modifier = modifier
      .fillMaxWidth()
      .animateContentSize(
        animationSpec = ClimaMotion.spatialSpring(dampingRatio = 0.80f, stiffness = 320f),
      )
      .graphicsLayer {
        val e = cardEntrance.value
        scaleX = 0.96f + 0.04f * e
        scaleY = 0.96f + 0.04f * e
        alpha = e.coerceIn(0f, 1f)
      }
      .drawWithCache {
        val strokePx = 1.75.dp.toPx()
        val radiusPx = cornerRadius.toPx()
        onDrawWithContent {
          drawContent()
          if (state is ContextualAiUiState.Loading) {
            val w = size.width
            val h = size.height
            val startX = (shimmerOffset * 2f - 0.5f) * w
            val brush = Brush.linearGradient(
              colors = listOf(
                primaryColor.copy(alpha = 0.18f),
                primaryColor.copy(alpha = 0.92f),
                tertiaryColor.copy(alpha = 0.85f),
                primaryColor.copy(alpha = 0.18f),
              ),
              start = Offset(startX, 0f),
              end = Offset(startX + w * 0.65f, h),
            )
            drawRoundRect(
              brush = brush,
              cornerRadius = CornerRadius(radiusPx, radiusPx),
              style = Stroke(width = strokePx),
            )
          } else {
            drawRoundRect(
              color = primaryColor.copy(alpha = if (state is ContextualAiUiState.Error) 0.25f else 0.42f),
              cornerRadius = CornerRadius(radiusPx, radiusPx),
              style = Stroke(width = 1.dp.toPx()),
            )
          }
        }
      }
      .testTag("contextual_ai_response_card"),
  ) {
    when (state) {
      ContextualAiUiState.Idle -> Unit
      ContextualAiUiState.Loading -> {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Rounded.AutoAwesome,
              contentDescription = null,
              tint = primaryColor,
              modifier = Modifier
                .size(20.dp)
                .graphicsLayer {
                  scaleX = sparkleScale
                  scaleY = sparkleScale
                  rotationZ = sparkleRotation
                },
            )
            Spacer(Modifier.width(10.dp))
            Text(
              text = "Preparando respuesta…",
              style = MaterialTheme.typography.labelLarge,
              color = primaryColor,
            )
          }
          LinearWavyProgressIndicator(
            modifier = Modifier
              .fillMaxWidth()
              .height(6.dp),
            color = primaryColor,
            trackColor = primaryColor.copy(alpha = 0.18f),
          )
        }
      }
      is ContextualAiUiState.Success -> {
        val words = remember(state.text) { state.text.split(Regex("\\s+")).filter { it.isNotBlank() } }
        val shouldStreamWords = animationsEnabled && !state.fromCache && words.size > 1
        var visibleWordCount by remember(state.text, state.fromCache, animationsEnabled) {
          mutableIntStateOf(if (shouldStreamWords) 1 else words.size)
        }
        val textFade = remember(state.text, state.fromCache) {
          Animatable(if (animationsEnabled) (if (state.fromCache) 0.35f else 0.7f) else 1f)
        }

        LaunchedEffect(state.text, state.fromCache, animationsEnabled) {
          if (!animationsEnabled) {
            visibleWordCount = words.size
            textFade.snapTo(1f)
            return@LaunchedEffect
          }
          if (state.fromCache) {
            visibleWordCount = words.size
            textFade.animateTo(1f, tween(durationMillis = 180))
          } else {
            textFade.animateTo(1f, tween(durationMillis = 200))
            if (words.size > 1) {
              val perWordDelayMs = (1500L / words.size).coerceIn(10L, 25L)
              for (count in 2..words.size) {
                delay(perWordDelayMs)
                visibleWordCount = count
              }
            }
          }
        }

        val displayedText = if (visibleWordCount >= words.size) {
          state.text
        } else {
          words.take(visibleWordCount).joinToString(" ")
        }

        LaunchedEffect(state.text) {
          Log.d("ClimaAiDiag", "EC1 displayed full text length=${state.text.length}")
        }

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
          verticalAlignment = Alignment.Top,
        ) {
          Icon(
            imageVector = Icons.Rounded.AutoAwesome,
            contentDescription = null,
            tint = primaryColor,
            modifier = Modifier
              .padding(top = 2.dp)
              .size(20.dp),
          )
          Spacer(Modifier.width(10.dp))
          Text(
            text = displayedText,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = tokens.onCardPrimary,
            softWrap = true,
            maxLines = Int.MAX_VALUE,
            modifier = Modifier
              .weight(1f)
              .graphicsLayer {
                val a = textFade.value
                alpha = a
                translationY = (1f - a) * 10f
              },
          )
        }
      }
      is ContextualAiUiState.Error -> {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Rounded.AutoAwesome,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.error,
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
              text = state.messageEs,
              style = MaterialTheme.typography.bodySmall,
              color = tokens.onCardPrimary,
            )
          }
          if (state.canRetry) {
            FilledTonalButton(
              onClick = onRetry,
              shape = RoundedCornerShape(18.dp),
              modifier = Modifier
                .sizeIn(minHeight = 48.dp)
                .testTag("contextual_ai_retry_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(Modifier.width(6.dp))
              Text("Reintentar")
            }
          }
        }
      }
    }
  }
}
