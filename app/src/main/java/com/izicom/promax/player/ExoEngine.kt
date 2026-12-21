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
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import com.izicom.promax.data.model.Quality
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
class ExoEngine(private val context: Context, var listener: EngineListener) : VideoEngine {

  override val name = "ExoPlayer"

  /** Mesure du débit réel, partagée entre lectures (démarre sur la dernière estimation connue). */
  private val bandwidth = sharedMeter(context)

  /**
   * Qualité adaptative (mode Auto) : la piste vidéo suit le débit mesuré.
   * Réglages orientés stabilité : on ne monte en qualité qu'après 12 s de débit confortable,
   * on garde 30 % de marge, et on redescend vite si le débit chute.
   */
  private val selector = DefaultTrackSelector(
      context,
      AdaptiveTrackSelection.Factory(
          /* minDurationForQualityIncreaseMs = */ 12_000,
          /* maxDurationForQualityDecreaseMs = */ 25_000,
          /* minDurationToRetainAfterDiscardMs = */ 25_000,
          /* bandwidthFraction = */ 0.7f,
      ),
  ).apply {
    val b = buildUponParameters()
        .setAllowVideoNonSeamlessAdaptiveness(true)
        .setAllowVideoMixedMimeTypeAdaptiveness(true)
        .setExceedRendererCapabilitiesIfNecessary(false)
    when (StreamQuality.current) {
      Quality.AUTO -> Unit
      Quality.HIGH -> b.setForceHighestSupportedBitrate(true)
      Quality.SAVER -> b.setMaxVideoSize(1280, 720).setMaxVideoBitrate(3_000_000)
    }
    setParameters(b)
  }

  private val player: ExoPlayer =
      ExoPlayer.Builder(
              context,
              DefaultRenderersFactory(context)
                  .setEnableDecoderFallback(true)
                  .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON),
          )
          .setBandwidthMeter(bandwidth)
          .setTrackSelector(selector)
          .setMediaSourceFactory(
              DefaultMediaSourceFactory(OkHttpDataSource.Factory(Http.client))
                  // Plus de tentatives sur les segments qui échouent (réseau instable)
                  .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(8)))
          .setLoadControl(
              // Tampon plus confortable : 20 s mini, 60 s maxi ; reprise après coupure avec 4 s d'avance
              DefaultLoadControl.Builder()
                  .setBufferDurationsMs(20_000, 60_000, 1_500, 4_000)
                  .setPrioritizeTimeOverSizeThresholds(true)
                  .build())
          .build()

  /** Reconnexion automatique : coupure réseau ou flux direct décroché → on relance sans rien afficher. */
  private var url: String? = null
  /** Flux en cours (permet de reprendre la lecture sans la recharger : aperçu ⇄ plein écran). */
  val currentUrl: String? get() = url
  private var retries = 0
  private val handler = android.os.Handler(android.os.Looper.getMainLooper())

  private fun recoverable(e: PlaybackException) =
      e.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW ||
          e.errorCode in 2000..2999 // erreurs réseau / entrées-sorties

  private fun reconnect() {
    val u = url ?: return
    val live = player.isCurrentMediaItemLive || player.duration == C.TIME_UNSET
    val pos = player.currentPosition
    retries++
    handler.postDelayed({
      if (live) {
        player.setMediaItem(MediaItem.fromUri(u))
      } else {
        player.setMediaItem(MediaItem.fromUri(u), pos)
      }
      player.prepare()
      player.playWhenReady = true
    }, (1_000L * retries).coerceAtMost(5_000))
  }

  private var view: PlayerView? = null

  init {
    player.addListener(
        object : Player.Listener {
          override fun onIsPlayingChanged(isPlaying: Boolean) = listener.onPlaying(isPlaying)

          override fun onPlaybackStateChanged(state: Int) {
            if (state == Player.STATE_READY) retries = 0
            listener.onBuffering(state == Player.STATE_BUFFERING)
            if (state == Player.STATE_ENDED) listener.onEnded()
          }

          override fun onTracksChanged(tracks: Tracks) = listener.onTracksChanged()

          override fun onAudioSessionIdChanged(audioSessionId: Int) {
            enhancer?.release(); enhancer = null
            applyBoost()
          }

          override fun onPlayerError(error: PlaybackException) {
            // Jusqu'à 6 reconnexions silencieuses avant d'afficher une erreur
            if (recoverable(error) && retries < 6) {
              listener.onBuffering(true)
              reconnect()
              return
            }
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
    this.url = url
    retries = 0
    player.setMediaItem(MediaItem.fromUri(url), startMs.coerceAtLeast(0))
    player.prepare()
    player.playWhenReady = true
  }

  override fun pause() = player.pause()
  override fun resume() = player.play()
  override fun seekTo(ms: Long) = player.seekTo(ms.coerceAtLeast(0))
  override val positionMs get() = player.currentPosition
  override val bufferedMs get() = player.bufferedPosition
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

  override fun setAutoQuality(auto: Boolean) {
    val b = selector.buildUponParameters()
    if (auto) b.setForceHighestSupportedBitrate(false).clearVideoSizeConstraints().setMaxVideoBitrate(Int.MAX_VALUE)
    else b.setForceHighestSupportedBitrate(true)
    selector.setParameters(b)
  }

  /** Booster : LoudnessEnhancer Android sur la sortie audio du lecteur. */
  private var enhancer: android.media.audiofx.LoudnessEnhancer? = null
  private var boost = 100

  override fun setBoost(percent: Int) {
    boost = percent
    applyBoost()
  }

  private fun applyBoost() {
    val session = player.audioSessionId
    if (session == C.AUDIO_SESSION_ID_UNSET || session == 0) return
    runCatching {
      if (boost <= 100) { enhancer?.enabled = false; return }
      val e = enhancer ?: android.media.audiofx.LoudnessEnhancer(session).also { enhancer = it }
      // gain en millibels : 150 % ≈ +3,5 dB, 200 % ≈ +6 dB, 300 % ≈ +9,5 dB
      val mb = (2000 * kotlin.math.log10(boost / 100.0)).toInt()
      e.setTargetGain(mb)
      e.enabled = true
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
    handler.removeCallbacksAndMessages(null)
    runCatching { enhancer?.release() }
    view?.player = null
    player.release()
  }
}

@OptIn(UnstableApi::class)
private var meter: DefaultBandwidthMeter? = null

@OptIn(UnstableApi::class)
private fun sharedMeter(context: Context): DefaultBandwidthMeter =
    meter ?: DefaultBandwidthMeter.Builder(context.applicationContext).build().also { meter = it }
