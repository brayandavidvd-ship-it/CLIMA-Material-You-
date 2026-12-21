package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.ClothingAt15C
import com.example.model.DailyForecastItem
import com.example.model.HourlyForecastItem
import com.example.model.ThermalResponse
import com.example.model.WeatherConditionKind
import com.example.ui.ClimaUiState
import com.example.ui.components.ClimaBackgroundCanvas
import com.example.ui.components.ClimaPullToRefreshBox
import com.example.ui.components.rememberIsAppResumed
import com.example.ui.components.rememberSystemAnimationsEnabled
import com.example.ui.theme.LocalClimaTokens
import com.example.util.LocationHelper

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ClimaHomeScreen(
  uiState: ClimaUiState,
  revealedWidgetKeys: MutableSet<String>,
  onOpenSettings: () -> Unit,
  onOpenQuickProfile: (ClothingAt15C?) -> Unit,
  onRefreshWeather: () -> Unit,
  onRefreshWeatherForPull: suspend () -> Boolean = { true },
  onAutoRefreshIfStale: () -> Unit = {},
  onUseCurrentLocation: () -> Unit,
  onMarkLocationPrompted: () -> Unit,
  onCityQueryChange: (String) -> Unit,
  onSelectCity: (com.example.model.CitySearchResult) -> Unit,
  onSubmitEveningResponse: (ThermalResponse) -> Unit,
  onDismissSuggestion: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val tokens = LocalClimaTokens.current
  val animationsEnabled = rememberSystemAnimationsEnabled()
  val isResumed = rememberIsAppResumed()
  val listState = rememberLazyListState()
  val snackbarHostState = remember { SnackbarHostState() }

  // D2: Silent auto-refresh on open / return from background when data is older than 15 minutes
  LaunchedEffect(isResumed) {
    if (isResumed) {
      onAutoRefreshIfStale()
    }
  }

  var showCitySheet by rememberSaveable { mutableStateOf(false) }
  var selectedWidget by rememberSaveable { mutableStateOf<WeatherWidgetType?>(null) }
  var selectedWidgetBounds by remember { mutableStateOf<Rect?>(null) }
  var isDetailSheetOpen by remember { mutableStateOf(false) }

  // A3: Single floating menu state for "Por horas" and "10 días"
  var forecastMenuTarget by remember { mutableStateOf<ForecastMenuTarget?>(null) }
  var isForecastMenuOpen by remember { mutableStateOf(false) }
  val visibleHourBounds = remember { mutableStateMapOf<String, Pair<HourlyForecastItem, Rect>>() }
  val visibleDayBounds = remember { mutableStateMapOf<String, Pair<DailyForecastItem, Rect>>() }
  var homeViewportRect by remember { mutableStateOf<Rect?>(null) }
  var hourlyViewportRect by remember { mutableStateOf<Rect?>(null) }
  var dailyViewportRect by remember { mutableStateOf<Rect?>(null) }
  var topBarBoundsInWindow by remember { mutableStateOf<Rect?>(null) }

  var showLocationRationale by rememberSaveable { mutableStateOf(false) }
  var pendingUseLocation by rememberSaveable { mutableStateOf(false) }

  val locationPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestMultiplePermissions(),
  ) { grants ->
    val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
      grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
    onMarkLocationPrompted()
    if (granted) {
      onUseCurrentLocation()
    } else if (!uiState.profile.hasCompletedOnboarding && !uiState.profile.hasSkippedOnboarding && !pendingUseLocation) {
      // First launch flow: after location prompt, open Quick Profile (with Omitir)
      onOpenQuickProfile(null)
    } else {
      onRefreshWeather()
    }
    pendingUseLocation = false
  }

  // First launch flow: show contextual location permission prompt, then Quick Profile
  LaunchedEffect(uiState.locationPrompted) {
    if (!uiState.locationPrompted) {
      if (LocationHelper.hasLocationPermission(context)) {
        onMarkLocationPrompted()
        onUseCurrentLocation()
        if (!uiState.profile.hasCompletedOnboarding && !uiState.profile.hasSkippedOnboarding) {
          onOpenQuickProfile(null)
        }
      } else {
        showLocationRationale = true
      }
    }
  }

  // Scroll collapse progress computed via derivedStateOf + density threshold (no per-frame recomposition!)
  val collapseThresholdPx = with(LocalDensity.current) { 210.dp.toPx() }
  val collapseProgress by remember(collapseThresholdPx) {
    derivedStateOf {
      if (listState.firstVisibleItemIndex > 0) 1f
      else (listState.firstVisibleItemScrollOffset / collapseThresholdPx).coerceIn(0f, 1f)
    }
  }

  val weather = uiState.weather
  val bgKind = weather?.conditionKind ?: WeatherConditionKind.CLEAR_DAY
  val isOverlayActive = selectedWidget != null || showCitySheet || forecastMenuTarget != null
  val isHeroVisible = collapseProgress < 0.96f && !isOverlayActive

  // Single shared ambient clock reused across ALL 8 home widget mini visuals (A2)
  val runWidgetClock = animationsEnabled && isResumed && !showCitySheet && forecastMenuTarget == null
  val ambientPhase: Float = if (runWidgetClock) {
    val widgetTransition = rememberInfiniteTransition(label = "sharedWidgetClock")
    val phase by widgetTransition.animateFloat(
      initialValue = 0f,
      targetValue = 1f,
      animationSpec = infiniteRepeatable(
        animation = tween(durationMillis = 4000, easing = LinearEasing),
        repeatMode = RepeatMode.Restart,
      ),
      label = "sharedWidgetPhase",
    )
    phase
  } else {
    0f
  }

  // Single shared icon clock (seconds modulo 12) for Hourly, Daily10, and ForecastFloatingMenu (C4)
  val runIconClock = animationsEnabled && isResumed && !showCitySheet && selectedWidget == null
  val sharedIconClockSec: Float = if (runIconClock) {
    val iconTransition = rememberInfiniteTransition(label = "sharedIconClock")
    val sec by iconTransition.animateFloat(
      initialValue = 0f,
      targetValue = 12f,
      animationSpec = infiniteRepeatable(
        animation = tween(durationMillis = 12000, easing = LinearEasing),
        repeatMode = RepeatMode.Restart,
      ),
      label = "sharedIconSec",
    )
    sec
  } else {
    0f
  }

  Scaffold(
    containerColor = Color.Transparent,
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    modifier = modifier.fillMaxSize(),
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
    ) {
      // Single Canvas layer background (C2 + E3 organic multi-puff clouds)
      ClimaBackgroundCanvas(
        conditionKind = bgKind,
        weatherCode = weather?.weatherCode ?: 0,
        currentMinutes = weather?.currentMinutes ?: 720,
        isDarkTheme = tokens.isDarkSurface,
        animationsEnabled = animationsEnabled,
        isResumed = isResumed,
        isActive = !isOverlayActive,
        scrollProgressProvider = { collapseProgress },
      )

      when {
        weather == null && uiState.isLoadingWeather -> {
          Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
              LinearWavyProgressIndicator(
                modifier = Modifier.fillMaxWidth(0.5f).height(10.dp),
              )
              Text(
                text = "Consultando el cielo...",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
              )
            }
          }
        }
        weather == null && uiState.weatherErrorEs != null -> {
          Box(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            contentAlignment = Alignment.Center,
          ) {
            Surface(
              shape = tokens.shapeHeroCard,
              color = tokens.opaqueCardBg,
            ) {
              Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                Text(
                  text = uiState.weatherErrorEs,
                  style = MaterialTheme.typography.bodyLarge,
                  color = tokens.onCardPrimary,
                )
                Button(onClick = onRefreshWeather) {
                  Text("Reintentar")
                }
              }
            }
          }
        }
        weather != null -> {
          val widgetPairs = remember { WeatherWidgetType.entries.chunked(2) }
          val cardShapes = remember(tokens) {
            listOf(tokens.shapeWidgetA, tokens.shapeWidgetB, tokens.shapeWidgetC, tokens.shapeWidgetD)
          }

          ClimaPullToRefreshBox(
            enabled = !isOverlayActive,
            animationsEnabled = animationsEnabled,
            isResumed = isResumed,
            canPullFromTop = {
              listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
            },
            onRefresh = {
              val ok = onRefreshWeatherForPull()
              if (!ok) {
                snackbarHostState.showSnackbar(
                  message = "No se pudo actualizar",
                  duration = SnackbarDuration.Short,
                )
              }
            },
          ) {
            LazyColumn(
              state = listState,
              contentPadding = PaddingValues(top = 84.dp, bottom = 28.dp),
              verticalArrangement = Arrangement.spacedBy(14.dp),
              modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .onGloballyPositioned { coords ->
                  homeViewportRect = coords.boundsInWindow()
                }
                .testTag("home_weather_list"),
            ) {
              item(key = "hero_section") {
                HeroWeatherSection(
                  weather = weather,
                  tempUnit = uiState.settings.temperatureUnit,
                  animationsEnabled = animationsEnabled,
                  isResumed = isResumed,
                  isVisible = isHeroVisible,
                  refreshSuccessSeq = uiState.lastRefreshSuccessSeq,
                  collapseProgressProvider = { collapseProgress },
                )
              }

            item(key = "ai_advice_card") {
              AiAdviceHeroCard(
                aiState = uiState.aiState,
                advice = uiState.aiAdvice,
                profile = uiState.profile,
                weather = weather,
                animationsEnabled = animationsEnabled,
              )
            }

            item(key = "hourly_24_strip") {
              HourlyForecastSection(
                hourly24 = weather.hourly24,
                tempUnit = uiState.settings.temperatureUnit,
                animationsEnabled = animationsEnabled,
                isResumed = isResumed && !showCitySheet && selectedWidget == null,
                sharedIconClock = sharedIconClockSec,
                selectedIsoOverride = (forecastMenuTarget as? ForecastMenuTarget.Hour)?.item?.isoTime,
                onHourClick = { item, rect ->
                  forecastMenuTarget = ForecastMenuTarget.Hour(item, rect)
                  isForecastMenuOpen = true
                },
                onBoundsChanged = { key, item, rect ->
                  visibleHourBounds[key] = item to rect
                },
                onBoundsDisposed = { key ->
                  visibleHourBounds.remove(key)
                },
                onViewportBoundsChanged = { rect ->
                  hourlyViewportRect = rect
                },
              )
            }

            item(key = "daily_10_strip") {
              Daily10ForecastSection(
                daily10 = weather.daily10,
                tempUnit = uiState.settings.temperatureUnit,
                animationsEnabled = animationsEnabled,
                isResumed = isResumed && !showCitySheet && selectedWidget == null,
                sharedIconClock = sharedIconClockSec,
                selectedIsoOverride = (forecastMenuTarget as? ForecastMenuTarget.Day)?.item?.isoDate,
                onDayClick = { day, rect ->
                  forecastMenuTarget = ForecastMenuTarget.Day(day, rect)
                  isForecastMenuOpen = true
                },
                onBoundsChanged = { key, day, rect ->
                  visibleDayBounds[key] = day to rect
                },
                onBoundsDisposed = { key ->
                  visibleDayBounds.remove(key)
                },
                onViewportBoundsChanged = { rect ->
                  dailyViewportRect = rect
                },
              )
            }

            if (uiState.showEveningCheckInCard) {
              item(key = "evening_checkin_card") {
                EveningCheckInCard(
                  onRespond = onSubmitEveningResponse,
                  revealedKeys = revealedWidgetKeys,
                  animationsEnabled = animationsEnabled,
                )
              }
            }

            items(
              count = widgetPairs.size,
              key = { idx -> "widget_row_$idx" },
            ) { rowIdx ->
              val pair = widgetPairs[rowIdx]
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                pair.forEachIndexed { colIdx, widgetType ->
                  val shape = cardShapes[(rowIdx * 2 + colIdx) % cardShapes.size]
                  WeatherWidgetCard(
                    type = widgetType,
                    weather = weather,
                    profile = uiState.profile,
                    tempUnit = uiState.settings.temperatureUnit,
                    windUnit = uiState.settings.windUnit,
                    shape = shape,
                    animationsEnabled = animationsEnabled,
                    staggerIndex = colIdx,
                    isResumed = isResumed && !isOverlayActive,
                    ambientPhase = ambientPhase,
                    homeViewportRect = homeViewportRect,
                    onClickWithBounds = { bounds ->
                      selectedWidgetBounds = bounds
                      selectedWidget = widgetType
                      isDetailSheetOpen = true
                    },
                    modifier = Modifier.weight(1f),
                  )
                }
              }
            }

            if (uiState.profile.isConfigured || uiState.history.isNotEmpty()) {
              item(key = "learning_summary_card") {
                LearningSummaryCard(
                  insights = uiState.localInsights,
                  learnedDaysCount = uiState.learnedDaysCount,
                  revealedKeys = revealedWidgetKeys,
                  animationsEnabled = animationsEnabled,
                )
              }
            }
          }
        }
      }
    }

      // E2: Status-bar protection gradient scrim so scrolling cards never cross clock/icons illegibly
      val scrimBaseColor = tokens.opaqueCardBg.copy(alpha = 1f)
      Box(
        modifier = Modifier
          .align(Alignment.TopCenter)
          .fillMaxWidth()
          .graphicsLayer {
            alpha = (0.36f + collapseProgress * 0.64f).coerceIn(0.36f, 1f)
          }
          .background(
            Brush.verticalGradient(
              0.0f to scrimBaseColor,
              0.62f to scrimBaseColor.copy(alpha = 0.96f),
              1.0f to Color.Transparent,
            ),
          )
          .statusBarsPadding()
          .height(64.dp),
      )

      // Fixed top bar & sticky opaque collapsed capsule (E1 + E2 fixed)
      ClimaTopBarAndCapsule(
        cityName = weather?.cityName ?: "Ciudad de México",
        weather = weather,
        advice = uiState.aiAdvice,
        tempUnit = uiState.settings.temperatureUnit,
        collapseProgressProvider = { collapseProgress },
        onCityClick = { showCitySheet = true },
        onSettingsClick = onOpenSettings,
        modifier = Modifier
          .align(Alignment.TopCenter)
          .onGloballyPositioned { coords ->
            topBarBoundsInWindow = coords.boundsInWindow()
          },
      )

      // Expressive top loading indicator when refreshing existing cached weather (C4e)
      if (weather != null && uiState.isLoadingWeather) {
        CircularWavyProgressIndicator(
          modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(top = 68.dp)
            .size(28.dp),
        )
      }

      val isCapsuleVisible = weather != null && collapseProgress > 0.18f
      val capsuleBottomInWindow = if (isCapsuleVisible) topBarBoundsInWindow?.bottom else null

      // A3 + EC3 + C4: Floating anchored mini menu for Hourly & Daily10 capsules
      forecastMenuTarget?.let { activeTarget ->
        if (weather != null) {
          ForecastFloatingMenuOverlay(
            target = activeTarget,
            isOpen = isForecastMenuOpen,
            weather = weather,
            profile = uiState.profile,
            tempUnit = uiState.settings.temperatureUnit,
            windUnit = uiState.settings.windUnit,
            hasApiKey = uiState.settings.hasApiKey,
            apiKey = uiState.settings.geminiApiKey,
            geminiModel = uiState.settings.geminiModel,
            animationsEnabled = animationsEnabled,
            isResumed = isResumed,
            visibleHourBounds = visibleHourBounds,
            visibleDayBounds = visibleDayBounds,
            hourlyViewportRect = hourlyViewportRect,
            dailyViewportRect = dailyViewportRect,
            topObstacleBottomInWindow = capsuleBottomInWindow,
            sharedIconClock = sharedIconClockSec,
            onSwitchTarget = { next ->
              forecastMenuTarget = next
              isForecastMenuOpen = true
            },
            onRequestClose = { isForecastMenuOpen = false },
            onDismissComplete = { forecastMenuTarget = null },
          )
        }
      }

      // C1: Floating anchored menu for widgets (old WidgetDetailContainerOverlay left intact/unused per Rule 3)
      selectedWidget?.let { widgetType ->
        if (weather != null) {
          key(widgetType) {
            WidgetFloatingMenuOverlay(
              type = widgetType,
              originRectInWindow = selectedWidgetBounds,
              isOpen = isDetailSheetOpen,
              weather = weather,
              profile = uiState.profile,
              tempUnit = uiState.settings.temperatureUnit,
              windUnit = uiState.settings.windUnit,
              hasApiKey = uiState.settings.hasApiKey,
              apiKey = uiState.settings.geminiApiKey,
              geminiModel = uiState.settings.geminiModel,
              animationsEnabled = animationsEnabled,
              isResumed = isResumed,
              ambientPhase = ambientPhase,
              topObstacleBottomInWindow = capsuleBottomInWindow,
              onRequestClose = { isDetailSheetOpen = false },
              onDismissComplete = {
                selectedWidget = null
                selectedWidgetBounds = null
              },
            )
          }
        }
      }
    }
  }

  if (showCitySheet) {
    CitySearchSheet(
      query = uiState.cityQuery,
      results = uiState.cityResults,
      isSearching = uiState.isSearchingCities,
      onQueryChange = onCityQueryChange,
      onSelectCity = {
        onSelectCity(it)
        showCitySheet = false
      },
      onUseMyLocation = {
        showCitySheet = false
        if (LocationHelper.hasLocationPermission(context)) {
          onUseCurrentLocation()
        } else {
          pendingUseLocation = true
          locationPermissionLauncher.launch(
            arrayOf(
              Manifest.permission.ACCESS_COARSE_LOCATION,
              Manifest.permission.ACCESS_FINE_LOCATION,
            ),
          )
        }
      },
      onDismiss = { showCitySheet = false },
    )
  }

  if (showLocationRationale) {
    AlertDialog(
      onDismissRequest = {
        showLocationRationale = false
        onMarkLocationPrompted()
        if (!uiState.profile.hasCompletedOnboarding && !uiState.profile.hasSkippedOnboarding) {
          onOpenQuickProfile(null)
        }
      },
      title = { Text("Clima en tu ciudad") },
      text = {
        Text("Si compartes tu ubicación mientras usas Clima, mostraremos el pronóstico local al instante. Si prefieres, puedes buscar cualquier ciudad.")
      },
      confirmButton = {
        Button(
          onClick = {
            showLocationRationale = false
            locationPermissionLauncher.launch(
              arrayOf(
                Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.ACCESS_FINE_LOCATION,
              ),
            )
          },
          modifier = Modifier.testTag("allow_location_button"),
        ) {
          Text("Permitir ubicación")
        }
      },
      dismissButton = {
        TextButton(
          onClick = {
            showLocationRationale = false
            onMarkLocationPrompted()
            if (!uiState.profile.hasCompletedOnboarding && !uiState.profile.hasSkippedOnboarding) {
              onOpenQuickProfile(null)
            }
          },
          modifier = Modifier.testTag("skip_location_button"),
        ) {
          Text("Elegir después")
        }
      },
    )
  }

  uiState.profileSuggestion?.let { suggestion ->
    ProfileSuggestionDialog(
      suggestion = suggestion,
      onAccept = {
        onDismissSuggestion(suggestion.signature)
        onOpenQuickProfile(suggestion.suggestedClothing)
      },
      onDismiss = {
        onDismissSuggestion(suggestion.signature)
      },
    )
  }
}
