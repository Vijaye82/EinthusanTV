package tv.einthusan.app

import android.os.Build
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

internal object DiagnosticZipUploadClient {
    data class Submission(val issueNumber: Int, val issueUrl: String, val archiveUrl: String)

    fun submit(endpoint: String, archive: File): Submission {
        require(endpoint.startsWith("https://")) { "Diagnostic upload endpoint must use HTTPS." }
        require(archive.isFile && archive.length() in 1..(8L * 1024L * 1024L)) { "Diagnostic ZIP is missing or exceeds 8 MiB." }
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20000
            readTimeout = 60000
            doOutput = true
            setRequestProperty("Content-Type", "application/zip")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("X-Report-Version", BuildConfig.VERSION_NAME)
            setRequestProperty("X-Device-Model", "${Build.MANUFACTURER} ${Build.MODEL}".take(120))
            setRequestProperty("X-Android-Version", "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            setFixedLengthStreamingMode(archive.length())
        }
        try {
            archive.inputStream().buffered().use { input ->
                connection.outputStream.buffered().use { output -> input.copyTo(output) }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val responseText = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                val message = runCatching { JSONObject(responseText).optString("error") }.getOrNull()
                throw IllegalStateException(message?.takeIf { it.isNotBlank() } ?: "Server returned HTTP $status.")
            }
            val response = JSONObject(responseText)
            if (!response.optBoolean("accepted", false)) throw IllegalStateException("Server did not confirm the diagnostic archive.")
            return Submission(response.optInt("issueNumber"), response.optString("issueUrl"), response.optString("archiveUrl"))
        } finally {
            connection.disconnect()
        }
    }
}
