package com.izicom.promax.data.model

import kotlinx.serialization.Serializable

/** Identifiants obtenus après activation par code (compte du fournisseur). */
@Serializable
data class Session(
    val code: String,
    val server: String,
    val username: String,
    val password: String,
    val expiresAt: String? = null,
    val demo: Boolean = false,
    // Back-office ProMax
    val macAuth: String = "",
    val macEth: String = "",
    val espToken: String = "",
    val accessToken: String? = null,
)

@Serializable data class Category(val id: String, val name: String)

@Serializable
data class Channel(
    val id: String,
    val number: Int,
    val name: String,
    val logo: String?,
    val categoryId: String,
    val catchupDays: Int = 0,
    val url: String? = null, // flux direct fourni par le serveur
    val tsUser: String? = null, // identifiants du rattrapage (timeshift)
    val tsPass: String? = null,
) {
  /** Clé unique et stable (l'id serveur est partagé par plusieurs chaînes) : adresse du flux, sinon bouquet + nom. */
  val uid: String get() = url?.takeIf { it.isNotBlank() } ?: "$categoryId|$number|$name"
}

@Serializable
data class Movie(
    val id: String,
    val title: String,
    val poster: String?,
    val categoryId: String,
    val year: String? = null,
    val rating: String? = null,
    val plot: String? = null,
    val extension: String = "mp4",
    val trailer: String? = null,
    val variant: String? = null, // onglet du back-office (sert à demander la fiche)
    val url: String? = null,
    val backdrop: String? = null,
)

@Serializable
data class Series(
    val id: String,
    val title: String,
    val poster: String?,
    val categoryId: String,
    val year: String? = null,
    val rating: String? = null,
    val plot: String? = null,
    val genre: String? = null,
    val variant: String? = null,
    /** Image de fond (paysage) donnée par le serveur dans la fiche détaillée. */
    val backdrop: String? = null,
)

/** Série suivie (commencée ou dans Ma liste) : nombre d'épisodes connu et nouveauté à signaler. */
@Serializable
data class Followed(val series: Series, val count: Int = -1, val fresh: Boolean = false)

@Serializable
data class Episode(
    val id: String,
    val season: Int,
    val number: Int,
    val title: String,
    val durationMin: Int? = null,
    val still: String? = null,
    val extension: String = "mkv",
    val url: String? = null,
    val plot: String? = null,
)

data class SeriesDetails(val series: Series, val seasons: Map<Int, List<Episode>>)

data class EpgEntry(
    val title: String,
    val description: String,
    val startMs: Long,
    val endMs: Long,
)

/** Ce que le lecteur doit jouer. */
data class Playable(
    val key: String, // clé unique pour la reprise : "movie:12", "ep:345", "live:7"
    val title: String,
    val subtitle: String,
    val url: String,
    val isLive: Boolean = false,
    /** Regroupement pour la barre d'avancement : "series:<id>" pour un épisode. */
    val group: String? = null,
)

@Serializable
data class Profile(
    val id: String,
    val name: String,
    val avatar: Int, // index dans la galerie d'avatars
    val kids: Boolean = false,
    val pin: String? = null, // code PIN à 4 chiffres, ou null
)

@Serializable
data class Progress(
    val key: String,
    val title: String,
    val subtitle: String,
    val url: String,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long,
    val poster: String? = null,
    val group: String? = null,
)

enum class AspectMode(val label: String) {
  AUTO("Auto"),
  R16_9("16:9"),
  R4_3("4:3"),
  FILL("Remplir"),
  ZOOM("Zoom"),
}

/** Qualité d'image : Auto = s'adapte au débit pour ne pas couper. */
enum class Quality(val label: String, val hint: String) {
  AUTO("Auto", "s'adapte au débit en continu"),
  HIGH("Maximale", "toujours la meilleure qualité"),
  SAVER("Économie", "720p max, pour les connexions lentes"),
}

enum class Engine(val label: String) {
  AUTO("Auto"),
  EXO("ExoPlayer"),
  VLC("VLC"),
}
