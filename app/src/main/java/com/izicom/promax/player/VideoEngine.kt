package com.izicom.promax.player

import android.view.View
import com.izicom.promax.data.model.AspectMode

data class Track(val id: String, val label: String, val selected: Boolean)

/** Ce que l'écran du lecteur reçoit des moteurs (ExoPlayer ou VLC). */
interface EngineListener {
  fun onPlaying(playing: Boolean) {}
  fun onBuffering(buffering: Boolean) {}
  fun onEnded() {}
  fun onTracksChanged() {}
  fun onDecoder(name: String) {}
  /** [decoderProblem] = vrai si l'erreur vient du décodeur : on bascule alors sur VLC. */
  fun onError(message: String, decoderProblem: Boolean) {}
}

/** Interface commune aux deux moteurs de lecture. */
interface VideoEngine {
  val name: String
  fun createView(): View
  fun play(url: String, startMs: Long)
  fun pause()
  fun resume()
  fun seekTo(ms: Long)
  val positionMs: Long
  val durationMs: Long
  /** Jusqu'où la vidéo est déjà chargée (barre grise). */
  val bufferedMs: Long get() = positionMs
  val isPlaying: Boolean
  fun setAspect(mode: AspectMode)
  fun setSpeed(speed: Float)
  fun audioTracks(): List<Track>
  fun selectAudio(id: String)
  fun subtitleTracks(): List<Track>
  /** null = désactiver les sous-titres. */
  fun selectSubtitle(id: String?)
  /** Qualité adaptative au débit (Auto) ou meilleure qualité forcée. */
  fun setAutoQuality(auto: Boolean) {}
  /** Booster de volume en % (100 = normal). */
  fun setBoost(percent: Int) {}
  fun release()
}
