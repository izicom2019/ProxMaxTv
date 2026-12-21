package com.izicom.promax.ui.screens

import com.izicom.promax.ui.components.BLEED
import com.izicom.promax.ui.components.bleed
import com.izicom.promax.ui.components.Backdrop
import com.izicom.promax.ui.components.Scrim
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.izicom.promax.BuildConfig
import com.izicom.promax.data.model.Engine
import com.izicom.promax.ui.AppState
import com.izicom.promax.ui.Route
import com.izicom.promax.ui.components.Chip
import com.izicom.promax.ui.components.PmButton
import com.izicom.promax.ui.components.PosterCard
import com.izicom.promax.ui.components.SectionTitle
import com.izicom.promax.update.Updater
import com.izicom.promax.ui.theme.Pm
import java.text.Normalizer
import kotlinx.coroutines.launch

/** Recherche dans les films, séries et chaînes (sans accents, sans casse). */
@Composable
fun SearchSection(state: AppState) {
  var query by rememberSaveable { mutableStateOf("") }
  var fieldFocused by remember { mutableStateOf(false) }
  val focus = remember { FocusRequester() }
  val kids = state.profile?.kids == true
  val cat = state.repo.catalog
  val adult = remember(cat) {
    (cat.liveCategories + cat.movieCategories + cat.seriesCategories).filter { state.repo.isAdult(it.name) }.map { it.id }.toSet()
  }
  // Recherche ciblée sur la rubrique d'où l'on vient ; « Chercher partout » l'élargit
  var everywhere by remember { mutableStateOf(false) }
  val scope = if (everywhere) null else state.searchScope
  val wantMovies = scope == null || scope.first == "MOVIES"
  val wantSeries = scope == null || scope.first == "SERIES"
  val wantLive = scope == null || scope.first == "LIVE"
  val tabFilter = scope?.second
  val q = norm(query)
  val ok = q.length >= 2
  // Films et séries : ce qui est déjà chargé s'affiche tout de suite, puis les réponses du serveur
  // arrivent catégorie par catégorie. Taper à nouveau annule la recherche en cours.
  val foundMovies = remember { androidx.compose.runtime.mutableStateListOf<com.izicom.promax.data.model.Movie>() }
  val foundSeries = remember { androidx.compose.runtime.mutableStateListOf<com.izicom.promax.data.model.Series>() }
  var searching by remember { mutableStateOf(false) }
  var done by remember { mutableStateOf(false) }
  fun mKey(m: com.izicom.promax.data.model.Movie) = "m:" + m.id + m.categoryId
  fun sKey(x: com.izicom.promax.data.model.Series) = "s:" + x.id + x.categoryId
  fun mSame(m: com.izicom.promax.data.model.Movie) = m.title.trim().lowercase() + "|" + m.year
  fun sSame(x: com.izicom.promax.data.model.Series) = x.title.trim().lowercase() + "|" + x.year
  fun addMovies(l: List<com.izicom.promax.data.model.Movie>) {
    val keys = foundMovies.map { mKey(it) }.toHashSet(); val same = foundMovies.map { mSame(it) }.toHashSet()
    l.filterNot { kids && it.categoryId in adult }.forEach { if (keys.add(mKey(it)) && same.add(mSame(it))) foundMovies += it }
  }
  fun addSeries(l: List<com.izicom.promax.data.model.Series>) {
    val keys = foundSeries.map { sKey(it) }.toHashSet(); val same = foundSeries.map { sSame(it) }.toHashSet()
    l.filterNot { kids && it.categoryId in adult }.forEach { if (keys.add(sKey(it)) && same.add(sSame(it))) foundSeries += it }
  }
  LaunchedEffect(q, scope) {
    foundMovies.clear(); foundSeries.clear(); done = false; searching = false
    if (!ok) return@LaunchedEffect
    if (wantMovies) addMovies(cat.movies.filter { norm(it.title).contains(q) && (tabFilter == null || it.categoryId == tabFilter) })
    if (wantSeries) addSeries(cat.series.filter { norm(it.title).contains(q) && (tabFilter == null || it.categoryId == tabFilter) })
    // TV en direct : les chaînes sont déjà dans l'app, aucune requête
    if (!wantMovies && !wantSeries) { done = true; return@LaunchedEffect }
    val cacheKey = q + "|" + (scope?.first ?: "*") + "|" + (tabFilter ?: "*")
    state.searchCache[cacheKey]?.let { (m, se) -> addMovies(m); addSeries(se); done = true; return@LaunchedEffect }
    kotlinx.coroutines.delay(400)
    searching = true
    val allM = mutableListOf<com.izicom.promax.data.model.Movie>()
    val allS = mutableListOf<com.izicom.promax.data.model.Series>()
    val tabs = tabFilter?.let { setOf(it) }
    runCatching {
      state.repo.source?.searchStream(query.trim(), if (wantMovies) tabs else emptySet(), if (wantSeries) tabs else emptySet())?.collect { (m, se) ->
        allM += m; allS += se
        addMovies(m); addSeries(se)
      }
    }
    state.searchCache[cacheKey] = allM to allS
    searching = false
    done = true
  }
  val movies = foundMovies.take(60)
  val series = foundSeries.take(60)
  val channels = if (ok && wantLive) cat.channels.filter { norm(it.name).contains(q) && !(kids && it.categoryId in adult) }.take(30) else emptyList()

  LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

  Backdrop(null, fallback = 7, scrim = Scrim.HEAVY)
  LazyColumn(contentPadding = PaddingValues(start = 52.dp, top = 96.dp, bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
    item {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
          Text(if (scope == null) "Recherche partout" else "Rechercher dans ${scope.third}", style = MaterialTheme.typography.headlineMedium, maxLines = 1)
          if (scope != null) PmButton("Chercher partout", onClick = { everywhere = true })
        }
        BasicTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            textStyle = TextStyle(color = Pm.Text, fontSize = 22.sp),
            cursorBrush = SolidColor(Pm.Red),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            modifier =
                Modifier.width(640.dp)
                    .height(60.dp)
                    .focusRequester(focus)
                    .onFocusChanged { fieldFocused = it.isFocused }
                    .background(Pm.Raised, RoundedCornerShape(14.dp))
                    .border(2.dp, if (fieldFocused) Pm.Text else Color.Transparent, RoundedCornerShape(14.dp))
                    .padding(horizontal = 18.dp, vertical = 16.dp),
            decorationBox = { inner ->
              if (query.isEmpty()) Text("Titre d'un film, d'une série ou d'une chaîne…", color = Pm.Faint)
              inner()
            },
        )
      }
    }
    if (ok && !done) item { Text("Recherche…", color = Pm.Muted) }
    if (ok && done && movies.isEmpty() && series.isEmpty() && channels.isEmpty()) item { Text("Aucun résultat pour « $query ».", color = Pm.Muted) }
    if (movies.isNotEmpty()) item {
      Column {
        SectionTitle("Films")
        LazyRow(modifier = Modifier.bleed(), horizontalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(start = BLEED, end = 24.dp, top = 6.dp, bottom = 6.dp)) { items(movies, key = { "m:" + it.id + it.categoryId }) { m -> PosterCard(m.title, m.poster, { state.go(Route.MovieDetail(m)) }, subtitle = m.year, progress = state.watched("movie:${m.id}")) } }
      }
    }
    if (series.isNotEmpty()) item {
      Column {
        SectionTitle("Séries")
        LazyRow(modifier = Modifier.bleed(), horizontalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(start = BLEED, end = 24.dp, top = 6.dp, bottom = 6.dp)) { items(series, key = { "s:" + it.id + it.categoryId }) { s -> PosterCard(s.title, s.poster, { state.go(Route.SeriesDetail(s)) }, subtitle = s.year, progress = state.watched("series:${s.id}"), badge = if (s.id in state.freshSeries) "Nouvel épisode" else null) } }
      }
    }
    if (channels.isNotEmpty()) item {
      Column {
        SectionTitle("Chaînes")
        LazyRow(modifier = Modifier.bleed(), horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(start = BLEED, end = 24.dp, top = 6.dp, bottom = 6.dp)) { items(channels, key = { it.uid }) { c -> ChannelChip(c) { playChannel(state, c) } } }
      }
    }
  }
}

