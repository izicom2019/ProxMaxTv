package com.izicom.promax.ui.screens

import com.izicom.promax.ui.components.BLEED
import com.izicom.promax.ui.components.bleed
import com.izicom.promax.ui.components.Backdrop
import com.izicom.promax.ui.components.DetailBackdrop
import com.izicom.promax.ui.components.Scrim
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.withFrameNanos
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.izicom.promax.data.model.Episode
import com.izicom.promax.data.model.Playable
import com.izicom.promax.data.model.Series
import com.izicom.promax.data.model.SeriesDetails
import com.izicom.promax.ui.AppState
import com.izicom.promax.ui.Route
import com.izicom.promax.ui.components.Chip
import com.izicom.promax.ui.components.Placeholder
import com.izicom.promax.ui.components.PmButton
import com.izicom.promax.ui.components.TvBox
import com.izicom.promax.ui.theme.Pm
import kotlinx.coroutines.launch

private const val RANGE = 20

@Composable
fun SeriesScreen(state: AppState, series: Series) {
  val profileId = state.profile?.id ?: "p1"
  val progress by state.repo.store.progress(profileId).collectAsState(initial = emptyMap())
  val watchedSet by state.repo.store.watched(profileId).collectAsState(initial = emptySet())
  val favorites by state.repo.store.favorites(profileId).collectAsState(initial = emptySet())
  var details by remember { mutableStateOf<SeriesDetails?>(null) }
  var season by remember { mutableIntStateOf(-1) }
  val scope = rememberCoroutineScope()
  val listState = rememberLazyListState()
  val requesters = remember { mutableMapOf<Int, FocusRequester>() }
  var focusedIndex by remember { mutableIntStateOf(0) }

  LaunchedEffect(series.id) {
    val d = state.repo.source?.seriesDetails(series) ?: return@LaunchedEffect
    details = d
    // Série suivie : la nouveauté est vue, on retient le nombre d'épisodes actuel
    val total = d.seasons.values.sumOf { it.size }
    if (total > 0) launch { state.repo.store.seenSeries(profileId, series.id, total) }
    // Saison de départ : celle du dernier épisode regardé, sinon la première
    val lastSeen = progress.values.filter { it.key.startsWith("ep:") }
        .mapNotNull { pr -> d.seasons.entries.firstOrNull { (_, eps) -> eps.any { "ep:${it.id}" == pr.key } }?.key }
        .firstOrNull()
    season = lastSeen ?: d.seasons.keys.firstOrNull() ?: 1
  }

  val episodes: List<Episode> = details?.seasons?.get(season).orEmpty()

  /** Fait défiler la liste jusqu'à [index] puis y place le focus. */
  fun jumpTo(index: Int) {
    if (episodes.isEmpty()) return
    val target = index.coerceIn(0, episodes.lastIndex)
    scope.launch {
      listState.scrollToItem(target)
      withFrameNanos {}
      runCatching { requesters[target]?.requestFocus() }
    }
  }

  fun play(index: Int) {
    val src = state.repo.source ?: return
    // Série commencée = série suivie (badge « Nouvel épisode » à la prochaine nouveauté)
    scope.launch { state.repo.store.follow(profileId, series, details?.seasons?.values?.sumOf { it.size } ?: -1) }
    val list = episodes.map { e ->
      Playable("ep:${e.id}", series.title, "S${e.season} · É${e.number} · ${e.title}", src.episodeUrl(e), group = "series:${series.id}")
    }
    val start = progress[list[index].key]?.positionMs ?: 0L
    // Enchaînement : fin de la saison puis saisons suivantes
    val later = details?.seasons.orEmpty().keys.filter { it > season }.sorted().flatMap { k ->
      details?.seasons?.get(k).orEmpty().map { e ->
        Playable("ep:${e.id}", series.title, "S${e.season} · É${e.number} · ${e.title}", src.episodeUrl(e), group = "series:${series.id}")
      }
    }
    state.go(Route.Player(list[index], start, "series:${series.id}", series.poster, queue = list.drop(index + 1) + later))
  }

  val resumeIndex = episodes.indexOfFirst { progress.containsKey("ep:${it.id}") }.takeIf { it >= 0 }

  DetailBackdrop(details?.series?.backdrop, series.poster, fallback = series.id.hashCode())
  Row(Modifier.fillMaxSize().padding(start = 52.dp, end = 40.dp, top = 40.dp, bottom = 28.dp), horizontalArrangement = Arrangement.spacedBy(36.dp)) {
    // --- Fiche de la série ---
    Column(Modifier.width(380.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
      Box(Modifier.fillMaxWidth().height(214.dp).clip(RoundedCornerShape(18.dp))) {
        Placeholder(series.title, Modifier.fillMaxSize())
        // Image paysage si le serveur en a une, sinon le haut de l'affiche (visages / titre)
        AsyncImage(details?.series?.backdrop ?: series.poster, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
      }
      Text(series.title, style = MaterialTheme.typography.headlineMedium, maxLines = 2)
      val d = details?.series ?: series
      Text(
          listOfNotNull(d.year, d.genre, "${details?.seasons?.size ?: "…"} saisons", d.rating?.let { "★ $it" }).joinToString(" · "),
          style = MaterialTheme.typography.bodyMedium,
          color = Pm.Muted,
      )
      d.plot?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Pm.Soft, maxLines = 5) }
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PmButton(
            if (resumeIndex != null) "Reprendre É${episodes[resumeIndex].number}" else "Lecture",
            onClick = { if (episodes.isNotEmpty()) play(resumeIndex ?: 0) },
            primary = true,
        )
        val favKey = "series:${series.id}"
        PmButton(if (favKey in favorites) "✓ Ma liste" else "+ Ma liste", onClick = {
          scope.launch { state.repo.store.toggleFavoriteSeries(profileId, series) }
        })
      }
    }

    // --- Saisons + épisodes ---
    Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(22.dp)).background(Color(0xB8121216)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      LazyRow(modifier = Modifier.bleed(), horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(start = BLEED, end = 24.dp, top = 6.dp, bottom = 6.dp)) {
        itemsIndexed(details?.seasons?.keys?.toList().orEmpty()) { _, s ->
          Chip("Saison $s", s == season, { season = s; focusedIndex = 0 })
        }
      }
      if (episodes.size > RANGE) {
        // Sauts rapides par tranches de 20 + dernier épisode
        Row(
            Modifier.fillMaxWidth().background(Pm.Card, RoundedCornerShape(14.dp)).padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("Aller à", style = MaterialTheme.typography.labelMedium, color = Pm.Muted, modifier = Modifier.padding(horizontal = 6.dp))
          LazyRow(Modifier.bleed().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(start = BLEED, end = 24.dp, top = 6.dp, bottom = 6.dp)) {
            itemsIndexed((episodes.indices step RANGE).toList()) { _, from ->
              val to = minOf(from + RANGE, episodes.size)
              Chip("${episodes[from].number}–${episodes[to - 1].number}", focusedIndex in from until to, { jumpTo(from) })
            }
          }
          PmButton("Dernier épisode", onClick = { jumpTo(episodes.lastIndex) })
        }
      }
      LazyColumn(
          state = listState,
          modifier = Modifier.fillMaxSize().onPreviewKeyEvent { e ->
            if (e.type != KeyEventType.KeyDown || episodes.isEmpty()) return@onPreviewKeyEvent false
            when (e.key) {
              // Boucle : HAUT sur le 1er → dernier ; BAS sur le dernier → 1er
              Key.DirectionUp -> if (focusedIndex == 0) { jumpTo(episodes.lastIndex); true } else false
              Key.DirectionDown -> if (focusedIndex == episodes.lastIndex) { jumpTo(0); true } else false
              // Sauts de 10 épisodes avec CH+/CH-, Page, Avance/Retour rapide
              Key.ChannelDown, Key.PageDown, Key.MediaFastForward, Key.MediaNext -> { jumpTo(focusedIndex + 10); true }
              Key.ChannelUp, Key.PageUp, Key.MediaRewind, Key.MediaPrevious -> { jumpTo(focusedIndex - 10); true }
              else -> false
            }
          },
          verticalArrangement = Arrangement.spacedBy(10.dp),
          contentPadding = PaddingValues(bottom = 24.dp),
      ) {
        itemsIndexed(episodes) { i, e ->
          val fr = remember { FocusRequester() }
          DisposableEffect(i, fr) {
            requesters[i] = fr
            onDispose { requesters.remove(i) }
          }
          val pr = progress["ep:${e.id}"]
          EpisodeRow(
              e,
              watched = "ep:${e.id}" in watchedSet || pr?.let { it.durationMs > 0 && it.positionMs > it.durationMs * 0.9 } == true,
              fraction = pr?.let { if (it.durationMs > 0) it.positionMs.toFloat() / it.durationMs else null },
              modifier = Modifier.focusRequester(fr).onFocusChanged { if (it.isFocused) focusedIndex = i },
              onClick = { play(i) },
          )
        }
      }
    }
  }
}

