package com.example.model

import kotlinx.serialization.Serializable

enum class ClothingAt15C(
  val titleEs: String,
  val subtitleEs: String,
  val shortChipEs: String,
  val apiSummaryEs: String,
) {
  HEAVY_JACKET(
    titleEs = "Chamarra gruesa",
    subtitleEs = "Prefiero abrigarme bien",
    shortChipEs = "Chamarra a 15 °C",
    apiSummaryEs = "Usa chamarra gruesa a 15 °C (muy friolento)",
  ),
  SWEATER(
    titleEs = "Suéter",
    subtitleEs = "Una capa media cómoda",
    shortChipEs = "Suéter a 15 °C",
    apiSummaryEs = "Usa suéter ligero a 15 °C (sensibilidad media)",
  ),
  TSHIRT(
    titleEs = "Playera",
    subtitleEs = "No suelo sentir tanto frío",
    shortChipEs = "Playera a 15 °C",
    apiSummaryEs = "Usa playera a 15 °C (caluroso)",
  ),
}

enum class CommuteMode(
  val titleEs: String,
  val shortChipEs: String,
  val apiSummaryEs: String,
) {
  WALK("A pie", "A pie", "Se traslada a pie (expuesto a viento, sol y lluvia)"),
  MOTO("Moto", "En moto", "Se traslada en motocicleta (mayor sensación de viento y frío)"),
  CAR("Auto", "En auto", "Se traslada en automóvil (menor exposición directa)"),
  TRANSIT("Transporte", "En transporte", "Usa transporte público (caminatas y esperas al exterior)"),
}

enum class TemperatureUnit(val symbol: String) {
  CELSIUS("°C"),
  FAHRENHEIT("°F"),
}

enum class WindUnit(val symbol: String) {
  KMH("km/h"),
  MPH("mph"),
}

enum class ThemePreference(val labelEs: String) {
  SYSTEM("Sistema"),
  LIGHT("Claro"),
  DARK("Oscuro"),
}

enum class ThermalResponse(val labelEs: String) {
  COLD("Tuve frío"),
  OK("Estuvo bien"),
  HOT("Tuve calor"),
}

data class UserProfile(
  val clothingAt15C: ClothingAt15C? = null,
  val commuteMode: CommuteMode? = null,
  val departureHour: Int = 8,
  val departureMinute: Int = 0,
  val returnHour: Int = 18,
  val returnMinute: Int = 0,
  val hasCompletedOnboarding: Boolean = false,
  val hasSkippedOnboarding: Boolean = false,
  val personalThermalOffsetC: Int = 0,
) {
  val isConfigured: Boolean
    get() = clothingAt15C != null && commuteMode != null
}

enum class GeminiModel(
  val modelId: String,
  val displayNameEs: String,
  val badgeEs: String? = null,
  val descriptionEs: String,
) {
  FLASH_LITE(
    modelId = com.example.data.remote.GeminiAdvisorRepository.GEMINI_FLASH_LITE_MODEL,
    displayNameEs = "Gemini 3.5 Flash-Lite",
    badgeEs = "Recomendado",
    descriptionEs = "Más rápido y con mayor límite de uso, ideal para consejos breves del clima.",
  ),
  FLASH(
    modelId = com.example.data.remote.GeminiAdvisorRepository.GEMINI_FLASH_MODEL,
    displayNameEs = "Gemini 3 Flash",
    badgeEs = null,
    descriptionEs = "Útil si buscas respuestas un poco más detalladas.",
  ),
  ;

  val fallback: GeminiModel
    get() = when (this) {
      FLASH_LITE -> FLASH
      FLASH -> FLASH_LITE
    }
}

data class AppSettings(
  val geminiApiKey: String = "",
  val geminiModel: GeminiModel = GeminiModel.FLASH_LITE,
  val temperatureUnit: TemperatureUnit = TemperatureUnit.CELSIUS,
  val windUnit: WindUnit = WindUnit.KMH,
  val themePreference: ThemePreference = ThemePreference.SYSTEM,
  val eveningCheckInEnabled: Boolean = false,
  val eveningCheckInHour: Int = 19,
  val eveningCheckInMinute: Int = 0,
) {
  val hasApiKey: Boolean
    get() = geminiApiKey.trim().isNotEmpty()
}

@Serializable
data class AiWeatherAdvice(
  val principal: String = "",
  val lluvia: String = "",
  val viento: String = "",
  val uv: String = "",
  val humedad: String = "",
  val presion: String = "",
  val visibilidad: String = "",
  val sol: String = "",
  val sensacion: String = "",
  val lluviaDetalle: String = "",
  val vientoDetalle: String = "",
  val uvDetalle: String = "",
  val humedadDetalle: String = "",
  val presionDetalle: String = "",
  val visibilidadDetalle: String = "",
  val solDetalle: String = "",
  val sensacionDetalle: String = "",
)

enum class AiState {
  NO_KEY,
  LOADING,
  READY,
  QUOTA_EXCEEDED,
  ERROR,
}

sealed interface KeyTestResult {
  data object Idle : KeyTestResult
  data object Testing : KeyTestResult
  data object Valid : KeyTestResult
  data object InvalidKey : KeyTestResult
  data object QuotaExceeded : KeyTestResult
  data class ServerError(val code: Int) : KeyTestResult
  data object NetworkError : KeyTestResult
}

data class ProfileSuggestion(
  val suggestedClothing: ClothingAt15C,
  val messageEs: String,
  val signature: String,
)
