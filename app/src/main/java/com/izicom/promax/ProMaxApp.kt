package com.izicom.promax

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
    repository = Repository(this, LocalStore(this))
    updater = Updater(this)
  }

  override fun newImageLoader(context: PlatformContext): ImageLoader =
      ImageLoader.Builder(context)
          .components { add(OkHttpNetworkFetcherFactory(callFactory = { Http.client })) }
          .build()
}
