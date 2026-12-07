package com.izicom.promax.data.remote

import kotlinx.serialization.json.JsonObject

/**
 * Bandes-annonces. Dans l'app d'origine certaines ne marchaient pas :
 * le champ "trailler" contient parfois l'ID YouTube, parfois une URL complète,
 * et la résolution par le serveur (/trailler?ytbid=) échoue sur certaines vidéos.
 * Ici : on extrait toujours l'ID, on demande l'URL directe au serveur,
 * et si ça échoue on ouvre la vidéo dans l'app YouTube de la box.
 */
object Trailer {

  /** ID YouTube depuis un ID nu, youtu.be/…, watch?v=…, embed/…, shorts/… */
  fun youtubeId(raw: String?): String? {
    val s = raw?.trim().orEmpty()
    if (s.isBlank()) return null
    Regex("""(?:v=|youtu\.be/|embed/|shorts/|/v/)([A-Za-z0-9_-]{11})""").find(s)?.let { return it.groupValues[1] }
    return s.takeIf { Regex("""[A-Za-z0-9_-]{11}""").matches(it) }
  }

  /** URL directe lisible par le lecteur, ou null. */
  suspend fun directUrl(raw: String?): String? {
    val id = youtubeId(raw)
    // Lien direct vers un fichier vidéo : rien à résoudre
    if (id == null) return raw?.takeIf { it.startsWith("http") && !it.contains("youtu") }
    val r = ProMaxApi.get("/api/v3.0/plus/vod/movie/EN/trailler?ytbid=$id")
    val o = (r as? ProMaxApi.Result.Ok)?.value as? JsonObject ?: return null
    val url = ((o["data"] as? JsonObject) ?: o).strOrNull("url")?.takeIf { it.startsWith("http") } ?: return null
    // Les liens googlevideo renvoyés par le serveur expirent ou sont refusés (403) : on vérifie avant de lancer
    return url.takeIf { reachable(it) }
  }

  private suspend fun reachable(url: String): Boolean = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
    runCatching {
      Http.client.newCall(okhttp3.Request.Builder().url(url).header("Range", "bytes=0-1").build()).execute().use { it.isSuccessful }
    }.getOrDefault(false)
  }

  /**
   * Vidéos à essayer en premier, le plus vite possible :
   * celle du serveur (aucune requête), sinon UNE recherche « titre année trailer ».
   */
  suspend fun quickIds(title: String, year: String?, serverRaw: String?): List<String> {
    youtubeId(serverRaw)?.let { return listOf(it) }
    return more(title, year, emptySet())
  }

  /** Recherche de secours (vidéo bloquée) : une requête, en excluant celles déjà essayées. */
  suspend fun more(title: String, year: String?, tried: Set<String>): List<String> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
    val q = "$title ${year?.take(4).orEmpty()} trailer".replace(Regex("\\s+"), " ").trim()
    searchAll(q).filter { it !in tried }.take(5)
  }

  private val ID = Regex("""(?:"videoId":"|/watch\?v=|\\u0026v=)([A-Za-z0-9_-]{11})""")

  private fun searchAll(q: String): List<String> {
    for (host in listOf("https://www.youtube.com", "https://m.youtube.com")) {
      val ids = search(host, q)
      if (ids.isNotEmpty()) return ids
    }
    return emptyList()
  }

  private fun search(host: String, q: String): List<String> = runCatching {
    val req = okhttp3.Request.Builder()
        .url("$host/results?search_query=${java.net.URLEncoder.encode(q, "UTF-8")}&hl=fr&gl=FR&persist_hl=1")
        // Navigateur de bureau : YouTube renvoie alors la page de résultats complète
        .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36")
        .header("Accept-Language", "fr-FR,fr;q=0.9")
        // Consentement cookies déjà donné (sinon page « Avant d'accéder à YouTube » en Europe)
        .header("Cookie", "CONSENT=YES+cb.20240101-00-p0.fr+FX+000; SOCS=CAESEwgDEgk0ODE3Nzk3MjQaAmZyIAEaBgiA_LyaBg")
        .build()
    Http.client.newCall(req).execute().use { r ->
      if (!r.isSuccessful) emptyList() else ID.findAll(r.body.string()).map { it.groupValues[1] }.distinct().take(6).toList()
    }
  }.getOrDefault(emptyList())
}
