package com.example.data.local

import com.example.model.ClothingAt15C
import com.example.model.CommuteMode
import com.example.model.ProfileSuggestion
import com.example.model.TemperatureUnit
import com.example.model.ThermalResponse
import com.example.model.UserProfile
import kotlin.math.roundToInt

object LocalLearningEngine {
  const val TARGET_LEARNING_DAYS = 10
  const val MIN_OFFSET_C = -6
  const val MAX_OFFSET_C = 6

  fun nextPersonalOffset(currentOffset: Int, response: ThermalResponse): Int {
    val delta = when (response) {
      ThermalResponse.COLD -> -1
      ThermalResponse.OK -> 0
      ThermalResponse.HOT -> 1
    }
    return (currentOffset + delta).coerceIn(MIN_OFFSET_C, MAX_OFFSET_C)
  }

  fun learnedDaysCount(history: List<DailyFeedbackEntity>): Int {
    return history.map { it.dateIso }.distinct().size.coerceAtMost(TARGET_LEARNING_DAYS)
  }

  fun generateInsights(
    history: List<DailyFeedbackEntity>,
    profile: UserProfile,
    unit: TemperatureUnit,
  ): List<String> {
    if (history.isEmpty()) {
      return listOf(
        "Responde al cierre del día para que aprenda tu tolerancia real al frío y al calor.",
      )
    }

    val insights = mutableListOf<String>()
    val coldEntries = history.filter { it.responseName == ThermalResponse.COLD.name }
    val hotEntries = history.filter { it.responseName == ThermalResponse.HOT.name }
    val commuteText = when (profile.commuteMode) {
      CommuteMode.MOTO -> "en moto "
      CommuteMode.WALK -> "caminando "
      CommuteMode.TRANSIT -> "en transporte "
      CommuteMode.CAR -> "en auto "
      null -> ""
    }

    if (coldEntries.size >= 2) {
      val minTemp = coldEntries.minOf { it.departureTempC }
      val maxTemp = coldEntries.maxOf { it.departureTempC }
      val avgWind = coldEntries.map { it.departureWindKmh }.average()
      val windMention = if (avgWind >= 16.0) " y viento" else ""
      val rangeText = formatRange(minTemp, maxTemp, unit)
      insights += "Con $rangeText$windMention, ${commuteText}sueles sentir frío al salir."
    } else if (coldEntries.size == 1) {
      val temp = formatTemp(coldEntries.first().departureTempC, unit)
      insights += "Noté que alrededor de $temp ${commuteText}te faltó algo de abrigo."
    }

    if (hotEntries.size >= 2) {
      val minTemp = hotEntries.minOf { it.departureTempC }
      val maxTemp = hotEntries.maxOf { it.departureTempC }
      val rangeText = formatRange(minTemp, maxTemp, unit)
      insights += "Con $rangeText ${commuteText}prefieres capas más ligeras."
    } else if (hotEntries.size == 1 && insights.size < 2) {
      val temp = formatTemp(hotEntries.first().departureTempC, unit)
      insights += "Con $temp sentiste algo de calor con la ropa sugerida."
    }

    if (insights.isEmpty()) {
      val okCount = history.count { it.responseName == ThermalResponse.OK.name }
      insights += if (okCount >= 2) {
        "Tus últimas $okCount recomendaciones estuvieron en tu punto ideal de comodidad."
      } else {
        "Primer registro guardado; seguiré ajustando tu sensación térmica cada noche."
      }
    }

    if (insights.size == 1 && profile.personalThermalOffsetC != 0) {
      val dir = if (profile.personalThermalOffsetC < 0) "más friolento" else "más caluroso"
      val absVal = kotlin.math.abs(profile.personalThermalOffsetC)
      insights += "Tu ajuste personal está en ${if (profile.personalThermalOffsetC > 0) "+" else "-"}$absVal °C ($dir que el promedio)."
    }

    return insights.take(2)
  }

  fun detectProfileSuggestion(
    history: List<DailyFeedbackEntity>,
    currentClothing: ClothingAt15C?,
    dismissedSignature: String?,
  ): ProfileSuggestion? {
    if (history.size < 3 || currentClothing == null) return null

    // Check recent cold cluster (3 COLD responses within ±3°C band)
    findCluster(history, ThermalResponse.COLD)?.let { cluster ->
      val nextClothing = when (currentClothing) {
        ClothingAt15C.TSHIRT -> ClothingAt15C.SWEATER
        ClothingAt15C.SWEATER -> ClothingAt15C.HEAVY_JACKET
        ClothingAt15C.HEAVY_JACKET -> null
      }
      if (nextClothing != null) {
        val signature = "COLD:${currentClothing.name}:${cluster.size}:${cluster.first().dateIso}"
        if (signature != dismissedSignature) {
          return ProfileSuggestion(
            suggestedClothing = nextClothing,
            messageEs = "¿Actualizo tu perfil a \"${nextClothing.titleEs}\"? Has marcado \"Tuve frío\" 3 veces en temperaturas parecidas.",
            signature = signature,
          )
        }
      }
    }

    // Check recent hot cluster (3 HOT responses within ±3°C band)
    findCluster(history, ThermalResponse.HOT)?.let { cluster ->
      val nextClothing = when (currentClothing) {
        ClothingAt15C.HEAVY_JACKET -> ClothingAt15C.SWEATER
        ClothingAt15C.SWEATER -> ClothingAt15C.TSHIRT
        ClothingAt15C.TSHIRT -> null
      }
      if (nextClothing != null) {
        val signature = "HOT:${currentClothing.name}:${cluster.size}:${cluster.first().dateIso}"
        if (signature != dismissedSignature) {
          return ProfileSuggestion(
            suggestedClothing = nextClothing,
            messageEs = "¿Actualizo tu perfil a \"${nextClothing.titleEs}\"? Has marcado \"Tuve calor\" 3 veces en temperaturas parecidas.",
            signature = signature,
          )
        }
      }
    }

    return null
  }

  private fun findCluster(
    history: List<DailyFeedbackEntity>,
    target: ThermalResponse,
  ): List<DailyFeedbackEntity>? {
    val matching = history.filter { it.responseName == target.name }
    if (matching.size < 3) return null
    for (i in 0..matching.size - 3) {
      val window = matching.subList(i, i + 3)
      val minT = window.minOf { it.departureTempC }
      val maxT = window.maxOf { it.departureTempC }
      if (maxT - minT <= 3.0) return window
    }
    return null
  }

  private fun formatTemp(tempC: Double, unit: TemperatureUnit): String {
    val v = if (unit == TemperatureUnit.CELSIUS) tempC else tempC * 9.0 / 5.0 + 32.0
    return "${v.roundToInt()} ${unit.symbol}"
  }

  private fun formatRange(minC: Double, maxC: Double, unit: TemperatureUnit): String {
    val a = if (unit == TemperatureUnit.CELSIUS) minC.roundToInt() else (minC * 9.0 / 5.0 + 32.0).roundToInt()
    val b = if (unit == TemperatureUnit.CELSIUS) maxC.roundToInt() else (maxC * 9.0 / 5.0 + 32.0).roundToInt()
    return if (a == b) "$a ${unit.symbol}" else "$a–$b ${unit.symbol}"
  }
}