@Composable
private fun EpisodeRow(e: Episode, watched: Boolean, fraction: Float?, modifier: Modifier, onClick: () -> Unit) {
  TvBox(onClick = onClick, modifier = modifier.fillMaxWidth().height(88.dp), color = Pm.Card, focusScale = 1.02f) {
    Row(Modifier.fillMaxSize().padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
      Box(Modifier.size(128.dp, 72.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF2A2022))) {
        if (!e.still.isNullOrBlank()) AsyncImage(e.still, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Text("${e.number}", style = MaterialTheme.typography.headlineMedium, color = Pm.Soft, modifier = Modifier.align(Alignment.Center))
        if (fraction != null) {
          Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color(0x99000000))) {
            Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(4.dp).background(Pm.Red))
          }
        }
      }
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("${e.number}. ${e.title}", style = MaterialTheme.typography.titleMedium, maxLines = 1)
        Text(listOfNotNull("Saison ${e.season}", e.durationMin?.let { "$it min" }).joinToString(" · "), style = MaterialTheme.typography.labelMedium, color = Pm.Muted)
      }
      when {
        watched -> Text("Vu", color = Pm.Ok, style = MaterialTheme.typography.labelLarge)
        fraction != null -> Text("En cours", color = Pm.RedText, style = MaterialTheme.typography.labelLarge)
      }
    }
  }
}
