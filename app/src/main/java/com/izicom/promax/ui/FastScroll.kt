package com.izicom.promax.ui

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.BringIntoViewSpec
import kotlin.math.abs

/**
 * Défilement quand la sélection change à la télécommande : court (0,15 s) au lieu de l'animation
 * « ressort » par défaut, et sans animation quand une flèche est maintenue (les animations ne s'empilent plus).
 * Même calcul de distance que Compose : on ne défile que si l'élément sort de l'écran.
 */
@Suppress("DEPRECATION")
object FastScroll : BringIntoViewSpec {
  private val quick: AnimationSpec<Float> = tween(150, easing = FastOutSlowInEasing)
  private val instant: AnimationSpec<Float> = snap()

  override val scrollAnimationSpec: AnimationSpec<Float>
    get() = if (Perf.repeating || Perf.lite) instant else quick

  override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
    val trailing = offset + size
    return when {
      offset >= 0 && trailing <= containerSize -> 0f
      offset < 0 && trailing > containerSize -> 0f
      abs(offset) < abs(trailing - containerSize) -> offset
      else -> trailing - containerSize
    }
  }
}
