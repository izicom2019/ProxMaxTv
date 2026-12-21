@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.izicom.promax.ui.screens

import com.izicom.promax.ui.components.BLEED
import com.izicom.promax.ui.components.bleed
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.izicom.promax.data.model.Channel
import com.izicom.promax.data.model.Playable
import com.izicom.promax.ui.AppState
import com.izicom.promax.ui.Route
import com.izicom.promax.ui.components.Backdrop
import com.izicom.promax.ui.components.HSpace
import com.izicom.promax.ui.components.LandscapeCard
import com.izicom.promax.ui.components.LiveDot
import com.izicom.promax.ui.components.PillButton
import com.izicom.promax.ui.components.PmIcons
import com.izicom.promax.ui.components.PosterCard
import com.izicom.promax.ui.components.Scrim
import com.izicom.promax.ui.components.SectionTitle
import com.izicom.promax.ui.components.Tag
import com.izicom.promax.ui.components.TopNav
import com.izicom.promax.ui.components.TvBox
import com.izicom.promax.ui.theme.Pm
import kotlinx.coroutines.launch

/** Rubriques ; Recherche, Guide et Paramètres s'ouvrent par leurs boutons. */
enum class Section(val label: String) {
  HOME("Accueil"),
  LIVE("TV en direct"),
  MOVIES("Films"),
  SERIES("Séries"),
  AUDIO("Audio"),
  QURAN("Coran"),
  MYLIST("Ma liste"),
  YOUTUBE("YouTube"), // raccourci : ouvre l'application YouTube
  GUIDE("Guide TV"),
  SEARCH("Recherche"),
  SETTINGS("Paramètres"),
}

/** Choix du titre « À la une » parmi les films et séries chargés. */
fun pickHero(movies: List<com.izicom.promax.data.model.Movie>, series: List<com.izicom.promax.data.model.Series>): Any? {
  fun y(s: String?) = s?.take(4)?.toIntOrNull()
  data class C(val o: Any, val year: Int, val plot: Boolean)
  val all = series.filter { !it.poster.isNullOrBlank() }.mapNotNull { s -> y(s.year)?.let { C(s, it, !s.plot.isNullOrBlank()) } } +
      movies.filter { !it.poster.isNullOrBlank() }.mapNotNull { m -> y(m.year)?.let { C(m, it, !m.plot.isNullOrBlank()) } }
  if (all.isEmpty()) return series.firstOrNull { !it.poster.isNullOrBlank() } ?: movies.firstOrNull { !it.poster.isNullOrBlank() }
  val now = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
  val pool = all.filter { it.year == now }.ifEmpty { all.filter { it.year == now - 1 } }.ifEmpty { val max = all.maxOf { it.year }; all.filter { it.year == max } }
  return pool.sortedByDescending { it.plot }.take(5).random().o
}

/** Rubriques réglables de la barre du haut, dans l'ordre d'origine (Accueil reste toujours en premier). */
val NAV_DEFAULT = listOf(Section.LIVE, Section.MOVIES, Section.SERIES, Section.AUDIO, Section.QURAN, Section.MYLIST, Section.YOUTUBE)

/** Lit la configuration enregistrée : (rubrique, affichée), dans l'ordre choisi. */
fun parseNav(s: String): List<Pair<Section, Boolean>> {
  val saved = s.split(',').filter { it.isNotBlank() }.mapNotNull { t ->
    val name = t.removePrefix("-")
    runCatching { Section.valueOf(name) }.getOrNull()?.takeIf { it in NAV_DEFAULT }?.let { it to !t.startsWith("-") }
  }.distinctBy { it.first }
  return saved + NAV_DEFAULT.filter { d -> saved.none { it.first == d } }.map { it to true }
}

fun formatNav(l: List<Pair<Section, Boolean>>): String = l.joinToString(",") { (s, on) -> if (on) s.name else "-${s.name}" }

