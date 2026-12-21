package com.izicom.promax.ui.components

import androidx.compose.foundation.background
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.izicom.promax.R
import com.izicom.promax.ui.Perf
import com.izicom.promax.ui.theme.Pm
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Décors intégrés : utilisés quand le serveur ne fournit pas d'image, pour que le fond ne soit jamais vide. */
val BACKDROPS = listOf(R.drawable.bd_0, R.drawable.bd_1, R.drawable.bd_2, R.drawable.bd_3, R.drawable.bd_4, R.drawable.bd_5, R.drawable.bd_6, R.drawable.bd_7)

enum class Scrim { LEFT, HEAVY, BOTTOM }

/**
 * Fond plein écran : image (affiche du serveur ou décor intégré) + voiles noirs.
 * LEFT = texte à gauche lisible ; HEAVY = listes ; BOTTOM = démarrage.
 */
/**
 * Fond des fiches Film / Série.
 * Vraie image de fond (paysage) si le serveur en donne une ; sinon plus d'affiche étirée :
 * un voile de couleurs tiré de l'affiche (décodée en 16×24 px puis agrandie = flou doux, très léger),
 * assombri, l'affiche nette restant affichée comme une jaquette.
 */
@Composable
fun DetailBackdrop(backdrop: String?, poster: String?, fallback: Int) {
  if (!backdrop.isNullOrBlank() && backdrop != poster) { Backdrop(backdrop, fallback, Scrim.LEFT); return }
  val ctx = androidx.compose.ui.platform.LocalContext.current
  Box(Modifier.fillMaxSize().background(Pm.Bg)) {
    if (!poster.isNullOrBlank()) {
      val req = remember(poster) { coil3.request.ImageRequest.Builder(ctx).data(poster).size(16, 24).build() }
      AsyncImage(req, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = 0.55f,
          filterQuality = androidx.compose.ui.graphics.FilterQuality.High)
    }
    Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color(0xF207070A), 0.55f to Color(0xB307070A), 1f to Color(0x6607070A))))
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0xD907070A), 0.25f to Color.Transparent, 0.7f to Color.Transparent, 1f to Pm.Bg)))
  }
}

@Composable
fun Backdrop(image: String?, fallback: Int, scrim: Scrim = Scrim.LEFT) {
  // Le voile du haut (lisibilité du menu) est fusionné dans le dégradé vertical de chaque mode :
  // un calque plein écran de moins à dessiner à chaque image.
  val heavyLite = Perf.lite && scrim == Scrim.HEAVY
  Box(Modifier.fillMaxSize().background(Pm.Bg)) {
    // HEAVY en mode léger : l'image serait presque invisible sous le voile → fond uni, rien d'autre
    if (!heavyLite) {
      AsyncImage(
          model = if (image.isNullOrBlank()) BACKDROPS[fallback.mod(BACKDROPS.size)] else image,
          contentDescription = null,
          modifier = Modifier.fillMaxSize(),
          contentScale = ContentScale.Crop,
      )
    }
    when (scrim) {
      Scrim.LEFT -> {
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color(0xF507070A), 0.38f to Color(0xC707070A), 0.7f to Color(0x4007070A), 1f to Color(0x7307070A))))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0xD907070A), 0.22f to Color.Transparent, 0.38f to Color.Transparent, 0.75f to Color(0xD907070A), 1f to Pm.Bg)))
      }
      Scrim.HEAVY -> if (!heavyLite) Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0xF707070A), 0.22f to Color(0xCC07070A), 1f to Color(0xCC07070A))))
      Scrim.BOTTOM -> Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0xE007070A), 0.22f to Color(0x5907070A), 0.5f to Color(0x8C07070A), 1f to Color(0xFA07070A))))
    }
  }
}

/** Panneau "verre dépoli" (fond sombre translucide, bord léger). */
@Composable
fun Glass(modifier: Modifier = Modifier, radius: Dp = 20.dp, padding: Dp = 14.dp, content: @Composable ColumnScope.() -> Unit) {
  Column(
      modifier
          .clip(RoundedCornerShape(radius))
          .background(Color(0xB8121216))
          .padding(padding),
      content = content,
  )
}

