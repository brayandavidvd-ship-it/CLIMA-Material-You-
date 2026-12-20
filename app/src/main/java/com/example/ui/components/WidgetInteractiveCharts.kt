package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.DailyForecastItem
import com.example.model.HourlyForecastItem
import com.example.model.TemperatureUnit
import com.example.model.WeatherSnapshot
import com.example.model.WindUnit
import com.example.ui.theme.OutfitFontFamily
import com.example.util.UnitFormatter
import java.util.Locale
import kotlin.math.roundToInt

@Composable
private fun ScrubberHeader(
  title: String,
  hint: String,
  primaryReadout: String,
  secondaryReadout: String,
  accentColor: Color,
) {
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = Color.White,
        fontWeight = FontWeight.SemiBold,
      )
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.TouchApp,
          contentDescription = null,
          tint = Color.White.copy(alpha = 0.56f),
          modifier = Modifier.size(14.dp),
        )
        Text(
          text = hint,
          style = MaterialTheme.typography.labelSmall,
          color = Color.White.copy(alpha = 0.62f),
        )
      }
    }
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.Bottom,
    ) {
      Text(
        text = primaryReadout,
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.Bold,
        style = MaterialTheme.typography.headlineSmall,
        color = accentColor,
      )
      Text(
        text = secondaryReadout,
        style = MaterialTheme.typography.labelMedium,
        color = Color.White.copy(alpha = 0.72f),
      )
    }
  }
}

@Composable
private fun HourLabelsRow(hours: List<HourlyForecastItem>, selectedIndex: Int) {
  if (hours.isEmpty()) return
  val indices = listOf(0, hours.size / 4, hours.size / 2, (hours.size * 3) / 4, hours.lastIndex).distinct()
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    indices.forEach { idx ->
      val isNearSelected = kotlin.math.abs(idx - selectedIndex) <= 1
      Text(
        text = hours[idx].hourLabel,
        style = MaterialTheme.typography.labelSmall,
        color = if (isNearSelected) Color.White else Color.White.copy(alpha = 0.54f),
        fontWeight = if (isNearSelected) FontWeight.SemiBold else FontWeight.Normal,
      )
    }
  }
}

private fun indexFromX(x: Float, width: Float, count: Int): Int {
  if (count <= 1 || width <= 0f) return 0
  val pad = 16f
  val usable = (width - pad * 2f).coerceAtLeast(1f)
  val frac = ((x - pad) / usable).coerceIn(0f, 1f)
  return (frac * (count - 1)).roundToInt().coerceIn(0, count - 1)
}

