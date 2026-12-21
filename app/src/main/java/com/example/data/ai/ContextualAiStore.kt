package com.example.data.ai

import android.content.Context
import android.content.SharedPreferences
import com.example.model.DailyForecastItem
import com.example.model.HourlyForecastItem
import com.example.model.TemperatureUnit
import com.example.model.UserProfile
import com.example.model.WeatherCodeMapper
import com.example.model.WeatherSnapshot
import com.example.model.WindUnit
import com.example.util.UnitFormatter
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Locale

@Serializable
data class CachedContextualEntry(
  val queryId: String,
  val dataFingerprint: String,
  val text: String,
  val fetchedAtMillis: Long,
)

/**
 * Persistent cache for on-demand contextual AI responses (widgets, hourly capsules, daily capsules).
 *
 * Persistence: SharedPreferences("clima_contextual_ai_cache", MODE_PRIVATE), JSON array/map under
 * key "entries_json_v3", loaded synchronously into memory on init so frame 1 always resolves the
 * cached answer before any menu draws (ED2).
 *
 * Key format: "$CACHE_VERSION_PREFIX|$queryId|$dataFingerprint" (NO timestamps in fingerprint).
 */
class ContextualAiStore private constructor(context: Context) {
  private val lock = Any()
  private val prefs: SharedPreferences =
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  private val json = Json { ignoreUnknownKeys = true }
  private val memoryCache: LinkedHashMap<String, CachedContextualEntry> = LinkedHashMap()

  init {
    loadFromDiskLocked()
  }

  private fun loadFromDiskLocked() {
    synchronized(lock) {
      memoryCache.clear()
      val raw = prefs.getString(KEY_ENTRIES_V3, null) ?: return
      val decoded = runCatching {
        json.decodeFromString<List<CachedContextualEntry>>(raw)
      }.getOrNull() ?: return
      decoded.forEach { entry ->
        if (entry.queryId.isNotBlank() && entry.dataFingerprint.isNotBlank() && entry.text.isNotBlank()) {
          memoryCache[buildKey(entry.queryId, entry.dataFingerprint)] = entry
        }
      }
    }
  }

  private fun persistToDiskLocked() {
    val encoded = runCatching {
      json.encodeToString(memoryCache.values.toList())
    }.getOrNull() ?: return
    prefs.edit().putString(KEY_ENTRIES_V3, encoded).apply()
  }

  fun buildKey(queryId: String, dataFingerprint: String): String = "$CACHE_VERSION_PREFIX|$queryId|$dataFingerprint"

  fun get(queryId: String, dataFingerprint: String): CachedContextualEntry? {
    val key = buildKey(queryId, dataFingerprint)
    synchronized(lock) {
      return memoryCache[key]
    }
  }

  fun put(queryId: String, dataFingerprint: String, text: String, finishReason: String = "STOP") {
    val clean = text.trim()
    if (clean.isEmpty()) return
    if (finishReason.equals("MAX_TOKENS", ignoreCase = true) || finishReason.equals("LENGTH", ignoreCase = true)) {
      return
    }
    val key = buildKey(queryId, dataFingerprint)
    val entry = CachedContextualEntry(
      queryId = queryId,
      dataFingerprint = dataFingerprint,
      text = clean,
      fetchedAtMillis = System.currentTimeMillis(),
    )
    synchronized(lock) {
      memoryCache.remove(key)
      memoryCache[key] = entry
      while (memoryCache.size > MAX_ENTRIES) {
        val oldestKey = memoryCache.entries.firstOrNull()?.key ?: break
        memoryCache.remove(oldestKey)
      }
      persistToDiskLocked()
    }
  }

  fun clear() {
    synchronized(lock) {
      memoryCache.clear()
      prefs.edit().remove(KEY_ENTRIES_V3).apply()
    }
  }

