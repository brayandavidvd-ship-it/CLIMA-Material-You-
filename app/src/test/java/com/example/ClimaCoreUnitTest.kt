package com.example

import com.example.data.local.DailyFeedbackEntity
import com.example.data.local.LocalLearningEngine
import com.example.data.remote.GeminiAdvisorRepository
import com.example.model.AiWeatherAdvice
import com.example.model.ClothingAt15C
import com.example.model.TemperatureUnit
import com.example.model.ThermalResponse
import com.example.model.UserProfile
import com.example.model.WeatherCodeMapper
import com.example.model.WeatherConditionKind
import com.example.model.WindUnit
import com.example.util.UnitFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClimaCoreUnitTest {

  @Test
  fun thermalOffsetIsClampedBetweenMinus6AndPlus6() {
    var offset = 0
    repeat(10) { offset = LocalLearningEngine.nextPersonalOffset(offset, ThermalResponse.COLD) }
    assertEquals(-6, offset)

    repeat(20) { offset = LocalLearningEngine.nextPersonalOffset(offset, ThermalResponse.HOT) }
    assertEquals(6, offset)

    val unchanged = LocalLearningEngine.nextPersonalOffset(offset, ThermalResponse.OK)
    assertEquals(6, unchanged)
  }

  @Test
  fun detectsProfileSuggestionAfterThreeSimilarColdResponses() {
    val history = listOf(
      DailyFeedbackEntity(1, "2026-12-10", 14.0, 12.0, "Suéter", ThermalResponse.COLD.name, 300L),
      DailyFeedbackEntity(2, "2026-12-09", 15.5, 10.0, "Suéter", ThermalResponse.COLD.name, 200L),
      DailyFeedbackEntity(3, "2026-12-08", 13.0, 14.0, "Suéter", ThermalResponse.COLD.name, 100L),
    )
    val suggestion = LocalLearningEngine.detectProfileSuggestion(
      history = history,
      currentClothing = ClothingAt15C.SWEATER,
      dismissedSignature = null,
    )
    assertNotNull(suggestion)
    assertEquals(ClothingAt15C.HEAVY_JACKET, suggestion?.suggestedClothing)

    // Spread > 3C should not trigger
    val wideHistory = listOf(
      DailyFeedbackEntity(1, "2026-12-10", 10.0, 12.0, "Suéter", ThermalResponse.COLD.name, 300L),
      DailyFeedbackEntity(2, "2026-12-09", 15.0, 10.0, "Suéter", ThermalResponse.COLD.name, 200L),
      DailyFeedbackEntity(3, "2026-12-08", 20.0, 14.0, "Suéter", ThermalResponse.COLD.name, 100L),
    )
    val noSuggestion = LocalLearningEngine.detectProfileSuggestion(
      history = wideHistory,
      currentClothing = ClothingAt15C.SWEATER,
      dismissedSignature = null,
    )
    assertNull(noSuggestion)
  }

  @Test
  fun unitFormattersConvertAccurately() {
    assertEquals(68, UnitFormatter.convertTemp(20.0, TemperatureUnit.FAHRENHEIT))
    assertEquals("20°", UnitFormatter.formatTemp(20.0, TemperatureUnit.CELSIUS))
    assertEquals(12, UnitFormatter.convertWind(20.0, WindUnit.MPH))
    assertEquals("NE", UnitFormatter.formatWindDirectionEs(45))
    assertEquals("SO", UnitFormatter.formatWindDirectionEs(225))
  }

  @Test
  fun weatherCodeMapperMapsNightAndStorm() {
    assertEquals(WeatherConditionKind.CLEAR_NIGHT, WeatherCodeMapper.toConditionKind(0, isDay = false))
    assertEquals(WeatherConditionKind.STORM, WeatherCodeMapper.toConditionKind(95, isDay = true))
    assertTrue(WeatherCodeMapper.toSpanishLabel(95, true).contains("Tormenta"))
  }

  @Test
  fun geminiRefreshTriggerRespectsThreeHoursAndWeatherDelta() {
    val repo = GeminiAdvisorRepository()
    val snapshot = com.example.model.WeatherSnapshot(
      cityName = "Ciudad de México",
      citySubtitle = "CDMX",
      latitude = 19.43,
      longitude = -99.13,
      isCurrentLocation = false,
      currentTempC = 18.0,
      apparentTempC = 17.0,
      weatherCode = 0,
      isDay = true,
      conditionKind = WeatherConditionKind.CLEAR_DAY,
      conditionLabelEs = "Despejado",
      todayMaxC = 23.0,
      todayMinC = 10.0,
      rainProbCurrent = 10,
      rainMmCurrent = 0.0,
      windSpeedKmh = 10.0,
      windGustsKmh = 15.0,
      windDirectionDeg = 90,
      uvIndex = 6.0,
      humidityPercent = 45,
      pressureHpa = 1018.0,
      visibilityKm = 15.0,
      sunriseLabel = "06:50",
      sunsetLabel = "18:05",
      sunriseMinutes = 410,
      sunsetMinutes = 1085,
      currentMinutes = 720,
      hourly24 = emptyList(),
      daily10 = emptyList(),
      fetchedAtMillis = 1000L,
    )
    val sig = repo.buildSignature(snapshot, UserProfile(), TemperatureUnit.CELSIUS, WindUnit.KMH)
    val freshCache = com.example.data.local.CachedAiPayload(
      advice = AiWeatherAdvice(principal = "Suéter ligero"),
      fetchedAtMillis = 1_000_000L,
      tempC = 18.0,
      rainProb = 10,
      signature = sig,
    )

    assertFalse(repo.shouldRefreshAdvice(freshCache, snapshot, sig, nowMillis = 2_000_000L))
    assertTrue(repo.shouldRefreshAdvice(freshCache, snapshot.copy(currentTempC = 21.5), sig, nowMillis = 2_000_000L))
    assertTrue(repo.shouldRefreshAdvice(freshCache, snapshot.copy(rainProbCurrent = 45), sig, nowMillis = 2_000_000L))
  }
}
