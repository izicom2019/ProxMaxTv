package com.izicom.promax.player

import android.content.Context
import android.view.View
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.izicom.promax.data.model.AspectMode
import com.izicom.promax.data.remote.Http

/**
 * Moteur ExoPlayer (Media3).
 * Correctif box Amlogic/Allwinner : si le décodeur matériel refuse de démarrer,
 * ExoPlayer essaie automatiquement le décodeur suivant (logiciel) grâce à
 * setEnableDecoderFallback(true). Si tout échoue, l'écran bascule sur VLC.
 */
@OptIn(UnstableApi::class)
class ExoEngine(private val context: Context, private val listener: EngineListener) : VideoEngine {

  override val name = "ExoPlayer"

  private val player: ExoPlayer =
      ExoPlayer.Builder(
              context,
              DefaultRenderersFactory(context)
                  .setEnableDecoderFallback(true)
                  .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON),
          )
          .setMediaSourceFactory(DefaultMediaSourceFactory(OkHttpDataSource.Factory(Http.client)))
          .setLoadControl(
              DefaultLoadControl.Builder()
                  .setBufferDurationsMs(15_000, 60_000, 1_500, 3_000)
                  .build())
          .build()

  private var view: PlayerView? = null

  init {
    player.addListener(
        object : Player.Listener {
          override fun onIsPlayingChanged(isPlaying: Boolean) = listener.onPlaying(isPlaying)

          override fun onPlaybackStateChanged(state: Int) {
            listener.onBuffering(state == Player.STATE_BUFFERING)
            if (state == Player.STATE_ENDED) listener.onEnded()
          }

          override fun onTracksChanged(tracks: Tracks) = listener.onTracksChanged()

          override fun onPlayerError(error: PlaybackException) {
            val decoder = error.errorCode in 3000..4999 // parsing (3xxx) ou décodage (4xxx)
            listener.onError(error.errorCodeName, decoder)
          }
        })
    player.addAnalyticsListener(
        object : AnalyticsListener {
          override fun onVideoDecoderInitialized(
              eventTime: AnalyticsListener.EventTime,
              decoderName: String,
              initializedTimestampMs: Long,
              initializationDurationMs: Long,
          ) = listener.onDecoder(decoderName)
        })
  }

  override fun createView(): View =
      PlayerView(context).also {
        it.useController = false // contrôles dessinés en Compose
        it.player = player
        it.keepScreenOn = true
        view = it
      }

  override fun play(url: String, startMs: Long) {
    player.setMediaItem(MediaItem.fromUri(url), startMs.coerceAtLeast(0))
    player.prepare()
    player.playWhenReady = true
  }

  override fun pause() = player.pause()
  override fun resume() = player.play()
  override fun seekTo(ms: Long) = player.seekTo(ms.coerceAtLeast(0))
  override val positionMs get() = player.currentPosition
  override val durationMs get() = player.duration.takeIf { it != C.TIME_UNSET } ?: 0L
  override val isPlaying get() = player.isPlaying

  override fun setAspect(mode: AspectMode) {
    // 16:9 et 4:3 sont imposés par la taille du cadre côté Compose ; ici on choisit le remplissage.
    view?.resizeMode =
        when (mode) {
          AspectMode.AUTO -> AspectRatioFrameLayout.RESIZE_MODE_FIT
          AspectMode.FILL, AspectMode.R16_9, AspectMode.R4_3 -> AspectRatioFrameLayout.RESIZE_MODE_FILL
          AspectMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        }
  }

  override fun setSpeed(speed: Float) {
    player.playbackParameters = PlaybackParameters(speed)
  }

  private fun tracks(type: Int): List<Pair<Tracks.Group, Int>> =
      player.currentTracks.groups.filter { it.type == type }.flatMap { g -> (0 until g.length).map { g to it } }

  private fun label(g: Tracks.Group, i: Int, n: Int): String {
    val f = g.getTrackFormat(i)
    val lang = f.language?.let { java.util.Locale.forLanguageTag(it).displayLanguage.replaceFirstChar(Char::uppercase) }
    val ch = when (f.channelCount) { 6 -> " 5.1"; 8 -> " 7.1"; else -> "" }
    return (f.label ?: lang ?: "Piste ${n + 1}") + ch
  }

  override fun audioTracks() =
      tracks(C.TRACK_TYPE_AUDIO).mapIndexed { n, (g, i) -> Track("$n", label(g, i, n), g.isTrackSelected(i)) }

  override fun selectAudio(id: String) {
    val (g, i) = tracks(C.TRACK_TYPE_AUDIO).getOrNull(id.toInt()) ?: return
    player.trackSelectionParameters =
        player.trackSelectionParameters.buildUpon().setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, i)).build()
  }

  override fun subtitleTracks() =
      tracks(C.TRACK_TYPE_TEXT).mapIndexed { n, (g, i) -> Track("$n", label(g, i, n), g.isTrackSelected(i)) }

  override fun selectSubtitle(id: String?) {
    val b = player.trackSelectionParameters.buildUpon()
    if (id == null) {
      b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
    } else {
      val (g, i) = tracks(C.TRACK_TYPE_TEXT).getOrNull(id.toInt()) ?: return
      b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, i))
    }
    player.trackSelectionParameters = b.build()
  }

  override fun release() {
    view?.player = null
    player.release()
  }
}