  companion object {
    const val PREFS_NAME = "clima_contextual_ai_cache"
    const val KEY_ENTRIES_V3 = "entries_json_v3"
    private const val CACHE_VERSION_PREFIX = "v3"
    private const val MAX_ENTRIES = 64

    @Volatile
    private var instance: ContextualAiStore? = null

    fun getInstance(context: Context): ContextualAiStore {
      return instance ?: synchronized(this) {
        instance ?: ContextualAiStore(context.applicationContext).also { instance = it }
      }
    }
  }
}

/**
 * Value-only fingerprint and prompt builders using unified UnitFormatter helpers (ED2 + ED3).
 * No update timestamps are included in fingerprints so cached replies survive app restarts
 * and refreshes whenever displayed values remain identical.
 */
object ContextualAiPrompts {
  private fun profileLine(profile: UserProfile): String {
    return if (profile.isConfigured) {
      "Perfil anónimo: ${profile.clothingAt15C?.apiSummaryEs.orEmpty()}. ${profile.commuteMode?.apiSummaryEs.orEmpty()}. Ajuste térmico personal: ${profile.personalThermalOffsetC} °C."
    } else {
      "Sin perfil específico."
    }
  }

  fun widgetFingerprint(
    widgetId: String,
    weather: WeatherSnapshot,
    profile: UserProfile,
    tempUnit: TemperatureUnit,
    windUnit: WindUnit,
  ): String {
    val specific = when (widgetId) {
      "RAIN" -> "${UnitFormatter.formatRainProb(weather.rainProbCurrent)}|${UnitFormatter.formatRainMm(weather.rainMmCurrent)}"
      "WIND" -> "${UnitFormatter.formatWind(weather.windSpeedKmh, windUnit)}|${UnitFormatter.formatWind(weather.windGustsKmh, windUnit)}|${UnitFormatter.formatWindDirectionEs(weather.windDirectionDeg)}"
      "UV" -> "${UnitFormatter.formatUv(weather.uvIndex)}|${UnitFormatter.formatUv(weather.daily10.firstOrNull()?.uvIndexMax ?: weather.uvIndex)}"
      "HUMIDITY" -> UnitFormatter.formatHumidity(weather.humidityPercent)
      "PRESSURE" -> UnitFormatter.formatPressure(weather.pressureHpa)
      "VISIBILITY" -> UnitFormatter.formatVisibility(weather.visibilityKm, windUnit)
      "APPARENT_TEMP" -> "${UnitFormatter.formatTemp(weather.apparentTempC, tempUnit)}|${UnitFormatter.formatTemp(weather.apparentTempC + profile.personalThermalOffsetC, tempUnit)}|${UnitFormatter.formatTemp(weather.currentTempC, tempUnit)}"
      "SUN" -> "${weather.sunriseLabel}|${weather.sunsetLabel}|${if (weather.currentMinutes in weather.sunriseMinutes..weather.sunsetMinutes) "DAY" else "NIGHT"}"
      else -> "${UnitFormatter.formatTemp(weather.currentTempC, tempUnit)}|${weather.conditionLabelEs}"
    }
    return listOf(
      weather.cityName,
      tempUnit.name,
      windUnit.name,
      profile.personalThermalOffsetC.toString(),
      specific,
    ).joinToString("_")
  }

