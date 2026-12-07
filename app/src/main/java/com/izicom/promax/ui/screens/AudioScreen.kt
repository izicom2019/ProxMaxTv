package com.izicom.promax.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.izicom.promax.data.model.Playable
import com.izicom.promax.data.remote.AudioItem
import com.izicom.promax.data.remote.AudioKind
import com.izicom.promax.data.remote.AudioSource
import com.izicom.promax.data.remote.AudioTrack
import com.izicom.promax.ui.AppState
import com.izicom.promax.ui.Route
import com.izicom.promax.ui.components.Backdrop
import com.izicom.promax.ui.components.Chip
import com.izicom.promax.ui.components.Glass
import com.izicom.promax.ui.components.PillButton
import com.izicom.promax.ui.components.PmIcons
import com.izicom.promax.ui.components.PosterCard
import com.izicom.promax.ui.components.Scrim
import com.izicom.promax.ui.components.TvBox
import com.izicom.promax.ui.theme.Pm

/** Musique (quran = false) ou Coran (quran = true) : albums / artistes / playlists, puis les titres. */
@Composable
fun AudioSection(state: AppState, quran: Boolean) {
  val kinds = listOf(AudioKind.ALBUM, AudioKind.ARTIST, AudioKind.PLAYLIST)
  fun label(k: AudioKind) = when (k) {
    AudioKind.ALBUM -> if (quran) "Récitations" else "Albums"
    AudioKind.ARTIST -> if (quran) "Récitateurs" else "Artistes"
    AudioKind.PLAYLIST -> "Playlists"
  }
  var kind by rememberSaveable(quran) { mutableStateOf(AudioKind.ALBUM) }
  var items by remember(quran, kind) { mutableStateOf<List<AudioItem>?>(null) }
  // Navigation interne : artiste → ses albums → titres
  var artist by remember(quran) { mutableStateOf<AudioItem?>(null) }
  var artistAlbums by remember(quran, artist) { mutableStateOf<List<AudioItem>?>(null) }
  var opened by remember(quran) { mutableStateOf<AudioItem?>(null) }

  LaunchedEffect(quran, kind) { items = runCatching { AudioSource.items(quran, kind) }.getOrDefault(emptyList()) }
  LaunchedEffect(quran, artist) {
    val a = artist ?: return@LaunchedEffect
    artistAlbums = runCatching { AudioSource.artistAlbums(quran, a.id) }.getOrDefault(emptyList())
  }
  BackHandler(enabled = opened != null || artist != null) {
    if (opened != null) opened = null else artist = null
  }

  Backdrop(null, fallback = if (quran) 3 else 4, scrim = Scrim.HEAVY)
  Column(Modifier.fillMaxSize().padding(start = 52.dp, top = 96.dp, end = 40.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Text(
        listOfNotNull(if (quran) "Coran" else "Musique", artist?.name, opened?.name).joinToString("  ›  "),
        style = MaterialTheme.typography.headlineMedium,
        maxLines = 1,
    )
    val o = opened
    when {
      o != null -> Tracks(state, quran, o)
      artist != null -> Grid(artistAlbums, quran) { opened = it }
      else -> {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { items(kinds) { k -> Chip(label(k), k == kind, { kind = k }) } }
        Grid(items, quran) { if (it.kind == AudioKind.ARTIST) artist = it else opened = it }
      }
    }
  }
}

@Composable
private fun Grid(list: List<AudioItem>?, quran: Boolean, onOpen: (AudioItem) -> Unit) {
  when {
    list == null -> Text("Chargement…", color = Pm.Soft)
    list.isEmpty() -> Empty()
    else -> LazyVerticalGrid(
        columns = GridCells.Adaptive(170.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 40.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) { items(list.distinctBy { it.kind.name + it.id }, key = { it.kind.name + it.id }) { a -> PosterCard(a.name, a.art, { onOpen(a) }, subtitle = a.sub, width = 160.dp, height = 160.dp) } }
  }
}

@Composable
private fun Empty() {
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text("Rien reçu du serveur audio.", color = Pm.Soft)
    AudioSource.lastError.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = Pm.Muted, maxLines = 4) }
  }
}

@Composable
private fun Tracks(state: AppState, quran: Boolean, item: AudioItem) {
  var tracks by remember(item) { mutableStateOf<List<AudioTrack>?>(null) }
  LaunchedEffect(item) { tracks = runCatching { AudioSource.tracks(quran, item) }.getOrDefault(emptyList()) }
  val list = tracks
  Row(Modifier.fillMaxSize().padding(bottom = 28.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
    Column(Modifier.width(240.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Box(Modifier.size(240.dp).clip(RoundedCornerShape(18.dp))) {
        if (!item.art.isNullOrBlank()) AsyncImage(item.art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
      }
      item.sub?.let { Text(it, color = Pm.Soft, maxLines = 2) }
      if (!list.isNullOrEmpty()) PillButton("Tout lire", icon = PmIcons.Play, primary = true, height = 44.dp, onClick = { play(state, list, 0) })
    }
    Glass(Modifier.weight(1f).fillMaxHeight(), padding = 10.dp) {
      when {
        list == null -> Text("Chargement…", color = Pm.Soft, modifier = Modifier.padding(12.dp))
        list.isEmpty() -> Empty()
        else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          itemsIndexed(list, key = { i, t -> "$i:${t.id}" }) { i, t ->
            TvBox(onClick = { play(state, list, i) }, modifier = Modifier.fillMaxWidth().height(56.dp), color = Color.Transparent, focusScale = 1.02f) {
              Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("${i + 1}", color = Pm.Muted, modifier = Modifier.width(30.dp))
                Column(Modifier.weight(1f)) {
                  Text(t.title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                  t.artist?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = Pm.Muted, maxLines = 1) }
                }
              }
            }
          }
        }
      }
    }
  }
}

/** Lecture du titre [index] ; les suivants passent en file d'attente (enchaînement automatique). */
private fun play(state: AppState, list: List<AudioTrack>, index: Int) {
  fun p(t: AudioTrack) = Playable("audio:${t.id}", t.title, t.artist.orEmpty(), t.url)
  val t = list[index]
  state.go(Route.Player(p(t), startMs = 0, aspectKey = "audio", poster = t.art, queue = list.drop(index + 1).map(::p)))
}
