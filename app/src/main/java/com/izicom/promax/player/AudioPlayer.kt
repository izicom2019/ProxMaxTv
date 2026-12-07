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

  /** Album / playlist d'origine, pour y revenir depuis le mini-lecteur. */
  var origin by mutableStateOf<com.izicom.promax.data.remote.AudioItem?>(null)
    private set
  var quran by mutableStateOf(false)
    private set

  // ------------------------------------------------------------------ égaliseur
  private val prefs = context.getSharedPreferences("audio_eq", Context.MODE_PRIVATE)

  /** Préréglages : gains en dB pour 60 Hz, 230 Hz, 910 Hz, 3,6 kHz, 14 kHz. */
  enum class Preset(val label: String, val gains: IntArray) {
    NORMAL("Normal", intArrayOf(0, 0, 0, 0, 0)),
    POP("Pop", intArrayOf(-1, 2, 4, 2, -1)),
    ROCK("Rock", intArrayOf(4, 2, -2, 2, 4)),
    JAZZ("Jazz", intArrayOf(3, 1, -1, 1, 3)),
    CLASSIC("Classique", intArrayOf(4, 2, 0, 2, 3)),
    HIPHOP("Hip-hop", intArrayOf(5, 3, 0, 1, 2)),
    VOICE("Voix", intArrayOf(-2, 0, 3, 4, 1)),
    CUSTOM("Perso", intArrayOf(0, 0, 0, 0, 0)),
  }

  val bandLabels = listOf("60 Hz", "230 Hz", "910 Hz", "3,6 kHz", "14 kHz")
  var preset by mutableStateOf(runCatching { Preset.valueOf(prefs.getString("preset", "NORMAL")!!) }.getOrDefault(Preset.NORMAL))
    private set
  var gains by mutableStateOf(IntArray(5) { prefs.getInt("g$it", 0) })
    private set
  var bass by mutableStateOf(prefs.getInt("bass", 0)) // 0..10
    private set
  /** Faux si la box ne propose pas d'égaliseur Android. */
  var eqSupported by mutableStateOf(true)
    private set

  private var equalizer: android.media.audiofx.Equalizer? = null
  private var bassBoost: android.media.audiofx.BassBoost? = null

  fun choosePreset(p: Preset) {
    preset = p
    if (p != Preset.CUSTOM) gains = p.gains.copyOf()
    saveEq(); applyEq()
  }

  fun setGain(band: Int, db: Int) {
    gains = gains.copyOf().also { it[band] = db.coerceIn(-12, 12) }
    preset = Preset.CUSTOM
    saveEq(); applyEq()
  }

  fun setBassLevel(level: Int) {
    bass = level.coerceIn(0, 10)
    saveEq(); applyEq()
  }

  private fun saveEq() {
    prefs.edit().putString("preset", preset.name).putInt("bass", bass).apply {
      gains.forEachIndexed { i, g -> putInt("g$i", g) }
    }.apply()
  }

  private fun attachEffects(session: Int) {
    runCatching { equalizer?.release() }; runCatching { bassBoost?.release() }
    equalizer = null; bassBoost = null
    if (session == 0 || session == C.AUDIO_SESSION_ID_UNSET) return
    equalizer = runCatching { android.media.audiofx.Equalizer(0, session) }.getOrNull()
    bassBoost = runCatching { android.media.audiofx.BassBoost(0, session) }.getOrNull()
    eqSupported = equalizer != null
    applyEq()
  }

  private fun applyEq() {
    runCatching {
      val eq = equalizer ?: return@runCatching
      val targets = intArrayOf(60_000, 230_000, 910_000, 3_600_000, 14_000_000) // mHz
      val (min, max) = eq.bandLevelRange.let { it[0].toInt() to it[1].toInt() }
      // Chaque bande de la box reçoit le gain de la fréquence cible la plus proche
      for (b in 0 until eq.numberOfBands) {
        val f = eq.getCenterFreq(b.toShort())
        val nearest = targets.indices.minBy { kotlin.math.abs(targets[it] - f) }
        eq.setBandLevel(b.toShort(), (gains[nearest] * 100).coerceIn(min, max).toShort())
      }
      eq.enabled = preset != Preset.NORMAL || gains.any { it != 0 }
    }
    runCatching {
      val bb = bassBoost ?: return@runCatching
      if (bb.strengthSupported) bb.setStrength((bass * 100).toShort())
      bb.enabled = bass > 0
    }
  }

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
              override fun onAudioSessionIdChanged(audioSessionId: Int) = attachEffects(audioSessionId)
              override fun onPlayerError(e: PlaybackException) {
                error = "Titre illisible (${e.errorCodeName})"
                // Titre suivant automatiquement
                if (p.hasNextMediaItem()) { p.seekToNextMediaItem(); p.prepare(); p.play() }
              }
            })
            player = p
          }

  fun play(tracks: List<AudioTrack>, start: Int, from: String, item: com.izicom.promax.data.remote.AudioItem? = null, isQuran: Boolean = false) {
    if (tracks.isEmpty()) return
    origin = item
    quran = isQuran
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
    if (equalizer == null) attachEffects(p.audioSessionId)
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

  /** Arrêt complet : quitter l'app, bouton ✕ du mini-lecteur, déconnexion. */
  fun stop() {
    player?.stop()
    player?.clearMediaItems()
    queue = emptyList()
    origin = null
    playing = false
  }

  /** Libère tout (fermeture de l'app). */
  fun release() {
    stop()
    runCatching { equalizer?.release() }; runCatching { bassBoost?.release() }
    equalizer = null; bassBoost = null
    player?.release(); player = null
  }
}
