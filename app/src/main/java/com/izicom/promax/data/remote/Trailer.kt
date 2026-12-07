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
   * Liste ordonnée de vidéos YouTube à essayer, pour toujours afficher une bande-annonce :
   * 1) françaises (VF), 2) celle du serveur, 3) anglaises, 4) toute vidéo trouvée.
   * Le lecteur passe à la suivante si une vidéo refuse d'être lue hors de YouTube.
   */
  suspend fun candidates(title: String, year: String?, serverRaw: String?): List<String> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
    val y = year?.take(4).orEmpty()
    fun q(s: String) = s.replace(Regex("\\s+"), " ").trim()
    val out = LinkedHashSet<String>()
    out += searchAll(q("$title $y bande annonce VF")).take(3)
    if (out.isEmpty()) out += searchAll(q("$title bande annonce")).take(3)
    youtubeId(serverRaw)?.let { out += it }
    out += searchAll(q("$title $y official trailer")).take(3)
    if (out.isEmpty()) out += searchAll(q("$title trailer")).take(3)
    out.toList()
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
