package com.izicom.promax.ui.components

import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.izicom.promax.data.remote.Http
import com.izicom.promax.ui.theme.Pm
import kotlinx.coroutines.delay

/**
 * Petit écran d'aperçu de la TV en direct : joue la chaîne sélectionnée.
 * Attend 600 ms avant de lancer le flux, pour ne pas ouvrir un flux par chaîne.
 * Le lecteur est partagé avec le plein écran (AppState.liveEngine) : passer en plein écran
 * ou en revenir ne recharge pas la chaîne.
 */
@OptIn(UnstableApi::class)
@Composable
fun LivePreview(state: com.izicom.promax.ui.AppState, url: String?, modifier: Modifier = Modifier, onStart: () -> Unit = {}) {
  var status by remember { mutableStateOf<String?>(null) }
  val owner = remember { Any() }
  val listener = remember {
    object : com.izicom.promax.player.EngineListener {
      override fun onBuffering(buffering: Boolean) { if (buffering) status = "Chargement…" }
      override fun onPlaying(playing: Boolean) { if (playing) status = null }
      override fun onError(message: String, decoderProblem: Boolean) { status = "Aperçu indisponible" }
    }
  }
  val engine = remember { state.claimLive(owner, listener) }
  DisposableEffect(Unit) { onDispose { state.releaseLive(owner) } }
  LaunchedEffect(url) {
    if (url.isNullOrBlank()) { engine.pause(); return@LaunchedEffect }
    // Même chaîne qu'en plein écran : elle continue, rien à recharger
    if (engine.currentUrl == url) { if (!engine.isPlaying) engine.resume(); status = null; return@LaunchedEffect }
    engine.pause()
    status = "Chargement…"
    delay(600)
    engine.play(url, 0)
    onStart() // ex. mettre la musique en pause
  }
  Box(modifier) {
    AndroidView(
        factory = { engine.createView().apply { isFocusable = false; isFocusableInTouchMode = false } },
        modifier = Modifier.fillMaxSize(),
    )
    status?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = Pm.Soft, modifier = Modifier.align(Alignment.Center)) }
  }
}
