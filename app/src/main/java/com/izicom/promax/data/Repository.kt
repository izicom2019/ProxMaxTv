package com.izicom.promax.data

import com.izicom.promax.data.remote.Http
import kotlinx.coroutines.launch
import android.annotation.SuppressLint
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.content.Context
import android.provider.Settings
import com.izicom.promax.data.local.LocalStore
import com.izicom.promax.data.model.Category
import com.izicom.promax.data.model.Channel
import com.izicom.promax.data.model.Movie
import com.izicom.promax.data.model.Series
import com.izicom.promax.data.model.Session
import com.izicom.promax.data.remote.ActivationApi
import com.izicom.promax.data.remote.CatalogSource
import com.izicom.promax.data.remote.DemoSource
import com.izicom.promax.data.remote.ProMaxApi
import com.izicom.promax.data.remote.ProMaxSource
import com.izicom.promax.data.remote.XtreamSource
import java.io.File
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.coroutineScope

/** Catalogue complet chargé au démarrage (gardé en mémoire, et sur la box pour un démarrage immédiat). */
@kotlinx.serialization.Serializable
data class Catalog(
    val liveCategories: List<Category> = emptyList(),
    val channels: List<Channel> = emptyList(),
    val movieCategories: List<Category> = emptyList(),
    val movies: List<Movie> = emptyList(),
    val seriesCategories: List<Category> = emptyList(),
    val series: List<Series> = emptyList(),
)

class Repository(private val context: Context, val store: LocalStore) {

  var source: CatalogSource? = null
    private set
  var session: Session? = null
    private set
  var catalog: Catalog = Catalog()
    private set

  /** Bouquets masqués dans Paramètres (ids de catégories TV / onglets VOD). */
  var hidden by androidx.compose.runtime.mutableStateOf<Set<String>>(emptySet())
    private set

  suspend fun loadHidden() {
    hidden = store.hiddenBouquets()
    order = store.bouquetOrder()
  }

  /** Ordre personnalisé des bouquets (enregistré, retrouvé au démarrage). */
  var order by androidx.compose.runtime.mutableStateOf<List<String>>(emptyList())
    private set

  /** Trie selon l'ordre choisi ; les bouquets jamais déplacés gardent l'ordre du serveur. */
  fun ordered(list: List<Category>): List<Category> {
    if (order.isEmpty()) return list
    val rank = order.withIndex().associate { it.value to it.index }
    return list.withIndex().sortedBy { (i, c) -> rank[c.id]?.toDouble() ?: (rank.size + i).toDouble() }.map { it.value }
  }

  /** Déplace un bouquet de [delta] places dans sa liste (TV, films ou séries) et enregistre. */
  suspend fun moveBouquet(list: List<Category>, id: String, delta: Int) {
    val ids = ordered(list).map { it.id }.toMutableList()
    val i = ids.indexOf(id)
    val j = (i + delta).coerceIn(0, ids.lastIndex)
    if (i < 0 || i == j) return
    ids.add(j, ids.removeAt(i))
    setOrderFor(list, ids)
  }

  /** Remplace l'ordre d'une liste par [ids] (annulation d'un déplacement). */
  suspend fun setOrderFor(list: List<Category>, ids: List<String>) {
    val own = list.map { it.id }.toSet()
    order = order.filterNot { it in own } + ids
    store.setBouquetOrder(order)
  }

  suspend fun resetOrder(list: List<Category>) {
    val own = list.map { it.id }.toSet()
    order = order.filterNot { it in own }
    store.setBouquetOrder(order)
  }

  suspend fun setHidden(id: String, hide: Boolean) {
    hidden = if (hide) hidden + id else hidden - id
    store.setHiddenBouquets(hidden)
  }

  suspend fun showAllBouquets() { hidden = emptySet(); store.setHiddenBouquets(hidden) }

  /** Chaînes affichables : hors bouquets masqués. */
  fun visibleChannels(): List<Channel> = catalog.channels.filterNot { it.categoryId in hidden }

  /** Adresse MAC Ethernet (comme l'app d'origine : /sys/class/net/eth0/address). */
  val macEth: String by lazy { readSys("eth0").orEmpty() }

  /**
   * Adresse MAC utilisée pour l'abonnement, calculée comme l'app d'origine :
   * Wi-Fi si disponible, sinon Ethernet, sinon 02:00:00:00:00:00.
   */
  val macAuth: String by lazy {
    val wifi = readWifiMac()
    val m = if (wifi == NO_MAC || wifi.isBlank()) macEth else wifi
    m.ifBlank { NO_MAC }
  }

  /** Identifiant affiché sur l'écran d'activation. */
  val deviceId: String get() = macAuth.uppercase()

  /** Message du serveur quand le code a été refusé au démarrage. */
  var refused: String? = null

  /** Session enregistrée, sinon reconnexion automatique par adresse MAC (box déjà activée). */
  suspend fun restoreSession(): Boolean {
    refused = null
    store.session()?.let { s ->
      // Comme l'app d'origine : à chaque démarrage, le serveur revérifie le code avec l'adresse MAC
      if (s.espToken.isNotBlank() && !s.demo) {
        when (val r = ProMaxApi.refreshToken(s.copy(macAuth = macAuth.ifBlank { s.macAuth }))) {
          is ProMaxApi.Result.Ok -> { store.saveSession(r.value); use(r.value); return true }
          is ProMaxApi.Result.Error ->
              if (!r.network) {
                // Code refusé (activé sur un autre appareil, expiré…) : retour à l'activation
                refused = r.message
                logout()
                return false
              }
          // Pas d'Internet / serveur en panne : on garde la session pour ne pas bloquer
        }
      }
      use(s)
      return true
    }
    val r = ProMaxApi.checkMac(macAuth, macEth, serial())
    if (r is ProMaxApi.Result.Ok) {
      store.saveSession(r.value)
      use(r.value)
      return true
    }
    return false
  }

