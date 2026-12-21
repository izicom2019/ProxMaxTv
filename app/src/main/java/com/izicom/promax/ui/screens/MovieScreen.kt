package com.izicom.promax.ui.screens

import com.izicom.promax.ui.components.Backdrop
import com.izicom.promax.ui.components.DetailBackdrop
import com.izicom.promax.ui.components.Scrim
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.izicom.promax.data.model.Movie
import com.izicom.promax.data.model.Playable
import com.izicom.promax.ui.AppState
import com.izicom.promax.ui.Route
import com.izicom.promax.ui.components.Placeholder
import com.izicom.promax.ui.components.PmButton
import com.izicom.promax.ui.theme.Pm
import kotlinx.coroutines.launch

@Composable
fun MovieScreen(state: AppState, movie: Movie) {
  val profileId = state.profile?.id ?: "p1"
  val progress by state.repo.store.progress(profileId).collectAsState(initial = emptyMap())
  val favorites by state.repo.store.favorites(profileId).collectAsState(initial = emptySet())
  val scope = rememberCoroutineScope()
  val playFocus = remember { FocusRequester() }
  val key = "movie:${movie.id}"
  // Film terminé (≥ 95 %) : on propose « Revoir » depuis le début
  val resume = progress[key]?.takeIf { it.durationMs <= 0 || it.positionMs.toFloat() / it.durationMs < 0.95f }
  val watchedSet by state.repo.store.watched(profileId).collectAsState(initial = emptySet())
  val finished = (progress[key] != null && resume == null) || (resume == null && key in watchedSet)
  // Fiche complète (résumé + lien de lecture) demandée au serveur à l'ouverture
  var full by remember(movie.id) { mutableStateOf(movie) }
  var error by remember { mutableStateOf<String?>(null) }
  // Bande-annonce préparée dès l'ouverture de la fiche : l'appui la lance tout de suite
  val trailerFocus = remember { FocusRequester() }
  var fromTrailer by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
  var trailerIds by remember { mutableStateOf<List<String>?>(null) }
  var wantTrailer by remember { mutableStateOf(false) }
  LaunchedEffect(full.trailer, full.title) { trailerIds = com.izicom.promax.data.remote.Trailer.quickIds(full.title, full.year, full.trailer) }
  LaunchedEffect(wantTrailer, trailerIds) {
    val ids = trailerIds
    if (!wantTrailer || ids == null) return@LaunchedEffect
    wantTrailer = false
    if (ids.isNotEmpty()) { fromTrailer = true; state.go(Route.Trailer(ids, full.title, full.year)) }
    else {
      // Dernier recours : lien vidéo direct fourni par le serveur
      val url = com.izicom.promax.data.remote.Trailer.directUrl(full.trailer)
      if (url != null) state.go(Route.Player(Playable("trailer:${movie.id}", full.title, "Bande-annonce", url), startMs = 0, aspectKey = "trailer", poster = full.poster))
      else error = "Bande-annonce indisponible"
    }
  }
  LaunchedEffect(movie.id) { state.repo.source?.let { full = runCatching { it.movieDetails(movie) }.getOrDefault(movie) } }

  fun play(fromStart: Boolean) {
    val src = state.repo.source ?: return
    scope.launch {
      val m = if (full.url.isNullOrBlank()) runCatching { src.movieDetails(movie) }.getOrDefault(movie).also { full = it } else full
      val url = m.url
      if (url.isNullOrBlank()) {
        error = "Lien de lecture indisponible pour ce film."
        return@launch
      }
      val item = Playable(key, movie.title, listOfNotNull("Film", m.year).joinToString(" · "), url)
      state.go(Route.Player(item, if (fromStart) 0 else resume?.positionMs ?: 0, key, movie.poster))
    }
  }

  LaunchedEffect(Unit) { runCatching { if (fromTrailer) trailerFocus.requestFocus() else playFocus.requestFocus() } }

  DetailBackdrop(full.backdrop, movie.poster, fallback = movie.id.hashCode())
  Row(Modifier.fillMaxSize().padding(start = 56.dp, end = 56.dp, top = 56.dp, bottom = 56.dp), horizontalArrangement = Arrangement.spacedBy(48.dp)) {
    Box(Modifier.size(280.dp, 414.dp).clip(RoundedCornerShape(18.dp))) {
      Placeholder(movie.title, Modifier.fillMaxSize())
      AsyncImage(movie.poster, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
    Column(Modifier.width(620.dp).align(Alignment.CenterVertically), verticalArrangement = Arrangement.spacedBy(16.dp)) {
      Text(full.title, style = MaterialTheme.typography.displaySmall, maxLines = 2)
      Text(listOfNotNull(full.year, full.rating?.let { "★ $it" }).joinToString(" · "), color = Pm.Muted)
      full.plot?.let { Text(it, style = MaterialTheme.typography.bodyLarge, color = Pm.Soft, maxLines = 6) }
      error?.let { Text(it, color = Pm.RedText) }
      Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        PmButton(if (resume != null) "Reprendre" else if (finished) "Revoir" else "Lecture", onClick = { play(finished) }, primary = true, modifier = Modifier.focusRequester(playFocus))
        if (resume != null) PmButton("Depuis le début", onClick = { play(true) })
        PmButton(if (wantTrailer && trailerIds == null) "Recherche…" else "Bande-annonce", onClick = { wantTrailer = true; error = null }, modifier = Modifier.focusRequester(trailerFocus))
        PmButton(if (key in favorites) "✓ Ma liste" else "+ Ma liste", onClick = {
          scope.launch { state.repo.store.toggleFavoriteMovie(profileId, full) }
        })
      }
    }
  }
}
