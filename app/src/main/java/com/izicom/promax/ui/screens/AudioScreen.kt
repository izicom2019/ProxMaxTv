package com.izicom.promax.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.izicom.promax.data.remote.AudioItem
import com.izicom.promax.data.remote.AudioKind
import com.izicom.promax.data.remote.AudioSource
import com.izicom.promax.data.remote.AudioTrack
import com.izicom.promax.player.AudioPlayer
import com.izicom.promax.ui.AppState
import com.izicom.promax.ui.components.Backdrop
import com.izicom.promax.ui.components.Chip
import com.izicom.promax.ui.components.Glass
import com.izicom.promax.ui.components.PillButton
import com.izicom.promax.ui.components.PmIcons
import com.izicom.promax.ui.components.Scrim
import com.izicom.promax.ui.components.TvBox
import com.izicom.promax.ui.theme.Pm
import kotlinx.coroutines.delay

/**
 * Musique (quran = false) ou Coran (quran = true), comme la maquette :
 * rubriques en haut, grille d'albums / cercles de récitateurs, et en bas la barre
 * « En lecture » (pochette, progression, commandes, playlist de l'album).
 * La lecture se fait dans cette page, pas dans le lecteur vidéo plein écran.
 */
@Composable
fun AudioSection(state: AppState, quran: Boolean) {
  val kinds = if (quran) listOf(AudioKind.ARTIST, AudioKind.ALBUM, AudioKind.PLAYLIST) else listOf(AudioKind.ALBUM, AudioKind.ARTIST, AudioKind.PLAYLIST)
  fun label(k: AudioKind) = when (k) {
    AudioKind.ALBUM -> if (quran) "Récitations" else "Albums"
    AudioKind.ARTIST -> if (quran) "Récitateurs" else "Artistes"
    AudioKind.PLAYLIST -> "Playlists"
  }
  var kind by rememberSaveable(quran) { mutableStateOf(kinds.first()) }
  var items by remember(quran, kind) { mutableStateOf<List<AudioItem>?>(null) }
  var artist by remember(quran) { mutableStateOf<AudioItem?>(null) }
  var artistAlbums by remember(quran, artist) { mutableStateOf<List<AudioItem>?>(null) }
  var opened by remember(quran) { mutableStateOf<AudioItem?>(null) }
  val audio = state.audio

  LaunchedEffect(quran, kind) { items = runCatching { AudioSource.items(quran, kind) }.getOrDefault(emptyList()) }
  LaunchedEffect(quran, artist) {
    val a = artist ?: return@LaunchedEffect
    artistAlbums = runCatching { AudioSource.artistAlbums(quran, a.id) }.getOrDefault(emptyList())
  }
  BackHandler(enabled = opened != null || artist != null) { if (opened != null) opened = null else artist = null }

  val bar = audio.queue.isNotEmpty()
  Backdrop(null, fallback = if (quran) 3 else 4, scrim = if (quran) Scrim.HEAVY else Scrim.LEFT)
  Column(
      Modifier.fillMaxSize().padding(start = 56.dp, top = 96.dp, end = 40.dp, bottom = if (bar) 240.dp else 0.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      Text(
          listOfNotNull(if (quran) "Coran" else "Musique", artist?.name, opened?.name).joinToString("  ›  "),
          style = MaterialTheme.typography.headlineMedium, maxLines = 1,
      )
      if (artist == null && opened == null) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { items(kinds) { k -> Chip(label(k), k == kind, { kind = k }) } }
      }
    }
    val o = opened
    when {
      o != null -> Tracks(audio, quran, o)
      artist != null -> Grid(artistAlbums, round = false) { opened = it }
      else -> Grid(items, round = kind == AudioKind.ARTIST) { if (it.kind == AudioKind.ARTIST) artist = it else opened = it }
    }
  }
  if (bar) NowPlaying(audio)
}

/** Grille d'albums (carrés) ou de récitateurs / artistes (cercles). */
@Composable
private fun Grid(list: List<AudioItem>?, round: Boolean, onOpen: (AudioItem) -> Unit) {
  when {
    list == null -> Text("Chargement…", color = Pm.Soft)
    list.isEmpty() -> Empty()
    else -> LazyVerticalGrid(
        columns = GridCells.Adaptive(176.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
      items(list.distinctBy { it.kind.name + it.id }, key = { it.kind.name + it.id }) { a ->
        Column(horizontalAlignment = if (round) Alignment.CenterHorizontally else Alignment.Start, verticalArrangement = Arrangement.spacedBy(8.dp)) {
          TvBox(
              onClick = { onOpen(a) },
              modifier = Modifier.size(if (round) 132.dp else 160.dp),
              shape = if (round) CircleShape else RoundedCornerShape(14.dp),
              color = Pm.Surface,
          ) {
            if (!a.art.isNullOrBlank()) AsyncImage(a.art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
          }
          val align = if (round) TextAlign.Center else TextAlign.Start
          Text(a.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, textAlign = align, modifier = Modifier.width(160.dp))
          a.sub?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = Pm.Muted, maxLines = 1, textAlign = align, modifier = Modifier.width(160.dp)) }
        }
      }
    }
  }
}

@Composable
private fun Empty() {
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text("Rien reçu du serveur audio.", color = Pm.Soft)
    AudioSource.lastError.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = Pm.Muted, maxLines = 6) }
  }
}