@Composable
fun WindInteractiveChart(
  hourly24: List<HourlyForecastItem>,
  windUnit: WindUnit,
  palette: WidgetVisualPalette,
  selectedIndex: Int,
  onSelectIndex: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val haptics = LocalHapticFeedback.current
  val items = hourly24.take(24)
  if (items.isEmpty()) return
  val safeIdx = selectedIndex.coerceIn(0, items.lastIndex)
  val focused = items[safeIdx]
  val maxSpeed = remember(items) {
    items.maxOf { maxOf(it.windSpeedKmh, it.windGustsKmh) }.coerceAtLeast(10.0) * 1.15
  }

  Surface(
    shape = RoundedCornerShape(28.dp),
    color = palette.elevatedSurface,
    modifier = modifier.fillMaxWidth().testTag("widget_chart_wind"),
  ) {
    Column(
      modifier = Modifier.padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      ScrubberHeader(
        title = "Próximas 24 horas",
        hint = "Desliza",
        primaryReadout = "${focused.hourLabel} · ${UnitFormatter.formatWind(focused.windSpeedKmh, windUnit)}",
        secondaryReadout = "Ráfagas ${UnitFormatter.formatWind(focused.windGustsKmh, windUnit)} · ${UnitFormatter.formatWindDirectionEs(focused.windDirectionDeg)}",
        accentColor = palette.accent,
      )

      Canvas(
        modifier = Modifier
          .fillMaxWidth()
          .height(148.dp)
          .pointerInput(items.size) {
            detectTapGestures { offset ->
              val next = indexFromX(offset.x, size.width.toFloat(), items.size)
              if (next != safeIdx) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSelectIndex(next)
              }
            }
          }
          .pointerInput(items.size) {
            detectHorizontalDragGestures { change, _ ->
              change.consume()
              val next = indexFromX(change.position.x, size.width.toFloat(), items.size)
              if (next != safeIdx) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSelectIndex(next)
              }
            }
          },
      ) {
        val padX = 16f
        val padY = 18f
        val chartW = (size.width - padX * 2f).coerceAtLeast(1f)
        val chartH = (size.height - padY * 2f).coerceAtLeast(1f)
        val stepX = if (items.size > 1) chartW / (items.size - 1) else chartW

        val windPath = Path()
        val areaPath = Path()
        val gustPath = Path()
        items.forEachIndexed { idx, h ->
          val x = padX + idx * stepX
          val yWind = padY + chartH * (1f - (h.windSpeedKmh / maxSpeed).toFloat().coerceIn(0f, 1f))
          val yGust = padY + chartH * (1f - (h.windGustsKmh / maxSpeed).toFloat().coerceIn(0f, 1f))
          if (idx == 0) {
            windPath.moveTo(x, yWind)
            gustPath.moveTo(x, yGust)
            areaPath.moveTo(x, padY + chartH)
            areaPath.lineTo(x, yWind)
          } else {
            windPath.lineTo(x, yWind)
            gustPath.lineTo(x, yGust)
            areaPath.lineTo(x, yWind)
          }
        }
        areaPath.lineTo(padX + (items.size - 1) * stepX, padY + chartH)
        areaPath.close()

        // Horizontal reference lines
        for (g in 0..2) {
          val gy = padY + chartH * (g / 2f)
          drawLine(
            color = Color.White.copy(alpha = 0.08f),
            start = Offset(padX, gy),
            end = Offset(padX + chartW, gy),
            strokeWidth = 2f,
          )
        }
        drawPath(
          path = areaPath,
          brush = Brush.verticalGradient(
            colors = listOf(palette.accent.copy(alpha = 0.34f), Color.Transparent),
            startY = padY,
            endY = padY + chartH,
          ),
        )
        drawPath(
          path = gustPath,
          color = palette.secondaryAccent.copy(alpha = 0.65f),
          style = Stroke(
            width = 4f,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
          ),
        )
        drawPath(
          path = windPath,
          color = palette.accent,
          style = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )

        val sx = padX + safeIdx * stepX
        val syWind = padY + chartH * (1f - (focused.windSpeedKmh / maxSpeed).toFloat().coerceIn(0f, 1f))
        val syGust = padY + chartH * (1f - (focused.windGustsKmh / maxSpeed).toFloat().coerceIn(0f, 1f))
        drawLine(
          color = Color.White.copy(alpha = 0.38f),
          start = Offset(sx, padY),
          end = Offset(sx, padY + chartH),
          strokeWidth = 2.5f,
        )
        drawCircle(color = palette.secondaryAccent, radius = 6.5f, center = Offset(sx, syGust))
        drawCircle(color = palette.accent.copy(alpha = 0.32f), radius = 15f, center = Offset(sx, syWind))
        drawCircle(color = Color.White, radius = 7.5f, center = Offset(sx, syWind))
      }

      HourLabelsRow(items, safeIdx)
      Row(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        LegendDot(color = palette.accent, label = "Viento sostenido")
        LegendDot(color = palette.secondaryAccent, label = "Ráfagas (línea punteada)")
      }
    }
  }
}

