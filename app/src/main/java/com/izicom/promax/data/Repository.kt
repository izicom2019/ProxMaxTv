package com.izicom.promax.data

import android.annotation.SuppressLint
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
import com.izicom.promax.data.remote.XtreamSource
import java.io.File
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/** Catalogue complet chargé au démarrage (gardé en mémoire). */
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

  /** Identifiant affiché sur l'écran d'activation (adresse MAC si la box la donne). */
  val deviceId: String by lazy { readMac() ?: androidIdAsMac() }

  suspend fun restoreSession(): Boolean {
    val s = store.session() ?: return false
    use(s)
    return true
  }

  suspend fun activate(code: String): ActivationApi.Result {
    val r = ActivationApi.activate(code, deviceId)
    if (r is ActivationApi.Result.Ok) {
      store.saveSession(r.session)
      use(r.session)
    }
    return r
  }

  suspend fun logout() {
    store.clearSession()
    session = null
    source = null
    catalog = Catalog()
  }

  private fun use(s: Session) {
    session = s
    source = if (s.demo) DemoSource() else XtreamSource(s)
  }

  /** Charge tout le catalogue en parallèle ; [onStep] fait avancer la barre de chargement. */
  suspend fun loadCatalog(onStep: (Float, String) -> Unit) = coroutineScope {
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
    onStep(1f, "Prêt")
  }

  // --- Contrôle parental : un profil Enfants ne voit pas les catégories adultes ---
  fun visibleCategories(list: List<Category>, kids: Boolean): List<Category> =
      if (!kids) list else list.filterNot { isAdult(it.name) }

  fun isAdult(name: String): Boolean {
    val n = name.lowercase()
    return ADULT_WORDS.any { it in n }
  }

  private fun readMac(): String? =
      listOf("eth0", "wlan0").firstNotNullOfOrNull { iface ->
        runCatching { File("/sys/class/net/$iface/address").readText().trim().uppercase() }
            .getOrNull()
            ?.takeIf { it.length == 17 && it != "02:00:00:00:00:00" }
      }

  @SuppressLint("HardwareIds")
  private fun androidIdAsMac(): String {
    val id = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID).orEmpty().padEnd(12, '0')
    return id.take(12).uppercase().chunked(2).joinToString(":")
  }

  private companion object {
    val ADULT_WORDS = listOf("adult", "adulte", "xxx", "+18", "18+", "porn", "erotic", "érotique")
  }
}
