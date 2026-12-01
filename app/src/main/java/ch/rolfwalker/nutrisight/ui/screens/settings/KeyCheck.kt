package ch.rolfwalker.nutrisight.ui.screens.settings

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/** Checks an OpenAI key with GET /v1/models (OpenAIClient.verify). Throws with the iOS error texts. */
object KeyCheck {
    private val http = OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build()

    suspend fun verify(apiKey: String) = withContext(Dispatchers.IO) {
        val request = Request.Builder().url("https://api.openai.com/v1/models").header("Authorization", "Bearer $apiKey").build()
        val code = try {
            http.newCall(request).execute().use { it.code }
        } catch (e: Exception) {
            throw Exception("Netzwerkfehler: ${e.localizedMessage ?: e.javaClass.simpleName}")
        }
        if (code == 401) throw Exception("Der OpenAI-Key wurde abgelehnt. Bitte prüfe ihn in den Einstellungen.")
        if (code >= 400) throw Exception("OpenAI-Fehler $code: Prüfung fehlgeschlagen")
    }
}
