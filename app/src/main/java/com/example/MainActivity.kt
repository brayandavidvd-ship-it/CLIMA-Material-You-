package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.ClimaNavHost
import com.example.ui.ClimaViewModel
import com.example.ui.theme.ClimaTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    installSplashScreen()
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      val viewModel: ClimaViewModel = viewModel()
      val uiState by viewModel.uiState.collectAsStateWithLifecycle()

      ClimaTheme(themePreference = uiState.settings.themePreference) {
        ClimaNavHost(
          viewModel = viewModel,
          uiState = uiState,
        )
      }
    }
  }
}
