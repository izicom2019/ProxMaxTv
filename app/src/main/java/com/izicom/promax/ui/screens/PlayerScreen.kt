package com.izicom.promax.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.izicom.promax.data.model.AspectMode
import com.izicom.promax.data.model.Engine
import com.izicom.promax.data.model.Progress
import com.izicom.promax.player.EngineListener
import com.izicom.promax.player.ExoEngine
import com.izicom.promax.player.Track
import com.izicom.promax.player.VideoEngine
import com.izicom.promax.player.VlcEngine
import com.izicom.promax.ui.AppState
import com.izicom.promax.ui.Route
import com.izicom.promax.ui.components.Chip
import com.izicom.promax.ui.components.PmIcons
import com.izicom.promax.ui.components.TvBox
import com.izicom.promax.ui.theme.Pm
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val SEEK_MS = 10_000L
private const val HIDE_AFTER_MS = 5_000L

@Composable
fun PlayerScreen(state: AppState, route: Route.Player) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val item = route.item
  val profileId = state.profile?.id ?: "p1"
  val preferred by state.repo.store.engine.collectAsState(initial = null)

  // Moteur utilisé : ExoPlayer par défaut, VLC si choisi ou après un échec du décodeur.
  var useVlc by remember(item.key) { mutableStateOf(preferred?.let { it == Engine.VLC }) }
  LaunchedEffect(preferred, item.key) { if (useVlc == null && preferred != null) useVlc = preferred == Engine.VLC }

  var playing by remember { mutableStateOf(false) }
  var buffering by remember(item.key) { mutableStateOf(true) }
  var decoder by remember { mutableStateOf("") }
  var message by remember { mutableStateOf<String?>(null) }
  // Remis à zéro à chaque changement de chaîne / d'épisode (sinon la nouvelle lecture repart à l'ancienne position)
  var position by remember(item.key) { mutableLongStateOf(route.startMs) }
  var duration by remember(item.key) { mutableLongStateOf(0L) }
  var overlay by remember { mutableStateOf(true) }
  var lastKey by remember { mutableLongStateOf(System.currentTimeMillis()) }
  var panel by remember { mutableStateOf(false) }
  var aspect by remember { mutableStateOf(AspectMode.AUTO) }
  var speed by remember { mutableStateOf(1f) }
  // Direct « comme une télé » : liste des chaînes (OK) et bandeau d'info au changement de chaîne
  var chList by remember(item.key) { mutableStateOf(false) }
  var banner by remember(item.key) { mutableStateOf(item.isLive) }
  var bannerTick by remember(item.key) { mutableStateOf(0) }
  LaunchedEffect(item.key, bannerTick) { if (item.isLive && banner) { delay(4_000); banner = false } }
  androidx.activity.compose.BackHandler(enabled = chList) { chList = false }
  // Une vidéo démarre : la musique s'arrête
  LaunchedEffect(Unit) { state.audio.pause() }
  var autoQuality by remember { mutableStateOf(com.izicom.promax.player.StreamQuality.current != com.izicom.promax.data.model.Quality.HIGH) }
  var qualityTouched by remember { mutableStateOf(false) }
  // Favori (chaînes en direct) : ligne dans le panneau Menu
  val favProfile = state.profile?.id ?: "p1"
  val favSet by state.repo.store.favorites(favProfile).collectAsState(initial = emptySet())
  val favScope = rememberCoroutineScope()
  var boost by remember { mutableStateOf(100) }
  var tracksVersion by remember { mutableIntStateOf(0) }
  var ended by remember(item.key) { mutableStateOf(false) }
  var lastZap by remember { mutableLongStateOf(0L) }
  // Direct : ▲ / CH+ = chaîne suivante, ▼ / CH− = précédente (comme une télé)
  fun zap(delta: Int) {
    val now = System.currentTimeMillis()
    if (now - lastZap < 300) return
    lastZap = now
    zapChannel(state, item.key, delta)
  }
  var engine by remember { mutableStateOf<VideoEngine?>(null) }
  val rootFocus = remember { FocusRequester() }

  LaunchedEffect(route.aspectKey) { aspect = state.repo.store.aspectFor(route.aspectKey) }

  fun saveProgress() {
    val e = engine ?: return
    if (item.isLive || item.key.startsWith("catchup:")) return
    val pos = e.positionMs
    val dur = e.durationMs
    if (pos < 5_000) return
    scope.launch {
      state.repo.store.saveProgress(
          profileId,
          Progress(item.key, item.title, item.subtitle, item.url, pos, dur, System.currentTimeMillis(), route.poster, item.group))
    }
  }

  fun goNext() {
    val next = route.queue.firstOrNull() ?: return
    saveProgress()
    state.replace(route.copy(item = next, startMs = 0, queue = route.queue.drop(1)))
  }

  fun wake() {
    lastKey = System.currentTimeMillis()
    overlay = true
  }

  // --- Création / destruction du moteur ---
  val vlc = useVlc
  if (vlc != null) {
    key(item.key, vlc) {
      val listener = remember {
        object : EngineListener {
          override fun onPlaying(p: Boolean) { playing = p }
          override fun onBuffering(b: Boolean) { buffering = b }
          override fun onEnded() { ended = true; wake() }
          override fun onTracksChanged() { tracksVersion++ }
          override fun onDecoder(name: String) { decoder = name }
          override fun onError(msg: String, decoderProblem: Boolean) {
            if (decoderProblem && !vlc) {
              // La box refuse la vidéo : on repart sur VLC au même endroit
              message = "Décodeur de la box refusé : passage sur VLC"
              position = engine?.positionMs ?: position
              useVlc = true
            } else if (item.isLive) {
              message = "Coupure du flux, reconnexion…"
              scope.launch { delay(3_000); engine?.play(item.url, 0) }
            } else {
              message = "Lecture impossible ($msg)"
            }
          }
        }
      }
      val e = remember { if (vlc) VlcEngine(context, listener) else ExoEngine(context, listener) }
      DisposableEffect(e) {
        engine = e
        e.play(item.url, position)
        onDispose {
          if (engine === e) {
            saveProgress()
            engine = null
          }
          e.release()
        }
      }
      LaunchedEffect(aspect, e) { e.setAspect(aspect) }
      LaunchedEffect(speed, e) { e.setSpeed(speed) }
      LaunchedEffect(autoQuality, e) { if (qualityTouched) e.setAutoQuality(autoQuality) }
      LaunchedEffect(boost, e) { e.setBoost(boost) }

      // Cadre de l'image : 16:9 et 4:3 imposés ici pour ExoPlayer (VLC gère lui-même)
      val frame =
          when {
            vlc -> Modifier.fillMaxSize()
            aspect == AspectMode.R16_9 -> Modifier.aspectRatio(16f / 9f)
            aspect == AspectMode.R4_3 -> Modifier.aspectRatio(4f / 3f)
            else -> Modifier.fillMaxSize()
          }
      Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        AndroidView(factory = { e.createView() }, modifier = frame)
      }
    }
  }

  // Position + masquage automatique des contrôles + sauvegarde régulière
  LaunchedEffect(item.key) {
    var tick = 0
    while (true) {
      engine?.let {
        position = it.positionMs
        duration = it.durationMs
      }
      if (overlay && !panel && playing && System.currentTimeMillis() - lastKey > HIDE_AFTER_MS) overlay = false
      if (++tick % 20 == 0) saveProgress() // toutes les 10 s
      delay(500)
    }
  }
  LaunchedEffect(message) { if (message != null) { delay(4_000); message = null } }

  // Fin d'épisode : enchaînement automatique après 8 s
  var countdown by remember(item.key) { mutableIntStateOf(8) }
  if (ended && route.queue.isNotEmpty()) {
    LaunchedEffect(item.key) {
      while (countdown > 0) { delay(1_000); countdown-- }
      goNext()
    }
  }

  LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
    saveProgress()
    engine?.pause()
  }
  LaunchedEffect(Unit) { runCatching { rootFocus.requestFocus() } }
  // Contrôles masqués : le focus revient au lecteur pour recevoir les touches
  LaunchedEffect(overlay, panel) { if (!overlay && !panel) runCatching { rootFocus.requestFocus() } }
  // Retour : ferme d'abord le panneau, puis masque les contrôles, puis quitte le lecteur
  // Retour : ferme le panneau s'il est ouvert, sinon quitte le lecteur (géré par MainActivity)
  BackHandler(enabled = panel) { panel = false; wake() }

  // --- Télécommande quand les contrôles sont masqués ---
  Box(
      Modifier.fillMaxSize()
          // Écran tactile : un appui affiche/masque les contrôles, double appui à gauche/droite = -10 s / +10 s
          .pointerInput(item.key) {
            detectTapGestures(
                onTap = { if (overlay && !panel) overlay = false else wake() },
                onDoubleTap = { pos ->
                  if (!item.isLive) engine?.let { e -> e.seekTo(e.positionMs + if (pos.x < size.width / 2) -SEEK_MS else SEEK_MS) }
                  wake()
                },
            )
          }
          .focusRequester(rootFocus)
          .focusable()
          .onPreviewKeyEvent { ev ->
            if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            // Liste des chaînes ouverte : c'est elle qui reçoit les touches
            if (chList) return@onPreviewKeyEvent false
            // La touche Retour n'est jamais consommée ici : elle doit fermer le lecteur
            if (ev.key == Key.Back || ev.key == Key.Escape) return@onPreviewKeyEvent false
            val e = engine
            when (ev.key) {
              Key.MediaPlayPause -> { if (e?.isPlaying == true) e.pause() else e?.resume(); wake(); true }
              Key.MediaPlay -> { e?.resume(); wake(); true }
              Key.MediaPause -> { e?.pause(); wake(); true }
              Key.MediaFastForward -> { if (!item.isLive) e?.let { it.seekTo(it.positionMs + SEEK_MS * 3) }; wake(); true }
              Key.MediaRewind -> { if (!item.isLive) e?.let { it.seekTo(it.positionMs - SEEK_MS * 3) }; wake(); true }
              Key.MediaNext -> { goNext(); true }
              Key.Menu -> { panel = true; true }
              Key.ChannelUp -> { if (item.isLive) zap(1); true }
              Key.ChannelDown -> { if (item.isLive) zap(-1); true }
              Key.DirectionUp, Key.DirectionDown ->
                  if (item.isLive && !panel) { zap(if (ev.key == Key.DirectionUp) 1 else -1); true }
                  else if (!overlay) { wake(); true } else { lastKey = System.currentTimeMillis(); false }
              else ->
                  if (!overlay) {
                    when (ev.key) {
                      // Direct : OK = liste des chaînes du bouquet, ◀/▶ = bandeau d'info
                      Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> { if (item.isLive) chList = true else wake(); true }
                      Key.DirectionLeft, Key.DirectionRight -> {
                        if (item.isLive) { banner = true; bannerTick++ }
                        else e?.let { it.seekTo(it.positionMs + if (ev.key == Key.DirectionLeft) -SEEK_MS else SEEK_MS) }
                        if (!item.isLive) wake(); true
                      }
                      else -> { wake(); true } // toute autre touche affiche les contrôles
                    }
                  } else {
                    lastKey = System.currentTimeMillis()
                    false
                  }
            }
          }) {
    if (buffering && !ended) {
      Text("Chargement…", color = Pm.Soft, modifier = Modifier.align(Alignment.Center))
    }
    message?.let {
      Text(
          it,
          color = Pm.Text,
          modifier = Modifier.align(Alignment.TopCenter).padding(top = 150.dp).background(Color(0xE6000000), RoundedCornerShape(10.dp)).padding(horizontal = 18.dp, vertical = 10.dp),
      )
    }

    // Direct : bandeau d'info et liste des chaînes
    val liveChannel = if (item.isLive) channelOf(state, item.key) else null
    if (liveChannel != null && banner && !chList) LiveBanner(state, liveChannel, Modifier.align(Alignment.BottomCenter))
    if (item.isLive && chList) LiveChannelList(state, item.key) { chList = false }

    if (overlay && !(item.isLive && (chList || banner))) {
      Controls(
          route, playing, position, duration, decoder, useVlc == true,
          onPlayPause = { engine?.let { if (it.isPlaying) it.pause() else it.resume() } },
          onSeek = { delta -> engine?.let { it.seekTo(it.positionMs + delta) } },
          onPrev = { engine?.seekTo(0) },
          onNext = { goNext() },
          onTracks = { panel = true },
      )
    }

    if (ended && route.queue.isNotEmpty()) {
      val next = route.queue.first()
      Column(
          Modifier.align(Alignment.BottomStart).padding(start = 56.dp, bottom = 200.dp).width(380.dp)
              .background(Color(0xE60A0A0A), RoundedCornerShape(16.dp)).padding(18.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text("Épisode suivant dans $countdown s", color = Pm.Muted, style = MaterialTheme.typography.labelMedium)
        Text(next.subtitle, style = MaterialTheme.typography.titleMedium, maxLines = 2)
      }
    }

    if (panel) {
      key(tracksVersion) {
        TracksPanel(
            engine = engine,
            aspect = aspect,
            speed = speed,
            autoQuality = autoQuality,
            boost = boost,
            onAutoQuality = { qualityTouched = true; autoQuality = it },
            favorite = if (item.isLive) item.key in favSet else null,
            onFavorite = { favScope.launch { state.repo.store.toggleFavorite(favProfile, item.key) } },
            onBoost = { boost = it },
            vlc = useVlc == true,
            onAspect = { m -> aspect = m; scope.launch { state.repo.store.setAspect(route.aspectKey, m) } },
            onSpeed = { speed = it },
            onEngine = { toVlc ->
              position = engine?.positionMs ?: position
              useVlc = toVlc
              panel = false
            },
            onClose = { panel = false; wake() },
        )
      }
    }
  }
}

