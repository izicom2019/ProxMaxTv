package com.izicom.promax.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.Request

/** Une radio en direct (annuaire libre Radio Browser). */
data class Station(val id: String, val name: String, val url: String, val logo: String?, val tags: String, val country: String, val bitrate: Int)

/**
 * Radios en direct via Radio Browser (annuaire libre et gratuit, radio-browser.info) :
 * toujours à jour puisque c'est du direct. Les stations les plus écoutées d'abord, flux cassés exclus.
 */
object RadioSource {
  private val servers = listOf("de1", "de2", "fi1", "nl1", "at1").map { "https://$it.api.radio-browser.info" }
  private val cache = mutableMapOf<String, List<Station>>()

  /** [country] code pays (FR, TN…) ou null = monde ; [tag] genre (rap, rnb…) ou null = tout. */
  suspend fun stations(country: String?, tag: String?): List<Station> {
    val key = "$country|$tag"
    cache[key]?.let { return it }
    val q = buildString {
      append("/json/stations/search?hidebroken=true&order=clickcount&reverse=true&limit=150")
      if (country != null) append("&countrycode=").append(country)
      if (tag != null) append("&tag=").append(java.net.URLEncoder.encode(tag, "UTF-8"))
    }
    var last: Exception? = null
    for (s in servers) {
      try {
        val body = withContext(Dispatchers.IO) {
          Http.client.newCall(Request.Builder().url(s + q).header("User-Agent", "ProMaxTV/2 (Android TV)").build()).execute().use {
            if (!it.isSuccessful) error("HTTP ${it.code}")
            it.body.string()
          }
        }
        val list = (Http.json.parseToJsonElement(body) as? JsonArray).orEmpty().mapNotNull { e ->
          val o = e as? JsonObject ?: return@mapNotNull null
          fun str(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
          val url = str("url_resolved").ifBlank { str("url") }
          val codec = str("codec").uppercase()
          // Formats que le lecteur sait lire
          if (url.isBlank() || (codec.isNotBlank() && codec !in setOf("MP3", "AAC", "AAC+", "OGG", "UNKNOWN", "HLS"))) return@mapNotNull null
          Station(
              id = str("stationuuid"), name = str("name").ifBlank { "Radio" }, url = url,
              logo = str("favicon").takeIf { it.startsWith("http") },
              tags = str("tags").split(',').map { it.trim() }.filter { it.isNotBlank() }.take(3).joinToString(" · "),
              country = str("countrycode"), bitrate = str("bitrate").toIntOrNull() ?: 0,
          )
        }.distinctBy { it.name.lowercase() }
        cache[key] = list
        return list
      } catch (e: Exception) { last = e }
    }
    throw last ?: IllegalStateException("Radios indisponibles")
  }
}
