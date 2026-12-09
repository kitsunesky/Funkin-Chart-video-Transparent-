package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val Fnf2021ColorScheme = darkColorScheme(
  primary = FnfMagenta,
  onPrimary = FnfTextPrimary,
  secondary = FnfCyan,
  onSecondary = FnfBackground,
  tertiary = FnfYellow,
  onTertiary = FnfBackground,
  background = FnfBackground,
  onBackground = FnfTextPrimary,
  surface = FnfSurface,
  onSurface = FnfTextPrimary,
  surfaceVariant = FnfSurfaceVariant,
  onSurfaceVariant = FnfTextMuted,
  outline = FnfBorder,
  error = FnfRed,
  onError = FnfTextPrimary,
)

private val Fnf2021Shapes = Shapes(
  extraSmall = RoundedCornerShape(4.dp),
  small = RoundedCornerShape(6.dp),
  medium = RoundedCornerShape(8.dp),
  large = RoundedCornerShape(10.dp),
)

@Composable
fun FunkinChartTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = Fnf2021ColorScheme,
    typography = Typography,
    shapes = Fnf2021Shapes,
    content = content,
  )
}