@Composable
private fun Controls(
    route: Route.Player,
    playing: Boolean,
    position: Long,
    duration: Long,
    decoder: String,
    vlc: Boolean,
    onPlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onTracks: () -> Unit,
) {
  val item = route.item
  val playFocus = remember { FocusRequester() }
  LaunchedEffect(Unit) { runCatching { playFocus.requestFocus() } }
  Box(Modifier.fillMaxSize()) {
    // Haut : titre + infos techniques
    Row(
        Modifier.fillMaxWidth().background(Color(0xBF0A0A0A)).padding(horizontal = 56.dp, vertical = 30.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(item.title, style = MaterialTheme.typography.headlineMedium, maxLines = 1)
        Text(item.subtitle, color = Pm.Soft, maxLines = 1)
      }
      val kind = when {
        vlc -> "VLC"
        decoder.startsWith("c2.android") || decoder.startsWith("OMX.google") -> "ExoPlayer · logiciel"
        decoder.isNotBlank() -> "ExoPlayer · matériel"
        else -> "ExoPlayer"
      }
      Text(kind, style = MaterialTheme.typography.labelMedium, modifier = Modifier.background(Pm.Focus, RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 6.dp))
    }

    // Bas : barre de progression + boutons
    Column(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0xD90A0A0A)).padding(horizontal = 56.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      if (!item.isLive && duration > 0) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
          Text(fmt(position), color = Pm.Soft)
          Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Pm.Line)) {
            Box(Modifier.fillMaxWidth((position.toFloat() / duration).coerceIn(0f, 1f)).height(6.dp).background(Pm.Red))
          }
          Text("-" + fmt(duration - position), color = Pm.Soft)
        }
      } else if (item.isLive) {
        Text("● EN DIRECT", color = Pm.RedText, style = MaterialTheme.typography.labelLarge)
      }
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        if (!item.isLive) {
          RoundButton(PmIcons.Prev, "Début", onPrev)
          RoundButton(PmIcons.Back10, "Reculer de 10 s", { onSeek(-SEEK_MS) })
        }
        RoundButton(if (playing) PmIcons.Pause else PmIcons.Play, if (playing) "Pause" else "Lecture", onPlayPause, main = true, modifier = Modifier.focusRequester(playFocus))
        if (!item.isLive) {
          RoundButton(PmIcons.Fwd10, "Avancer de 10 s", { onSeek(SEEK_MS) })
          if (route.queue.isNotEmpty()) RoundButton(PmIcons.Next, "Épisode suivant", onNext)
        }
        RoundButton(PmIcons.Tracks, "Pistes, format, vitesse", onTracks)
      }
    }
  }
}

