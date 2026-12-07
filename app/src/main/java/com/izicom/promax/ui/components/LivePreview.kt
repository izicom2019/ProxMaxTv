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
 * Attend 600 ms avant de lancer le flux, pour ne pas ouvrir un flux par chaîne
 * quand on fait défiler la liste à la télécommande.
 */
@OptIn(UnstableApi::class)
@Composable
fun LivePreview(url: String?, modifier: Modifier = Modifier, onStart: () -> Unit = {}) {
  val context = LocalContext.current
  val player = remember {
    ExoPlayer.Builder(context, DefaultRenderersFactory(context).setEnableDecoderFallback(true))
        .setMediaSourceFactory(DefaultMediaSourceFactory(OkHttpDataSource.Factory(Http.client)))
        .setLoadControl(DefaultLoadControl.Builder().setBufferDurationsMs(2_000, 15_000, 800, 1_500).build())
        .build()
        .apply { volume = 0.6f }
  }
  var status by remember { mutableStateOf<String?>(null) }
  DisposableEffect(Unit) {
    val l = object : Player.Listener {
      override fun onPlaybackStateChanged(state: Int) {
        if (state == Player.STATE_BUFFERING) status = "Chargement…"
        if (state == Player.STATE_READY) status = null
      }
      override fun onPlayerError(error: PlaybackException) { status = "Aperçu indisponible" }
      // L'image est là : plus de « Chargement… »
      override fun onRenderedFirstFrame() { status = null }
      override fun onIsPlayingChanged(isPlaying: Boolean) { if (isPlaying) status = null }
    }
    player.addListener(l)
    onDispose { player.removeListener(l); player.release() }
  }
  LaunchedEffect(url) {
    player.stop()
    player.clearMediaItems()
    if (url.isNullOrBlank()) return@LaunchedEffect
    status = "Chargement…"
    delay(600)
    player.setMediaItem(MediaItem.fromUri(url))
    player.prepare()
    player.playWhenReady = true
    onStart() // ex. mettre la musique en pause
  }
  Box(modifier) {
    AndroidView(
        factory = { ctx ->
          PlayerView(ctx).apply {
            useController = false
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
            isFocusable = false
            isFocusableInTouchMode = false
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            this.player = player
          }
        },
        modifier = Modifier.fillMaxSize(),
    )
    status?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = Pm.Soft, modifier = Modifier.align(Alignment.Center)) }
  }
}
