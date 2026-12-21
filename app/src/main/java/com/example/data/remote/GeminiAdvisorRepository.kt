package com.example.data.remote

import android.util.Log
import com.example.data.local.CachedAiPayload
import com.example.model.AiWeatherAdvice
import com.example.model.GeminiModel
import com.example.model.KeyTestResult
import com.example.model.TemperatureUnit
import com.example.model.UserProfile
import com.example.model.WeatherSnapshot
import com.example.model.WindUnit
import com.example.util.UnitFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.math.abs

class GeminiAdvisorRepository {
  companion object {
    const val GEMINI_FLASH_LITE_MODEL = "gemini-3.5-flash-lite"
    const val GEMINI_FLASH_MODEL = "gemini-3-flash-preview"
    private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
    private const val REFRESH_INTERVAL_MS = 3L * 60L * 60L * 1000L

    internal fun isQuotaOrRateLimit(httpCode: Int, responseBody: String): Boolean {
      return httpCode == 429 || responseBody.contains("RESOURCE_EXHAUSTED", ignoreCase = true)
    }

    internal fun buildGenerationConfig(
      model: GeminiModel,
      maxOutputTokens: Int? = null,
      responseMimeType: String? = null,
      legacyTemperature: Double? = null,
      includeLegacyThinkingBudget: Boolean = false,
    ): JSONObject = JSONObject().apply {
      if (maxOutputTokens != null) put("maxOutputTokens", maxOutputTokens)
      if (responseMimeType != null) put("responseMimeType", responseMimeType)
      // gemini-3.5-flash-lite rejects deprecated sampling params (temperature, top_p, top_k)
      // and uses default "minimal" thinking level without thinkingConfig.
      if (model == GeminiModel.FLASH) {
        if (legacyTemperature != null) put("temperature", legacyTemperature)
        if (includeLegacyThinkingBudget) {
          put("thinkingConfig", JSONObject().put("thinkingBudget", 0))
        }
      }
    }

    internal suspend fun <T> runWithSilentFallback(
      preferredModel: GeminiModel,
      shouldFallback: (T) -> Boolean,
      isQuota: (T) -> Boolean,
      nonQuotaFailure: (fallbackResult: T) -> T,
      block: suspend (GeminiModel) -> T,
    ): T {
      val primaryResult = block(preferredModel)
      if (!shouldFallback(primaryResult)) return primaryResult
      Log.d("ClimaAiDiag", "Silent model fallback triggered")
      val fallbackResult = block(preferredModel.fallback)
      // Surface QuotaExceeded ONLY when BOTH models fail due to quota/rate limit.
      return if (isQuota(fallbackResult) && !isQuota(primaryResult)) {
        nonQuotaFailure(fallbackResult)
      } else {
        fallbackResult
      }
    }
  }

  private val json = Json { ignoreUnknownKeys = true }
  private val okHttpClient = OkHttpClient.Builder()
    .connectTimeout(15, TimeUnit.SECONDS)
    .readTimeout(25, TimeUnit.SECONDS)
    .build()

  suspend fun testApiKey(
    rawKey: String,
    preferredModel: GeminiModel = GeminiModel.FLASH_LITE,
  ): KeyTestResult = withContext(Dispatchers.IO) {
    val key = rawKey.trim()
    if (key.isEmpty()) return@withContext KeyTestResult.InvalidKey

    runWithSilentFallback(
      preferredModel = preferredModel,
      shouldFallback = { it is KeyTestResult.QuotaExceeded || it is KeyTestResult.ServerError },
      isQuota = { it is KeyTestResult.QuotaExceeded },
      nonQuotaFailure = { KeyTestResult.ServerError(503) },
    ) { model ->
      executeTestApiKey(key, model)
    }
  }

