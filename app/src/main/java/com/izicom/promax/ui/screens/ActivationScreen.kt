package com.izicom.promax.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.izicom.promax.data.remote.ActivationApi
import com.izicom.promax.ui.AppState
import com.izicom.promax.ui.Route
import com.izicom.promax.ui.components.Logo
import com.izicom.promax.ui.components.TvBox
import com.izicom.promax.ui.theme.Pm
import kotlinx.coroutines.launch

private const val CODE_LENGTH = 8

@Composable
fun ActivationScreen(state: AppState) {
  var code by remember { mutableStateOf("") }
  var error by remember { mutableStateOf<String?>(null) }
  var busy by remember { mutableStateOf(false) }
  val scope = rememberCoroutineScope()
  val firstKey = remember { FocusRequester() }

  fun submit() {
    if (code.length != CODE_LENGTH || busy) return
    busy = true
    error = null
    scope.launch {
      when (val r = state.repo.activate(code)) {
        is ActivationApi.Result.Ok -> state.reset(Route.Splash) // charge le catalogue
        is ActivationApi.Result.Error -> {
          error = r.message
          code = ""
        }
      }
      busy = false
    }
  }

  fun type(c: Char) {
    error = null
    if (code.length < CODE_LENGTH) code += c
    if (code.length == CODE_LENGTH) submit()
  }

  LaunchedEffect(Unit) { firstKey.requestFocus() }

  Box(
      Modifier.fillMaxSize().onPreviewKeyEvent { e ->
        // Les touches chiffrées de la télécommande fonctionnent directement
        if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        val digit = (e.key.nativeKeyCode - Key.Zero.nativeKeyCode).takeIf { it in 0..9 }
        when {
          digit != null -> { type('0' + digit); true }
          e.key == Key.Backspace || e.key == Key.Delete -> { code = code.dropLast(1); true }
          else -> false
        }
      }) {
    PosterBackdrop(leftHeavy = true)
    Row(Modifier.fillMaxSize()) {
      // --- Colonne gauche : explications + code ---
      Column(
          Modifier.weight(1f).fillMaxHeight().padding(horizontal = 72.dp, vertical = 60.dp),
          verticalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          Logo(40.dp)
          Text("ProMax TV", style = MaterialTheme.typography.titleLarge)
        }
        Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
          Text("Activez votre box", style = MaterialTheme.typography.displaySmall)
          Text(
              "Saisissez le code d'activation à 8 chiffres fourni par votre revendeur.",
              style = MaterialTheme.typography.bodyLarge,
              color = Pm.Soft,
              modifier = Modifier.width(460.dp),
          )
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            repeat(CODE_LENGTH) { i ->
              val active = i == code.length
              Box(
                  Modifier.size(52.dp, 66.dp)
                      .background(Pm.Surface, RoundedCornerShape(12.dp))
                      .border(2.dp, if (active) Pm.Red else Pm.Focus, RoundedCornerShape(12.dp)),
                  contentAlignment = Alignment.Center,
              ) {
                Text(code.getOrNull(i)?.toString() ?: "", style = MaterialTheme.typography.headlineMedium)
              }
            }
          }
          when {
            busy -> Text("Vérification du code…", color = Pm.Soft)
            error != null -> Text(error!!, color = Pm.RedText)
          }
          Text("Identifiant de l'appareil : ${state.repo.deviceId}", style = MaterialTheme.typography.bodyMedium, color = Pm.Muted)
        }
        Text(
            "Besoin d'aide ? Contactez votre revendeur.  ·  Code ${ActivationApi.DEMO_CODE} : mode démo",
            style = MaterialTheme.typography.labelMedium,
            color = Pm.Faint,
        )
      }

      // --- Colonne droite : pavé numérique pour la télécommande ---
      Column(
          Modifier.width(440.dp).fillMaxHeight().padding(end = 48.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
      ) {
        val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "⌫", "0", "OK")
        keys.chunked(3).forEachIndexed { row, line ->
          Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            line.forEachIndexed { col, k ->
              TvBox(
                  onClick = {
                    when (k) {
                      "⌫" -> code = code.dropLast(1)
                      "OK" -> submit()
                      else -> type(k[0])
                    }
                  },
                  modifier =
                      Modifier.weight(1f).height(70.dp).let {
                        if (row == 0 && col == 0) it.focusRequester(firstKey) else it
                      },
                  color = Color(0xCC161618),
                  focusScale = 1.03f,
              ) {
                Text(k, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.align(Alignment.Center))
              }
            }
          }
        }
        TvBox(
            onClick = { submit() },
            modifier = Modifier.fillMaxWidth().height(62.dp).padding(top = 4.dp),
            color = Pm.Red,
            focusedColor = Pm.Red,
            focusScale = 1.03f,
        ) {
          Text(
              if (busy) "Activation…" else "Activer",
              style = MaterialTheme.typography.titleMedium,
              color = Color.White,
              modifier = Modifier.align(Alignment.Center),
          )
        }
      }
    }
  }
}
