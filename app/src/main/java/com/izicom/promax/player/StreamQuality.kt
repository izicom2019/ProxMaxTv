package com.izicom.promax.player

import com.izicom.promax.data.model.Quality

/** Qualité choisie dans Paramètres, lue à la création du lecteur. */
object StreamQuality {
  @Volatile var current: Quality = Quality.AUTO
}
