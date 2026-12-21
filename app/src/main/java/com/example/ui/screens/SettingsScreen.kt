package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import com.example.R
import kotlinx.coroutines.launch
import com.example.debug.DebugForcedCondition
import com.example.debug.DebugOverrideState
import com.example.model.GeminiModel
import com.example.model.KeyTestResult
import com.example.model.TemperatureUnit
import com.example.model.ThemePreference
import com.example.model.WindUnit
import com.example.ui.ClimaUiState
import com.example.ui.theme.LocalClimaTokens
import com.example.util.UnitFormatter
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
  uiState: ClimaUiState,
  onNavigateBack: () -> Unit,
  onOpenProfile: () -> Unit,
  onTestKey: (String) -> Unit,
  onSaveKey: (String) -> Unit,
  onClearKey: () -> Unit,
  onResetKeyTest: () -> Unit,
  onUpdateGeminiModel: (GeminiModel) -> Unit,
  onUpdateTempUnit: (TemperatureUnit) -> Unit,
  onUpdateWindUnit: (WindUnit) -> Unit,
  onUpdateTheme: (ThemePreference) -> Unit,
  onUpdateEveningCheckIn: (Boolean, Int, Int) -> Unit,
  onUpdateDebugOverride: ((DebugOverrideState) -> DebugOverrideState) -> Unit,
  onUnlockTestMode: () -> Unit = {},
  onDisableTestMode: () -> Unit = {},
) {
  val context = LocalContext.current
  val tokens = LocalClimaTokens.current
  val haptics = LocalHapticFeedback.current
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()

  var versionTapCount by remember { mutableIntStateOf(0) }
  var lastVersionTapMillis by remember { mutableLongStateOf(0L) }

  var apiKeyInput by rememberSaveable(uiState.settings.geminiApiKey) {
    mutableStateOf(uiState.settings.geminiApiKey)
  }
  var showKeyText by rememberSaveable { mutableStateOf(false) }
  var showCheckInTimePicker by rememberSaveable { mutableStateOf(false) }
  var showNotifDialog by rememberSaveable { mutableStateOf(false) }

  val notifLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
  ) { granted ->
    if (granted) {
      onUpdateEveningCheckIn(
        true,
        uiState.settings.eveningCheckInHour,
        uiState.settings.eveningCheckInMinute,
      )
    }
  }

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("Ajustes") },
        navigationIcon = {
          IconButton(
            onClick = onNavigateBack,
            modifier = Modifier.testTag("settings_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = stringResource(R.string.cd_back),
            )
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = MaterialTheme.colorScheme.background,
        ),
      )
    },
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    containerColor = MaterialTheme.colorScheme.background,
    modifier = Modifier.fillMaxSize(),
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .navigationBarsPadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // 1. Mi perfil
      Surface(
        onClick = onOpenProfile,
        shape = tokens.shapeHeroCard,
        color = tokens.opaqueCardBg,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("settings_profile_card"),
      ) {
        Row(
          modifier = Modifier.padding(20.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f),
          ) {
            Icon(
              imageVector = Icons.Rounded.Person,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(14.dp))
            Column {
              Text(
                text = "Mi perfil",
                style = MaterialTheme.typography.titleMedium,
                color = tokens.onCardPrimary,
              )
              val summary = if (uiState.profile.isConfigured) {
                "${uiState.profile.clothingAt15C?.shortChipEs} · ${uiState.profile.commuteMode?.shortChipEs} · ${UnitFormatter.formatHourClock(uiState.profile.departureHour, uiState.profile.departureMinute)}–${UnitFormatter.formatHourClock(uiState.profile.returnHour, uiState.profile.returnMinute)}"
              } else {
                "Configurar en 3 pasos"
              }
              Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall,
                color = tokens.onCardSecondary,
              )
            }
          }
          Text(
            text = "Editar",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
          )
        }
      }

      // 2. Clave de Gemini
      Surface(
        shape = tokens.shapeForecastStrip,
        color = tokens.opaqueCardBg,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(20.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Rounded.Key,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(10.dp))
            Text(
              text = "Clave de Gemini",
              style = MaterialTheme.typography.titleLarge,
              color = tokens.onCardPrimary,
            )
          }

          Text(
            text = "Para generar los consejos de vestimenta, se envía a la API de Gemini únicamente un resumen anónimo de tu perfil (sin nombre ni identificadores) junto con el pronóstico.",
            style = MaterialTheme.typography.bodySmall,
            color = tokens.onCardSecondary,
          )

          OutlinedTextField(
            value = apiKeyInput,
            onValueChange = {
              apiKeyInput = it
              onResetKeyTest()
            },
            label = { Text("Pega tu clave de API") },
            singleLine = true,
            visualTransformation = if (showKeyText) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
              IconButton(
                onClick = { showKeyText = !showKeyText },
                modifier = Modifier.testTag("toggle_key_visibility"),
              ) {
                Icon(
                  imageVector = if (showKeyText) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                  contentDescription = if (showKeyText) "Ocultar clave" else "Mostrar clave",
                )
              }
            },
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("gemini_key_input"),
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Button(
              onClick = { onTestKey(apiKeyInput) },
              enabled = apiKeyInput.isNotBlank() && uiState.keyTestResult !is KeyTestResult.Testing,
              shape = RoundedCornerShape(22.dp),
              modifier = Modifier
                .weight(1f)
                .testTag("test_gemini_key_button"),
            ) {
              if (uiState.keyTestResult is KeyTestResult.Testing) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
              }
              Text("Probar clave")
            }

            OutlinedButton(
              onClick = {
                apiKeyInput = ""
                onClearKey()
              },
              enabled = uiState.settings.hasApiKey || apiKeyInput.isNotBlank(),
              shape = RoundedCornerShape(22.dp),
              modifier = Modifier.testTag("clear_gemini_key_button"),
            ) {
              Text("Quitar clave")
            }
          }

          if (apiKeyInput.trim() != uiState.settings.geminiApiKey && apiKeyInput.isNotBlank()) {
            FilledTonalButton(
              onClick = { onSaveKey(apiKeyInput) },
              shape = RoundedCornerShape(20.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text("Guardar sin probar")
            }
          }

          val statusMessage: Pair<String, Boolean>? = when (val r = uiState.keyTestResult) {
            KeyTestResult.Idle -> null
            KeyTestResult.Testing -> "Validando clave directamente con Gemini…" to false
            KeyTestResult.Valid -> "Clave válida y guardada." to false
            KeyTestResult.InvalidKey -> "Clave no válida: la API rechazó la autenticación." to true
            KeyTestResult.QuotaExceeded -> "Cuota agotada (429): la clave existe pero superó el límite de uso." to true
            is KeyTestResult.ServerError -> "Error del servidor de Gemini (HTTP ${r.code}). Intenta más tarde." to true
            KeyTestResult.NetworkError -> "Error de red: no se pudo contactar la API de Gemini." to true
          }
          statusMessage?.let { (msg, isError) ->
            Text(
              text = msg,
              style = MaterialTheme.typography.bodySmall,
              color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
              modifier = Modifier.testTag("key_test_status_text"),
            )
          }

          Spacer(Modifier.height(2.dp))
          Text(
            text = "Modelo de IA",
            style = MaterialTheme.typography.titleMedium,
            color = tokens.onCardPrimary,
          )
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            GeminiModel.entries.forEach { model ->
              val selected = uiState.settings.geminiModel == model
              Surface(
                onClick = { onUpdateGeminiModel(model) },
                shape = RoundedCornerShape(20.dp),
                color = if (selected) {
                  MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                } else {
                  tokens.opaqueCardElevatedBg
                },
                border = BorderStroke(
                  width = if (selected) 1.5.dp else 1.dp,
                  color = if (selected) {
                    MaterialTheme.colorScheme.primary
                  } else {
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                  },
                ),
                modifier = Modifier
                  .fillMaxWidth()
                  .sizeIn(minHeight = 48.dp)
                  .testTag("gemini_model_option_${model.name.lowercase()}"),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  RadioButton(
                    selected = selected,
                    onClick = null,
                  )
                  Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                  ) {
                    FlowRow(
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                      verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                      Text(
                        text = model.displayNameEs,
                        style = MaterialTheme.typography.titleSmall,
                        color = tokens.onCardPrimary,
                      )
                      model.badgeEs?.let { badge ->
                        Surface(
                          shape = RoundedCornerShape(12.dp),
                          color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                        ) {
                          Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                          )
                        }
                      }
                    }
                    Text(
                      text = model.descriptionEs,
                      style = MaterialTheme.typography.bodySmall,
                      color = tokens.onCardSecondary,
                    )
                  }
                }
              }
            }
          }
        }
      }

      // 3. Unidades
      Surface(
        shape = tokens.shapeWidgetA,
        color = tokens.opaqueCardBg,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(20.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text(
            text = "Unidades",
            style = MaterialTheme.typography.titleLarge,
            color = tokens.onCardPrimary,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TemperatureUnit.entries.forEach { unit ->
              FilterChip(
                selected = uiState.settings.temperatureUnit == unit,
                onClick = { onUpdateTempUnit(unit) },
                label = { Text(unit.symbol) },
              )
            }
            Spacer(Modifier.width(8.dp))
            WindUnit.entries.forEach { unit ->
              FilterChip(
                selected = uiState.settings.windUnit == unit,
                onClick = { onUpdateWindUnit(unit) },
                label = { Text(unit.symbol) },
              )
            }
          }
        }
      }

      // 4. Cierre del día
      Surface(
        shape = tokens.shapeWidgetB,
        color = tokens.opaqueCardBg,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(20.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Cierre del día",
                style = MaterialTheme.typography.titleLarge,
                color = tokens.onCardPrimary,
              )
              Text(
                text = "Recordatorio diario para afinar tu sensación personal",
                style = MaterialTheme.typography.bodySmall,
                color = tokens.onCardSecondary,
              )
            }
            Switch(
              checked = uiState.settings.eveningCheckInEnabled,
              onCheckedChange = { enabled ->
                if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                  ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                  showNotifDialog = true
                } else {
                  onUpdateEveningCheckIn(
                    enabled,
                    uiState.settings.eveningCheckInHour,
                    uiState.settings.eveningCheckInMinute,
                  )
                }
              },
              modifier = Modifier.testTag("checkin_enabled_switch"),
            )
          }

          if (uiState.settings.eveningCheckInEnabled) {
            FilledTonalButton(
              onClick = { showCheckInTimePicker = true },
              shape = RoundedCornerShape(20.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = "Hora aproximada: ${UnitFormatter.formatHourClock(uiState.settings.eveningCheckInHour, uiState.settings.eveningCheckInMinute)}",
              )
            }
          }
        }
      }

      // 5. Tema
      Surface(
        shape = tokens.shapeWidgetC,
        color = tokens.opaqueCardBg,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(20.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text(
            text = "Tema",
            style = MaterialTheme.typography.titleLarge,
            color = tokens.onCardPrimary,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemePreference.entries.forEach { pref ->
              FilterChip(
                selected = uiState.settings.themePreference == pref,
                onClick = { onUpdateTheme(pref) },
                label = { Text(pref.labelEs) },
              )
            }
          }
        }
      }

      // 6. Modo de prueba SOLO EN DEBUG (inexistente en release)
      if (uiState.debugAvailable) {
        Surface(
          shape = tokens.shapeWidgetD,
          color = tokens.opaqueHighlightBg,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("debug_test_mode_card"),
        ) {
          TestModeControlsContent(
            debugState = uiState.debugState,
            showDisableButton = uiState.testModeUnlocked || !BuildConfig.DEBUG,
            onUpdateDebugOverride = onUpdateDebugOverride,
            onDisableTestMode = {
              versionTapCount = 0
              lastVersionTapMillis = 0L
              onDisableTestMode()
              scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(
                  message = "Modo de pruebas desactivado",
                  duration = SnackbarDuration.Short,
                )
              }
            },
            modifier = Modifier.padding(20.dp),
          )
        }
      }

      // 7. Acerca de
      Surface(
        shape = tokens.shapeWidgetD,
        color = tokens.opaqueCardBg,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(20.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = "Acerca de Clima",
            style = MaterialTheme.typography.titleLarge,
            color = tokens.onCardPrimary,
          )
          Text(
            text = "Datos meteorológicos y geocodificación proporcionados por Open-Meteo (open-meteo.com).",
            style = MaterialTheme.typography.bodySmall,
            color = tokens.onCardSecondary,
          )
          Text(
            text = "Tu perfil, historial de confort y clave personal se almacenan exclusivamente en este dispositivo.",
            style = MaterialTheme.typography.bodySmall,
            color = tokens.onCardSecondary,
          )
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .sizeIn(minHeight = 48.dp)
              .clip(RoundedCornerShape(14.dp))
              .clickable {
                if (uiState.debugAvailable) return@clickable
                val now = System.currentTimeMillis()
                val nextCount = if (now - lastVersionTapMillis > 2000L) 1 else versionTapCount + 1
                lastVersionTapMillis = now
                versionTapCount = nextCount
                when {
                  nextCount in 4..6 -> {
                    val remaining = 7 - nextCount
                    scope.launch {
                      snackbarHostState.currentSnackbarData?.dismiss()
                      snackbarHostState.showSnackbar(
                        message = if (remaining == 1) "Falta 1 toque" else "Faltan $remaining toques",
                        duration = SnackbarDuration.Short,
                      )
                    }
                  }
                  nextCount >= 7 -> {
                    versionTapCount = 0
                    lastVersionTapMillis = 0L
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onUnlockTestMode()
                    scope.launch {
                      snackbarHostState.currentSnackbarData?.dismiss()
                      snackbarHostState.showSnackbar(
                        message = "Modo de pruebas activado",
                        duration = SnackbarDuration.Short,
                      )
                    }
                  }
                }
              }
              .padding(horizontal = 4.dp, vertical = 8.dp)
              .testTag("app_version_row"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "Versión",
              style = MaterialTheme.typography.labelLarge,
              color = tokens.onCardSecondary,
            )
            Text(
              text = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
              style = MaterialTheme.typography.labelLarge,
              color = tokens.onCardPrimary,
            )
          }
        }
      }
    }
  }

  if (showCheckInTimePicker) {
    val pickerState = rememberTimePickerState(
      initialHour = uiState.settings.eveningCheckInHour,
      initialMinute = uiState.settings.eveningCheckInMinute,
      is24Hour = true,
    )
    AlertDialog(
      onDismissRequest = { showCheckInTimePicker = false },
      title = { Text("Hora del cierre del día") },
      text = { TimePicker(state = pickerState) },
      confirmButton = {
        Button(
          onClick = {
            onUpdateEveningCheckIn(true, pickerState.hour, pickerState.minute)
            showCheckInTimePicker = false
          },
        ) {
          Text("Guardar")
        }
      },
      dismissButton = {
        TextButton(onClick = { showCheckInTimePicker = false }) {
          Text("Cancelar")
        }
      },
    )
  }

  if (showNotifDialog) {
    AlertDialog(
      onDismissRequest = { showNotifDialog = false },
      title = { Text("Permiso de notificaciones") },
      text = {
        Text("Clima solo enviará una notificación diaria a la hora que elijas para preguntar si tuviste frío o calor.")
      },
      confirmButton = {
        Button(
          onClick = {
            showNotifDialog = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
              notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
          },
        ) {
          Text("Continuar")
        }
      },
      dismissButton = {
        TextButton(onClick = { showNotifDialog = false }) {
          Text("Cancelar")
        }
      },
    )
  }
}

