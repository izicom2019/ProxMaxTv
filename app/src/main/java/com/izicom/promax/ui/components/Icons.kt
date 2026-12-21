package com.izicom.promax.ui.components

import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color

/** Icônes au trait, dessinées à partir de tracés SVG simples (pas d'emoji, pas d'images). */
object PmIcons {
  private fun icon(name: String, vararg paths: String): ImageVector =
      ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
          .apply {
            paths.forEach {
              addPath(
                  pathData = addPathNodes(it),
                  fill = null,
                  stroke = SolidColor(Color.White),
                  strokeLineWidth = 2f,
                  strokeLineCap = StrokeCap.Round,
                  strokeLineJoin = StrokeJoin.Round,
              )
            }
          }
          .build()

  val Home = icon("home", "M3 11l9-7 9 7v9a1 1 0 0 1-1 1h-5v-6h-6v6H4a1 1 0 0 1-1-1z")
  val Live = icon("live", "M3 7h18v12H3z", "M8 3l4 4 4-4")
  val Movies = icon("movies", "M4 4h16v16H4z", "M8 4v16M16 4v16M4 9h4M4 15h4M16 9h4M16 15h4")
  val Series = icon("series", "M3 6h18v11H3z", "M8 21h8")
  val Guide = icon("guide", "M4 5h16v15H4z", "M4 10h16M9 5v15")
  val Search = icon("search", "M11 4a7 7 0 1 1 0 14a7 7 0 0 1 0-14z", "M20 20l-4-4")
  val Settings =
      // Roue crantée (dessin type « Lucide settings », licence ISC)
      icon(
          "settings",
          "M12.22 2h-.44a2 2 0 0 0-2 2v.18a2 2 0 0 1-1 1.73l-.43.25a2 2 0 0 1-2 0l-.15-.08a2 2 0 0 0-2.73.73l-.22.38a2 2 0 0 0 .73 2.73l.15.1a2 2 0 0 1 1 1.72v.51a2 2 0 0 1-1 1.74l-.15.09a2 2 0 0 0-.73 2.73l.22.38a2 2 0 0 0 2.73.73l.15-.08a2 2 0 0 1 2 0l.43.25a2 2 0 0 1 1 1.73V20a2 2 0 0 0 2 2h.44a2 2 0 0 0 2-2v-.18a2 2 0 0 1 1-1.73l.43-.25a2 2 0 0 1 2 0l.15.08a2 2 0 0 0 2.73-.73l.22-.39a2 2 0 0 0-.73-2.73l-.15-.08a2 2 0 0 1-1-1.74v-.5a2 2 0 0 1 1-1.74l.15-.09a2 2 0 0 0 .73-2.73l-.22-.38a2 2 0 0 0-2.73-.73l-.15.08a2 2 0 0 1-2 0l-.43-.25a2 2 0 0 1-1-1.73V4a2 2 0 0 0-2-2z",
          "M12 9a3 3 0 1 1 0 6a3 3 0 0 1 0-6z",
      )
  val Play = icon("play", "M7 4l13 8-13 8z")
  val Pause = icon("pause", "M8 5v14M16 5v14")
  val Back10 = icon("back10", "M4 12a8 8 0 1 0 3-6.2", "M4 4v5h5")
  val Fwd10 = icon("fwd10", "M20 12a8 8 0 1 1-3-6.2", "M20 4v5h-5")
  val Prev = icon("prev", "M18 6L9 12l9 6z", "M6 6v12")
  val Next = icon("next", "M6 6l9 6-9 6z", "M18 6v12")
  val Tracks = icon("tracks", "M4 6h16M4 12h10M4 18h7")
  val Plus = icon("plus", "M12 5v14M5 12h14")
  val Close = icon("close", "M6 6l12 12M18 6L6 18")
  val Stop = icon("stop", "M7 7h10v10H7z")
  val Filter = icon("filter", "M4 5h16l-6 7v6l-4 2v-8z")
  val Open = icon("open", "M7 17L17 7", "M9 7h8v8")
}