@Composable
fun UvInteractiveChart(
  hourly24: List<HourlyForecastItem>,
  palette: WidgetVisualPalette,
  selectedIndex: Int,
  onSelectIndex: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val haptics = LocalHapticFeedback.current
  val items = hourly24.take(24)
  if (items.isEmpty()) return
  val safeIdx = selectedIndex.coerceIn(0, items.lastIndex)
  val focused = items[safeIdx]
  val maxUv = remember(items) { items.maxOf { it.uvIndex }.coerceAtLeast(6.0) * 1.15 }
  val peakIdx = remember(items) { items.indices.maxByOrNull { items[it].uvIndex } ?: 0 }

  Surface(
    shape = RoundedCornerShape(28.dp),
    color = palette.elevatedSurface,
    modifier = modifier.fillMaxWidth().testTag("widget_chart_uv"),
  ) {
    Column(
      modifier = Modifier.padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      ScrubberHeader(
        title = "Curva UV de 24 horas",
        hint = "Desliza",
        primaryReadout = "${focused.hourLabel} · UV ${String.format(Locale.US, "%.1f", focused.uvIndex)}",
        secondaryReadout = "${UnitFormatter.formatUvCategoryEs(focused.uvIndex)} · Pico ${items[peakIdx].hourLabel}",
        accentColor = uvColorFor(focused.uvIndex),
      )

      Canvas(
        modifier = Modifier
          .fillMaxWidth()
          .height(148.dp)
          .pointerInput(items.size) {
            detectTapGestures { offset ->
              val next = indexFromX(offset.x, size.width.toFloat(), items.size)
              if (next != safeIdx) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSelectIndex(next)
              }
            }
          }
          .pointerInput(items.size) {
            detectHorizontalDragGestures { change, _ ->
              change.consume()
              val next = indexFromX(change.position.x, size.width.toFloat(), items.size)
              if (next != safeIdx) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSelectIndex(next)
              }
            }
          },
      ) {
        val padX = 16f
        val padY = 18f
        val chartW = (size.width - padX * 2f).coerceAtLeast(1f)
        val chartH = (size.height - padY * 2f).coerceAtLeast(1f)
        val stepX = if (items.size > 1) chartW / (items.size - 1) else chartW

        val path = Path()
        val area = Path()
        items.forEachIndexed { idx, h ->
          val x = padX + idx * stepX
          val y = padY + chartH * (1f - (h.uvIndex / maxUv).toFloat().coerceIn(0f, 1f))
          if (idx == 0) {
            path.moveTo(x, y)
            area.moveTo(x, padY + chartH)
            area.lineTo(x, y)
          } else {
            path.lineTo(x, y)
            area.lineTo(x, y)
          }
        }
        area.lineTo(padX + (items.size - 1) * stepX, padY + chartH)
        area.close()

        drawPath(
          path = area,
          brush = Brush.verticalGradient(
            colors = listOf(Color(0xFFFFCA28).copy(alpha = 0.36f), Color.Transparent),
            startY = padY,
            endY = padY + chartH,
          ),
        )
        drawPath(
          path = path,
          brush = Brush.horizontalGradient(
            colors = listOf(
              Color(0xFF66BB6A),
              Color(0xFFFFCA28),
              Color(0xFFFF9800),
              Color(0xFFEF5350),
              Color(0xFF66BB6A),
            ),
          ),
          style = Stroke(width = 6.5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )

        // Peak marker
        val px = padX + peakIdx * stepX
        val py = padY + chartH * (1f - (items[peakIdx].uvIndex / maxUv).toFloat().coerceIn(0f, 1f))
        drawCircle(color = uvColorFor(items[peakIdx].uvIndex).copy(alpha = 0.35f), radius = 12f, center = Offset(px, py))
        drawCircle(color = uvColorFor(items[peakIdx].uvIndex), radius = 5.5f, center = Offset(px, py))

        // Active scrubber
        val sx = padX + safeIdx * stepX
        val sy = padY + chartH * (1f - (focused.uvIndex / maxUv).toFloat().coerceIn(0f, 1f))
        val activeColor = uvColorFor(focused.uvIndex)
        drawLine(
          color = Color.White.copy(alpha = 0.4f),
          start = Offset(sx, padY),
          end = Offset(sx, padY + chartH),
          strokeWidth = 2.5f,
        )
        drawCircle(color = activeColor.copy(alpha = 0.35f), radius = 16f, center = Offset(sx, sy))
        drawCircle(color = Color.White, radius = 8f, center = Offset(sx, sy))
      }

      HourLabelsRow(items, safeIdx)
    }
  }
}

