package com.izicom.promax.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.izicom.promax.data.model.Channel
import com.izicom.promax.data.model.Playable
import com.izicom.promax.ui.AppState
import com.izicom.promax.ui.Route
import com.izicom.promax.ui.components.HSpace
import com.izicom.promax.ui.components.LiveDot
import com.izicom.promax.ui.components.Logo
import com.izicom.promax.ui.components.PmButton
import com.izicom.promax.ui.components.PmIcons
import com.izicom.promax.ui.components.PosterCard
import com.izicom.promax.ui.components.SectionTitle
import com.izicom.promax.ui.components.TvBox
import com.izicom.promax.ui.theme.Pm

enum class Section(val label: String, val icon: ImageVector) {
  HOME("Accueil", PmIcons.Home),
  LIVE("TV en direct", PmIcons.Live),
  MOVIES("Films", PmIcons.Movies),
  SERIES("Séries", PmIcons.Series),
  GUIDE("Guide TV", PmIcons.Guide),
  SEARCH("Recherche", PmIcons.Search),
  SETTINGS("Paramètres", PmIcons.Settings),
}

@Composable
fun HomeScreen(state: AppState) {
  var section by rememberSaveable { mutableStateOf(Section.HOME) }
  Row(Modifier.fillMaxSize().background(Pm.Bg)) {
    NavRail(section) { section = it }
    Box(Modifier.weight(1f).fillMaxHeight()) {
      when (section) {
        Section.HOME -> HomeSection(state)
        Section.LIVE -> LiveSection(state)
        Section.MOVIES -> MoviesSection(state)
        Section.SERIES -> SeriesSection(state)
        Section.GUIDE -> GuideSection(state)
        Section.SEARCH -> SearchSection(state)
        Section.SETTINGS -> SettingsSection(state)
      }
    }
  }
}

/** Barre de navigation à gauche ; le nom de la rubrique s'affiche au focus. */
@Composable
private fun NavRail(current: Section, onSelect: (Section) -> Unit) {
  // Compacte et défilante : les 7 rubriques tiennent sur TV comme sur petit écran
  Column(
      Modifier.width(88.dp).fillMaxHeight().background(Pm.Rail).verticalScroll(rememberScrollState()).padding(vertical = 14.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Logo(34.dp, Modifier.padding(bottom = 8.dp))
    Section.entries.forEach { s ->
      val selected = s == current
      TvBox(
          onClick = { onSelect(s) },
          modifier = Modifier.size(width = 72.dp, height = 54.dp),
          color = if (selected) Pm.Raised else Color.Transparent,
          focusScale = 1.08f,
      ) { focused ->
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
          Icon(s.icon, s.label, tint = if (selected) Pm.Red else if (focused) Pm.Text else Pm.Faint, modifier = Modifier.size(24.dp))
          if (focused || selected) {
            Text(s.label.substringBefore(' '), style = MaterialTheme.typography.labelMedium, color = Pm.Soft, maxLines = 1)
          }
        }
      }
    }
  }
}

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
  val movies = cat.movies.filterNot { kids && it.categoryId in adultIds }
  val series = cat.series.filterNot { kids && it.categoryId in adultIds }
  val channels = cat.channels.filterNot { kids && it.categoryId in adultIds }
  val hero = series.firstOrNull { !it.poster.isNullOrBlank() } ?: series.firstOrNull()

  LazyColumn(contentPadding = PaddingValues(start = 40.dp, top = 28.dp, bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(28.dp)) {
    if (hero != null) item {
      Box(
          Modifier.padding(end = 40.dp).fillMaxWidth().height(300.dp).clip(RoundedCornerShape(20.dp)).background(Pm.Surface)) {
        AsyncImage(hero.poster, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color(0xF20A0A0A), 0.6f to Color(0x800A0A0A), 1f to Color.Transparent)))
        Column(Modifier.align(Alignment.BottomStart).padding(40.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Text("À LA UNE · SÉRIE", style = MaterialTheme.typography.labelMedium, color = Pm.RedText)
          Text(hero.title, style = MaterialTheme.typography.displaySmall, maxLines = 1)
          Text(listOfNotNull(hero.year, hero.genre, hero.rating?.let { "★ $it" }).joinToString(" · "), color = Pm.Soft)
          Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PmButton("Voir la série", onClick = { state.go(Route.SeriesDetail(hero)) }, primary = true)
            PmButton(if ("series:${hero.id}" in favorites) "✓ Ma liste" else "+ Ma liste", onClick = {
              scope.launch { state.repo.store.toggleFavorite(profileId, "series:${hero.id}") }
            })
          }
        }
      }
    }

    val resume = progress.values.sortedByDescending { it.updatedAt }
    if (resume.isNotEmpty()) item {
      Column {
        SectionTitle("Continuer à regarder")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(end = 40.dp)) {
          items(resume, key = { it.key }) { r ->
            PosterCard(
                title = r.title,
                image = r.poster,
                subtitle = r.subtitle,
                progress = if (r.durationMs > 0) r.positionMs.toFloat() / r.durationMs else null,
                width = 240.dp,
                height = 135.dp,
                onClick = {
                  state.go(Route.Player(Playable(r.key, r.title, r.subtitle, r.url), r.positionMs, r.key, r.poster))
                },
            )
          }
        }
      }
    }

    val favMovies = movies.filter { "movie:${it.id}" in favorites }
    val favSeries = series.filter { "series:${it.id}" in favorites }
    if (favMovies.isNotEmpty() || favSeries.isNotEmpty()) item {
      Column {
        SectionTitle("Ma liste")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(end = 40.dp)) {
          items(favSeries) { s -> PosterCard(s.title, s.poster, { state.go(Route.SeriesDetail(s)) }) }
          items(favMovies) { m -> PosterCard(m.title, m.poster, { state.go(Route.MovieDetail(m)) }) }
        }
      }
    }

    if (channels.isNotEmpty()) item {
      Column {
        SectionTitle("Chaînes en direct")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(end = 40.dp)) {
          items(channels.take(30)) { c -> ChannelChip(c) { playChannel(state, c) } }
        }
      }
    }
    if (movies.isNotEmpty()) item {
      Column {
        SectionTitle("Films")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(end = 40.dp)) {
          items(movies.take(40)) { m -> PosterCard(m.title, m.poster, { state.go(Route.MovieDetail(m)) }, subtitle = m.year) }
        }
      }
    }
    if (series.isNotEmpty()) item {
      Column {
        SectionTitle("Séries")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(end = 40.dp)) {
          items(series.take(40)) { s -> PosterCard(s.title, s.poster, { state.go(Route.SeriesDetail(s)) }, subtitle = s.year) }
        }
      }
    }
  }
}

@Composable
fun ChannelChip(c: Channel, onClick: () -> Unit) {
  TvBox(onClick = onClick, modifier = Modifier.width(190.dp).height(70.dp)) {
    Row(Modifier.align(Alignment.CenterStart).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
      if (!c.logo.isNullOrBlank()) {
        AsyncImage(c.logo, null, Modifier.size(40.dp), contentScale = ContentScale.Fit)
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
          Playable("live:${c.id}", c.name, "En direct", src.liveUrl(c), isLive = true),
          startMs = 0,
          aspectKey = "live:${c.id}",
          poster = c.logo,
      ))
}