private fun norm(s: String): String =
    Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

@Composable
fun SettingsSection(state: AppState) {
  val scope = rememberCoroutineScope()
  val engine by state.repo.store.engine.collectAsState(initial = Engine.AUTO)
  var updateMsg by remember { mutableStateOf<String?>(null) }
  var showBouquets by remember { mutableStateOf(false) }
  if (showBouquets) { BouquetsPanel(state) { showBouquets = false }; return }
  var showNav by remember { mutableStateOf(false) }
  if (showNav) { NavPanel(state) { showNav = false }; return }
  val session = state.repo.session

  Backdrop(null, fallback = 6, scrim = Scrim.HEAVY)
  Column(
      Modifier.fillMaxSize().verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(start = 52.dp, top = 96.dp, bottom = 40.dp, end = 40.dp),
      verticalArrangement = Arrangement.spacedBy(26.dp),
  ) {
    Text("Paramètres", style = MaterialTheme.typography.headlineMedium)

    Block("Compte") {
      Text(if (session?.demo == true) "Mode démo" else "Code : ${session?.code ?: "-"}", color = Pm.Soft)
      session?.expiresAt?.let { Text("Expire le : $it", color = Pm.Soft) }
      Text("Identifiant de l'appareil : ${state.repo.deviceId}", color = Pm.Muted)
    }

    Block("Lecteur vidéo") {
      Text("Auto = ExoPlayer, avec bascule automatique sur VLC si la box refuse la vidéo.", color = Pm.Muted)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Engine.entries.forEach { e -> Chip(e.label, e == engine, { scope.launch { state.repo.store.setEngine(e) } }) }
      }
    }

    Block("Mode léger") {
      val perf = com.izicom.promax.ui.Perf
      var choice by remember { mutableStateOf(perf.choice) }
      Text("Coupe les effets (halo, animations, image de fond) pour les box et télés peu puissantes. Appliqué au prochain lancement de l'app.", color = Pm.Muted)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("auto" to "Auto", "on" to "Activé", "off" to "Désactivé").forEach { (k, l) ->
          Chip(l, k == choice, { choice = k; perf.setChoice(state.app, k) })
        }
      }
      Text("Appareil : ${perf.chip} · détection auto : ${if (perf.autoLite) "box faible" else "puissante"} · mode léger ${if (perf.lite) "actif" else "inactif"}", color = Pm.Soft, style = MaterialTheme.typography.labelMedium)
    }

    Block("Qualité d'image") {
      val quality by state.repo.store.quality.collectAsState(initial = com.izicom.promax.data.model.Quality.AUTO)
      Text("Auto ${com.izicom.promax.data.model.Quality.AUTO.hint} : la qualité baisse si la connexion faiblit, puis remonte, pour éviter les coupures.", color = Pm.Muted)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        com.izicom.promax.data.model.Quality.entries.forEach { q -> Chip(q.label, q == quality, { scope.launch { state.repo.store.setQuality(q) } }) }
      }
    }

    Block("Bouquets") {
      val cat = state.repo.catalog
      val total = cat.liveCategories.size + cat.movieCategories.size + cat.seriesCategories.size
      Text("${total - state.repo.hidden.size} bouquets affichés sur $total", color = Pm.Soft)
      PmButton("Gérer les bouquets", onClick = { showBouquets = true })
    }

    Block("Menu du haut") {
      val navRaw by state.repo.store.navConfig(state.profile?.id ?: "p1").collectAsState(initial = "")
      val cfg = parseNav(navRaw)
      Text("${cfg.count { it.second }} rubriques affichées sur ${cfg.size} · ${cfg.filter { it.second }.joinToString(", ") { it.first.label }}", color = Pm.Soft, maxLines = 2)
      PmButton("Gérer le menu", onClick = { showNav = true })
    }

    Block("Mises à jour") {
      Text("Version installée : ${BuildConfig.VERSION_NAME}", color = Pm.Soft)
      Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        PmButton("Rechercher une mise à jour", onClick = {
          updateMsg = "Recherche…"
          scope.launch {
            val r = state.app.updater.check()
            if (r == null) updateMsg = "Vous avez la dernière version." else { updateMsg = null; state.pendingUpdate = r }
          }
        })
        updateMsg?.let { Text(it, color = Pm.Muted) }
      }
    }

    (state.repo.source as? com.izicom.promax.data.remote.ProMaxSource)?.let { src ->
      var diag by remember { mutableStateOf<String?>(null) }
      Block("Diagnostic serveur") {
        PmButton("Lancer le diagnostic", onClick = {
          diag = "Analyse…"
          scope.launch { diag = runCatching { src.diagnostic() }.getOrElse { "Erreur : ${it.message}" } }
        })
        diag?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = Pm.Soft) }
      }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      PmButton("Changer de profil", onClick = { state.reset(Route.Profiles) })
      PmButton("Se déconnecter", onClick = {
        scope.launch {
          state.audio.stop()
          state.repo.logout()
          state.reset(Route.Activation)
        }
      })
    }
  }
}

