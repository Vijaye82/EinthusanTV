package tv.einthusan.app.catalogue

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Version-aware downloader for the approved catalogue.
 *
 * The app first fetches the tiny manifest. If the local indexed catalogue already has
 * the same version and content fingerprint, the large JSON is not downloaded or parsed.
 */
class GitHubCatalogueStore(context: Context) {
    private val appContext = context.applicationContext
    private val database = CatalogueDatabase(appContext)
    private val tempFile = File(appContext.cacheDir, "approved_catalogue.json.tmp")

    data class RefreshResult(
        val source: Source,
        val version: String? = null,
        val recordCount: Int = 0,
        val message: String? = null
    )

    enum class Source { UNCHANGED, DOWNLOADED, CACHED, NO_SNAPSHOT }

    /**
     * Startup audit check used by local landing previews. Avoid another manifest request
     * until 24 hours have elapsed; a changed manifest still triggers the normal download.
     * Failed checks are not timestamped, so the next app launch can retry.
     */
    suspend fun refreshIfNeededDaily(): RefreshResult = withContext(Dispatchers.IO) {
        val preferences = appContext.getSharedPreferences("catalogue_audit_refresh", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val lastCheck = preferences.getLong("last_successful_daily_check", 0L)
        val indexedMostWatchedCount = runCatching { database.mostWatchedRecordCount() }.getOrDefault(0L)
        if (lastCheck > 0L && now >= lastCheck && now - lastCheck < DAILY_CHECK_INTERVAL_MS &&
            indexedMostWatchedCount > 0L
        ) {
            val count = runCatching { database.recordCount() }.getOrDefault(0L)
                .coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            return@withContext RefreshResult(
                Source.UNCHANGED, database.currentVersion(), count,
                "Daily audit check is not due and Most Watched index is populated"
            )
        }
        // An empty Most Watched index overrides the 24-hour throttle. The published
        // snapshot may have gained audited flags since the last successful check.
        if (indexedMostWatchedCount == 0L) {
            Log.i(TAG, "Most Watched index is empty; bypassing daily catalogue refresh throttle")
        }

        val result = refreshIfNeeded()
        if (result.source == Source.UNCHANGED || result.source == Source.DOWNLOADED) {
            preferences.edit().putLong("last_successful_daily_check", now).apply()
        }
        result
    }

    suspend fun refreshIfNeeded(): RefreshResult = withContext(Dispatchers.IO) {
        try {
            val manifest = fetchManifest()
            val version = manifest.getInt("catalogue_version").toString()
            val fingerprint = manifest.getString("content_sha256")
            val expectedFileHash = manifest.getString("file_sha256")
            val expectedCount = manifest.getInt("record_count")
            val currentVersion = database.currentVersion()
            val currentFingerprint = database.currentFingerprint()

            if (currentVersion == version &&
                currentFingerprint == fingerprint &&
                database.recordCount() == expectedCount.toLong() &&
                database.professionalCreditCount() > 0L &&
                database.mostWatchedRecordCount() > 0L
            ) {
                persistHealthManifest(manifest)
                Log.i(TAG, "Catalogue unchanged at version $version; full download skipped")
                return@withContext RefreshResult(
                    Source.UNCHANGED, version, expectedCount, "Catalogue is already current"
                )
            }

            downloadCatalogue(manifest.getString("catalogue_file"), expectedFileHash)
            val parsed = database.replaceFromJson(tempFile, expectedCount, version, fingerprint)
            persistHealthManifest(manifest)
            tempFile.delete()
            Log.i(TAG, "Catalogue version $version streamed into local index ($parsed records)")
            RefreshResult(Source.DOWNLOADED, version, parsed, "Updated catalogue installed")
        } catch (error: Throwable) {
            tempFile.delete()
            // Recovery must never repeat the same failing database operation unguarded.
            // If SQLite remains locked after bounded retries, leave the installed file
            // untouched and let the existing live catalogue path continue.
            val cachedCount = runCatching { database.recordCount() }
                .getOrDefault(0L)
                .coerceAtMost(Int.MAX_VALUE.toLong())
                .toInt()
            if (cachedCount > 0) {
                val cachedVersion = runCatching { database.currentVersion() }.getOrNull()
                Log.w(TAG, "Catalogue refresh failed; previous indexed catalogue retained", error)
                RefreshResult(Source.CACHED, cachedVersion, cachedCount, error.message)
            } else {
                Log.w(TAG, "No readable catalogue snapshot; existing live app path remains available", error)
                RefreshResult(Source.NO_SNAPSHOT, message = error.message)
            }
        }
    }

    fun installedVersion(): String? = database.currentVersion()

    fun installedRecordCount(): Long = database.recordCount()

    /** Temporary read-only Test Shelf diagnostic counts. */
    fun installedProfessionalCreditCount(): Long = database.professionalCreditCount()

    /** Temporary read-only per-language Composer/Music Director diagnostic counts. */
    fun composerDiagnosticSummary(minimumMovieCount: Int = 8): List<String> =
        database.composerDiagnosticSummary(minimumMovieCount)

    /** Latest accepted audit manifest saved alongside the downloaded catalogue. */
    fun readHealthManifest(): JSONObject? = runCatching {
        val file = File(appContext.filesDir, "approved_catalogue_manifest.json")
        if (file.isFile) JSONObject(file.readText(Charsets.UTF_8)) else null
    }.getOrNull()

    private fun persistHealthManifest(manifest: JSONObject) {
        val target = File(appContext.filesDir, "approved_catalogue_manifest.json")
        val temporary = File(appContext.filesDir, "approved_catalogue_manifest.json.tmp")
        temporary.writeText(manifest.toString(), Charsets.UTF_8)
        if (!temporary.renameTo(target)) {
            target.writeText(manifest.toString(), Charsets.UTF_8)
            temporary.delete()
        }
    }

    /** One bounded batched lookup for live Alphabet/Year result pages. */
    fun findByMovieIds(identities: List<Pair<String, String>>) =
        database.findByMovieIds(identities)

    /** Number of locally indexed records carrying the audited Most Watched flag. */
    fun mostWatchedRecordCount(): Long = database.mostWatchedRecordCount()

    /** All audit records explicitly marked Most Watched, optionally scoped to one language. */
    fun findMostWatched(language: String? = null) = database.findMostWatched(language)

    /** Latest audited records for the Home Recently Added shelf. */
    fun findRecentlyAdded(limit: Int = 18, language: String? = null) =
        database.findRecentlyAdded(limit, language)

    /** Indexed exact lookup for a movie/language pair. */
    fun findByMovieId(movieId: String, language: String) =
        database.findByMovieId(movieId, language)

    /** Exact cross-language trailer fallback using the audited IMDb/Wiki identity. */
    fun findOriginalLanguageTrailerByWikiUrl(wikiUrl: String) =
        database.findOriginalLanguageTrailerByWikiUrl(wikiUrl)

    /** Indexed title-prefix lookup; results are bounded to at most 100 rows. */
    fun searchTitles(prefix: String, language: String, limit: Int = 50) =
        database.searchTitles(prefix, language, limit)

    /** Local audit-backed Cast preview lookup; returns only Lead/Supporting film credits. */
    fun findMoviesByProfessional(name: String, language: String, limit: Int = 1) =
        database.findMoviesByProfessional(name, language, limit)

    /** Shared local preview lookup for exact Director/Composer credits. */
    fun findMoviesByProfessionalRole(name: String, language: String, roles: List<String>, limit: Int = 1) =
        database.findMoviesByProfessionalRole(name, language, roles, limit)

    /** Languages containing at least one audited Composer / Music Director credit. */
    fun findComposerLanguages(minimumMovieCount: Int = 8) = database.findComposerLanguages(minimumMovieCount)

    /** Unique audited Composer / Music Director names within one language. */
    fun findComposerNames(language: String, minimumMovieCount: Int = 8) =
        database.findComposerNames(language, minimumMovieCount)

    /** Audit-backed movies credited to a composer within the same language. */
    fun findMoviesByComposer(name: String, language: String) =
        database.findMoviesByComposer(name, language)

    /** One indexed audit lookup for all visible people in a Director/Composer landing list. */
    fun findLatestMoviesByProfessionals(names: List<String>, language: String, roles: List<String>) =
        database.findLatestMoviesByProfessionals(names, language, roles)

    /** Immediate local title matches; never used as final website search results. */
    fun searchPreviewTitles(query: String, language: String, limit: Int = 20) =
        database.searchPreviewTitles(query, language, limit)

    /** All audit records for a language, used by the local Rating filter. */
    fun findAllByLanguage(language: String) = database.findAllByLanguage(language)

    private fun fetchManifest(): JSONObject {
        val connection = openConnection(MANIFEST_URL)
        try {
            val status = connection.responseCode
            if (status !in 200..299) error("Catalogue manifest HTTP $status")
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val manifest = JSONObject(body)
            require(manifest.getInt("schema_version") == 1) { "Unsupported catalogue manifest schema" }
            require(manifest.getInt("catalogue_version") > 0) { "Invalid catalogue version" }
            require(manifest.getString("content_sha256").matches(Regex("[a-fA-F0-9]{64}"))) { "Invalid content fingerprint" }
            require(manifest.getString("file_sha256").matches(Regex("[a-fA-F0-9]{64}"))) { "Invalid file checksum" }
            require(manifest.getInt("record_count") > 0) { "Invalid catalogue record count" }
            return manifest
        } finally {
            connection.disconnect()
        }
    }

    private fun downloadCatalogue(fileName: String, expectedSha256: String) {
        require(fileName == "catalogue.json") { "Unexpected catalogue filename" }
        tempFile.parentFile?.mkdirs()
        val connection = openConnection(CATALOGUE_URL)
        try {
            val status = connection.responseCode
            if (status !in 200..299) error("Catalogue download HTTP $status")
            val digest = MessageDigest.getInstance("SHA-256")
            connection.inputStream.buffered().use { input ->
                FileOutputStream(tempFile).buffered().use { output ->
                    val buffer = ByteArray(32 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        digest.update(buffer, 0, count)
                        output.write(buffer, 0, count)
                    }
                }
            }
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            require(actual.equals(expectedSha256, ignoreCase = true)) {
                "Catalogue file checksum mismatch"
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun openConnection(address: String): HttpURLConnection =
        (URL(address).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 60_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "EinthusanTV-Android/1.0")
        }

    companion object {
        private const val TAG = "GitHubCatalogueStore"
        private const val DAILY_CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L
        private const val BASE_URL =
            "https://raw.githubusercontent.com/Vijaye82/EinthusanTV/feature/live-artwork-service/catalogue/current/"
        private const val MANIFEST_URL = BASE_URL + "manifest.json"
        private const val CATALOGUE_URL = BASE_URL + "catalogue.json"
    }
}
