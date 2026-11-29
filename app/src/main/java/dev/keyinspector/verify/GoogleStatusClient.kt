package dev.keyinspector.verify

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.cert.X509Certificate

data class GoogleStatusResult(
    val reachable: Boolean,
    val revoked: Boolean?,
    val message: String,
    val httpCode: Int? = null
)

/**
 * Reads Google's official status JSON. Google documents entries as an object whose
 * keys are lowercase hexadecimal X.509 serial numbers (leading zeroes removed).
 */
object GoogleStatusClient {
    private const val STATUS_URL = "https://android.googleapis.com/attestation/status"

    fun check(chain: List<X509Certificate>): GoogleStatusResult {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(STATUS_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 12_000
                readTimeout = 12_000
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "KeyAttestationInspector/1.0")
            }
            val code = connection.responseCode
            if (code !in 200..299) {
                return GoogleStatusResult(false, null, "Google status endpoint returned HTTP $code", code)
            }

            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val entries = JSONObject(body).optJSONObject("entries")
                ?: return GoogleStatusResult(true, null, "Google status JSON has no recognized entries object", code)

            val matches = chain.mapNotNull { cert ->
                val serial = cert.serialNumber.toString(16).trimStart('0').lowercase()
                if (serial.isBlank()) return@mapNotNull null
                val entry = entries.optJSONObject(serial) ?: return@mapNotNull null
                val status = entry.optString("status", "UNKNOWN")
                if (status == "REVOKED" || status == "SUSPENDED") {
                    "$serial: $status${entry.optString("reason").takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""}"
                } else {
                    "$serial: unexpected status=$status"
                }
            }

            if (matches.isNotEmpty()) {
                GoogleStatusResult(true, true, "Matching certificate status entry: ${matches.joinToString()}", code)
            } else {
                GoogleStatusResult(true, false, "No certificate serial in this chain appears in Google's current status entries", code)
            }
        } catch (e: Exception) {
            GoogleStatusResult(false, null, "Online status check failed: ${e.message ?: e.javaClass.simpleName}")
        } finally {
            connection?.disconnect()
        }
    }
}