/** Ouvre l'application YouTube ; au retour on retombe sur l'Accueil. */
fun openYoutube(ctx: android.content.Context, state: AppState) {
  state.homeSection = Section.HOME.name
  state.audio.stop()
  val pm = ctx.packageManager
  for (p in listOf("com.google.android.youtube.tv", "com.google.android.youtube", "com.google.android.youtube.googletv")) {
    val i = pm.getLeanbackLaunchIntentForPackage(p) ?: pm.getLaunchIntentForPackage(p)
    if (i != null) { runCatching { ctx.startActivity(i) }.onSuccess { return } }
  }
  android.widget.Toast.makeText(ctx.applicationContext, "YouTube n'est pas installé : ouverture du Play Store", android.widget.Toast.LENGTH_LONG).show()
  val tv = pm.hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK)
  val id = if (tv) "com.google.android.youtube.tv" else "com.google.android.youtube"
  runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("market://details?id=$id"))) }
      .onFailure { runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://play.google.com/store/apps/details?id=$id"))) } }
}

@Composable
fun HomeScreen(state: AppState) {
  // Rubrique gardée dans AppState : le mini-lecteur peut y renvoyer depuis n'importe quel écran
  val section = runCatching { Section.valueOf(state.homeSection) }.getOrDefault(Section.HOME)
  fun setSection(v: Section) { state.homeSection = v.name }
  // Télécommande : le focus démarre sur l'onglet actif du menu
  val navFocus = remember { androidx.compose.ui.focus.FocusRequester() }
  // Contenu de la rubrique : cible de ▼ depuis le menu (1er élément sélectionnable)
  val contentFocus = remember { androidx.compose.ui.focus.FocusRequester() }
  // Menu sélectionné au 1er affichage seulement (au retour d'une fiche, la sélection revient sur la carte ouverte)
  LaunchedEffect(Unit) {
    // Uniquement au tout premier affichage : au retour d'une fiche (Accueil, Films, Séries…),
    // la sélection doit revenir sur l'affiche ouverte, pas sur le menu
    if (!state.navFocusedOnce) {
      state.navFocusedOnce = true
      kotlinx.coroutines.delay(150); runCatching { navFocus.requestFocus() }
    }
  }
  // Retour depuis une rubrique : revient à l'Accueil avant de quitter l'app
  // Barre du haut choisie par le profil (Paramètres › Gérer le menu)
  val navRaw by state.repo.store.navConfig(state.profile?.id ?: "p1").collectAsState(initial = "")
  val nav = remember(navRaw) { listOf(Section.HOME) + parseNav(navRaw).filter { it.second }.map { it.first } }
  // Profil enfant : Paramètres protégés par le code PIN d'un profil adulte (s'il y en a un)
  val allProfiles by state.repo.store.profiles.collectAsState(initial = emptyList())
  val adultPins = allProfiles.filter { !it.kids }.mapNotNull { it.pin }.toSet()
  var askSettingsPin by remember { mutableStateOf(false) }
  var settingsUnlocked by remember { mutableStateOf(false) }
  fun openSettings() {
    if (state.profile?.kids == true && adultPins.isNotEmpty() && !settingsUnlocked) askSettingsPin = true
    else setSection(Section.SETTINGS)
  }
  // Comme l'app d'origine : sur l'Accueil, Retour deux fois de suite (2 s) pour quitter
  val ctx = androidx.compose.ui.platform.LocalContext.current
  var backOnce by remember { mutableStateOf(0L) }
  androidx.activity.compose.BackHandler(enabled = section == Section.HOME) {
    val now = System.currentTimeMillis()
    if (now - backOnce < 2_000) {
      state.audio.stop()
      (ctx as? android.app.Activity)?.finishAffinity()
      kotlin.system.exitProcess(0) // le prochain lancement revérifie le code
    } else {
      backOnce = now
      android.widget.Toast.makeText(ctx.applicationContext, "Appuyez encore sur Retour pour quitter", android.widget.Toast.LENGTH_SHORT).show()
    }
  }
  androidx.activity.compose.BackHandler(enabled = section != Section.HOME) {
    // Le Guide TV est une sous-page de TV en direct : Retour y revient
    setSection(if (section == Section.GUIDE) Section.LIVE else Section.HOME)
    runCatching { navFocus.requestFocus() }
  }
  Box(Modifier.fillMaxSize()) {
    Box(Modifier.fillMaxSize().focusRequester(contentFocus).focusGroup()) {
    when (section) {
      Section.HOME, Section.YOUTUBE -> HomeSection(state)
      Section.LIVE -> LiveSection(state, onGuide = { setSection(Section.GUIDE) })
      Section.MOVIES -> MoviesSection(state)
      Section.SERIES -> SeriesSection(state)
      Section.AUDIO -> AudioSection(state, quran = false)
      Section.QURAN -> AudioSection(state, quran = true)
      Section.MYLIST -> MyListSection(state)
      Section.GUIDE -> GuideSection(state)
      Section.SEARCH -> SearchSection(state)
      // Profil enfant sans code adulte saisi : jamais d'accès direct (ex. rubrique restaurée)
      Section.SETTINGS -> if (state.profile?.kids == true && adultPins.isNotEmpty() && !settingsUnlocked) HomeSection(state) else SettingsSection(state)
    }
    }
    TopNav(
        items = nav,
        pill = { it == Section.YOUTUBE },
        label = { it.label },
        current = if (section == Section.GUIDE) Section.LIVE else section,
        onSelect = { if (it == Section.YOUTUBE) openYoutube(ctx, state) else setSection(it) },
        onSearch = {
          // La loupe cherche dans la rubrique en cours (Accueil = partout)
          state.searchScope = when (section) {
            Section.MOVIES -> state.vodTab[false]?.let { (id, n) -> Triple("MOVIES", id, "Films · $n") }
            Section.SERIES -> state.vodTab[true]?.let { (id, n) -> Triple("SERIES", id, "Séries · $n") }
            Section.LIVE, Section.GUIDE -> Triple("LIVE", null, "TV en direct")
            Section.SEARCH -> state.searchScope
            else -> null
          }
          setSection(Section.SEARCH)
        },
        onSettings = { openSettings() },
        avatar = state.profile?.avatar ?: 0,
        currentFocus = navFocus,
        contentFocus = contentFocus,
        extra = if (state.audio.queue.isNotEmpty()) ({ com.izicom.promax.ui.components.NowPlayingPill(state) }) else null,
    )
    if (askSettingsPin) {
      PinDialog(
          title = "Code PIN adulte pour les Paramètres",
          onDone = { pin -> if (pin in adultPins) { askSettingsPin = false; settingsUnlocked = true; setSection(Section.SETTINGS); true } else false },
          onCancel = { askSettingsPin = false },
      )
    }
  }
}

