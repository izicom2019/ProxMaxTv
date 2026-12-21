package com.izicom.promax.ui

import androidx.compose.runtime.compositionLocalOf

/**
 * Règle générale : au retour sur un écran (touche Retour), la sélection revient sur l'élément
 * qu'on avait validé pour en partir (affiche, chaîne, bouton…), partout dans l'app.
 * Chaque TvBox validé est noté pour la profondeur de pile en cours ; au retour, celui qui correspond reprend le focus.
 */
object FocusMemory {
  /** Profondeur de l'écran dans la pile (fournie par MainActivity). */
  val LocalDepth = compositionLocalOf { 0 }
  /** Profondeur → clé de position du dernier élément validé à cette profondeur. */
  val clicked = mutableMapOf<Int, Int>()
  /** Dernier retour : profondeur atteinte et heure (le focus n'est rendu que juste après un retour). */
  var returnDepth = -1
  var returnedAt = 0L

  fun onStackSize(old: Int, new: Int) {
    if (new < old) { returnDepth = new; returnedAt = android.os.SystemClock.uptimeMillis() }
    else if (new > old) clicked.keys.removeAll { it > old } // écrans plus profonds : nouveaux
  }

  fun shouldRestore(depth: Int, key: Int): Boolean =
      clicked[depth] == key && returnDepth == depth && android.os.SystemClock.uptimeMillis() - returnedAt < 2_000
}
