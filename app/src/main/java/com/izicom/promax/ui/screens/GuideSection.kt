package com.izicom.promax.ui.screens

import com.izicom.promax.ui.components.BLEED
import com.izicom.promax.ui.components.bleed
import com.izicom.promax.ui.components.Backdrop
import com.izicom.promax.ui.components.Scrim
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.izicom.promax.data.model.Channel
import com.izicom.promax.data.model.EpgEntry
import com.izicom.promax.data.model.Playable
import com.izicom.promax.ui.AppState
import com.izicom.promax.ui.Route
import com.izicom.promax.ui.components.Chip
import com.izicom.promax.ui.components.TvBox
import com.izicom.promax.ui.theme.Pm
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val hhmm = SimpleDateFormat("HH:mm", Locale.FRANCE)

/**
 * Guide TV : une ligne par chaîne avec ses programmes (EPG court du serveur).
 * Programme en cours → direct ; programme passé + rattrapage dispo → "Revoir".
 */
@Composable
fun GuideSection(state: AppState) {
  val kids = state.profile?.kids == true
  val cats = state.repo.visibleCategories(state.repo.catalog.liveCategories, kids)
  var cat by rememberSaveable { mutableStateOf(cats.firstOrNull()?.id) }
  val channels = state.repo.catalog.channels.filter { it.categoryId == cat }.take(60)
  var selected by remember { mutableStateOf<Pair<Channel, EpgEntry>?>(null) }

  Backdrop(null, fallback = 2, scrim = Scrim.HEAVY)
  Column(Modifier.fillMaxSize().padding(start = 52.dp, top = 92.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
    // Programme sélectionné
    val sel = selected
    Column(Modifier.height(96.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      if (sel == null) {
        Text("Guide TV", style = MaterialTheme.typography.headlineMedium)
        Text("Choisissez un programme. En cours : direct. Passé : revoir (si la chaîne le permet).", color = Pm.Muted)
      } else {
        Text("${sel.first.name} · ${hhmm.format(Date(sel.second.startMs))} – ${hhmm.format(Date(sel.second.endMs))}", color = Pm.Muted)
        Text(sel.second.title, style = MaterialTheme.typography.headlineMedium, maxLines = 1)
        Text(sel.second.description, color = Pm.Soft, maxLines = 1)
      }
    }
    LazyRow(modifier = Modifier.bleed(), horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(start = BLEED, end = 40.dp)) {
      items(cats) { c -> Chip(c.name, c.id == cat, { cat = c.id }) }
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 40.dp, end = 40.dp)) {
      items(channels) { ch -> GuideRow(state, ch) { e -> selected = ch to e } }
    }
  }
}

@Composable
private fun GuideRow(state: AppState, ch: Channel, onFocus: (EpgEntry) -> Unit) {
  val epg by produceState(initialValue = emptyList<EpgEntry>(), ch.id) {
    value = runCatching { state.repo.source?.shortEpg(ch, 6).orEmpty() }.getOrDefault(emptyList())
  }
  val now = System.currentTimeMillis()
  Row(Modifier.fillMaxWidth().height(62.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Box(Modifier.width(190.dp).fillMaxHeight()) {
      TvBox(onClick = { playChannel(state, ch) }, modifier = Modifier.fillMaxSize(), color = Pm.Surface, focusScale = 1.02f) {
        Text("${ch.number}  ${ch.name}", style = MaterialTheme.typography.titleMedium, maxLines = 1, modifier = Modifier.align(Alignment.CenterStart).padding(horizontal = 12.dp))
      }
    }
    if (epg.isEmpty()) {
      Text("Pas de programme disponible", color = Pm.Faint, modifier = Modifier.align(Alignment.CenterVertically))
    }
    LazyRow(modifier = Modifier.bleed(), horizontalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(start = BLEED, end = 24.dp, top = 6.dp, bottom = 6.dp)) {
      items(epg) { e ->
        val live = now in e.startMs until e.endMs
        val past = e.endMs <= now
        val minutes = ((e.endMs - e.startMs) / 60_000).toInt().coerceIn(20, 180)
        TvBox(
            onClick = {
              val src = state.repo.source
              when {
                src == null -> Unit
                live -> playChannel(state, ch)
                past -> src.catchupUrl(ch, e)?.let { url ->
                  state.go(Route.Player(Playable("catchup:${ch.id}:${e.startMs}", ch.name, "Revoir · ${e.title}", url), 0, "live:${ch.uid}", ch.logo))
                }
                else -> Unit
              }
            },
            modifier = Modifier.width((minutes * 4).dp).fillMaxHeight(),
            color = if (live) Pm.Focus else Pm.Card,
            focusScale = 1.02f,
        ) { focused ->
          if (focused) LaunchedEffect(e) { onFocus(e) }
          Column(Modifier.align(Alignment.CenterStart).padding(horizontal = 12.dp)) {
            Text(e.title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
            Text(
                "${hhmm.format(Date(e.startMs))} – ${hhmm.format(Date(e.endMs))}" + when {
                  live -> " · EN DIRECT"
                  past && ch.catchupDays > 0 -> " · Revoir"
                  else -> ""
                },
                style = MaterialTheme.typography.labelMedium,
                color = if (live) Pm.RedText else Pm.Muted,
            )
          }
        }
      }
    }
  }
}
