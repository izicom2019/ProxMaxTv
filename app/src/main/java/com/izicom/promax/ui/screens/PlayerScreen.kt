package com.izicom.promax.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
  // Barre de lecture (films / séries uniquement : jamais en direct)
  var overlay by remember(item.key) { mutableStateOf(!item.isLive) }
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
  // Pause demandée par l'utilisateur : jamais confondue avec une fin de vidéo
  var userPaused by remember(item.key) { mutableStateOf(false) }
  // Avance / retour façon Netflix : position visée pendant qu'on appuie sur ◀ ▶ (null = pas en cours)
  var scrub by remember(item.key) { mutableStateOf<Long?>(null) }
  var scrubAt by remember { mutableLongStateOf(0L) }
  var buffered by remember(item.key) { mutableLongStateOf(0L) }
  // Épisode suivant : carte 30 s avant la fin ; Retour la masque
  var nextDismissed by remember(item.key) { mutableStateOf(false) }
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
    // Direct : pas de barre de lecture, seulement le bandeau de la chaîne
    if (item.isLive) { banner = true; bannerTick++ } else overlay = true
  }

  fun applyScrub() {
    val t = scrub ?: return
    engine?.seekTo(t)
    position = t
    scrub = null
    lastKey = System.currentTimeMillis()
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
      // Direct sur ExoPlayer : on reprend le lecteur de l'aperçu (ou du zapping précédent) sans recharger
      val liveOwner = remember { Any() }
      val shared = !vlc && item.isLive
      val e = remember { if (vlc) VlcEngine(context, listener) else if (shared) state.claimLive(liveOwner, listener) else ExoEngine(context, listener) }
      DisposableEffect(e) {
        engine = e
        val sameStream = shared && (e as ExoEngine).currentUrl == item.url
        if (sameStream) { if (!e.isPlaying) e.resume(); buffering = false } else e.play(item.url, position)
        android.util.Log.i("ProMax", if (sameStream) "Direct : reprise du lecteur de l'aperçu, sans rechargement" else "Lecture : nouveau flux ${if (shared) "(direct)" else ""}")
        onDispose {
          if (engine === e) {
            saveProgress()
            engine = null
          }
          if (shared) state.releaseLive(liveOwner) else e.release()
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
    var stall = 0
    while (true) {
      engine?.let {
        val before = position
        position = it.positionMs
        duration = it.durationMs
        buffered = it.bufferedMs
        // Flux qui ne signale pas sa fin (il reste « en chargement » ou figé) :
        // image figée à moins de 2,5 s de la fin pendant 3 s, ou dans les 3 derniers % pendant 8 s = terminé
        val nearTheEnd = duration - position < 2_500
        val lastPercent = position >= duration * 0.97
        if (!item.isLive && !userPaused && duration > 0 && (nearTheEnd || lastPercent) && position == before) {
          if (++stall >= (if (nearTheEnd) 6 else 16)) ended = true
        } else stall = 0
      }
      // ◀ ▶ relâchés depuis 1,5 s : on va à la position choisie
      if (scrub != null && System.currentTimeMillis() - scrubAt > 1_500) applyScrub()
      if (overlay && !panel && playing && scrub == null && System.currentTimeMillis() - lastKey > HIDE_AFTER_MS) overlay = false
      if (++tick % 20 == 0) saveProgress() // toutes les 10 s
      delay(500)
    }
  }
  LaunchedEffect(message) { if (message != null) { delay(4_000); message = null } }

  // Épisode suivant (comme Netflix) : carte 30 s avant la fin, lancement après 10 s
  val hasNext = !item.isLive && route.queue.isNotEmpty()
  val nearEnd = hasNext && duration > 60_000 && position > 0 && duration - position <= 30_000
  val showNext = hasNext && (ended || (nearEnd && !nextDismissed))
  var countdown by remember(item.key) { mutableIntStateOf(10) }
  LaunchedEffect(item.key, showNext) {
    if (!showNext) return@LaunchedEffect
    countdown = 10
    while (countdown > 0) { delay(1_000); countdown-- }
    goNext()
  }
  BackHandler(enabled = showNext && !ended && !panel) { nextDismissed = true }
  // Fin d'un film / du dernier épisode : « Lecture terminée » 3 s puis retour à la fiche (vu, « Revoir »)
  val finished = ended && !hasNext && !item.isLive
  LaunchedEffect(finished) {
    if (!finished) return@LaunchedEffect
    saveProgress()
    // Retour direct à la fiche, sans message
    delay(300)
    if (state.current === route) state.back()
  }
  BackHandler(enabled = scrub != null && !panel) { scrub = null }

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
            // Liste des chaînes ou menu des options ouverts : ce sont eux qui reçoivent les touches
            if (chList || panel) return@onPreviewKeyEvent false
            // La touche Retour n'est jamais consommée ici (fermeture du lecteur, de la carte, de l'avance)
            if (ev.key == Key.Back || ev.key == Key.Escape) return@onPreviewKeyEvent false
            val e = engine
            val ok = ev.key == Key.DirectionCenter || ev.key == Key.Enter || ev.key == Key.NumPadEnter
            if (item.isLive) {
              // Direct « comme une télé » : ▲/▼ zappent, OK = liste des chaînes, Menu = options
              when {
                ev.key == Key.DirectionUp || ev.key == Key.ChannelUp -> { zap(1); true }
                ev.key == Key.DirectionDown || ev.key == Key.ChannelDown -> { zap(-1); true }
                ok -> { chList = true; true }
                ev.key == Key.Menu -> { panel = true; true }
                ev.key == Key.DirectionLeft || ev.key == Key.DirectionRight -> { wake(); true }
                ev.key == Key.MediaPlayPause -> { if (e?.isPlaying == true) { e.pause(); userPaused = true } else { e?.resume(); userPaused = false }; true }
                else -> false
              }
            } else {
              when (ev.key) {
                // ◀ ▶ : déplace le point (plus vite si on reste appuyé), lecture à cet endroit au relâchement
                Key.DirectionLeft, Key.DirectionRight, Key.MediaRewind, Key.MediaFastForward -> {
                  val dir = if (ev.key == Key.DirectionLeft || ev.key == Key.MediaRewind) -1 else 1
                  val rep = ev.nativeKeyEvent.repeatCount
                  val step = when { rep > 20 -> 60_000L; rep > 6 -> 30_000L; else -> SEEK_MS }
                  val max = if (duration > 0) duration - 1_000 else Long.MAX_VALUE
                  scrub = ((scrub ?: position) + dir * step).coerceIn(0L, max.coerceAtLeast(0L))
                  scrubAt = System.currentTimeMillis()
                  wake(); true
                }
                Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                  when {
                    showNext -> goNext()
                    finished -> state.back()
                    scrub != null -> applyScrub()
                    else -> if (e?.isPlaying == true) { e.pause(); userPaused = true } else { e?.resume(); userPaused = false }
                  }
                  wake(); true
                }
                Key.DirectionDown, Key.Menu -> { panel = true; true }
                Key.DirectionUp -> { wake(); true }
                Key.MediaPlayPause -> { if (e?.isPlaying == true) { e.pause(); userPaused = true } else { e?.resume(); userPaused = false }; wake(); true }
                Key.MediaPlay -> { e?.resume(); userPaused = false; wake(); true }
                Key.MediaPause -> { e?.pause(); userPaused = true; wake(); true }
                Key.MediaNext -> { goNext(); true }
                else -> { wake(); false }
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
    if (item.isLive && chList) LiveChannelList(state, item.key, onOptions = { chList = false; panel = true }) { chList = false }

    if (!finished && !item.isLive && (overlay || scrub != null) && !panel) {
      VodOverlay(item, position, duration, buffered, scrub, playing,
          // Tactile : glisser sur la barre = position visée, relâcher (ou appui simple) = aller à cette position
          onScrub = { t -> scrub = t; scrubAt = System.currentTimeMillis(); lastKey = scrubAt },
          onSeek = { t -> scrub = t; applyScrub() })
    }
    if (showNext) {
      val next = route.queue.first()
      NextCard(next.subtitle, countdown, Modifier.align(Alignment.BottomEnd).padding(end = 64.dp, bottom = if (overlay) 190.dp else 64.dp))
    }

    if (panel) {
      key(tracksVersion) {
        OptionsPanel(
            engine = engine,
            live = item.isLive,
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
            onClose = { panel = false; wake() },
        )
      }
    }
  }
}

/** Barre de lecture façon Netflix : titre, barre rouge avec point, temps restant, rappel des touches. */
@Composable
private fun VodOverlay(item: com.izicom.promax.data.model.Playable, position: Long, duration: Long, buffered: Long, scrub: Long?, playing: Boolean, onScrub: (Long) -> Unit = {}, onSeek: (Long) -> Unit = {}) {
  Box(Modifier.fillMaxSize()) {
    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(320.dp)
        .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, Color(0xF0000000)))))
    // En pause : grand symbole au centre
    if (!playing && scrub == null) {
      Box(Modifier.align(Alignment.Center).size(96.dp).background(Color(0x99000000), CircleShape), contentAlignment = Alignment.Center) {
        Icon(PmIcons.Pause, "En pause", tint = Color.White, modifier = Modifier.size(44.dp))
      }
    }
    Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 64.dp, end = 64.dp, bottom = 26.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
      Column {
        if (item.subtitle.isNotBlank()) Text(item.subtitle, color = Pm.Soft, maxLines = 1)
        Text(item.title, style = MaterialTheme.typography.headlineSmall, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, maxLines = 1)
      }
      val shown = scrub ?: position
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        // Zone tactile de 48 dp de haut autour de la barre (plus facile à attraper au doigt)
        val shownNow by androidx.compose.runtime.rememberUpdatedState(shown)
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f).height(48.dp)
            .pointerInput(duration) {
              if (duration <= 0) return@pointerInput
              fun at(x: Float) = (x / size.width).coerceIn(0f, 1f).let { (it * duration).toLong() }
              detectTapGestures(onTap = { o -> onSeek(at(o.x)) })
            }
            .pointerInput(duration) {
              if (duration <= 0) return@pointerInput
              fun at(x: Float) = (x / size.width).coerceIn(0f, 1f).let { (it * duration).toLong() }
              var last = shownNow
              detectHorizontalDragGestures(
                  onDragStart = { o -> last = at(o.x); onScrub(last) },
                  onDragEnd = { onSeek(last) },
                  onDragCancel = { onSeek(last) },
              ) { change, _ -> change.consume(); last = at(change.position.x); onScrub(last) }
            }) {
          val w = maxWidth
          val f = if (duration > 0) (shown.toFloat() / duration).coerceIn(0f, 1f) else 0f
          val fb = if (duration > 0) (buffered.toFloat() / duration).coerceIn(0f, 1f) else 0f
          Box(Modifier.align(Alignment.CenterStart).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x38FFFFFF))) {
            Box(Modifier.fillMaxWidth(maxOf(fb, f)).height(6.dp).background(Color(0x66FFFFFF)))
            Box(Modifier.fillMaxWidth(f).height(6.dp).background(Pm.Red))
          }
          Box(Modifier.align(Alignment.CenterStart).offset(x = w * f - 11.dp).size(22.dp).clip(CircleShape).background(Pm.Red))
          if (scrub != null) {
            Text(
                fmt(scrub),
                color = Color.Black,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                modifier = Modifier.align(Alignment.CenterStart).offset(x = (w * f - 34.dp).coerceIn(0.dp, w - 68.dp), y = (-38).dp)
                    .width(68.dp).background(Color.White, RoundedCornerShape(8.dp)).padding(vertical = 4.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
          }
        }
        Text(if (duration > 0) "-" + fmt(duration - shown) else "", style = MaterialTheme.typography.titleMedium, color = Color.White)
      }
      Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
        Hint("OK", if (scrub != null) "aller à ${fmt(scrub)}" else if (playing) "pause" else "lecture")
        Hint("◀ ▶", "reculer / avancer")
        Hint("▼", "audio, sous-titres, image")
      }
    }
  }
}

