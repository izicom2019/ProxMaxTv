package com.izicom.promax.data.remote

import com.izicom.promax.data.model.Category
import com.izicom.promax.data.model.Channel
import com.izicom.promax.data.model.EpgEntry
import com.izicom.promax.data.model.Episode
import com.izicom.promax.data.model.Movie
import com.izicom.promax.data.model.Series
import com.izicom.promax.data.model.SeriesDetails

/**
 * Tout ce que l'interface demande au serveur. Deux implémentations :
 * - [XtreamSource] : compte réel obtenu après activation par code ;
 * - [DemoSource]   : contenu libre de droits pour tester sans abonnement.
 */
interface CatalogSource {
  suspend fun liveCategories(): List<Category>
  suspend fun channels(categoryId: String? = null): List<Channel>
  suspend fun movieCategories(): List<Category>
  suspend fun movies(categoryId: String? = null): List<Movie>
  suspend fun seriesCategories(): List<Category>
  suspend fun series(categoryId: String? = null): List<Series>
  /** Page N d'une catégorie (défilement infini) ; par défaut tout arrive en page 1. */
  /** Recherche de films et séries ; par défaut dans ce qui est déjà chargé. */
  /** [movieTabs] / [seriesTabs] : onglets où chercher (null = tous, vide = aucun). */
  fun searchStream(keyword: String, movieTabs: Set<String>? = null, seriesTabs: Set<String>? = null): kotlinx.coroutines.flow.Flow<Pair<List<Movie>, List<Series>>> = kotlinx.coroutines.flow.emptyFlow()

  suspend fun moviesPage(categoryId: String, page: Int): List<Movie> = if (page == 1) movies(categoryId) else emptyList()
  suspend fun seriesPage(categoryId: String, page: Int): List<Series> = if (page == 1) series(categoryId) else emptyList()
  suspend fun seriesDetails(series: Series): SeriesDetails
  suspend fun shortEpg(channel: Channel, limit: Int = 8): List<EpgEntry>

  fun liveUrl(channel: Channel): String
  /** Fiche complète du film (résumé, lien de lecture). */
  suspend fun movieDetails(movie: Movie): Movie
  fun episodeUrl(episode: Episode): String
  /** Rattrapage (catch-up) : null si la chaîne ne le propose pas. */
  fun catchupUrl(channel: Channel, entry: EpgEntry): String?
}