@Composable
private fun RoundButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit, main: Boolean = false, modifier: Modifier = Modifier) {
  val size = if (main) 72.dp else 56.dp
  TvBox(onClick = onClick, modifier = modifier.size(size), shape = CircleShape, color = if (main) Pm.Red else Pm.Focus, focusedColor = if (main) Pm.Red else Pm.Line, focusScale = 1.12f) {
    Icon(icon, label, tint = Color.White, modifier = Modifier.align(Alignment.Center).size(26.dp))
  }
}

/** Panneau latéral : audio, sous-titres, format d'image, vitesse, moteur de lecture. */
@Composable
private fun TracksPanel(
    engine: VideoEngine?,
    aspect: AspectMode,
    speed: Float,
    autoQuality: Boolean,
    boost: Int,
    onAutoQuality: (Boolean) -> Unit,
    favorite: Boolean?,
    onFavorite: () -> Unit,
    onBoost: (Int) -> Unit,
    vlc: Boolean,
    onAspect: (AspectMode) -> Unit,
    onSpeed: (Float) -> Unit,
    onEngine: (Boolean) -> Unit,
    onClose: () -> Unit,
) {
  val audio: List<Track> = remember(engine) { engine?.audioTracks().orEmpty() }
  val subs: List<Track> = remember(engine) { engine?.subtitleTracks().orEmpty() }
  var audioSel by remember { mutableStateOf(audio.firstOrNull { it.selected }?.id) }
  var subSel by remember { mutableStateOf(subs.firstOrNull { it.selected }?.id) }
  val first = remember { FocusRequester() }
  LaunchedEffect(Unit) { runCatching { first.requestFocus() } }

  Box(Modifier.fillMaxSize()) {
    Column(
        Modifier.align(Alignment.CenterEnd).padding(end = 48.dp).width(470.dp)
            .heightIn(max = 640.dp).background(Color(0xF20A0A0A), RoundedCornerShape(18.dp))
            .verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      PanelRow("Format d'image") {
        AspectMode.entries.forEachIndexed { i, m ->
          Chip(m.label, m == aspect, { onAspect(m) }, if (i == 0) Modifier.focusRequester(first) else Modifier)
        }
      }
      if (audio.isNotEmpty()) PanelRow("Audio") {
        audio.take(4).forEach { t -> Chip(t.label, t.id == audioSel, { audioSel = t.id; engine?.selectAudio(t.id) }) }
      }
      PanelRow("Sous-titres") {
        Chip("Aucun", subSel == null, { subSel = null; engine?.selectSubtitle(null) })
        subs.take(3).forEach { t -> Chip(t.label, t.id == subSel, { subSel = t.id; engine?.selectSubtitle(t.id) }) }
      }
      PanelRow("Vitesse") {
        listOf(0.75f, 1f, 1.25f, 1.5f).forEach { s -> Chip(if (s == 1f) "1×" else "${s}×".replace('.', ','), s == speed, { onSpeed(s) }) }
      }
      if (favorite != null) PanelRow("Favoris") {
        Chip(if (favorite) "★ Retirer des favoris" else "☆ Ajouter aux favoris", favorite, onFavorite)
      }
      PanelRow("Qualité") {
        Chip("Auto (selon le débit)", autoQuality, { onAutoQuality(true) })
        Chip("Maximale", !autoQuality, { onAutoQuality(false) })
      }
      PanelRow("Volume") {
        (if (vlc) listOf(100, 150, 200) else listOf(100, 150, 200, 300)).forEach { b ->
          Chip(if (b == 100) "Normal" else "+${b - 100} %", b == boost, { onBoost(b) })
        }
      }
      PanelRow("Lecteur") {
        Chip("ExoPlayer", !vlc, { if (vlc) onEngine(false) })
        Chip("VLC", vlc, { if (!vlc) onEngine(true) })
        Chip("Fermer", false, onClose)
      }
    }
  }
}

@Composable
private fun PanelRow(title: String, content: @Composable () -> Unit) {
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(title, style = MaterialTheme.typography.labelLarge, color = Pm.Muted)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
  }
}

private fun fmt(ms: Long): String {
  val s = (ms.coerceAtLeast(0) / 1000).toInt()
  val h = s / 3600
  val m = (s % 3600) / 60
  val sec = s % 60
  return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}