  fun buildWidgetPrompt(
    widgetId: String,
    widgetTitleEs: String,
    weather: WeatherSnapshot,
    profile: UserProfile,
    tempUnit: TemperatureUnit,
    windUnit: WindUnit,
  ): String {
    val dataLines = when (widgetId) {
      "RAIN" -> {
        val next = weather.hourly24.take(6).joinToString(", ") {
          "${it.hourLabel}: ${UnitFormatter.formatRainProb(it.rainProbability)} (${UnitFormatter.formatRainMm(it.rainMm)})"
        }
        "Probabilidad actual: ${UnitFormatter.formatRainProb(weather.rainProbCurrent)}. Lluvia actual: ${UnitFormatter.formatRainMm(weather.rainMmCurrent)}. Próximas horas: $next."
      }
      "WIND" -> "Viento actual: ${UnitFormatter.formatWind(weather.windSpeedKmh, windUnit)}. Ráfagas: ${UnitFormatter.formatWind(weather.windGustsKmh, windUnit)}. Dirección: ${UnitFormatter.formatWindDirectionEs(weather.windDirectionDeg)}."
      "UV" -> {
        val maxUv = weather.daily10.firstOrNull()?.uvIndexMax ?: weather.uvIndex
        val peakHour = weather.hourly24.maxByOrNull { it.uvIndex }?.hourLabel ?: "N/D"
        "Índice UV actual: ${UnitFormatter.formatUv(weather.uvIndex)} (${UnitFormatter.formatUvCategoryEs(weather.uvIndex)}). Máximo hoy: ${UnitFormatter.formatUv(maxUv)} alrededor de las $peakHour."
      }
      "HUMIDITY" -> "Humedad relativa actual: ${UnitFormatter.formatHumidity(weather.humidityPercent)}. Temperatura actual: ${UnitFormatter.formatTempWithUnit(weather.currentTempC, tempUnit)}."
      "PRESSURE" -> "Presión atmosférica actual: ${UnitFormatter.formatPressure(weather.pressureHpa)}."
      "VISIBILITY" -> "Visibilidad actual: ${UnitFormatter.formatVisibility(weather.visibilityKm, windUnit)}. Condición: ${weather.conditionLabelEs}."
      "APPARENT_TEMP" -> {
        val personalC = weather.apparentTempC + profile.personalThermalOffsetC
        "Temperatura real: ${UnitFormatter.formatTempWithUnit(weather.currentTempC, tempUnit)}. Sensación térmica real: ${UnitFormatter.formatTempWithUnit(weather.apparentTempC, tempUnit)}. Sensación personal ajustada: ${UnitFormatter.formatTempWithUnit(personalC, tempUnit)} (ajuste ${if (profile.personalThermalOffsetC >= 0) "+" else ""}${profile.personalThermalOffsetC} °C)."
      }
      "SUN" -> "Amanecer: ${weather.sunriseLabel}. Atardecer: ${weather.sunsetLabel}. Hora local aproximada: ${UnitFormatter.formatHourClock(weather.currentMinutes / 60, weather.currentMinutes % 60)}."
      else -> "Condición: ${weather.conditionLabelEs}, ${UnitFormatter.formatTempWithUnit(weather.currentTempC, tempUnit)}."
    }

    return """
      Eres un asistente breve de clima en español de México para el apartado "$widgetTitleEs".
      Responde en 2 a 3 frases cortas, prácticas y directas, SIN emojis, SIN viñetas y SIN encabezados.
      REGLA CRÍTICA: usa ÚNICAMENTE los valores exactos mostrados abajo. NO inventes, cambies, estimes ni modifiques ninguna cifra ni decimal.
      Ciudad: ${weather.cityName}.
      Datos exactos: $dataLines
      ${profileLine(profile)}
    """.trimIndent()
  }

  fun hourFingerprint(
    item: HourlyForecastItem,
    weather: WeatherSnapshot,
    profile: UserProfile,
    tempUnit: TemperatureUnit,
    windUnit: WindUnit,
  ): String {
    return listOf(
      weather.cityName,
      item.isoTime,
      UnitFormatter.formatTemp(item.tempC, tempUnit),
      UnitFormatter.formatTemp(item.apparentTempC, tempUnit),
      item.weatherCode.toString(),
      UnitFormatter.formatRainProb(item.rainProbability),
      UnitFormatter.formatRainMm(item.rainMm),
      UnitFormatter.formatWind(item.windSpeedKmh, windUnit),
      tempUnit.name,
      windUnit.name,
      profile.personalThermalOffsetC.toString(),
    ).joinToString("_")
  }

