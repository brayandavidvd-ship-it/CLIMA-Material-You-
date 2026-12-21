package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.model.AiState
import com.example.model.AiWeatherAdvice
import com.example.model.DailyForecastItem
import com.example.model.HourlyForecastItem
import com.example.model.TemperatureUnit
import com.example.model.UserProfile
import com.example.model.WeatherSnapshot
import com.example.ui.components.ClimaMotion
import com.example.ui.components.HeroOrganicBackdrop
import com.example.ui.components.HeroWeatherModel
import com.example.ui.components.WeatherConditionIcon
import com.example.ui.components.rememberPressMorphState
import com.example.ui.components.staggeredViewportEntry
import com.example.ui.theme.LocalClimaTokens
import com.example.ui.theme.OutfitFontFamily
import com.example.util.UnitFormatter
import kotlinx.coroutines.delay

@Composable
fun ClimaTopBarAndCapsule(
  cityName: String,
  weather: WeatherSnapshot?,
  advice: AiWeatherAdvice?,
  tempUnit: TemperatureUnit,
  collapseProgressProvider: () -> Float,
  onCityClick: () -> Unit,
  onSettingsClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val tokens = LocalClimaTokens.current
  // E1 fix: gate composition and Z-order strictly by scroll progress so the invisible
  // collapsed capsule Surface can never sit on top of and intercept taps on the Settings button.
  val showExpanded by remember(collapseProgressProvider) {
    derivedStateOf { collapseProgressProvider() < 0.72f }
  }
  val expandedInteractive by remember(collapseProgressProvider) {
    derivedStateOf { collapseProgressProvider() < 0.45f }
  }
  val showCapsule by remember(collapseProgressProvider) {
    derivedStateOf { weather != null && collapseProgressProvider() > 0.18f }
  }
  val capsuleInteractive by remember(collapseProgressProvider) {
    derivedStateOf { weather != null && collapseProgressProvider() >= 0.45f }
  }

  Box(
    modifier = modifier
      .fillMaxWidth()
      .statusBarsPadding()
      .padding(horizontal = 16.dp, vertical = 10.dp),
  ) {
    // Expanded Top Bar (always on top while collapseProgress < 0.45)
    if (showExpanded) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .zIndex(if (expandedInteractive) 1f else 0f)
          .graphicsLayer {
            val p = collapseProgressProvider()
            alpha = (1f - p * 1.45f).coerceIn(0f, 1f)
            translationY = -p * 18f
          },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(
          onClick = onCityClick,
          enabled = expandedInteractive,
          shape = RoundedCornerShape(28.dp),
          color = tokens.opaqueCardBg,
          modifier = Modifier
            .sizeIn(minHeight = 48.dp)
            .testTag("city_picker_chip"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Rounded.LocationOn,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
              text = cityName,
              style = MaterialTheme.typography.titleMedium,
              color = tokens.onCardPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(4.dp))
            Icon(
              imageVector = Icons.Rounded.KeyboardArrowDown,
              contentDescription = stringResource(R.string.cd_city_picker),
              tint = tokens.onCardSecondary,
              modifier = Modifier.size(18.dp),
            )
          }
        }

        Surface(
          shape = CircleShape,
          color = tokens.opaqueCardBg,
        ) {
          IconButton(
            onClick = onSettingsClick,
            enabled = expandedInteractive,
            modifier = Modifier
              .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
              .testTag("settings_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Settings,
              contentDescription = stringResource(R.string.cd_settings),
              tint = tokens.onCardPrimary,
              modifier = Modifier.size(22.dp),
            )
          }
        }
      }
    }

    // Sticky Collapsed Capsule: strictly opaque (E2) and only composed when visible (E1)
    if (showCapsule && weather != null) {
      val miniSummary = buildMiniSummary(weather, advice)
      Surface(
        shape = RoundedCornerShape(32.dp),
        color = tokens.opaqueCardBg.copy(alpha = 1f),
        tonalElevation = 0.dp,
        shadowElevation = 6.dp,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
        modifier = Modifier
          .fillMaxWidth()
          .zIndex(if (capsuleInteractive) 1f else 0f)
          .graphicsLayer {
            val p = collapseProgressProvider()
            alpha = ((p - 0.18f) / 0.24f).coerceIn(0f, 1f)
            val s = 0.92f + 0.08f * p
            scaleX = s
            scaleY = s
            translationY = (1f - p) * 20f
          },
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Surface(
            onClick = onCityClick,
            enabled = capsuleInteractive,
            shape = RoundedCornerShape(24.dp),
            color = Color.Transparent,
            modifier = Modifier
              .weight(1f)
              .sizeIn(minHeight = 48.dp),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              WeatherConditionIcon(
                weatherCode = weather.weatherCode,
                isDay = weather.isDay,
                modifier = Modifier.size(28.dp),
              )
              Spacer(Modifier.width(10.dp))
              Text(
                text = UnitFormatter.formatTemp(weather.currentTempC, tempUnit),
                fontFamily = OutfitFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                color = tokens.onCardPrimary,
              )
              Spacer(Modifier.width(10.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = weather.cityName,
                  style = MaterialTheme.typography.labelLarge,
                  color = tokens.onCardPrimary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = miniSummary,
                  style = MaterialTheme.typography.bodySmall,
                  color = tokens.onCardSecondary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }

          IconButton(
            onClick = onSettingsClick,
            enabled = capsuleInteractive,
            modifier = Modifier
              .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
              .testTag("capsule_settings_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Settings,
              contentDescription = stringResource(R.string.cd_settings),
              tint = tokens.onCardPrimary,
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }
    }
  }
}

private fun buildMiniSummary(weather: WeatherSnapshot, advice: AiWeatherAdvice?): String {
  val cond = weather.conditionLabelEs
  val shortTip = advice?.principal
    ?.substringBefore(".")
    ?.substringBefore(",")
    ?.trim()
    ?.takeIf { it.isNotBlank() && it.length <= 36 }
  return if (shortTip != null) "$cond · $shortTip" else cond
}

@Composable
fun HeroWeatherSection(
  weather: WeatherSnapshot,
  tempUnit: TemperatureUnit,
  animationsEnabled: Boolean,
  isResumed: Boolean = true,
  isVisible: Boolean = true,
  refreshSuccessSeq: Int = 0,
  collapseProgressProvider: () -> Float,
  modifier: Modifier = Modifier,
) {
  val tokens = LocalClimaTokens.current
  // D3: Recompute relative "actualizado" text every minute ONLY while visible & resumed.
  var nowMillis by remember(weather.fetchedAtMillis) { mutableLongStateOf(System.currentTimeMillis()) }
  LaunchedEffect(weather.fetchedAtMillis, isVisible, isResumed) {
    nowMillis = System.currentTimeMillis()
    if (!isVisible || !isResumed) return@LaunchedEffect
    while (true) {
      delay(60_000L)
      nowMillis = System.currentTimeMillis()
    }
  }
  val updatedText = remember(weather.fetchedAtMillis, nowMillis) {
    UnitFormatter.formatRelativeUpdatedEs(weather.fetchedAtMillis, nowMillis)
  }
  val clockRotation = remember { Animatable(0f) }
  LaunchedEffect(refreshSuccessSeq, animationsEnabled) {
    if (refreshSuccessSeq > 0 && animationsEnabled) {
      clockRotation.snapTo(0f)
      clockRotation.animateTo(
        targetValue = 360f,
        animationSpec = ClimaMotion.spatialSpring(dampingRatio = 0.68f, stiffness = 240f),
      )
    }
  }
  val shouldFloatModel = animationsEnabled && isResumed && isVisible
  val modelFloatDp = if (shouldFloatModel) {
    val inf = rememberInfiniteTransition(label = "heroModelFloat")
    val dy by inf.animateFloat(
      initialValue = -3f,
      targetValue = 3f,
      animationSpec = infiniteRepeatable(
        animation = tween(durationMillis = 3200, easing = FastOutSlowInEasing),
        repeatMode = RepeatMode.Reverse,
      ),
      label = "heroModelDy",
    )
    dy
  } else {
    0f
  }

  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 20.dp, vertical = 10.dp)
      .graphicsLayer {
        val p = collapseProgressProvider()
        alpha = (1f - p * 1.15f).coerceIn(0f, 1f)
        val scale = 1f - p * 0.14f
        scaleX = scale
        scaleY = scale
        translationY = -p * 24f
      },
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    // C3: Priority order for compact screens:
    // 1) Shift temperature block down up to 20dp first to preserve ~112dp model.
    // 2) Only shrink model down toward 96dp min if available width is still tight.
    BoxWithConstraints(
      contentAlignment = Alignment.TopCenter,
      modifier = Modifier
        .fillMaxWidth()
        .widthIn(max = 340.dp),
    ) {
      val isCompactWidth = maxWidth < 316.dp
      val tempShiftDownDp = if (maxWidth < 360.dp) 20.dp else 18.dp
      val modelSizeDp = when {
        maxWidth < 292.dp -> 96.dp
        isCompactWidth -> 104.dp
        else -> 112.dp
      }

      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(236.dp + tempShiftDownDp),
      ) {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .align(Alignment.BottomCenter)
            .size(236.dp),
        ) {
          HeroOrganicBackdrop(
            conditionKind = weather.conditionKind,
            animationsEnabled = animationsEnabled,
            isResumed = isResumed,
            isVisible = isVisible,
            modifier = Modifier.size(230.dp),
          )
          AnimatedContent(
            targetState = UnitFormatter.formatTemp(weather.currentTempC, tempUnit),
            transitionSpec = {
              if (animationsEnabled) fadeIn(tween(240)) togetherWith fadeOut(tween(180))
              else fadeIn(tween(0)) togetherWith fadeOut(tween(0))
            },
            label = "heroTempCrossfade",
          ) { tempText ->
            Text(
              text = tempText,
              fontFamily = OutfitFontFamily,
              fontWeight = FontWeight.SemiBold,
              fontSize = 118.sp,
              lineHeight = 118.sp,
              letterSpacing = (-4).sp,
              color = Color.White,
              modifier = Modifier.testTag("hero_temperature"),
            )
          }
        }

        // Flat geometric animated weather model overlapping top-right edge without clipping
        Box(
          modifier = Modifier
            .align(Alignment.TopEnd)
            .offset(x = 4.dp, y = (-4).dp)
            .size(modelSizeDp)
            .zIndex(2f)
            .graphicsLayer {
              val p = collapseProgressProvider()
              translationY = modelFloatDp.dp.toPx() - p * 20f
              val s = (1f - p * 0.35f).coerceIn(0.6f, 1f)
              scaleX = s
              scaleY = s
              alpha = (1f - p * 1.4f).coerceIn(0f, 1f)
            }
            .clearAndSetSemantics { }
            .testTag("hero_weather_model"),
        ) {
          HeroWeatherModel(
            weatherCode = weather.weatherCode,
            isDay = weather.isDay,
            animationsEnabled = animationsEnabled,
            isResumed = isResumed,
            isVisible = isVisible,
            modifier = Modifier.size(modelSizeDp),
          )
        }
      }
    }

    Spacer(Modifier.height(6.dp))
    // C3: Condition label centered cleanly with no duplicate icon next to it
    AnimatedContent(
      targetState = weather.conditionLabelEs,
      transitionSpec = {
        if (animationsEnabled) fadeIn(tween(220)) togetherWith fadeOut(tween(160))
        else fadeIn(tween(0)) togetherWith fadeOut(tween(0))
      },
      label = "heroCondCrossfade",
    ) { label ->
      Text(
        text = label,
        style = MaterialTheme.typography.headlineSmall,
        color = Color.White,
        modifier = Modifier.testTag("hero_condition_label"),
      )
    }

    Spacer(Modifier.height(12.dp))
    // D3: Máx/Mín chips + discrete "actualizado" badge aligned to right edge
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
      val fitsInline = maxWidth >= 380.dp
      val chipsRow: @Composable () -> Unit = {
        Row(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(
            shape = RoundedCornerShape(24.dp),
            color = tokens.opaqueCardBg,
          ) {
            Text(
              text = "Máx ${UnitFormatter.formatTemp(weather.todayMaxC, tempUnit)}",
              style = MaterialTheme.typography.labelLarge,
              color = tokens.onCardPrimary,
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            )
          }
          Surface(
            shape = RoundedCornerShape(24.dp),
            color = tokens.opaqueCardBg,
          ) {
            Text(
              text = "Mín ${UnitFormatter.formatTemp(weather.todayMinC, tempUnit)}",
              style = MaterialTheme.typography.labelLarge,
              color = tokens.onCardSecondary,
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            )
          }
        }
      }

      val updatedBadge: @Composable () -> Unit = {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          modifier = Modifier.testTag("hero_updated_badge"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Schedule,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.72f),
            modifier = Modifier
              .size(13.dp)
              .graphicsLayer { rotationZ = clockRotation.value },
          )
          AnimatedContent(
            targetState = updatedText,
            transitionSpec = {
              if (animationsEnabled) fadeIn(tween(220)) togetherWith fadeOut(tween(160))
              else fadeIn(tween(0)) togetherWith fadeOut(tween(0))
            },
            label = "updatedTextCrossfade",
          ) { text ->
            Text(
              text = text,
              style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
              color = Color.White.copy(alpha = 0.72f),
              maxLines = 1,
            )
          }
        }
      }

      if (fitsInline) {
        Box(modifier = Modifier.fillMaxWidth()) {
          Box(modifier = Modifier.align(Alignment.Center)) { chipsRow() }
          Box(modifier = Modifier.align(Alignment.CenterEnd)) { updatedBadge() }
        }
      } else {
        Column(
          modifier = Modifier.fillMaxWidth(),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          chipsRow()
          Box(modifier = Modifier.fillMaxWidth()) {
            Box(modifier = Modifier.align(Alignment.CenterEnd)) { updatedBadge() }
          }
        }
      }
    }
  }
}

