package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.model.ThemePreference

@Immutable
data class ClimaCardTokens(
  val opaqueCardBg: Color,
  val opaqueCardElevatedBg: Color,
  val opaqueHighlightBg: Color,
  val onCardPrimary: Color,
  val onCardSecondary: Color,
  val isDarkSurface: Boolean,
  val shapeHeroCard: Shape,
  val shapeForecastStrip: Shape,
  val shapeWidgetA: Shape,
  val shapeWidgetB: Shape,
  val shapeWidgetC: Shape,
  val shapeWidgetD: Shape,
)

val LocalClimaTokens = staticCompositionLocalOf {
  ClimaCardTokens(
    opaqueCardBg = Color(0xFF152236),
    opaqueCardElevatedBg = Color(0xFF1C2D46),
    opaqueHighlightBg = Color(0xFF203859),
    onCardPrimary = Color(0xFFF0F5FC),
    onCardSecondary = Color(0xFFB5C5DB),
    isDarkSurface = true,
    shapeHeroCard = RoundedCornerShape(topStart = 34.dp, topEnd = 28.dp, bottomEnd = 34.dp, bottomStart = 28.dp),
    shapeForecastStrip = RoundedCornerShape(topStart = 28.dp, topEnd = 36.dp, bottomEnd = 28.dp, bottomStart = 34.dp),
    shapeWidgetA = RoundedCornerShape(topStart = 34.dp, topEnd = 28.dp, bottomEnd = 32.dp, bottomStart = 28.dp),
    shapeWidgetB = RoundedCornerShape(topStart = 28.dp, topEnd = 36.dp, bottomEnd = 28.dp, bottomStart = 34.dp),
    shapeWidgetC = RoundedCornerShape(topStart = 30.dp, topEnd = 34.dp, bottomEnd = 28.dp, bottomStart = 36.dp),
    shapeWidgetD = RoundedCornerShape(topStart = 36.dp, topEnd = 28.dp, bottomEnd = 34.dp, bottomStart = 30.dp),
  )
}

private val ClimaDarkColorScheme = darkColorScheme(
  primary = BluePrimaryDark,
  onPrimary = BlueOnPrimaryDark,
  primaryContainer = BluePrimaryContainerDark,
  onPrimaryContainer = BlueOnPrimaryContainerDark,
  secondary = BlueSecondaryDark,
  onSecondary = BlueOnSecondaryDark,
  secondaryContainer = BlueSecondaryContainerDark,
  onSecondaryContainer = BlueOnSecondaryContainerDark,
  tertiary = BlueTertiaryDark,
  onTertiary = BlueOnTertiaryDark,
  tertiaryContainer = BlueTertiaryContainerDark,
  onTertiaryContainer = BlueOnTertiaryContainerDark,
  background = BlueBackgroundDark,
  onBackground = BlueOnSurfaceDark,
  surface = BlueSurfaceDark,
  onSurface = BlueOnSurfaceDark,
  surfaceVariant = BlueSurfaceVariantDark,
  onSurfaceVariant = BlueOnSurfaceVariantDark,
  outline = BlueOutlineDark,
)

private val ClimaLightColorScheme = lightColorScheme(
  primary = BluePrimaryLight,
  onPrimary = BlueOnPrimaryLight,
  primaryContainer = BluePrimaryContainerLight,
  onPrimaryContainer = BlueOnPrimaryContainerLight,
  secondary = BlueSecondaryLight,
  onSecondary = BlueOnSecondaryLight,
  secondaryContainer = BlueSecondaryContainerLight,
  onSecondaryContainer = BlueOnSecondaryContainerLight,
  tertiary = BlueTertiaryLight,
  onTertiary = BlueOnTertiaryLight,
  tertiaryContainer = BlueTertiaryContainerLight,
  onTertiaryContainer = BlueOnTertiaryContainerLight,
  background = BlueBackgroundLight,
  onBackground = BlueOnSurfaceLight,
  surface = BlueSurfaceLight,
  onSurface = BlueOnSurfaceLight,
  surfaceVariant = BlueSurfaceVariantLight,
  onSurfaceVariant = BlueOnSurfaceVariantLight,
  outline = BlueOutlineLight,
)

