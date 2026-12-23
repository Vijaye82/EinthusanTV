package tv.einthusan.app.catalog

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/**
 * Page-aware search cache. Each Einthusan page is stored independently so a refreshed
 * page can replace its old membership (including removals) without discarding other pages.
 */
data class CachedSearchPages(
    val pageCount: Int,
    val expectedCount: Int?,
    val pages: Map<Int, List<Movie>>,
    val savedAtMs: Long = System.currentTimeMillis(),
    val appVersionCode: Int = 1
) {
    val movies: List<Movie> get() = pages.toSortedMap().values.flatten().distinctBy { it.id }

    /**
     * Cached Year/Decade cards may be shown immediately, but quality badges are only
     * trustworthy for a bounded period. Keep the cached movie membership and artwork
     * during an outage while withholding potentially obsolete quality/Dubbed/CC markers.
     */
    fun moviesForDisplay(
        pageRange: IntRange,
        nowMs: Long,
        qualityMetadataMaxAgeMs: Long,
        currentAppVersionCode: Int
    ): List<Movie> {
        val qualityIsFresh = appVersionCode == currentAppVersionCode &&
            nowMs - savedAtMs <= qualityMetadataMaxAgeMs
        return pages.filterKeys { it in pageRange }.toSortedMap().values.flatten()
            .map { movie ->
                if (qualityIsFresh) movie else movie.copy(
                    qualityLabel = null,
                    isDubbed = false,
                    hasSubtitles = false
                )
            }
            .distinctBy { it.id }
    }
}

/**
 * Small on-device cache for website search pages and the persistent browse index.
 *
 * Movie metadata and page membership are stored independently. Posters remain remote URLs
 * and are fetched by Coil when a card is displayed, so the cache never downloads poster files.
 */
class CatalogSearchCache(context: Context) {
    private val appVersionCode = tv.einthusan.app.BuildConfig.VERSION_CODE
    private val directory = File(context.noBackupFilesDir, "catalogue-search-cache").apply { mkdirs() }

    fun read(key: String, maxAgeMs: Long = CACHE_TTL_MS): List<Movie>? = runCatching {
        val file = fileFor(key)
        if (!file.isFile) return null
        if (System.currentTimeMillis() - file.lastModified() > maxAgeMs) return null
        val root = JSONObject(file.readText(Charsets.UTF_8))
        val movies = root.optJSONArray("movies") ?: return null
        val restored = (0 until movies.length()).mapNotNull { index ->
            movies.optJSONObject(index)?.toMovie()
        }
        restored.takeIf { it.isNotEmpty() }
    }.getOrNull()

    /** Read page data even when stale; search displays it first and validates it online. */
    fun readSearchPages(key: String): CachedSearchPages? = runCatching {
        val file = fileFor(key)
        if (!file.isFile) return null
        val root = JSONObject(file.readText(Charsets.UTF_8))
        if (root.optInt("version") != 2) return null
        val pageArray = root.optJSONArray("pages") ?: return null
        val pages = linkedMapOf<Int, List<Movie>>()
        for (index in 0 until pageArray.length()) {
            val page = pageArray.optJSONObject(index) ?: continue
            val pageNumber = page.optInt("number")
            val movies = page.optJSONArray("movies") ?: continue
            if (pageNumber > 0) {
                pages[pageNumber] = (0 until movies.length()).mapNotNull { movies.optJSONObject(it)?.toMovie() }
            }
        }
        if (pages.isEmpty()) null else CachedSearchPages(
            pageCount = root.optInt("pageCount", pages.keys.maxOrNull() ?: 1).coerceAtLeast(1),
            expectedCount = if (root.isNull("expectedCount")) null else root.optInt("expectedCount"),
            pages = pages,
            savedAtMs = root.optLong("savedAt", file.lastModified()),
            appVersionCode = root.optInt("appVersionCode", 0)
        )
    }.getOrNull()

    /** Atomically replace page membership while retaining other already cached pages. */
    fun writeSearchPages(key: String, entry: CachedSearchPages) {
        if (entry.pages.isEmpty()) return
        runCatching {
            val root = JSONObject()
                .put("version", 2)
                .put("savedAt", entry.savedAtMs)
                .put("appVersionCode", appVersionCode)
                .put("pageCount", entry.pageCount)
                .put("expectedCount", entry.expectedCount ?: JSONObject.NULL)
            root.put("pages", JSONArray().also { array ->
                entry.pages.toSortedMap().forEach { (number, movies) ->
                    array.put(JSONObject().put("number", number).put(
                        "movies", JSONArray().also { movieArray -> movies.forEach { movieArray.put(it.toJson()) } }
                    ))
                }
            })
            val target = fileFor(key)
            val temporary = File(directory, target.name + ".tmp")
            temporary.writeText(root.toString(), Charsets.UTF_8)
            if (!temporary.renameTo(target)) {
                target.writeText(root.toString(), Charsets.UTF_8)
                temporary.delete()
            }
            trim()
        }
    }

    /** Merge one marker record into a cache snapshot without discarding other movie identities. */
    @Synchronized
    fun upsertMovie(key: String, identity: String, movie: Movie) {
        val merged = read(key, Long.MAX_VALUE).orEmpty()
            .filterNot { existing ->
                val existingYear = existing.year ?: return@filterNot false
                val title = existing.title.trim().lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
                "${existing.language.lowercase()}|$existingYear|$title" == identity
            } + movie
        write(key, merged)
    }

