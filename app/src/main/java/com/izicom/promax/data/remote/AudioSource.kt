package com.izicom.promax.data.remote

import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request

/** Élément audio : album, artiste/récitateur ou playlist. */
data class AudioItem(val id: String, val name: String, val sub: String?, val art: String?, val kind: AudioKind)

enum class AudioKind { ALBUM, ARTIST, PLAYLIST }

data class AudioTrack(val id: String, val title: String, val artist: String?, val url: String, val art: String?)

/**
 * Musique et Coran, comme l'app d'origine :
 * 1. GET /api/v3.0/promax/mp3Config (back-office ProMax) → musicHost, quranHost, userName, password
 * 2. Serveur audio (API Ampache) : json.server.php?action=handshake → jeton "auth"
 * 3. albums / artists / playlists, puis album_songs / artist_albums / playlist_songs
 */
object AudioSource {

  private data class Config(val music: String, val quran: String, val user: String, val pass: String)
  private data class Server(val base: String, val auth: String)

  private val lock = Mutex()
  private var config: Config? = null
  private val servers = mutableMapOf<Boolean, Server>()
  var lastError: String = ""
    private set

  private suspend fun config(): Config? {
    config?.let { return it }
    val r = ProMaxApi.get("/api/v3.0/promax/mp3Config")
    val root = (r as? ProMaxApi.Result.Ok)?.value as? JsonObject
    if (root == null) { lastError = (r as? ProMaxApi.Result.Error)?.message ?: "mp3Config vide"; return null }
    val o = (root["data"] as? JsonObject) ?: root
    val c = Config(o.str("musicHost"), o.str("quranHost"), o.str("userName"), o.str("password"))
    if (c.music.isBlank() && c.quran.isBlank()) { lastError = "mp3Config sans serveur : ${root.toString().take(200)}"; return null }
    config = c
    return c
  }

