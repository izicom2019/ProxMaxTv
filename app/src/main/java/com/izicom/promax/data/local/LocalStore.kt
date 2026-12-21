package com.izicom.promax.data.local

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.izicom.promax.data.model.AspectMode
import com.izicom.promax.data.model.Engine
import com.izicom.promax.data.model.Profile
import com.izicom.promax.data.model.Progress
import com.izicom.promax.data.model.Session
import com.izicom.promax.data.remote.Http
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.SetSerializer
import kotlinx.serialization.builtins.serializer

private val Context.store by preferencesDataStore("promax")

/**
 * Données gardées sur la box : session, profils, reprise de lecture, favoris, réglages.
 * Reprise et favoris sont séparés par profil.
 */
class LocalStore(private val context: Context) {

  private object K {
    val session = stringPreferencesKey("session")
    val profiles = stringPreferencesKey("profiles")
    val engine = stringPreferencesKey("engine")
    val aspects = stringPreferencesKey("aspects")
    val hidden = stringPreferencesKey("hidden_bouquets")
    val order = stringPreferencesKey("bouquet_order")
    val quality = stringPreferencesKey("quality")
    fun progress(profile: String) = stringPreferencesKey("progress_$profile")
    fun favorites(profile: String) = stringPreferencesKey("fav_$profile")
    fun watched(profile: String) = stringPreferencesKey("watched_$profile")
    fun followed(profile: String) = stringPreferencesKey("followed_$profile")
  }

  private fun <T> read(p: Preferences, key: Preferences.Key<String>, ser: KSerializer<T>, def: T): T =
      p[key]?.let { runCatching { Http.json.decodeFromString(ser, it) }.getOrNull() } ?: def

  private suspend fun <T> write(key: Preferences.Key<String>, ser: KSerializer<T>, value: T) {
    context.store.edit { it[key] = Http.json.encodeToString(ser, value) }
  }

  private suspend fun <T> update(key: Preferences.Key<String>, ser: KSerializer<T>, def: T, f: (T) -> T) {
    context.store.edit { p -> p[key] = Http.json.encodeToString(ser, f(read(p, key, ser, def))) }
  }

  // --- Session ---
  suspend fun session(): Session? = context.store.data.first()[K.session]?.let {
    runCatching { Http.json.decodeFromString(Session.serializer(), it) }.getOrNull()
  }
  suspend fun saveSession(s: Session) = write(K.session, Session.serializer(), s)
  suspend fun clearSession() { context.store.edit { it.remove(K.session) } }

  // --- Profils ---
  private val profileList = ListSerializer(Profile.serializer())
  val profiles: Flow<List<Profile>> = context.store.data.map { read(it, K.profiles, profileList, DEFAULT_PROFILES) }
  suspend fun saveProfile(p: Profile) =
      update(K.profiles, profileList, DEFAULT_PROFILES) { list ->
        if (list.any { it.id == p.id }) list.map { if (it.id == p.id) p else it } else list + p
      }
  suspend fun deleteProfile(id: String) = update(K.profiles, profileList, DEFAULT_PROFILES) { l -> l.filterNot { it.id == id } }

  // --- Reprise de lecture ---
  private val progressMap = MapSerializer(String.serializer(), Progress.serializer())
  fun progress(profile: String): Flow<Map<String, Progress>> =
      context.store.data.map { read(it, K.progress(profile), progressMap, emptyMap()) }
  suspend fun saveProgress(profile: String, pr: Progress) =
      update(K.progress(profile), progressMap, emptyMap()) { m ->
        val finished = pr.durationMs > 0 && pr.positionMs > pr.durationMs * 0.95
        // On garde les 60 plus récents ; un contenu terminé sort de "Continuer à regarder"
        val next = if (finished) m - pr.key else m + (pr.key to pr)
        next.values.sortedByDescending { it.updatedAt }.take(60).associateBy { it.key }
      }.also {
        // Terminé : gardé dans la liste des titres vus (« Vu » sur l'épisode, « Revoir » sur le film)
        if (pr.durationMs > 0 && pr.positionMs > pr.durationMs * 0.95) markWatched(profile, pr.key)
      }

  // --- Séries suivies : badge « Nouvel épisode » ---
  private val followedMap = MapSerializer(String.serializer(), com.izicom.promax.data.model.Followed.serializer())
  fun followed(profile: String): Flow<Map<String, com.izicom.promax.data.model.Followed>> =
      context.store.data.map { read(it, K.followed(profile), followedMap, emptyMap()) }
  /** Suit une série (lecture d'un épisode, ajout à Ma liste). [count] = épisodes connus maintenant (-1 : inconnu). */
  suspend fun follow(profile: String, s: com.izicom.promax.data.model.Series, count: Int) =
      update(K.followed(profile), followedMap, emptyMap()) { m ->
        val old = m[s.id]
        m + (s.id to com.izicom.promax.data.model.Followed(s, if (count >= 0) count else old?.count ?: -1, false))
      }
  /** Fiche de la série ouverte : la nouveauté est vue (badge retiré), nombre d'épisodes mis à jour. */
  suspend fun seenSeries(profile: String, id: String, count: Int) =
      update(K.followed(profile), followedMap, emptyMap()) { m ->
        val f = m[id] ?: return@update m
        m + (id to f.copy(count = count, fresh = false))
      }