@Composable
private fun Hint(key: String, label: String) {
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(key, style = MaterialTheme.typography.labelMedium, color = Color.White, modifier = Modifier.background(Color(0x33FFFFFF), RoundedCornerShape(10.dp)).padding(horizontal = 8.dp, vertical = 2.dp))
    Text(label, style = MaterialTheme.typography.labelMedium, color = Pm.Soft)
  }
}

/** Carte « Épisode suivant » (blanche, comme Netflix) : OK lance tout de suite, Retour la masque. */
@Composable
private fun NextCard(subtitle: String, countdown: Int, modifier: Modifier) {
  Column(modifier.width(400.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(subtitle, color = Color.White, maxLines = 2, modifier = Modifier.background(Color(0xCC000000), RoundedCornerShape(8.dp)).padding(horizontal = 12.dp, vertical = 6.dp))
    Row(Modifier.background(Color.White, RoundedCornerShape(8.dp)).padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      Icon(PmIcons.Play, null, tint = Color.Black, modifier = Modifier.size(20.dp))
      Text("Épisode suivant dans $countdown s", color = Color.Black, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
      Text("OK", color = Color(0xFF555555), style = MaterialTheme.typography.labelMedium)
    }
  }
}

/** Une ligne du menu des options : ✓ rouge si choisie. */
private data class Opt(val label: String, val selected: Boolean, val header: Boolean = false, val onClick: () -> Unit = {})

/**
 * Menu des options en colonnes (comme « Audio et sous-titres » de Netflix) :
 * ◀ ▶ changent de colonne, ▲ ▼ choisissent, OK applique, Retour ferme.
 */
@Composable
private fun OptionsPanel(
    engine: VideoEngine?,
    live: Boolean,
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
    onClose: () -> Unit,
) {
  val audio: List<Track> = remember(engine) { engine?.audioTracks().orEmpty() }
  val subs: List<Track> = remember(engine) { engine?.subtitleTracks().orEmpty() }
  var audioSel by remember { mutableStateOf(audio.firstOrNull { it.selected }?.id) }
  var subSel by remember { mutableStateOf(subs.firstOrNull { it.selected }?.id) }
  val first = remember { FocusRequester() }
  LaunchedEffect(Unit) { delay(60); runCatching { first.requestFocus() } }

  val cols = buildList {
    if (audio.isNotEmpty()) add("Audio" to audio.map { t -> Opt(t.label, t.id == audioSel) { audioSel = t.id; engine?.selectAudio(t.id) } })
    add("Sous-titres" to (listOf(Opt("Désactivés", subSel == null) { subSel = null; engine?.selectSubtitle(null) }) +
        subs.map { t -> Opt(t.label, t.id == subSel) { subSel = t.id; engine?.selectSubtitle(t.id) } }))
    add("Image" to (AspectMode.entries.map { m -> Opt(m.label, m == aspect) { onAspect(m) } } +
        listOf(Opt("Qualité", false, header = true), Opt("Auto", autoQuality) { onAutoQuality(true) }, Opt("Maximale", !autoQuality) { onAutoQuality(false) })))
    add("Son et plus" to ((if (vlc) listOf(100, 150, 200) else listOf(100, 150, 200, 300)).map { b ->
      Opt(if (b == 100) "Volume normal" else "Volume +${b - 100} %", b == boost) { onBoost(b) }
    } + if (live && favorite != null) listOf(Opt("Favoris", false, header = true), Opt(if (favorite) "★ Retirer des favoris" else "☆ Ajouter aux favoris", favorite, onClick = onFavorite))
    else listOf(Opt("Vitesse", false, header = true)) + listOf(0.75f, 1f, 1.25f, 1.5f).map { v -> Opt(if (v == 1f) "1×" else "${v}×".replace('.', ','), v == speed) { onSpeed(v) } }))
  }

  Box(Modifier.fillMaxSize().background(Color(0xE0000000))) {
    Row(Modifier.fillMaxSize().padding(start = 80.dp, end = 80.dp, top = 80.dp, bottom = 60.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
      cols.forEachIndexed { ci, (title, opts) ->
        Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(title, style = MaterialTheme.typography.titleLarge, color = Color.White, modifier = Modifier.padding(start = 12.dp, bottom = 14.dp))
          val focusIdx = opts.indexOfFirst { it.selected && !it.header }.takeIf { it >= 0 } ?: opts.indexOfFirst { !it.header }
          opts.forEachIndexed { i, o ->
            if (o.header) {
              Text(o.label, style = MaterialTheme.typography.labelLarge, color = Pm.Muted, modifier = Modifier.padding(start = 12.dp, top = 16.dp, bottom = 4.dp))
            } else {
              TvBox(
                  onClick = o.onClick,
                  modifier = Modifier.fillMaxWidth().height(46.dp).then(if (ci == 0 && i == focusIdx) Modifier.focusRequester(first) else Modifier),
                  color = Color.Transparent,
                  focusedColor = Color(0x33FFFFFF),
                  focusScale = 1.03f,
              ) {
                Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                  Text(if (o.selected) "✓" else "", color = Pm.RedText, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, modifier = Modifier.width(18.dp))
                  Text(o.label, maxLines = 1, color = if (o.selected) Color.White else Pm.Soft,
                      fontWeight = if (o.selected) androidx.compose.ui.text.font.FontWeight.SemiBold else androidx.compose.ui.text.font.FontWeight.Normal)
                }
              }
            }
          }
        }
      }
    }
    Text("Retour pour fermer · Image noire ? Paramètres › Lecteur vidéo", style = MaterialTheme.typography.labelMedium, color = Pm.Muted,
        modifier = Modifier.align(Alignment.BottomStart).padding(start = 92.dp, bottom = 24.dp))
  }
}


private fun fmt(ms: Long): String {
  val s = (ms.coerceAtLeast(0) / 1000).toInt()
  val h = s / 3600
  val m = (s % 3600) / 60
  val sec = s % 60
  return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}
