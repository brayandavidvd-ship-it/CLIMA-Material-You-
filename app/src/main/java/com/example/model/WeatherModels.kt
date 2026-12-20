package com.example.model

import kotlinx.serialization.Serializable

enum class WeatherConditionKind {
  CLEAR_DAY,
  CLEAR_NIGHT,
  PARTLY_CLOUDY,
  CLOUDY,
  FOG,
  RAIN,
  STORM,
}

@Serializable
data class HourlyForecastItem(
  val isoTime: String,
  val hourLabel: String,
  val hour24: Int,
  val tempC: Double,
  val apparentTempC: Double,
  val weatherCode: Int,
  val isDay: Boolean,
  val rainProbability: Int,
  val rainMm: Double,
  val windSpeedKmh: Double,
  val windGustsKmh: Double,
  val windDirectionDeg: Int,
  val uvIndex: Double,
  val isCurrentHour: Boolean,
)

@Serializable
data class DailyForecastItem(
  val isoDate: String,
  val dayLabel: String,
  val weatherCode: Int,
  val rainProbabilityMax: Int,
  val tempMaxC: Double,
  val tempMinC: Double,
  val sunriseIso: String,
  val sunsetIso: String,
  val uvIndexMax: Double,
)

@Serializable
data class WeatherSnapshot(
  val cityName: String,
  val citySubtitle: String,
  val latitude: Double,
  val longitude: Double,
  val isCurrentLocation: Boolean,
  val currentTempC: Double,
  val apparentTempC: Double,
  val weatherCode: Int,
  val isDay: Boolean,
  val conditionKind: WeatherConditionKind,
  val conditionLabelEs: String,
  val todayMaxC: Double,
  val todayMinC: Double,
  val rainProbCurrent: Int,
  val rainMmCurrent: Double,
  val windSpeedKmh: Double,
  val windGustsKmh: Double,
  val windDirectionDeg: Int,
  val uvIndex: Double,
  val humidityPercent: Int,
  val pressureHpa: Double,
  val visibilityKm: Double,
  val sunriseLabel: String,
  val sunsetLabel: String,
  val sunriseMinutes: Int,
  val sunsetMinutes: Int,
  val currentMinutes: Int,
  val hourly24: List<HourlyForecastItem>,
  val daily10: List<DailyForecastItem>,
  val fetchedAtMillis: Long,
  val utcOffsetSeconds: Int = 0,
)

data class CitySearchResult(
  val name: String,
  val admin1: String?,
  val country: String?,
  val latitude: Double,
  val longitude: Double,
) {
  val subtitle: String
    get() = listOfNotNull(admin1?.takeIf { it.isNotBlank() }, country?.takeIf { it.isNotBlank() })
      .joinToString(", ")
}

object WeatherCodeMapper {
  fun toConditionKind(code: Int, isDay: Boolean): WeatherConditionKind =
    when (code) {
      0 -> if (isDay) WeatherConditionKind.CLEAR_DAY else WeatherConditionKind.CLEAR_NIGHT
      1, 2 -> if (isDay) WeatherConditionKind.PARTLY_CLOUDY else WeatherConditionKind.CLEAR_NIGHT
      3 -> WeatherConditionKind.CLOUDY
      45, 48 -> WeatherConditionKind.FOG
      51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82, 71, 73, 75, 77, 85, 86 ->
        WeatherConditionKind.RAIN
      95, 96, 99 -> WeatherConditionKind.STORM
      else -> if (isDay) WeatherConditionKind.PARTLY_CLOUDY else WeatherConditionKind.CLEAR_NIGHT
    }

  fun toSpanishLabel(code: Int, isDay: Boolean): String =
    when (code) {
      0 -> if (isDay) "Despejado" else "Noche despejada"
      1 -> if (isDay) "Mayormente despejado" else "Noche serena"
      2 -> "Parcialmente nublado"
      3 -> "Nublado"
      45, 48 -> "Niebla"
      51, 53, 55 -> "Llovizna"
      56, 57 -> "Llovizna helada"
      61 -> "Lluvia ligera"
      63 -> "Lluvia moderada"
      65 -> "Lluvia fuerte"
      66, 67 -> "Lluvia fría"
      71, 73, 75, 77, 85, 86 -> "Nieve o aguanieve"
      80, 81, 82 -> "Chubascos"
      95, 96, 99 -> "Tormenta eléctrica"
      else -> if (isDay) "Variable" else "Noche tranquila"
    }
}
