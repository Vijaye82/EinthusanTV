package tv.einthusan.app.catalogue

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Downloads the approved GitHub catalogue into an isolated local cache.
 *
 * This store is intentionally not connected to CatalogRepository or any UI screen yet.
 * Existing Home, browse, search, artwork and playback data paths remain authoritative.
 */
class GitHubCatalogueStore(context: Context) {
    private val appContext = context.applicationContext
    private val cacheFile = File(appContext.filesDir, "approved_catalogue.json")
    private val tempFile = File(appContext.filesDir, "approved_catalogue.json.tmp")

    data class LoadResult(
        val catalogue: JSONObject?,
        val source: Source,
        val message: String? = null
    )

    enum class Source { DOWNLOADED, CACHED, NO_SNAPSHOT }

    suspend fun refreshAndLoad(): LoadResult = withContext(Dispatchers.IO) {
        val downloaded = runCatching {
            val connection = (URL(CATALOGUE_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 30_000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "EinthusanTV-Android/1.0")
            }
            try {
                val status = connection.responseCode
                if (status !in 200..299) throw IllegalStateException("GitHub catalogue HTTP $status")
                val body = connection.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)
                require(json.optInt("schema_version") == 1) { "Unsupported catalogue schema" }
                require(json.optJSONArray("records") != null) { "Catalogue records are missing" }
                tempFile.writeText(body, Charsets.UTF_8)
                if (cacheFile.exists() && !cacheFile.delete()) throw IllegalStateException("Could not replace cached catalogue")
                if (!tempFile.renameTo(cacheFile)) throw IllegalStateException("Could not activate downloaded catalogue")
                json
            } finally {
                connection.disconnect()
            }
        }

        if (downloaded.isSuccess) {
            Log.i(TAG, "Approved GitHub catalogue downloaded and cached")
            return@withContext LoadResult(downloaded.getOrThrow(), Source.DOWNLOADED)
        }

        val cached = runCatching {
            if (!cacheFile.exists()) null else JSONObject(cacheFile.readText(Charsets.UTF_8))
        }.getOrNull()
        if (cached != null) {
            Log.w(TAG, "GitHub catalogue refresh failed; retaining cached snapshot", downloaded.exceptionOrNull())
            return@withContext LoadResult(cached, Source.CACHED, downloaded.exceptionOrNull()?.message)
        }

        Log.i(TAG, "No approved GitHub snapshot available; existing live catalogue path remains in use")
        LoadResult(null, Source.NO_SNAPSHOT, downloaded.exceptionOrNull()?.message)
    }

    companion object {
        private const val TAG = "GitHubCatalogueStore"
        private const val CATALOGUE_URL =
            "https://raw.githubusercontent.com/Vijaye82/EinthusanTV/feature/live-artwork-service/catalogue/current/catalogue.json"
    }
}
