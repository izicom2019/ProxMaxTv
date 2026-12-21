package com.izicom.promax.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.izicom.promax.ui.Perf
import com.izicom.promax.ui.theme.Pm

/**
 * Brique de base de toute l'interface TV : un bloc qui prend le focus de la télécommande,
 * s'agrandit légèrement et affiche un contour blanc quand il est sélectionné.
 */
@Composable
fun TvBox(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(14.dp),
    color: Color = Pm.Raised,
    focusedColor: Color = Pm.Focus,
    focusScale: Float = 1.05f,
    onLongClick: (() -> Unit)? = null,
    content: @Composable BoxScope.(focused: Boolean) -> Unit,
) {
  val source = remember { MutableInteractionSource() }
  val focused by source.collectIsFocusedAsState()
  // Règle générale « retour sur la sélection » (voir FocusMemory)
  val depth = com.izicom.promax.ui.FocusMemory.LocalDepth.current
  val ckey = androidx.compose.runtime.currentCompositeKeyHash
  val back = remember { androidx.compose.ui.focus.FocusRequester() }
  val click = { com.izicom.promax.ui.FocusMemory.clicked[depth] = ckey; onClick() }
  androidx.compose.runtime.LaunchedEffect(Unit) {
    if (!com.izicom.promax.ui.FocusMemory.shouldRestore(depth, ckey)) return@LaunchedEffect
    repeat(6) {
      kotlinx.coroutines.delay(70)
      if (runCatching { back.requestFocus(); true }.getOrDefault(false)) { com.izicom.promax.ui.FocusMemory.returnDepth = -1; return@LaunchedEffect }
    }
  }
  val target = if (focused) focusScale else 1f
  // Box faible : zoom instantané (une animation redessine la carte une vingtaine de fois)
  // Zoom vif (0,12 s, sans effet ressort) ; instantané en mode léger
  val scale = if (Perf.lite) target else animateFloatAsState(target, androidx.compose.animation.core.tween(120), label = "focus").value
  Box(
      modifier =
          modifier
              .scale(scale)
              // Repère de sélection unique dans toute l'app : halo + cadre rouge ProMax
              // (halo coupé en mode léger : les ombres colorées saturent les petits GPU, le cadre rouge suffit)
              .then(if (focused && !Perf.lite) Modifier.shadow(14.dp, shape, ambientColor = Pm.Red, spotColor = Pm.Red) else Modifier)
              .clip(shape)
              .background(if (focused) focusedColor else color)
              .border(3.dp, if (focused) Pm.Red else Color.Transparent, shape)
              // Appui long sur OK (télécommande) ou long toucher : action secondaire (ex. favori)
              .then(
                  if (onLongClick == null) Modifier.clickable(interactionSource = source, indication = null, onClick = click)
                  else Modifier.combinedClickable(interactionSource = source, indication = null, onClick = click, onLongClick = onLongClick)
              )
              .focusRequester(back),
  ) {
    content(focused)
  }
}

/** Bouton "pilule". [primary] = rouge plein (action principale). */
@Composable
fun PmButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = false) {
  TvBox(
      onClick = onClick,
      modifier = modifier.height(46.dp),
      shape = RoundedCornerShape(23.dp),
      color = if (primary) Pm.Red else Pm.Raised,
      focusedColor = if (primary) Pm.Red else Pm.Focus,
  ) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = Color.White,
        modifier = Modifier.align(Alignment.Center).padding(horizontal = 22.dp),
    )
  }
}

/** Petite puce sélectionnable (saisons, plages d'épisodes, pistes...). */
@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
  TvBox(
      onClick = onClick,
      modifier = modifier.height(38.dp),
      shape = RoundedCornerShape(10.dp),
      color = if (selected) Pm.Text else Pm.Raised,
      focusedColor = if (selected) Pm.Text else Pm.Focus,
  ) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = if (selected) Pm.Bg else Pm.Text,
        modifier = Modifier.align(Alignment.Center).padding(horizontal = 14.dp),
    )
  }
}