@Composable
fun AiAdviceHeroCard(
  aiState: AiState,
  advice: AiWeatherAdvice?,
  profile: UserProfile,
  weather: WeatherSnapshot,
  animationsEnabled: Boolean,
  modifier: Modifier = Modifier,
) {
  val tokens = LocalClimaTokens.current
  val hasContent = aiState != AiState.NO_KEY &&
    (advice?.principal?.isNotBlank() == true || aiState == AiState.LOADING || aiState == AiState.QUOTA_EXCEEDED)

  AnimatedVisibility(
    visible = hasContent,
    enter = fadeIn() + expandVertically(),
    exit = fadeOut() + shrinkVertically(),
  ) {
    val currentHour = weather.currentMinutes / 60
    val headerTitle = when {
      !profile.isConfigured -> "Qué ponerte hoy"
      currentHour < profile.departureHour -> "Tu salida de las ${profile.departureHour}:00"
      else -> "Tu regreso de las ${profile.returnHour}:00"
    }

    Surface(
      shape = tokens.shapeHeroCard,
      color = tokens.opaqueCardBg,
      modifier = modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp)
        .testTag("ai_advice_card"),
    ) {
      Column(
        modifier = Modifier.padding(horizontal = 22.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Rounded.AutoAwesome,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
              text = headerTitle,
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.primary,
            )
          }
          if (aiState == AiState.QUOTA_EXCEEDED) {
            Text(
              text = "Cuota de IA alcanzada",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.tertiary,
            )
          }
        }

        if (aiState == AiState.LOADING && advice?.principal.isNullOrBlank()) {
          ShimmerAdvicePlaceholder(animationsEnabled)
        } else if (!advice?.principal.isNullOrBlank()) {
          Text(
            text = advice.principal,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = tokens.onCardPrimary,
          )
        } else if (aiState == AiState.QUOTA_EXCEEDED) {
          Text(
            text = "Se alcanzó el límite temporal de tu clave de Gemini. El pronóstico sigue actualizado.",
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.onCardSecondary,
          )
        }

        if (profile.isConfigured) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            profile.clothingAt15C?.let { c ->
              ProfileMiniChip(text = c.shortChipEs)
            }
            profile.commuteMode?.let { m ->
              ProfileMiniChip(text = m.shortChipEs)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ProfileMiniChip(text: String) {
  val tokens = LocalClimaTokens.current
  Surface(
    shape = RoundedCornerShape(20.dp),
    color = tokens.opaqueCardElevatedBg,
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelMedium,
      color = tokens.onCardSecondary,
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
    )
  }
}

@Composable
private fun ShimmerAdvicePlaceholder(animationsEnabled: Boolean) {
  val alpha = if (animationsEnabled) {
    val inf = rememberInfiniteTransition(label = "aiShimmer")
    val a by inf.animateFloat(
      initialValue = 0.25f,
      targetValue = 0.65f,
      animationSpec = infiniteRepeatable(
        animation = tween(durationMillis = 850, easing = LinearEasing),
        repeatMode = RepeatMode.Reverse,
      ),
      label = "shimmerAlpha",
    )
    a
  } else {
    0.4f
  }
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(16.dp)
        .clip(RoundedCornerShape(8.dp))
        .background(Color.White.copy(alpha = alpha * 0.35f)),
    )
    Box(
      modifier = Modifier
        .fillMaxWidth(0.74f)
        .height(16.dp)
        .clip(RoundedCornerShape(8.dp))
        .background(Color.White.copy(alpha = alpha * 0.28f)),
    )
  }
}

