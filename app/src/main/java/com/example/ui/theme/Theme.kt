package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ApexDarkColorScheme = darkColorScheme(
  primary = ApexAmber,
  onPrimary = TacticalObsidian,
  primaryContainer = ApexAmberDark,
  onPrimaryContainer = TextPrimary,
  secondary = ZoneCyan,
  onSecondary = TacticalObsidian,
  secondaryContainer = TacticalSteel,
  onSecondaryContainer = TextPrimary,
  tertiary = SquadEmerald,
  onTertiary = TacticalObsidian,
  error = CombatCrimson,
  onError = TextPrimary,
  background = TacticalObsidian,
  onBackground = TextPrimary,
  surface = TacticalSlate,
  onSurface = TextPrimary,
  surfaceVariant = TacticalSteel,
  onSurfaceVariant = TextSecondary,
  outline = TacticalBorder,
)

private val ApexShapes = Shapes(
  small = RoundedCornerShape(6.dp),
  medium = RoundedCornerShape(10.dp),
  large = RoundedCornerShape(14.dp),
)

@Composable
fun ApexDropTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = ApexDarkColorScheme,
    typography = ApexTypography,
    shapes = ApexShapes,
    content = content,
  )
}
