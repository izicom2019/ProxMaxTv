package com.izicom.promax.ui.screens

import com.izicom.promax.ui.components.BLEED
import com.izicom.promax.ui.components.bleed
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.Key
import androidx.compose.foundation.border
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.foundation.layout.heightIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.async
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
  val all = state.repo.catalog.channels
  val cats = remember(state.repo.catalog.liveCategories, state.repo.hidden, state.repo.order, kids) {
    state.repo.visibleCategories(state.repo.catalog.liveCategories, kids)
  }
  val allowed = remember(cats) { cats.map { it.id }.toSet() }
  // Compteurs calculés une fois (et non à chaque mouvement de la sélection)
  val counts = remember(all) { all.groupingBy { it.categoryId }.eachCount() }
  var cat by state::liveCat
  // Chaînes favorites du profil (clé « live:<id> » dans les favoris)
  val profileId = state.profile?.id ?: "p1"
  val favorites by state.repo.store.favorites(profileId).collectAsState(initial = emptySet())
  val favIds = remember(favorites) { favorites.filter { it.startsWith("live:") }.map { it.removePrefix("live:") }.toSet() }
  val scope = androidx.compose.runtime.rememberCoroutineScope()
  var toast by remember { mutableStateOf<String?>(null) }
  LaunchedEffect(toast) { if (toast != null) { kotlinx.coroutines.delay(2_000); toast = null } }
  fun toggleFav(c: Channel) {
    val was = c.uid in favIds
    scope.launch { state.repo.store.toggleFavorite(profileId, "live:${c.uid}") }
    toast = if (was) "${c.name} retirée des favoris" else "★ ${c.name} ajoutée aux favoris"
  }
  var movingCat by remember { mutableStateOf<String?>(null) }
  var beforeCats by remember { mutableStateOf<List<String>>(emptyList()) }
  androidx.activity.compose.BackHandler(enabled = movingCat != null) {
    val ids = beforeCats
    movingCat = null
    scope.launch { state.repo.setOrderFor(state.repo.catalog.liveCategories, ids) }
  }
  val channels = remember(all, cat, favIds, allowed) {
    all.filter {
      when (cat) {
        FAV -> it.uid in favIds && it.categoryId in allowed
        null -> it.categoryId in allowed
        else -> it.categoryId == cat
      }
    }
  }
  val totalVisible = remember(cats, counts) { cats.sumOf { counts[it.id] ?: 0 } }
  val favCount = remember(all, favIds, allowed) { all.count { it.uid in favIds && it.categoryId in allowed } }
  // Chaîne en aperçu : change seulement sur OK (le défilement ne lance plus rien)
  var focused by state::liveFocused
  val current = focused ?: channels.firstOrNull()
  val chListState = androidx.compose.foundation.lazy.rememberLazyListState()
  val firstChannel = remember { androidx.compose.ui.focus.FocusRequester() }
  val currentChannel = remember { androidx.compose.ui.focus.FocusRequester() }
  // Ouverture d'un bouquet : sélection et aperçu sur sa 1re chaîne
  var openedCat by remember { mutableStateOf(false) }
  fun openCat(id: String?) { cat = id; openedCat = true }
  LaunchedEffect(channels, openedCat) {
    if (!openedCat) return@LaunchedEffect
    openedCat = false
    val first = channels.firstOrNull() ?: return@LaunchedEffect
    focused = first
    chListState.scrollToItem(0)
    kotlinx.coroutines.delay(80)
    runCatching { firstChannel.requestFocus() }
  }
  val catsListState = androidx.compose.foundation.lazy.rememberLazyListState()
  // Retour du plein écran (ou retour dans TV en direct) : la liste se place sur la chaîne regardée et la sélectionne
  LaunchedEffect(Unit) {
    val c = focused ?: return@LaunchedEffect
    val idx = channels.indexOfFirst { it.uid == c.uid }
    if (idx < 0) return@LaunchedEffect
    chListState.scrollToItem((idx - 3).coerceAtLeast(0))
    repeat(6) {
      kotlinx.coroutines.delay(100)
      if (runCatching { currentChannel.requestFocus(); true }.getOrDefault(false)) return@LaunchedEffect
    }
  }
  var epg by remember { mutableStateOf<List<EpgEntry>>(emptyList()) }
  LaunchedEffect(current?.uid) {
    epg = emptyList()
    val c = current ?: return@LaunchedEffect
    kotlinx.coroutines.delay(350) // évite une requête par chaîne survolée trop vite
    epg = runCatching { state.repo.source?.shortEpg(c, 2).orEmpty() }.getOrDefault(emptyList())
  }

  Backdrop(null, fallback = 3, scrim = Scrim.HEAVY)
  Row(Modifier.fillMaxSize().padding(start = 40.dp, end = 40.dp, top = 92.dp, bottom = 28.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
    // Catégories
    Glass(Modifier.width(250.dp).fillMaxHeight(), padding = 10.dp) {
      LazyColumn(state = catsListState, verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.focusRestorer()) {
        // Total = chaînes des bouquets visibles (bouquets masqués et contrôle parental exclus)
        if (favIds.isNotEmpty()) item { CatLine("★ Favoris", cat == FAV, favCount) { openCat(FAV) } }
        item { CatLine("Toutes les chaînes", cat == null, totalVisible) { openCat(null) } }
        items(cats, key = { it.id }) { c ->
          val isMoving = movingCat == c.id
          CatLine(
              c.name, cat == c.id, counts[c.id] ?: 0,
              moving = isMoving,
              // Appui long sur OK : déplacer ce bouquet (OK pose, Retour annule)
              onLongClick = { beforeCats = cats.map { it.id }; movingCat = c.id },
              onMove = { d ->
                scope.launch {
                  state.repo.moveBouquet(state.repo.catalog.liveCategories, c.id, d)
                  // La liste suit le bouquet déplacé (une ligne d'avance)
                  kotlinx.coroutines.delay(50)
                  val idx = state.repo.visibleCategories(state.repo.catalog.liveCategories, kids).indexOfFirst { it.id == c.id }
                  if (idx >= 0) keepVisible(catsListState, idx + (if (favIds.isNotEmpty()) 2 else 1), d)
                }
              },
          ) { if (isMoving) movingCat = null else openCat(c.id) }
        }
      }
    }
    // Chaînes
    Glass(Modifier.width(460.dp).fillMaxHeight(), padding = 10.dp) {
      Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(if (cat == FAV) "★ Favoris" else cats.firstOrNull { it.id == cat }?.name ?: "Toutes les chaînes", style = MaterialTheme.typography.titleLarge, maxLines = 1)
        Text("${channels.size} chaînes", color = Pm.Muted)
      }
      // Retour dans la liste (depuis Favori, les bouquets…) : sur la dernière chaîne sélectionnée,
      // sinon sur la chaîne en aperçu — plus jamais « au hasard »
      LazyColumn(state = chListState, verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.focusRestorer(currentChannel)) {
        itemsIndexed(channels, key = { _, c -> c.uid }) { i, c ->
          TvBox(
              // 1er OK = aperçu de la chaîne, 2e OK sur la même chaîne = plein écran
              onClick = { if (current?.uid == c.uid) playChannel(state, c) else focused = c },
              modifier = Modifier.fillMaxWidth().height(62.dp)
                  .then(if (i == 0) Modifier.focusRequester(firstChannel) else Modifier)
                  .then(if (c.uid == current?.uid) Modifier.focusRequester(currentChannel) else Modifier),
              color = if (current?.uid == c.uid) Color(0x1FFFFFFF) else Color.Transparent,
              focusScale = 1.02f,
              onLongClick = { toggleFav(c) }, // appui long sur OK = favori
          ) {
            Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
              Text("${c.number}", color = Pm.Muted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(32.dp))
              Box(Modifier.size(52.dp, 40.dp).clip(RoundedCornerShape(8.dp)).background(Color(0x1FFFFFFF)), contentAlignment = Alignment.Center) {
                if (!c.logo.isNullOrBlank()) AsyncImage(c.logo, null, Modifier.size(44.dp, 34.dp), contentScale = ContentScale.Fit)
                else Text(c.name.take(4).uppercase(), style = MaterialTheme.typography.labelMedium)
              }
              Text(c.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, modifier = Modifier.weight(1f))
              if (c.uid in favIds) Text("★", color = Pm.RedText)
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
        LivePreview(state, current?.let { state.repo.source?.liveUrl(it) }, Modifier.fillMaxSize(), onStart = { state.audio.pause() })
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
          current?.let { c -> PillButton(if (c.uid in favIds) "★ Favori" else "☆ Favori", primary = false, height = 44.dp, onClick = { toggleFav(c) }) }
        }
        toast?.let { Text(it, color = Pm.RedText, style = MaterialTheme.typography.labelMedium) }
      }
    }
  }
}

