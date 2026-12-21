package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ClimaApp
import com.example.data.local.DailyFeedbackEntity
import com.example.data.local.LocalLearningEngine
import com.example.data.local.SavedLocation
import com.example.data.remote.GeminiAdvisorRepository
import com.example.debug.DebugOverrideState
import com.example.model.AiState
import com.example.model.AiWeatherAdvice
import com.example.model.AppSettings
import com.example.model.CitySearchResult
import com.example.model.ClothingAt15C
import com.example.model.CommuteMode
import com.example.model.GeminiModel
import com.example.model.KeyTestResult
import com.example.model.ProfileSuggestion
import com.example.model.TemperatureUnit
import com.example.model.ThemePreference
import com.example.model.ThermalResponse
import com.example.model.UserProfile
import com.example.model.WeatherSnapshot
import com.example.model.WindUnit
import com.example.notifications.EveningCheckInScheduler
import com.example.util.LocationHelper
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class ClimaUiState(
  val weather: WeatherSnapshot? = null,
  val isLoadingWeather: Boolean = true,
  val weatherErrorEs: String? = null,
  val aiState: AiState = AiState.NO_KEY,
  val aiAdvice: AiWeatherAdvice? = null,
  val profile: UserProfile = UserProfile(),
  val settings: AppSettings = AppSettings(),
  val locationPrompted: Boolean = true,
  val history: List<DailyFeedbackEntity> = emptyList(),
  val localInsights: List<String> = emptyList(),
  val learnedDaysCount: Int = 0,
  val showEveningCheckInCard: Boolean = false,
  val profileSuggestion: ProfileSuggestion? = null,
  val keyTestResult: KeyTestResult = KeyTestResult.Idle,
  val cityQuery: String = "",
  val cityResults: List<CitySearchResult> = emptyList(),
  val isSearchingCities: Boolean = false,
  val debugAvailable: Boolean = false,
  val debugState: DebugOverrideState = DebugOverrideState(),
  val testModeUnlocked: Boolean = false,
  val lastRefreshSuccessSeq: Int = 0,
)

private data class DynamicControlState(
  val rawWeather: WeatherSnapshot? = null,
  val isLoadingWeather: Boolean = true,
  val weatherErrorEs: String? = null,
  val aiState: AiState = AiState.NO_KEY,
  val aiAdvice: AiWeatherAdvice? = null,
  val keyTestResult: KeyTestResult = KeyTestResult.Idle,
  val cityQuery: String = "",
  val cityResults: List<CitySearchResult> = emptyList(),
  val isSearchingCities: Boolean = false,
  val lastRefreshSuccessSeq: Int = 0,
)

class ClimaViewModel(application: Application) : AndroidViewModel(application) {
  private val app = application as ClimaApp
  private val prefs = app.preferencesRepository
  private val weatherRepo = app.weatherRepository
  private val geminiRepo = app.geminiAdvisorRepository
  private val feedbackDao = app.database.dailyFeedbackDao()
  private val debugProvider = app.debugOverrideProvider

  private val controlState = MutableStateFlow(DynamicControlState())
  val revealedWidgetKeys = mutableSetOf<String>()

  private var citySearchJob: Job? = null
  private var aiJob: Job? = null

  private val persistedFlow = combine(
    combine(
      prefs.userProfileFlow,
      prefs.settingsFlow,
      prefs.locationPromptedFlow,
      feedbackDao.observeAll(),
      prefs.dismissedSuggestionFlow,
    ) { profile, settings, locPrompted, history, dismissedSig ->
      PersistedBundle(profile, settings, locPrompted, history, dismissedSig, false)
    },
    prefs.testModeUnlockedFlow,
  ) { bundle, testUnlocked ->
    bundle.copy(testModeUnlocked = testUnlocked)
  }

