package com.izicom.promax.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.izicom.promax.ui.AppState
import com.izicom.promax.ui.theme.Pm
import kotlinx.coroutines.delay

/**
 * Mini-lecteur flottant (en bas à droite, au premier plan, sur tous les écrans) :
 * montre que la musique tourne et permet de la contrôler ou de l'arrêter.
 * Appui sur la pochette / le titre : retour à l'album en cours.
 */
@Composable
fun MiniPlayer(state: AppState, focus: androidx.compose.ui.focus.FocusRequester) {
  val audio = state.audio
  val t = audio.current ?: return
  LaunchedEffect(Unit) { while (true) { audio.tick(); delay(500) } }
  Box(Modifier.fillMaxSize()) {
    val fm = androidx.compose.ui.platform.LocalFocusManager.current
    Row(
        Modifier.onPreviewKeyEvent { e ->
              // ▲ depuis le mini-lecteur : retour dans la page
              if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionUp) { fm.moveFocus(androidx.compose.ui.focus.FocusDirection.Up); true } else false
            }
            .align(Alignment.BottomEnd).padding(end = 32.dp, bottom = 22.dp).width(560.dp).height(84.dp)
            .clip(RoundedCornerShape(18.dp)).background(Color(0xF2141418)).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      TvBox(onClick = { state.openNowPlaying() }, modifier = Modifier.weight(1f).focusRequester(focus).fillMaxHeight().padding(vertical = 8.dp), color = Color.Transparent, focusScale = 1.02f) {
        Row(Modifier.fillMaxSize().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          Box(Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)).background(Pm.Surface)) {
            if (!t.art.isNullOrBlank()) AsyncImage(t.art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
          }
          Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(t.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(t.artist ?: audio.source, style = MaterialTheme.typography.labelMedium, color = Pm.Muted, maxLines = 1)
            val d = audio.durationMs
            Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x33FFFFFF))) {
              Box(Modifier.fillMaxWidth(if (d > 0) (audio.positionMs.toFloat() / d).coerceIn(0f, 1f) else 0f).height(3.dp).background(Pm.Red))
            }
          }
        }
      }
      Btn(if (audio.playing) PmIcons.Pause else PmIcons.Play, "Lecture / pause", main = true) { audio.toggle() }
      Btn(PmIcons.Next, "Suivant") { audio.next() }
      Btn(PmIcons.Close, "Arrêter la musique") { audio.stop() }
    }
  }
}

@Composable
private fun Btn(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, main: Boolean = false, onClick: () -> Unit) {
  val s = if (main) 50.dp else 42.dp
  TvBox(onClick = onClick, modifier = Modifier.size(s), shape = CircleShape, color = if (main) Pm.Red else Color(0x24FFFFFF), focusScale = 1.12f) {
    Icon(icon, label, tint = Color.White, modifier = Modifier.align(Alignment.Center).size(20.dp))
  }
}
