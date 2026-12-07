package com.izicom.promax.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.izicom.promax.ui.AppState
import com.izicom.promax.ui.theme.Pm

/**
 * Vinyle « En lecture » dans le menu du haut : disque noir à sillons avec la pochette au centre,
 * il tourne pendant la lecture et s'arrête en pause. OK déroule une barre de commande.
 */
@Composable
fun NowPlayingPill(state: AppState) {
  val audio = state.audio
  val t = audio.current ?: return
  var open by remember { mutableStateOf(false) }

  // Rotation : continue tant que ça joue, se fige à la même position en pause
  val angle = remember { Animatable(0f) }
  LaunchedEffect(audio.playing) {
    while (audio.playing) {
      angle.animateTo(angle.value + 360f, tween(3_000, easing = LinearEasing))
      angle.snapTo(angle.value % 360f)
    }
  }

  Box {
    TvBox(onClick = { open = true }, modifier = Modifier.size(44.dp), shape = CircleShape, color = Color.Transparent, focusScale = 1.15f) {
      Box(Modifier.fillMaxSize().rotate(angle.value), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
          val r = size.minDimension / 2
          drawCircle(Color(0xFF0B0B0D), r)
          // Sillons
          listOf(0.92f, 0.82f, 0.72f, 0.62f).forEach { f -> drawCircle(Color(0x2EFFFFFF), r * f, style = Stroke(width = 1f)) }
          // Reflet
          drawArc(Color(0x22FFFFFF), -60f, 50f, useCenter = false, style = Stroke(width = 2f),
              topLeft = Offset(r * 0.18f, r * 0.18f), size = androidx.compose.ui.geometry.Size(r * 1.64f, r * 1.64f))
        }
        // Étiquette = pochette
        Box(Modifier.size(20.dp).clip(CircleShape).background(Pm.Red)) {
          if (!t.art.isNullOrBlank()) AsyncImage(t.art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        Box(Modifier.size(4.dp).clip(CircleShape).background(Color(0xFF0B0B0D)))
      }
    }

    if (open) {
      Popup(
          alignment = Alignment.TopEnd,
          offset = IntOffset(0, 140),
          onDismissRequest = { open = false },
          properties = PopupProperties(focusable = true),
      ) {
        val playFocus = remember { FocusRequester() }
        LaunchedEffect(Unit) { kotlinx.coroutines.delay(60); runCatching { playFocus.requestFocus() } }
        Column(
            Modifier.width(380.dp).background(Color(0xF7141418), RoundedCornerShape(18.dp)).padding(14.dp)
                // ▲ referme la barre (retour sur le vinyle)
                .onPreviewKeyEvent { e -> if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionUp) { open = false; true } else false },
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text(t.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
          Text(t.artist ?: audio.source, style = MaterialTheme.typography.labelMedium, color = Pm.Muted, maxLines = 1)
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Btn(PmIcons.Prev, "Précédent") { audio.previous() }
            Btn(if (audio.playing) PmIcons.Pause else PmIcons.Play, "Lecture / pause", main = true, modifier = Modifier.focusRequester(playFocus)) { audio.toggle() }
            Btn(PmIcons.Next, "Suivant") { audio.next() }
            Btn(PmIcons.Stop, "Arrêter") { open = false; audio.stop() }
            Btn(PmIcons.Open, "Ouvrir la lecture") { open = false; state.openNowPlaying() }
          }
        }
      }
    }
  }
}

@Composable
private fun Btn(icon: ImageVector, label: String, main: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) {
  val s = if (main) 54.dp else 46.dp
  TvBox(onClick = onClick, modifier = modifier.size(s), shape = CircleShape, color = if (main) Pm.Red else Color(0x24FFFFFF), focusScale = 1.12f) {
    Icon(icon, label, tint = Color.White, modifier = Modifier.align(Alignment.Center).size(20.dp))
  }
}
