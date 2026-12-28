package app.snapvault.data

import app.snapvault.core.Field
import app.snapvault.core.ShotKind
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

/** A message that can be shown to the person as it is. */
open class VaultException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** The analyses of this month are used up. */
class LimitException(message: String) : VaultException(message)

/** The server can't do anything with this text, and asking again would not help. */
class RefusedException(message: String) : VaultException(message)

data class AiAnswer(val kind: ShotKind, val fields: Map<Field, String?>, val unsure: Set<Field>)

/** Everything that needs our server. */
interface AiServices {
    /** Reads the details from the [text] of a screenshot. [old] is for the one pass over old screenshots that Pro includes. */
    suspend fun analyse(text: String, guess: ShotKind, taken: LocalDate, old: Boolean): AiAnswer

    /** Records that the person watched a rewarded ad. */
    suspend fun addBonus()
}

/**
 * Sends only text, never the picture. [deviceId] lets the server count use for each phone, [purchaseToken]
 * shows that the person has Pro, and [integrityToken] gets the proof that this app sent the request.
 */
class ServerServices(
    private val serverUrl: String,
    private val deviceId: String,
    private val purchaseToken: () -> String?,
    private val integrityToken: suspend (requestHash: String) -> String?,
) : AiServices {

    override suspend fun analyse(text: String, guess: ShotKind, taken: LocalDate, old: Boolean): AiAnswer {
        val answer = post("screenshots/analyze", JSONObject().put("text", text).put("guess", guess.name.lowercase()).put("taken", taken.toString()).put("old", old))
        return try {
            val fields = answer.getJSONObject("fields")
            val unsure = answer.getJSONArray("unsure")
            fun field(name: String) = Field.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
            AiAnswer(
                ShotKind.valueOf(answer.getString("kind").uppercase()),
                fields.keys().asSequence().mapNotNull { name -> field(name)?.let { it to if (fields.isNull(name)) null else fields.getString(name) } }.toMap(),
                List(unsure.length()) { field(unsure.getString(it)) }.filterNotNull().toSet(),
            )
        } catch (e: JSONException) {
            throw VaultException(UNREADABLE, e)
        } catch (e: IllegalArgumentException) {
            throw VaultException(UNREADABLE, e)
        }
    }

    override suspend fun addBonus() {
        post("analyses/bonus", JSONObject())
    }

    private suspend fun post(path: String, request: JSONObject): JSONObject = withContext(Dispatchers.IO) {
        if (serverUrl.isEmpty()) throw VaultException("AI details need the SnapVault server, which isn't set up in this build.")
        val body = request.put("deviceId", deviceId).put("purchaseToken", purchaseToken()).toString().toByteArray()
        val token = integrityToken(Digests.requestHash(body))
        try {
            send("$serverUrl/api/$path", body, token)
        } catch (e: IOException) {
            throw VaultException("Couldn't reach the server. Check your connection and try again.", e)
        } catch (e: JSONException) {
            throw VaultException(UNREADABLE, e)
        }
    }

    private fun send(url: String, body: ByteArray, token: String?): JSONObject {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 10_000
            connection.readTimeout = 30_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            token?.let { connection.setRequestProperty("X-Integrity-Token", it) }
            connection.outputStream.use { it.write(body) }
            val status = connection.responseCode
            val ok = status in 200..299
            val text = (if (ok) connection.inputStream else connection.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (!ok) {
                val message = runCatching { JSONObject(text).optString("error") }.getOrNull()?.takeIf { it.isNotBlank() }
                    ?: "Something went wrong on the server. Try again."
                throw when (status) {
                    429 -> LimitException(message)
                    422 -> RefusedException(message)
                    else -> VaultException(message)
                }
            }
            return JSONObject(text)
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val UNREADABLE = "The server sent an answer the app couldn't read. Try again."
    }
}
