package com.izicom.promax.ui

import android.app.ActivityManager
import android.content.Context
import android.os.Build

/**
 * Mode léger : activé automatiquement sur les box d'entrée de gamme (GPU faible, ex. Mali-450).
 * On y coupe les effets coûteux (ombre du focus, animation du zoom, image sous les voiles opaques).
 * Sur téléphone, TV ou box puissante, rien ne change.
 */
object Perf {
  var lite: Boolean = false
    private set

  /** Puces dont le GPU ne suit pas les effets de l'interface en 1080p. */
  private val WEAK_SOCS = listOf(
      "rk3528", "rk3228", "rk3229", "rk3318", "rk3328", "rk3036",
      "s905w", "s905l", "s905x", "s905y", "s805",
      "h313", "h616", "h618",
  )

  fun init(context: Context) {
    val am = context.getSystemService(ActivityManager::class.java)
    val ids = buildList {
      add(Build.HARDWARE); add(Build.BOARD); add(Build.DEVICE); add(Build.PRODUCT)
      if (Build.VERSION.SDK_INT >= 31) add(Build.SOC_MODEL)
      add(sysProp("ro.board.platform"))
    }.joinToString(" ").lowercase()
    lite = am?.isLowRamDevice == true || WEAK_SOCS.any { it in ids }
  }

  private fun sysProp(key: String): String = runCatching {
    Class.forName("android.os.SystemProperties").getMethod("get", String::class.java).invoke(null, key) as String
  }.getOrDefault("")
}
