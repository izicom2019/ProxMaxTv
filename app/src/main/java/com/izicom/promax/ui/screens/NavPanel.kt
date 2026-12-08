package com.izicom.promax.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.izicom.promax.ui.AppState
import com.izicom.promax.ui.components.Backdrop
import com.izicom.promax.ui.components.PmButton
import com.izicom.promax.ui.components.Scrim
import com.izicom.promax.ui.components.TvBox
import com.izicom.promax.ui.theme.Pm
import kotlinx.coroutines.launch

/**
 * Gérer le menu du haut (par profil), comme « Gérer les bouquets » :
 * OK sur le nom = prendre, ▲/▼ = déplacer, OK = poser, Retour = annuler ; ▶ puis OK = afficher / masquer.
 * Accueil reste toujours affiché en premier.
 */
@Composable
fun NavPanel(state: AppState, onClose: () -> Unit) {
  val scope = rememberCoroutineScope()
  val profile = state.profile?.id ?: "p1"
  val raw by state.repo.store.navConfig(profile).collectAsState(initial = "")
  val list = parseNav(raw)
  var moving by remember { mutableStateOf<Section?>(null) }
  var before by remember { mutableStateOf("") }
  fun save(l: List<Pair<Section, Boolean>>) { scope.launch { state.repo.store.setNavConfig(profile, formatNav(l)) } }
  fun move(s: Section, d: Int) {
    val i = list.indexOfFirst { it.first == s }
    val j = i + d
    if (i < 0 || j !in list.indices) return
    val m = list.toMutableList()
    m[i] = m[j].also { m[j] = m[i] }
    save(m)
  }
  BackHandler {
    if (moving != null) { moving = null; scope.launch { state.repo.store.setNavConfig(profile, before) } } else onClose()
  }

  Backdrop(null, fallback = 6, scrim = Scrim.HEAVY)
  Column(Modifier.fillMaxSize().padding(start = 52.dp, top = 96.dp, end = 52.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Column(Modifier.weight(1f)) {
        Text("Menu du haut", style = MaterialTheme.typography.headlineMedium)
        Text(
            if (moving == null) "OK sur un nom pour le déplacer · ▶ pour afficher / masquer" else "▲ / ▼ pour déplacer · OK pour poser · Retour pour annuler",
            color = if (moving == null) Pm.Muted else Pm.RedText,
        )
      }
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PmButton("Ordre d'origine", onClick = { save(NAV_DEFAULT.map { s -> s to (list.firstOrNull { it.first == s }?.second ?: true) }) })
        PmButton("Tout afficher", onClick = { save(list.map { it.first to true }) })
        PmButton("Terminé", onClick = onClose, primary = true)
      }
    }
    Column(Modifier.width(720.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      // Accueil : fixe
      Row(Modifier.height(54.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Accueil", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        Text("Toujours affiché", color = Pm.Muted)
      }
      list.forEach { (s, on) -> androidx.compose.runtime.key(s) {
        val isMoving = moving == s
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
          TvBox(
              onClick = { if (isMoving) moving = null else { before = formatNav(list); moving = s } },
              modifier = Modifier.weight(1f).height(54.dp)
                  .then(if (isMoving) Modifier.border(3.dp, Pm.Red, RoundedCornerShape(14.dp)) else Modifier)
                  .onPreviewKeyEvent { e ->
                    if (!isMoving || e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (e.key) {
                      Key.DirectionUp -> { move(s, -1); true }
                      Key.DirectionDown -> { move(s, 1); true }
                      Key.DirectionLeft, Key.DirectionRight -> true
                      else -> false
                    }
                  },
              color = if (isMoving) Color(0x33E3262F) else Color(0x26FFFFFF),
              focusScale = 1.02f,
          ) {
            Row(Modifier.fillMaxSize().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
              Text(if (isMoving) "⇅" else "≡", color = if (isMoving) Pm.RedText else Pm.Muted)
              if (s == Section.YOUTUBE) com.izicom.promax.ui.components.YoutubeLogo()
              Text(s.label, maxLines = 1, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).alpha(if (on) 1f else 0.45f))
              Text(if (on) "Affiché" else "Masqué", color = if (on) Pm.Soft else Pm.Muted)
            }
          }
          TvBox(
              onClick = { save(list.map { if (it.first == s) s to !on else it }) },
              modifier = Modifier.size(76.dp, 54.dp),
              color = Color(0x26FFFFFF),
              focusScale = 1.05f,
          ) { Box(Modifier.align(Alignment.Center)) { Switch(on) } }
        }
      } }
    }
  }
}
