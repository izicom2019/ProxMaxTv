package com.izicom.promax.ui.screens

import com.izicom.promax.ui.components.Backdrop
import com.izicom.promax.ui.components.Scrim
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.izicom.promax.data.local.LocalStore
import com.izicom.promax.data.model.Profile
import com.izicom.promax.ui.AppState
import com.izicom.promax.ui.Route
import com.izicom.promax.ui.components.Avatar
import com.izicom.promax.ui.components.Avatars
import com.izicom.promax.ui.components.PmButton
import com.izicom.promax.ui.components.TvBox
import com.izicom.promax.ui.theme.Pm
import kotlinx.coroutines.launch

@Composable
fun ProfilesScreen(state: AppState) {
  val profiles by state.repo.store.profiles.collectAsState(initial = LocalStore.DEFAULT_PROFILES)
  var editing by remember { mutableStateOf(false) }
  var askPin by remember { mutableStateOf<Profile?>(null) }
  // Réglages d'un profil protégé : son code PIN d'abord
  var askEditPin by remember { mutableStateOf<Profile?>(null) }
  var edit by remember { mutableStateOf<Profile?>(null) }
  val scope = rememberCoroutineScope()
  val first = remember { FocusRequester() }

  fun open(p: Profile) {
    state.profile = p
    state.reset(Route.Home)
  }

  LaunchedEffect(Unit) { runCatching { first.requestFocus() } }

  Box(Modifier.fillMaxSize()) {
    Backdrop(null, fallback = 5, scrim = Scrim.HEAVY)
    Column(
        Modifier.align(Alignment.Center),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(48.dp),
    ) {
      Text(if (editing) "Gérer les profils" else "Qui regarde ?", style = MaterialTheme.typography.displaySmall)
      Row(horizontalArrangement = Arrangement.spacedBy(36.dp)) {
        profiles.forEachIndexed { i, p ->
          ProfileTile(
              p,
              modifier = if (i == 0) Modifier.focusRequester(first) else Modifier,
              onClick = {
                when {
                  editing -> if (p.pin != null) askEditPin = p else edit = p
                  p.pin != null -> askPin = p
                  else -> open(p)
                }
              },
          )
        }
        if (profiles.size < 6) {
          AddTile {
            scope.launch {
              val id = "p" + System.currentTimeMillis()
              state.repo.store.saveProfile(Profile(id, "Profil ${profiles.size + 1}", avatar = profiles.size % Avatars.all.size))
            }
          }
        }
      }
      PmButton(if (editing) "Terminé" else "Gérer les profils", onClick = { editing = !editing })
    }

    askPin?.let { p ->
      PinDialog(
          title = "Code PIN de ${p.name}",
          onDone = { pin ->
            if (pin == p.pin) {
              askPin = null
              open(p)
              true
            } else false
          },
          onCancel = { askPin = null },
      )
    }
    askEditPin?.let { p ->
      PinDialog(
          title = "Code PIN de ${p.name}",
          onDone = { pin -> if (pin == p.pin) { askEditPin = null; edit = p; true } else false },
          onCancel = { askEditPin = null },
      )
    }
    edit?.let { p -> ProfileEditor(state, p, onClose = { edit = null }) }
  }
}

@Composable
private fun ProfileTile(p: Profile, modifier: Modifier, onClick: () -> Unit) {
  Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
    TvBox(onClick = onClick, modifier = modifier.size(150.dp), shape = RoundedCornerShape(26.dp), focusScale = 1.08f) {
      Avatar(p.avatar, Modifier.fillMaxSize())
      if (p.pin != null) {
        Box(
            Modifier.align(Alignment.TopEnd).padding(10.dp).size(40.dp, 26.dp).clip(RoundedCornerShape(13.dp)).background(Pm.Bg),
            contentAlignment = Alignment.Center,
        ) {
          Text("PIN", style = MaterialTheme.typography.labelMedium, color = Pm.Text)
        }
      }
    }
    Text(p.name, style = MaterialTheme.typography.titleMedium)
    Text(if (p.kids) "Enfants" else "Adulte", style = MaterialTheme.typography.labelMedium, color = Pm.Muted)
  }
}

