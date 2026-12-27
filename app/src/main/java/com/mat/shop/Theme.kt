package com.mat.shop

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight

/** Brand colours, shared with the app icon: near-black ink with a purple to orange sweep.
 *  secondary = paid, tertiary = money still to collect. */
val Ink = Color(0xFF1A1424)
val BrandSweep = Brush.horizontalGradient(listOf(Color(0xFF9B3DF5), Color(0xFFF0368A), Color(0xFFFF8A1F)))

private val Light = lightColorScheme(
  primary = Color(0xFF6D28D9), onPrimary = Color.White,
  primaryContainer = Color(0xFFEDE4FD), onPrimaryContainer = Color(0xFF2E0F66),
  secondary = Color(0xFF17714A), secondaryContainer = Color(0xFFDDF2E6), onSecondaryContainer = Color(0xFF0B3D27),
  tertiary = Color(0xFFB45309), tertiaryContainer = Color(0xFFFDEBD2), onTertiaryContainer = Color(0xFF5A2A04),
  background = Color(0xFFF7F5FA), surface = Color(0xFFF7F5FA), onSurface = Ink, onBackground = Ink,
  onSurfaceVariant = Color(0xFF645E70), surfaceVariant = Color(0xFFECE9F1),
  surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White, surfaceContainer = Color.White,
  surfaceContainerHigh = Color.White, surfaceContainerHighest = Color(0xFFECE9F1),
  outline = Color(0xFF8B8496), outlineVariant = Color(0xFFE3DFEA))

private val Dark = darkColorScheme(
  primary = Color(0xFFC4A7FF), onPrimary = Color(0xFF2E0F66),
  primaryContainer = Color(0xFF3F2A6B), onPrimaryContainer = Color(0xFFEDE4FD),
  secondary = Color(0xFF6FD6A2), secondaryContainer = Color(0xFF12402C), onSecondaryContainer = Color(0xFFC9F2DB),
  tertiary = Color(0xFFFFB266), tertiaryContainer = Color(0xFF4D2D0C), onTertiaryContainer = Color(0xFFFFDDBA),
  background = Color(0xFF110E17), surface = Color(0xFF110E17), onSurface = Color(0xFFECE8F2), onBackground = Color(0xFFECE8F2),
  onSurfaceVariant = Color(0xFFABA4B8), surfaceVariant = Color(0xFF2A2533),
  surfaceContainerLowest = Color(0xFF0C0A11), surfaceContainerLow = Color(0xFF1B1723), surfaceContainer = Color(0xFF1B1723),
  surfaceContainerHigh = Color(0xFF221E2C), surfaceContainerHighest = Color(0xFF2A2533),
  outline = Color(0xFF8B8496), outlineVariant = Color(0xFF302A3B))

private val Type = Typography().run {
  fun TextStyle.figures(weight: FontWeight? = fontWeight) = copy(fontWeight = weight, fontFeatureSettings = "tnum")
  copy(headlineSmall = headlineSmall.figures(), titleLarge = titleLarge.figures(FontWeight.Bold),
    titleMedium = titleMedium.figures(FontWeight.SemiBold), labelLarge = labelLarge.figures(FontWeight.SemiBold),
    bodySmall = bodySmall.figures(), labelMedium = labelMedium.figures())
}

@Composable fun MatTheme(dark: Boolean, content: @Composable () -> Unit) =
  MaterialTheme(colorScheme = if (dark) Dark else Light, typography = Type, content = content)
