package com.izicom.promax.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.tv.material3.LocalContentColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Typography
import androidx.tv.material3.darkColorScheme

/** Palette noir + rouge validée sur la maquette. */
object Pm {
  val Bg = Color(0xFF0A0A0A)
  val Rail = Color(0xFF0F0F10)
  val Card = Color(0xFF131314)
  val Surface = Color(0xFF171718)
  val Raised = Color(0xFF1E1E20)
  val Focus = Color(0xFF2A2A2D)
  val Line = Color(0xFF3E3E42)
  val Text = Color(0xFFF2F4F8)
  val Soft = Color(0xFFD0D0D4)
  val Muted = Color(0xFFA8A8AE)
  val Faint = Color(0xFF8E8E95)
  val Red = Color(0xFFD91F2B)
  val RedText = Color(0xFFFF5A63) // rouge lisible sur fond noir
  val Live = Color(0xFFFF4D4D)
  val Ok = Color(0xFF22C38E)
}

@Composable
fun ProMaxTheme(content: @Composable () -> Unit) {
  MaterialTheme(
      colorScheme =
          darkColorScheme(
              primary = Pm.Red,
              onPrimary = Color.White,
              background = Pm.Bg,
              onBackground = Pm.Text,
              surface = Pm.Surface,
              onSurface = Pm.Text,
              surfaceVariant = Pm.Raised,
              onSurfaceVariant = Pm.Muted,
              border = Pm.Text,
          ),
      typography =
          Typography(
              displaySmall = TextStyle(fontSize = 40.sp, fontWeight = FontWeight.Bold),
              headlineMedium = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.Bold),
              titleLarge = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold),
              titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
              bodyLarge = TextStyle(fontSize = 16.sp),
              bodyMedium = TextStyle(fontSize = 14.sp),
              labelLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
              labelMedium = TextStyle(fontSize = 13.sp),
          ),
  ) {
    // Texte clair par défaut partout (sinon les Text hors Surface sont noirs sur fond noir)
    CompositionLocalProvider(LocalContentColor provides Pm.Text, content = content)
  }
}