@Composable
fun RainInteractiveChart(
  hourly24: List<HourlyForecastItem>,
  palette: WidgetVisualPalette,
  selectedIndex: Int,
  onSelectIndex: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val haptics = LocalHapticFeedback.current
  val items = hourly24.take(24)
  if (items.isEmpty()) return
  val safeIdx = selectedIndex.coerceIn(0, items.lastIndex)
  val focused = items[safeIdx]

  Surface(
    shape = RoundedCornerShape(28.dp),
    color = palette.elevatedSurface,
    modifier = modifier.fillMaxWidth().testTag("widget_chart_rain"),
  ) {
    Column(
      modifier = Modifier.padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      ScrubberHeader(
        title = "Probabilidad y lluvia (24 h)",
        hint = "Desliza",
        primaryReadout = "${focused.hourLabel} · ${focused.rainProbability}%",
        secondaryReadout = String.format(Locale.US, "%.1f mm estimados", focused.rainMm),
        accentColor = palette.accent,
      )

      Canvas(
        modifier = Modifier
          .fillMaxWidth()
          .height(148.dp)
          .pointerInput(items.size) {
            detectTapGestures { offset ->
              val next = indexFromX(offset.x, size.width.toFloat(), items.size)
              if (next != safeIdx) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSelectIndex(next)
              }
            }
          }
          .pointerInput(items.size) {
            detectHorizontalDragGestures { change, _ ->
              change.consume()
              val next = indexFromX(change.position.x, size.width.toFloat(), items.size)
              if (next != safeIdx) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSelectIndex(next)
              }
            }
          },
      ) {
        val padX = 12f
        val padY = 14f
        val chartW = (size.width - padX * 2f).coerceAtLeast(1f)
        val chartH = (size.height - padY * 2f).coerceAtLeast(1f)
        val slotW = chartW / items.size.coerceAtLeast(1)
        val barW = (slotW * 0.62f).coerceAtLeast(4f)

        items.forEachIndexed { idx, h ->
          val frac = (h.rainProbability / 100f).coerceIn(0f, 1f)
          val barH = (chartH * frac).coerceAtLeast(6f)
          val x = padX + idx * slotW + (slotW - barW) / 2f
          val y = padY + chartH - barH
          val isSelected = idx == safeIdx
          val color = when {
            isSelected -> Color.White
            h.rainProbability >= 40 -> palette.accent
            h.rainProbability > 0 -> palette.accent.copy(alpha = 0.50f)
            else -> Color.White.copy(alpha = 0.14f)
          }
          drawRoundRect(
            color = color,
            topLeft = Offset(x, y),
            size = Size(barW, barH),
            cornerRadius = CornerRadius(barW / 2f, barW / 2f),
          )
        }
      }

      HourLabelsRow(items, safeIdx)
    }
  }
}