/** Bouton pilule avec icône (style maquette V2). */
@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    primary: Boolean = false,
    height: Dp = 48.dp,
) {
  TvBox(
      onClick = onClick,
      modifier = modifier.height(height),
      shape = RoundedCornerShape(height / 2),
      color = if (primary) Pm.Red else Color(0x26FFFFFF),
      focusedColor = if (primary) Pm.Red else Color(0x4DFFFFFF),
      focusScale = 1.06f,
  ) {
    Row(Modifier.align(Alignment.Center).padding(horizontal = 22.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      if (icon != null) Icon(icon, null, tint = Color.White, modifier = Modifier.size(20.dp))
      Text(text, style = MaterialTheme.typography.labelLarge, color = Color.White, maxLines = 1)
    }
  }
}

/** Bouton rond à icône seule. */
@Composable
fun RoundIcon(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 44.dp, primary: Boolean = false) {
  TvBox(onClick = onClick, modifier = modifier.size(size), shape = CircleShape, color = if (primary) Pm.Red else Color(0x26FFFFFF), focusedColor = Pm.Red, focusScale = 1.1f) {
    Icon(icon, label, tint = Color.White, modifier = Modifier.align(Alignment.Center).size(size * 0.46f))
  }
}

/** Menu du haut (remplace la barre de gauche). */
@Composable
fun <T> TopNav(
    items: List<T>,
    label: (T) -> String,
    current: T?,
    onSelect: (T) -> Unit,
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    avatar: Int,
    modifier: Modifier = Modifier,
    currentFocus: androidx.compose.ui.focus.FocusRequester? = null,
    extra: (@Composable () -> Unit)? = null,
    /** ▼ depuis n'importe quel élément du menu : va directement au contenu de la page. */
    contentFocus: androidx.compose.ui.focus.FocusRequester? = null,
    /** Élément affiché en grande pastille blanche (raccourci YouTube). */
    pill: (T) -> Boolean = { false },
) {
  // Bandeau opaque en dégradé : le contenu qui défile passe dessous sans se mélanger au menu
  Row(
      modifier
          .fillMaxWidth()
          .height(108.dp)
          // Opaque sous le menu, fondu seulement sous la ligne : le texte qui défile ne se voit plus derrière
          .background(androidx.compose.ui.graphics.Brush.verticalGradient(0f to Pm.Bg, 0.74f to Pm.Bg, 1f to Color.Transparent))
          .padding(start = 40.dp, end = 40.dp, bottom = 28.dp)
          .then(if (contentFocus != null) Modifier.focusProperties { down = contentFocus } else Modifier),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Logo(32.dp)
    Text("ProMax", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(end = 14.dp))
    items.forEach { item ->
      val sel = item == current
      if (pill(item)) {
        TvBox(
            onClick = { onSelect(item) },
            modifier = Modifier.padding(horizontal = 4.dp).height(42.dp),
            shape = RoundedCornerShape(21.dp),
            color = Color.White,
            focusedColor = Color.White,
            focusScale = 1.08f,
        ) {
          Row(Modifier.align(Alignment.Center).padding(start = 10.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            YoutubeLogo()
            Text(label(item), style = MaterialTheme.typography.titleSmall, color = Color(0xFF0F0F0F), fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, maxLines = 1)
          }
        }
        return@forEach
      }
      TvBox(
          onClick = { onSelect(item) },
          modifier = Modifier.height(38.dp).then(
              if (sel && currentFocus != null) Modifier.focusRequester(currentFocus) else Modifier),
          shape = RoundedCornerShape(19.dp),
          color = if (sel) Color(0x29FFFFFF) else Color.Transparent,
          focusedColor = Color(0x4DFFFFFF),
          focusScale = 1.05f,
      ) {
        Text(
            label(item),
            style = MaterialTheme.typography.labelLarge,
            color = if (sel) Color.White else Pm.Soft,
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 14.dp),
            maxLines = 1,
        )
      }
    }
    Box(Modifier.weight(1f))
    extra?.invoke()
    RoundIcon(PmIcons.Search, "Rechercher", onSearch, size = 40.dp)
    RoundIcon(PmIcons.Settings, "Paramètres", onSettings, size = 40.dp)
    Text(SimpleDateFormat("HH:mm", Locale.FRANCE).format(Date()), style = MaterialTheme.typography.labelLarge, color = Pm.Soft, modifier = Modifier.padding(horizontal = 6.dp))
    Avatar(avatar, Modifier.size(38.dp).clip(CircleShape))
  }
}

/** Logo YouTube dessiné (rectangle rouge arrondi + triangle blanc). */
@Composable
fun YoutubeLogo(modifier: Modifier = Modifier) {
  androidx.compose.foundation.Canvas(modifier.size(30.dp, 21.dp)) {
    drawRoundRect(Color(0xFFFF0000), cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height * 0.28f))
    val p = androidx.compose.ui.graphics.Path().apply {
      moveTo(size.width * 0.40f, size.height * 0.28f)
      lineTo(size.width * 0.66f, size.height * 0.50f)
      lineTo(size.width * 0.40f, size.height * 0.72f)
      close()
    }
    drawPath(p, Color.White)
  }
}

/** Carte paysage (Continuer à regarder, épisodes). */
@Composable
fun LandscapeCard(
    title: String,
    subtitle: String?,
    image: String?,
    fallback: Int,
    onClick: () -> Unit,
    progress: Float? = null,
    width: Dp = 250.dp,
    modifier: Modifier = Modifier,
    badge: String? = null,
) {
  Column(modifier.width(width), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    TvBox(onClick = onClick, modifier = Modifier.width(width).height(width * 0.56f), shape = RoundedCornerShape(12.dp), color = Pm.Surface) {
      AsyncImage(if (image.isNullOrBlank()) BACKDROPS[fallback.mod(BACKDROPS.size)] else image, title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
      if (badge != null) {
        Text(badge, style = MaterialTheme.typography.labelSmall, color = Color.White, maxLines = 1,
            modifier = Modifier.align(Alignment.TopStart).padding(6.dp).background(Pm.Red, RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp))
      }
      if (progress != null) {
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color(0x99000000))) {
          Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(4.dp).background(Pm.Red))
        }
      }
    }
    Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
    if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.labelMedium, color = Pm.Muted, maxLines = 1)
  }
}

/** Petite étiquette (16+, HD, EN DIRECT…). */
@Composable
fun Tag(text: String, filled: Boolean = false) {
  Text(
      text,
      style = MaterialTheme.typography.labelMedium,
      color = Color.White,
      modifier =
          Modifier.clip(RoundedCornerShape(6.dp))
              .background(if (filled) Pm.Red else Color(0x26FFFFFF))
              .padding(horizontal = 8.dp, vertical = 3.dp),
  )
}

/** Bloc titre de page : "Films", "Séries"… */
@Composable
fun PageTitle(text: String, modifier: Modifier = Modifier) {
  Text(text, style = MaterialTheme.typography.headlineMedium, modifier = modifier.widthIn(min = 0.dp))
}

@Composable
fun Overlay(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
  Box(modifier.fillMaxSize().background(Color(0xB307070A)), contentAlignment = Alignment.Center, content = content)
}