  /** Résultat d'une vérification : plus d'épisodes que connu → nouveauté. */
  suspend fun checkedCount(profile: String, id: String, count: Int) =
      update(K.followed(profile), followedMap, emptyMap()) { m ->
        val f = m[id] ?: return@update m
        when {
          f.count < 0 -> m + (id to f.copy(count = count))            // première fois : on mémorise seulement
          count > f.count -> m + (id to f.copy(count = count, fresh = true))
          else -> m
        }
      }

  /** Titres vus jusqu'au bout (clés « movie:… », « ep:… »), par profil, sans limite. */
  fun watched(profile: String): Flow<Set<String>> =
      context.store.data.map { read(it, K.watched(profile), favSet, emptySet()) }
  suspend fun markWatched(profile: String, key: String) =
      update(K.watched(profile), favSet, emptySet()) { it + key }

  // --- Favoris ("Ma liste") ---
  private val favSet = SetSerializer(String.serializer())
  fun favorites(profile: String): Flow<Set<String>> =
      context.store.data.map { read(it, K.favorites(profile), favSet, emptySet()) }
  suspend fun toggleFavorite(profile: String, key: String) =
      update(K.favorites(profile), favSet, emptySet()) { if (key in it) it - key else it + key }

  /**
   * Ma liste : fiche minimale (titre, affiche, année, catégorie) enregistrée à l'ajout,
   * pour afficher la liste sans dépendre des titres chargés en mémoire.
   */
  private val metaMap = kotlinx.serialization.builtins.MapSerializer(String.serializer(), String.serializer())
  private fun metaKey(profile: String) = stringPreferencesKey("fav_meta_$profile")
  fun favMeta(profile: String): Flow<Map<String, String>> =
      context.store.data.map { read(it, metaKey(profile), metaMap, emptyMap()) }

  suspend fun toggleFavoriteMovie(profile: String, m: com.izicom.promax.data.model.Movie) {
    val key = "movie:${m.id}"
    val adding = key !in read(context.store.data.first(), K.favorites(profile), favSet, emptySet())
    toggleFavorite(profile, key)
    update(metaKey(profile), metaMap, emptyMap()) { if (adding) it + (key to Http.json.encodeToString(com.izicom.promax.data.model.Movie.serializer(), m)) else it - key }
  }

  suspend fun toggleFavoriteSeries(profile: String, x: com.izicom.promax.data.model.Series) {
    val key = "series:${x.id}"
    val adding = key !in read(context.store.data.first(), K.favorites(profile), favSet, emptySet())
    toggleFavorite(profile, key)
    update(metaKey(profile), metaMap, emptyMap()) { if (adding) it + (key to Http.json.encodeToString(com.izicom.promax.data.model.Series.serializer(), x)) else it - key }
    if (adding) follow(profile, x, -1) // Ma liste = série suivie (badge « Nouvel épisode »)
  }

  // --- Réglages lecteur ---
  val engine: Flow<Engine> = context.store.data.map { p ->
    p[K.engine]?.let { runCatching { Engine.valueOf(it) }.getOrNull() } ?: Engine.AUTO
  }
  suspend fun setEngine(e: Engine) { context.store.edit { it[K.engine] = e.name } }

  /** Format d'image mémorisé par chaîne / film / série. */
  private val aspectMap = MapSerializer(String.serializer(), String.serializer())
  suspend fun aspectFor(key: String): AspectMode =
      read(context.store.data.first(), K.aspects, aspectMap, emptyMap())[key]
          ?.let { runCatching { AspectMode.valueOf(it) }.getOrNull() } ?: AspectMode.AUTO
  suspend fun setAspect(key: String, mode: AspectMode) =
      update(K.aspects, aspectMap, emptyMap()) { it + (key to mode.name) }

  // --- Qualité d'image ---
  // --- Barre du haut, par profil : « LIVE,MOVIES,-QURAN,… » (ordre ; « - » = masqué) ---
  fun navConfig(profile: String): Flow<String> = context.store.data.map { it[stringPreferencesKey("nav_$profile")].orEmpty() }
  suspend fun setNavConfig(profile: String, v: String) { context.store.edit { it[stringPreferencesKey("nav_$profile")] = v } }

  val quality: Flow<com.izicom.promax.data.model.Quality> = context.store.data.map { p ->
    p[K.quality]?.let { runCatching { com.izicom.promax.data.model.Quality.valueOf(it) }.getOrNull() } ?: com.izicom.promax.data.model.Quality.AUTO
  }
  suspend fun setQuality(q: com.izicom.promax.data.model.Quality) {
    context.store.edit { it[K.quality] = q.name }
    com.izicom.promax.player.StreamQuality.current = q
  }

  // --- Bouquets masqués (catégories TV et onglets VOD) ---
  suspend fun hiddenBouquets(): Set<String> = read(context.store.data.first(), K.hidden, favSet, emptySet())
  suspend fun setHiddenBouquets(ids: Set<String>) = write(K.hidden, favSet, ids)

  /** Ordre personnalisé des bouquets (ids dans l'ordre voulu, tous types confondus). */
  private val idList = kotlinx.serialization.builtins.ListSerializer(String.serializer())
  suspend fun bouquetOrder(): List<String> = read(context.store.data.first(), K.order, idList, emptyList())
  suspend fun setBouquetOrder(ids: List<String>) = write(K.order, idList, ids)

  companion object {
    val DEFAULT_PROFILES = listOf(
        Profile("p1", "Principal", avatar = 0),
        Profile("kids", "Enfants", avatar = 2, kids = true),
    )
  }
}