    fun write(key: String, movies: List<Movie>) {
        if (movies.isEmpty()) return
        runCatching {
            val root = JSONObject().put("version", 1).put("savedAt", System.currentTimeMillis())
            root.put("movies", JSONArray().also { array -> movies.forEach { array.put(it.toJson()) } })
            val target = fileFor(key)
            val temporary = File(directory, target.name + ".tmp")
            temporary.writeText(root.toString(), Charsets.UTF_8)
            if (!temporary.renameTo(target)) {
                target.writeText(root.toString(), Charsets.UTF_8)
                temporary.delete()
            }
            trim()
        }
    }

    /** Persist compact website metadata separately from movie result pages. */
    fun readText(key: String, maxAgeMs: Long = 30L * 60L * 1000L): String? = runCatching {
        val file = fileFor("metadata|" + key)
        if (!file.isFile || System.currentTimeMillis() - file.lastModified() > maxAgeMs) return null
        JSONObject(file.readText(Charsets.UTF_8)).optString("payload").takeIf { it.isNotBlank() }
    }.getOrNull()

    /** Read a saved metadata payload regardless of age for outage fallback. */
    fun readTextLastKnown(key: String): String? = runCatching {
        val file = fileFor("metadata|" + key)
        if (!file.isFile) return null
        JSONObject(file.readText(Charsets.UTF_8)).optString("payload").takeIf { it.isNotBlank() }
    }.getOrNull()

    /** Keep last-known-good metadata on disk; callers decide whether to refresh it. */
    fun writeText(key: String, value: String) {
        runCatching {
            val target = fileFor("metadata|" + key)
            val temporary = File(directory, target.name + ".tmp")
            temporary.writeText(JSONObject().put("payload", value).toString(), Charsets.UTF_8)
            if (!temporary.renameTo(target)) {
                target.writeText(temporary.readText(Charsets.UTF_8), Charsets.UTF_8)
                temporary.delete()
            }
            trim()
        }
    }

    private fun fileFor(key: String): File {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(key.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return File(directory, "$digest.json")
    }

    private fun trim() {
        val files = directory.listFiles()?.filter { it.isFile && it.extension == "json" }.orEmpty()
            .sortedByDescending { it.lastModified() }
        var totalBytes = 0L
        files.forEachIndexed { index, file ->
            totalBytes += file.length()
            if (index >= MAX_ENTRIES || totalBytes > MAX_BYTES) file.delete()
        }
    }

    private fun Movie.toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("title", title)
        .put("einthusanId", einthusanId ?: JSONObject.NULL)
        .put("language", language)
        .put("year", year ?: JSONObject.NULL)
        .put("genres", JSONArray(genres))
        .put("synopsis", synopsis ?: JSONObject.NULL)
        .put("posterUrl", posterUrl ?: JSONObject.NULL)
        .put("backgroundUrl", backgroundUrl ?: JSONObject.NULL)
        .put("cast", JSONArray(cast))
        .put("director", director ?: JSONObject.NULL)
        .put("rating", rating ?: JSONObject.NULL)
        .put("runtimeMinutes", runtimeMinutes ?: JSONObject.NULL)
        .put("trailerId", trailerId ?: JSONObject.NULL)
        .put("languageVerified", languageVerified)
        .put("qualityLabel", qualityLabel ?: JSONObject.NULL)
        .put("isDubbed", isDubbed)
        .put("hasSubtitles", hasSubtitles)

    private fun JSONObject.toMovie(): Movie? {
        val id = optString("id").takeIf { it.isNotBlank() } ?: return null
        val title = optString("title").takeIf { it.isNotBlank() } ?: return null
        fun stringOrNull(name: String): String? = optString(name).takeIf { it.isNotBlank() && it != "null" }
        fun stringList(name: String): List<String> {
            val array = optJSONArray(name) ?: return emptyList()
            return (0 until array.length()).map { array.optString(it) }.filter { it.isNotBlank() }
        }
        return Movie(
            id = id,
            title = title,
            einthusanId = stringOrNull("einthusanId"),
            language = optString("language", "Tamil"),
            year = if (isNull("year")) null else optInt("year"),
            genres = stringList("genres"),
            synopsis = stringOrNull("synopsis"),
            posterUrl = stringOrNull("posterUrl"),
            backgroundUrl = stringOrNull("backgroundUrl"),
            cast = stringList("cast"),
            director = stringOrNull("director"),
            rating = if (isNull("rating")) null else optDouble("rating"),
            runtimeMinutes = if (isNull("runtimeMinutes")) null else optInt("runtimeMinutes"),
            trailerId = stringOrNull("trailerId"),
            languageVerified = optBoolean("languageVerified", false),
            qualityLabel = stringOrNull("qualityLabel"),
            isDubbed = optBoolean("isDubbed", false),
            hasSubtitles = optBoolean("hasSubtitles", false)
        )
    }

    private companion object {
        const val CACHE_TTL_MS = 7L * 24L * 60L * 60L * 1000L
        const val MAX_ENTRIES = 40
        const val MAX_BYTES = 8L * 1024L * 1024L
    }
}
