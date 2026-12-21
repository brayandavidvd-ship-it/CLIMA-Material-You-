package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AiWeatherAdvice
import com.example.model.AppSettings
import com.example.model.ClothingAt15C
import com.example.model.CommuteMode
import com.example.model.GeminiModel
import com.example.model.TemperatureUnit
import com.example.model.ThemePreference
import com.example.model.UserProfile
import com.example.model.WeatherSnapshot
import com.example.model.WindUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.climaDataStore: DataStore<Preferences> by preferencesDataStore(
  name = "clima_preferences",
)

data class SavedLocation(
  val cityName: String = "Ciudad de México",
  val citySubtitle: String = "CDMX, México",
  val latitude: Double = 19.4326,
  val longitude: Double = -99.1332,
  val isCurrentLocation: Boolean = false,
)

data class CachedAiPayload(
  val advice: AiWeatherAdvice,
  val fetchedAtMillis: Long,
  val tempC: Double,
  val rainProb: Int,
  val signature: String,
)

class PreferencesRepository(private val context: Context) {
  private val json = Json { ignoreUnknownKeys = true }

  private object Keys {
    val CLOTHING_15C = stringPreferencesKey("clothing_15c")
    val COMMUTE_MODE = stringPreferencesKey("commute_mode")
    val DEPARTURE_HOUR = intPreferencesKey("departure_hour")
    val DEPARTURE_MINUTE = intPreferencesKey("departure_minute")
    val RETURN_HOUR = intPreferencesKey("return_hour")
    val RETURN_MINUTE = intPreferencesKey("return_minute")
    val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
    val ONBOARDING_SKIPPED = booleanPreferencesKey("onboarding_skipped")
    val PERSONAL_OFFSET_C = intPreferencesKey("personal_offset_c")
    val LOCATION_PROMPTED = booleanPreferencesKey("location_prompted")

    val GEMINI_API_KEY = stringPreferencesKey("gemini_api_key")
    val GEMINI_MODEL = stringPreferencesKey("gemini_model")
    val TEMP_UNIT = stringPreferencesKey("temp_unit")
    val WIND_UNIT = stringPreferencesKey("wind_unit")
    val THEME_PREF = stringPreferencesKey("theme_pref")
    val CHECKIN_ENABLED = booleanPreferencesKey("checkin_enabled")
    val CHECKIN_HOUR = intPreferencesKey("checkin_hour")
    val CHECKIN_MINUTE = intPreferencesKey("checkin_minute")

    val CITY_NAME = stringPreferencesKey("city_name")
    val CITY_SUBTITLE = stringPreferencesKey("city_subtitle")
    val CITY_LAT = doublePreferencesKey("city_lat")
    val CITY_LON = doublePreferencesKey("city_lon")
    val IS_CURRENT_LOC = booleanPreferencesKey("is_current_loc")

    val CACHED_WEATHER_JSON = stringPreferencesKey("cached_weather_json")
    val CACHED_AI_JSON = stringPreferencesKey("cached_ai_json")
    val CACHED_AI_TIME = longPreferencesKey("cached_ai_time")
    val CACHED_AI_TEMP = doublePreferencesKey("cached_ai_temp")
    val CACHED_AI_RAIN = intPreferencesKey("cached_ai_rain")
    val CACHED_AI_SIG = stringPreferencesKey("cached_ai_sig")
    val DISMISSED_SUGGESTION = stringPreferencesKey("dismissed_suggestion")
    val TEST_MODE_UNLOCKED = booleanPreferencesKey("test_mode_unlocked")
  }

  val userProfileFlow: Flow<UserProfile> = context.climaDataStore.data.map { prefs ->
    UserProfile(
      clothingAt15C = prefs[Keys.CLOTHING_15C]?.let { runCatching { ClothingAt15C.valueOf(it) }.getOrNull() },
      commuteMode = prefs[Keys.COMMUTE_MODE]?.let { runCatching { CommuteMode.valueOf(it) }.getOrNull() },
      departureHour = prefs[Keys.DEPARTURE_HOUR] ?: 8,
      departureMinute = prefs[Keys.DEPARTURE_MINUTE] ?: 0,
      returnHour = prefs[Keys.RETURN_HOUR] ?: 18,
      returnMinute = prefs[Keys.RETURN_MINUTE] ?: 0,
      hasCompletedOnboarding = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
      hasSkippedOnboarding = prefs[Keys.ONBOARDING_SKIPPED] ?: false,
      personalThermalOffsetC = (prefs[Keys.PERSONAL_OFFSET_C] ?: 0).coerceIn(
        LocalLearningEngine.MIN_OFFSET_C,
        LocalLearningEngine.MAX_OFFSET_C,
      ),
    )
  }