private const val FAV = LIVE_FAV

/** Garde la ligne [index] visible pendant un déplacement, avec une ligne d'avance dans le sens [dir]. */
suspend fun keepVisible(list: androidx.compose.foundation.lazy.LazyListState, index: Int, dir: Int) {
  val info = list.layoutInfo.visibleItemsInfo
  if (info.isEmpty()) return
  val first = info.first().index
  val last = info.last().index
  if (dir < 0 && index - 1 <= first) list.animateScrollToItem((index - 1).coerceAtLeast(0))
  else if (dir > 0 && index + 1 >= last) list.animateScrollToItem((index + 2 - info.size).coerceAtLeast(0))
}

@Composable
private fun CatLine(
    name: String, selected: Boolean, count: Int,
    moving: Boolean = false, onLongClick: (() -> Unit)? = null, onMove: ((Int) -> Unit)? = null,
    onClick: () -> Unit,
) {
  TvBox(
      onClick = onClick,
      onLongClick = onLongClick,
      modifier = Modifier.fillMaxWidth().height(44.dp)
          .then(if (moving) Modifier.border(3.dp, Pm.Red, RoundedCornerShape(14.dp)) else Modifier)
          .onPreviewKeyEvent { e ->
            // Mode déplacement (appui long) : ▲/▼ déplacent le bouquet, la sélection reste dessus
            if (!moving || onMove == null || e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            when (e.key) {
              Key.DirectionUp -> { onMove(-1); true }
              Key.DirectionDown -> { onMove(1); true }
              Key.DirectionLeft, Key.DirectionRight -> true
              else -> false
            }
          },
      color = if (moving) Color(0x33E3262F) else if (selected) Color(0x29FFFFFF) else Color.Transparent,
      focusScale = 1.02f,
  ) {
    Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
      if (moving) Text("⇅ ", color = Pm.RedText)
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
  // Retenu pour la loupe : elle cherchera dans cet onglet
  tabId?.let { id -> state.vodTab[serie] = id to (tabs.firstOrNull { it.id == id }?.let { c -> splitLang(c).let { (l, n) -> listOf(n, l).filter { it.isNotBlank() }.joinToString(" · ") } } ?: "") }

  // Fond uni derrière la grille (pas d'image plein écran à redessiner à chaque défilement)
  Box(Modifier.fillMaxSize().background(Pm.Bg))
  Column(Modifier.fillMaxSize().padding(start = 52.dp, top = 96.dp, end = 40.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    // Titre seul, puis les langues sur leur propre ligne (plus de chips coupées contre le titre)
    Text(title, style = MaterialTheme.typography.headlineMedium)
    if (langs.size > 1 || langs.firstOrNull()?.isNotBlank() == true) {
      LazyRow(modifier = Modifier.bleed(), horizontalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(start = BLEED, end = 24.dp)) {
        items(langs) { l -> Chip(l.ifBlank { "Tout" }, l == lang, { lang = l }) }
      }
    }
    // Sous-onglets seulement s'il y en a plusieurs
    if (tabs.size > 1) {
      LazyRow(modifier = Modifier.bleed(), horizontalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(start = BLEED, end = 24.dp, top = 6.dp, bottom = 6.dp)) { items(tabs) { c -> Chip(splitLang(c).second, c.id == tabId, { tab = c.id }) } }
    }

    var filter by rememberSaveable(title) { mutableStateOf(VodFilter()) }
    PagedGrid(state, tabId, title, serie, filter) { filter = it }
  }
}

/**
 * Grille paginée : charge la page 1 à l'ouverture de l'onglet, puis la page suivante
 * quand on arrive près du bas (télécommande ou défilement), jusqu'à une page vide.
 */
@Composable
private fun PagedGrid(state: AppState, tabId: String?, title: String, serie: Boolean, filter: VodFilter, onFilter: (VodFilter) -> Unit) {
  val src = state.repo.source
  val cache = remember(tabId) { state.vodCache.getOrPut("${if (serie) "s" else "m"}:$tabId") { AppState.VodPage() } }
  val list = cache.items
  var page by cache::page
  var loading by cache::loading
  var end by cache::end
  val grid = cache.grid
  val scope = androidx.compose.runtime.rememberCoroutineScope()

  /** Charge [n] pages suivantes en parallèle (n > 1 quand un filtre est actif), ajoutées dans l'ordre. */
  var failed by remember(tabId) { mutableStateOf(0) }
  fun loadMore(n: Int = 1) {
    if (loading || end || tabId == null || src == null) return
    loading = true
    scope.launch {
      try {
        val first = page + 1
        val batch = ArrayList<Any>()
        val pages = coroutineScope {
          (first until first + n).map { p ->
            // Réseau + lecture des pages hors du fil de l'affichage
            async(kotlinx.coroutines.Dispatchers.IO) {
              try { if (serie) src.seriesPage(tabId, p) else src.moviesPage(tabId, p) }
              catch (c: kotlinx.coroutines.CancellationException) { throw c }
              catch (e: Exception) { android.util.Log.w("ProMax", "Page $p de $tabId en échec : ${e.message}"); null }
            }
          }.awaitAll()
        }
        for (got in pages) {
          // Page en échec (réseau / serveur) : on s'arrête là et on réessaiera, ce n'est pas la fin du catalogue
          if (got == null) { failed++; break }
          failed = 0
          if (cache.keys.isEmpty() && list.isNotEmpty()) list.forEach { cache.keys.add(key(it)) }
          // le serveur renvoie parfois deux fois le même titre (dans une page ou d'une page à l'autre)
          val fresh = got.filter { cache.keys.add(key(it)) }
          // Page vide, ou que des titres déjà vus (le serveur répète sa dernière page) : fin du catalogue
          if (fresh.isEmpty()) { end = true; break }
          batch.addAll(fresh); page++
        }
        // Une seule mise à jour de la grille pour toutes les pages reçues
        if (batch.isNotEmpty()) list.addAll(batch)
        // Les 2 premières pages sont gardées sur la box : affichage immédiat à la prochaine ouverture
        if (first == 1 && batch.isNotEmpty()) saveVodCache(state, serie, tabId, list.take(60))
      } finally {
        loading = false
      }
    }
  }
  // Filtres / tri : calculés seulement s'ils sont actifs (sinon la liste telle quelle, sans copie)
  val plain = !filter.active && filter.sort == 0
  val filtered = remember(filter, if (plain) -1 else list.size) { if (plain) emptyList() else applyFilter(list, filter) }
  val shown: List<Any> = if (plain) list else filtered
  val shownSize by androidx.compose.runtime.rememberUpdatedState(shown.size)

  // Chargement à la demande (comme en 2.0.53) : 2 pages à l'ouverture, puis 2 pages d'avance
  // dès qu'on approche du bas de ce qui est chargé.
  LaunchedEffect(tabId) {
    if (list.isNotEmpty() || tabId == null || src == null) return@LaunchedEffect
    val saved = readVodCache(state, serie, tabId)
    if (saved.isEmpty()) { loadMore(2); return@LaunchedEffect }
    // Liste gardée sur la box : affichée tout de suite, puis comparée au serveur sans bloquer
    saved.forEach { cache.keys.add(key(it)) }
    list.addAll(saved); page = 2
    val fresh = runCatching {
      kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        (1..2).flatMap { p -> if (serie) src.seriesPage(tabId, p) else src.moviesPage(tabId, p) }
      }
    }.getOrNull().orEmpty().distinctBy { key(it) }
    if (fresh.isEmpty()) return@LaunchedEffect
    saveVodCache(state, serie, tabId, fresh)
    // Nouveautés sur le serveur : on remplace seulement si l'utilisateur n'a pas encore bougé
    if (fresh.map { key(it) } != saved.take(fresh.size).map { key(it) } && cache.lastNav == 0L) {
      cache.keys.clear(); fresh.forEach { cache.keys.add(key(it)) }
      list.clear(); list.addAll(fresh); page = 2
    }
  }
  val nearEnd by remember(tabId) {
    androidx.compose.runtime.derivedStateOf {
      val last = grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
      last >= 0 && last >= shownSize - 24
    }
  }
  LaunchedEffect(nearEnd, page, loading, end, failed) {
    if (!nearEnd || loading || end) return@LaunchedEffect
    // Page en échec : on réessaie sans jamais abandonner (2 s, 4 s… 10 s max entre deux essais)
    if (failed > 0) kotlinx.coroutines.delay((2_000L * failed).coerceAtMost(10_000L))
    loadMore(2)
  }
  // Filtre actif avec peu de résultats : on charge d'autres pages pour remplir l'écran
  LaunchedEffect(filter, shownSize, loading, end, failed) {
    if (plain || shownSize >= 24 || loading || end) return@LaunchedEffect
    if (failed > 0) kotlinx.coroutines.delay((2_000L * failed).coerceAtMost(10_000L))
    loadMore(2)
  }

  // Années présentes dans les titres chargés, pour le menu Année (recalcul toutes les ~10 pages)
  val years = remember(list.size / 200, list.isEmpty()) { list.mapNotNull { yearOf(it) }.filter { it >= 2010 }.distinct().sortedDescending() }
  FilterBar(filter, years, shown.size, onFilter)

  // Retour de la fiche : sélection remise sur l'affiche ouverte (position de défilement conservée)
  val restore = remember { androidx.compose.ui.focus.FocusRequester() }
  LaunchedEffect(tabId) {
    val k = cache.lastKey ?: return@LaunchedEffect
    val idx = shown.indexOfFirst { key(it) == k }
    if (idx >= 0) {
      if (grid.layoutInfo.visibleItemsInfo.none { it.index == idx }) grid.scrollToItem(idx)
      // Attend que l'affiche soit affichée puis lui rend la sélection (quelques essais)
      repeat(5) {
        kotlinx.coroutines.delay(100)
        if (runCatching { restore.requestFocus(); true }.getOrDefault(false)) return@LaunchedEffect
      }
    }
  }

  // Titre de l'affiche sélectionnée, affiché une seule fois au-dessus de la grille (comme Netflix)
  val focusedItem = remember(tabId) { mutableStateOf<Any?>(null) }
  if (list.isEmpty()) { if (!end) LoadingVod() else EmptyVod(state, title); return }
  if (shown.isEmpty()) { Text(if (end) "Aucun titre ne correspond aux filtres." else "Recherche de titres correspondants…", color = Pm.Soft); return }
  SelectedTitle(focusedItem)
  LazyVerticalGrid(modifier = Modifier.bleed().onPreviewKeyEvent { cache.lastNav = System.currentTimeMillis(); false },
      state = grid,
      // Rangées suivantes préparées à l'avance (pendant les temps morts) et rangées passées gardées prêtes :
      // plus d'à-coup quand une nouvelle rangée apparaît
      cacheWindow = androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow(ahead = 260.dp, behind = 260.dp, isNonScrollCachingEnabled = true),
      columns = GridCells.Adaptive(150.dp),
      contentPadding = PaddingValues(start = BLEED, end = 24.dp, top = 12.dp, bottom = 40.dp),
      horizontalArrangement = Arrangement.spacedBy(18.dp),
      verticalArrangement = Arrangement.spacedBy(22.dp),
  ) {
    items(shown.size, key = { key(shown[it]) }) { i ->
      val k = key(shown[i])
      val o = shown[i]
      val m = (if (k == cache.lastKey) Modifier.focusRequester(restore) else Modifier)
          .onFocusChanged { if (it.hasFocus) focusedItem.value = o }
      when (val it = o) {
        is com.izicom.promax.data.model.Series -> PosterCard(it.title, it.poster, { cache.lastKey = k; state.go(Route.SeriesDetail(it)) }, m, subtitle = it.year, progress = state.watched("series:${it.id}"), width = 140.dp, height = 200.dp, showText = false, badge = if (it.id in state.freshSeries) "Nouvel épisode" else null)
        is com.izicom.promax.data.model.Movie -> PosterCard(it.title, it.poster, { cache.lastKey = k; state.go(Route.MovieDetail(it)) }, m, subtitle = it.year, progress = state.watched("movie:${it.id}"), width = 140.dp, height = 200.dp, showText = false)
      }
    }
    // Indicateur seulement en bas de la liste (pas à chaque page chargée en fond)
    if (loading && (grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= shown.size - 8) item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) { LoadingVod() }
  }
}

private fun vodFile(state: AppState, serie: Boolean, tabId: String) =
    java.io.File(java.io.File(state.app.filesDir, "vod").apply { mkdirs() }, "${if (serie) "s" else "m"}_${tabId.hashCode()}.json")

/** Premières pages d'un onglet Films/Séries gardées sur la box. */
private suspend fun readVodCache(state: AppState, serie: Boolean, tabId: String): List<Any> =
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
      runCatching {
        val txt = vodFile(state, serie, tabId).readText()
        if (serie) com.izicom.promax.data.remote.Http.json.decodeFromString(kotlinx.serialization.builtins.ListSerializer(com.izicom.promax.data.model.Series.serializer()), txt)
        else com.izicom.promax.data.remote.Http.json.decodeFromString(kotlinx.serialization.builtins.ListSerializer(com.izicom.promax.data.model.Movie.serializer()), txt)
      }.getOrDefault(emptyList())
    }

private fun saveVodCache(state: AppState, serie: Boolean, tabId: String, items: List<Any>) {
  val copy = items.toList()
  kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
    runCatching {
      val txt = if (serie) com.izicom.promax.data.remote.Http.json.encodeToString(kotlinx.serialization.builtins.ListSerializer(com.izicom.promax.data.model.Series.serializer()), copy.filterIsInstance<com.izicom.promax.data.model.Series>())
      else com.izicom.promax.data.remote.Http.json.encodeToString(kotlinx.serialization.builtins.ListSerializer(com.izicom.promax.data.model.Movie.serializer()), copy.filterIsInstance<com.izicom.promax.data.model.Movie>())
      vodFile(state, serie, tabId).writeText(txt)
    }
  }
}