/**
 * Shared test mode controls rendered inside both SettingsScreen and FloatingTestBubble (C2).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TestModeControlsContent(
  debugState: DebugOverrideState,
  showDisableButton: Boolean,
  onUpdateDebugOverride: ((DebugOverrideState) -> DebugOverrideState) -> Unit,
  onDisableTestMode: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val tokens = LocalClimaTokens.current
  Column(
    modifier = modifier,
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.weight(1f),
      ) {
        Icon(Icons.Rounded.BugReport, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(8.dp))
        Text("Modo de prueba (Debug)", style = MaterialTheme.typography.titleMedium, color = tokens.onCardPrimary)
      }
      Switch(
        checked = debugState.enabled,
        onCheckedChange = { on -> onUpdateDebugOverride { it.copy(enabled = on) } },
        modifier = Modifier.testTag("test_mode_enabled_switch"),
      )
    }

    if (debugState.enabled) {
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        DebugForcedCondition.entries.forEach { cond ->
          FilterChip(
            selected = debugState.condition == cond,
            onClick = { onUpdateDebugOverride { it.copy(condition = cond) } },
            label = { Text(cond.labelEs) },
          )
        }
      }
      Text(
        text = "Hora simulada: ${debugState.forcedHour}:00",
        style = MaterialTheme.typography.labelLarge,
        color = tokens.onCardPrimary,
      )
      Slider(
        value = debugState.forcedHour.toFloat(),
        onValueChange = { v -> onUpdateDebugOverride { it.copy(forcedHour = v.roundToInt()) } },
        valueRange = 0f..23f,
        steps = 22,
      )
    }

    if (showDisableButton) {
      OutlinedButton(
        onClick = onDisableTestMode,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
          .fillMaxWidth()
          .sizeIn(minHeight = 48.dp)
          .testTag("disable_test_mode_button"),
      ) {
        Text("Desactivar modo de pruebas")
      }
    }
  }
}

