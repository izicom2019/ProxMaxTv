package com.izicom.promax.data.remote

import android.util.Base64
import com.izicom.promax.data.model.Category
import com.izicom.promax.data.model.Channel
import com.izicom.promax.data.model.EpgEntry
import com.izicom.promax.data.model.Episode
import com.izicom.promax.data.model.Movie
import com.izicom.promax.data.model.Series
import com.izicom.promax.data.model.SeriesDetails
import com.izicom.promax.data.model.Session
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/**
 * Source "Xtream Codes" : l'API la plus répandue des panneaux IPTV.
 * Les identifiants (serveur, utilisateur, mot de passe) viennent de l'activation par code.
 */
class XtreamSource(private val s: Session) : CatalogSource {

  private val base = s.server.trimEnd('/')
  private val u = enc(s.username)
  private val p = enc(s.password)

  private fun api(action: String, extra: String = "") =
      "$base/player_api.php?username=$u&password=$p&action=$action$extra"

  private suspend fun array(url: String): List<JsonObject> =
      runCatching { Http.json.parseToJsonElement(Http.get(url)).jsonArray.mapNotNull { it as? JsonObject } }
          .getOrDefault(emptyList())

  private suspend fun categories(action: String) =
      array(api(action)).map { Category(it.str("category_id"), it.str("category_name")) }

  override suspend fun liveCategories() = categories("get_live_categories")
  override suspend fun movieCategories() = categories("get_vod_categories")
  override suspend fun seriesCategories() = categories("get_series_categories")

  override suspend fun channels(categoryId: String?): List<Channel> =
      array(api("get_live_streams", categoryId?.let { "&category_id=$it" } ?: "")).mapIndexed { i, o ->
        Channel(
            id = o.str("stream_id"),
            number = o.str("num").toIntOrNull() ?: (i + 1),
            name = o.str("name"),
            logo = o.strOrNull("stream_icon"),
            categoryId = o.str("category_id"),
            catchupDays = if (o.str("tv_archive") == "1") o.str("tv_archive_duration").toIntOrNull() ?: 0 else 0,
        )
      }

  override suspend fun movies(categoryId: String?): List<Movie> =
      array(api("get_vod_streams", categoryId?.let { "&category_id=$it" } ?: "")).map { o ->
        Movie(
            id = o.str("stream_id"),
            title = o.str("name"),
            poster = o.strOrNull("stream_icon"),
            categoryId = o.str("category_id"),
            year = o.strOrNull("year"),
            rating = o.strOrNull("rating"),
            extension = o.strOrNull("container_extension") ?: "mp4",
        )
      }

  override suspend fun series(categoryId: String?): List<Series> =
      array(api("get_series", categoryId?.let { "&category_id=$it" } ?: "")).map { o ->
        Series(
            id = o.str("series_id"),
            title = o.str("name"),
            poster = o.strOrNull("cover"),
            categoryId = o.str("category_id"),
            year = o.strOrNull("releaseDate")?.take(4) ?: o.strOrNull("year"),
            rating = o.strOrNull("rating"),
            plot = o.strOrNull("plot"),
            genre = o.strOrNull("genre"),
        )
      }

  override suspend fun seriesDetails(series: Series): SeriesDetails {
    val root =
        runCatching { Http.json.parseToJsonElement(Http.get(api("get_series_info", "&series_id=${series.id}"))).jsonObject }
            .getOrNull() ?: return SeriesDetails(series, emptyMap())
    val info = root["info"] as? JsonObject
    val full =
        series.copy(
            plot = info?.strOrNull("plot") ?: series.plot,
            genre = info?.strOrNull("genre") ?: series.genre,
            rating = info?.strOrNull("rating") ?: series.rating,
        )
    // "episodes" est un objet { "1": [...], "2": [...] } (parfois un tableau)
    val seasons = sortedMapOf<Int, List<Episode>>()
    when (val eps = root["episodes"]) {
      is JsonObject ->
          eps.forEach { (season, list) ->
            seasons[season.toIntOrNull() ?: 0] = (list as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.toEpisode() }
          }
      is JsonArray ->
          eps.flatMap { (it as? JsonArray).orEmpty() }.mapNotNull { (it as? JsonObject)?.toEpisode() }.groupBy { it.season }
              .forEach { (k, v) -> seasons[k] = v }
      else -> Unit
    }
    return SeriesDetails(full, seasons.mapValues { (_, v) -> v.sortedBy { it.number } })
  }

  private fun JsonObject.toEpisode(): Episode {
    val info = this["info"] as? JsonObject
    return Episode(
        id = str("id"),
        season = str("season").toIntOrNull() ?: 1,
        number = str("episode_num").toIntOrNull() ?: 0,
        title = strOrNull("title") ?: "Épisode ${str("episode_num")}",
        durationMin = info?.strOrNull("duration_secs")?.toIntOrNull()?.div(60),
        still = info?.strOrNull("movie_image"),
        extension = strOrNull("container_extension") ?: "mkv",
    )
  }

  override suspend fun shortEpg(channel: Channel, limit: Int): List<EpgEntry> {
    val root =
        runCatching {
              Http.json.parseToJsonElement(Http.get(api("get_short_epg", "&stream_id=${channel.id}&limit=$limit"))).jsonObject
            }
            .getOrNull() ?: return emptyList()
    return (root["epg_listings"] as? JsonArray).orEmpty().mapNotNull { e ->
      val o = e as? JsonObject ?: return@mapNotNull null
      val start = o.strOrNull("start_timestamp")?.toLongOrNull() ?: return@mapNotNull null
      val stop = o.strOrNull("stop_timestamp")?.toLongOrNull() ?: return@mapNotNull null
      EpgEntry(b64(o.str("title")), b64(o.str("description")), start * 1000, stop * 1000)
    }
  }

  override fun liveUrl(channel: Channel) = "$base/live/${s.username}/${s.password}/${channel.id}.ts"
  override suspend fun movieDetails(movie: Movie) =
      movie.copy(url = "$base/movie/${s.username}/${s.password}/${movie.id}.${movie.extension}")
  override fun episodeUrl(episode: Episode) =
      "$base/series/${s.username}/${s.password}/${episode.id}.${episode.extension}"

  override fun catchupUrl(channel: Channel, entry: EpgEntry): String? {
    if (channel.catchupDays <= 0) return null
    val fmt = SimpleDateFormat("yyyy-MM-dd:HH-mm", Locale.US).apply { timeZone = TimeZone.getDefault() }
    val minutes = ((entry.endMs - entry.startMs) / 60_000).coerceAtLeast(1)
    return "$base/timeshift/${s.username}/${s.password}/$minutes/${fmt.format(Date(entry.startMs))}/${channel.id}.ts"
  }

  private companion object {
    fun enc(v: String): String = URLEncoder.encode(v, "UTF-8")

    fun b64(v: String): String =
        runCatching { String(Base64.decode(v, Base64.DEFAULT), Charsets.UTF_8) }.getOrDefault(v)
  }
}

// --- petites aides pour lire un JSON Xtream (nombres parfois en texte, parfois null) ---
internal fun JsonObject.strOrNull(key: String): String? =
    when (val v: JsonElement? = this[key]) {
      null, is JsonNull -> null
      is JsonPrimitive -> v.content.takeIf { it.isNotBlank() && it != "null" }
      else -> null
    }

internal fun JsonObject.str(key: String): String = strOrNull(key).orEmpty()
