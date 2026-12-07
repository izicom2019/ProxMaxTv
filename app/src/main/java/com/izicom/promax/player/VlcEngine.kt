package com.izicom.promax.player

import android.content.Context
import android.net.Uri
import android.view.View
import com.izicom.promax.data.model.AspectMode
import com.izicom.promax.data.remote.Http
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout

/**
 * Moteur VLC : décode presque tout, y compris ce que les puces des box refusent.
 * Utilisé en secours automatique, ou en permanence si choisi dans les réglages.
 */
class VlcEngine(private val context: Context, private val listener: EngineListener) : VideoEngine {

  override val name = "VLC"

  private val libVlc =
      LibVLC(
          context,
          arrayListOf("--network-caching=3000", "--live-caching=3000", "--http-reconnect", "--adaptive-logic=highest".takeIf { com.izicom.promax.player.StreamQuality.current == com.izicom.promax.data.model.Quality.HIGH } ?: "--adaptive-logic=predictive", "--audio-time-stretch", "--no-stats"))
  private val player = MediaPlayer(libVlc)
  private var layout: VLCVideoLayout? = null
  private var pending: Pair<String, Long>? = null

  init {
    player.setEventListener { e ->
      when (e.type) {
        MediaPlayer.Event.Playing -> {
          listener.onPlaying(true)
          listener.onBuffering(false)
        }
        MediaPlayer.Event.Paused, MediaPlayer.Event.Stopped -> listener.onPlaying(false)
        MediaPlayer.Event.Buffering -> listener.onBuffering(e.buffering < 100f)
        MediaPlayer.Event.EndReached -> listener.onEnded()
        MediaPlayer.Event.ESAdded, MediaPlayer.Event.ESSelected -> listener.onTracksChanged()
        MediaPlayer.Event.EncounteredError -> listener.onError("Lecture impossible (VLC)", decoderProblem = false)
      }
    }
  }

  override fun createView(): View =
      VLCVideoLayout(context).also { v ->
        layout = v
        v.keepScreenOn = true
        // Les vues VLC doivent être attachées une fois la vue à l'écran.
        v.addOnAttachStateChangeListener(
            object : View.OnAttachStateChangeListener {
              override fun onViewAttachedToWindow(view: View) {
                player.attachViews(v, null, true, false)
                listener.onDecoder("VLC")
                pending?.let { (url, from) -> start(url, from) }
                pending = null
              }

              override fun onViewDetachedFromWindow(view: View) {
                player.detachViews()
              }
            })
      }

  override fun play(url: String, startMs: Long) {
    if (layout?.isAttachedToWindow != true) {
      pending = url to startMs
      return
    }
    start(url, startMs)
  }

  private fun start(url: String, startMs: Long) {
    val media = Media(libVlc, Uri.parse(url))
    media.setHWDecoderEnabled(true, false) // matériel si possible, sinon logiciel
    media.addOption(":http-user-agent=${Http.USER_AGENT}")
    if (startMs > 0) media.addOption(":start-time=${startMs / 1000}")
    player.setMedia(media)
    media.release()
    player.play()
  }

  override fun pause() = player.pause()
  override fun resume() = player.play()
  override fun seekTo(ms: Long) {
    player.setTime(ms.coerceAtLeast(0))
  }
  override val positionMs get() = player.time.coerceAtLeast(0)
  override val durationMs get() = player.length.coerceAtLeast(0)
  override val isPlaying get() = player.isPlaying

  override fun setAspect(mode: AspectMode) {
    player.setVideoScale(
        when (mode) {
          AspectMode.AUTO -> MediaPlayer.ScaleType.SURFACE_BEST_FIT
          AspectMode.R16_9 -> MediaPlayer.ScaleType.SURFACE_16_9
          AspectMode.R4_3 -> MediaPlayer.ScaleType.SURFACE_4_3
          AspectMode.FILL -> MediaPlayer.ScaleType.SURFACE_FILL
          AspectMode.ZOOM -> MediaPlayer.ScaleType.SURFACE_FIT_SCREEN
        })
  }

  override fun setSpeed(speed: Float) {
    player.setRate(speed)
  }

  /** VLC amplifie lui-même jusqu'à 200 %. */
  override fun setBoost(percent: Int) {
    player.setVolume(percent.coerceIn(0, 200))
  }

  override fun audioTracks(): List<Track> =
      player.audioTracks.orEmpty().filter { it.id >= 0 }.map { Track("${it.id}", it.name, it.id == player.audioTrack) }

  override fun selectAudio(id: String) {
    player.setAudioTrack(id.toInt())
  }

  override fun subtitleTracks(): List<Track> =
      player.spuTracks.orEmpty().filter { it.id >= 0 }.map { Track("${it.id}", it.name, it.id == player.spuTrack) }

  override fun selectSubtitle(id: String?) {
    player.setSpuTrack(id?.toInt() ?: -1)
  }

  override fun release() {
    player.setEventListener(null)
    player.stop()
    player.detachViews()
    player.release()
    libVlc.release()
  }
}