/** Titres de l'album / de la playlist ouvert(e). */
@Composable
private fun Tracks(audio: AudioPlayer, quran: Boolean, item: AudioItem) {
  var tracks by remember(item) { mutableStateOf<List<AudioTrack>?>(null) }
  LaunchedEffect(item) { tracks = runCatching { AudioSource.tracks(quran, item) }.getOrDefault(emptyList()) }
  val list = tracks
  Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
    Column(Modifier.width(220.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Box(Modifier.size(220.dp).clip(RoundedCornerShape(18.dp)).background(Pm.Surface)) {
        if (!item.art.isNullOrBlank()) AsyncImage(item.art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
      }
      item.sub?.let { Text(it, color = Pm.Soft, maxLines = 2) }
      if (!list.isNullOrEmpty()) PillButton("Tout écouter", icon = PmIcons.Play, primary = true, height = 44.dp, onClick = { audio.play(list, 0, item.name) })
    }
    Glass(Modifier.weight(1f).fillMaxHeight(), padding = 10.dp) {
      when {
        list == null -> Text("Chargement…", color = Pm.Soft, modifier = Modifier.padding(12.dp))
        list.isEmpty() -> Empty()
        else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          itemsIndexed(list, key = { i, t -> "$i:${t.id}" }) { i, t ->
            val now = audio.current?.id == t.id && audio.source == item.name
            TrackRow(i, t, now) { audio.play(list, i, item.name) }
          }
        }
      }
    }
  }
}

@Composable
private fun TrackRow(i: Int, t: AudioTrack, now: Boolean, onClick: () -> Unit) {
  TvBox(onClick = onClick, modifier = Modifier.fillMaxWidth().height(52.dp), color = if (now) Color(0x24FFFFFF) else Color.Transparent, focusScale = 1.02f) {
    Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
      Text(if (now) "▶" else "${i + 1}", color = if (now) Pm.RedText else Pm.Muted, modifier = Modifier.width(28.dp))
      Column(Modifier.weight(1f)) {
        Text(t.title, style = MaterialTheme.typography.titleMedium, fontWeight = if (now) FontWeight.SemiBold else FontWeight.Medium, color = if (now) Pm.RedText else Pm.Text, maxLines = 1)
        t.artist?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = Pm.Muted, maxLines = 1) }
      }
    }
  }
}

/** Barre « En lecture » : pochette, titre, progression, commandes, playlist de l'album. */
@Composable
private fun NowPlaying(audio: AudioPlayer) {
  LaunchedEffect(Unit) { while (true) { audio.tick(); delay(500) } }
  val t = audio.current ?: return
  Box(Modifier.fillMaxSize()) {
    Glass(
        Modifier.align(Alignment.BottomCenter).padding(start = 56.dp, end = 40.dp, bottom = 24.dp).fillMaxWidth().height(206.dp),
        radius = 22.dp, padding = 18.dp,
    ) {
      Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        Box(Modifier.size(164.dp).clip(RoundedCornerShape(14.dp)).background(Pm.Surface)) {
          if (!t.art.isNullOrBlank()) AsyncImage(t.art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("En lecture · ${audio.source}", style = MaterialTheme.typography.labelMedium, color = Pm.Muted, maxLines = 1)
          Text(t.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 1)
          t.artist?.let { Text(it, color = Pm.Soft, maxLines = 1) }
          val d = audio.durationMs
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(mmss(audio.positionMs), style = MaterialTheme.typography.labelMedium, color = Pm.Soft)
            Box(Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x33FFFFFF))) {
              Box(Modifier.fillMaxWidth(if (d > 0) (audio.positionMs.toFloat() / d).coerceIn(0f, 1f) else 0f).height(5.dp).background(Pm.Red))
            }
            Text(if (d > 0) mmss(d) else "--:--", style = MaterialTheme.typography.labelMedium, color = Pm.Soft)
          }
          Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Round(PmIcons.Prev, "Précédent", { audio.previous() })
            Round(if (audio.playing) PmIcons.Pause else PmIcons.Play, "Lecture / pause", { audio.toggle() }, main = true)
            Round(PmIcons.Next, "Suivant", { audio.next() })
            val err = audio.error
            when {
              audio.buffering -> Text("Chargement…", style = MaterialTheme.typography.labelMedium, color = Pm.Muted)
              err != null -> Text(err, style = MaterialTheme.typography.labelMedium, color = Pm.RedText)
            }
          }
        }
        // Playlist de l'album en cours, centrée sur le titre joué
        val listState = rememberLazyListState()
        LaunchedEffect(audio.index) { runCatching { listState.animateScrollToItem((audio.index - 1).coerceAtLeast(0)) } }
        LazyColumn(Modifier.width(380.dp).fillMaxHeight(), state = listState, verticalArrangement = Arrangement.spacedBy(2.dp)) {
          itemsIndexed(audio.queue, key = { i, q -> "$i:${q.id}" }) { i, q ->
            val now = i == audio.index
            TvBox(onClick = { audio.jump(i) }, modifier = Modifier.fillMaxWidth().height(40.dp), color = if (now) Color(0x24FFFFFF) else Color.Transparent, focusScale = 1.02f) {
              Row(Modifier.fillMaxSize().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("${i + 1}", style = MaterialTheme.typography.labelMedium, color = Pm.Muted, modifier = Modifier.width(22.dp))
                Text(q.title, maxLines = 1, color = if (now) Pm.RedText else Pm.Text, fontWeight = if (now) FontWeight.SemiBold else FontWeight.Medium, modifier = Modifier.weight(1f))
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun Round(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit, main: Boolean = false) {
  val s = if (main) 56.dp else 46.dp
  TvBox(onClick = onClick, modifier = Modifier.size(s), shape = CircleShape, color = if (main) Pm.Red else Color(0x24FFFFFF), focusScale = 1.12f) {
    Icon(icon, label, tint = Color.White, modifier = Modifier.align(Alignment.Center).size(22.dp))
  }
}

private fun mmss(ms: Long): String {
  val s = ms / 1000
  return "%d:%02d".format(s / 60, s % 60)
}