@Composable
fun ApparentTempInteractiveChart(
  hourly24: List<HourlyForecastItem>,
  personalOffsetC: Int,
  tempUnit: TemperatureUnit,
  palette: WidgetVisualPalette,
  selectedIndex: Int,
  onSelectIndex: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val haptics = LocalHapticFeedback.current
  val items = hourly24.take(24)
  if (items.isEmpty()) return
  val safeIdx = selectedIndex.coerceIn(0, items.lastIndex)
  val focused = items[safeIdx]
  val personalFocused = focused.apparentTempC + personalOffsetC
  val (minT, maxT) = remember(items, personalOffsetC) {
    val allVals = items.flatMap { listOf(it.tempC, it.apparentTempC, it.apparentTempC + personalOffsetC) }
    ((allVals.minOrNull() ?: 0.0) - 2.0) to ((allVals.maxOrNull() ?: 25.0) + 2.0)
  }
  val span = (maxT - minT).coerceAtLeast(4.0)

  Surface(
    shape = RoundedCornerShape(28.dp),
    color = palette.elevatedSurface,
    modifier = modifier.fillMaxWidth().testTag("widget_chart_apparent_temp"),
  ) {
    Column(
      modifier = Modifier.padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      ScrubberHeader(
        title = "Real vs. sensación (24 h)",
        hint = "Desliza",
        primaryReadout = "${focused.hourLabel} · ${UnitFormatter.formatTemp(personalFocused, tempUnit)}",
        secondaryReadout = "Real ${UnitFormatter.formatTemp(focused.tempC, tempUnit)} · Sens. ${UnitFormatter.formatTemp(focused.apparentTempC, tempUnit)}",
        accentColor = palette.accent,
      )

      Canvas(
        modifier = Modifier
          .fillMaxWidth()
          .height(148.dp)
          .pointerInput(items.size) {
            detectTapGestures { offset ->
              val next = indexFromX(offset.x, size.width.toFloat(), items.size)
              if (next != safeIdx) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSelectIndex(next)
              }
            }
          }
          .pointerInput(items.size) {
            detectHorizontalDragGestures { change, _ ->
              change.consume()
              val next = indexFromX(change.position.x, size.width.toFloat(), items.size)
              if (next != safeIdx) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSelectIndex(next)
              }
            }
          },
      ) {
        val padX = 16f
        val padY = 18f
        val chartW = (size.width - padX * 2f).coerceAtLeast(1f)
        val chartH = (size.height - padY * 2f).coerceAtLeast(1f)
        val stepX = if (items.size > 1) chartW / (items.size - 1) else chartW

        val realPath = Path()
        val personalPath = Path()
        items.forEachIndexed { idx, h ->
          val x = padX + idx * stepX
          val yReal = padY + chartH * (1f - ((h.tempC - minT) / span).toFloat().coerceIn(0f, 1f))
          val yPers = padY + chartH * (1f - ((h.apparentTempC + personalOffsetC - minT) / span).toFloat().coerceIn(0f, 1f))
          if (idx == 0) {
            realPath.moveTo(x, yReal)
            personalPath.moveTo(x, yPers)
          } else {
            realPath.lineTo(x, yReal)
            personalPath.lineTo(x, yPers)
          }
        }
        drawPath(
          path = realPath,
          color = Color.White.copy(alpha = 0.50f),
          style = Stroke(
            width = 4f,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
          ),
        )
        drawPath(
          path = personalPath,
          color = palette.accent,
          style = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )

        val sx = padX + safeIdx * stepX
        val syPers = padY + chartH * (1f - ((personalFocused - minT) / span).toFloat().coerceIn(0f, 1f))
        drawLine(
          color = Color.White.copy(alpha = 0.36f),
          start = Offset(sx, padY),
          end = Offset(sx, padY + chartH),
          strokeWidth = 2.5f,
        )
        drawCircle(color = palette.accent.copy(alpha = 0.35f), radius = 15f, center = Offset(sx, syPers))
        drawCircle(color = Color.White, radius = 7.5f, center = Offset(sx, syPers))
      }

      HourLabelsRow(items, safeIdx)
      Row(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        LegendDot(color = palette.accent, label = "Tu sensación ajustada")
        LegendDot(color = Color.White.copy(alpha = 0.6f), label = "Temp. real")
      }
    }
  }
}

@Composable
fun HumidityInteractiveScale(
  currentHumidity: Int,
  palette: WidgetVisualPalette,
  modifier: Modifier = Modifier,
) {
  val haptics = LocalHapticFeedback.current
  var markerFrac by remember(currentHumidity) { mutableFloatStateOf((currentHumidity / 100f).coerceIn(0f, 1f)) }
  var lastTickBucket by remember { mutableIntStateOf(currentHumidity / 5) }
  val inspected = (markerFrac * 100f).roundToInt().coerceIn(0, 100)
  val bandLabel = when {
    inspected < 35 -> "Ambiente seco · hidrata piel y vías respiratorias"
    inspected < 70 -> "Rango confortable para la mayoría"
    else -> "Ambiente húmedo · el calor o frío se siente más intenso"
  }

  HonestScaleCard(
    title = "Escala de confort de humedad",
    note = "Solo lectura actual disponible (sin serie horaria guardada).",
    primaryReadout = "$inspected%",
    secondaryReadout = "Actual: $currentHumidity%",
    description = bandLabel,
    accent = palette.accent,
    elevatedSurface = palette.elevatedSurface,
    currentFrac = (currentHumidity / 100f).coerceIn(0f, 1f),
    markerFrac = markerFrac,
    onUpdateFrac = { f ->
      markerFrac = f
      val bucket = (f * 20f).roundToInt()
      if (bucket != lastTickBucket) {
        lastTickBucket = bucket
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
      }
    },
    bandColors = listOf(Color(0xFFFFB74D), Color(0xFF66BB6A), Color(0xFF38BDF8)),
    leftLabel = "0% Seco",
    midLabel = "50% Ideal",
    rightLabel = "100% Húmedo",
    testTag = "widget_scale_humidity",
    modifier = modifier,
  )
}