@Composable
private fun Block(title: String, content: @Composable () -> Unit) {
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(title, style = MaterialTheme.typography.titleLarge)
    content()
  }
}

/** Fenêtre "Nouvelle version disponible" avec téléchargement et installation. */
@Composable
fun UpdateDialog(state: AppState, rel: Updater.Release) {
  val scope = rememberCoroutineScope()
  var progress by remember { mutableFloatStateOf(-1f) }
  var error by remember { mutableStateOf<String?>(null) }
  val first = remember { FocusRequester() }
  LaunchedEffect(Unit) { runCatching { first.requestFocus() } }

  Box(Modifier.fillMaxSize().background(Color(0xE60A0A0A)), contentAlignment = Alignment.Center) {
    Column(
        Modifier.width(620.dp).background(Pm.Surface, RoundedCornerShape(20.dp)).padding(36.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Text("Nouvelle version ${rel.version}", style = MaterialTheme.typography.headlineMedium)
      Text(rel.notes.ifBlank { "Améliorations et corrections." }, color = Pm.Soft, maxLines = 8)
      if (progress >= 0f) {
        Box(Modifier.fillMaxWidth().height(6.dp).background(Pm.Focus, RoundedCornerShape(3.dp))) {
          Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(6.dp).background(Pm.Red, RoundedCornerShape(3.dp)))
        }
        Text("Téléchargement… ${(progress * 100).toInt()} %", color = Pm.Muted)
      }
      error?.let { Text(it, color = Pm.RedText) }
      Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        PmButton(
            "Mettre à jour",
            primary = true,
            modifier = Modifier.focusRequester(first),
            onClick = {
              if (progress >= 0f) return@PmButton
              progress = 0f
              error = null
              scope.launch {
                runCatching { state.app.updater.download(rel) { progress = it } }
                    .onSuccess { state.app.updater.install(it); progress = -1f }
                    .onFailure { error = it.message ?: "Échec du téléchargement"; progress = -1f }
              }
            },
        )
        PmButton("Plus tard", onClick = { state.pendingUpdate = null })
      }
    }
  }
}

/** Affiche l'erreur du dernier plantage pour qu'on puisse la corriger. */
@Composable
fun CrashDialog(text: String, onClose: () -> Unit) {
  val first = remember { FocusRequester() }
  LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
  Box(Modifier.fillMaxSize().background(Color(0xF00A0A0A)), contentAlignment = Alignment.Center) {
    Column(
        Modifier.width(900.dp).background(Pm.Surface, RoundedCornerShape(16.dp)).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text("L'application s'est arrêtée", style = MaterialTheme.typography.headlineMedium)
      Text("Faites une capture de cet écran et envoyez-la pour correction.", color = Pm.Muted)
      Text(text.lines().take(14).joinToString("\n"), style = MaterialTheme.typography.labelMedium, color = Pm.Soft)
      PmButton("Fermer", onClick = onClose, primary = true, modifier = Modifier.focusRequester(first))
    }
  }
}