private val ClimaExpressiveShapes = Shapes(
  extraSmall = RoundedCornerShape(12.dp),
  small = RoundedCornerShape(18.dp),
  medium = RoundedCornerShape(28.dp),
  large = RoundedCornerShape(32.dp),
  extraLarge = RoundedCornerShape(36.dp),
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ClimaTheme(
  themePreference: ThemePreference = ThemePreference.SYSTEM,
  dynamicColor: Boolean = true,
  content: @Composable () -> Unit,
) {
  val isDark = when (themePreference) {
    ThemePreference.SYSTEM -> isSystemInDarkTheme()
    ThemePreference.LIGHT -> false
    ThemePreference.DARK -> true
  }

  val context = LocalContext.current
  val colorScheme = when {
    dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
      if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    }
    isDark -> ClimaDarkColorScheme
    else -> ClimaLightColorScheme
  }

  // Opaque Google-Weather-style cards (never glass/transparent):
  // In dark mode use deep rich opaque navy-slate derived from colorScheme surfaceContainer;
  // in light mode preserve deep opaque slate-blue cards in dark contrast or crisp opaque containers per M3.
  val cardTokens = if (isDark) {
    ClimaCardTokens(
      opaqueCardBg = colorScheme.surfaceContainerLow,
      opaqueCardElevatedBg = colorScheme.surfaceContainer,
      opaqueHighlightBg = colorScheme.primaryContainer,
      onCardPrimary = colorScheme.onSurface,
      onCardSecondary = colorScheme.onSurfaceVariant,
      isDarkSurface = true,
      shapeHeroCard = RoundedCornerShape(topStart = 34.dp, topEnd = 28.dp, bottomEnd = 34.dp, bottomStart = 28.dp),
      shapeForecastStrip = RoundedCornerShape(topStart = 28.dp, topEnd = 36.dp, bottomEnd = 28.dp, bottomStart = 34.dp),
      shapeWidgetA = RoundedCornerShape(topStart = 34.dp, topEnd = 28.dp, bottomEnd = 32.dp, bottomStart = 28.dp),
      shapeWidgetB = RoundedCornerShape(topStart = 28.dp, topEnd = 36.dp, bottomEnd = 28.dp, bottomStart = 34.dp),
      shapeWidgetC = RoundedCornerShape(topStart = 30.dp, topEnd = 34.dp, bottomEnd = 28.dp, bottomStart = 36.dp),
      shapeWidgetD = RoundedCornerShape(topStart = 36.dp, topEnd = 28.dp, bottomEnd = 34.dp, bottomStart = 30.dp),
    )
  } else {
    ClimaCardTokens(
      opaqueCardBg = Color(0xFF17263C),
      opaqueCardElevatedBg = Color(0xFF1F324E),
      opaqueHighlightBg = Color(0xFF264268),
      onCardPrimary = Color(0xFFF2F6FD),
      onCardSecondary = Color(0xFFB8C7DC),
      isDarkSurface = false,
      shapeHeroCard = RoundedCornerShape(topStart = 34.dp, topEnd = 28.dp, bottomEnd = 34.dp, bottomStart = 28.dp),
      shapeForecastStrip = RoundedCornerShape(topStart = 28.dp, topEnd = 36.dp, bottomEnd = 28.dp, bottomStart = 34.dp),
      shapeWidgetA = RoundedCornerShape(topStart = 34.dp, topEnd = 28.dp, bottomEnd = 32.dp, bottomStart = 28.dp),
      shapeWidgetB = RoundedCornerShape(topStart = 28.dp, topEnd = 36.dp, bottomEnd = 28.dp, bottomStart = 34.dp),
      shapeWidgetC = RoundedCornerShape(topStart = 30.dp, topEnd = 34.dp, bottomEnd = 28.dp, bottomStart = 36.dp),
      shapeWidgetD = RoundedCornerShape(topStart = 36.dp, topEnd = 28.dp, bottomEnd = 34.dp, bottomStart = 30.dp),
    )
  }

  CompositionLocalProvider(LocalClimaTokens provides cardTokens) {
    MaterialExpressiveTheme(
      colorScheme = colorScheme,
      motionScheme = MotionScheme.expressive(),
      shapes = ClimaExpressiveShapes,
      typography = ClimaTypography,
      content = content,
    )
  }
}