@Composable
fun PressureInteractiveScale(
  currentPressureHpa: Double,
  palette: WidgetVisualPalette,
  modifier: Modifier = Modifier,
) {
  val haptics = LocalHapticFeedback.current
  val currentFrac = ((currentPressureHpa - 980.0) / 60.0).toFloat().coerceIn(0f, 1f)
  var markerFrac by remember(currentPressureHpa) { mutableFloatStateOf(currentFrac) }
  var lastBucket by remember { mutableIntStateOf((currentFrac * 20f).roundToInt()) }
  val inspectedHpa = (980f + markerFrac * 60f).roundToInt()
  val bandLabel = when {
    inspectedHpa < 1005 -> "Baja presión · mayor probabilidad de nubosidad o lluvia"
    inspectedHpa < 1016 -> "Presión moderada · transición atmosférica normal"
    else -> "Alta / estable · suele acompañar cielo más estable"
  }

  HonestScaleCard(
    title = "Escala barométrica",
    note = "Solo lectura actual disponible (sin historial de variación 24 h).",
    primaryReadout = "$inspectedHpa hPa",
    secondaryReadout = "Actual: ${currentPressureHpa.roundToInt()} hPa",
    description = bandLabel,
    accent = palette.accent,
    elevatedSurface = palette.elevatedSurface,
    currentFrac = currentFrac,
    markerFrac = markerFrac,
    onUpdateFrac = { f ->
      markerFrac = f
      val bucket = (f * 20f).roundToInt()
      if (bucket != lastBucket) {
        lastBucket = bucket
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
      }
    },
    bandColors = listOf(Color(0xFFFF8A65), Color(0xFFC4B5FD), Color(0xFFAED581)),
    leftLabel = "980 Baja",
    midLabel = "1013 Estándar",
    rightLabel = "1040 Alta",
    testTag = "widget_scale_pressure",
    modifier = modifier,
  )
}

@Composable
fun VisibilityInteractiveScale(
  currentVisibilityKm: Double,
  windUnit: WindUnit,
  palette: WidgetVisualPalette,
  modifier: Modifier = Modifier,
) {
  val haptics = LocalHapticFeedback.current
  val maxKm = 24.0
  val currentFrac = (currentVisibilityKm / maxKm).toFloat().coerceIn(0f, 1f)
  var markerFrac by remember(currentVisibilityKm) { mutableFloatStateOf(currentFrac) }
  var lastBucket by remember { mutableIntStateOf((currentFrac * 16f).roundToInt()) }
  val inspectedKm = markerFrac * maxKm
  val bandLabel = when {
    inspectedKm < 2.0 -> "Neblina densa · extrema precaución al conducir"
    inspectedKm < 6.0 -> "Visibilidad reducida · enciende luces si sales"
    inspectedKm < 12.0 -> "Buena visibilidad para ciudad y carretera"
    else -> "Cielo claro con excelente alcance visual"
  }

  HonestScaleCard(
    title = "Escala de alcance visual",
    note = "Solo lectura actual disponible (sin serie horaria guardada).",
    primaryReadout = UnitFormatter.formatVisibility(inspectedKm, windUnit),
    secondaryReadout = "Actual: ${UnitFormatter.formatVisibility(currentVisibilityKm, windUnit)}",
    description = bandLabel,
    accent = palette.accent,
    elevatedSurface = palette.elevatedSurface,
    currentFrac = currentFrac,
    markerFrac = markerFrac,
    onUpdateFrac = { f ->
      markerFrac = f
      val bucket = (f * 16f).roundToInt()
      if (bucket != lastBucket) {
        lastBucket = bucket
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
      }
    },
    bandColors = listOf(Color(0xFF90A4AE), Color(0xFFFFCA28), Color(0xFFA5D6A7)),
    leftLabel = if (windUnit == WindUnit.MPH) "0 mi" else "0 km",
    midLabel = if (windUnit == WindUnit.MPH) "7.5 mi" else "12 km",
    rightLabel = if (windUnit == WindUnit.MPH) "15 mi" else "24 km",
    testTag = "widget_scale_visibility",
    modifier = modifier,
  )
}

