package com.example.util

import com.example.model.TemperatureUnit
import com.example.model.WindUnit
import java.util.Locale
import kotlin.math.roundToInt

object UnitFormatter {
  fun convertTemp(tempC: Double, unit: TemperatureUnit): Int {
    return when (unit) {
      TemperatureUnit.CELSIUS -> tempC.roundToInt()
      TemperatureUnit.FAHRENHEIT -> (tempC * 9.0 / 5.0 + 32.0).roundToInt()
    }
  }

  fun formatTemp(tempC: Double, unit: TemperatureUnit): String {
    return "${convertTemp(tempC, unit)}°"
  }

  fun formatTempWithUnit(tempC: Double, unit: TemperatureUnit): String {
    return "${convertTemp(tempC, unit)} ${unit.symbol}"
  }

  fun convertWind(speedKmh: Double, unit: WindUnit): Int {
    return when (unit) {
      WindUnit.KMH -> speedKmh.roundToInt()
      WindUnit.MPH -> (speedKmh * 0.621371).roundToInt()
    }
  }

  fun formatWind(speedKmh: Double, unit: WindUnit): String {
    return "${convertWind(speedKmh, unit)} ${unit.symbol}"
  }

  fun formatWindDirectionEs(degrees: Int): String {
    val normalized = ((degrees % 360) + 360) % 360
    return when {
      normalized < 23 || normalized >= 338 -> "N"
      normalized < 68 -> "NE"
      normalized < 113 -> "E"
      normalized < 158 -> "SE"
      normalized < 203 -> "S"
      normalized < 248 -> "SO"
      normalized < 293 -> "O"
      else -> "NO"
    }
  }

  fun formatUv(uv: Double): String {
    val roundedTenths = (uv * 10.0).roundToInt() / 10.0
    val safe = if (roundedTenths == 0.0) 0.0 else roundedTenths
    return String.format(Locale.US, "%.1f", safe)
  }

  fun formatUvCategoryEs(uv: Double): String =
    when {
      uv < 3.0 -> "Bajo"
      uv < 6.0 -> "Moderado"
      uv < 8.0 -> "Alto"
      uv < 11.0 -> "Muy alto"
      else -> "Extremo"
    }

  fun formatPressure(pressureHpa: Double): String = "${pressureHpa.roundToInt()} hPa"

  fun formatPressureValue(pressureHpa: Double): Int = pressureHpa.roundToInt()

  fun formatRainMm(rainMm: Double): String {
    val roundedTenths = (rainMm * 10.0).roundToInt() / 10.0
    val safe = if (roundedTenths == 0.0) 0.0 else roundedTenths
    return String.format(Locale.US, "%.1f mm", safe)
  }

  fun formatRainProb(probPercent: Int): String = "$probPercent%"

  fun formatHumidity(humidityPercent: Int): String = "$humidityPercent%"

  fun formatVisibility(visibilityKm: Double, windUnit: WindUnit): String {
    return if (windUnit == WindUnit.MPH) {
      val miles = visibilityKm * 0.621371
      String.format(Locale.US, "%.1f mi", miles)
    } else {
      if (visibilityKm >= 10.0) "${visibilityKm.roundToInt()} km"
      else String.format(Locale.US, "%.1f km", visibilityKm)
    }
  }

  fun formatHourClock(hour: Int, minute: Int): String {
    return String.format(Locale.US, "%02d:%02d", hour, minute)
  }

  fun formatRelativeUpdatedEs(fetchedAtMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
    val diffMs = (nowMillis - fetchedAtMillis).coerceAtLeast(0L)
    val min = diffMs / 60_000L
    return when {
      min < 1L -> "Ahora mismo"
      min < 60L -> "Hace $min min"
      min < 1_440L -> "Hace ${min / 60L} h"
      else -> "Hace ${min / 1_440L} d"
    }
  }
}
