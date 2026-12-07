package com.izicom.promax.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.izicom.promax.ui.AppState
import com.izicom.promax.ui.theme.Pm

/**
 * Pastille « En lecture » dans le menu du haut : visible quand la musique joue,
 * atteignable comme le reste du menu (▲ puis ◀/▶). OK = page de lecture en cours.
 */
@Composable
fun NowPlayingPill(state: AppState) {
  val audio = state.audio
  val t = audio.current ?: return
  TvBox(onClick = { state.openNowPlaying() }, modifier = Modifier.height(40.dp).widthIn(max = 260.dp), color = Color(0x26FFFFFF), focusScale = 1.06f) {
    Row(Modifier.fillMaxHeight().padding(start = 5.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Box(Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(Pm.Surface)) {
        if (!t.art.isNullOrBlank()) AsyncImage(t.art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
      }
      Bars(audio.playing)
      Text(t.title, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
  }
}

/** Petites barres d'égaliseur animées (figées en pause). */
@Composable
private fun Bars(playing: Boolean) {
  val anim = rememberInfiniteTransition(label = "bars")
  Row(Modifier.height(16.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
    listOf(420, 300, 520).forEachIndexed { i, ms ->
      val h by anim.animateFloat(0.3f, 1f, infiniteRepeatable(tween(ms), RepeatMode.Reverse), label = "b$i")
      Box(Modifier.width(3.dp).fillMaxHeight(if (playing) h else 0.35f).background(Pm.Red, RoundedCornerShape(1.dp)))
    }
  }
}
