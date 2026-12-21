package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.model.ClothingAt15C
import com.example.ui.components.FloatingTestBubble
import com.example.ui.screens.ClimaHomeScreen
import com.example.ui.screens.QuickProfileScreen
import com.example.ui.screens.SettingsScreen
import kotlinx.serialization.Serializable

@Serializable
object HomeRoute

@Serializable
data class QuickProfileRoute(
  val suggestedClothingName: String? = null,
  val fromSettings: Boolean = false,
)

@Serializable
object SettingsRoute

@Composable
fun ClimaNavHost(
  viewModel: ClimaViewModel,
  uiState: ClimaUiState,
) {
  val navController = rememberNavController()

  Box(modifier = Modifier.fillMaxSize()) {
    NavHost(
      navController = navController,
      startDestination = HomeRoute,
    ) {
      composable<HomeRoute> {
        ClimaHomeScreen(
          uiState = uiState,
          revealedWidgetKeys = viewModel.revealedWidgetKeys,
          onOpenSettings = {
            navController.navigate(SettingsRoute) {
              launchSingleTop = true
            }
          },
          onOpenQuickProfile = { suggested ->
            navController.navigate(
              QuickProfileRoute(
                suggestedClothingName = suggested?.name,
                fromSettings = false,
              ),
            ) {
              launchSingleTop = true
            }
          },
          onRefreshWeather = viewModel::refreshWeather,
          onRefreshWeatherForPull = viewModel::refreshWeatherForPull,
          onAutoRefreshIfStale = viewModel::maybeAutoRefreshIfStale,
          onUseCurrentLocation = viewModel::refreshCurrentDeviceLocation,
          onMarkLocationPrompted = viewModel::markLocationPrompted,
          onCityQueryChange = viewModel::onCityQueryChange,
          onSelectCity = viewModel::selectCity,
          onSubmitEveningResponse = viewModel::submitEveningResponse,
          onDismissSuggestion = viewModel::dismissProfileSuggestion,
        )
      }

      composable<QuickProfileRoute> { backStackEntry ->
        val route: QuickProfileRoute = backStackEntry.toRoute()
        val suggested = route.suggestedClothingName?.let { name ->
          runCatching { ClothingAt15C.valueOf(name) }.getOrNull()
        }
        QuickProfileScreen(
          initialProfile = uiState.profile,
          suggestedClothing = suggested,
          fromSettings = route.fromSettings,
          onSaveProfile = viewModel::saveQuickProfile,
          onSkip = viewModel::skipQuickProfile,
          onNavigateBack = { navController.popBackStack() },
        )
      }

      composable<SettingsRoute> {
        SettingsScreen(
          uiState = uiState,
          onNavigateBack = { navController.popBackStack() },
          onOpenProfile = {
            navController.navigate(
              QuickProfileRoute(
                suggestedClothingName = null,
                fromSettings = true,
              ),
            ) {
              launchSingleTop = true
            }
          },
          onTestKey = viewModel::testGeminiKey,
          onSaveKey = viewModel::saveGeminiKey,
          onClearKey = viewModel::clearGeminiKey,
          onResetKeyTest = viewModel::resetKeyTestResult,
          onUpdateGeminiModel = viewModel::updateGeminiModel,
          onUpdateTempUnit = viewModel::updateTemperatureUnit,
          onUpdateWindUnit = viewModel::updateWindUnit,
          onUpdateTheme = viewModel::updateThemePreference,
          onUpdateEveningCheckIn = viewModel::updateEveningCheckIn,
          onUpdateDebugOverride = viewModel::updateDebugOverride,
          onUnlockTestMode = viewModel::unlockTestMode,
          onDisableTestMode = viewModel::disableTestMode,
        )
      }
    }

    // C2: Floating draggable test-mode bubble visible above ALL routes & overlays when enabled
    FloatingTestBubble(
      uiState = uiState,
      onUpdateDebugOverride = viewModel::updateDebugOverride,
      onDisableTestMode = viewModel::disableTestMode,
    )
  }
}
