package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.TemperatureUnit
import com.example.model.UserProfile
import com.example.model.WeatherSnapshot
import com.example.model.WindUnit
import com.example.ui.components.ApparentTempInteractiveChart
import com.example.ui.components.ClimaMotion
import com.example.ui.components.ContextualAiResponseCard
import com.example.ui.components.ContextualAiUiState
import com.example.ui.components.HumidityInteractiveScale
import com.example.ui.components.PressureInteractiveScale
import com.example.ui.components.RainInteractiveChart
import com.example.ui.components.SunInteractivePanel
import com.example.ui.components.UvInteractiveChart
import com.example.ui.components.VisibilityInteractiveScale
import com.example.ui.components.WidgetHeroScene
import com.example.ui.components.WindInteractiveChart
import com.example.ui.components.widgetPaletteFor
import com.example.ui.theme.OutfitFontFamily
import com.example.util.UnitFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Full-screen per-widget interactive view (B2 + B3 + B4):
 * - Collapsing parallax hero scene (pauses heavy animation automatically when collapsed, paused,
 *   exiting, or before the expand transition completes).
 * - Interactive 24 h scrubber chart OR honest current-data scale (no fake hourly series).
 * - Shared AI section using the exact same ContextualAiStore state as the bottom sheet, hidden
 *   completely without leaving gaps when no API key is configured.
 * - Staggered section reveal driven by [expandProgress] (enter ~40ms offset, exit reversed).
 */
