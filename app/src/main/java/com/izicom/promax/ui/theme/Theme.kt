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
  val Bg = Color(0xFF07070A)
  val Rail = Color(0xFF0E0E12)
  val Card = Color(0x14FFFFFF)
  val Surface = Color(0xD9121216)
  val Raised = Color(0x24FFFFFF)
  val Focus = Color(0x40FFFFFF)
  val Line = Color(0x33FFFFFF)
  val Text = Color(0xFFF4F4F6)
  val Soft = Color(0xFFD6D6DA)
  val Muted = Color(0xFFA8A8AE)
  val Faint = Color(0xFF8E8E95)
  val Red = Color(0xFFE3262F)
  val RedText = Color(0xFFFF6B72) // rouge lisible sur fond noir
  val Live = Color(0xFFFF4D4D)
  val Ok = Color(0xFF3DDC97)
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
              displayLarge = TextStyle(fontSize = 52.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 54.sp),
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
