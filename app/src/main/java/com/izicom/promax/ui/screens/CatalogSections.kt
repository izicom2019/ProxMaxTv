package com.izicom.promax.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.izicom.promax.data.model.Category
import com.izicom.promax.data.model.Channel
import com.izicom.promax.data.model.EpgEntry
import com.izicom.promax.data.remote.ProMaxSource
import com.izicom.promax.ui.AppState
import com.izicom.promax.ui.Route
import com.izicom.promax.ui.components.Backdrop
import com.izicom.promax.ui.components.Chip
import com.izicom.promax.ui.components.Glass
import com.izicom.promax.ui.components.LiveDot
import com.izicom.promax.ui.components.LivePreview
import com.izicom.promax.ui.components.PillButton
import com.izicom.promax.ui.components.PmIcons
import com.izicom.promax.ui.components.PosterCard
import com.izicom.promax.ui.components.Scrim
import com.izicom.promax.ui.components.Tag
import com.izicom.promax.ui.components.TvBox
import com.izicom.promax.ui.theme.Pm
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val hm = SimpleDateFormat("HH:mm", Locale.FRANCE)

/** "Français · Action" → ("Français", "Action") ; sans langue → ("", nom). */
private fun splitLang(c: Category): Pair<String, String> {
  val parts = c.name.split(" · ", limit = 2)
  return if (parts.size == 2) parts[0] to parts[1] else "" to c.name
}

// ------------------------------------------------------------------ TV en direct

@Composable
fun LiveSection(state: AppState, onGuide: () -> Unit) {
  val kids = state.profile?.kids == true
  val cats = state.repo.visibleCategories(state.repo.catalog.liveCategories, kids)
  val allowed = cats.map { it.id }.toSet()
  var cat by rememberSaveable { mutableStateOf<String?>(null) }
  val channels = state.repo.catalog.channels.filter { (cat == null && (!kids || it.categoryId in allowed)) || it.categoryId == cat }
  var focused by remember { mutableStateOf<Channel?>(null) }
  val current = focused ?: channels.firstOrNull()
  var epg by remember { mutableStateOf<List<EpgEntry>>(emptyList()) }
  LaunchedEffect(current?.id) {
    epg = emptyList()
    val c = current ?: return@LaunchedEffect
    kotlinx.coroutines.delay(350) // évite une requête par chaîne survolée trop vite
    epg = runCatching { state.repo.source?.shortEpg(c, 2).orEmpty() }.getOrDefault(emptyList())
  }

  Backdrop(null, fallback = 3, scrim = Scrim.HEAVY)
  Row(Modifier.fillMaxSize().padding(start = 40.dp, end = 40.dp, top = 92.dp, bottom = 28.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
    // Catégories
    Glass(Modifier.width(250.dp).fillMaxHeight(), padding = 10.dp) {
      LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        item { CatLine("Toutes les chaînes", cat == null, state.repo.catalog.channels.size) { cat = null } }
        items(cats) { c -> CatLine(c.name, cat == c.id, state.repo.catalog.channels.count { it.categoryId == c.id }) { cat = c.id } }
      }
    }
    // Chaînes
    Glass(Modifier.width(460.dp).fillMaxHeight(), padding = 10.dp) {
      Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(cats.firstOrNull { it.id == cat }?.name ?: "Toutes les chaînes", style = MaterialTheme.typography.titleLarge, maxLines = 1)
        Text("${channels.size} chaînes", color = Pm.Muted)
      }
      LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items(channels) { c ->
          TvBox(
              // Télécommande : le focus sélectionne (aperçu), OK ouvre en plein écran.
              // Tactile / souris : 1er appui = aperçu, 2e appui sur la même chaîne = plein écran.
              onClick = { if (current?.id == c.id) playChannel(state, c) else focused = c },
              modifier = Modifier.fillMaxWidth().height(62.dp).onFocusChanged { if (it.isFocused) focused = c },
              color = if (current?.id == c.id) Color(0x1FFFFFFF) else Color.Transparent,
              focusScale = 1.02f,
          ) {
            Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
              Text("${c.number}", color = Pm.Muted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(32.dp))
              Box(Modifier.size(52.dp, 40.dp).clip(RoundedCornerShape(8.dp)).background(Color(0x1FFFFFFF)), contentAlignment = Alignment.Center) {
                if (!c.logo.isNullOrBlank()) AsyncImage(c.logo, null, Modifier.size(44.dp, 34.dp), contentScale = ContentScale.Fit)
                else Text(c.name.take(4).uppercase(), style = MaterialTheme.typography.labelMedium)
              }
              Text(c.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, modifier = Modifier.weight(1f))
              if (c.catchupDays > 0) Text("Revoir", style = MaterialTheme.typography.labelMedium, color = Pm.Muted)
            }
          }
        }
      }
    }
    // Aperçu
    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
      Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(20.dp)).background(Color(0xFF000000))) {
        if (!current?.logo.isNullOrBlank()) AsyncImage(current?.logo, null, Modifier.align(Alignment.Center).size(160.dp, 110.dp), contentScale = ContentScale.Fit)
        // Aperçu vidéo de la chaîne sélectionnée
        LivePreview(current?.let { state.repo.source?.liveUrl(it) }, Modifier.fillMaxSize())
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) { Tag("EN DIRECT", filled = true) }
      }
      Glass(Modifier.fillMaxWidth().weight(1f), padding = 18.dp) {
        val now = epg.firstOrNull()
        val next = epg.getOrNull(1)
        Text(listOfNotNull(current?.number?.toString(), current?.name, now?.let { "${hm.format(Date(it.startMs))} – ${hm.format(Date(it.endMs))}" }).joinToString(" · "), color = Pm.Muted, maxLines = 1)
        Text(now?.title ?: current?.name ?: "", style = MaterialTheme.typography.titleLarge, maxLines = 2, modifier = Modifier.padding(top = 6.dp))
        now?.description?.takeIf { it.isNotBlank() }?.let { Text(it, color = Pm.Soft, maxLines = 3, modifier = Modifier.padding(top = 6.dp)) }
        next?.let { Text("Ensuite · ${hm.format(Date(it.startMs))} ${it.title}", color = Pm.Muted, modifier = Modifier.padding(top = 8.dp), maxLines = 1) }
        Box(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          PillButton("Regarder", icon = PmIcons.Play, primary = true, height = 44.dp, onClick = { current?.let { playChannel(state, it) } })
          PillButton("Guide TV", icon = PmIcons.Guide, height = 44.dp, onClick = onGuide)
        }
      }
    }
  }
}