/** Chaînes du bouquet ouvert dans TV en direct (★ Favoris, un bouquet, ou toutes), dans l'ordre affiché. */
fun liveBouquet(state: AppState, bouquet: String? = state.liveCat): List<com.izicom.promax.data.model.Channel> {
  val kids = state.profile?.kids == true
  val allowed = state.repo.visibleCategories(state.repo.catalog.liveCategories, kids).map { it.id }.toSet()
  val favIds = state.favorites.filter { it.startsWith("live:") }.map { it.removePrefix("live:") }.toSet()
  return state.repo.catalog.channels.filter {
    when (bouquet) {
      LIVE_FAV -> it.uid in favIds && it.categoryId in allowed
      null -> it.categoryId in allowed
      else -> it.categoryId == bouquet
    }
  }
}

/** Ouvre une chaîne en plein écran à la place de la chaîne en cours. */
fun switchChannel(state: AppState, c: com.izicom.promax.data.model.Channel) {
  val src = state.repo.source ?: return
  state.liveFocused = c // au retour, TV en direct se place sur la chaîne regardée
  state.replace(Route.Player(Playable("live:${c.uid}", c.name, "En direct", src.liveUrl(c), isLive = true), startMs = 0, aspectKey = "live:${c.uid}", poster = c.logo))
}

/** Zapping ▲/▼ (CH+/CH−) : chaîne voisine dans le bouquet en cours, en boucle. */
fun zapChannel(state: AppState, currentKey: String, delta: Int) {
  // Chaîne lancée hors du bouquet ouvert (ex. depuis l'Accueil) : on zappe dans toutes les chaînes
  val list = liveBouquet(state).takeIf { l -> l.any { "live:${it.uid}" == currentKey } } ?: state.repo.visibleChannels()
  if (list.isEmpty()) return
  val i = list.indexOfFirst { "live:${it.uid}" == currentKey }
  switchChannel(state, list[((if (i < 0) 0 else i) + delta).mod(list.size)])
}