  suspend fun activate(code: String): ActivationApi.Result {
    com.izicom.promax.data.remote.AudioSource.reset()
    if (code.all { it == '0' }) return ActivationApi.activate(code, deviceId).also { if (it is ActivationApi.Result.Ok) { store.saveSession(it.session); use(it.session) } }
    return when (val r = ProMaxApi.activate(code, macAuth, macEth)) {
      is ProMaxApi.Result.Ok -> {
        store.saveSession(r.value)
        use(r.value)
        ActivationApi.Result.Ok(r.value)
      }
      is ProMaxApi.Result.Error -> ActivationApi.Result.Error(r.message)
    }
  }

  suspend fun logout() {
    runCatching { catalogFile().delete(); java.io.File(context.filesDir, "vod").deleteRecursively() }
    com.izicom.promax.data.remote.AudioSource.reset()
    store.clearSession()
    session = null
    source = null
    catalog = Catalog()
  }

  private fun use(s: Session) {
    session = s
    ProMaxApi.session = s
    source = when {
      s.demo -> DemoSource()
      s.espToken.isNotBlank() -> ProMaxSource() // back-office de l'éditeur
      else -> XtreamSource(s)
    }
  }

  private fun catalogFile() = java.io.File(context.filesDir, "catalog_${(session?.code ?: "x").hashCode()}.json")
  private val background = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)

  /**
   * Démarrage : si le catalogue est déjà sur la box, il s'affiche tout de suite et la version du serveur
   * est rechargée en fond (utilisée dès l'écran suivant). Sinon, chargement normal avec la barre.
   */
  suspend fun loadCatalog(onStep: (Float, String) -> Unit) {
    runCatching { loadHidden() }
    runCatching { com.izicom.promax.player.StreamQuality.current = store.quality.first() }
    val cached = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
      runCatching { Http.json.decodeFromString(Catalog.serializer(), catalogFile().readText()) }.getOrNull()
    }
    if (cached != null && (cached.channels.isNotEmpty() || cached.movies.isNotEmpty())) {
      catalog = cached
      onStep(1f, "Prêt")
      background.launch { runCatching { fetchCatalog { _, _ -> } } }
      return
    }
    fetchCatalog(onStep)
  }

  private suspend fun fetchCatalog(onStep: (Float, String) -> Unit) = coroutineScope {
    val src = source ?: return@coroutineScope
    onStep(0.1f, "Chargement des chaînes…")
    val lc = async { src.liveCategories() }
    val ch = async { src.channels() }
    val mc = async { src.movieCategories() }
    val mv = async { src.movies() }
    val sc = async { src.seriesCategories() }
    val se = async { src.series() }
    val live = lc.await() to ch.await()
    onStep(0.45f, "Chargement des films…")
    val movies = mc.await() to mv.await()
    onStep(0.75f, "Chargement des séries…")
    val series = sc.await() to se.await()
    catalog = Catalog(live.first, live.second, movies.first, movies.second, series.first, series.second)
    // Gardé sur la box pour le prochain démarrage
    runCatching { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { catalogFile().writeText(Http.json.encodeToString(Catalog.serializer(), catalog)) } }
    onStep(1f, "Prêt")
  }

  // --- Contrôle parental : un profil Enfants ne voit pas les catégories adultes ---
  fun visibleCategories(list: List<Category>, kids: Boolean): List<Category> =
      ordered(list).filterNot { it.id in hidden }.let { l -> if (!kids) l else l.filterNot { isAdult(it.name) } }

  fun isAdult(name: String): Boolean {
    val n = name.lowercase()
    return ADULT_WORDS.any { it in n }
  }

  private fun readSys(iface: String): String? =
      runCatching { File("/sys/class/net/$iface/address").readText().trim() }.getOrNull()?.takeIf { it.length == 17 }

  /** Même ordre que l'app d'origine : WifiManager, puis fichier système, puis interface réseau. */
  @SuppressLint("HardwareIds", "MissingPermission")
  private fun readWifiMac(): String {
    val fromManager = runCatching {
      @Suppress("DEPRECATION")
      (context.applicationContext.getSystemService(Context.WIFI_SERVICE) as android.net.wifi.WifiManager).connectionInfo.macAddress
          ?.uppercase(java.util.Locale.ENGLISH)
    }.getOrNull()
    if (!fromManager.isNullOrBlank() && fromManager != NO_MAC) return fromManager
    readSys("wlan0")?.takeIf { it != NO_MAC }?.let { return it }
    return runCatching {
      java.net.NetworkInterface.getNetworkInterfaces().toList()
          .firstOrNull { it.name.equals("wlan0", true) }?.hardwareAddress
          ?.joinToString(":") { "%02x".format(it) }
    }.getOrNull() ?: NO_MAC
  }

  @SuppressLint("HardwareIds")
  private fun serial(): String =
      Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID).orEmpty()

  private companion object {
    const val NO_MAC = "02:00:00:00:00:00"
    val ADULT_WORDS = listOf("adult", "adulte", "xxx", "+18", "18+", "porn", "erotic", "érotique")
  }
}
