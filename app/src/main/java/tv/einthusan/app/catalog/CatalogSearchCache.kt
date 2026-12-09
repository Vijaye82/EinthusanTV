package tv.einthusan.app.catalog

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/**
 * Small on-device cache for completed website search collections.
 *
 * Only movie metadata is stored. Posters remain remote URLs and are fetched by Coil
 * when a card is actually displayed, so the cache never downloads poster files.
 */
class CatalogSearchCache(context: Context) {
    private val directory = File(context.noBackupFilesDir, "catalogue-search-cache").apply { mkdirs() }

    fun read(key: String): List<Movie>? = runCatching {
        val file = fileFor(key)
        if (!file.isFile) return null
        if (System.currentTimeMillis() - file.lastModified() > CACHE_TTL_MS) {
            file.delete()
            return null
        }
        val root = JSONObject(file.readText(Charsets.UTF_8))
        val movies = root.optJSONArray("movies") ?: return null
        val restored = (0 until movies.length()).mapNotNull { index ->
            movies.optJSONObject(index)?.toMovie()
        }
        restored.takeIf { it.isNotEmpty() }
    }.getOrNull()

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