  private val combinedBaseFlow = combine(
    controlState,
    persistedFlow,
    debugProvider.stateFlow,
  ) { ctrl, persisted, debugState ->
    val isTestModeAvailable = debugProvider.isAvailable || persisted.testModeUnlocked
    val effectiveWeather = ctrl.rawWeather?.let {
      if (isTestModeAvailable) debugProvider.applyOverride(it, debugState) else it
    }
    val todayIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    val hasAnsweredToday = persisted.history.any { it.dateIso == todayIso }
    val currentHour = effectiveWeather?.let { it.currentMinutes / 60 }
      ?: Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val showCheckInCard = persisted.profile.isConfigured &&
      !hasAnsweredToday &&
      currentHour >= persisted.profile.returnHour

    val effectiveAiState = if (!persisted.settings.hasApiKey) AiState.NO_KEY else ctrl.aiState
    val effectiveAiAdvice = if (!persisted.settings.hasApiKey) null else ctrl.aiAdvice

    ClimaUiState(
      weather = effectiveWeather,
      isLoadingWeather = ctrl.isLoadingWeather,
      weatherErrorEs = ctrl.weatherErrorEs,
      aiState = effectiveAiState,
      aiAdvice = effectiveAiAdvice,
      profile = persisted.profile,
      settings = persisted.settings,
      locationPrompted = persisted.locPrompted,
      history = persisted.history,
      localInsights = LocalLearningEngine.generateInsights(
        history = persisted.history,
        profile = persisted.profile,
        unit = persisted.settings.temperatureUnit,
      ),
      learnedDaysCount = LocalLearningEngine.learnedDaysCount(persisted.history),
      showEveningCheckInCard = showCheckInCard,
      profileSuggestion = LocalLearningEngine.detectProfileSuggestion(
        history = persisted.history,
        currentClothing = persisted.profile.clothingAt15C,
        dismissedSignature = persisted.dismissedSig,
      ),
      keyTestResult = ctrl.keyTestResult,
      cityQuery = ctrl.cityQuery,
      cityResults = ctrl.cityResults,
      isSearchingCities = ctrl.isSearchingCities,
      debugAvailable = isTestModeAvailable,
      debugState = debugState,
      testModeUnlocked = persisted.testModeUnlocked,
      lastRefreshSuccessSeq = ctrl.lastRefreshSuccessSeq,
    )
  }

