package com.izicom.promax.data.remote

import android.os.Build
import com.izicom.promax.data.model.Session
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Back-office de l'éditeur ProMax (même serveur et mêmes requêtes que l'app d'origine 1.0.9).
 *
 *  1. Activation : POST /api/v3.0/plus/checkActiveCode  → esp_token, date d'expiration
 *     ou reconnexion auto : POST /api/checkMac (box déjà activée, reconnue par son adresse MAC)
 *  2. Jeton d'accès : POST /api/v3.0/plus/checkMacAddr   → access_token (Bearer)
 *  3. Catalogue (avec "Authorization: Bearer <access_token>") : liveTv, vod, vod/{tab}, vod/{tab}/info
 */
object ProMaxApi {

  private const val BASE = "https://rest.ovh"
  /** Version annoncée au serveur : celle de l'app d'origine, que le back-office reconnaît. */
  const val LEGACY_VERSION = "1.0.9-ProMax"

  private val JSON = "application/json; charset=utf-8".toMediaType()

  sealed interface Result<out T> {
    data class Ok<T>(val value: T) : Result<T>
    /** [network] : panne réseau ou serveur indisponible (et non un refus du serveur). */
    data class Error(val message: String, val network: Boolean = false) : Result<Nothing>
  }

  /** Jeton courant ; renouvelé automatiquement si le serveur répond 401. */
  @Volatile var session: Session? = null

  // ---------------------------------------------------------------- authentification

  suspend fun activate(code: String, macAuth: String, macEth: String): Result<Session> {
    val body = buildJsonObject {
      put("activeCode", code)
      put("macaddress", macAuth)
      put("version", LEGACY_VERSION)
      if (macEth.isNotBlank()) put("macaddress_ethernet", macEth)
    }
    return when (val r = post("/api/v3.0/plus/checkActiveCode", body, auth = false)) {
      is Result.Error -> r
      is Result.Ok -> sessionFrom(r.value, code, macAuth, macEth)
    }
  }

  /** Reconnexion automatique d'une box déjà activée (comme l'écran de chargement d'origine). */
  suspend fun checkMac(macAuth: String, macEth: String, serial: String): Result<Session> {
    val body = buildJsonObject {
      put("deviceModel", Build.MODEL)
      put("serialNumber", serial)
      put("version", LEGACY_VERSION)
      put("macaddress", macAuth)
    }
    return when (val r = post("/api/checkMac", body, auth = false)) {
      is Result.Error -> r
      is Result.Ok -> sessionFrom(r.value, r.value.str("code"), macAuth, macEth)
    }
  }

  private suspend fun sessionFrom(o: JsonObject, code: String, macAuth: String, macEth: String): Result<Session> {
    val esp = o.strOrNull("esp_token") ?: return Result.Error(o.strOrNull("msg") ?: "Code invalide")
    val s = Session(
        code = code,
        server = BASE,
        username = o.str("username"),
        password = "",
        expiresAt = o.strOrNull("expire_Date"),
        macAuth = macAuth,
        macEth = macEth,
        espToken = esp,
        accessToken = o.strOrNull("access_token"),
    )
    return when (val t = refreshToken(s)) {
      is Result.Ok -> Result.Ok(t.value)
      is Result.Error -> if (s.accessToken != null) Result.Ok(s) else t
    }
  }

  /** Demande un nouveau jeton d'accès à partir de l'esp_token. */
  suspend fun refreshToken(s: Session): Result<Session> {
    val body = buildJsonObject {
      put("macaddress", s.macAuth)
      put("esp_token", s.espToken)
      put("version", LEGACY_VERSION)
      put("deviceModel", Build.MODEL)
      put("deviceBrand", Build.BRAND)
      put("deviceName", Build.MANUFACTURER)
      put("androidVersion", Build.VERSION.RELEASE)
      put("deviceSdkApi", Build.VERSION.SDK_INT.toString())
    }
    return when (val r = post("/api/v3.0/plus/checkMacAddr", body, auth = false)) {
      is Result.Error -> r
      is Result.Ok -> {
        val token = r.value.strOrNull("access_token") ?: return Result.Error(r.value.strOrNull("msg") ?: "Accès refusé")
        val updated = s.copy(accessToken = token, expiresAt = r.value.strOrNull("expire date") ?: s.expiresAt)
        session = updated
        Result.Ok(updated)
      }
    }
  }

  // ---------------------------------------------------------------- requêtes

  suspend fun get(path: String): Result<JsonElement> = call(path, null)

  suspend fun postJson(path: String, body: JsonObject? = null, auth: Boolean = true): Result<JsonElement> =
      call(path, body ?: JsonObject(emptyMap()), auth)

  private suspend fun post(path: String, body: JsonObject, auth: Boolean): Result<JsonObject> =
      when (val r = call(path, body, auth)) {
        is Result.Error -> r
        is Result.Ok -> (r.value as? JsonObject)?.let { Result.Ok(it) } ?: Result.Error("Réponse inattendue du serveur")
      }

  /** Appel HTTP ; sur 401 on renouvelle le jeton une fois puis on rejoue la requête. */
  private suspend fun call(path: String, body: JsonObject?, auth: Boolean = true, retried: Boolean = false): Result<JsonElement> =
      withContext(Dispatchers.IO) {
        val b = Request.Builder().url(BASE + path).header("Accept", "application/json")
        val token = session?.accessToken
        if (auth && !token.isNullOrBlank()) b.header("Authorization", "Bearer $token")
        if (body != null) b.post(body.toString().toRequestBody(JSON)) else b.get()
        val resp = runCatching { Http.client.newCall(b.build()).execute() }.getOrElse {
          return@withContext Result.Error("Connexion impossible : ${it.message ?: "réseau"}", network = true)
        }
        resp.use { r ->
          if (r.code == 401 && auth && !retried) {
            val s = session
            if (s != null && refreshToken(s) is Result.Ok) return@withContext call(path, body, auth, retried = true)
          }
          val text = r.body.string()
          val json = runCatching { Http.json.parseToJsonElement(text) }.getOrNull() ?: JsonNull
          val obj = json as? JsonObject
          // Le back-office signale ses erreurs par un champ "error" (ou un code HTTP d'erreur)
          val err = obj?.get("error")
          val hasError = err != null && err !is JsonNull && err.toString() !in setOf("false", "\"\"", "0", "null")
          if (!r.isSuccessful || hasError) {
            val msg = obj?.strOrNull("msg") ?: obj?.strOrNull("message") ?: obj?.strOrNull("error") ?: "Erreur serveur (${r.code})"
            Result.Error(msg, network = r.code >= 500)
          } else Result.Ok(json)
        }
      }

  fun JsonElement.obj(): JsonObject? = runCatching { jsonObject }.getOrNull()
}
