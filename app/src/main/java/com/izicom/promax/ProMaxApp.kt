package com.izicom.promax

import coil3.request.allowRgb565
import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.izicom.promax.data.Repository
import com.izicom.promax.data.local.LocalStore
import com.izicom.promax.data.remote.Http
import com.izicom.promax.update.Updater

/** Point d'entrée : crée les objets partagés par toute l'app (sans framework d'injection). */
class ProMaxApp : Application(), SingletonImageLoader.Factory {

  lateinit var repository: Repository
    private set
  lateinit var updater: Updater
    private set

  override fun onCreate() {
    super.onCreate()
    // En cas de plantage : on garde l'erreur pour l'afficher au prochain lancement
    val previous = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { t, e ->
      runCatching { java.io.File(filesDir, "crash.txt").writeText(e.stackTraceToString().take(4000)) }
      previous?.uncaughtException(t, e)
    }
    com.izicom.promax.ui.Perf.init(this)
    repository = Repository(this, LocalStore(this))
    updater = Updater(this)
  }

  override fun newImageLoader(context: PlatformContext): ImageLoader =
      ImageLoader.Builder(context)
          .components { add(OkHttpNetworkFetcherFactory(callFactory = { Http.images })) }
          // Affiches et logos gardés en cache : défilement plus fluide, moins de rechargements
          // Box faible : affiches décodées en RGB_565 (moitié moins de mémoire, défilement plus léger)
          .let { if (com.izicom.promax.ui.Perf.lite) it.allowRgb565(true) else it }
          // 2 images décodées à la fois au maximum : le décodage ne prend plus tout le processeur à l'interface
          .decoderCoroutineContext(kotlinx.coroutines.Dispatchers.Default.limitedParallelism(2))
          .memoryCache { coil3.memory.MemoryCache.Builder().maxSizePercent(context, 0.30).build() }
          .diskCache { coil3.disk.DiskCache.Builder().directory(with(okio.Path.Companion) { context.cacheDir.resolve("images").toOkioPath() }).maxSizeBytes(200L * 1024 * 1024).build() }
          .build()
}
