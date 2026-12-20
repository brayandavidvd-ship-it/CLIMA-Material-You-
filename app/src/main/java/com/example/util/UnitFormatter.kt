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

  fun formatUvCategoryEs(uv: Double): String =
    when {
      uv < 3.0 -> "Bajo"
      uv < 6.0 -> "Moderado"
      uv < 8.0 -> "Alto"
      uv < 11.0 -> "Muy alto"
      else -> "Extremo"
    }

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
}