@Composable
private fun CatLine(name: String, selected: Boolean, count: Int, onClick: () -> Unit) {
  TvBox(onClick = onClick, modifier = Modifier.fillMaxWidth().height(44.dp), color = if (selected) Color(0x29FFFFFF) else Color.Transparent, focusScale = 1.02f) {
    Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
      Text(name, style = MaterialTheme.typography.titleMedium, color = if (selected) Color.White else Pm.Soft, maxLines = 1, modifier = Modifier.weight(1f))
      Text("$count", style = MaterialTheme.typography.labelMedium, color = Pm.Faint)
    }
  }
}

// ------------------------------------------------------------------ Films / Séries

/** Écran commun Films / Séries : langues, onglets, grille d'affiches. */
@Composable
private fun VodGrid(state: AppState, title: String, cats: List<Category>, serie: Boolean) {
  val kids = state.profile?.kids == true
  val visible = state.repo.visibleCategories(cats, kids)
  val langs = visible.map { splitLang(it).first }.distinct()
  var lang by rememberSaveable(title) { mutableStateOf(langs.firstOrNull() ?: "") }
  val tabs = visible.filter { splitLang(it).first == lang }
  var tab by rememberSaveable(title, lang) { mutableStateOf(tabs.firstOrNull()?.id) }
  val tabId = tab?.takeIf { id -> tabs.any { it.id == id } } ?: tabs.firstOrNull()?.id

  Backdrop(null, fallback = if (serie) 2 else 6, scrim = Scrim.HEAVY)
  Column(Modifier.fillMaxSize().padding(start = 52.dp, top = 96.dp, end = 40.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    // Titre seul, puis les langues sur leur propre ligne (plus de chips coupées contre le titre)
    Text(title, style = MaterialTheme.typography.headlineMedium)
    if (langs.size > 1 || langs.firstOrNull()?.isNotBlank() == true) {
      LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(end = 24.dp)) {
        items(langs) { l -> Chip(l.ifBlank { "Tout" }, l == lang, { lang = l }) }
      }
    }
    // Sous-onglets seulement s'il y en a plusieurs
    if (tabs.size > 1) {
      LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { items(tabs) { c -> Chip(splitLang(c).second, c.id == tabId, { tab = c.id }) } }
    }

    if (serie) {
      val cached = state.repo.catalog.series.filter { it.categoryId == tabId }
      var fetched by remember(tabId) { mutableStateOf<List<com.izicom.promax.data.model.Series>?>(null) }
      if (tabId != null) LaunchedEffect(tabId) { fetched = runCatching { state.repo.source?.series(tabId) }.getOrNull().orEmpty() }
      val list = fetched?.ifEmpty { cached } ?: cached
      if (list.isEmpty()) { if (cached.isEmpty() && fetched == null) LoadingVod() else EmptyVod(state, title) }
      LazyVerticalGrid(
          columns = GridCells.Adaptive(150.dp),
          contentPadding = PaddingValues(top = 8.dp, bottom = 40.dp),
          horizontalArrangement = Arrangement.spacedBy(18.dp),
          verticalArrangement = Arrangement.spacedBy(22.dp),
      ) { items(list) { s -> PosterCard(s.title, s.poster, { state.go(Route.SeriesDetail(s)) }, subtitle = s.year, width = 140.dp, height = 200.dp) } }
    } else {
      val cached = state.repo.catalog.movies.filter { it.categoryId == tabId }
      var fetched by remember(tabId) { mutableStateOf<List<com.izicom.promax.data.model.Movie>?>(null) }
      if (tabId != null) LaunchedEffect(tabId) { fetched = runCatching { state.repo.source?.movies(tabId) }.getOrNull().orEmpty() }
      val list = fetched?.ifEmpty { cached } ?: cached
      if (list.isEmpty()) { if (cached.isEmpty() && fetched == null) LoadingVod() else EmptyVod(state, title) }
      LazyVerticalGrid(
          columns = GridCells.Adaptive(150.dp),
          contentPadding = PaddingValues(top = 8.dp, bottom = 40.dp),
          horizontalArrangement = Arrangement.spacedBy(18.dp),
          verticalArrangement = Arrangement.spacedBy(22.dp),
      ) { items(list) { m -> PosterCard(m.title, m.poster, { state.go(Route.MovieDetail(m)) }, subtitle = m.year, width = 140.dp, height = 200.dp) } }
    }
  }
}

@Composable
private fun LoadingVod() {
  Text("Chargement…", style = MaterialTheme.typography.labelMedium, color = Pm.Soft)
}

/** Liste vide : on affiche directement ce que le serveur a répondu (à envoyer en capture). */
@Composable
private fun EmptyVod(state: AppState, title: String) {
  val src = state.repo.source as? ProMaxSource
  var diag by remember { mutableStateOf<String?>(null) }
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      LiveDot()
      Text("Aucun titre reçu du serveur pour « $title ».", color = Pm.Soft)
    }
    if (src != null) {
      LaunchedEffect(Unit) { diag = runCatching { src.diagnostic() }.getOrElse { "Erreur : ${it.message}" } }
      Text(diag ?: "Analyse de la réponse du serveur…", style = MaterialTheme.typography.labelMedium, color = Pm.Soft, maxLines = 14)
    }
  }
}

@Composable
fun MoviesSection(state: AppState) = VodGrid(state, "Films", state.repo.catalog.movieCategories, serie = false)

@Composable
fun SeriesSection(state: AppState) = VodGrid(state, "Séries", state.repo.catalog.seriesCategories, serie = true)
