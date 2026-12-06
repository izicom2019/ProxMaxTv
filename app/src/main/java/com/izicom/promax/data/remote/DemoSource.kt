package com.izicom.promax.data.remote

import com.izicom.promax.data.model.Category
import com.izicom.promax.data.model.Channel
import com.izicom.promax.data.model.EpgEntry
import com.izicom.promax.data.model.Episode
import com.izicom.promax.data.model.Movie
import com.izicom.promax.data.model.Series
import com.izicom.promax.data.model.SeriesDetails

/**
 * Mode démo (code 0000000000000) : films libres de droits de la Blender Foundation
 * et flux de test publics. Sert à tester l'interface et le lecteur sur une box.
 */
class DemoSource : CatalogSource {

  private val films = listOf(
      Movie("bbb", "Big Buck Bunny", null, "anim", "2008", "7.5",
          "Un lapin géant se venge de trois rongeurs farceurs.", "mp4"),
      Movie("sintel", "Sintel", null, "anim", "2010", "7.4",
          "Une jeune femme part à la recherche de son dragon.", "mp4"),
      Movie("tos", "Tears of Steel", null, "sf", "2012", "6.4",
          "Des scientifiques tentent de sauver le monde à Amsterdam.", "mp4"),
      Movie("ed", "Elephants Dream", null, "anim", "2006", "6.6",
          "Deux personnages explorent une machine étrange.", "mp4"),
  )

  private val urls = mapOf(
      "bbb" to "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
      "sintel" to "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/Sintel.mp4",
      "tos" to "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4",
      "ed" to "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ElephantsDream.mp4",
  )

  private val chaines = listOf(
      Channel("hls1", 1, "Démo HLS", null, "demo"),
      Channel("hls2", 2, "Démo 4K", null, "demo"),
  )

  private val liveUrls = mapOf(
      "hls1" to "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8",
      "hls2" to "https://storage.googleapis.com/shaka-demo-assets/angel-one-hls/hls.m3u8",
  )

  private val serie = Series("demo", "Série démo (82 épisodes)", null, "demo", "2024", "8.0",
      "Une série de test avec beaucoup d'épisodes pour essayer la navigation rapide.", "Test")

  override suspend fun liveCategories() = listOf(Category("demo", "Démo"))
  override suspend fun channels(categoryId: String?) = chaines
  override suspend fun movieCategories() = listOf(Category("anim", "Animation"), Category("sf", "Science-fiction"))
  override suspend fun movies(categoryId: String?) = films.filter { categoryId == null || it.categoryId == categoryId }
  override suspend fun seriesCategories() = listOf(Category("demo", "Démo"))
  override suspend fun series(categoryId: String?) = listOf(serie)

  override suspend fun seriesDetails(series: Series): SeriesDetails {
    val ids = urls.keys.toList()
    val seasons = (1..2).associateWith { s ->
      val count = if (s == 1) 12 else 70
      (1..count).map { n -> Episode("${ids[(n + s) % ids.size]}#$s-$n", s, n, "Épisode $n", 10, null, "mp4") }
    }
    return SeriesDetails(series, seasons)
  }

  override suspend fun shortEpg(channel: Channel, limit: Int): List<EpgEntry> {
    val hour = 3_600_000L
    val start = System.currentTimeMillis() / hour * hour
    return (0 until limit).map { i ->
      EpgEntry("Programme ${i + 1}", "Programme de démonstration.", start + i * hour, start + (i + 1) * hour)
    }
  }

  override fun liveUrl(channel: Channel) = liveUrls.getValue(channel.id)
  override suspend fun movieDetails(movie: Movie) = movie.copy(url = urls.getValue(movie.id))
  override fun episodeUrl(episode: Episode) = urls.getValue(episode.id.substringBefore('#'))
  override fun catchupUrl(channel: Channel, entry: EpgEntry): String? = null
}
