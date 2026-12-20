package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.LocalLearningEngine
import com.example.model.ProfileSuggestion
import com.example.model.ThermalResponse
import com.example.ui.components.oneShotWidgetReveal
import com.example.ui.theme.LocalClimaTokens

@Composable
fun EveningCheckInCard(
  onRespond: (ThermalResponse) -> Unit,
  revealedKeys: MutableSet<String>,
  animationsEnabled: Boolean,
  modifier: Modifier = Modifier,
) {
  val tokens = LocalClimaTokens.current
  Surface(
    shape = tokens.shapeHeroCard,
    color = tokens.opaqueHighlightBg,
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp)
      .oneShotWidgetReveal("evening_checkin_card", revealedKeys, animationsEnabled)
      .testTag("evening_checkin_card"),
  ) {
    Column(
      modifier = Modifier.padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = "Cierre del día",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
      )
      Text(
        text = "¿Cómo sentiste la ropa que te recomendé hoy?",
        style = MaterialTheme.typography.titleMedium,
        color = tokens.onCardPrimary,
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        ThermalResponse.entries.forEach { response ->
          FilledTonalButton(
            onClick = { onRespond(response) },
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
              .weight(1f)
              .testTag("checkin_btn_${response.name.lowercase()}"),
          ) {
            Text(
              text = response.labelEs,
              style = MaterialTheme.typography.labelMedium,
              maxLines = 1,
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LearningSummaryCard(
  insights: List<String>,
  learnedDaysCount: Int,
  revealedKeys: MutableSet<String>,
  animationsEnabled: Boolean,
  modifier: Modifier = Modifier,
) {
  val tokens = LocalClimaTokens.current
  val progress = (learnedDaysCount / LocalLearningEngine.TARGET_LEARNING_DAYS.toFloat())
    .coerceIn(0f, 1f)

  Surface(
    shape = tokens.shapeWidgetC,
    color = tokens.opaqueCardBg,
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp)
      .oneShotWidgetReveal("learning_summary_card", revealedKeys, animationsEnabled)
      .testTag("learning_summary_card"),
  ) {
    Column(
      modifier = Modifier.padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = "Lo que he aprendido de ti",
        style = MaterialTheme.typography.titleLarge,
        color = tokens.onCardPrimary,
      )
      insights.forEach { line ->
        Text(
          text = line,
          style = MaterialTheme.typography.bodyMedium,
          color = tokens.onCardSecondary,
        )
      }
      Spacer(Modifier.height(4.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Aprendiendo: $learnedDaysCount de ${LocalLearningEngine.TARGET_LEARNING_DAYS} días",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.primary,
        )
      }
      LinearWavyProgressIndicator(
        progress = { progress },
        modifier = Modifier
          .fillMaxWidth()
          .height(10.dp),
      )
    }
  }
}

@Composable
fun ProfileSuggestionDialog(
  suggestion: ProfileSuggestion,
  onAccept: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Ajustar tu perfil") },
    text = { Text(suggestion.messageEs) },
    confirmButton = {
      Button(
        onClick = onAccept,
        modifier = Modifier.testTag("accept_profile_suggestion"),
      ) {
        Text("Revisar perfil")
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        colors = ButtonDefaults.textButtonColors(),
      ) {
        Text("Ahora no")
      }
    },
  )
}