  private fun executeTestApiKey(key: String, model: GeminiModel): KeyTestResult {
    val bodyJson = JSONObject().apply {
      put(
        "contents",
        JSONArray().put(
          JSONObject().put(
            "parts",
            JSONArray().put(JSONObject().put("text", "Responde únicamente OK")),
          ),
        ),
      )
      put(
        "generationConfig",
        buildGenerationConfig(
          model = model,
          maxOutputTokens = 16,
          legacyTemperature = 0.0,
        ),
      )
    }

    val request = Request.Builder()
      .url("$BASE_URL/${model.modelId}:generateContent")
      .header("Content-Type", "application/json")
      .header("x-goog-api-key", key)
      .post(bodyJson.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
      .build()

    return try {
      okHttpClient.newCall(request).execute().use { response ->
        val code = response.code
        val responseBody = response.body?.string().orEmpty()
        when {
          code in 200..299 -> KeyTestResult.Valid
          isQuotaOrRateLimit(code, responseBody) -> KeyTestResult.QuotaExceeded
          code == 401 || code == 403 -> KeyTestResult.InvalidKey
          code == 400 -> {
            val lower = responseBody.lowercase()
            if (lower.contains("api_key") || lower.contains("api key") ||
              lower.contains("permission") || lower.contains("unauthenticated") ||
              lower.contains("invalid")
            ) {
              KeyTestResult.InvalidKey
            } else {
              KeyTestResult.ServerError(code)
            }
          }
          code in 500..599 -> KeyTestResult.ServerError(code)
          else -> KeyTestResult.ServerError(code)
        }
      }
    } catch (_: IOException) {
      KeyTestResult.NetworkError
    } catch (_: Throwable) {
      KeyTestResult.NetworkError
    }
  }

  fun buildSignature(
    snapshot: WeatherSnapshot,
    profile: UserProfile,
    tempUnit: TemperatureUnit,
    windUnit: WindUnit,
  ): String {
    return listOf(
      snapshot.cityName,
      snapshot.fetchedAtMillis.toString(),
      snapshot.conditionLabelEs,
      UnitFormatter.formatTemp(snapshot.currentTempC, tempUnit),
      UnitFormatter.formatTemp(snapshot.apparentTempC, tempUnit),
      UnitFormatter.formatTemp(snapshot.todayMaxC, tempUnit),
      UnitFormatter.formatTemp(snapshot.todayMinC, tempUnit),
      UnitFormatter.formatRainProb(snapshot.rainProbCurrent),
      UnitFormatter.formatRainMm(snapshot.rainMmCurrent),
      UnitFormatter.formatWind(snapshot.windSpeedKmh, windUnit),
      UnitFormatter.formatWind(snapshot.windGustsKmh, windUnit),
      UnitFormatter.formatUv(snapshot.uvIndex),
      UnitFormatter.formatHumidity(snapshot.humidityPercent),
      UnitFormatter.formatPressure(snapshot.pressureHpa),
      UnitFormatter.formatVisibility(snapshot.visibilityKm, windUnit),
      snapshot.sunriseLabel,
      snapshot.sunsetLabel,
      profile.clothingAt15C?.name ?: "NONE",
      profile.commuteMode?.name ?: "NONE",
      "${profile.departureHour}:${profile.departureMinute}",
      "${profile.returnHour}:${profile.returnMinute}",
      profile.personalThermalOffsetC.toString(),
      tempUnit.name,
      windUnit.name,
    ).joinToString("|")
  }

  fun shouldRefreshAdvice(
    cached: CachedAiPayload?,
    snapshot: WeatherSnapshot,
    signature: String,
    nowMillis: Long = System.currentTimeMillis(),
  ): Boolean {
    if (cached == null) return true
    if (cached.signature != signature) return true
    if (nowMillis - cached.fetchedAtMillis > REFRESH_INTERVAL_MS) return true
    if (abs(snapshot.currentTempC - cached.tempC) >= 3.0) return true
    if (snapshot.rainProbCurrent >= 40 && cached.rainProb < 40) return true
    return false
  }

  sealed interface AdviceFetchResult {
    data class Success(val advice: AiWeatherAdvice) : AdviceFetchResult
    data object QuotaExceeded : AdviceFetchResult
    data object InvalidOrAuthError : AdviceFetchResult
    data object TransientError : AdviceFetchResult
  }

  suspend fun fetchAdvice(
    apiKey: String,
    snapshot: WeatherSnapshot,
    profile: UserProfile,
    tempUnit: TemperatureUnit,
    windUnit: WindUnit,
    preferredModel: GeminiModel = GeminiModel.FLASH_LITE,
  ): AdviceFetchResult = withContext(Dispatchers.IO) {
    val key = apiKey.trim()
    if (key.isEmpty()) return@withContext AdviceFetchResult.InvalidOrAuthError

    val prompt = buildAnonymousPrompt(snapshot, profile, tempUnit, windUnit)
    runWithSilentFallback(
      preferredModel = preferredModel,
      shouldFallback = { it is AdviceFetchResult.QuotaExceeded || it is AdviceFetchResult.TransientError },
      isQuota = { it is AdviceFetchResult.QuotaExceeded },
      nonQuotaFailure = { AdviceFetchResult.TransientError },
    ) { model ->
      executeAdviceCall(key, prompt, model)
    }
  }

  private fun executeAdviceCall(
    key: String,
    prompt: String,
    model: GeminiModel,
  ): AdviceFetchResult {
    val bodyJson = JSONObject().apply {
      put(
        "contents",
        JSONArray().put(
          JSONObject().put(
            "parts",
            JSONArray().put(JSONObject().put("text", prompt)),
          ),
        ),
      )
      put(
        "generationConfig",
        buildGenerationConfig(
          model = model,
          responseMimeType = "application/json",
          legacyTemperature = 0.4,
        ),
      )
    }

    val request = Request.Builder()
      .url("$BASE_URL/${model.modelId}:generateContent")
      .header("Content-Type", "application/json")
      .header("x-goog-api-key", key)
      .post(bodyJson.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
      .build()

    return try {
      okHttpClient.newCall(request).execute().use { response ->
        val code = response.code
        val bodyStr = response.body?.string().orEmpty()
        when {
          isQuotaOrRateLimit(code, bodyStr) -> AdviceFetchResult.QuotaExceeded
          code == 401 || code == 403 -> AdviceFetchResult.InvalidOrAuthError
          code !in 200..299 -> AdviceFetchResult.TransientError
          else -> {
            val parsed = parseGeminiJsonResponse(bodyStr)
            if (parsed != null) AdviceFetchResult.Success(parsed) else AdviceFetchResult.TransientError
          }
        }
      }
    } catch (_: IOException) {
      AdviceFetchResult.TransientError
    } catch (_: Throwable) {
      AdviceFetchResult.TransientError
    }
  }

  sealed interface ShortTextResult {
    data class Success(
      val text: String,
      val finishReason: String = "STOP",
      val receivedLength: Int = text.length,
    ) : ShortTextResult
    data class Incomplete(
      val finishReason: String,
      val receivedLength: Int,
    ) : ShortTextResult
    data object QuotaExceeded : ShortTextResult
    data object InvalidOrAuthError : ShortTextResult
    data object TransientError : ShortTextResult
  }

  private data class ParsedShortResponse(
    val text: String,
    val finishReason: String,
  )

  suspend fun fetchShortText(
    apiKey: String,
    prompt: String,
    maxChars: Int = 640,
    preferredModel: GeminiModel = GeminiModel.FLASH_LITE,
  ): ShortTextResult = withContext(Dispatchers.IO) {
    val key = apiKey.trim()
    if (key.isEmpty()) return@withContext ShortTextResult.InvalidOrAuthError

    runWithSilentFallback(
      preferredModel = preferredModel,
      shouldFallback = { it is ShortTextResult.QuotaExceeded || it is ShortTextResult.TransientError },
      isQuota = { it is ShortTextResult.QuotaExceeded },
      nonQuotaFailure = { ShortTextResult.TransientError },
    ) { model ->
      val useThinking = model == GeminiModel.FLASH
      val firstAttempt = executeShortTextCall(
        key = key,
        prompt = prompt,
        maxChars = maxChars,
        model = model,
        includeThinkingConfig = useThinking,
      )
      if (firstAttempt.shouldRetryWithoutThinking) {
        executeShortTextCall(
          key = key,
          prompt = prompt,
          maxChars = maxChars,
          model = model,
          includeThinkingConfig = false,
        ).result
      } else {
        firstAttempt.result
      }
    }
  }

  private data class ShortCallOutcome(
    val result: ShortTextResult,
    val shouldRetryWithoutThinking: Boolean = false,
  )

  private fun executeShortTextCall(
    key: String,
    prompt: String,
    maxChars: Int,
    model: GeminiModel,
    includeThinkingConfig: Boolean,
  ): ShortCallOutcome {
    val bodyJson = JSONObject().apply {
      put(
        "contents",
        JSONArray().put(
          JSONObject().put(
            "parts",
            JSONArray().put(JSONObject().put("text", prompt)),
          ),
        ),
      )
      put(
        "generationConfig",
        buildGenerationConfig(
          model = model,
          maxOutputTokens = 1024,
          legacyTemperature = 0.35,
          includeLegacyThinkingBudget = includeThinkingConfig,
        ),
      )
    }

    val request = Request.Builder()
      .url("$BASE_URL/${model.modelId}:generateContent")
      .header("Content-Type", "application/json")
      .header("x-goog-api-key", key)
      .post(bodyJson.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
      .build()

    return try {
      okHttpClient.newCall(request).execute().use { response ->
        val code = response.code
        val bodyStr = response.body?.string().orEmpty()
        when {
          isQuotaOrRateLimit(code, bodyStr) -> ShortCallOutcome(ShortTextResult.QuotaExceeded)
          code == 401 || code == 403 -> ShortCallOutcome(ShortTextResult.InvalidOrAuthError)
          code == 400 -> {
            val lower = bodyStr.lowercase()
            if (includeThinkingConfig && (lower.contains("thinking") || lower.contains("unknown name"))) {
              Log.w("ClimaAiDiag", "EC1 retry without thinkingConfig (HTTP 400)")
              ShortCallOutcome(ShortTextResult.TransientError, shouldRetryWithoutThinking = true)
            } else if (lower.contains("api_key") || lower.contains("api key") ||
              lower.contains("permission") || lower.contains("unauthenticated") ||
              lower.contains("invalid")
            ) {
              ShortCallOutcome(ShortTextResult.InvalidOrAuthError)
            } else {
              ShortCallOutcome(ShortTextResult.TransientError)
            }
          }
          code !in 200..299 -> ShortCallOutcome(ShortTextResult.TransientError)
          else -> {
            val parsed = parseShortTextResponse(bodyStr)
            if (parsed != null && parsed.text.isNotBlank()) {
              val receivedLen = parsed.text.length
              val finishReason = parsed.finishReason
              val isTruncated = finishReason.equals("MAX_TOKENS", ignoreCase = true) ||
                finishReason.equals("LENGTH", ignoreCase = true)
              if (isTruncated) {
                Log.w(
                  "ClimaAiDiag",
                  "EC1 incomplete API reply: receivedLen=$receivedLen finishReason=$finishReason",
                )
                ShortCallOutcome(ShortTextResult.Incomplete(finishReason, receivedLen))
              } else {
                val cleaned = cleanAndClamp(parsed.text, maxChars)
                Log.d(
                  "ClimaAiDiag",
                  "EC1 API reply: receivedLen=$receivedLen finishReason=$finishReason displayedLen=${cleaned.length}",
                )
                ShortCallOutcome(
                  ShortTextResult.Success(
                    text = cleaned,
                    finishReason = finishReason,
                    receivedLength = receivedLen,
                  ),
                )
              }
            } else {
              ShortCallOutcome(ShortTextResult.TransientError)
            }
          }
        }
      }
    } catch (_: IOException) {
      ShortCallOutcome(ShortTextResult.TransientError)
    } catch (_: Throwable) {
      ShortCallOutcome(ShortTextResult.TransientError)
    }
  }

  private fun parseShortTextResponse(rawBody: String): ParsedShortResponse? {
    return try {
      val root = JSONObject(rawBody)
      val candidates = root.optJSONArray("candidates") ?: return null
      if (candidates.length() == 0) return null
      val candidate = candidates.getJSONObject(0)
      val finishReason = candidate.optString("finishReason", "UNKNOWN").ifBlank { "UNKNOWN" }
      val content = candidate.optJSONObject("content") ?: return null
      val parts = content.optJSONArray("parts") ?: return null
      if (parts.length() == 0) return null
      val sb = StringBuilder()
      for (i in 0 until parts.length()) {
        val part = parts.optJSONObject(i) ?: continue
        if (part.optBoolean("thought", false)) continue
        val chunk = part.optString("text")
        if (chunk.isNotEmpty()) sb.append(chunk)
      }
      val combined = sb.toString()
        .trim()
        .removePrefix("```")
        .removeSuffix("```")
        .trim()
      ParsedShortResponse(text = combined, finishReason = finishReason)
    } catch (_: Throwable) {
      null
    }
  }

  private fun extractPlainTextFromGeminiResponse(rawBody: String): String? =
    parseShortTextResponse(rawBody)?.text

  private fun parseGeminiJsonResponse(rawBody: String): AiWeatherAdvice? {
    return try {
      val text = extractPlainTextFromGeminiResponse(rawBody) ?: return null
      val cleanJson = text
        .removePrefix("```json")
        .removePrefix("```")
        .removeSuffix("```")
        .trim()

      val rawAdvice = json.decodeFromString<AiWeatherAdvice>(cleanJson)
      sanitizeAdvice(rawAdvice)
    } catch (_: Throwable) {
      null
    }
  }

  private fun sanitizeAdvice(raw: AiWeatherAdvice): AiWeatherAdvice {
    return AiWeatherAdvice(
      principal = cleanAndClamp(raw.principal, 160),
      lluvia = cleanAndClamp(raw.lluvia, 90),
      viento = cleanAndClamp(raw.viento, 90),
      uv = cleanAndClamp(raw.uv, 90),
      humedad = cleanAndClamp(raw.humedad, 90),
      presion = cleanAndClamp(raw.presion, 90),
      visibilidad = cleanAndClamp(raw.visibilidad, 90),
      sol = cleanAndClamp(raw.sol, 90),
      sensacion = cleanAndClamp(raw.sensacion, 90),
      lluviaDetalle = cleanAndClamp(raw.lluviaDetalle, 180),
      vientoDetalle = cleanAndClamp(raw.vientoDetalle, 180),
      uvDetalle = cleanAndClamp(raw.uvDetalle, 180),
      humedadDetalle = cleanAndClamp(raw.humedadDetalle, 180),
      presionDetalle = cleanAndClamp(raw.presionDetalle, 180),
      visibilidadDetalle = cleanAndClamp(raw.visibilidadDetalle, 180),
      solDetalle = cleanAndClamp(raw.solDetalle, 180),
      sensacionDetalle = cleanAndClamp(raw.sensacionDetalle, 180),
    )
  }

  private fun cleanAndClamp(input: String, maxChars: Int): String {
    val noEmoji = buildString {
      var i = 0
      while (i < input.length) {
        val cp = input.codePointAt(i)
        val count = Character.charCount(cp)
        val isEmoji = cp in 0x1F300..0x1FAFF || cp in 0x2600..0x27BF || cp == 0xFE0F || cp == 0x200D
        if (!isEmoji) appendCodePoint(cp)
        i += count
      }
    }.replace(Regex("\\s+"), " ").trim()

    if (noEmoji.length <= maxChars) return noEmoji
    return noEmoji.take(maxChars - 1).trimEnd() + "…"
  }

  private fun buildAnonymousPrompt(
    snapshot: WeatherSnapshot,
    profile: UserProfile,
    tempUnit: TemperatureUnit,
    windUnit: WindUnit,
  ): String {
    val personalApparentC = snapshot.apparentTempC + profile.personalThermalOffsetC
    val next12h = snapshot.hourly24.take(12).joinToString("; ") { h ->
      "${h.hourLabel}:${UnitFormatter.formatTemp(h.tempC, tempUnit)}(lluvia ${h.rainProbability}%)"
    }
    val departureHourItem = snapshot.hourly24.firstOrNull { it.hour24 == profile.departureHour }
      ?: snapshot.hourly24.firstOrNull()
    val returnHourItem = snapshot.hourly24.firstOrNull { it.hour24 == profile.returnHour }
      ?: snapshot.hourly24.lastOrNull()

    val profileSummary = if (profile.isConfigured) {
      val clothingDesc = profile.clothingAt15C?.apiSummaryEs.orEmpty()
      val commuteDesc = profile.commuteMode?.apiSummaryEs.orEmpty()
      "Perfil anónimo: $clothingDesc. $commuteDesc. Salida ${profile.departureHour}:00, regreso ${profile.returnHour}:00. Ajuste térmico personal: ${profile.personalThermalOffsetC} °C."
    } else {
      "Sin perfil específico: da consejos generales claros para adulto promedio."
    }

    return """
      Eres un asesor de vestimenta y clima para México. Responde en español de México, tono cercano, concreto y accionable, SIN emojis ni signos decorativos.
      Devuelve ÚNICAMENTE un objeto JSON válido con la clave exacta "principal".
      Reglas estrictas:
      - "principal": máximo 155 caracteres (qué ponerse y por qué).
      - Usa ÚNICAMENTE los valores exactos proporcionados abajo. NO inventes, redondees de otra forma ni modifiques ninguna cifra.

      Datos del clima (unidades preferidas ${tempUnit.symbol} y ${windUnit.symbol}):
      - Actual: ${snapshot.conditionLabelEs}, temp ${UnitFormatter.formatTemp(snapshot.currentTempC, tempUnit)}, sensación térmica ${UnitFormatter.formatTemp(snapshot.apparentTempC, tempUnit)}, sensación personal ajustada ${UnitFormatter.formatTemp(personalApparentC, tempUnit)}, máx ${UnitFormatter.formatTemp(snapshot.todayMaxC, tempUnit)}, mín ${UnitFormatter.formatTemp(snapshot.todayMinC, tempUnit)}.
      - Lluvia actual: ${UnitFormatter.formatRainProb(snapshot.rainProbCurrent)} (${UnitFormatter.formatRainMm(snapshot.rainMmCurrent)}). Viento: ${UnitFormatter.formatWind(snapshot.windSpeedKmh, windUnit)}, ráfagas ${UnitFormatter.formatWind(snapshot.windGustsKmh, windUnit)}.
      - UV: ${UnitFormatter.formatUv(snapshot.uvIndex)}, Humedad: ${UnitFormatter.formatHumidity(snapshot.humidityPercent)}, Presión: ${UnitFormatter.formatPressure(snapshot.pressureHpa)}, Visibilidad: ${UnitFormatter.formatVisibility(snapshot.visibilityKm, windUnit)}, Amanecer ${snapshot.sunriseLabel}, Atardecer ${snapshot.sunsetLabel}.
      - Hora de salida (${profile.departureHour}:00): ${departureHourItem?.let { UnitFormatter.formatTemp(it.tempC, tempUnit) + ", lluvia " + it.rainProbability + "%" } ?: "N/D"}.
      - Hora de regreso (${profile.returnHour}:00): ${returnHourItem?.let { UnitFormatter.formatTemp(it.tempC, tempUnit) + ", lluvia " + it.rainProbability + "%" } ?: "N/D"}.
      - Próximas 12 h: $next12h
      - $profileSummary
    """.trimIndent()
  }
}
