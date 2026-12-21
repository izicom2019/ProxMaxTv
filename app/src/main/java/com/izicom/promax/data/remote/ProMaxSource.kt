package com.izicom.promax.data.remote

import com.izicom.promax.data.model.Category
import com.izicom.promax.data.model.Channel
import com.izicom.promax.data.model.EpgEntry
import com.izicom.promax.data.model.Episode
import com.izicom.promax.data.model.Movie
import com.izicom.promax.data.model.Series
import com.izicom.promax.data.model.SeriesDetails
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Catalogue du back-office ProMax, lu exactement comme l'app d'origine :
 * - TV : POST /api/v3.0/promax/liveTv → catégories avec leurs chaînes et l'URL de chaque flux
 * - VOD : POST /api/v3.0/promax/vod → langues → onglets (tab_route) ; puis
 *         GET /api/v3.0/promax/vod/{tab}?page=N (liste paginée) et GET /api/v3.0/promax/vod/{tab}/info?id=…
 * - Guide : POST /api/v3.0/plus/live/epg → programme en cours / suivant
 */
class ProMaxSource : CatalogSource {

  private data class Tab(val route: String, val name: String, val serie: Boolean)

  private val tabsLock = Mutex()
  private var tabs: List<Tab>? = null
  private var liveCache: Pair<List<Category>, List<Channel>>? = null

  /** Nombre de pages lues par onglet au chargement (le reste via la recherche du serveur). */
  private val pagesPerTab = 2

  // ---------------------------------------------------------------- TV en direct

