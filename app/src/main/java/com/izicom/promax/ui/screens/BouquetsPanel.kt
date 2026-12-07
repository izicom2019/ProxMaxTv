package com.izicom.promax.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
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

/** Gestion des bouquets : un onglet par type, une ligne par bouquet avec un interrupteur. */
@Composable
fun BouquetsPanel(state: AppState, onClose: () -> Unit) {
  BackHandler(onBack = onClose)
  val scope = rememberCoroutineScope()
  val cat = state.repo.catalog
  val groups = listOf("TV en direct" to cat.liveCategories, "Films" to cat.movieCategories, "Séries" to cat.seriesCategories)
      .filter { it.second.isNotEmpty() }
  var tab by rememberSaveable { mutableIntStateOf(0) }
  val hidden = state.repo.hidden
  val list: List<Category> = groups.getOrNull(tab)?.second.orEmpty()

  Backdrop(null, fallback = 6, scrim = Scrim.HEAVY)
  Column(Modifier.fillMaxSize().padding(start = 52.dp, top = 96.dp, end = 52.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Column(Modifier.weight(1f)) {
        Text("Bouquets", style = MaterialTheme.typography.headlineMedium)
        Text("Désactivez les bouquets qui ne vous intéressent pas : ils disparaissent de l'application.", color = Pm.Muted)
      }
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PmButton("Tout activer", onClick = { scope.launch { list.forEach { state.repo.setHidden(it.id, false) } } })
        PmButton("Tout désactiver", onClick = { scope.launch { list.forEach { state.repo.setHidden(it.id, true) } } })
        PmButton("Terminé", onClick = onClose, primary = true)
      }
    }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      items(groups.size) { i ->
        val (label, l) = groups[i]
        Chip("$label  ${l.count { it.id !in hidden }}/${l.size}", i == tab, { tab = i })
      }
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(300.dp),
        contentPadding = PaddingValues(bottom = 40.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      items(list.distinctBy { it.id }, key = { it.id }) { c ->
        val on = c.id !in hidden
        TvBox(
            onClick = { scope.launch { state.repo.setHidden(c.id, on) } },
            modifier = Modifier.fillMaxWidth().height(58.dp),
            color = Color(0x26FFFFFF),
            focusScale = 1.03f,
        ) {
          Row(Modifier.fillMaxSize().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(c.name, maxLines = 1, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).alpha(if (on) 1f else 0.45f))
            Switch(on)
          }
        }
      }
    }
  }
}

/** Interrupteur rouge / gris, animé. */
@Composable
private fun Switch(on: Boolean) {
  val track by animateColorAsState(if (on) Pm.Red else Color(0x55FFFFFF), label = "track")
  val x by animateDpAsState(if (on) 22.dp else 2.dp, label = "knob")
  Box(Modifier.width(46.dp).height(26.dp).clip(RoundedCornerShape(13.dp)).background(track)) {
    Box(Modifier.offset(x = x, y = 2.dp).size(22.dp).clip(CircleShape).background(Color.White))
  }
}