@Composable
private fun HonestScaleCard(
  title: String,
  note: String,
  primaryReadout: String,
  secondaryReadout: String,
  description: String,
  accent: Color,
  elevatedSurface: Color,
  currentFrac: Float,
  markerFrac: Float,
  onUpdateFrac: (Float) -> Unit,
  bandColors: List<Color>,
  leftLabel: String,
  midLabel: String,
  rightLabel: String,
  testTag: String,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(28.dp),
    color = elevatedSurface,
    modifier = modifier.fillMaxWidth().testTag(testTag),
  ) {
    Column(
      modifier = Modifier.padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      ScrubberHeader(
        title = title,
        hint = "Explora",
        primaryReadout = primaryReadout,
        secondaryReadout = secondaryReadout,
        accentColor = accent,
      )
      Text(
        text = note,
        style = MaterialTheme.typography.labelSmall,
        color = Color.White.copy(alpha = 0.56f),
      )

      Canvas(
        modifier = Modifier
          .fillMaxWidth()
          .height(52.dp)
          .pointerInput(Unit) {
            detectTapGestures { offset ->
              onUpdateFrac(((offset.x - 14f) / (size.width - 28f).coerceAtLeast(1f)).coerceIn(0f, 1f))
            }
          }
          .pointerInput(Unit) {
            detectHorizontalDragGestures { change, _ ->
              change.consume()
              onUpdateFrac(((change.position.x - 14f) / (size.width - 28f).coerceAtLeast(1f)).coerceIn(0f, 1f))
            }
          },
      ) {
        val pad = 14f
        val barH = 14f
        val trackW = (size.width - pad * 2f).coerceAtLeast(1f)
        val cy = size.height / 2f
        drawRoundRect(
          brush = Brush.horizontalGradient(colors = bandColors, startX = pad, endX = pad + trackW),
          topLeft = Offset(pad, cy - barH / 2f),
          size = Size(trackW, barH),
          cornerRadius = CornerRadius(barH / 2f, barH / 2f),
        )
        // Actual reading anchor
        val curX = pad + currentFrac * trackW
        drawCircle(
          color = Color.White.copy(alpha = 0.85f),
          radius = 5.5f,
          center = Offset(curX, cy),
        )
        // Draggable inspection thumb
        val selX = pad + markerFrac * trackW
        drawCircle(color = accent.copy(alpha = 0.34f), radius = 19f, center = Offset(selX, cy))
        drawCircle(color = Color.White, radius = 11f, center = Offset(selX, cy))
        drawCircle(color = accent, radius = 5.5f, center = Offset(selX, cy))
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(leftLabel, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.56f))
        Text(midLabel, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.56f))
        Text(rightLabel, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.56f))
      }
      Text(
        text = description,
        style = MaterialTheme.typography.bodyMedium,
        color = Color.White.copy(alpha = 0.86f),
      )
    }
  }
}