/** Affiche de film/série avec titre dessous. */
@Composable
fun PosterCard(
    title: String,
    image: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    progress: Float? = null,
    width: Dp = 150.dp,
    height: Dp = 222.dp,
    /** false = affiche seule (grilles Films/Séries) : le titre de la sélection est affiché une fois en haut. */
    showText: Boolean = true,
    /** Étiquette rouge en haut de l'affiche (ex. « Nouvel épisode »). */
    badge: String? = null,
) {
  // Accessibilité : une seule description par affiche (au lieu d'un élément par texte / image)
  Column(modifier.width(width).clearAndSetSemantics { contentDescription = title }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
    TvBox(onClick = onClick, modifier = Modifier.width(width).height(height), color = Pm.Surface) {
      Placeholder(title, Modifier.fillMaxSize())
      if (!image.isNullOrBlank()) {
        // Affiche en échec (serveur saturé à l'ouverture de la grille) : on la redemande
        // jusqu'à 3 fois, au lieu d'attendre qu'on quitte puis revienne sur l'écran.
        var attempt by remember(image) { mutableIntStateOf(0) }
        val scope = rememberCoroutineScope()
        key(attempt) {
          AsyncImage(
              model = smallPoster(image),
              contentDescription = null,
              modifier = Modifier.fillMaxSize(),
              contentScale = ContentScale.Crop,
              onError = { if (attempt < 3) scope.launch { delay(1500L * (attempt + 1)); attempt++ } },
          )
        }
      }
      if (badge != null) {
        Text(badge, style = MaterialTheme.typography.labelSmall, color = Color.White, maxLines = 1,
            modifier = Modifier.align(Alignment.TopStart).padding(6.dp).background(Pm.Red, RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp))
      }
      if (progress != null) {
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(5.dp).background(Color(0x99000000))) {
          Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(5.dp).background(Pm.Red))
        }
      }
    }
    if (showText) Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (showText && subtitle != null) {
      Text(subtitle, style = MaterialTheme.typography.labelMedium, color = Pm.Muted, maxLines = 1)
    }
  }
}

/** Fond de secours quand l'affiche manque : initiale du titre sur une couleur stable. */
@Composable
fun Placeholder(title: String, modifier: Modifier = Modifier) {
  val colors = listOf(0xFF3A1E22, 0xFF2B2430, 0xFF1F2A26, 0xFF2A2022, 0xFF3A2E26, 0xFF2E2226)
  val c = Color(colors[(title.hashCode() and 0x7fffffff) % colors.size])
  Box(modifier.background(c), contentAlignment = Alignment.Center) {
    Text(title.take(1).uppercase(), style = MaterialTheme.typography.displaySmall, color = Pm.Soft)
  }
}

/** Logo ProMax : anneau rouge + triangle blanc (dessiné, aucune image nécessaire). */
@Composable
fun Logo(size: Dp, modifier: Modifier = Modifier) {
  Canvas(modifier.size(size)) {
    val s = this.size.minDimension
    drawCircle(Pm.Red, radius = s * 0.42f, style = Stroke(width = s * 0.09f))
    val p =
        Path().apply {
          moveTo(s * 0.42f, s * 0.32f)
          lineTo(s * 0.70f, s * 0.50f)
          lineTo(s * 0.42f, s * 0.68f)
          close()
        }
    drawPath(p, Pm.Text)
  }
}

/** Galerie d'avatars dessinés (pas de photos) : couleur de fond, peau, coiffure, haut. */
object Avatars {
  data class Look(val bg: Color, val skin: Color, val hair: Color, val shirt: Color, val style: Int)

  val all =
      listOf(
          Look(Pm.Red, Color(0xFFC99A72), Color(0xFF1F1A17), Pm.Text, 0),
          Look(Color(0xFF6E5A8C), Color(0xFFE2B897), Color(0xFF3B2418), Color(0xFFF2C14E), 1),
          Look(Color(0xFF2F8F6B), Color(0xFFF0C9A6), Pm.Red, Color(0xFF4FA3E0), 2),
          Look(Color(0xFF5C5C62), Color(0xFFB8B8BE), Color(0xFFB8B8BE), Pm.Faint, 3),
          Look(Color(0xFF2E5C8A), Color(0xFF8D5A3B), Color(0xFF111111), Color(0xFFE8434D), 0),
          Look(Color(0xFFB86B1E), Color(0xFFF3D2B3), Color(0xFFD9A441), Color(0xFF2F8F6B), 1),
      )
}