/** Titre · année · note de l'affiche sélectionnée (une seule ligne, hauteur fixe : la grille ne bouge pas). */
@Composable
private fun SelectedTitle(item: androidx.compose.runtime.State<Any?>) {
  val o = item.value
  val (t, y, r) = when (o) {
    is com.izicom.promax.data.model.Movie -> Triple(o.title, o.year, o.rating)
    is com.izicom.promax.data.model.Series -> Triple(o.title, o.year, o.rating)
    else -> Triple("", null, null)
  }
  Row(Modifier.height(34.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
    Text(t, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
    y?.takeIf { it.isNotBlank() }?.let { Text(it.take(4), color = Pm.Soft) }
    r?.takeIf { it.isNotBlank() && it != "0" }?.let { Text("★ $it", color = Pm.Soft) }
  }
}

/** Filtres Films/Séries. year : "" = toutes, "2025" = une année, "2010s", "old" (avant 2010). */
data class VodFilter(val year: String = "", val rating: Int = 0, val sort: Int = 0) : java.io.Serializable {
  val active get() = year.isNotEmpty() || rating != 0
}

private val RATINGS = listOf("Toutes" to 0, "6+" to 6, "7+" to 7, "8+" to 8)
private val SORTS = listOf("Ordre du serveur", "Plus récents", "Mieux notés", "A → Z")

private fun yearLabel(y: String) = when (y) { "" -> "Toutes"; "2010s" -> "2010–2019"; "old" -> "Avant 2010"; else -> y }

/**
 * Ligne de filtres, distincte des onglets : icône entonnoir + « Filtrer », boutons à contour fin.
 * Chaque bouton ouvre une fenêtre au centre de l'écran avec tous les choix.
 */
@Composable
private fun FilterBar(f: VodFilter, years: List<Int>, count: Int, onChange: (VodFilter) -> Unit) {
  Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
    androidx.tv.material3.Icon(PmIcons.Filter, null, tint = Pm.Muted, modifier = Modifier.size(18.dp))
    Text("Filtrer", style = MaterialTheme.typography.labelLarge, color = Pm.Muted)
    val yearOptions = listOf("") + years.map { it.toString() } + listOf("2010s", "old")
    PickerButton("Année", if (f.year.isEmpty()) null else yearLabel(f.year), "Choisir l'année",
        yearOptions.map { yearLabel(it) }, yearOptions.indexOf(f.year).coerceAtLeast(0)) { onChange(f.copy(year = yearOptions[it])) }
    PickerButton("Note", if (f.rating == 0) null else "${f.rating}+", "Note minimale",
        RATINGS.map { it.first }, RATINGS.indexOfFirst { it.second == f.rating }.coerceAtLeast(0)) { onChange(f.copy(rating = RATINGS[it].second)) }
    PickerButton("Tri", if (f.sort == 0) null else SORTS[f.sort], "Trier par", SORTS, f.sort) { onChange(f.copy(sort = it)) }
    if (f.active || f.sort != 0) {
      PickerOutline("✕ Effacer", false) { onChange(VodFilter()) }
      Text("$count titres", style = MaterialTheme.typography.labelMedium, color = Pm.Muted)
    }
  }
}

/** Bouton à contour fin (style « filtre ») ; rouge quand un choix est actif. */
@Composable
private fun PickerOutline(text: String, active: Boolean, onClick: () -> Unit) {
  TvBox(
      onClick = onClick,
      modifier = Modifier.height(36.dp).border(1.5.dp, if (active) Pm.Red else Color(0x59FFFFFF), RoundedCornerShape(18.dp)),
      shape = RoundedCornerShape(18.dp),
      color = if (active) Color(0x26E3262F) else Color.Transparent,
  ) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = if (active) Pm.RedText else Pm.Soft,
        modifier = Modifier.align(Alignment.Center).padding(horizontal = 16.dp))
  }
}

