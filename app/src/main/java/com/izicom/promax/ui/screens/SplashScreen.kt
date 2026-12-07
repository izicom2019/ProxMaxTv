package com.izicom.promax.ui.screens

import com.izicom.promax.ui.components.Backdrop
import com.izicom.promax.ui.components.Scrim
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.izicom.promax.BuildConfig
import com.izicom.promax.ui.AppState
import com.izicom.promax.ui.Route
import com.izicom.promax.ui.components.Logo
import com.izicom.promax.ui.components.PmButton
import com.izicom.promax.ui.theme.Pm

/** Écran de démarrage : restaure la session, charge le catalogue, vérifie les mises à jour. */
@Composable
fun SplashScreen(state: AppState) {
  var progress by remember { mutableFloatStateOf(0.05f) }
  var label by remember { mutableStateOf("Démarrage…") }
  var failed by remember { mutableStateOf<String?>(null) }
  var attempt by remember { mutableStateOf(0) }

  LaunchedEffect(attempt) {
    failed = null
    if (!state.repo.restoreSession()) {
      state.reset(Route.Activation)
      return@LaunchedEffect
    }
    runCatching { state.repo.loadCatalog { p, l -> progress = p; label = l } }
        .onSuccess { state.reset(Route.Profiles) }
        .onFailure { failed = "Serveur injoignable. Vérifiez la connexion internet." }
  }

  Box(Modifier.fillMaxSize()) {
    Backdrop(null, fallback = 1, scrim = Scrim.BOTTOM)
    Column(
        Modifier.align(Alignment.Center),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
      Logo(96.dp)
      Text("ProMax TV", style = MaterialTheme.typography.displaySmall)
      if (failed == null) {
        Box(Modifier.width(360.dp).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x33F2F4F8))) {
          Box(Modifier.fillMaxWidth(progress).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Pm.Red))
        }
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Pm.Soft)
      } else {
        Text(failed!!, color = Pm.RedText)
        PmButton("Réessayer", onClick = { attempt++ }, primary = true)
      }
    }
    Text(
        "Version ${BuildConfig.VERSION_NAME}",
        style = MaterialTheme.typography.labelMedium,
        color = Pm.Muted,
        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp),
    )
  }
}
