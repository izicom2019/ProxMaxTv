package com.izicom.promax.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.izicom.promax.data.remote.AudioTrack
import com.izicom.promax.data.remote.Http

/**
 * Lecteur Musique / Coran : lecture en arrière-plan de l'écran (pas de plein écran vidéo),
 * file d'attente = l'album / la playlist, enchaînement automatique, barre « En lecture ».
 * Un seul lecteur pour toute l'app : la musique continue quand on change d'onglet.
 */
@OptIn(UnstableApi::class)
class AudioPlayer(private val context: Context) {

  var queue by mutableStateOf<List<AudioTrack>>(emptyList())
    private set
  var index by mutableStateOf(0)
    private set
  var source by mutableStateOf("") // nom de l'album / playlist
    private set
  var playing by mutableStateOf(false)
    private set
  var buffering by mutableStateOf(false)
    private set
  var error by mutableStateOf<String?>(null)
    private set
  var positionMs by mutableLongStateOf(0L)
    private set
  var durationMs by mutableLongStateOf(0L)
    private set

  val current: AudioTrack? get() = queue.getOrNull(index)

  private var player: ExoPlayer? = null

  private fun player(): ExoPlayer =
      player ?: ExoPlayer.Builder(context)
          .setMediaSourceFactory(DefaultMediaSourceFactory(OkHttpDataSource.Factory(Http.client)))
          .build()
          .also { p ->
            p.addListener(object : Player.Listener {
              override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
              override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) error = null
              }
              override fun onMediaItemTransition(item: MediaItem?, reason: Int) { index = p.currentMediaItemIndex }
              override fun onPlayerError(e: PlaybackException) {
                error = "Titre illisible (${e.errorCodeName})"
                // Titre suivant automatiquement
                if (p.hasNextMediaItem()) { p.seekToNextMediaItem(); p.prepare(); p.play() }
              }
            })
            player = p
          }

  fun play(tracks: List<AudioTrack>, start: Int, from: String) {
    if (tracks.isEmpty()) return
    queue = tracks
    index = start
    source = from
    error = null
    val p = player()
    p.setMediaItems(
        tracks.map { t ->
          MediaItem.Builder().setUri(t.url).setMediaId(t.id)
              .setMediaMetadata(MediaMetadata.Builder().setTitle(t.title).setArtist(t.artist).build())
              .build()
        },
        start, 0L,
    )
    p.prepare()
    p.play()
  }

  fun jump(i: Int) { player?.let { it.seekTo(i, 0L); it.play() } }
  fun toggle() { player?.let { if (it.isPlaying) it.pause() else it.play() } }
  fun pause() { player?.pause() }
  fun next() { player?.let { if (it.hasNextMediaItem()) it.seekToNextMediaItem() } }
  fun previous() { player?.let { if (it.currentPosition > 3_000 || !it.hasPreviousMediaItem()) it.seekTo(0) else it.seekToPreviousMediaItem() } }
  fun seekBy(ms: Long) { player?.let { it.seekTo((it.currentPosition + ms).coerceAtLeast(0)) } }

  /** Appelé régulièrement par la barre « En lecture » pour la progression. */
  fun tick() {
    val p = player ?: return
    positionMs = p.currentPosition
    durationMs = p.duration.takeIf { it != C.TIME_UNSET } ?: 0L
  }

  fun stop() {
    player?.stop()
    queue = emptyList()
  }
}