  val uiState: StateFlow<ClimaUiState> = combinedBaseFlow.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5000),
    initialValue = ClimaUiState(debugAvailable = debugProvider.isAvailable),
  )

  init {
    bootstrapInitialData()
    observeAiTriggers()
  }

  private fun bootstrapInitialData() {
    viewModelScope.launch {
      val cached = weatherRepo.readCachedWeather()
      if (cached != null) {
        controlState.update { it.copy(rawWeather = cached, isLoadingWeather = false) }
      }
      val cachedAi = prefs.readAiCacheOnce()
      val settings = prefs.settingsFlow.first()
      val profile = prefs.userProfileFlow.first()
      if (settings.hasApiKey && cachedAi != null && cached != null) {
        val currentSig = geminiRepo.buildSignature(
          snapshot = cached,
          profile = profile,
          tempUnit = settings.temperatureUnit,
          windUnit = settings.windUnit,
        )
        if (cachedAi.signature == currentSig) {
          controlState.update { it.copy(aiAdvice = cachedAi.advice, aiState = AiState.READY) }
        }
      }
      val savedLoc = prefs.savedLocationFlow.first()
      if (savedLoc.isCurrentLocation && LocationHelper.hasLocationPermission(app)) {
        refreshCurrentDeviceLocation()
      } else {
        refreshWeather()
      }
    }
  }

  private fun observeAiTriggers() {
    viewModelScope.launch {
      combine(
        prefs.userProfileFlow,
        prefs.settingsFlow,
        controlState,
      ) { profile, settings, ctrl ->
        Triple(profile, settings, ctrl.rawWeather)
      }
        .distinctUntilChanged()
        .collect { (profile, settings, rawWeather) ->
          if (!settings.hasApiKey) {
            aiJob?.cancel()
            controlState.update { it.copy(aiState = AiState.NO_KEY, aiAdvice = null) }
          } else if (rawWeather != null) {
            maybeRefreshAi(rawWeather, profile, settings)
          }
        }
    }
  }

  fun markLocationPrompted() {
    viewModelScope.launch { prefs.markLocationPrompted() }
  }

  fun refreshCurrentDeviceLocation() {
    viewModelScope.launch {
      controlState.update { it.copy(isLoadingWeather = it.rawWeather == null, weatherErrorEs = null) }
      val coords = LocationHelper.fetchCurrentCoordinates(app)
      if (coords != null) {
        val (city, subtitle) = weatherRepo.resolveCityName(coords.latitude, coords.longitude)
        prefs.saveLocation(
          SavedLocation(
            cityName = city,
            citySubtitle = subtitle,
            latitude = coords.latitude,
            longitude = coords.longitude,
            isCurrentLocation = true,
          ),
        )
      }
      refreshWeather()
    }
  }

  fun selectCity(result: CitySearchResult) {
    viewModelScope.launch {
      prefs.saveLocation(
        SavedLocation(
          cityName = result.name,
          citySubtitle = result.subtitle,
          latitude = result.latitude,
          longitude = result.longitude,
          isCurrentLocation = false,
        ),
      )
      controlState.update { it.copy(cityQuery = "", cityResults = emptyList()) }
      refreshWeather()
    }
  }

  private var isRefreshingWeather = false

  fun refreshWeather() {
    viewModelScope.launch {
      performWeatherRefresh(showGlobalLoading = true)
    }
  }

  suspend fun refreshWeatherForPull(): Boolean = performWeatherRefresh(showGlobalLoading = false)

  fun maybeAutoRefreshIfStale(nowMillis: Long = System.currentTimeMillis()) {
    val state = uiState.value
    val snapshot = controlState.value.rawWeather ?: return
    val isForcedByTestMode = state.debugAvailable && state.debugState.enabled
    if (isForcedByTestMode || isRefreshingWeather) return
    if (shouldAutoRefresh(snapshot.fetchedAtMillis, nowMillis)) {
      viewModelScope.launch {
        performWeatherRefresh(showGlobalLoading = false)
      }
    }
  }

  private suspend fun performWeatherRefresh(showGlobalLoading: Boolean): Boolean {
    if (isRefreshingWeather) return false
    isRefreshingWeather = true
    return try {
      val location = prefs.savedLocationFlow.first()
      if (showGlobalLoading) {
        controlState.update { it.copy(isLoadingWeather = it.rawWeather == null, weatherErrorEs = null) }
      }
      val res = weatherRepo.fetchWeather(location)
      res.fold(
        onSuccess = { snapshot ->
          controlState.update {
            it.copy(
              rawWeather = snapshot,
              isLoadingWeather = false,
              weatherErrorEs = null,
              lastRefreshSuccessSeq = it.lastRefreshSuccessSeq + 1,
            )
          }
          true
        },
        onFailure = {
          controlState.update {
            it.copy(
              isLoadingWeather = false,
              weatherErrorEs = if (it.rawWeather == null) {
                "No pudimos cargar el pronóstico. Revisa tu conexión."
              } else {
                null
              },
            )
          }
          false
        },
      )
    } finally {
      isRefreshingWeather = false
    }
  }

  companion object {
    const val AUTO_REFRESH_STALE_MS = 15L * 60L * 1000L

    internal fun shouldAutoRefresh(fetchedAtMillis: Long, nowMillis: Long): Boolean {
      if (fetchedAtMillis <= 0L) return false
      return (nowMillis - fetchedAtMillis) > AUTO_REFRESH_STALE_MS
    }
  }

  private fun maybeRefreshAi(
    snapshot: WeatherSnapshot,
    profile: UserProfile,
    settings: AppSettings,
  ) {
    if (!settings.hasApiKey) return
    val signature = geminiRepo.buildSignature(
      snapshot = snapshot,
      profile = profile,
      tempUnit = settings.temperatureUnit,
      windUnit = settings.windUnit,
    )

    aiJob?.cancel()
    aiJob = viewModelScope.launch {
      val cached = prefs.readAiCacheOnce()
      val validCached = cached?.takeIf { it.signature == signature }
      if (validCached != null) {
        controlState.update { it.copy(aiAdvice = validCached.advice, aiState = AiState.READY) }
      }
      if (!geminiRepo.shouldRefreshAdvice(validCached, snapshot, signature)) {
        return@launch
      }

      controlState.update { it.copy(aiState = AiState.LOADING) }
      when (val result = geminiRepo.fetchAdvice(
        apiKey = settings.geminiApiKey,
        snapshot = snapshot,
        profile = profile,
        tempUnit = settings.temperatureUnit,
        windUnit = settings.windUnit,
        preferredModel = settings.geminiModel,
      )) {
        is GeminiAdvisorRepository.AdviceFetchResult.Success -> {
          prefs.saveAiCache(
            advice = result.advice,
            fetchedAtMillis = System.currentTimeMillis(),
            tempC = snapshot.currentTempC,
            rainProb = snapshot.rainProbCurrent,
            signature = signature,
          )
          controlState.update { it.copy(aiAdvice = result.advice, aiState = AiState.READY) }
        }
        GeminiAdvisorRepository.AdviceFetchResult.QuotaExceeded -> {
          controlState.update {
            it.copy(
              aiState = AiState.QUOTA_EXCEEDED,
              aiAdvice = validCached?.advice,
            )
          }
        }
        GeminiAdvisorRepository.AdviceFetchResult.InvalidOrAuthError,
        GeminiAdvisorRepository.AdviceFetchResult.TransientError -> {
          controlState.update {
            it.copy(
              aiState = if (validCached != null) AiState.READY else AiState.ERROR,
              aiAdvice = validCached?.advice,
            )
          }
        }
      }
    }
  }

  fun onCityQueryChange(query: String) {
    controlState.update { it.copy(cityQuery = query) }
    citySearchJob?.cancel()
    if (query.trim().length < 2) {
      controlState.update { it.copy(cityResults = emptyList(), isSearchingCities = false) }
      return
    }
    citySearchJob = viewModelScope.launch {
      delay(280)
      controlState.update { it.copy(isSearchingCities = true) }
      val result = weatherRepo.searchCities(query)
      controlState.update {
        it.copy(
          cityResults = result.getOrDefault(emptyList()),
          isSearchingCities = false,
        )
      }
    }
  }

  fun saveQuickProfile(
    clothing: ClothingAt15C,
    commute: CommuteMode,
    departureHour: Int,
    departureMinute: Int,
    returnHour: Int,
    returnMinute: Int,
    autoEnableCheckIn: Boolean,
  ) {
    viewModelScope.launch {
      val existingSettings = prefs.settingsFlow.first()
      val shouldEnable = autoEnableCheckIn || existingSettings.eveningCheckInEnabled
      prefs.saveProfile(
        clothing = clothing,
        commute = commute,
        departureHour = departureHour,
        departureMinute = departureMinute,
        returnHour = returnHour,
        returnMinute = returnMinute,
        enableEveningCheckIn = autoEnableCheckIn,
      )
      if (shouldEnable) {
        val h = if (autoEnableCheckIn) (returnHour + 1) % 24 else existingSettings.eveningCheckInHour
        val m = if (autoEnableCheckIn) returnMinute else existingSettings.eveningCheckInMinute
        EveningCheckInScheduler.scheduleNext(app, h, m)
      }
    }
  }

  fun skipQuickProfile() {
    viewModelScope.launch { prefs.skipOnboarding() }
  }

  fun submitEveningResponse(response: ThermalResponse) {
    viewModelScope.launch {
      val state = uiState.value
      val weather = state.weather
      val profile = state.profile
      val depItem = weather?.hourly24?.firstOrNull { it.hour24 == profile.departureHour }
      val depTempC = depItem?.tempC ?: weather?.currentTempC ?: 18.0
      val depWind = depItem?.windSpeedKmh ?: weather?.windSpeedKmh ?: 10.0
      val recommended = state.aiAdvice?.principal?.takeIf { it.isNotBlank() }
        ?: profile.clothingAt15C?.titleEs
        ?: "Recomendación general"
      val todayIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
      val already = feedbackDao.getByDateOnce(todayIso)
      if (already == null) {
        feedbackDao.upsert(
          DailyFeedbackEntity(
            dateIso = todayIso,
            departureTempC = depTempC,
            departureWindKmh = depWind,
            recommendedOutfit = recommended,
            responseName = response.name,
            timestampMillis = System.currentTimeMillis(),
          ),
        )
        val nextOffset = LocalLearningEngine.nextPersonalOffset(
          profile.personalThermalOffsetC,
          response,
        )
        prefs.updatePersonalThermalOffset(nextOffset)
      }
    }
  }

  fun dismissProfileSuggestion(signature: String) {
    viewModelScope.launch { prefs.dismissSuggestion(signature) }
  }

  fun testGeminiKey(rawKey: String) {
    viewModelScope.launch {
      controlState.update { it.copy(keyTestResult = KeyTestResult.Testing) }
      val result = geminiRepo.testApiKey(rawKey, uiState.value.settings.geminiModel)
      controlState.update { it.copy(keyTestResult = result) }
      if (result is KeyTestResult.Valid) {
        prefs.saveGeminiApiKey(rawKey)
      }
    }
  }

  fun saveGeminiKey(rawKey: String) {
    viewModelScope.launch {
      prefs.saveGeminiApiKey(rawKey)
      controlState.update { it.copy(keyTestResult = KeyTestResult.Idle) }
    }
  }

  fun clearGeminiKey() {
    viewModelScope.launch {
      aiJob?.cancel()
      prefs.clearGeminiApiKey()
      controlState.update {
        it.copy(
          aiState = AiState.NO_KEY,
          aiAdvice = null,
          keyTestResult = KeyTestResult.Idle,
        )
      }
    }
  }

  fun resetKeyTestResult() {
    controlState.update { it.copy(keyTestResult = KeyTestResult.Idle) }
  }

  fun updateGeminiModel(model: GeminiModel) {
    viewModelScope.launch { prefs.updateGeminiModel(model) }
  }

  fun updateTemperatureUnit(unit: TemperatureUnit) {
    viewModelScope.launch { prefs.updateTemperatureUnit(unit) }
  }

  fun updateWindUnit(unit: WindUnit) {
    viewModelScope.launch { prefs.updateWindUnit(unit) }
  }

  fun updateThemePreference(pref: ThemePreference) {
    viewModelScope.launch { prefs.updateThemePreference(pref) }
  }

  fun updateEveningCheckIn(enabled: Boolean, hour: Int, minute: Int) {
    viewModelScope.launch {
      prefs.updateEveningCheckIn(enabled, hour, minute)
      if (enabled && uiState.value.profile.isConfigured) {
        EveningCheckInScheduler.scheduleNext(app, hour, minute)
      } else {
        EveningCheckInScheduler.cancel(app)
      }
    }
  }

  fun updateDebugOverride(transform: (DebugOverrideState) -> DebugOverrideState) {
    debugProvider.update(transform)
  }

  fun unlockTestMode() {
    viewModelScope.launch {
      prefs.setTestModeUnlocked(true)
    }
  }

  fun disableTestMode() {
    viewModelScope.launch {
      debugProvider.update { it.copy(enabled = false) }
      prefs.setTestModeUnlocked(false)
    }
  }

  private data class PersistedBundle(
    val profile: UserProfile,
    val settings: AppSettings,
    val locPrompted: Boolean,
    val history: List<DailyFeedbackEntity>,
    val dismissedSig: String?,
    val testModeUnlocked: Boolean,
  )
}