  val settingsFlow: Flow<AppSettings> = context.climaDataStore.data.map { prefs ->
    AppSettings(
      geminiApiKey = prefs[Keys.GEMINI_API_KEY] ?: "",
      geminiModel = prefs[Keys.GEMINI_MODEL]?.let {
        runCatching { GeminiModel.valueOf(it) }.getOrNull()
      } ?: GeminiModel.FLASH_LITE,
      temperatureUnit = prefs[Keys.TEMP_UNIT]?.let {
        runCatching { TemperatureUnit.valueOf(it) }.getOrNull()
      } ?: TemperatureUnit.CELSIUS,
      windUnit = prefs[Keys.WIND_UNIT]?.let {
        runCatching { WindUnit.valueOf(it) }.getOrNull()
      } ?: WindUnit.KMH,
      themePreference = prefs[Keys.THEME_PREF]?.let {
        runCatching { ThemePreference.valueOf(it) }.getOrNull()
      } ?: ThemePreference.SYSTEM,
      eveningCheckInEnabled = prefs[Keys.CHECKIN_ENABLED] ?: false,
      eveningCheckInHour = prefs[Keys.CHECKIN_HOUR] ?: 19,
      eveningCheckInMinute = prefs[Keys.CHECKIN_MINUTE] ?: 0,
    )
  }

  val savedLocationFlow: Flow<SavedLocation> = context.climaDataStore.data.map { prefs ->
    SavedLocation(
      cityName = prefs[Keys.CITY_NAME] ?: "Ciudad de México",
      citySubtitle = prefs[Keys.CITY_SUBTITLE] ?: "CDMX, México",
      latitude = prefs[Keys.CITY_LAT] ?: 19.4326,
      longitude = prefs[Keys.CITY_LON] ?: -99.1332,
      isCurrentLocation = prefs[Keys.IS_CURRENT_LOC] ?: false,
    )
  }

  val locationPromptedFlow: Flow<Boolean> = context.climaDataStore.data.map { prefs ->
    prefs[Keys.LOCATION_PROMPTED] ?: false
  }

  val cachedAiFlow: Flow<CachedAiPayload?> = context.climaDataStore.data.map { prefs ->
    val raw = prefs[Keys.CACHED_AI_JSON] ?: return@map null
    val advice = runCatching { json.decodeFromString<AiWeatherAdvice>(raw) }.getOrNull() ?: return@map null
    CachedAiPayload(
      advice = advice,
      fetchedAtMillis = prefs[Keys.CACHED_AI_TIME] ?: 0L,
      tempC = prefs[Keys.CACHED_AI_TEMP] ?: 0.0,
      rainProb = prefs[Keys.CACHED_AI_RAIN] ?: 0,
      signature = prefs[Keys.CACHED_AI_SIG] ?: "",
    )
  }

  val dismissedSuggestionFlow: Flow<String?> = context.climaDataStore.data.map { prefs ->
    prefs[Keys.DISMISSED_SUGGESTION]
  }

  val testModeUnlockedFlow: Flow<Boolean> = context.climaDataStore.data.map { prefs ->
    prefs[Keys.TEST_MODE_UNLOCKED] ?: false
  }

  suspend fun markLocationPrompted() {
    context.climaDataStore.edit { it[Keys.LOCATION_PROMPTED] = true }
  }

  suspend fun saveProfile(
    clothing: ClothingAt15C,
    commute: CommuteMode,
    departureHour: Int,
    departureMinute: Int,
    returnHour: Int,
    returnMinute: Int,
    enableEveningCheckIn: Boolean,
  ) {
    val checkInHour = (returnHour + 1) % 24
    context.climaDataStore.edit { prefs ->
      prefs[Keys.CLOTHING_15C] = clothing.name
      prefs[Keys.COMMUTE_MODE] = commute.name
      prefs[Keys.DEPARTURE_HOUR] = departureHour
      prefs[Keys.DEPARTURE_MINUTE] = departureMinute
      prefs[Keys.RETURN_HOUR] = returnHour
      prefs[Keys.RETURN_MINUTE] = returnMinute
      prefs[Keys.ONBOARDING_COMPLETED] = true
      prefs[Keys.ONBOARDING_SKIPPED] = false
      if (enableEveningCheckIn) {
        prefs[Keys.CHECKIN_ENABLED] = true
        prefs[Keys.CHECKIN_HOUR] = checkInHour
        prefs[Keys.CHECKIN_MINUTE] = returnMinute
      }
    }
  }

  suspend fun updateClothingAt15C(clothing: ClothingAt15C) {
    context.climaDataStore.edit { prefs ->
      prefs[Keys.CLOTHING_15C] = clothing.name
    }
  }

