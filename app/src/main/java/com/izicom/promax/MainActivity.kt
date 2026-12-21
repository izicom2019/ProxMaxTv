package com.izicom.promax

import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import androidx.compose.ui.semantics.clearAndSetSemantics
import android.os.Bundle
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.Key
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.izicom.promax.ui.screens.CrashDialog
import androidx.compose.ui.Modifier
import com.izicom.promax.ui.AppState
import com.izicom.promax.ui.Route
import com.izicom.promax.ui.screens.ActivationScreen
import com.izicom.promax.ui.screens.HomeScreen
import com.izicom.promax.ui.screens.MovieScreen
import com.izicom.promax.ui.screens.PlayerScreen
import com.izicom.promax.ui.screens.ProfilesScreen
import com.izicom.promax.ui.screens.SeriesScreen
import com.izicom.promax.ui.screens.SplashScreen
import com.izicom.promax.ui.screens.UpdateDialog
import com.izicom.promax.ui.theme.Pm
import com.izicom.promax.ui.theme.ProMaxTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    val app = application as ProMaxApp
    setContent {
      ProMaxTheme { TvCanvas { androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides com.izicom.promax.ui.FastScroll) {
        val state = remember { AppState(app) }
        // Vérification par adb : « am start -n …/com.izicom.promax.MainActivity --es section MOVIES »
        LaunchedEffect(Unit) { intent?.getStringExtra("section")?.let { state.homeSection = it.uppercase() } }
        // Vérifie les mises à jour GitHub une fois au lancement, sans bloquer l'app
        LaunchedEffect(Unit) { state.pendingUpdate = app.updater.check() }
        BackHandler(enabled = state.stack.size > 1) { state.back() }
        // Quitter l'app (Accueil, autre app, fermeture) : la musique s'arrête, rien en arrière-plan
        val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
        androidx.compose.runtime.DisposableEffect(owner) {
          val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) state.audio.stop()
            if (e == androidx.lifecycle.Lifecycle.Event.ON_DESTROY) state.audio.release()
          }
          owner.lifecycle.addObserver(obs)
          onDispose { owner.lifecycle.removeObserver(obs) }
        }
        // Avancement du profil courant, pour toutes les affiches
        LaunchedEffect(state.profile?.id) {
          val id = state.profile?.id ?: return@LaunchedEffect
          state.repo.store.progress(id).collect { state.progress = it }
        }
        LaunchedEffect(state.profile?.id) {
          val id = state.profile?.id ?: return@LaunchedEffect
          state.repo.store.favorites(id).collect { state.favorites = it }
        }
        LaunchedEffect(state.profile?.id) {
          val id = state.profile?.id ?: return@LaunchedEffect
          state.repo.store.followed(id).collect { m -> state.freshSeries = m.values.filter { it.fresh }.map { it.series.id }.toSet() }
        }
        // Séries suivies : nombre d'épisodes vérifié en fond (2 à la fois), une fois par lancement
        LaunchedEffect(state.profile?.id) {
          val id = state.profile?.id ?: return@LaunchedEffect
          kotlinx.coroutines.delay(8_000) // après le démarrage, pour ne pas le ralentir
          val src = state.repo.source ?: return@LaunchedEffect
          val list = state.repo.store.followed(id).first().values.take(40)
          val gate = kotlinx.coroutines.sync.Semaphore(2)
          kotlinx.coroutines.coroutineScope {
            list.forEach { f ->
              launch(kotlinx.coroutines.Dispatchers.IO) {
                gate.acquire()
                try {
                  val n = runCatching { src.seriesDetails(f.series).seasons.values.sumOf { it.size } }.getOrDefault(0)
                  if (n > 0) state.repo.store.checkedCount(id, f.series.id, n)
                } finally { gate.release() }
              }
            }
          }
        }
        val audioOn = state.audio.queue.isNotEmpty()
        val video = state.current is Route.Player || state.current is Route.Trailer
        Box(
            Modifier.fillMaxSize().background(Pm.Bg)
                // Box faible : l'app ne décrit plus son écran aux services d'accessibilité de la box
                // (ex. service du fabricant toujours actif), ce travail ralentissait chaque appui
                .then(if (com.izicom.promax.ui.Perf.lite) Modifier.clearAndSetSemantics { } else Modifier)
                .onPreviewKeyEvent { e ->
              if (e.type == KeyEventType.KeyDown) com.izicom.promax.ui.Perf.repeating = e.nativeKeyEvent.repeatCount > 0
              // Touches multimédia de la télécommande : pilotent la musique depuis n'importe quel écran
              if (!audioOn || video || e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
              when (e.key) {
                Key.MediaPlayPause, Key.MediaPlay, Key.MediaPause -> { state.audio.toggle(); true }
                Key.MediaNext -> { state.audio.next(); true }
                Key.MediaPrevious -> { state.audio.previous(); true }
                Key.MediaStop -> { state.audio.stop(); true }
                else -> false
              }
            },
        ) {
          // Chaque écran de la pile garde son état (rubrique, onglet, défilement) quand on revient dessus
          val holder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
          val r0 = state.current
          // Retour sur la sélection : on note chaque changement de profondeur de la pile
          val depthNow = state.stack.size
          var lastDepth by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(depthNow) }
          if (lastDepth != depthNow) { com.izicom.promax.ui.FocusMemory.onStackSize(lastDepth, depthNow); lastDepth = depthNow }
          androidx.compose.runtime.CompositionLocalProvider(com.izicom.promax.ui.FocusMemory.LocalDepth provides depthNow) {
          holder.SaveableStateProvider("${state.stack.size}:${r0::class.simpleName}") {
          when (val r = r0) {
            Route.Splash -> SplashScreen(state)
            Route.Activation -> ActivationScreen(state)
            Route.Profiles -> ProfilesScreen(state)
            Route.Home -> HomeScreen(state)
            is Route.SeriesDetail -> SeriesScreen(state, r.series)
            is Route.MovieDetail -> MovieScreen(state, r.movie)
            is Route.Player -> PlayerScreen(state, r)
            is Route.Trailer -> com.izicom.promax.ui.screens.TrailerScreen(state, r.youtubeIds, r.title, r.year)
          }
          }
          }
          // Fenêtre de mise à jour par-dessus n'importe quel écran (sauf le lecteur)
          // Rapport du dernier plantage (à envoyer en capture pour correction)
          var crash by remember { mutableStateOf(runCatching { java.io.File(app.filesDir, "crash.txt").takeIf { it.exists() }?.readText() }.getOrNull()) }
          crash?.let { text ->
            CrashDialog(text) {
              java.io.File(app.filesDir, "crash.txt").delete()
              crash = null
            }
          }
          state.pendingUpdate?.let { rel ->
            if (state.current !is Route.Player) UpdateDialog(state, rel)
          }
        }
      } }
      }
    }
  }
}

/**
 * Toile de référence 1280 × 720 (16:9), mise à l'échelle sur tout écran (720p, 1080p, 4K, densités variées) :
 * la mise en page est identique sur LDPlayer et sur la télé, sans débordement.
 */
@androidx.compose.runtime.Composable
private fun TvCanvas(content: @androidx.compose.runtime.Composable () -> Unit) {
  androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black)) {
    val scale = kotlin.math.min(constraints.maxWidth / 1280f, constraints.maxHeight / 720f)
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(scale, 1f),
    ) {
      Box(Modifier.align(androidx.compose.ui.Alignment.Center).size(1280.dp, 720.dp)) { content() }
    }
  }
}
