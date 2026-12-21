package com.izicom.promax.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.izicom.promax.ProMaxApp
import com.izicom.promax.data.model.Movie
import com.izicom.promax.data.model.Playable
import com.izicom.promax.data.model.Profile
import com.izicom.promax.data.model.Series
import com.izicom.promax.update.Updater

/** Les écrans de l'app. */
sealed interface Route {
  data object Splash : Route
  data object Activation : Route
  data object Profiles : Route
  data object Home : Route
  data class SeriesDetail(val series: Series) : Route
  data class MovieDetail(val movie: Movie) : Route
  /** Bande-annonce YouTube lue dans l'app. */
  data class Trailer(val youtubeIds: List<String>, val title: String, val year: String?) : Route
  /**
   * [aspectKey] : clé pour mémoriser le format d'image (chaîne, film ou série).
   * [queue] : épisodes suivants, enchaînés automatiquement.
   */
  data class Player(
      val item: Playable,
      val startMs: Long,
      val aspectKey: String,
      val poster: String? = null,
      val queue: List<Playable> = emptyList(),
  ) : Route
}

/** État global de navigation, simple pile d'écrans. */
class AppState(val app: ProMaxApp) {
  val repo get() = app.repository
  val stack = mutableStateListOf<Route>(Route.Splash)
  var profile by mutableStateOf<Profile?>(null)
  var pendingUpdate by mutableStateOf<Updater.Release?>(null)

  /** Pages Films/Séries déjà chargées + position de défilement, gardées quand on ouvre une fiche. */
  class VodPage {
    val items = mutableStateListOf<Any>()
    /** Clés déjà chargées (anti-doublons sans reparcourir toute la liste). */
    val keys = HashSet<String>()
    /** Dernier appui télécommande dans la grille : le chargement de fond se met en pause pendant la navigation. */
    var lastNav = 0L
    var page by mutableStateOf(0)
    var end by mutableStateOf(false)
    var loading by mutableStateOf(false)
    val grid = androidx.compose.foundation.lazy.grid.LazyGridState()
    /** Dernière affiche ouverte : la sélection y revient au retour de la fiche. */
    var lastKey: String? = null
  }

  /** Accueil : dernière carte ouverte (même principe). Vrai après la 1re mise au point du menu. */
  var homeLastKey: String? = null
  /** Onglet ouvert dans Films (false) / Séries (true) : id + nom affiché (pour la recherche ciblée). */
  val vodTab = mutableMapOf<Boolean, Pair<String, String>>()
  /** Où cherche la loupe : « MOVIES » / « SERIES » + onglet, « LIVE », ou null = partout. */
  var searchScope: Triple<String, String?, String>? = null
  /** Ids des séries suivies qui ont un nouvel épisode (badge rouge sur l'affiche). */
  var freshSeries by mutableStateOf<Set<String>>(emptySet())

  /**
   * Lecteur du direct partagé entre l'aperçu (TV en direct) et le plein écran :
   * on passe de l'un à l'autre sans couper ni recharger la chaîne.
   * Le dernier écran qui le prend en devient propriétaire ; seul le propriétaire le libère.
   */
  var liveEngine: com.izicom.promax.player.ExoEngine? = null
  var liveOwner: Any? = null
  fun claimLive(owner: Any, listener: com.izicom.promax.player.EngineListener): com.izicom.promax.player.ExoEngine {
    val e = liveEngine ?: com.izicom.promax.player.ExoEngine(app, listener).also { liveEngine = it }
    e.listener = listener
    liveOwner = owner
    return e
  }
  /**
   * Libère le lecteur du direct si [owner] en est encore le propriétaire… 2 s plus tard :
   * le plein écran peut avoir besoin d'une image avant de le reprendre (réglage du lecteur pas encore lu),
   * sans ce délai l'aperçu le fermait juste avant et la chaîne se rechargeait.
   */
  fun releaseLive(owner: Any) {
    if (liveOwner !== owner) return
    liveHandler.postDelayed({
      if (liveOwner === owner) {
        liveEngine?.release()
        liveEngine = null
        liveOwner = null
      }
    }, 2_000)
  }
  private val liveHandler = android.os.Handler(android.os.Looper.getMainLooper())
  /** Titre « À la une » choisi pour cette session. */
  var heroKey: String? = null

  /** Recherches déjà faites (retour instantané). */
  val searchCache = mutableMapOf<String, Pair<List<com.izicom.promax.data.model.Movie>, List<com.izicom.promax.data.model.Series>>>()

  /** Avancement du profil (mis à jour en continu) pour les barres rouges sous les affiches. */
  var progress by mutableStateOf<Map<String, com.izicom.promax.data.model.Progress>>(emptyMap())
  /** Favoris du profil (clés « live:… », « movie:… », « series:… »). */
  var favorites by mutableStateOf<Set<String>>(emptySet())

  /** Fraction regardée d'un film ("movie:<id>") ou d'une série ("series:<id>", dernier épisode vu) ; null si rien ou terminé. */
  fun watched(key: String): Float? {
    val p = progress[key] ?: progress.values.filter { it.group == key }.maxByOrNull { it.updatedAt } ?: return null
    if (p.durationMs <= 0) return null
    val f = p.positionMs.toFloat() / p.durationMs
    return if (f < 0.02f || (key.startsWith("movie:") && f >= 0.95f)) null else f
  }
  var navFocusedOnce = false
  val vodCache = mutableMapOf<String, VodPage>()

  /** Lecteur Musique / Coran partagé (continue en changeant d'onglet). */
  val audio by lazy { com.izicom.promax.player.AudioPlayer(app) }

  val current: Route get() = stack.last()

  /** Rubrique affichée sur l'accueil (gardée ici pour que le mini-lecteur puisse y renvoyer). */
  var homeSection by mutableStateOf("HOME")
  /** TV en direct : bouquet et chaîne sélectionnés, gardés en passant par le Guide TV. */
  var liveCat by mutableStateOf<String?>(null)
  var liveFocused by mutableStateOf<com.izicom.promax.data.model.Channel?>(null)
  /** Album / playlist à rouvrir dans Audio ou Coran (appui sur le mini-lecteur). */
  var audioRequest by mutableStateOf<com.izicom.promax.data.remote.AudioItem?>(null)
  /** Vrai quand la page de l'album en cours est affichée (le mini-lecteur se cache alors). */
  var audioPageVisible by mutableStateOf(false)

  /** Retour à l'accueil, rubrique Audio ou Coran, sur l'album en cours. */
  fun openNowPlaying() {
    val a = audio
    a.origin?.let { audioRequest = it }
    homeSection = if (a.quran) "QURAN" else "AUDIO"
    while (stack.size > 1 && stack.last() !is Route.Home) stack.removeAt(stack.lastIndex)
  }

  fun go(r: Route) {
    stack.add(r)
  }

  /** Remplace toute la pile (ex. après l'activation). */
  fun reset(r: Route) {
    stack.clear()
    stack.add(r)
  }

  /** Remplace l'écran du dessus (ex. épisode suivant dans le lecteur). */
  fun replace(r: Route) {
    stack[stack.lastIndex] = r
  }

  private var lastBack = 0L

  fun back(): Boolean {
    // Une seule pression sur Retour = un seul écran en arrière (certaines télécommandes / vues
    // web envoient l'évènement deux fois, ce qui renvoyait directement à l'Accueil)
    val now = android.os.SystemClock.uptimeMillis()
    if (now - lastBack < 450) return true
    lastBack = now
    if (stack.size <= 1) return false
    stack.removeAt(stack.lastIndex)
    return true
  }
}
