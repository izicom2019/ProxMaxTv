package com.izicom.promax.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.izicom.promax.data.model.Category
import com.izicom.promax.ui.AppState
import com.izicom.promax.ui.Route
import com.izicom.promax.ui.components.Chip
import com.izicom.promax.ui.components.PosterCard
import com.izicom.promax.ui.components.TvBox
import com.izicom.promax.ui.theme.Pm

/** Rangée de catégories ("Toutes" + celles du serveur, filtrées pour les profils enfants). */
@Composable
private fun CategoryRow(cats: List<Category>, selected: String?, onSelect: (String?) -> Unit) {
  LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(end = 40.dp)) {
    item { Chip("Toutes", selected == null, { onSelect(null) }) }
    items(cats, key = { it.id }) { c -> Chip(c.name, selected == c.id, { onSelect(c.id) }) }
  }
}

@Composable
fun LiveSection(state: AppState) {
  val kids = state.profile?.kids == true
  val cats = state.repo.visibleCategories(state.repo.catalog.liveCategories, kids)
  val allowed = cats.map { it.id }.toSet()
  var cat by rememberSaveable { mutableStateOf<String?>(null) }
  val channels = state.repo.catalog.channels.filter { (cat == null && (!kids || it.categoryId in allowed)) || it.categoryId == cat }

  Row(Modifier.fillMaxSize().padding(top = 28.dp)) {
    // Catégories en colonne à gauche
    LazyColumn(
        Modifier.width(260.dp).fillMaxHeight().padding(start = 32.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      item { CatLine("Toutes les chaînes", cat == null) { cat = null } }
      items(cats, key = { it.id }) { c -> CatLine(c.name, cat == c.id) { cat = c.id } }
    }
    // Chaînes
    LazyVerticalGrid(
        columns = GridCells.Adaptive(200.dp),
        modifier = Modifier.weight(1f).fillMaxHeight(),
        contentPadding = PaddingValues(start = 24.dp, end = 40.dp, bottom = 40.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      items(channels, key = { it.id }) { c -> ChannelChip(c) { playChannel(state, c) } }
    }
  }
}

@Composable
private fun CatLine(name: String, selected: Boolean, onClick: () -> Unit) {
  TvBox(onClick = onClick, modifier = Modifier.fillMaxWidth().height(46.dp), color = if (selected) Pm.Raised else Pm.Bg, focusScale = 1.02f) {
    Text(
        name,
        style = MaterialTheme.typography.titleMedium,
        color = if (selected) Pm.RedText else Pm.Text,
        maxLines = 1,
        modifier = Modifier.align(Alignment.CenterStart).padding(horizontal = 14.dp),
    )
  }
}

@Composable
fun MoviesSection(state: AppState) {
  val kids = state.profile?.kids == true
  val cats = state.repo.visibleCategories(state.repo.catalog.movieCategories, kids)
  val allowed = cats.map { it.id }.toSet()
  var cat by rememberSaveable { mutableStateOf<String?>(null) }
  val movies = state.repo.catalog.movies.filter { (cat == null && (!kids || it.categoryId in allowed)) || it.categoryId == cat }
  Column(Modifier.fillMaxSize().padding(start = 40.dp, top = 28.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
    Text("Films", style = MaterialTheme.typography.headlineMedium)
    CategoryRow(cats, cat) { cat = it }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(160.dp),
        contentPadding = PaddingValues(end = 40.dp, bottom = 40.dp, top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
      items(movies, key = { it.id }) { m -> PosterCard(m.title, m.poster, { state.go(Route.MovieDetail(m)) }, subtitle = m.year) }
    }
  }
}

@Composable
fun SeriesSection(state: AppState) {
  val kids = state.profile?.kids == true
  val cats = state.repo.visibleCategories(state.repo.catalog.seriesCategories, kids)
  val allowed = cats.map { it.id }.toSet()
  var cat by rememberSaveable { mutableStateOf<String?>(null) }
  val series = state.repo.catalog.series.filter { (cat == null && (!kids || it.categoryId in allowed)) || it.categoryId == cat }
  Column(Modifier.fillMaxSize().padding(start = 40.dp, top = 28.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
    Text("Séries", style = MaterialTheme.typography.headlineMedium)
    CategoryRow(cats, cat) { cat = it }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(160.dp),
        contentPadding = PaddingValues(end = 40.dp, bottom = 40.dp, top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
      items(series, key = { it.id }) { s -> PosterCard(s.title, s.poster, { state.go(Route.SeriesDetail(s)) }, subtitle = s.year) }
    }
  }
}
