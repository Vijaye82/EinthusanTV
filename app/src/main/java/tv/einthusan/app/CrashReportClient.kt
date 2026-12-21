package tv.einthusan.app

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

internal object CrashReportClient {
    // Keep the JSON request comfortably below common serverless/proxy body limits.
    // The diagnostic bundle is priority-ordered, so its first 10k characters retain
    // the Account Active HTML/session section before lower-priority logs.
    private const val MAX_DIAGNOSTIC_CHARS = 10_000

    data class Submission(val issueNumber: Int, val issueUrl: String)

    fun submit(endpoint: String, version: String, deviceModel: String, androidVersion: String, diagnostic: String): Submission {
        require(endpoint.startsWith("https://")) { "Crash-report endpoint must use HTTPS." }
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15000
            readTimeout = 20000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
        }
        try {
            val payload = JSONObject()
                .put("version", version)
                .put("deviceModel", deviceModel)
                .put("androidVersion", androidVersion)
                .put(
                    "diagnostic",
                    if (diagnostic.length > MAX_DIAGNOSTIC_CHARS) {
                        diagnostic.take(MAX_DIAGNOSTIC_CHARS) +
                            "\\n[remaining ${diagnostic.length - MAX_DIAGNOSTIC_CHARS} diagnostic characters omitted to fit upload limit]"
                    } else diagnostic
                )
            connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val responseText = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                val message = runCatching { JSONObject(responseText).optString("error") }.getOrNull()
                throw IllegalStateException(message?.takeIf { it.isNotBlank() } ?: "Server returned HTTP $status.")
            }
            val response = JSONObject(responseText)
            if (!response.optBoolean("accepted", false)) {
                throw IllegalStateException("The server did not confirm the report.")
            }
            return Submission(response.optInt("issueNumber"), response.optString("issueUrl"))
        } finally {
            connection.disconnect()
        }
    }
}