  private fun sha256(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

  /** Adresses candidates de json.server.php à partir de l'hôte fourni. */
  private fun bases(host: String): List<String> {
    val h = host.trim().substringBefore("json.server.php").let { if (it.endsWith("/")) it else "$it/" }
    return if (h.trimEnd('/').endsWith("server")) listOf(h) else listOf(h + "server/")
  }

  private suspend fun fetch(url: String): JsonElement? = withContext(Dispatchers.IO) {
    runCatching {
      Http.client.newCall(Request.Builder().url(url).build()).execute().use { r -> Http.json.parseToJsonElement(r.body.string()) }
    }.getOrNull()
  }

  private suspend fun server(quran: Boolean, force: Boolean = false): Server? = lock.withLock {
    if (!force) servers[quran]?.let { return@withLock it }
    handshake(quran)?.let { return@withLock it }
    // Comme l'app d'origine : si la poignée de main est refusée, on interroge quand même le serveur.
    // Il répond aux requêtes sans jeton valide (c'est ainsi que l'original affiche la musique).
    val c = config() ?: return@withLock null
    val host = if (quran) c.quran.ifBlank { c.music } else c.music.ifBlank { c.quran }
    Server(bases(host).first(), "").also { servers[quran] = it }
  }

  private suspend fun handshake(quran: Boolean): Server? {
    val c = config() ?: return null
    val host = if (quran) c.quran.ifBlank { c.music } else c.music.ifBlank { c.quran }
    for (base in bases(host)) {
      val ts = System.currentTimeMillis() / 1000
      val auth = sha256("$ts" + sha256(c.pass))
      val url = "${base}json.server.php?action=handshake&user=${enc(c.user)}&auth=$auth&timestamp=$ts&version=350001"
      val o = fetch(url) as? JsonObject ?: continue
      val token = o.str("auth")
      if (token.isNotBlank()) return Server(base, token).also { servers[quran] = it }
      lastError = "Connexion audio refusée (${base}, utilisateur « ${c.user} », mot de passe ${c.pass.length} car. ${c.pass.take(1)}…${c.pass.takeLast(1)}) : ${o.toString().take(160)}"
    }
    if (lastError.isBlank()) lastError = "Serveur audio injoignable ($host)"
    return null
  }

  private fun enc(s: String) = java.net.URLEncoder.encode(s, "UTF-8")

  /** Appel d'une action ; renouvelle le jeton une fois s'il a expiré. */
  private suspend fun action(quran: Boolean, query: String): JsonElement? {
    repeat(2) { attempt ->
      val s = server(quran, force = attempt == 1) ?: return null
      val url = "${s.base}json.server.php?action=$query&auth=${s.auth}"
      val v = fetch(url)
      val err = (v as? JsonObject)?.get("error")
      if (v != null && err == null) return v
      lastError = (lastError.takeIf { it.isNotBlank() }?.let { "$it\n" } ?: "") + "Requête $query : " + (v?.toString()?.take(200) ?: "pas de réponse")
      if (s.auth.isBlank()) {
        // Dernier essai : le mot de passe fourni peut être une clé d'API Ampache
        val key = config?.pass.orEmpty()
        if (key.isNotBlank()) {
          val v2 = fetch("${s.base}json.server.php?action=$query&auth=${enc(key)}")
          if (v2 != null && (v2 as? JsonObject)?.get("error") == null) { servers[quran] = s.copy(auth = key); return v2 }
        }
        return null
      }
    }
    return null
  }

  /** Liste sous une clé ("album", "song"…) ; accepte {"album":[…]}, {"album":{…}} ou une liste directe. */
  private fun list(v: JsonElement?, key: String): List<JsonObject> = when (v) {
    is JsonArray -> v.mapNotNull { it as? JsonObject }
    is JsonObject -> when (val x = v[key] ?: v[key + "s"]) {
      is JsonArray -> x.mapNotNull { it as? JsonObject }
      is JsonObject -> listOf(x)
      else -> emptyList()
    }
    else -> emptyList()
  }

  private fun JsonObject.nameOf(key: String): String? = (this[key] as? JsonObject)?.strOrNull("name") ?: strOrNull(key)

  suspend fun items(quran: Boolean, kind: AudioKind, offset: Int = 0): List<AudioItem> {
    val (q, key) = when (kind) {
      AudioKind.ALBUM -> "albums&limit=60&offset=$offset" to "album"
      AudioKind.ARTIST -> "artists&limit=60&offset=$offset" to "artist"
      AudioKind.PLAYLIST -> "playlists&hide_search=1&limit=60&offset=$offset" to "playlist"
    }
    return list(action(quran, q), key).map { o ->
      AudioItem(
          id = o.str("id"),
          name = o.str("name").ifBlank { o.str("title") },
          sub = when (kind) {
            AudioKind.ALBUM -> o.nameOf("artist") ?: o.nameOf("albumartist")
            AudioKind.ARTIST -> o.strOrNull("albumcount")?.let { "$it albums" }
            AudioKind.PLAYLIST -> o.strOrNull("items")?.let { "$it titres" }
          },
          art = o.strOrNull("art"),
          kind = kind,
      )
    }
  }

  /** Albums d'un artiste / récitateur. */
  suspend fun artistAlbums(quran: Boolean, artistId: String): List<AudioItem> =
      list(action(quran, "artist_albums&filter=$artistId"), "album").map { o ->
        AudioItem(o.str("id"), o.str("name"), o.nameOf("artist"), o.strOrNull("art"), AudioKind.ALBUM)
      }

  suspend fun tracks(quran: Boolean, item: AudioItem): List<AudioTrack> {
    val q = when (item.kind) {
      AudioKind.ALBUM -> "album_songs&filter=${item.id}"
      AudioKind.PLAYLIST -> "playlist_songs&filter=${item.id}"
      AudioKind.ARTIST -> "artist_songs&filter=${item.id}"
    }
    return list(action(quran, q), "song").mapNotNull { o ->
      val url = o.strOrNull("url")?.takeIf { it.toHttpUrlOrNull() != null } ?: return@mapNotNull null
      AudioTrack(o.str("id"), o.str("title").ifBlank { o.str("name") }, o.nameOf("artist"), url, o.strOrNull("art") ?: item.art)
    }
  }
}