@Composable
private fun AddTile(onClick: () -> Unit) {
  Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
    TvBox(onClick = onClick, modifier = Modifier.size(150.dp), shape = RoundedCornerShape(26.dp), color = Pm.Focus) {
      Text("+", style = MaterialTheme.typography.displaySmall, modifier = Modifier.align(Alignment.Center))
    }
    Text("Ajouter", style = MaterialTheme.typography.titleMedium)
    Text("Nouveau profil", style = MaterialTheme.typography.labelMedium, color = Pm.Muted)
  }
}

/** Réglages d'un profil : avatar, mode enfant, code PIN, suppression. */
@Composable
private fun ProfileEditor(state: AppState, p: Profile, onClose: () -> Unit) {
  val scope = rememberCoroutineScope()
  var cur by remember { mutableStateOf(p) }
  var settingPin by remember { mutableStateOf(false) }
  fun save(n: Profile) {
    cur = n
    scope.launch { state.repo.store.saveProfile(n) }
  }
  Box(Modifier.fillMaxSize().background(Color(0xE60A0A0A)), contentAlignment = Alignment.Center) {
    Column(
        Modifier.background(Pm.Surface, RoundedCornerShape(20.dp)).padding(36.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Avatar(cur.avatar, Modifier.size(120.dp).clip(RoundedCornerShape(22.dp)))
      Text(cur.name, style = MaterialTheme.typography.headlineMedium)
      Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        PmButton("Changer d'avatar", onClick = { save(cur.copy(avatar = (cur.avatar + 1) % Avatars.all.size)) })
        PmButton(if (cur.kids) "Profil enfant : oui" else "Profil enfant : non", onClick = { save(cur.copy(kids = !cur.kids)) })
      }
      Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        PmButton(if (cur.pin == null) "Ajouter un code PIN" else "Retirer le code PIN", onClick = {
          if (cur.pin == null) settingPin = true else save(cur.copy(pin = null))
        })
        PmButton("Supprimer", onClick = {
          scope.launch { state.repo.store.deleteProfile(cur.id) }
          onClose()
        })
        PmButton("Fermer", onClick = onClose, primary = true)
      }
    }
    if (settingPin) {
      PinDialog("Nouveau code PIN (4 chiffres)", onDone = { pin -> save(cur.copy(pin = pin)); settingPin = false; true }, onCancel = { settingPin = false })
    }
  }
}

/**
 * Saisie d'un code PIN à 4 chiffres (touches chiffrées de la télécommande ou pavé à l'écran).
 * [onDone] renvoie false si le code est faux : la saisie est alors effacée.
 */
@Composable
fun PinDialog(title: String, onDone: (String) -> Boolean, onCancel: () -> Unit) {
  var pin by remember { mutableStateOf("") }
  var wrong by remember { mutableStateOf(false) }
  val first = remember { FocusRequester() }
  fun add(c: Char) {
    wrong = false
    pin += c
    if (pin.length == 4) {
      if (!onDone(pin)) wrong = true
      pin = ""
    }
  }
  LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
  Box(
      Modifier.fillMaxSize().background(Color(0xF00A0A0A)).onPreviewKeyEvent { e ->
        if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        val d = (e.key.nativeKeyCode - Key.Zero.nativeKeyCode).takeIf { it in 0..9 }
        if (d != null) { add('0' + d); true } else false
      },
      contentAlignment = Alignment.Center,
  ) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
      Text(title, style = MaterialTheme.typography.headlineMedium)
      Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        repeat(4) { i ->
          Box(Modifier.size(22.dp).clip(CircleShape).background(if (i < pin.length) Pm.Text else Pm.Focus))
        }
      }
      if (wrong) Text("Code incorrect", color = Pm.RedText)
      listOf("123", "456", "789", "←0✕").forEachIndexed { r, line ->
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          line.forEachIndexed { c, k ->
            TvBox(
                onClick = {
                  when (k) {
                    '←' -> pin = pin.dropLast(1)
                    '✕' -> onCancel()
                    else -> add(k)
                  }
                },
                modifier = Modifier.size(80.dp, 60.dp).let { if (r == 0 && c == 0) it.focusRequester(first) else it },
            ) {
              Text(k.toString(), style = MaterialTheme.typography.titleLarge, modifier = Modifier.align(Alignment.Center))
            }
          }
        }
      }
    }
  }
}
