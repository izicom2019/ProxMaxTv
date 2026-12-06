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
)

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
)

@Serializable
data class Episode(
    val id: String,
    val season: Int,
    val number: Int,
    val title: String,
    val durationMin: Int? = null,
    val still: String? = null,
    val extension: String = "mkv",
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
)

enum class AspectMode(val label: String) {
  AUTO("Auto"),
  R16_9("16:9"),
  R4_3("4:3"),
  FILL("Remplir"),
  ZOOM("Zoom"),
}

enum class Engine(val label: String) {
  AUTO("Auto"),
  EXO("ExoPlayer"),
  VLC("VLC"),
}