/** Bouton de filtre + fenêtre centrée : grille de choix, ◀▶▲▼ pour se déplacer, OK choisit, Retour ferme. */
@Composable
private fun PickerButton(label: String, value: String?, title: String, options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
  var open by remember { mutableStateOf(false) }
  PickerOutline(if (value == null) "$label ▾" else "$label : $value ▾", value != null) { open = true }
  if (open) {
    androidx.compose.ui.window.Dialog(onDismissRequest = { open = false }) {
      val first = remember { androidx.compose.ui.focus.FocusRequester() }
      LaunchedEffect(Unit) { kotlinx.coroutines.delay(60); runCatching { first.requestFocus() } }
      Column(
          Modifier.width(560.dp).background(Color(0xF7141418), RoundedCornerShape(22.dp)).padding(24.dp),
          verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        Text(title, style = MaterialTheme.typography.headlineSmall)
        androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
            columns = GridCells.Fixed(if (options.size > 6) 4 else 2),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.heightIn(max = 380.dp),
        ) {
          items(options.size) { i ->
            val sel = i == selected
            TvBox(
                onClick = { onSelect(i); open = false },
                modifier = Modifier.height(48.dp).then(if (sel) Modifier.focusRequester(first) else Modifier),
                color = if (sel) Pm.Red else Color(0x1FFFFFFF),
                focusedColor = if (sel) Pm.Red else Pm.Focus,
            ) {
              Text(options[i], style = MaterialTheme.typography.titleSmall, color = Color.White, maxLines = 1,
                  modifier = Modifier.align(Alignment.Center).padding(horizontal = 8.dp))
            }
          }
        }
        Text("OK pour choisir · Retour pour fermer", style = MaterialTheme.typography.labelMedium, color = Pm.Muted)
      }
    }
  }
}

