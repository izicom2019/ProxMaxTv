package com.izicom.promax.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.izicom.promax.R

/** Fond "mur d'affiches" + dégradé noir, utilisé au démarrage et à l'activation. */
@Composable
fun PosterBackdrop(leftHeavy: Boolean) {
  Box(Modifier.fillMaxSize()) {
    Image(
        painterResource(R.drawable.bg_posters),
        contentDescription = null,
        modifier = Modifier.fillMaxSize(),
        contentScale = ContentScale.Crop,
    )
    // Dégradé du bas
    Box(
        Modifier.fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0f to Color(0x330A0A0A),
                    0.55f to Color(0x8C0A0A0A),
                    1f to Color(0xF20A0A0A),
                )))
    // Dégradé de gauche (écran d'activation : le texte est à gauche)
    if (leftHeavy) {
      Box(
          Modifier.fillMaxSize()
              .background(
                  Brush.horizontalGradient(
                      0f to Color(0xF20A0A0A),
                      0.4f to Color(0x990A0A0A),
                      0.75f to Color(0x1A0A0A0A),
                      1f to Color(0x590A0A0A),
                  )))
    }
  }
}
