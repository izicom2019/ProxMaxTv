package com.izicom.promax.ui.screens

import com.izicom.promax.ui.components.BLEED
import com.izicom.promax.ui.components.bleed
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.border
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
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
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
  // Audio : page d'entrée avec deux cartes « Musique » et « Radio » (même présentation ensuite)
  val playingRadio = state.audio.queue.isNotEmpty() && !state.audio.quran && state.audio.origin?.id?.startsWith("radio:") == true
  var mode by rememberSaveable(quran) {
    mutableStateOf<String?>(when { quran -> "MUSIC"; state.audio.queue.isNotEmpty() && !state.audio.quran -> if (playingRadio) "RADIO" else "MUSIC"; else -> null })
  }
  val radios = mode == "RADIO"
  var items by remember(quran, kind) { mutableStateOf<List<AudioItem>?>(null) }
  var artist by remember(quran) { mutableStateOf<AudioItem?>(null) }
  var artistAlbums by remember(quran, artist) { mutableStateOf<List<AudioItem>?>(null) }
  // Retour dans Audio / Coran pendant une écoute : on rouvre directement la page de lecture en cours
  var opened by remember(quran) {
    mutableStateOf(if (state.audio.queue.isNotEmpty() && state.audio.quran == quran) state.audio.origin else null)
  }
  val audio = state.audio

  LaunchedEffect(quran, kind) { items = runCatching { AudioSource.items(quran, kind) }.getOrDefault(emptyList()) }
  LaunchedEffect(quran, artist) {
    val a = artist ?: return@LaunchedEffect
    artistAlbums = runCatching { AudioSource.artistAlbums(quran, a.id) }.getOrDefault(emptyList())
  }
  BackHandler(enabled = opened != null || artist != null || (!quran && mode != null)) {
    when {
      opened != null -> opened = null
      artist != null -> artist = null
      else -> mode = null // retour aux deux cartes Musique / Radio
    }
  }

  // Appui sur le mini-lecteur : rouvre l'album en cours
  LaunchedEffect(state.audioRequest, quran) {
    val req = state.audioRequest ?: return@LaunchedEffect
    if (audio.quran == quran) { artist = null; opened = req; state.audioRequest = null }
  }
  val o0 = opened
  val isCurrent = o0 != null && audio.queue.isNotEmpty() && audio.origin?.let { it.id == o0.id && it.kind == o0.kind } == true
  androidx.compose.runtime.SideEffect { state.audioPageVisible = isCurrent }
  androidx.compose.runtime.DisposableEffect(Unit) { onDispose { state.audioPageVisible = false } }
  var eqOpen by remember { mutableStateOf(false) }

  val bar = false
  Backdrop(null, fallback = if (quran) 3 else 4, scrim = if (quran) Scrim.HEAVY else Scrim.LEFT)
  Column(
      Modifier.fillMaxSize().padding(start = 56.dp, top = 96.dp, end = 40.dp, bottom = if (bar) 110.dp else 24.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      Text(
          listOfNotNull(if (quran) "Coran" else "Audio", if (quran) null else when (mode) { "MUSIC" -> "Musique"; "RADIO" -> "Radio"; else -> null }, artist?.name, opened?.name).joinToString("  ›  "),
          style = MaterialTheme.typography.headlineMedium, maxLines = 1,
      )
      if (artist == null && opened == null && mode == "MUSIC") {
        LazyRow(modifier = Modifier.bleed(), horizontalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(start = BLEED, end = 24.dp, top = 6.dp, bottom = 6.dp)) {
          items(kinds) { k -> Chip(label(k), k == kind, { kind = k }) }
        }
      }
    }
    val o = opened
    when {
      o != null && isCurrent -> LargePlayer(audio, o, onEq = { eqOpen = true }, onStop = { audio.stop(); opened = null })
      !quran && mode == null -> AudioHome(onMusic = { mode = "MUSIC" }, onRadio = { mode = "RADIO" })
      o != null && o.id.startsWith("radio:") -> RadioPane(state) { opened = it }
      o != null -> Tracks(audio, quran, o)
      radios && artist == null -> RadioPane(state) { opened = it }
      artist != null -> Grid(artistAlbums, round = false) { opened = it }
      else -> Grid(items, round = kind == AudioKind.ARTIST) { if (it.kind == AudioKind.ARTIST) artist = it else opened = it }
    }
  }
  if (eqOpen) EqualizerPanel(audio) { eqOpen = false }
}