@Composable
fun SunInteractivePanel(
  weather: WeatherSnapshot,
  palette: WidgetVisualPalette,
  scrubMinutes: Int,
  onScrubMinutesChange: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val haptics = LocalHapticFeedback.current
  val span = (weather.sunsetMinutes - weather.sunriseMinutes).coerceAtLeast(60)
  val frac = ((scrubMinutes - weather.sunriseMinutes).toFloat() / span.toFloat()).coerceIn(0f, 1f)
  var lastTick by remember { mutableIntStateOf((frac * 24f).roundToInt()) }
  val h = (scrubMinutes / 60).coerceIn(0, 23)
  val m = (scrubMinutes % 60).coerceIn(0, 59)
  val timeLabel = UnitFormatter.formatHourClock(h, m)
  val daylightHours = span / 60
  val daylightMins = span % 60

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Surface(
      shape = RoundedCornerShape(28.dp),
      color = palette.elevatedSurface,
      modifier = Modifier.fillMaxWidth().testTag("widget_scale_sun"),
    ) {
      Column(
        modifier = Modifier.padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        ScrubberHeader(
          title = "Recorrido solar del día",
          hint = "Desliza",
          primaryReadout = timeLabel,
          secondaryReadout = "Luz total: ${daylightHours} h ${daylightMins} min",
          accentColor = palette.accent,
        )
        Canvas(
          modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .pointerInput(weather.sunriseMinutes, weather.sunsetMinutes) {
              detectTapGestures { offset ->
                val f = ((offset.x - 14f) / (size.width - 28f).coerceAtLeast(1f)).coerceIn(0f, 1f)
                val targetMin = (weather.sunriseMinutes + f * span).roundToInt()
                onScrubMinutesChange(targetMin)
              }
            }
            .pointerInput(weather.sunriseMinutes, weather.sunsetMinutes) {
              detectHorizontalDragGestures { change, _ ->
                change.consume()
                val f = ((change.position.x - 14f) / (size.width - 28f).coerceAtLeast(1f)).coerceIn(0f, 1f)
                val bucket = (f * 24f).roundToInt()
                if (bucket != lastTick) {
                  lastTick = bucket
                  haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                onScrubMinutesChange((weather.sunriseMinutes + f * span).roundToInt())
              }
            },
        ) {
          val pad = 14f
          val trackW = (size.width - pad * 2f).coerceAtLeast(1f)
          val cy = size.height / 2f
          drawRoundRect(
            brush = Brush.horizontalGradient(
              colors = listOf(Color(0xFFFF9E64), Color(0xFFFFD54F), Color(0xFFFF7043)),
              startX = pad,
              endX = pad + trackW,
            ),
            topLeft = Offset(pad, cy - 6f),
            size = Size(trackW, 12f),
            cornerRadius = CornerRadius(6f, 6f),
          )
          val selX = pad + frac * trackW
          drawCircle(color = palette.accent.copy(alpha = 0.35f), radius = 19f, center = Offset(selX, cy))
          drawCircle(color = palette.accent, radius = 10f, center = Offset(selX, cy))
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text("Amanecer ${weather.sunriseLabel}", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.64f))
          Text("Atardecer ${weather.sunsetLabel}", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.64f))
        }
      }
    }

    // Real 10-day daylight duration strip parsed from DailyForecastItem sunrise/sunset ISO
    val dayDurations = remember(weather.daily10) {
      weather.daily10.take(7).mapNotNull { parseDaylightEntry(it) }
    }
    if (dayDurations.isNotEmpty()) {
      Surface(
        shape = RoundedCornerShape(24.dp),
        color = palette.elevatedSurface,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text(
            text = "Duración de la luz solar (próximos días)",
            style = MaterialTheme.typography.titleSmall,
            color = Color.White,
          )
          val minSpan = dayDurations.minOf { it.minutes }
          val maxSpan = dayDurations.maxOf { it.minutes }.coerceAtLeast(minSpan + 10)
          dayDurations.forEach { item ->
            val barFrac = (0.35f + 0.65f * ((item.minutes - minSpan).toFloat() / (maxSpan - minSpan).toFloat()))
              .coerceIn(0.3f, 1f)
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Text(
                text = item.label,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.78f),
                modifier = Modifier.width(56.dp),
              )
              Box(
                modifier = Modifier
                  .weight(1f)
                  .height(8.dp)
                  .background(Color.White.copy(alpha = 0.12f), RoundedCornerShape(4.dp)),
              ) {
                Box(
                  modifier = Modifier
                    .fillMaxWidth(barFrac)
                    .height(8.dp)
                    .background(palette.accent.copy(alpha = 0.85f), RoundedCornerShape(4.dp)),
                )
              }
              Text(
                text = "${item.minutes / 60}h ${item.minutes % 60}m",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.72f),
              )
            }
          }
        }
      }
    }
  }
}

private data class DaylightEntry(val label: String, val minutes: Int)

private fun parseDaylightEntry(item: DailyForecastItem): DaylightEntry? {
  val rise = parseIsoMinutes(item.sunriseIso) ?: return null
  val set = parseIsoMinutes(item.sunsetIso) ?: return null
  val diff = (set - rise).takeIf { it in 180..1200 } ?: return null
  return DaylightEntry(label = item.dayLabel, minutes = diff)
}

private fun parseIsoMinutes(iso: String): Int? {
  val timePart = iso.substringAfter('T', missingDelimiterValue = "")
  val parts = timePart.split(':')
  if (parts.size < 2) return null
  val h = parts[0].toIntOrNull() ?: return null
  val m = parts[1].take(2).toIntOrNull() ?: return null
  return h * 60 + m
}

@Composable
private fun LegendDot(color: Color, label: String) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Box(
      modifier = Modifier
        .size(8.dp)
        .background(color, RoundedCornerShape(4.dp)),
    )
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = Color.White.copy(alpha = 0.68f),
    )
  }
}

fun uvColorFor(uv: Double): Color = when {
  uv < 3.0 -> Color(0xFF66BB6A)
  uv < 6.0 -> Color(0xFFFFCA28)
  uv < 8.0 -> Color(0xFFFF9800)
  else -> Color(0xFFEF5350)
}