  fun buildHourPrompt(
    item: HourlyForecastItem,
    weather: WeatherSnapshot,
    profile: UserProfile,
    tempUnit: TemperatureUnit,
    windUnit: WindUnit,
  ): String {
    val label = WeatherCodeMapper.toSpanishLabel(item.weatherCode, item.isDay)
    return """
      Eres un asistente breve de clima en español de México.
      Da un consejo práctico de 2 a 3 frases cortas para la hora ${item.hourLabel} en ${weather.cityName}, SIN emojis ni listas.
      REGLA CRÍTICA: usa ÚNICAMENTE los valores exactos de abajo. NO inventes ni modifiques ninguna cifra.
      Datos exactos:
      - Hora: ${item.hourLabel}
      - Condición: $label
      - Temperatura: ${UnitFormatter.formatTempWithUnit(item.tempC, tempUnit)}
      - Sensación térmica: ${UnitFormatter.formatTempWithUnit(item.apparentTempC, tempUnit)}
      - Probabilidad de lluvia: ${UnitFormatter.formatRainProb(item.rainProbability)} (${UnitFormatter.formatRainMm(item.rainMm)})
      - Viento: ${UnitFormatter.formatWind(item.windSpeedKmh, windUnit)} (ráfagas ${UnitFormatter.formatWind(item.windGustsKmh, windUnit)})
      ${profileLine(profile)}
    """.trimIndent()
  }

  fun dayFingerprint(
    day: DailyForecastItem,
    weather: WeatherSnapshot,
    maxWindKmh: Double?,
    profile: UserProfile,
    tempUnit: TemperatureUnit,
    windUnit: WindUnit,
  ): String {
    return listOf(
      weather.cityName,
      day.isoDate,
      UnitFormatter.formatTemp(day.tempMaxC, tempUnit),
      UnitFormatter.formatTemp(day.tempMinC, tempUnit),
      day.weatherCode.toString(),
      UnitFormatter.formatRainProb(day.rainProbabilityMax),
      UnitFormatter.formatUv(day.uvIndexMax),
      maxWindKmh?.let { UnitFormatter.formatWind(it, windUnit) } ?: "NA",
      tempUnit.name,
      windUnit.name,
      profile.personalThermalOffsetC.toString(),
    ).joinToString("_")
  }

  fun buildDayPrompt(
    day: DailyForecastItem,
    weather: WeatherSnapshot,
    maxWindKmh: Double?,
    sunriseShort: String?,
    sunsetShort: String?,
    profile: UserProfile,
    tempUnit: TemperatureUnit,
    windUnit: WindUnit,
  ): String {
    val label = WeatherCodeMapper.toSpanishLabel(day.weatherCode, isDay = true)
    val windPart = maxWindKmh?.let { "- Viento máximo estimado: ${UnitFormatter.formatWind(it, windUnit)}" } ?: ""
    val sunPart = if (!sunriseShort.isNullOrBlank() && !sunsetShort.isNullOrBlank()) {
      "- Amanecer: $sunriseShort, Atardecer: $sunsetShort"
    } else ""
    return """
      Eres un asistente breve de clima en español de México.
      Da un consejo práctico de 2 a 3 frases cortas para el día "${day.dayLabel}" en ${weather.cityName}, SIN emojis ni listas.
      REGLA CRÍTICA: usa ÚNICAMENTE los valores exactos de abajo. NO inventes ni modifiques ninguna cifra.
      Datos exactos:
      - Día: ${day.dayLabel}
      - Condición: $label
      - Temperatura máxima: ${UnitFormatter.formatTempWithUnit(day.tempMaxC, tempUnit)}
      - Temperatura mínima: ${UnitFormatter.formatTempWithUnit(day.tempMinC, tempUnit)}
      - Probabilidad máxima de lluvia: ${day.rainProbabilityMax}%
      $windPart
      $sunPart
      ${profileLine(profile)}
    """.trimIndent()
  }
}
