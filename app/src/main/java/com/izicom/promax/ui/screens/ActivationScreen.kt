package com.izicom.promax.ui.screens

import com.izicom.promax.ui.components.Backdrop
import com.izicom.promax.ui.components.Scrim
import android.content.ClipboardManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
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

private const val CODE_LENGTH = 13

@Composable
fun ActivationScreen(state: AppState) {
  var code by remember { mutableStateOf("") }
  // Code refusé au démarrage (ex. activé sur un autre appareil) : on l'explique
  var error by remember { mutableStateOf(state.repo.refused?.let { "Ce code n'est plus valide sur cet appareil ($it). Il est peut-être utilisé sur un autre appareil." }) }
  var busy by remember { mutableStateOf(false) }
  val scope = rememberCoroutineScope()
  val firstKey = remember { FocusRequester() }
  val context = LocalContext.current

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

  /** Colle le code depuis le presse-papiers : garde uniquement les chiffres. */
  fun paste() {
    val cm = context.getSystemService(ClipboardManager::class.java)
    val text = cm?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
    val digits = text.filter { it.isDigit() }.take(CODE_LENGTH)
    if (digits.isEmpty()) {
      error = "Le presse-papiers ne contient pas de code."
      return
    }
    error = null
    code = digits
    if (code.length == CODE_LENGTH) submit()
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
          e.key == Key.Paste || (e.isCtrlPressed && e.key == Key.V) -> { paste(); true }
          else -> false
        }
      }) {
    Backdrop(null, fallback = 0, scrim = Scrim.LEFT)
    Row(Modifier.fillMaxSize()) {
      // --- Colonne gauche : explications + code ---
      Column(
          Modifier.weight(1.3f).fillMaxHeight().padding(horizontal = 48.dp, vertical = 28.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          Logo(40.dp)
          Text("ProMax TV", style = MaterialTheme.typography.titleLarge)
        }
        Text("Activez votre box", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Saisissez le code d'activation à $CODE_LENGTH chiffres fourni par votre revendeur.",
            style = MaterialTheme.typography.bodyLarge,
            color = Pm.Soft,
            modifier = Modifier.widthIn(max = 480.dp),
        )
        // Les 13 cases s'adaptent à la largeur de l'écran
        Row(
            Modifier.widthIn(max = 640.dp).fillMaxWidth().clickable(onClick = { paste() }),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          repeat(CODE_LENGTH) { i ->
            val active = i == code.length
            Box(
                Modifier.weight(1f)
                    .aspectRatio(0.78f)
                    .background(Pm.Surface, RoundedCornerShape(10.dp))
                    .border(2.dp, if (active) Pm.Red else Pm.Focus, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
            ) {
              Text(code.getOrNull(i)?.toString() ?: "", style = MaterialTheme.typography.titleLarge, color = Pm.Text)
            }
          }
        }
        when {
          busy -> Text("Vérification du code…", color = Pm.Soft)
          error != null -> Text(error!!, color = Pm.RedText)
        }
        Text("Identifiant de l'appareil : ${state.repo.deviceId}", style = MaterialTheme.typography.bodyMedium, color = Pm.Muted)
        Text(
            "Astuce : touchez les cases ou « Coller » pour coller un code copié.  ·  Code ${ActivationApi.DEMO_CODE} : mode démo",
            style = MaterialTheme.typography.labelMedium,
            color = Pm.Faint,
        )
      }

      // --- Colonne droite : pavé numérique (hauteur adaptée à l'écran) ---
      Column(
          Modifier.weight(1f).fillMaxHeight().padding(top = 24.dp, bottom = 24.dp, end = 40.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
      ) {
        val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "⌫", "0", "OK")
        keys.chunked(3).forEachIndexed { row, line ->
          Row(
              Modifier.weight(1f, fill = false).heightIn(min = 40.dp, max = 74.dp).fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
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
                      Modifier.weight(1f).fillMaxHeight().let {
                        if (row == 0 && col == 0) it.focusRequester(firstKey) else it
                      },
                  color = Color(0xCC161618),
                  focusScale = 1.03f,
              ) {
                Text(k, style = MaterialTheme.typography.headlineMedium, color = Pm.Text, modifier = Modifier.align(Alignment.Center))
              }
            }
          }
        }
        Row(Modifier.fillMaxWidth().height(54.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          TvBox(onClick = { paste() }, modifier = Modifier.weight(1f).fillMaxHeight(), color = Color(0xCC161618), focusScale = 1.03f) {
            Text("Coller", style = MaterialTheme.typography.titleMedium, color = Pm.Text, modifier = Modifier.align(Alignment.Center))
          }
          TvBox(
              onClick = { submit() },
              modifier = Modifier.weight(2f).fillMaxHeight(),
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
}
