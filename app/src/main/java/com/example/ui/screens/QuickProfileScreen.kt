package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.model.ClothingAt15C
import com.example.model.CommuteMode
import com.example.model.UserProfile
import com.example.ui.components.ClothingIllustration
import com.example.ui.components.CommuteIllustration
import com.example.ui.theme.LocalClimaTokens
import com.example.util.UnitFormatter

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun QuickProfileScreen(
  initialProfile: UserProfile,
  suggestedClothing: ClothingAt15C?,
  fromSettings: Boolean,
  onSaveProfile: (
    clothing: ClothingAt15C,
    commute: CommuteMode,
    departureHour: Int,
    departureMinute: Int,
    returnHour: Int,
    returnMinute: Int,
    autoEnableCheckIn: Boolean,
  ) -> Unit,
  onSkip: () -> Unit,
  onNavigateBack: () -> Unit,
) {
  val context = LocalContext.current
  val tokens = LocalClimaTokens.current

  var step by rememberSaveable { mutableIntStateOf(1) }
  var selectedClothing by rememberSaveable {
    mutableStateOf(suggestedClothing ?: initialProfile.clothingAt15C ?: ClothingAt15C.SWEATER)
  }
  var selectedCommute by rememberSaveable {
    mutableStateOf(initialProfile.commuteMode ?: CommuteMode.WALK)
  }
  var departureHour by rememberSaveable { mutableIntStateOf(initialProfile.departureHour) }
  var departureMinute by rememberSaveable { mutableIntStateOf(initialProfile.departureMinute) }
  var returnHour by rememberSaveable { mutableIntStateOf(initialProfile.returnHour) }
  var returnMinute by rememberSaveable { mutableIntStateOf(initialProfile.returnMinute) }

  var pickingTarget by rememberSaveable { mutableStateOf<String?>(null) }
  var showNotificationRationale by rememberSaveable { mutableStateOf(false) }

  val finalizeProfile = {
    onSaveProfile(
      selectedClothing,
      selectedCommute,
      departureHour,
      departureMinute,
      returnHour,
      returnMinute,
      true,
    )
    onNavigateBack()
  }

  val notifPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
  ) {
    finalizeProfile()
  }

  val handleFinishClick = {
    val needsNotifPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
      ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS,
      ) != PackageManager.PERMISSION_GRANTED
    if (needsNotifPermission) {
      showNotificationRationale = true
    } else {
      finalizeProfile()
    }
  }

  BackHandler(enabled = step > 1) {
    step -= 1
  }

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    modifier = Modifier.fillMaxSize(),
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .statusBarsPadding()
        .navigationBarsPadding()
        .padding(horizontal = 20.dp, vertical = 14.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = {
            if (step > 1) step -= 1 else onNavigateBack()
          },
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = stringResource(R.string.cd_back),
          )
        }
        Text(
          text = "$step de 3",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.primary,
          modifier = Modifier.testTag("profile_step_indicator"),
        )
        TextButton(
          onClick = {
            if (!fromSettings) onSkip()
            onNavigateBack()
          },
          modifier = Modifier.testTag("profile_skip_button"),
        ) {
          Text("Omitir")
        }
      }

      Spacer(Modifier.height(8.dp))
      LinearWavyProgressIndicator(
        progress = { step / 3f },
        modifier = Modifier
          .fillMaxWidth()
          .height(10.dp),
      )
      Spacer(Modifier.height(22.dp))

      AnimatedContent(
        targetState = step,
        label = "quickProfileSteps",
        modifier = Modifier.weight(1f),
      ) { currentStep ->
        Column(
          modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          when (currentStep) {
            1 -> {
              Text(
                text = "A 15 °C, ¿qué te pones normalmente?",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
              )
              Text(
                text = "Esto ajusta la base de abrigo para todas tus recomendaciones.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Spacer(Modifier.height(4.dp))
              ClothingAt15C.entries.forEach { option ->
                val selected = selectedClothing == option
                Surface(
                  onClick = { selectedClothing = option },
                  shape = RoundedCornerShape(30.dp),
                  color = if (selected) tokens.opaqueHighlightBg else tokens.opaqueCardBg,
                  border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                  modifier = Modifier
                    .fillMaxWidth()
                    .testTag("clothing_option_${option.name.lowercase()}"),
                ) {
                  Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    ClothingIllustration(
                      clothing = option,
                      accentColor = if (selected) MaterialTheme.colorScheme.primary else tokens.onCardSecondary,
                      modifier = Modifier.size(64.dp),
                    )
                    Spacer(Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = option.titleEs,
                        style = MaterialTheme.typography.titleLarge,
                        color = tokens.onCardPrimary,
                      )
                      Text(
                        text = option.subtitleEs,
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.onCardSecondary,
                      )
                    }
                  }
                }
              }
            }

            2 -> {
              Text(
                text = "¿Cómo te mueves?",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
              )
              Text(
                text = "El viento y la exposición cambian mucho según tu transporte.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Spacer(Modifier.height(4.dp))
              CommuteMode.entries.chunked(2).forEach { rowModes ->
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  rowModes.forEach { mode ->
                    val selected = selectedCommute == mode
                    Surface(
                      onClick = { selectedCommute = mode },
                      shape = RoundedCornerShape(30.dp),
                      color = if (selected) tokens.opaqueHighlightBg else tokens.opaqueCardBg,
                      border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                      modifier = Modifier
                        .weight(1f)
                        .height(152.dp)
                        .testTag("commute_option_${mode.name.lowercase()}"),
                    ) {
                      Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                      ) {
                        CommuteIllustration(
                          mode = mode,
                          tint = if (selected) MaterialTheme.colorScheme.primary else tokens.onCardPrimary,
                          modifier = Modifier.size(56.dp),
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                          text = mode.titleEs,
                          style = MaterialTheme.typography.titleMedium,
                          color = tokens.onCardPrimary,
                        )
                      }
                    }
                  }
                }
              }
            }

            3 -> {
              Text(
                text = "Tus horarios",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
              )
              Text(
                text = "Revisamos el clima justo cuando sales y cuando regresas a casa.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Spacer(Modifier.height(6.dp))

              SchedulePickerCard(
                label = "Salgo",
                timeText = UnitFormatter.formatHourClock(departureHour, departureMinute),
                onClick = { pickingTarget = "departure" },
                testTag = "pick_departure_time",
              )

              SchedulePickerCard(
                label = "Regreso",
                timeText = UnitFormatter.formatHourClock(returnHour, returnMinute),
                onClick = { pickingTarget = "return" },
                testTag = "pick_return_time",
              )

              Spacer(Modifier.height(8.dp))
              Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.padding(16.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                  )
                  Spacer(Modifier.width(12.dp))
                  Text(
                    text = "Tu perfil se guarda solo en tu celular.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }
        }
      }

      Spacer(Modifier.height(12.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        if (step > 1) {
          FilledTonalButton(
            onClick = { step -= 1 },
            shape = RoundedCornerShape(26.dp),
            modifier = Modifier.height(54.dp),
          ) {
            Text("Atrás")
          }
        }
        Button(
          onClick = {
            if (step < 3) step += 1 else handleFinishClick()
          },
          shape = RoundedCornerShape(26.dp),
          modifier = Modifier
            .weight(1f)
            .height(54.dp)
            .testTag("profile_next_or_done_button"),
        ) {
          Text(if (step < 3) "Siguiente" else "Listo, conóceme")
        }
      }
    }
  }

  pickingTarget?.let { target ->
    val initH = if (target == "departure") departureHour else returnHour
    val initM = if (target == "departure") departureMinute else returnMinute
    val pickerState = rememberTimePickerState(
      initialHour = initH,
      initialMinute = initM,
      is24Hour = true,
    )
    AlertDialog(
      onDismissRequest = { pickingTarget = null },
      title = { Text(if (target == "departure") "Hora de salida" else "Hora de regreso") },
      text = { TimePicker(state = pickerState) },
      confirmButton = {
        Button(
          onClick = {
            if (target == "departure") {
              departureHour = pickerState.hour
              departureMinute = pickerState.minute
            } else {
              returnHour = pickerState.hour
              returnMinute = pickerState.minute
            }
            pickingTarget = null
          },
        ) {
          Text("Aceptar")
        }
      },
      dismissButton = {
        TextButton(onClick = { pickingTarget = null }) {
          Text("Cancelar")
        }
      },
    )
  }

  if (showNotificationRationale) {
    AlertDialog(
      onDismissRequest = {
        showNotificationRationale = false
        finalizeProfile()
      },
      title = { Text("Cierre del día") },
      text = {
        Text("Activaremos un aviso rápido después de tu regreso para preguntarte si tuviste frío o calor y afinar tus consejos.")
      },
      confirmButton = {
        Button(
          onClick = {
            showNotificationRationale = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
              notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
              finalizeProfile()
            }
          },
        ) {
          Text("Permitir aviso")
        }
      },
      dismissButton = {
        TextButton(
          onClick = {
            showNotificationRationale = false
            finalizeProfile()
          },
        ) {
          Text("Ahora no")
        }
      },
    )
  }
}

@Composable
private fun SchedulePickerCard(
  label: String,
  timeText: String,
  onClick: () -> Unit,
  testTag: String,
) {
  val tokens = LocalClimaTokens.current
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(28.dp),
    color = tokens.opaqueCardBg,
    modifier = Modifier
      .fillMaxWidth()
      .testTag(testTag),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          imageVector = Icons.Rounded.Schedule,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(12.dp))
        Text(
          text = label,
          style = MaterialTheme.typography.titleMedium,
          color = tokens.onCardPrimary,
        )
      }
      Text(
        text = timeText,
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.primary,
      )
    }
  }
}