private fun yearOf(o: Any): Int? = when (o) {
  is com.izicom.promax.data.model.Movie -> o.year
  is com.izicom.promax.data.model.Series -> o.year
  else -> null
}?.take(4)?.toIntOrNull()

private fun rateOf(o: Any): Double? = when (o) {
  is com.izicom.promax.data.model.Movie -> o.rating
  is com.izicom.promax.data.model.Series -> o.rating
  else -> null
}?.replace(',', '.')?.toDoubleOrNull()

private fun titleOf(o: Any): String = when (o) {
  is com.izicom.promax.data.model.Movie -> o.title
  is com.izicom.promax.data.model.Series -> o.title
  else -> ""
}

private fun applyFilter(list: List<Any>, f: VodFilter): List<Any> {
  var l = list.filter { o ->
    val y = yearOf(o)
    val yearOk = when (f.year) {
      "" -> true
      "2010s" -> y != null && y in 2010..2019
      "old" -> y != null && y < 2010
      else -> y?.toString() == f.year
    }
    val r = rateOf(o)
    val rateOk = f.rating == 0 || (r != null && r >= f.rating)
    yearOk && rateOk
  }
  l = when (f.sort) {
    1 -> l.sortedByDescending { yearOf(it) ?: 0 }
    2 -> l.sortedByDescending { rateOf(it) ?: 0.0 }
    3 -> l.sortedBy { titleOf(it).lowercase() }
    else -> l
  }
  return l
}

private fun key(o: Any): String = when (o) {
  is com.izicom.promax.data.model.Series -> "s:" + o.id
  is com.izicom.promax.data.model.Movie -> "m:" + o.id
  else -> o.hashCode().toString()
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