  suspend fun skipOnboarding() {
    context.climaDataStore.edit { prefs ->
      prefs[Keys.ONBOARDING_SKIPPED] = true
    }
  }

  suspend fun updatePersonalThermalOffset(offsetC: Int) {
    context.climaDataStore.edit { prefs ->
      prefs[Keys.PERSONAL_OFFSET_C] = offsetC.coerceIn(
        LocalLearningEngine.MIN_OFFSET_C,
        LocalLearningEngine.MAX_OFFSET_C,
      )
    }
  }

  suspend fun saveGeminiApiKey(key: String) {
    context.climaDataStore.edit { prefs ->
      prefs[Keys.GEMINI_API_KEY] = key.trim()
      if (key.isBlank()) {
        prefs.remove(Keys.CACHED_AI_JSON)
        prefs.remove(Keys.CACHED_AI_TIME)
        prefs.remove(Keys.CACHED_AI_SIG)
      }
    }
  }

  suspend fun clearGeminiApiKey() {
    context.climaDataStore.edit { prefs ->
      prefs.remove(Keys.GEMINI_API_KEY)
      prefs.remove(Keys.CACHED_AI_JSON)
      prefs.remove(Keys.CACHED_AI_TIME)
      prefs.remove(Keys.CACHED_AI_TEMP)
      prefs.remove(Keys.CACHED_AI_RAIN)
      prefs.remove(Keys.CACHED_AI_SIG)
    }
  }

  suspend fun updateGeminiModel(model: GeminiModel) {
    context.climaDataStore.edit { it[Keys.GEMINI_MODEL] = model.name }
  }

  suspend fun updateTemperatureUnit(unit: TemperatureUnit) {
    context.climaDataStore.edit { it[Keys.TEMP_UNIT] = unit.name }
  }

  suspend fun updateWindUnit(unit: WindUnit) {
    context.climaDataStore.edit { it[Keys.WIND_UNIT] = unit.name }
  }

  suspend fun updateThemePreference(theme: ThemePreference) {
    context.climaDataStore.edit { it[Keys.THEME_PREF] = theme.name }
  }

  suspend fun updateEveningCheckIn(enabled: Boolean, hour: Int, minute: Int) {
    context.climaDataStore.edit { prefs ->
      prefs[Keys.CHECKIN_ENABLED] = enabled
      prefs[Keys.CHECKIN_HOUR] = hour
      prefs[Keys.CHECKIN_MINUTE] = minute
    }
  }

  suspend fun saveLocation(location: SavedLocation) {
    context.climaDataStore.edit { prefs ->
      prefs[Keys.CITY_NAME] = location.cityName
      prefs[Keys.CITY_SUBTITLE] = location.citySubtitle
      prefs[Keys.CITY_LAT] = location.latitude
      prefs[Keys.CITY_LON] = location.longitude
      prefs[Keys.IS_CURRENT_LOC] = location.isCurrentLocation
    }
  }

  suspend fun saveWeatherCache(snapshot: WeatherSnapshot) {
    val encoded = runCatching { json.encodeToString(snapshot) }.getOrNull() ?: return
    context.climaDataStore.edit { it[Keys.CACHED_WEATHER_JSON] = encoded }
  }

  suspend fun readWeatherCache(): WeatherSnapshot? {
    val raw = context.climaDataStore.data.first()[Keys.CACHED_WEATHER_JSON] ?: return null
    return runCatching { json.decodeFromString<WeatherSnapshot>(raw) }.getOrNull()
  }

  suspend fun saveAiCache(
    advice: AiWeatherAdvice,
    fetchedAtMillis: Long,
    tempC: Double,
    rainProb: Int,
    signature: String,
  ) {
    val encoded = runCatching { json.encodeToString(advice) }.getOrNull() ?: return
    context.climaDataStore.edit { prefs ->
      prefs[Keys.CACHED_AI_JSON] = encoded
      prefs[Keys.CACHED_AI_TIME] = fetchedAtMillis
      prefs[Keys.CACHED_AI_TEMP] = tempC
      prefs[Keys.CACHED_AI_RAIN] = rainProb
      prefs[Keys.CACHED_AI_SIG] = signature
    }
  }

  suspend fun readAiCacheOnce(): CachedAiPayload? = cachedAiFlow.first()

  suspend fun dismissSuggestion(signature: String) {
    context.climaDataStore.edit { it[Keys.DISMISSED_SUGGESTION] = signature }
  }

  suspend fun setTestModeUnlocked(unlocked: Boolean) {
    context.climaDataStore.edit { it[Keys.TEST_MODE_UNLOCKED] = unlocked }
  }
}