/** Identifiant du bouquet virtuel « ★ Favoris » (partagé avec TV en direct). */
const val LIVE_FAV = "__favoris__"

/** Accueil : grande affiche à la une + rangées. */
@Composable
private fun HomeSection(state: AppState) {
  val profileId = state.profile?.id ?: "p1"
  val scope = rememberCoroutineScope()
  val progress by state.repo.store.progress(profileId).collectAsState(initial = emptyMap())
  val favorites by state.repo.store.favorites(profileId).collectAsState(initial = emptySet())
  val cat = state.repo.catalog
  val kids = state.profile?.kids == true
  val adultIds = remember(cat) {
    (cat.liveCategories + cat.movieCategories + cat.seriesCategories).filter { state.repo.isAdult(it.name) }.map { it.id }.toSet()
  }
  val movies = remember(cat, kids) { cat.movies.filterNot { kids && it.categoryId in adultIds } }
  val series = remember(cat, kids) { cat.series.filterNot { kids && it.categoryId in adultIds } }
  val channels = remember(cat, kids) { cat.channels.filterNot { kids && it.categoryId in adultIds } }
  val restore = remember { androidx.compose.ui.focus.FocusRequester() }
  LaunchedEffect(Unit) {
    if (state.homeLastKey != null) { kotlinx.coroutines.delay(120); runCatching { restore.requestFocus() } }
  }
  fun mark(k: String) = if (k == state.homeLastKey) Modifier.focusRequester(restore) else Modifier
  // À la une : un titre récent (année en cours, sinon l'année d'avant, sinon le plus récent),
  // avec affiche (et résumé si possible), tiré au hasard parmi les 5 plus récents, fixe pendant la session.
  val pick = remember(movies.size, series.size) {
    state.heroKey?.let { k -> series.firstOrNull { "s:${it.id}" == k } ?: movies.firstOrNull { "m:${it.id}" == k } }
        ?: pickHero(movies, series)?.also { state.heroKey = if (it is com.izicom.promax.data.model.Series) "s:${it.id}" else "m:${(it as com.izicom.promax.data.model.Movie).id}" }
  }
  val hero = pick as? com.izicom.promax.data.model.Series
  val heroMovie = pick as? com.izicom.promax.data.model.Movie

  Backdrop(hero?.poster ?: heroMovie?.poster, fallback = 0, scrim = Scrim.LEFT)

  // ▲ depuis la 1re rangée : retour sur « Regarder » de l'affiche à la une, page remontée tout en haut
  // (l'affiche sortie de l'écran n'est plus chargée, la flèche ne la trouvait pas)
  val homeList = androidx.compose.foundation.lazy.rememberLazyListState()
  val heroBtn = remember { FocusRequester() }
  val upToHero = Modifier.onPreviewKeyEvent { e ->
    if (e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown && e.key == androidx.compose.ui.input.key.Key.DirectionUp) {
      scope.launch { homeList.scrollToItem(0); kotlinx.coroutines.delay(60); runCatching { heroBtn.requestFocus() } }
      true
    } else false
  }
  val resumeAny = progress.isNotEmpty()
  val favAny = channels.any { "live:${it.uid}" in favorites }
  // Marge du bas plus grande : les titres de la dernière rangée ne collent plus au bord de la télé
  LazyColumn(state = homeList, contentPadding = PaddingValues(start = 52.dp, top = 100.dp, bottom = 110.dp), verticalArrangement = Arrangement.spacedBy(26.dp)) {
    item {
      Column(Modifier.widthIn(max = 620.dp).padding(bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(if (hero != null) "À LA UNE · SÉRIE" else "À LA UNE · FILM", style = MaterialTheme.typography.labelLarge, color = Pm.RedText)
        Text(hero?.title ?: heroMovie?.title ?: "ProMax TV", style = MaterialTheme.typography.displayLarge, maxLines = 2)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
          (hero?.year ?: heroMovie?.year)?.let { Text(it, color = Pm.Soft) }
          hero?.genre?.let { Text(it, color = Pm.Soft, maxLines = 1) }
          (hero?.rating ?: heroMovie?.rating)?.let { Tag("★ $it") }
        }
        hero?.plot?.let { Text(it, style = MaterialTheme.typography.bodyLarge, color = Pm.Soft, maxLines = 3) }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          PillButton("Regarder", icon = PmIcons.Play, primary = true, modifier = Modifier.focusRequester(heroBtn).onFocusChanged { if (it.isFocused) scope.launch { homeList.animateScrollToItem(0) } }, onClick = {
            hero?.let { state.go(Route.SeriesDetail(it)) } ?: heroMovie?.let { state.go(Route.MovieDetail(it)) }
          })
          val favKey = hero?.let { "series:${it.id}" } ?: heroMovie?.let { "movie:${it.id}" }
          if (favKey != null) {
            PillButton(if (favKey in favorites) "Dans ma liste" else "Ma liste", icon = PmIcons.Plus, onClick = {
              scope.launch {
                hero?.let { state.repo.store.toggleFavoriteSeries(profileId, it) } ?: heroMovie?.let { state.repo.store.toggleFavoriteMovie(profileId, it) }
              }
            })
          }
        }
      }
    }

    val resume = progress.values.sortedByDescending { it.updatedAt }
    if (resume.isNotEmpty()) item {
      Column {
        SectionTitle("Continuer à regarder")
        LazyRow(modifier = Modifier.bleed().focusRestorer().then(upToHero), horizontalArrangement = Arrangement.spacedBy(18.dp), contentPadding = PaddingValues(start = BLEED, end = 40.dp, top = 6.dp, bottom = 6.dp)) {
          items(resume.distinctBy { it.key }, key = { it.key }) { r ->
            LandscapeCard(
                title = r.title,
                subtitle = r.subtitle,
                image = r.poster,
                fallback = r.key.hashCode(),
                progress = if (r.durationMs > 0) r.positionMs.toFloat() / r.durationMs else null,
                onClick = { state.go(Route.Player(Playable(r.key, r.title, r.subtitle, r.url), r.positionMs, r.key, r.poster)) },
                badge = r.group?.removePrefix("series:")?.takeIf { r.group?.startsWith("series:") == true && it in state.freshSeries }?.let { "Nouvel épisode" },
            )
          }
        }
      }
    }
    // Chaînes favorites (★ dans TV en direct) ; rangée absente s'il n'y en a pas
    val favChannels = channels.filter { "live:${it.uid}" in favorites }
    if (favChannels.isNotEmpty()) item {
      Column {
        SectionTitle("Mes chaînes favorites")
        LazyRow(modifier = Modifier.bleed().focusRestorer().then(if (!resumeAny) upToHero else Modifier), horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(start = BLEED, end = 40.dp, top = 6.dp, bottom = 6.dp)) {
          items(favChannels, key = { it.uid }) { c -> ChannelChip(c) { playChannel(state, c) } }
        }
      }
    }
    if (movies.isNotEmpty()) item {
      Column {
        SectionTitle("Nouveautés films")
        LazyRow(modifier = Modifier.bleed().focusRestorer().then(if (!resumeAny && !favAny) upToHero else Modifier), horizontalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(start = BLEED, end = 40.dp, top = 6.dp, bottom = 6.dp)) {
          items(movies.take(40).distinctBy { it.id }, key = { "m:" + it.id }) { m ->
            PosterCard(m.title, m.poster, { state.homeLastKey = "m:" + m.id; state.go(Route.MovieDetail(m)) }, mark("m:" + m.id), subtitle = m.year, progress = state.watched("movie:${m.id}"), width = 140.dp, height = 206.dp)
          }
        }
      }
    }
    if (series.isNotEmpty()) item {
      Column {
        SectionTitle("Nouveautés séries")
        LazyRow(modifier = Modifier.bleed().focusRestorer(), horizontalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(start = BLEED, end = 40.dp, top = 6.dp, bottom = 6.dp)) {
          items(series.take(40).distinctBy { it.id }, key = { "s:" + it.id }) { s ->
            PosterCard(s.title, s.poster, { state.homeLastKey = "s:" + s.id; state.go(Route.SeriesDetail(s)) }, mark("s:" + s.id), subtitle = s.year, progress = state.watched("series:${s.id}"), width = 140.dp, height = 206.dp, badge = if (s.id in state.freshSeries) "Nouvel épisode" else null)
          }
        }
      }
    }
  }
}

