package com.example.debug

import com.example.model.WeatherConditionKind
import com.example.model.WeatherSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Shared override engine reused by both debug and release builds (unlocked in release via
 * 7 consecutive taps on the app version in Settings).
 */
class SharedWeatherOverrideProvider(
  override val isAvailable: Boolean,
) : DebugWeatherOverrideProvider {

  private val _state = MutableStateFlow(DebugOverrideState())
  override val stateFlow: Flow<DebugOverrideState> = _state.asStateFlow()

  override fun update(transform: (DebugOverrideState) -> DebugOverrideState) {
    _state.update(transform)
  }

  override fun applyOverride(snapshot: WeatherSnapshot, state: DebugOverrideState): WeatherSnapshot {
    if (!state.enabled) return snapshot

    val (code, label, isDay, rainProb, rainMm, wind, gusts, uv, visibility) = when (state.condition) {
      DebugForcedCondition.SUN -> ForcedParams(0, "Despejado", true, 5, 0.0, 11.0, 18.0, 8.2, 24.0)
      DebugForcedCondition.CLOUDY -> ForcedParams(3, "Nublado", state.forcedHour in 6..19, 20, 0.0, 14.0, 22.0, 2.5, 16.0)
      DebugForcedCondition.RAIN -> ForcedParams(63, "Lluvia moderada", state.forcedHour in 6..19, 85, 4.2, 18.0, 32.0, 1.4, 6.5)
      DebugForcedCondition.STORM -> ForcedParams(95, "Tormenta eléctrica", state.forcedHour in 6..19, 95, 12.6, 29.0, 52.0, 1.0, 3.8)
      DebugForcedCondition.FOG -> ForcedParams(45, "Niebla", state.forcedHour in 6..19, 30, 0.2, 6.0, 10.0, 1.2, 0.9)
      DebugForcedCondition.NIGHT -> ForcedParams(0, "Noche despejada", false, 0, 0.0, 8.0, 13.0, 0.0, 20.0)
    }

    val forcedKind = if (state.condition == DebugForcedCondition.NIGHT) {
      WeatherConditionKind.CLEAR_NIGHT
    } else {
      state.condition.kind
    }

    val effectiveHour = if (state.condition == DebugForcedCondition.NIGHT && state.forcedHour in 7..18) {
      22
    } else {
      state.forcedHour.coerceIn(0, 23)
    }

    val updatedHourly = snapshot.hourly24.mapIndexed { idx, item ->
      val isNow = item.hour24 == effectiveHour || (idx == 0 && snapshot.hourly24.none { it.hour24 == effectiveHour })
      item.copy(
        isCurrentHour = isNow,
        weatherCode = if (isNow) code else item.weatherCode,
        rainProbability = if (isNow) rainProb else item.rainProbability,
      )
    }

    return snapshot.copy(
      weatherCode = code,
      isDay = isDay,
      conditionKind = forcedKind,
      conditionLabelEs = "$label (prueba)",
      rainProbCurrent = rainProb,
      rainMmCurrent = rainMm,
      windSpeedKmh = wind,
      windGustsKmh = gusts,
      uvIndex = uv,
      visibilityKm = visibility,
      currentMinutes = effectiveHour * 60,
      hourly24 = updatedHourly,
    )
  }

  private data class ForcedParams(
    val code: Int,
    val label: String,
    val isDay: Boolean,
    val rainProb: Int,
    val rainMm: Double,
    val wind: Double,
    val gusts: Double,
    val uv: Double,
    val visibility: Double,
  )
}