@Composable
fun Avatar(index: Int, modifier: Modifier = Modifier) {
  val a = Avatars.all[index.mod(Avatars.all.size)]
  Canvas(modifier.background(a.bg)) {
    val w = size.width
    val h = size.height
    // buste
    drawOval(a.shirt, topLeft = Offset(w * 0.16f, h * 0.66f), size = androidx.compose.ui.geometry.Size(w * 0.68f, h * 0.6f))
    // cou + tête
    drawRect(a.skin, topLeft = Offset(w * 0.44f, h * 0.55f), size = androidx.compose.ui.geometry.Size(w * 0.12f, h * 0.14f))
    drawCircle(a.skin, radius = w * 0.19f, center = Offset(w * 0.5f, h * 0.42f))
    // cheveux selon le style
    when (a.style) {
      0 -> drawArc(a.hair, 180f, 180f, true, Offset(w * 0.31f, h * 0.22f), androidx.compose.ui.geometry.Size(w * 0.38f, h * 0.3f))
      1 -> {
        drawArc(a.hair, 180f, 180f, true, Offset(w * 0.29f, h * 0.2f), androidx.compose.ui.geometry.Size(w * 0.42f, h * 0.34f))
        drawRect(a.hair, Offset(w * 0.29f, h * 0.36f), androidx.compose.ui.geometry.Size(w * 0.07f, h * 0.28f))
        drawRect(a.hair, Offset(w * 0.64f, h * 0.36f), androidx.compose.ui.geometry.Size(w * 0.07f, h * 0.28f))
      }
      2 -> {
        drawArc(a.hair, 180f, 180f, true, Offset(w * 0.30f, h * 0.2f), androidx.compose.ui.geometry.Size(w * 0.40f, h * 0.3f))
        drawRect(a.hair, Offset(w * 0.30f, h * 0.34f), androidx.compose.ui.geometry.Size(w * 0.54f, h * 0.04f))
      }
      else -> Unit
    }
    // yeux
    drawCircle(Color(0xFF1A1A1A), radius = w * 0.02f, center = Offset(w * 0.43f, h * 0.44f))
    drawCircle(Color(0xFF1A1A1A), radius = w * 0.02f, center = Offset(w * 0.57f, h * 0.44f))
  }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
  Text(text, style = MaterialTheme.typography.titleLarge, modifier = modifier.padding(bottom = 10.dp))
}

@Composable
fun LiveDot() {
  Box(Modifier.size(8.dp).clip(CircleShape).background(Pm.Live))
}

@Composable
fun HSpace(w: Dp) = Spacer(Modifier.width(w))

@Composable
fun VSpace(h: Dp) = Spacer(Modifier.height(h))

@Composable
fun Centered(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
  Row(modifier, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) { content() }
}


/** Marge intérieure des rangées / grilles : la carte sélectionnée grossit sans être coupée à gauche. */
val BLEED = 16.dp

/**
 * Élargit la rangée de [BLEED] vers la gauche (dans la marge de l'écran) ; avec contentPadding start = BLEED,
 * le 1er élément reste aligné sur les titres mais a la place de grossir au focus.
 */
fun Modifier.bleed(): Modifier = this.layout { m, c ->
  val e = BLEED.roundToPx()
  val cc = if (c.hasBoundedWidth) c.copy(minWidth = c.minWidth, maxWidth = c.maxWidth + e) else c
  val p = m.measure(cc)
  layout((p.width - e).coerceAtLeast(0), p.height) { p.place(-e, 0) }
}


/**
 * Affiche TMDB en petite taille (342 px de large) : les affiches sont montrées en ~210×315 px,
 * inutile de télécharger et décoder la version d'origine (très lourd sur les box faibles).
 */
fun smallPoster(url: String): String =
    if ("image.tmdb.org/t/p/" in url) url.replace(Regex("/t/p/[^/]+/"), "/t/p/w342/") else url
