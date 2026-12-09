package com.izicom.promax.data.remote

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.Dispatcher
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

object Http {
  const val USER_AGENT = "ProMaxTV/2 (Android TV)"

  val client: OkHttpClient =
      OkHttpClient.Builder()
          .connectTimeout(15, TimeUnit.SECONDS)
          .readTimeout(30, TimeUnit.SECONDS)
          .followRedirects(true)
          .addInterceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("User-Agent", USER_AGENT).build())
          }
          .build()

  /**
   * Client des affiches : file d'attente dédiée (les flux vidéo n'occupent pas ses places)
   * et nouvel essai automatique quand le serveur d'images refuse ou coupe une requête
   * (ouverture de Films/Séries = des dizaines d'affiches demandées d'un coup).
   */
  val images: OkHttpClient =
      client.newBuilder()
          .dispatcher(Dispatcher().apply { maxRequests = 24; maxRequestsPerHost = 6 })
          .addInterceptor(RetryInterceptor)
          .build()

  private object RetryInterceptor : Interceptor {
    private const val MAX_RETRIES = 2

    override fun intercept(chain: Interceptor.Chain): Response {
      var attempt = 0
      var last: IOException? = null
      while (attempt <= MAX_RETRIES) {
        if (attempt > 0) Thread.sleep(600L shl (attempt - 1)) // 0,6 s puis 1,2 s
        try {
          val r = chain.proceed(chain.request())
          if ((r.code == 429 || r.code >= 500) && attempt < MAX_RETRIES) { r.close(); attempt++; continue }
          return r
        } catch (e: IOException) {
          if (chain.call().isCanceled()) throw e
          last = e
          attempt++
        }
      }
      throw last ?: IOException("Affiche indisponible")
    }
  }

  val json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
    explicitNulls = false
  }

  suspend fun get(url: String): String =
      withContext(Dispatchers.IO) {
        client.newCall(Request.Builder().url(url).build()).execute().use { r ->
          if (!r.isSuccessful) error("HTTP ${r.code}")
          r.body.string()
        }
      }
}
