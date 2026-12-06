package com.izicom.promax.data.remote

import com.izicom.promax.BuildConfig
import com.izicom.promax.data.model.Session
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Activation par code.
 *
 * ⚠️ CONTRAT À CONFIRMER AVEC LA DOC DE L'ÉDITEUR. Format supposé ici :
 *   POST [BuildConfig.ACTIVATION_URL]
 *   corps  : {"code":"1234567890123","mac":"00:1A:79:..","app":"promax-tv","version":"2.0.0"}
 *   réponse: {"status":"ok","server":"http://host:port","username":"..","password":"..","expires":"2027-01-01"}
 *            ou {"status":"error","message":"Code invalide"}
 *
 * Si l'API de l'éditeur est différente, seule cette classe est à adapter :
 * le reste de l'app ne voit qu'une [Session].
 */
object ActivationApi {

  /** Code spécial pour tester l'app sans abonnement (contenu libre de droits). */
  const val DEMO_CODE = "0000000000000"

  sealed interface Result {
    data class Ok(val session: Session) : Result
    data class Error(val message: String) : Result
  }

  suspend fun activate(code: String, mac: String): Result {
    if (code == DEMO_CODE) return Result.Ok(Session(code, "", "", "", demo = true))
    if (BuildConfig.ACTIVATION_URL.contains("VOTRE-SERVEUR")) {
      return Result.Error("Serveur d'activation non configuré (voir README).")
    }
    return withContext(Dispatchers.IO) {
      runCatching {
            val body =
                buildJsonObject {
                      put("code", code)
                      put("mac", mac)
                      put("app", "promax-tv")
                      put("version", BuildConfig.VERSION_NAME)
                    }
                    .toString()
                    .toRequestBody("application/json".toMediaType())
            val req = Request.Builder().url(BuildConfig.ACTIVATION_URL).post(body).build()
            Http.client.newCall(req).execute().use { r ->
              val o = Http.json.parseToJsonElement(r.body.string()).jsonObject
              if (o.str("status") != "ok") Result.Error(o.strOrNull("message") ?: "Code invalide")
              else
                  Result.Ok(
                      Session(
                          code = code,
                          server = o.str("server"),
                          username = o.str("username"),
                          password = o.str("password"),
                          expiresAt = o.strOrNull("expires"),
                      ))
            }
          }
          .getOrElse { Result.Error("Connexion impossible : ${it.message ?: "réseau"}") }
    }
  }
}