/** Ma liste : films et séries favoris du profil. */
@Composable
private fun MyListSection(state: AppState) {
  val profileId = state.profile?.id ?: "p1"
  val favorites by state.repo.store.favorites(profileId).collectAsState(initial = emptySet())
  val meta by state.repo.store.favMeta(profileId).collectAsState(initial = emptyMap())
  val cat = state.repo.catalog
  // Fiche enregistrée à l'ajout, sinon titre chargé en mémoire (anciens favoris)
  val favSeries = favorites.filter { it.startsWith("series:") }.mapNotNull { k ->
    meta[k]?.let { runCatching { com.izicom.promax.data.remote.Http.json.decodeFromString(com.izicom.promax.data.model.Series.serializer(), it) }.getOrNull() }
        ?: cat.series.firstOrNull { "series:${it.id}" == k }
  }.distinctBy { it.id }
  val favMovies = favorites.filter { it.startsWith("movie:") }.mapNotNull { k ->
    meta[k]?.let { runCatching { com.izicom.promax.data.remote.Http.json.decodeFromString(com.izicom.promax.data.model.Movie.serializer(), it) }.getOrNull() }
        ?: cat.movies.firstOrNull { "movie:${it.id}" == k }
  }.distinctBy { it.id }
  val missing = favorites.count { it.startsWith("series:") || it.startsWith("movie:") } - favSeries.size - favMovies.size
  Backdrop(null, fallback = 5, scrim = Scrim.HEAVY)
  Column(Modifier.fillMaxSize().padding(start = 52.dp, top = 96.dp, end = 40.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
      Text("Ma liste", style = MaterialTheme.typography.headlineMedium)
      Text("${favSeries.size + favMovies.size} titres", color = Pm.Muted)
    }
    if (favSeries.isEmpty() && favMovies.isEmpty()) {
      Text("Votre liste est vide. Ajoutez des films et des séries avec le bouton « Ma liste ».", color = Pm.Soft)
    }
    if (missing > 0) Text("$missing titre(s) ajouté(s) avant la mise à jour : rouvrez leur fiche et remettez-les dans Ma liste.", color = Pm.Muted)
    LazyRow(modifier = Modifier.bleed().focusRestorer(), horizontalArrangement = Arrangement.spacedBy(18.dp), contentPadding = PaddingValues(start = BLEED, top = 8.dp, bottom = 8.dp)) {
      items(favSeries, key = { "s:" + it.id }) { s -> PosterCard(s.title, s.poster, { state.go(Route.SeriesDetail(s)) }, subtitle = "Série", progress = state.watched("series:${s.id}"), width = 140.dp, height = 206.dp, badge = if (s.id in state.freshSeries) "Nouvel épisode" else null) }
      items(favMovies, key = { "m:" + it.id }) { m -> PosterCard(m.title, m.poster, { state.go(Route.MovieDetail(m)) }, subtitle = "Film", progress = state.watched("movie:${m.id}"), width = 140.dp, height = 206.dp) }
    }
  }
}

/** Audio et Coran : écrans prévus ; leur serveur (séparé de la TV) reste à brancher. */
@Composable
fun ChannelChip(c: Channel, onClick: () -> Unit) {
  TvBox(onClick = onClick, modifier = Modifier.width(200.dp).height(72.dp), color = Color(0xB8121216)) {
    Row(Modifier.align(Alignment.CenterStart).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
      if (!c.logo.isNullOrBlank()) {
        AsyncImage(c.logo, null, Modifier.size(42.dp), contentScale = ContentScale.Fit)
        HSpace(10.dp)
      } else {
        LiveDot()
        HSpace(10.dp)
      }
      Text(c.name, style = MaterialTheme.typography.titleMedium, maxLines = 2)
    }
  }
}

fun playChannel(state: AppState, c: Channel) {
  val src = state.repo.source ?: return
  state.go(
      Route.Player(
          Playable("live:${c.uid}", c.name, "En direct", src.liveUrl(c), isLive = true),
          startMs = 0,
          aspectKey = "live:${c.uid}",
          poster = c.logo,
      ))
}