@Composable
fun HourlyForecastSection(
  hourly24: List<HourlyForecastItem>,
  tempUnit: TemperatureUnit,
  animationsEnabled: Boolean = true,
  isResumed: Boolean = true,
  sharedIconClock: Float? = null,
  selectedIsoOverride: String? = null,
  onHourClick: (HourlyForecastItem, Rect?) -> Unit = { _, _ -> },
  onBoundsChanged: (String, HourlyForecastItem, Rect) -> Unit = { _, _, _ -> },
  onBoundsDisposed: (String) -> Unit = {},
  onViewportBoundsChanged: (Rect) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val tokens = LocalClimaTokens.current
  val haptics = LocalHapticFeedback.current
  val defaultIso = hourly24.firstOrNull { it.isCurrentHour }?.isoTime ?: hourly24.firstOrNull()?.isoTime
  var selectedIsoTime by rememberSaveable { mutableStateOf<String?>(null) }
  val activeIsoTime = when {
    selectedIsoOverride != null -> selectedIsoOverride
    selectedIsoTime != null && hourly24.any { it.isoTime == selectedIsoTime } -> selectedIsoTime
    else -> defaultIso
  }

  Surface(
    shape = tokens.shapeForecastStrip,
    color = tokens.opaqueCardBg,
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp)
      .testTag("hourly_forecast_section"),
  ) {
    Column(modifier = Modifier.padding(vertical = 18.dp)) {
      Text(
        text = "Por horas",
        style = MaterialTheme.typography.titleLarge,
        color = tokens.onCardPrimary,
        modifier = Modifier.padding(horizontal = 20.dp),
      )
      Spacer(Modifier.height(14.dp))
      LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.onGloballyPositioned { coords ->
          onViewportBoundsChanged(coords.boundsInWindow())
        },
      ) {
        itemsIndexed(hourly24, key = { _, item -> item.isoTime }) { index, item ->
          val isSelected = item.isoTime == activeIsoTime
          var itemBounds by remember { mutableStateOf<Rect?>(null) }
          androidx.compose.runtime.DisposableEffect(item.isoTime) {
            onDispose { onBoundsDisposed(item.isoTime) }
          }
          val press = rememberPressMorphState(
            animationsEnabled = animationsEnabled,
            idleCorner = 24.dp,
            pressedCorner = 36.dp,
            pressedScale = 0.97f,
          )
          val containerColor by animateColorAsState(
            targetValue = if (isSelected) tokens.opaqueHighlightBg else tokens.opaqueCardElevatedBg,
            animationSpec = ClimaMotion.effectsSpring(),
            label = "hourBg",
          )
          val borderColor by animateColorAsState(
            targetValue = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f) else Color.Transparent,
            animationSpec = ClimaMotion.effectsSpring(),
            label = "hourBorder",
          )
          val selectedScale by animateFloatAsState(
            targetValue = if (isSelected && animationsEnabled) 1.03f else 1f,
            animationSpec = ClimaMotion.spatialSpring(dampingRatio = 0.68f, stiffness = 420f),
            label = "hourSelScale",
          )
          val entryStagger = if (index < 6) index else 0

          Surface(
            onClick = {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              selectedIsoTime = item.isoTime
              onHourClick(item, itemBounds)
            },
            interactionSource = press.interactionSource,
            shape = RoundedCornerShape(press.cornerRadius.value),
            color = containerColor,
            border = if (isSelected) BorderStroke(1.5.dp, borderColor) else null,
            modifier = Modifier
              .width(68.dp)
              .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
              .onGloballyPositioned { coords ->
                val rect = coords.boundsInWindow()
                itemBounds = rect
                onBoundsChanged(item.isoTime, item, rect)
              }
              .staggeredViewportEntry(
                staggerIndex = entryStagger,
                animationsEnabled = animationsEnabled,
                stepDelayMs = 40L,
              )
              .graphicsLayer {
                val combined = press.scale.value * selectedScale
                scaleX = combined
                scaleY = combined
              }
              .testTag("hourly_item_$index"),
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
            ) {
              Text(
                text = item.hourLabel,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (isSelected || item.isCurrentHour) FontWeight.Bold else FontWeight.Medium,
                color = if (isSelected || item.isCurrentHour) MaterialTheme.colorScheme.primary else tokens.onCardSecondary,
              )
              WeatherConditionIcon(
                weatherCode = item.weatherCode,
                isDay = item.isDay,
                animate = true,
                animationsEnabled = animationsEnabled,
                isResumed = isResumed,
                sharedClockSec = sharedIconClock,
                modifier = Modifier.size(36.dp),
              )
              if (item.rainProbability > 20) {
                Text(
                  text = "${item.rainProbability}%",
                  style = MaterialTheme.typography.labelSmall,
                  color = Color(0xFF7AD7F0),
                )
              } else {
                Spacer(Modifier.height(14.dp))
              }
              Text(
                text = UnitFormatter.formatTemp(item.tempC, tempUnit),
                fontFamily = OutfitFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = tokens.onCardPrimary,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
fun Daily10ForecastSection(
  daily10: List<DailyForecastItem>,
  tempUnit: TemperatureUnit,
  animationsEnabled: Boolean = true,
  isResumed: Boolean = true,
  sharedIconClock: Float? = null,
  selectedIsoOverride: String? = null,
  onDayClick: (DailyForecastItem, Rect?) -> Unit = { _, _ -> },
  onBoundsChanged: (String, DailyForecastItem, Rect) -> Unit = { _, _, _ -> },
  onBoundsDisposed: (String) -> Unit = {},
  onViewportBoundsChanged: (Rect) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val tokens = LocalClimaTokens.current
  val haptics = LocalHapticFeedback.current
  val globalMin = daily10.minOfOrNull { it.tempMinC } ?: 0.0
  val globalMax = daily10.maxOfOrNull { it.tempMaxC } ?: 30.0
  val totalSpan = (globalMax - globalMin).coerceAtLeast(1.0)
  val defaultIso = daily10.firstOrNull { it.dayLabel == "Hoy" }?.isoDate ?: daily10.firstOrNull()?.isoDate
  var selectedIsoDate by rememberSaveable { mutableStateOf<String?>(null) }
  val activeIsoDate = when {
    selectedIsoOverride != null -> selectedIsoOverride
    selectedIsoDate != null && daily10.any { it.isoDate == selectedIsoDate } -> selectedIsoDate
    else -> defaultIso
  }

  Surface(
    shape = tokens.shapeWidgetB,
    color = tokens.opaqueCardBg,
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp)
      .testTag("daily_forecast_section"),
  ) {
    Column(modifier = Modifier.padding(vertical = 18.dp)) {
      Text(
        text = "10 días",
        style = MaterialTheme.typography.titleLarge,
        color = tokens.onCardPrimary,
        modifier = Modifier.padding(horizontal = 20.dp),
      )
      Spacer(Modifier.height(14.dp))
      LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.onGloballyPositioned { coords ->
          onViewportBoundsChanged(coords.boundsInWindow())
        },
      ) {
        itemsIndexed(daily10, key = { _, day -> day.isoDate }) { index, day ->
          val lowFrac = ((day.tempMinC - globalMin) / totalSpan).toFloat().coerceIn(0f, 1f)
          val highFrac = ((day.tempMaxC - globalMin) / totalSpan).toFloat().coerceIn(lowFrac, 1f)
          val isToday = day.dayLabel == "Hoy"
          val isSelected = day.isoDate == activeIsoDate
          val entryStagger = if (index < 5) index else 0
          var itemBounds by remember { mutableStateOf<Rect?>(null) }
          androidx.compose.runtime.DisposableEffect(day.isoDate) {
            onDispose { onBoundsDisposed(day.isoDate) }
          }

          val press = rememberPressMorphState(
            animationsEnabled = animationsEnabled,
            idleCorner = 32.dp,
            pressedCorner = 40.dp,
            pressedScale = 0.97f,
          )
          val containerColor by animateColorAsState(
            targetValue = if (isSelected) tokens.opaqueHighlightBg else tokens.opaqueCardElevatedBg,
            animationSpec = ClimaMotion.effectsSpring(),
            label = "dayBg",
          )
          val borderColor by animateColorAsState(
            targetValue = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f) else Color.Transparent,
            animationSpec = ClimaMotion.effectsSpring(),
            label = "dayBorder",
          )
          val selectedScale by animateFloatAsState(
            targetValue = if (isSelected && animationsEnabled) 1.02f else 1f,
            animationSpec = ClimaMotion.spatialSpring(dampingRatio = 0.7f, stiffness = 400f),
            label = "daySelScale",
          )

          // C1: Animate temperature range bar filling from min -> max each time item enters viewport
          val barReveal = remember { Animatable(if (animationsEnabled) 0f else 1f) }
          LaunchedEffect(animationsEnabled) {
            if (!animationsEnabled) {
              barReveal.snapTo(1f)
            } else {
              delay(entryStagger * 40L + 90L)
              barReveal.animateTo(
                targetValue = 1f,
                animationSpec = ClimaMotion.spatialSpring(dampingRatio = 0.78f, stiffness = 240f),
              )
            }
          }

          Surface(
            onClick = {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              selectedIsoDate = day.isoDate
              onDayClick(day, itemBounds)
            },
            interactionSource = press.interactionSource,
            shape = RoundedCornerShape(press.cornerRadius.value),
            color = containerColor,
            border = if (isSelected) BorderStroke(1.5.dp, borderColor) else null,
            modifier = Modifier
              .width(78.dp)
              .height(216.dp)
              .onGloballyPositioned { coords ->
                val rect = coords.boundsInWindow()
                itemBounds = rect
                onBoundsChanged(day.isoDate, day, rect)
              }
              .staggeredViewportEntry(
                staggerIndex = entryStagger,
                animationsEnabled = animationsEnabled,
                stepDelayMs = 40L,
              )
              .graphicsLayer {
                val combined = press.scale.value * selectedScale
                scaleX = combined
                scaleY = combined
              }
              .testTag("daily_item_$index"),
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier.padding(vertical = 14.dp, horizontal = 8.dp),
            ) {
              Text(
                text = day.dayLabel,
                style = MaterialTheme.typography.labelLarge,
                color = if (isSelected || isToday) MaterialTheme.colorScheme.primary else tokens.onCardPrimary,
                maxLines = 1,
              )
              WeatherConditionIcon(
                weatherCode = day.weatherCode,
                isDay = true,
                animate = true,
                animationsEnabled = animationsEnabled,
                isResumed = isResumed,
                sharedClockSec = sharedIconClock,
                modifier = Modifier.size(38.dp),
              )
              Text(
                text = if (day.rainProbabilityMax > 0) "${day.rainProbabilityMax}%" else "—",
                style = MaterialTheme.typography.labelSmall,
                color = if (day.rainProbabilityMax > 20) Color(0xFF7AD7F0) else tokens.onCardSecondary,
              )
              Text(
                text = UnitFormatter.formatTemp(day.tempMaxC, tempUnit),
                fontFamily = OutfitFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = tokens.onCardPrimary,
              )
              // Vertical temperature range bar inside vertical capsule (fills min -> max on entry)
              Box(
                modifier = Modifier
                  .width(8.dp)
                  .height(48.dp)
                  .clip(RoundedCornerShape(4.dp))
                  .background(Color.White.copy(alpha = 0.14f)),
              ) {
                val barTopFrac = (1f - highFrac)
                val barBottomFrac = lowFrac
                val fillFrac = (1f - barTopFrac - barBottomFrac).coerceAtLeast(0.16f)
                val animatedFill = (fillFrac * barReveal.value.coerceIn(0f, 1.05f)).coerceAtMost(1f - barBottomFrac)
                Box(
                  modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 48.dp * barBottomFrac)
                    .fillMaxWidth()
                    .height(48.dp * animatedFill)
                    .clip(RoundedCornerShape(4.dp))
                    .background(
                      Brush.verticalGradient(
                        colors = listOf(Color(0xFFFFB74D), Color(0xFF64B5F6)),
                      ),
                    ),
                )
              }
              Text(
                text = UnitFormatter.formatTemp(day.tempMinC, tempUnit),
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