@Composable
fun WidgetFullScreenView(
  type: WeatherWidgetType,
  weather: WeatherSnapshot,
  profile: UserProfile,
  tempUnit: TemperatureUnit,
  windUnit: WindUnit,
  hasApiKey: Boolean,
  aiState: ContextualAiUiState,
  onAskAi: () -> Unit,
  animationsEnabled: Boolean,
  isResumed: Boolean,
  expandProgress: Float,
  isExiting: Boolean,
  onCloseToSheet: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = remember(type) { widgetPaletteFor(type.name) }
  val scrollState = rememberScrollState()
  val density = LocalDensity.current
  val haptics = LocalHapticFeedback.current

  val collapsePx = with(density) { 210.dp.toPx() }
  val collapseFraction by remember {
    derivedStateOf { (scrollState.value / collapsePx).coerceIn(0f, 1f) }
  }

  // Interactive focus state shared between charts and hero scenes
  var focusedHourIdx by remember(type, weather.fetchedAtMillis) {
    val currentIdx = weather.hourly24.indexOfFirst { it.isCurrentHour }.takeIf { it >= 0 } ?: 0
    mutableIntStateOf(currentIdx)
  }
  var scrubSunMinutes by remember(weather.currentMinutes) {
    mutableIntStateOf(weather.currentMinutes)
  }

  // Strict gate: heavy animation runs ONLY after transition completes, not exiting, not collapsed,
  // app resumed, and system animations enabled.
  val runHeavyScene = animationsEnabled &&
    isResumed &&
    !isExiting &&
    expandProgress >= 0.94f &&
    collapseFraction < 0.88f

  val primaryValue = when (type) {
    WeatherWidgetType.RAIN -> UnitFormatter.formatRainProb(weather.rainProbCurrent)
    WeatherWidgetType.WIND -> UnitFormatter.formatWind(weather.windSpeedKmh, windUnit)
    WeatherWidgetType.UV -> UnitFormatter.formatUv(weather.uvIndex)
    WeatherWidgetType.HUMIDITY -> UnitFormatter.formatHumidity(weather.humidityPercent)
    WeatherWidgetType.PRESSURE -> UnitFormatter.formatPressure(weather.pressureHpa)
    WeatherWidgetType.VISIBILITY -> UnitFormatter.formatVisibility(weather.visibilityKm, windUnit)
    WeatherWidgetType.APPARENT_TEMP -> UnitFormatter.formatTemp(weather.apparentTempC + profile.personalThermalOffsetC, tempUnit)
    WeatherWidgetType.SUN -> if (weather.currentMinutes in weather.sunriseMinutes..weather.sunsetMinutes) {
      val rem = (weather.sunsetMinutes - weather.currentMinutes).coerceAtLeast(0)
      "${rem / 60} h ${rem % 60} min"
    } else {
      "${weather.sunriseLabel} · ${weather.sunsetLabel}"
    }
  }

  val statusSummary = when (type) {
    WeatherWidgetType.RAIN -> "${UnitFormatter.formatRainMm(weather.rainMmCurrent)} actuales · ${if (weather.rainProbCurrent == 0 && weather.rainMmCurrent <= 0.0) "Sin lluvia prevista ahora" else "Revisa la ventana de lluvia"}"
    WeatherWidgetType.WIND -> "Ráfagas ${UnitFormatter.formatWind(weather.windGustsKmh, windUnit)} desde ${UnitFormatter.formatWindDirectionEs(weather.windDirectionDeg)}"
    WeatherWidgetType.UV -> "${UnitFormatter.formatUvCategoryEs(weather.uvIndex)} · Máximo hoy ${UnitFormatter.formatUv(weather.daily10.firstOrNull()?.uvIndexMax ?: weather.uvIndex)}"
    WeatherWidgetType.HUMIDITY -> when {
      weather.humidityPercent >= 70 -> "Ambiente húmedo · sensación más intensa"
      weather.humidityPercent <= 35 -> "Ambiente seco · cuida hidratación"
      else -> "Rango confortable para salir"
    }
    WeatherWidgetType.PRESSURE -> when {
      weather.pressureHpa >= 1016.0 -> "Estable / alta · cielo más estable"
      weather.pressureHpa < 1005.0 -> "Baja · mayor probabilidad de nubosidad"
      else -> "Moderada · transición atmosférica"
    }
    WeatherWidgetType.VISIBILITY -> if (weather.visibilityKm >= 10.0) "Cielo claro y amplio alcance" else "Visibilidad reducida · toma precaución"
    WeatherWidgetType.APPARENT_TEMP -> "Sensación térmica real: ${UnitFormatter.formatTempWithUnit(weather.apparentTempC, tempUnit)} · Tu sensación personal ajustada: ${UnitFormatter.formatTempWithUnit(weather.apparentTempC + profile.personalThermalOffsetC, tempUnit)} (ajuste ${if (profile.personalThermalOffsetC >= 0) "+" else ""}${profile.personalThermalOffsetC} °C)"
    WeatherWidgetType.SUN -> if (weather.currentMinutes in weather.sunriseMinutes..weather.sunsetMinutes) {
      "Luz diurna restante · Atardecer a las ${weather.sunsetLabel}"
    } else {
      "Horario nocturno · Amanecer a las ${weather.sunriseLabel}"
    }
  }

  // Helper computing staggered section alpha & translationY for both entry and reversed exit
  fun sectionAlpha(index: Int): Float {
    val start = (index * 0.08f).coerceAtMost(0.45f)
    return ((expandProgress - start) / (1f - start)).coerceIn(0f, 1f)
  }

  fun sectionTranslationY(index: Int): Float {
    val a = sectionAlpha(index)
    return (1f - a) * (if (isExiting) 22f else 36f)
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(palette.deepBg)
      .testTag("widget_fullscreen_${type.name.lowercase()}"),
  ) {
    // Scrollable detail content with collapsing parallax hero
    Column(
      modifier = Modifier
        .fillMaxSize()
        .verticalScroll(scrollState)
        .navigationBarsPadding()
        .padding(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      // Flexible Hero Illustration Area (swipe down when at top returns to bottom sheet)
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(276.dp)
          .statusBarsPadding()
          .pointerInput(scrollState.value == 0) {
            if (scrollState.value == 0) {
              var dragAccum = 0f
              detectVerticalDragGestures(
                onVerticalDrag = { _, dragAmount ->
                  if (dragAmount > 0f) {
                    dragAccum += dragAmount
                    if (dragAccum > 130f) {
                      dragAccum = 0f
                      haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                      onCloseToSheet()
                    }
                  }
                },
                onDragEnd = { dragAccum = 0f },
                onDragCancel = { dragAccum = 0f },
              )
            }
          }
          .graphicsLayer {
            translationY = scrollState.value * 0.36f
            alpha = (1f - collapseFraction * 0.90f).coerceIn(0f, 1f)
            val s = 1f - collapseFraction * 0.14f
            scaleX = s
            scaleY = s
          },
      ) {
        WidgetHeroScene(
          type = type,
          weather = weather,
          profile = profile,
          entryProgress = expandProgress.coerceIn(0f, 1.04f),
          isAnimating = runHeavyScene,
          focusedHourIndex = if (type in listOf(
              WeatherWidgetType.WIND,
              WeatherWidgetType.UV,
              WeatherWidgetType.RAIN,
              WeatherWidgetType.APPARENT_TEMP,
            )
          ) {
            focusedHourIdx
          } else {
            null
          },
          scrubSunMinutes = if (type == WeatherWidgetType.SUN) scrubSunMinutes else null,
          modifier = Modifier.fillMaxSize(),
        )
      }

      // Header: Title, big Outfit value, local status summary (no AI)
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 24.dp)
          .graphicsLayer {
            alpha = sectionAlpha(0)
            translationY = sectionTranslationY(0)
          },
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          text = type.titleEs,
          style = MaterialTheme.typography.titleMedium,
          color = palette.accent,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = primaryValue,
          fontFamily = OutfitFontFamily,
          fontWeight = FontWeight.Bold,
          fontSize = 44.sp,
          color = Color.White,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = statusSummary,
          style = MaterialTheme.typography.bodyMedium,
          color = Color.White.copy(alpha = 0.78f),
        )
      }

      // Interactive Chart OR Honest Current-Data Scale
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp)
          .graphicsLayer {
            alpha = sectionAlpha(1)
            translationY = sectionTranslationY(1)
          },
      ) {
        when (type) {
          WeatherWidgetType.WIND -> WindInteractiveChart(
            hourly24 = weather.hourly24,
            windUnit = windUnit,
            palette = palette,
            selectedIndex = focusedHourIdx,
            onSelectIndex = { focusedHourIdx = it },
          )
          WeatherWidgetType.UV -> UvInteractiveChart(
            hourly24 = weather.hourly24,
            palette = palette,
            selectedIndex = focusedHourIdx,
            onSelectIndex = { focusedHourIdx = it },
          )
          WeatherWidgetType.RAIN -> RainInteractiveChart(
            hourly24 = weather.hourly24,
            palette = palette,
            selectedIndex = focusedHourIdx,
            onSelectIndex = { focusedHourIdx = it },
          )
          WeatherWidgetType.APPARENT_TEMP -> ApparentTempInteractiveChart(
            hourly24 = weather.hourly24,
            personalOffsetC = profile.personalThermalOffsetC,
            tempUnit = tempUnit,
            palette = palette,
            selectedIndex = focusedHourIdx,
            onSelectIndex = { focusedHourIdx = it },
          )
          WeatherWidgetType.HUMIDITY -> HumidityInteractiveScale(
            currentHumidity = weather.humidityPercent,
            palette = palette,
          )
          WeatherWidgetType.PRESSURE -> PressureInteractiveScale(
            currentPressureHpa = weather.pressureHpa,
            palette = palette,
          )
          WeatherWidgetType.VISIBILITY -> VisibilityInteractiveScale(
            currentVisibilityKm = weather.visibilityKm,
            windUnit = windUnit,
            palette = palette,
          )
          WeatherWidgetType.SUN -> SunInteractivePanel(
            weather = weather,
            palette = palette,
            scrubMinutes = scrubSunMinutes,
            onScrubMinutesChange = { scrubSunMinutes = it },
          )
        }
      }

      // Quick local summary chips (press-scale spring expressive cards)
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp)
          .graphicsLayer {
            alpha = sectionAlpha(2)
            translationY = sectionTranslationY(2)
          },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        val metrics = buildQuickMetrics(type, weather, profile, tempUnit, windUnit)
        metrics.forEach { (label, value) ->
          ExpressiveMetricTile(
            label = label,
            value = value,
            accent = palette.accent,
            surfaceColor = palette.elevatedSurface,
            animationsEnabled = animationsEnabled,
            modifier = Modifier.weight(1f),
          )
        }
      }

      // Shared AI section: ONLY shown when API key is configured (zero empty gap without key!)
      if (hasApiKey) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .graphicsLayer {
              alpha = sectionAlpha(3)
              translationY = sectionTranslationY(3)
            },
        ) {
          if (aiState is ContextualAiUiState.Idle) {
            FilledTonalButton(
              onClick = onAskAi,
              shape = RoundedCornerShape(24.dp),
              modifier = Modifier
                .fillMaxWidth()
                .sizeIn(minHeight = 52.dp)
                .testTag("widget_fullscreen_ask_ai_button"),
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
              isVisible = expandProgress > 0.5f && !isExiting,
              onRetry = onAskAi,
            )
          }
        }
      }
    }

    // Sticky collapsing top bar with safe status bar scrim and collapse button
    Box(
      modifier = Modifier
        .align(Alignment.TopCenter)
        .fillMaxWidth()
        .background(
          Brush.verticalGradient(
            0.0f to palette.deepBg.copy(alpha = 0.72f + 0.28f * collapseFraction),
            0.75f to palette.deepBg.copy(alpha = 0.45f * collapseFraction),
            1.0f to Color.Transparent,
          ),
        )
        .statusBarsPadding()
        .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(
          modifier = Modifier
            .padding(start = 8.dp)
            .graphicsLayer {
              alpha = ((collapseFraction - 0.35f) / 0.45f).coerceIn(0f, 1f)
              translationY = (1f - collapseFraction) * 10f
            },
        ) {
          Text(
            text = type.titleEs,
            style = MaterialTheme.typography.titleSmall,
            color = palette.accent,
            maxLines = 1,
          )
          Text(
            text = primaryValue,
            fontFamily = OutfitFontFamily,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
            maxLines = 1,
          )
        }

        IconButton(
          onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onCloseToSheet()
          },
          modifier = Modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .testTag("widget_fullscreen_close"),
        ) {
          Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color.White.copy(alpha = 0.12f),
            modifier = Modifier.size(38.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Rounded.CloseFullscreen,
                contentDescription = "Volver a la hoja del widget",
                tint = Color.White,
                modifier = Modifier.size(20.dp),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ExpressiveMetricTile(
  label: String,
  value: String,
  accent: Color,
  surfaceColor: Color,
  animationsEnabled: Boolean,
  modifier: Modifier = Modifier,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isPressed by interactionSource.collectIsPressedAsState()
  val scale by animateFloatAsState(
    targetValue = if (isPressed && animationsEnabled) 0.95f else 1f,
    animationSpec = ClimaMotion.spatialSpring(dampingRatio = 0.65f, stiffness = 480f),
    label = "metricTileScale",
  )
  Surface(
    onClick = {},
    interactionSource = interactionSource,
    shape = RoundedCornerShape(22.dp),
    color = surfaceColor,
    modifier = modifier.graphicsLayer {
      scaleX = scale
      scaleY = scale
    },
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = Color.White.copy(alpha = 0.64f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = value,
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.Bold,
        style = MaterialTheme.typography.titleMedium,
        color = accent,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

private fun buildQuickMetrics(
  type: WeatherWidgetType,
  weather: WeatherSnapshot,
  profile: UserProfile,
  tempUnit: TemperatureUnit,
  windUnit: WindUnit,
): List<Pair<String, String>> = when (type) {
  WeatherWidgetType.WIND -> listOf(
    "Ráfagas" to UnitFormatter.formatWind(weather.windGustsKmh, windUnit),
    "Dirección" to "${UnitFormatter.formatWindDirectionEs(weather.windDirectionDeg)} · ${weather.windDirectionDeg}°",
  )
  WeatherWidgetType.UV -> listOf(
    "Nivel actual" to UnitFormatter.formatUvCategoryEs(weather.uvIndex),
    "Pico hoy" to UnitFormatter.formatUv(weather.daily10.firstOrNull()?.uvIndexMax ?: weather.uvIndex),
  )
  WeatherWidgetType.RAIN -> listOf(
    "Lluvia ahora" to UnitFormatter.formatRainMm(weather.rainMmCurrent),
    "Máx. 24 h" to UnitFormatter.formatRainProb(weather.hourly24.take(24).maxOfOrNull { it.rainProbability } ?: weather.rainProbCurrent),
  )
  WeatherWidgetType.HUMIDITY -> listOf(
    "Humedad" to UnitFormatter.formatHumidity(weather.humidityPercent),
    "Estado" to when {
      weather.humidityPercent >= 70 -> "Húmedo"
      weather.humidityPercent <= 35 -> "Seco"
      else -> "Confortable"
    },
  )
  WeatherWidgetType.PRESSURE -> listOf(
    "Presión" to UnitFormatter.formatPressure(weather.pressureHpa),
    "Banda" to when {
      weather.pressureHpa >= 1016.0 -> "Estable / alta"
      weather.pressureHpa < 1005.0 -> "Baja"
      else -> "Moderada"
    },
  )
  WeatherWidgetType.VISIBILITY -> listOf(
    "Alcance" to UnitFormatter.formatVisibility(weather.visibilityKm, windUnit),
    "Condición" to if (weather.visibilityKm >= 10.0) "Claro" else "Reducida",
  )
  WeatherWidgetType.APPARENT_TEMP -> listOf(
    "Temp. real" to UnitFormatter.formatTempWithUnit(weather.currentTempC, tempUnit),
    "Ajuste personal" to "${if (profile.personalThermalOffsetC >= 0) "+" else ""}${profile.personalThermalOffsetC} °C",
  )
  WeatherWidgetType.SUN -> listOf(
    "Amanecer" to weather.sunriseLabel,
    "Atardecer" to weather.sunsetLabel,
  )
}
