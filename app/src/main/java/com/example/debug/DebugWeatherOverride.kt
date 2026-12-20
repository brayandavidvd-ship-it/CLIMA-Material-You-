package com.example.debug

import com.example.model.WeatherConditionKind
import com.example.model.WeatherSnapshot
import kotlinx.coroutines.flow.Flow

enum class DebugForcedCondition(val labelEs: String, val kind: WeatherConditionKind) {
  SUN("Sol", WeatherConditionKind.CLEAR_DAY),
  CLOUDY("Nublado", WeatherConditionKind.CLOUDY),
  RAIN("Lluvia", WeatherConditionKind.RAIN),
  STORM("Tormenta", WeatherConditionKind.STORM),
  FOG("Niebla", WeatherConditionKind.FOG),
  NIGHT("Noche", WeatherConditionKind.CLEAR_NIGHT),
}

data class DebugOverrideState(
  val enabled: Boolean = false,
  val condition: DebugForcedCondition = DebugForcedCondition.SUN,
  val forcedHour: Int = 14,
)

interface DebugWeatherOverrideProvider {
  val isAvailable: Boolean
  val stateFlow: Flow<DebugOverrideState>
  fun update(transform: (DebugOverrideState) -> DebugOverrideState)
  fun applyOverride(snapshot: WeatherSnapshot, state: DebugOverrideState): WeatherSnapshot
}
