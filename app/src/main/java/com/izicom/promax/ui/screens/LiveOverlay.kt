package com.izicom.promax.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.izicom.promax.data.model.Channel
import com.izicom.promax.data.model.EpgEntry
import com.izicom.promax.ui.AppState
import com.izicom.promax.ui.components.TvBox
import com.izicom.promax.ui.theme.Pm
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val hhmm = SimpleDateFormat("HH:mm", Locale.FRANCE)

/** Chaîne en cours à partir de la clé « live:<uid> ». */
fun channelOf(state: AppState, key: String): Channel? = state.repo.catalog.channels.firstOrNull { "live:${it.uid}" == key }

/** Bandeau d'info (comme une télé) : numéro, logo, nom, programme en cours et suivant. */
@Composable
fun LiveBanner(state: AppState, c: Channel, modifier: Modifier = Modifier) {
  var epg by remember(c.uid) { mutableStateOf<List<EpgEntry>>(emptyList()) }
  LaunchedEffect(c.uid) { epg = runCatching { state.repo.source?.shortEpg(c, 2).orEmpty() }.getOrDefault(emptyList()) }
  val now = epg.firstOrNull()
  val next = epg.getOrNull(1)
  Row(
      modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xF0000000)))).padding(start = 56.dp, end = 56.dp, top = 40.dp, bottom = 36.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(20.dp),
  ) {
    Text("${c.number}", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = Pm.RedText)
    Box(Modifier.size(96.dp, 64.dp).clip(RoundedCornerShape(10.dp)).background(Color(0x26FFFFFF)), contentAlignment = Alignment.Center) {
      if (!c.logo.isNullOrBlank()) AsyncImage(c.logo, null, Modifier.size(84.dp, 54.dp), contentScale = ContentScale.Fit)
    }
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(c.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 1)
      now?.let {
        Text(it.title, color = Pm.Text, maxLines = 1)
        // Avancement de l'émission en cours
        val f = ((System.currentTimeMillis() - it.startMs).toFloat() / (it.endMs - it.startMs).coerceAtLeast(1)).coerceIn(0f, 1f)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          Text(hhmm.format(Date(it.startMs)), color = Pm.Soft, style = MaterialTheme.typography.labelMedium)
          Box(Modifier.width(260.dp).height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x38FFFFFF))) {
            Box(Modifier.fillMaxWidth(f).height(5.dp).background(Pm.Red))
          }
          Text(hhmm.format(Date(it.endMs)), color = Pm.Soft, style = MaterialTheme.typography.labelMedium)
        }
      }
      next?.let { Text("Ensuite · ${hhmm.format(Date(it.startMs))}  ${it.title}", color = Pm.Muted, maxLines = 1) }
    }
  }
}

/**
 * Liste des chaînes par-dessus l'image (OK en plein écran) : bouquet en cours, sélection sur la chaîne regardée.
 * ▲/▼ se déplacer · OK changer de chaîne · ◀ choisir un autre bouquet · Retour fermer.
 */
@Composable
fun LiveChannelList(state: AppState, currentKey: String, onOptions: () -> Unit = {}, onClose: () -> Unit) {
  var bouquets by remember { mutableStateOf(false) }
  val kids = state.profile?.kids == true
  val cats = state.repo.visibleCategories(state.repo.catalog.liveCategories, kids)
  val hasFav = state.favorites.any { it.startsWith("live:") }
  val list = liveBouquet(state)
  val title = when (state.liveCat) { LIVE_FAV -> "★ Favoris"; null -> "Toutes les chaînes"; else -> cats.firstOrNull { it.id == state.liveCat }?.name ?: "Chaînes" }
  val focus = remember { FocusRequester() }
  val listState = rememberLazyListState(initialFirstVisibleItemIndex = (list.indexOfFirst { "live:${it.uid}" == currentKey } - 3).coerceAtLeast(0))
  LaunchedEffect(bouquets, state.liveCat) { kotlinx.coroutines.delay(60); runCatching { focus.requestFocus() } }

  Box(Modifier.fillMaxSize()) {
    Column(
        Modifier.width(460.dp).fillMaxHeight().background(Color(0xF00A0A0D)).padding(20.dp)
            .onPreviewKeyEvent { e ->
              if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
              when {
                !bouquets && e.key == Key.DirectionLeft -> { bouquets = true; true }
                bouquets && e.key == Key.DirectionRight -> { bouquets = false; true }
                // ▶ sur la liste des chaînes : options (audio, image, son, favori) — utile sans touche Menu
                !bouquets && e.key == Key.DirectionRight -> { onOptions(); true }
                e.key == Key.Back || e.key == Key.Escape -> { if (bouquets) bouquets = false else onClose(); true }
                else -> false
              }
            },
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(if (bouquets) "Bouquets" else title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1)
      Text(if (bouquets) "OK pour choisir · ▶ revenir aux chaînes" else "OK regarder · ◀ bouquets · ▶ options · Retour fermer", style = MaterialTheme.typography.labelMedium, color = Pm.Muted)
      if (bouquets) {
        val entries = buildList {
          if (hasFav) add(LIVE_FAV to "★ Favoris")
          add(null to "Toutes les chaînes")
          cats.forEach { add(it.id to it.name) }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          items(entries, key = { it.first ?: "__all__" }) { (id, name) ->
            val sel = id == state.liveCat
            TvBox(onClick = { state.liveCat = id; bouquets = false }, modifier = Modifier.fillMaxWidth().height(46.dp).then(if (sel) Modifier.focusRequester(focus) else Modifier),
                color = if (sel) Color(0x29FFFFFF) else Color.Transparent, focusScale = 1.02f) {
              Text(name, maxLines = 1, color = if (sel) Pm.RedText else Pm.Text, modifier = Modifier.align(Alignment.CenterStart).padding(horizontal = 14.dp))
            }
          }
        }
      } else {
        LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(2.dp)) {
          items(list, key = { it.uid }) { c ->
            val cur = "live:${c.uid}" == currentKey
            val isFocusTarget = cur || (list.none { "live:${it.uid}" == currentKey } && c == list.first())
            TvBox(
                onClick = { if (cur) onClose() else { onClose(); switchChannel(state, c) } },
                modifier = Modifier.fillMaxWidth().height(54.dp).then(if (isFocusTarget) Modifier.focusRequester(focus) else Modifier),
                color = if (cur) Color(0x29FFFFFF) else Color.Transparent,
                focusScale = 1.02f,
            ) {
              Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("${c.number}", style = MaterialTheme.typography.labelMedium, color = Pm.Muted, modifier = Modifier.width(36.dp))
                Box(Modifier.size(46.dp, 32.dp).clip(RoundedCornerShape(6.dp)).background(Color(0x1FFFFFFF)), contentAlignment = Alignment.Center) {
                  if (!c.logo.isNullOrBlank()) AsyncImage(c.logo, null, Modifier.size(40.dp, 28.dp), contentScale = ContentScale.Fit)
                }
                Text(c.name, maxLines = 1, color = if (cur) Pm.RedText else Pm.Text, fontWeight = if (cur) FontWeight.SemiBold else FontWeight.Medium, modifier = Modifier.weight(1f))
                if ("live:${c.uid}" in state.favorites) Text("★", color = Pm.RedText)
              }
            }
          }
        }
      }
    }
  }
}