/** Grille d'albums (carrés) ou de récitateurs / artistes (cercles). */
@Composable
private fun Grid(list: List<AudioItem>?, round: Boolean, fit: Boolean = false, playingId: String? = null, onOpen: (AudioItem) -> Unit) {
  when {
    list == null -> Text("Chargement…", color = Pm.Soft)
    list.isEmpty() -> Empty()
    else -> LazyVerticalGrid(modifier = Modifier.bleed(), 
        columns = GridCells.Adaptive(176.dp),
        contentPadding = PaddingValues(start = BLEED, top = 8.dp, bottom = 24.dp),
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
            if (!a.art.isNullOrBlank()) AsyncImage(a.art, null, if (fit) Modifier.fillMaxSize().padding(16.dp) else Modifier.fillMaxSize(), contentScale = if (fit) ContentScale.Fit else ContentScale.Crop)
            else if (fit) Text(a.name.take(12), style = MaterialTheme.typography.titleSmall, modifier = Modifier.align(Alignment.Center))
            if (a.id == playingId) Text("● En direct", style = MaterialTheme.typography.labelSmall, color = Color.White,
                modifier = Modifier.align(Alignment.TopStart).padding(6.dp).background(Pm.Red, RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp))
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
  fun start(list: List<AudioTrack>, i: Int) = audio.play(list, i, item.name, item, quran)
  var tracks by remember(item) { mutableStateOf<List<AudioTrack>?>(null) }
  LaunchedEffect(item) { tracks = runCatching { AudioSource.tracks(quran, item) }.getOrDefault(emptyList()) }
  val list = tracks
  Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
    Column(Modifier.width(220.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Box(Modifier.size(220.dp).clip(RoundedCornerShape(18.dp)).background(Pm.Surface)) {
        if (!item.art.isNullOrBlank()) AsyncImage(item.art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
      }
      item.sub?.let { Text(it, color = Pm.Soft, maxLines = 2) }
      if (!list.isNullOrEmpty()) PillButton("Tout écouter", icon = PmIcons.Play, primary = true, height = 44.dp, onClick = { start(list, 0) })
    }
    Glass(Modifier.weight(1f).fillMaxHeight(), padding = 10.dp) {
      when {
        list == null -> Text("Chargement…", color = Pm.Soft, modifier = Modifier.padding(12.dp))
        list.isEmpty() -> Empty()
        else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          itemsIndexed(list, key = { i, t -> "$i:${t.id}" }) { i, t ->
            val now = audio.current?.id == t.id && audio.source == item.name
            TrackRow(i, t, now) { start(list, i) }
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

/**
 * Page de l'album en cours de lecture (une seule fois, sans doublon) :
 * à gauche pochette + titre + progression + commandes + égaliseur, à droite les titres.
 */
@Composable
private fun LargePlayer(audio: AudioPlayer, item: AudioItem, onEq: () -> Unit, onStop: () -> Unit) {
  LaunchedEffect(Unit) { while (true) { audio.tick(); delay(500) } }
  val t = audio.current ?: return
  Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
    Column(Modifier.width(360.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Box(Modifier.size(260.dp).clip(RoundedCornerShape(18.dp)).background(Pm.Surface)) {
        val art = t.art ?: item.art
        if (!art.isNullOrBlank()) AsyncImage(art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
      }
      Text(t.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 1)
      t.artist?.let { Text(it, color = Pm.Soft, maxLines = 1) }
      val d = audio.durationMs
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(mmss(audio.positionMs), style = MaterialTheme.typography.labelMedium, color = Pm.Soft)
        Box(Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x33FFFFFF))) {
          Box(Modifier.fillMaxWidth(if (d > 0) (audio.positionMs.toFloat() / d).coerceIn(0f, 1f) else 0f).height(5.dp).background(Pm.Red))
        }
        Text(if (d > 0) mmss(d) else "En direct", style = MaterialTheme.typography.labelMedium, color = if (d > 0) Pm.Soft else Pm.RedText)
      }
      Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Round(PmIcons.Prev, "Précédent", { audio.previous() })
        Round(if (audio.playing) PmIcons.Pause else PmIcons.Play, "Lecture / pause", { audio.toggle() }, main = true)
        Round(PmIcons.Next, "Suivant", { audio.next() })
        if (audio.eqSupported) Chip("Égaliseur", audio.preset != AudioPlayer.Preset.NORMAL || audio.bass > 0, onEq)
        // Arrête la musique, vide la liste, fait disparaître la pastille « En lecture »
        Chip("■ Arrêter", false, onStop)
      }
      val err = audio.error
      when {
        audio.buffering -> Text("Chargement…", style = MaterialTheme.typography.labelMedium, color = Pm.Muted)
        err != null -> Text(err, style = MaterialTheme.typography.labelMedium, color = Pm.RedText)
      }
    }
    val listState = rememberLazyListState()
    LaunchedEffect(audio.index) { runCatching { listState.animateScrollToItem((audio.index - 1).coerceAtLeast(0)) } }
    Glass(Modifier.weight(1f).fillMaxHeight(), padding = 10.dp) {
      LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        itemsIndexed(audio.queue, key = { i, q -> "$i:${q.id}" }) { i, q -> TrackRow(i, q, i == audio.index) { audio.jump(i) } }
      }
    }
  }
}

/**
 * Égaliseur dans une fenêtre au premier plan : la sélection ne peut pas en sortir.
 * Bandes : ◀/▶ pour changer de bande, OK pour régler (▲/▼), OK ou Retour pour valider.
 */
@Composable
private fun EqualizerPanel(audio: AudioPlayer, onClose: () -> Unit) {
  var editing by remember { mutableStateOf<Int?>(null) }
  val first = remember { androidx.compose.ui.focus.FocusRequester() }
  androidx.compose.ui.window.Dialog(
      onDismissRequest = { if (editing != null) editing = null else onClose() },
      properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
  ) {
    LaunchedEffect(Unit) { delay(80); runCatching { first.requestFocus() } }
    Glass(Modifier.width(780.dp), radius = 22.dp, padding = 24.dp) {
      Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text("Égaliseur", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
          Chip("Fermer", false, onClose)
        }
        val presets = AudioPlayer.Preset.entries.filter { it != AudioPlayer.Preset.CUSTOM }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          presets.forEach { p ->
            val sel = p == audio.preset
            Chip(p.label, sel, { audio.choosePreset(p) },
                if (p == audio.preset || (audio.preset == AudioPlayer.Preset.CUSTOM && p == presets.first())) Modifier.focusRequester(first) else Modifier)
          }
          if (audio.preset == AudioPlayer.Preset.CUSTOM) Chip("Perso", true, {})
        }
        Text(
            if (editing == null) "Choisissez une bande et appuyez sur OK pour la régler"
            else "▲ / ▼ pour régler · OK ou Retour pour valider",
            style = MaterialTheme.typography.labelMedium, color = if (editing == null) Pm.Muted else Pm.RedText,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp), modifier = Modifier.fillMaxWidth().height(220.dp)) {
          audio.bandLabels.forEachIndexed { b, label ->
            Band(label, audio.gains[b], editing == b, Modifier.weight(1f),
                onToggle = { editing = if (editing == b) null else b },
                onExit = { editing = null }) { audio.setGain(b, it) }
          }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Basses +", style = MaterialTheme.typography.titleMedium, modifier = Modifier.width(110.dp))
          listOf(0, 3, 6, 10).forEach { lv -> Chip(if (lv == 0) "Off" else "${lv * 10} %", audio.bass == lv, { audio.setBassLevel(lv) }) }
        }
      }
    }
  }
}

/** Une bande : en réglage (OK), ▲/▼ = ±1 dB et la sélection reste dessus ; OK/Retour = valider. */
@Composable
private fun Band(label: String, db: Int, editing: Boolean, modifier: Modifier, onToggle: () -> Unit, onExit: () -> Unit, onChange: (Int) -> Unit) {
  TvBox(
      onClick = onToggle,
      modifier = modifier.fillMaxHeight()
          .then(if (editing) Modifier.border(3.dp, Pm.Red, RoundedCornerShape(14.dp)) else Modifier)
          .onPreviewKeyEvent { e ->
            if (!editing || e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            when (e.key) {
              Key.DirectionUp -> { onChange(db + 1); true }
              Key.DirectionDown -> { onChange(db - 1); true }
              Key.DirectionLeft, Key.DirectionRight -> true // on reste sur la bande pendant le réglage
              Key.Back, Key.Escape -> { onExit(); true }
              else -> false
            }
          },
      color = if (editing) Color(0x33E3262F) else Color(0x1AFFFFFF), focusScale = 1.04f,
  ) {
    Column(Modifier.fillMaxSize().padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text("${if (db > 0) "+" else ""}$db dB", style = MaterialTheme.typography.labelMedium, color = if (editing) Pm.RedText else Pm.Soft)
      // Barre verticale : de -12 à +12 dB
      Box(Modifier.weight(1f).width(8.dp).clip(RoundedCornerShape(4.dp)).background(Color(0x33FFFFFF))) {
        val frac = (db + 12) / 24f
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(frac.coerceIn(0.02f, 1f)).background(Pm.Red))
      }
      Text(label, style = MaterialTheme.typography.labelMedium, color = Pm.Muted)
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


private val RADIO_COUNTRIES = listOf("FR" to "France", "TN" to "Tunisie", "MA" to "Maroc", "DZ" to "Algérie", "BE" to "Belgique", "CA" to "Canada", null to "Monde")
private val RADIO_GENRES = listOf(null to "Tout", "pop" to "Hits", "hip hop" to "Rap", "rnb" to "RnB", "rai" to "Raï", "arabic" to "Oriental", "jazz" to "Jazz", "classical" to "Classique", "rock" to "Rock", "electronic" to "Électro", "news" to "Infos")

/** Page d'entrée d'Audio : deux grandes cartes. */
@Composable
private fun AudioHome(onMusic: () -> Unit, onRadio: () -> Unit) {
  val first = remember { androidx.compose.ui.focus.FocusRequester() }
  LaunchedEffect(Unit) { kotlinx.coroutines.delay(80); runCatching { first.requestFocus() } }
  Row(Modifier.padding(top = 30.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
    listOf(
        Triple("Musique", "Albums, artistes et playlists", onMusic),
        Triple("Radio", "Radios en direct : France, Maghreb, monde", onRadio),
    ).forEachIndexed { i, (t, sub, go) ->
      TvBox(onClick = go, modifier = Modifier.size(420.dp, 240.dp).then(if (i == 0) Modifier.focusRequester(first) else Modifier),
          shape = RoundedCornerShape(22.dp), color = if (i == 0) Color(0xFF2A1418) else Color(0xFF14202A)) {
        Column(Modifier.align(Alignment.BottomStart).padding(28.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(if (i == 0) "♪" else "((•))", style = MaterialTheme.typography.displaySmall, color = Pm.RedText)
          Text(t, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
          Text(sub, color = Pm.Soft)
        }
      }
    }
  }
}

/**
 * Radio : même présentation que Musique — onglets (genres) + bouton Pays, grille de cartes carrées,
 * et la même page de lecture (⏮ ⏭ = station précédente / suivante).
 */
@Composable
private fun RadioPane(state: AppState, onOpen: (AudioItem) -> Unit) {
  val audio = state.audio
  var country by rememberSaveable { mutableStateOf<String?>("FR") }
  var genre by rememberSaveable { mutableStateOf<String?>(null) }
  var pickCountry by remember { mutableStateOf(false) }
  var list by remember(country, genre) { mutableStateOf<List<com.izicom.promax.data.remote.Station>?>(null) }
  var error by remember(country, genre) { mutableStateOf<String?>(null) }
  LaunchedEffect(country, genre) {
    runCatching { com.izicom.promax.data.remote.RadioSource.stations(country, genre) }
        .onSuccess { list = it }.onFailure { error = "Radios indisponibles pour le moment (${it.message})"; list = emptyList() }
  }
  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    LazyRow(modifier = Modifier.bleed(), horizontalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(start = BLEED, end = 24.dp, top = 4.dp, bottom = 4.dp)) {
      item { Chip("Pays : " + (RADIO_COUNTRIES.firstOrNull { it.first == country }?.second ?: "Monde") + " ▾", true, { pickCountry = true }) }
      items(RADIO_GENRES) { (g, l) -> Chip(l, g == genre, { genre = g }) }
    }
    val l = list
    when {
      l == null -> Text("Chargement…", color = Pm.Soft)
      l.isEmpty() -> Text(error ?: "Aucune radio pour ce choix.", color = Pm.Soft)
      else -> {
        val origin = AudioItem("radio:$country:$genre", "Radio", RADIO_GENRES.firstOrNull { it.first == genre }?.second, null, AudioKind.PLAYLIST)
        val tracks = remember(l) { l.map { AudioTrack(it.id, it.name, it.tags.ifBlank { "Radio en direct" }, it.url, it.logo) } }
        val items = remember(l) { l.map { AudioItem(it.id, it.name, it.tags.ifBlank { "Radio en direct" }, it.logo, AudioKind.ALBUM) } }
        Grid(items, round = false, fit = true, playingId = audio.current?.id?.takeIf { audio.queue.isNotEmpty() }) { a ->
          val i = l.indexOfFirst { it.id == a.id }.coerceAtLeast(0)
          audio.play(tracks, i, "Radio", origin, false)
          onOpen(origin)
        }
      }
    }
  }
  if (pickCountry) {
    androidx.compose.ui.window.Dialog(onDismissRequest = { pickCountry = false }) {
      Column(Modifier.background(Color(0xF01A1A20), RoundedCornerShape(18.dp)).padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Choisir le pays", style = MaterialTheme.typography.titleLarge)
        val first = remember { androidx.compose.ui.focus.FocusRequester() }
        LaunchedEffect(Unit) { kotlinx.coroutines.delay(60); runCatching { first.requestFocus() } }
        RADIO_COUNTRIES.chunked(4).forEach { row ->
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { (c, n) ->
              Chip(n, c == country, { country = c; pickCountry = false }, modifier = if (c == country) Modifier.focusRequester(first) else Modifier)
            }
          }
        }
        Text("OK pour choisir · Retour pour fermer", style = MaterialTheme.typography.labelMedium, color = Pm.Muted)
      }
    }
  }
}
