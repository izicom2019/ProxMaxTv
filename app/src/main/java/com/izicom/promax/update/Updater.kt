package com.izicom.promax.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.izicom.promax.BuildConfig
import com.izicom.promax.data.remote.Http
import com.izicom.promax.data.remote.str
import com.izicom.promax.data.remote.strOrNull
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import okhttp3.Request

/**
 * Mises à jour via GitHub Releases.
 * La CI publie un APK signé à chaque tag vX.Y.Z ; l'app compare avec sa propre version.
 */
class Updater(private val context: Context) {

  data class Release(val version: String, val notes: String, val apkUrl: String, val sizeBytes: Long)

  /** Renvoie la nouvelle version si elle est plus récente que celle installée, sinon null. */
  private val is64 = android.os.Build.SUPPORTED_64_BIT_ABIS.any { it.startsWith("arm64") }
  private val is32 = android.os.Build.SUPPORTED_32_BIT_ABIS.isNotEmpty()

  /** 0 = le meilleur APK pour cet appareil ; un APK impossible à installer passe en dernier. */
  private fun abiRank(name: String): Int {
    val n = name.lowercase()
    val arm64 = "arm64" in n
    val armv7 = "armv7" in n || "armeabi" in n
    return when {
      arm64 -> if (is64) 0 else 9
      armv7 -> if (is32) (if (is64) 1 else 0) else 9
      else -> 2 // ancien nom sans précision
    }
  }

  suspend fun check(): Release? =
      withContext(Dispatchers.IO) {
        runCatching {
              val url = "https://api.github.com/repos/${BuildConfig.GITHUB_REPO}/releases/latest"
              val req = Request.Builder().url(url).header("Accept", "application/vnd.github+json").build()
              val o = Http.client.newCall(req).execute().use { Http.json.parseToJsonElement(it.body.string()).jsonObject }
              val version = o.str("tag_name").removePrefix("v")
              val apk =
                  (o["assets"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
                      .filter { it.str("name").endsWith(".apk") }
                      // jamais l'APK non signé de la CI : il ne s'installerait pas par-dessus
                      .filter { !it.str("name").contains("unsigned", ignoreCase = true) }
                      // APK adapté au processeur : arm64 si l'appareil le permet, sinon armv7
                      .sortedBy { abiRank(it.str("name")) }
                      .firstOrNull()
                      ?: return@runCatching null
              if (!isNewer(version, BuildConfig.VERSION_NAME)) return@runCatching null
              Release(
                  version,
                  o.strOrNull("body") ?: "",
                  apk.str("browser_download_url"),
                  apk.strOrNull("size")?.toLongOrNull() ?: 0,
              )
            }
            .getOrNull()
      }

  /** Télécharge l'APK ; [onProgress] reçoit 0..1. */
  suspend fun download(release: Release, onProgress: (Float) -> Unit): File =
      withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val file = File(dir, "ProMaxTV-${release.version}.apk")
        Http.client.newCall(Request.Builder().url(release.apkUrl).build()).execute().use { r ->
          if (!r.isSuccessful) error("Téléchargement impossible (HTTP ${r.code})")
          val total = r.body.contentLength().takeIf { it > 0 } ?: release.sizeBytes
          r.body.byteStream().use { input ->
            file.outputStream().use { out ->
              val buf = ByteArray(64 * 1024)
              var done = 0L
              while (true) {
                val n = input.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                done += n
                if (total > 0) onProgress(done.toFloat() / total)
              }
            }
          }
        }
        file
      }

  /** Ouvre l'installateur Android. Demande d'abord l'autorisation "sources inconnues" si besoin. */
  fun install(apk: File) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
      context.startActivity(
          Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
              .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
      return
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
    context.startActivity(
        Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
  }

  companion object {
    /** Compare "2.1.0" et "2.0.9" chiffre par chiffre. */
    fun isNewer(remote: String, local: String): Boolean {
      val r = remote.split('.', '-').map { it.toIntOrNull() ?: 0 }
      val l = local.split('.', '-').map { it.toIntOrNull() ?: 0 }
      for (i in 0 until maxOf(r.size, l.size)) {
        val a = r.getOrElse(i) { 0 }
        val b = l.getOrElse(i) { 0 }
        if (a != b) return a > b
      }
      return false
    }
  }
}