  private suspend fun live(): Pair<List<Category>, List<Channel>> {
    liveCache?.let { return it }
    val r = ProMaxApi.postJson("/api/v3.0/promax/liveTv")
    val data = ((r as? ProMaxApi.Result.Ok)?.value as? JsonObject)?.get("data") as? JsonArray ?: return emptyList<Category>() to emptyList()
    val cats = mutableListOf<Category>()
    val chans = mutableListOf<Channel>()
    var n = 0
    data.mapNotNull { it as? JsonObject }.forEach { g ->
      val gid = g.str("group_id")
      // Catégorie protégée par code (adultes) : on la nomme pour que le contrôle parental la masque
      val secure = g.str("secure") == "true"
      cats += Category(gid, if (secure) "${g.str("group_name")} (18+)" else g.str("group_name"))
      (g["channels"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.forEach { c ->
        n++
        chans += Channel(
            id = c.str("id"),
            number = n,
            name = c.str("channel_name"),
            logo = c.strOrNull("channel_image"),
            categoryId = gid,
            catchupDays = if (c.str("have_timeshift") == "true") 3 else 0,
            url = c.strOrNull("channel_url"),
            tsUser = c.strOrNull("username"),
            tsPass = c.strOrNull("password"),
        )
      }
    }
    return (cats to chans).also { liveCache = it }
  }

  override suspend fun liveCategories() = live().first
  override suspend fun channels(categoryId: String?) = live().second.filter { categoryId == null || it.categoryId == categoryId }
  override fun liveUrl(channel: Channel) = channel.url.orEmpty()

  override suspend fun shortEpg(channel: Channel, limit: Int): List<EpgEntry> {
    val body = buildJsonObject {
      put("channel_id", channel.id)
      put("channel_name", channel.name)
    }
    val o = (ProMaxApi.postJson("/api/v3.0/plus/live/epg", body, auth = false) as? ProMaxApi.Result.Ok)?.value as? JsonObject ?: return emptyList()
    return listOfNotNull(program(o["chanel_Program_Now"]), program(o["chanel_Program_Next"]))
  }

  private fun program(e: JsonElement?): EpgEntry? {
    val o = e as? JsonObject ?: return null
    val start = parseDate(o.strOrNull("program_Start")) ?: return null
    val stop = parseDate(o.strOrNull("program_Stop")) ?: return null
    return EpgEntry(o.str("program_Name"), o.str("program_Descriptio"), start, stop)
  }

  private fun parseDate(s: String?): Long? =
      s?.let { runCatching { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).parse(it)?.time }.getOrNull() }

  /** Même format d'URL que le rattrapage de l'app d'origine. */
  override fun catchupUrl(channel: Channel, entry: EpgEntry): String? {
    if (channel.catchupDays <= 0 || channel.tsUser == null || channel.tsPass == null) return null
    val start = Date(entry.startMs)
    val minutes = TimeUnit.MINUTES.convert(kotlin.math.abs(entry.startMs - System.currentTimeMillis()), TimeUnit.MILLISECONDS)
    val fmt = SimpleDateFormat("yy-MM-dd:HH-mm", Locale.US)
    return "http://167.86.103.7:9000/timeshift/${channel.tsUser}/${channel.tsPass}/${channel.id}/${fmt.format(start)}/$minutes"
  }

  // ---------------------------------------------------------------- VOD

  private suspend fun tabs(): List<Tab> =
      tabsLock.withLock {
        tabs?.let { return@withLock it }
        val r = ProMaxApi.postJson("/api/v3.0/promax/vod")
        val data = ((r as? ProMaxApi.Result.Ok)?.value as? JsonObject)?.get("data") as? JsonArray ?: return@withLock emptyList()
        val list = data.mapNotNull { it as? JsonObject }.flatMap { lang ->
          val serie = lang["type"].toString().contains("serie", ignoreCase = true)
          val langName = lang.str("language_name")
          (lang["language_data"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.mapNotNull { t ->
            val route = t.strOrNull("tab_route") ?: return@mapNotNull null
            Tab(route, listOf(langName, t.str("tab_name")).filter { it.isNotBlank() }.joinToString(" · "), serie)
          }
        }
        tabs = list
        list
      }

  private val gate = Semaphore(6)
  private val searchGate = Semaphore(8)
  private val pageCache = java.util.concurrent.ConcurrentHashMap<String, List<JsonObject>>()
  var lastRaw: String = "" // dernière réponse brute (écran Diagnostic)
    private set

  private fun pageUrl(route: String, p: Int): String {
    val r = route.trim('/')
    return "/api/v3.0/promax/vod/$r" + (if ('?' in r) "&" else "?") + "page=$p"
  }

  /** Une page d'un onglet ; accepte {"data":[…]} ou {"data":{"data":[…]}} ou une liste directe. */
  private suspend fun page(route: String, p: Int): List<JsonObject> {
    pageCache["$route#$p"]?.let { return it }
    // Le serveur refuse les rafales : 6 requêtes à la fois maximum, et 2 nouvelles tentatives si besoin.
    var r: ProMaxApi.Result<JsonElement> = ProMaxApi.Result.Error("")
    for (attempt in 0..2) {
      r = gate.withPermit { ProMaxApi.get(pageUrl(route, p)) }
      if (r is ProMaxApi.Result.Ok) break
      delay(700L * (attempt + 1))
    }
    val v = (r as? ProMaxApi.Result.Ok)?.value
    if (p == 1) lastRaw = (v?.toString() ?: (r as? ProMaxApi.Result.Error)?.message.orEmpty()).take(600)
    val arr = when (v) {
      is JsonArray -> v
      is JsonObject -> (v["data"] as? JsonArray) ?: ((v["data"] as? JsonObject)?.get("data") as? JsonArray)
      else -> null
    }
    return arr.orEmpty().mapNotNull { it as? JsonObject }.also { if (it.isNotEmpty()) pageCache["$route#$p"] = it }
  }

  /** Lit les [pagesPerTab] premières pages d'un onglet. */
  private suspend fun pages(route: String, n: Int = pagesPerTab): List<JsonObject> = coroutineScope {
    (1..n).map { p -> async { page(route, p) } }.awaitAll().flatten()
  }

  /** Série ou film ? D'après le contenu de la 1re page (champ id_serie), sinon d'après le type annoncé. */
  private suspend fun isSerieTab(t: Tab): Boolean {
    // La route suffit (movie/FR, serie/FR…) : aucune requête au démarrage
    val head = t.route.trim('/').substringBefore('/').lowercase()
    if (head.startsWith("serie")) return true
    if (head.startsWith("movie") || head.startsWith("film")) return false
    val first = page(t.route, 1).firstOrNull() ?: return t.serie
    return first.containsKey("id_serie") || (first.containsKey("lastSeason") && !first.containsKey("id_movie"))
  }

  private suspend fun tabsOf(serie: Boolean): List<Tab> = coroutineScope {
    tabs().map { t -> async { t to isSerieTab(t) } }.awaitAll().filter { it.second == serie }.map { it.first }
  }

  override suspend fun movieCategories() = tabsOf(false).map { Category(it.route, it.name) }
  override suspend fun seriesCategories() = tabsOf(true).map { Category(it.route, it.name) }

  /** Résumé lisible pour l'écran Diagnostic des Paramètres. */
  suspend fun diagnostic(): String {
    val t = tabs()
    val live = live()
    val sb = StringBuilder()
    sb.appendLine("TV : ${live.first.size} catégories, ${live.second.size} chaînes")
    sb.appendLine("VOD : ${t.size} onglets")
    t.take(8).forEach { sb.appendLine(" - ${it.name}  [${it.route}]  type=${if (it.serie) "Serie" else "Movie"}  série?=${isSerieTab(it)}  éléments p1=${page(it.route, 1).size}") }
    sb.appendLine("Réponse brute p1 : $lastRaw")
    return sb.toString()
  }

  override suspend fun movies(categoryId: String?): List<Movie> = coroutineScope {
    val routes = if (categoryId != null) listOf(categoryId) else tabsOf(false).take(2).map { it.route }
    routes.map { route ->
      async {
        pages(route, if (categoryId != null) pagesPerTab else 1).filterNot { it.containsKey("id_serie") }.map { o ->
          Movie(
              id = o.strOrNull("id") ?: o.str("id_movie"),
              title = o.str("name"),
              poster = o.strOrNull("image"),
              categoryId = route,
              year = o.strOrNull("year"),
              rating = o.strOrNull("rate"),
              variant = route,
          )
        }
      }
    }.awaitAll().flatten().distinctBy { it.categoryId + it.id }
  }

  override suspend fun series(categoryId: String?): List<Series> = coroutineScope {
    val routes = if (categoryId != null) listOf(categoryId) else tabsOf(true).take(2).map { it.route }
    routes.map { route ->
      async {
        pages(route, if (categoryId != null) pagesPerTab else 1).map { o ->
          Series(
              id = o.strOrNull("id_serie") ?: o.strOrNull("id") ?: o.str("name"),
              title = o.str("name"),
              poster = o.strOrNull("image"),
              categoryId = route,
              year = o.strOrNull("year"),
              rating = o.strOrNull("rating"),
              plot = o.strOrNull("description"),
              variant = route,
          )
        }
      }
    }.awaitAll().flatten().distinctBy { it.categoryId + it.id }
  }

  /**
   * Recherche serveur (paramètre « keyword », comme l'app d'origine) dans toutes les catégories
   * de films et de séries, en parallèle (6 requêtes à la fois).
   */
  override fun searchStream(keyword: String, movieTabs: Set<String>?, seriesTabs: Set<String>?): kotlinx.coroutines.flow.Flow<Pair<List<Movie>, List<Series>>> = kotlinx.coroutines.flow.channelFlow {
    val kw = java.net.URLEncoder.encode(keyword, "UTF-8")
    suspend fun fetch(route: String): List<JsonObject> {
      // Réponse lente abandonnée au bout de 6 s (n'empêche pas les autres catégories d'arriver)
      val r = kotlinx.coroutines.withTimeoutOrNull(6_000) { searchGate.withPermit { ProMaxApi.get(pageUrl(route, 1) + "&keyword=$kw") } }
      val v = (r as? ProMaxApi.Result.Ok)?.value ?: return emptyList()
      val data = (v as? JsonObject)?.get("data")
      val arr = (data as? JsonArray) ?: ((data as? JsonObject)?.get("data") as? JsonArray) ?: (v as? JsonArray)
      return arr.orEmpty().mapNotNull { it as? JsonObject }
    }
    // Chaque catégorie envoie ses résultats dès qu'elle répond (affichage progressif)
    tabsOf(false).filter { movieTabs == null || it.route in movieTabs }.forEach { t ->
      launch {
        val list = runCatching { fetch(t.route) }.getOrDefault(emptyList())
        val m = list.filterNot { it.containsKey("id_serie") }.map { o ->
          Movie(id = o.strOrNull("id") ?: o.str("id_movie"), title = o.str("name"), poster = o.strOrNull("image"),
              categoryId = t.route, year = o.strOrNull("year"), rating = o.strOrNull("rate"), variant = t.route)
        }
        if (m.isNotEmpty()) send(m to emptyList())
      }
    }
    tabsOf(true).filter { seriesTabs == null || it.route in seriesTabs }.forEach { t ->
      launch {
        val list = runCatching { fetch(t.route) }.getOrDefault(emptyList())
        val se = list.map { o ->
          Series(id = o.strOrNull("id_serie") ?: o.strOrNull("id") ?: o.str("name"), title = o.str("name"), poster = o.strOrNull("image"),
              categoryId = t.route, year = o.strOrNull("year"), rating = o.strOrNull("rating"), plot = o.strOrNull("description"), variant = t.route)
        }
        if (se.isNotEmpty()) send(emptyList<Movie>() to se)
      }
    }
  }

  /** Une page de plus (défilement infini). */
  override suspend fun moviesPage(categoryId: String, page: Int): List<Movie> =
      page(categoryId, page).filterNot { it.containsKey("id_serie") }.map { o ->
        Movie(id = o.strOrNull("id") ?: o.str("id_movie"), title = o.str("name"), poster = o.strOrNull("image"),
            categoryId = categoryId, year = o.strOrNull("year"), rating = o.strOrNull("rate"), variant = categoryId)
      }

  override suspend fun seriesPage(categoryId: String, page: Int): List<Series> =
      page(categoryId, page).map { o ->
        Series(id = o.strOrNull("id_serie") ?: o.strOrNull("id") ?: o.str("name"), title = o.str("name"), poster = o.strOrNull("image"),
            categoryId = categoryId, year = o.strOrNull("year"), rating = o.strOrNull("rating"), plot = o.strOrNull("description"), variant = categoryId)
      }

  override suspend fun movieDetails(movie: Movie): Movie {
    val route = movie.variant ?: movie.categoryId
    val o = (ProMaxApi.get("/api/v3.0/promax/vod/$route/info?id=${movie.id}") as? ProMaxApi.Result.Ok)?.value as? JsonObject ?: return movie
    return movie.copy(
        plot = o.strOrNull("description") ?: movie.plot,
        rating = o.strOrNull("rating") ?: movie.rating,
        year = o.strOrNull("year") ?: movie.year,
        trailer = o.strOrNull("trailler"),
        backdrop = o.strOrNull("background_image"),
        poster = movie.poster ?: o.strOrNull("image"),
        url = o.strOrNull("url"),
    )
  }

  override suspend fun seriesDetails(series: Series): SeriesDetails {
    val route = series.variant ?: series.categoryId
    val o = (ProMaxApi.get("/api/v3.0/promax/vod/$route/info?id=${series.id}") as? ProMaxApi.Result.Ok)?.value as? JsonObject
        ?: return SeriesDetails(series, emptyMap())
    val genres = (o["category"] as? JsonArray).orEmpty().mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.content }
    val full = series.copy(plot = o.strOrNull("description") ?: series.plot, genre = genres.take(2).joinToString(", ").ifBlank { series.genre },
        backdrop = o.strOrNull("background_image") ?: o.strOrNull("backdrop"))
    val seasons = sortedMapOf<Int, List<Episode>>()
    (o["saisons"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.forEachIndexed { si, s ->
      val sn = parseNum(s.str("season"), SEASON_RX) ?: (si + 1)
      seasons[sn] = (s["episodes"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.mapIndexed { ei, e ->
        // « EP01S02 », « S02E01 », « Episode 1 », « 1 »… (avant : tous les chiffres collés → 0102 = épisode 102)
        val en = parseNum(e.str("episode"), EPISODE_RX) ?: parseNum(e.strOrNull("name").orEmpty(), EPISODE_RX, plain = false) ?: (ei + 1)
        Episode(
            id = "${series.id}-$sn-$en",
            season = sn,
            number = en,
            title = e.strOrNull("name") ?: "Épisode $en",
            url = e.strOrNull("url"),
            plot = e.strOrNull("description"),
        )
      }.withIndex().sortedWith(compareBy({ it.value.number }, { it.index })).map { it.value }
    }
    return SeriesDetails(full, seasons)
  }

  override fun episodeUrl(episode: Episode) = episode.url.orEmpty()
}


private val EPISODE_RX = Regex("""(?i)(?<![a-zà-ÿ])(?:[ÉE]pisode|EP\.?|E)\s*0*(\d{1,4})""")
private val SEASON_RX = Regex("""(?i)(?<![a-zà-ÿ])(?:Saison|Season|S)\s*0*(\d{1,3})""")

/**
 * Numéro de saison / d'épisode lu dans un texte du serveur : d'abord le motif (E01, EP01, Épisode 1 / S02, Saison 2),
 * sinon un nombre seul (« 3 », « 03 »). Jamais tous les chiffres collés ensemble.
 */
internal fun parseNum(s: String, rx: Regex, plain: Boolean = true): Int? {
  if (s.isBlank()) return null
  rx.find(s)?.let { return it.groupValues[1].toIntOrNull() }
  if (!plain) return null
  return Regex("""^\D*(\d{1,4})\D*$""").find(s.trim())?.groupValues?.get(1)?.toIntOrNull()
}
