package com.mocriative.intelligence.cloud

import android.util.Base64
import com.mocriative.intelligence.data.Settings
import com.mocriative.intelligence.data.Vault
import java.io.IOException
import java.net.HttpURLConnection
import java.net.MalformedURLException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import org.json.JSONException
import org.json.JSONObject

/** Falha com mensagem pronta para o usuário. */
class CloudException(message: String, cause: Throwable? = null) : IOException(message, cause)

/** Cliente do servidor em `backend/`. O endereço e o código são informados pelo usuário e ficam só no aparelho. */
class CloudClient(private val settings: Settings, private val vault: Vault) {
    val isReady: Boolean get() = settings.serverUrl.isNotEmpty() && vault.get().isNotEmpty()

    fun status(): String {
        val json = JSONObject(call("GET", "/v1/status", null))
        return "Servidor respondeu. Modelo: ${json.optString("model", "não informado")}."
    }

    fun chat(request: String): String = call("POST", "/v1/chat", request)

    fun transcribe(wav: ByteArray): String {
        val body = JSONObject().put("audio", Base64.encodeToString(wav, Base64.NO_WRAP)).toString()
        return JSONObject(call("POST", "/v1/transcribe", body)).optString("text").trim()
    }

    private fun call(method: String, path: String, body: String?): String {
        val token = vault.get()
        if (settings.serverUrl.isEmpty() || token.isEmpty()) throw CloudException("A conexão com a IA não está configurada.")
        val connection = URL(settings.serverUrl + path).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = 15_000
            connection.readTimeout = 75_000
            // Um redirecionamento poderia levar o código de acesso a outro endereço.
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Authorization", "Bearer $token")
            connection.setRequestProperty("Accept", "application/json")
            if (body != null) {
                val bytes = body.toByteArray()
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.setFixedLengthStreamingMode(bytes.size)
                connection.outputStream.use { it.write(bytes) }
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.use { it.bufferedReader().readText().take(MAX_RESPONSE) }.orEmpty()
            if (code !in 200..299) throw CloudException(explain(code, text))
            return text
        } catch (error: CloudException) {
            throw error
        } catch (error: UnknownHostException) {
            throw CloudException("Sem internet ou endereço do servidor incorreto.", error)
        } catch (error: SocketTimeoutException) {
            throw CloudException("O servidor demorou demais para responder. Tente de novo.", error)
        } catch (error: IOException) {
            throw CloudException("Falha de conexão com o servidor.", error)
        } finally {
            connection.disconnect()
        }
    }

    private fun explain(code: Int, body: String): String {
        val detail = try {
            JSONObject(body).optString("error")
        } catch (_: JSONException) {
            ""
        }
        return when {
            code == 401 -> "O servidor recusou o código de acesso."
            detail.isNotEmpty() -> detail.take(300)
            code == 404 -> "Este endereço não tem o servidor do M.O. Intelligence."
            else -> "O servidor respondeu com erro $code."
        }
    }

    companion object {
        private const val MAX_RESPONSE = 200_000

        /** Aceita só HTTPS, sem usuário, parâmetros ou caminho. Devolve nulo se for inválido. */
        fun cleanUrl(text: String): String? {
            val typed = text.trim().trimEnd('/')
            if (typed.isEmpty()) return ""
            val full = if ("://" in typed) typed else "https://$typed"
            return try {
                val url = URL(full)
                val valid = url.protocol == "https" && url.host.contains('.') && url.userInfo == null &&
                    url.query == null && url.ref == null && url.path.isEmpty()
                if (valid) full else null
            } catch (_: MalformedURLException) {
                null
            }
        }
    }
}
