package com.izicom.promax.ui.screens

import com.izicom.promax.ui.components.BLEED
import com.izicom.promax.ui.components.bleed
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.Key
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.izicom.promax.data.model.Category
import com.izicom.promax.ui.AppState
import com.izicom.promax.ui.components.Backdrop
import com.izicom.promax.ui.components.Chip
import com.izicom.promax.ui.components.PmButton
import com.izicom.promax.ui.components.Scrim
import com.izicom.promax.ui.components.TvBox
import com.izicom.promax.ui.theme.Pm
import kotlinx.coroutines.launch

/**
 * Gestion des bouquets : un onglet par type, une ligne par bouquet.
 * OK sur le nom = prendre le bouquet, ▲/▼ = le déplacer, OK = le poser, Retour = annuler.
 * ▶ puis OK = interrupteur afficher / masquer. Ordre et visibilité sont enregistrés.
 */
@Composable
fun BouquetsPanel(state: AppState, onClose: () -> Unit) {
  val scope = rememberCoroutineScope()
  val cat = state.repo.catalog
  val groups = listOf("TV en direct" to cat.liveCategories, "Films" to cat.movieCategories, "Séries" to cat.seriesCategories)
      .filter { it.second.isNotEmpty() }
  var tab by rememberSaveable { mutableIntStateOf(0) }
  val hidden = state.repo.hidden
  val raw: List<Category> = groups.getOrNull(tab)?.second.orEmpty()
  val list = state.repo.ordered(raw).distinctBy { it.id }
  // Bouquet en cours de déplacement + ordre de départ (pour annuler)
  var moving by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
  var before by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<List<String>>(emptyList()) }
  BackHandler {
    if (moving != null) { val ids = before; moving = null; scope.launch { state.repo.setOrderFor(raw, ids) } } else onClose()
  }

  Backdrop(null, fallback = 6, scrim = Scrim.HEAVY)
  Column(Modifier.fillMaxSize().padding(start = 52.dp, top = 96.dp, end = 52.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Column(Modifier.weight(1f)) {
        Text("Bouquets", style = MaterialTheme.typography.headlineMedium)
        Text(
            if (moving == null) "OK sur un nom pour le déplacer · ▶ pour afficher / masquer" else "▲ / ▼ pour déplacer · OK pour poser · Retour pour annuler",
            color = if (moving == null) Pm.Muted else Pm.RedText,
        )
      }
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PmButton("Ordre d'origine", onClick = { scope.launch { state.repo.resetOrder(raw) } })
        PmButton("Tout activer", onClick = { scope.launch { list.forEach { state.repo.setHidden(it.id, false) } } })
        PmButton("Tout désactiver", onClick = { scope.launch { list.forEach { state.repo.setHidden(it.id, true) } } })
        PmButton("Terminé", onClick = onClose, primary = true)
      }
    }
    LazyRow(modifier = Modifier.bleed(), horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(start = BLEED, end = 24.dp, top = 6.dp, bottom = 6.dp)) {
      items(groups.size) { i ->
        val (label, l) = groups[i]
        Chip("$label  ${l.count { it.id !in hidden }}/${l.size}", i == tab, { tab = i; moving = null })
      }
    }
    val bqListState = androidx.compose.foundation.lazy.rememberLazyListState()
    androidx.compose.foundation.lazy.LazyColumn(
        state = bqListState,
        contentPadding = PaddingValues(bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.width(720.dp),
    ) {
      items(list, key = { it.id }) { c ->
        val on = c.id !in hidden
        val isMoving = moving == c.id
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
          TvBox(
              onClick = {
                if (isMoving) moving = null // poser
                else { before = list.map { it.id }; moving = c.id } // prendre
              },
              modifier = Modifier.weight(1f).height(54.dp)
                  .then(if (isMoving) Modifier.border(3.dp, Pm.Red, RoundedCornerShape(14.dp)) else Modifier)
                  .onPreviewKeyEvent { e ->
                    if (!isMoving || e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (e.key) {
                      Key.DirectionUp -> {
                        val idx = list.indexOfFirst { it.id == c.id } + (-1)
                        scope.launch {
                          state.repo.moveBouquet(raw, c.id, -1)
                          if (idx in list.indices) keepVisible(bqListState, idx, -1) // la liste suit le bouquet
                        }
                        true
                      }
                      Key.DirectionDown -> {
                        val idx = list.indexOfFirst { it.id == c.id } + (1)
                        scope.launch {
                          state.repo.moveBouquet(raw, c.id, 1)
                          if (idx in list.indices) keepVisible(bqListState, idx, 1) // la liste suit le bouquet
                        }
                        true
                      }
                      Key.DirectionLeft, Key.DirectionRight -> true
                      else -> false
                    }
                  },
              color = if (isMoving) Color(0x33E3262F) else Color(0x26FFFFFF),
              focusScale = 1.02f,
          ) {
            Row(Modifier.fillMaxSize().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
              Text(if (isMoving) "⇅" else "≡", color = if (isMoving) Pm.RedText else Pm.Muted)
              Text(c.name, maxLines = 1, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).alpha(if (on) 1f else 0.45f))
            }
          }
          TvBox(
              onClick = { scope.launch { state.repo.setHidden(c.id, on) } },
              modifier = Modifier.size(76.dp, 54.dp),
              color = Color(0x26FFFFFF),
              focusScale = 1.05f,
          ) { Box(Modifier.align(Alignment.Center)) { Switch(on) } }
        }
      }
    }
  }
}

/** Interrupteur rouge / gris, animé. */
@Composable
internal fun Switch(on: Boolean) {
  val track by animateColorAsState(if (on) Pm.Red else Color(0x55FFFFFF), label = "track")
  val x by animateDpAsState(if (on) 22.dp else 2.dp, label = "knob")
  Box(Modifier.width(46.dp).height(26.dp).clip(RoundedCornerShape(13.dp)).background(track)) {
    Box(Modifier.offset(x = x, y = 2.dp).size(22.dp).clip(CircleShape).background(Color.White))
  }
}
