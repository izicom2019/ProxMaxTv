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
   * Bande-annonce en français : recherche « titre année bande annonce VF » sur YouTube
   * et prend la première vidéo. null si rien trouvé (on garde alors celle du serveur).
   */
  suspend fun frenchId(title: String, year: String?): String? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
    runCatching {
      val q = java.net.URLEncoder.encode("$title ${year.orEmpty()} bande annonce VF".trim(), "UTF-8")
      val req = okhttp3.Request.Builder()
          .url("https://www.youtube.com/results?search_query=$q&hl=fr&gl=FR")
          .header("Accept-Language", "fr-FR,fr;q=0.9")
          .header("Cookie", "CONSENT=YES+cb; SOCS=CAI") // évite la page de consentement européenne
          .build()
      val html = Http.client.newCall(req).execute().use { it.body.string() }
      Regex("\"videoId\":\"([A-Za-z0-9_-]{11})\"").find(html)?.groupValues?.get(1)
    }.getOrNull()
  }
}
