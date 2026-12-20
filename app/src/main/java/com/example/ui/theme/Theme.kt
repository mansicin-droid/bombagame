package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val EclipseDarkColorScheme = darkColorScheme(
  primary = EclipseGold,
  onPrimary = InkDark,
  primaryContainer = EclipseGoldDim,
  onPrimaryContainer = TextPrimary,
  secondary = ArcaneEmerald,
  onSecondary = InkDark,
  tertiary = SpectralCyan,
  onTertiary = InkDark,
  background = NightObsidian,
  onBackground = TextPrimary,
  surface = SlateSurface,
  onSurface = TextPrimary,
  surfaceVariant = SlateSurfaceHigh,
  onSurfaceVariant = TextSecondary,
  outline = SlateOutline,
  error = BloodCrimson,
  onError = TextPrimary,
)

private val EclipseShapes = Shapes(
  small = RoundedCornerShape(8.dp),
  medium = RoundedCornerShape(14.dp),
  large = RoundedCornerShape(20.dp),
)

@Composable
fun SonOnDakikaTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = EclipseDarkColorScheme,
    typography = Typography,
    shapes = EclipseShapes,
    content = content,
  )
}
