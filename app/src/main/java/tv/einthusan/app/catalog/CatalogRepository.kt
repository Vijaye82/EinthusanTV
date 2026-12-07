package tv.einthusan.app.catalog

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.json.JSONArray
import org.jsoup.Jsoup
import java.net.URI
import java.net.URLDecoder
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Adapter for the Stremio-compatible Einthusan addon catalogue routes.
 * It consumes only the addon's published JSON catalog API; credentials and streams are not
 * requested by this catalogue client.
 */
class EinthusanCatalogRepository(
    private val baseUrl: String,
    private val artworkServiceBaseUrl: String = "",
    private val languages: List<String> = listOf(
        "tamil", "telugu", "hindi", "malayalam", "kannada", "bengali", "punjabi", "marathi"
    )
) : CatalogRepository {
    override suspend fun loadHome(): CatalogResult = withContext(Dispatchers.IO) {
        try {
            // Fetch language boards concurrently. Serial requests made cold-start wait
            // for every language in turn; the Einthusan posters are sufficient for the
            // first Home render, while TMDB artwork is resolved lazily for the featured film.
            val movies = coroutineScope {
                languages.map { language ->
                    async(Dispatchers.IO) {
                        requestMetas("/$language/catalog/movie/${language}_board.json")
                            .mapNotNull { it.toMovie(language) }
                    }
                }.awaitAll().flatten()
            }.distinctBy { it.id }.take(500)
            if (movies.isEmpty()) CatalogResult.Failure(
                "The catalogue service returned no titles. Check its availability and language configuration."
            ) else CatalogResult.Success(movies.toSnapshot())
        } catch (error: Exception) {
            CatalogResult.Failure("Could not load the Einthusan catalogue: ${error.message ?: "network error"}", error)
        }
    }

    override suspend fun search(query: CatalogQuery): CatalogResult = withContext(Dispatchers.IO) {
        try {
            val selectedLanguages = query.language?.let { listOf(it.lowercase()) } ?: languages
            val searchTerm = query.search?.trim().orEmpty()
            val alphabet = query.alphabet?.trim()?.uppercase()
            val movies = coroutineScope {
                selectedLanguages.map { language ->
                    async(Dispatchers.IO) {
                        if (searchTerm.isNotBlank() || alphabet != null) {
                            requestWebsiteResults(language, searchTerm, alphabet)
                        } else {
                            requestAllMetas("/$language/catalog/movie/$language.json")
                                .mapNotNull { it.toMovie(language) }
                        }
                    }
                }.awaitAll().flatten()
            }.distinctBy { it.id }.filter { movie ->
                (query.genre == null || movie.genres.any { it.equals(query.genre, true) }) &&
                    (query.year == null || movie.year == query.year)
            }.let { list ->
                when (query.sort) {
                    CatalogQuery.Sort.TITLE_ASC -> list.sortedBy { it.title.lowercase() }
                    CatalogQuery.Sort.YEAR_DESC -> list.sortedByDescending { it.year ?: 0 }
                    CatalogQuery.Sort.RATING_DESC -> list.sortedByDescending { it.rating ?: 0.0 }
                    CatalogQuery.Sort.RECENT -> list
                }
            }
            CatalogResult.Success(movies.toSnapshot())
        } catch (error: Exception) {
            CatalogResult.Failure("Catalogue search failed: ${error.message ?: "network error"}", error)
        }
    }

    /**
     * Search and A–Z browsing follow the same public results pages as the Einthusan Kodi
     * add-on. The Stremio feed is intentionally retained for Home and non-search discovery,
     * because it is a recently-added feed rather than the complete website archive.
     */
    private fun requestWebsiteResults(language: String, searchTerm: String, alphabet: String?): List<Movie> {
        val base = "https://einthusan.tv/movie/results/"
        val firstQuery = buildList {
            add("lang=${URLEncoder.encode(language, "UTF-8")}")
            when {
                alphabet == "#" -> add("find=Numbers")
                alphabet != null -> {
                    add("find=Alphabets")
                    add("alpha=${URLEncoder.encode(alphabet, "UTF-8")}")
                }
                searchTerm.isNotBlank() -> add("query=${URLEncoder.encode(searchTerm, "UTF-8")}")
            }
        }.joinToString("&")

        val found = linkedMapOf<String, Movie>()
        var pageCount = 1
        var reportedResultCount = 0
        var firstPageWatchLinks = 0

        // Einthusan exposes the result count in its page heading and uses an explicit
        // ?page=N parameter. Keep the complete pagination walk, but parse watch links
        // independently of the site's presentational card class names.
        for (pageNumber in 1..60) {
            val pageUrl = if (pageNumber == 1) "$base?$firstQuery"
                else "$base?$firstQuery&page=$pageNumber"
            val connection = (URL(pageUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 12_000
                readTimeout = 25_000
                instanceFollowRedirects = true
                setRequestProperty("Accept", "text/html,application/xhtml+xml")
                setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36")
            }
            val html = try {
                val status = connection.responseCode
                if (status !in 200..299) throw IllegalStateException("Einthusan search HTTP $status")
                connection.inputStream.bufferedReader().use { it.readText() }
            } finally {
                connection.disconnect()
            }

            val document = Jsoup.parse(html, pageUrl)
            if (pageNumber == 1) {
                val headingText = document.text()
                val pagination = Regex(
                    """Page\s+\d+\s+of\s+(\d+)\s*\(\s*(\d+)\s+results""",
                    RegexOption.IGNORE_CASE
                ).find(headingText)
                pageCount = (pagination?.groupValues?.get(1)?.toIntOrNull() ?: 1).coerceIn(1, 60)
                reportedResultCount = pagination?.groupValues?.get(2)?.toIntOrNull() ?: 0
            }

            // The website has used more than one wrapper around its movie cards.
            // Locate every actual /watch/ link first; then use its nearest card-like
            // ancestor for the title, poster and synopsis. This avoids a silent zero
            // result when a CSS wrapper class changes but the watch links remain.
            val watchAnchors = document.select("a[href]").filter {
                it.attr("href").contains("/watch/", ignoreCase = true)
            }
            if (pageNumber == 1) firstPageWatchLinks = watchAnchors.size

            for (anchor in watchAnchors) {
                val watchUrl = runCatching { URI(anchor.attr("abs:href")) }.getOrNull() ?: continue
                val movieId = Regex("/watch/([^/]+)/?").find(watchUrl.path.orEmpty())
                    ?.groupValues?.getOrNull(1) ?: continue

                val card = anchor.parents().firstOrNull { it.hasClass("block1") }
                    ?: anchor.parents().firstOrNull { it.selectFirst("h3") != null }
                    ?: anchor.parent()
                    ?: anchor
                val title = (card.selectFirst("h3")?.text()
                    ?: card.selectFirst("h2")?.text()
                    ?: anchor.text()).trim()
                if (title.isBlank()) continue

                val movieLanguage = watchUrl.rawQuery.orEmpty().split("&")
                    .firstOrNull { it.startsWith("lang=") }
                    ?.substringAfter("=")?.let { URLDecoder.decode(it, "UTF-8") }
                    ?.takeIf { it.isNotBlank() } ?: language

                val imageElement = card.selectFirst("img")
                val poster = imageElement?.let { image ->
                    listOf(image.absUrl("src"), image.absUrl("data-src"), image.absUrl("data-original"))
                        .firstOrNull { it.startsWith("https://") || it.startsWith("http://") }
                }
                val synopsis = card.selectFirst("p.synopsis")?.text()?.trim()?.takeIf { it.isNotBlank() }
                    ?: card.selectFirst(".synopsis")?.text()?.trim()?.takeIf { it.isNotBlank() }
                val id = "einthusan_${movieLanguage}_$movieId"
                found.putIfAbsent(id, Movie(
                    id = id,
                    einthusanId = movieId,
                    title = title,
                    language = movieLanguage.replaceFirstChar { it.uppercase() },
                    year = null,
                    synopsis = synopsis,
                    posterUrl = poster,
                    languageVerified = false
                ))
            }

            if (pageNumber >= pageCount || found.size >= 1000) break
        }

        // Never report a successful empty search when the site itself says it has
        // results. Surface the mismatch so it can be diagnosed instead of hiding it.
        if (found.isEmpty() && reportedResultCount > 0) {
            throw IllegalStateException(
                "Einthusan listed $reportedResultCount results across $pageCount pages, " +
                    "but the app could not read any movie links (first-page links=$firstPageWatchLinks)."
            )
        }
        return found.values.toList()
    }

    private fun cleanWebsiteText(value: String): String = value
        .replace(Regex("<[^>]+>"), " ")
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&nbsp;", " ")
        .replace(Regex("\\s+"), " ")
        .trim()


    /**
     * Prefer TMDB artwork through the public Render API endpoint, falling back to the
     * catalogue's Einthusan artwork when TMDB has no match or the request fails. The TMDB
     * token stays on the service; the TV app sends title metadata and receives image URLs only.
     * A catalogue refresh looks up at most 40 entries, with four requests in flight.
     */
    suspend fun lookupArtwork(id: String, title: String, year: String, language: String): Pair<String?, String?>? =
        withContext(Dispatchers.IO) {
            val serviceUrl = artworkServiceBaseUrl.trim().trimEnd('/')
            if (serviceUrl.isBlank()) null else requestArtwork(id, title, year, language, serviceUrl)
                ?.let { it.posterUrl to it.backgroundUrl }
        }

    /**
     * Resolve a TMDB-listed YouTube trailer for the Home hero only. The service filters
     * videos to Trailer/Teaser types, so the client never guesses from a title or URL.
     */
    suspend fun lookupTrailer(
        id: String, title: String, year: String, language: String,
        onDiagnostic: (String) -> Unit = {}
    ): String? = withContext(Dispatchers.IO) {
        val serviceUrl = artworkServiceBaseUrl.trim().trimEnd('/')
        if (serviceUrl.isBlank()) {
            onDiagnostic("LOOKUP skipped: artwork service URL is blank")
            null
        } else {
            onDiagnostic("LOOKUP request title=${title.take(100)} year=$year language=$language id=$id")
            requestTrailer(id, title, year, language, serviceUrl, onDiagnostic)
        }
    }

    /**
     * Only promote a catalogue entry when TMDB independently confirms the requested
     * language and supplies a landscape backdrop. This prevents mismatched-language
     * titles or portrait/title artwork being used as the Home feature banner.
     */
    suspend fun lookupVerifiedLanguageBackdrop(
        id: String, title: String, year: String, expectedLanguage: String
    ): Pair<String, String>? = withContext(Dispatchers.IO) {
        val serviceUrl = artworkServiceBaseUrl.trim().trimEnd('/')
        if (serviceUrl.isBlank() || expectedLanguage.isBlank() || expectedLanguage == "All") {
            return@withContext null
        }
        val artwork = requestArtwork(id, title, year, expectedLanguage, serviceUrl, includeTrailer = false) ?: return@withContext null
        val backdrop = artwork.backgroundUrl?.takeIf { it.isNotBlank() } ?: return@withContext null
        if (!artwork.language.equals(expectedLanguage, ignoreCase = true)) return@withContext null
        (artwork.posterUrl ?: "") to backdrop
    }

    suspend fun loadDiscoveryPeople(kind: String, language: String): List<DiscoveryPerson> =
        withContext(Dispatchers.IO) {
            val serviceUrl = artworkServiceBaseUrl.trim().trimEnd('/')
            if (serviceUrl.isBlank()) return@withContext emptyList()
            val query = "kind=${URLEncoder.encode(kind, "UTF-8")}&language=${URLEncoder.encode(language, "UTF-8")}"
            val connection = (URL("$serviceUrl/v1/discovery/people?$query").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 35_000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "EinthusanTV-Android/1.0")
            }
            try {
                if (connection.responseCode !in 200..299) return@withContext emptyList()
                val payload = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                val people = payload.optJSONArray("people") ?: return@withContext emptyList()
                (0 until people.length()).mapNotNull { index ->
                    val person = people.optJSONObject(index) ?: return@mapNotNull null
                    val image = person.optString("profileUrl")
                    if (!image.startsWith("https://")) return@mapNotNull null
                    DiscoveryPerson(
                        id = person.optString("id"),
                        name = person.optString("name"),
                        knownFor = person.optString("knownFor"),
                        profileUrl = image
                    )
                }
            } finally {
                connection.disconnect()
            }
        }

    private fun requestTrailer(
        id: String, title: String, year: String, language: String, serviceUrl: String,
        onDiagnostic: (String) -> Unit
    ): String? = runCatching {
        val query = listOf(
            "id" to id,
            "title" to title,
            "year" to year,
            "language" to language
        ).joinToString("&") { (key, value) ->
            "$key=${URLEncoder.encode(value, "UTF-8")}"
        }
        val connection = (URL("$serviceUrl/v1/artwork?$query").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            // TMDB performs locale + English searches and then fetches artwork and videos.
            // Allow for cold starts and upstream latency instead of silently dropping previews.
            readTimeout = 60_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "EinthusanTV-Android/1.0")
        }
        try {
            val status = connection.responseCode
            if (status !in 200..299) throw IllegalStateException("Trailer lookup HTTP $status")
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val returnedId = JSONObject(body).optString("trailerId").takeIf { it.matches(Regex("[A-Za-z0-9_-]{11}")) }
            onDiagnostic("LOOKUP HTTP=$status result=${if (returnedId == null) "NO_TRAILER_ID" else "TRAILER_ID_RETURNED"}")
            returnedId
        } finally {
            connection.disconnect()
        }
    }.onFailure { error ->
        onDiagnostic("LOOKUP failed: ${error.javaClass.simpleName}: ${error.message}")
    }.getOrNull()

    private suspend fun enrichArtwork(movies: List<Movie>): List<Movie> {
        val serviceUrl = artworkServiceBaseUrl.trim().trimEnd('/')
        if (serviceUrl.isBlank() || movies.isEmpty()) return movies

        // Query TMDB for every title in the capped batch so its artwork can take priority
        // over Einthusan artwork that is already present in the catalogue.
        val candidates = movies.take(40)
        if (candidates.isEmpty()) return movies

        val artworkById = runCatching {
            coroutineScope {
                candidates.map { movie ->
                    async(Dispatchers.IO) { movie.id to requestArtwork(movie.id, movie.title, movie.year?.toString() ?: "", movie.language, serviceUrl) }
                }.awaitAll().mapNotNull { (id, artwork) ->
                    artwork?.let { id to it }
                }.toMap()
            }
        }.getOrElse { emptyMap() }

        return movies.map { movie ->
            val artwork = artworkById[movie.id] ?: return@map movie
            movie.copy(
                posterUrl = artwork.posterUrl ?: movie.posterUrl,
                backgroundUrl = artwork.backgroundUrl ?: movie.backgroundUrl,
                language = artwork.language ?: movie.language,
                languageVerified = artwork.language != null
            )
        }
    }

    private data class ArtworkInfo(val posterUrl: String?, val backgroundUrl: String?, val language: String?)

    private fun requestArtwork(
        id: String, title: String, year: String, language: String, serviceUrl: String,
        includeTrailer: Boolean = true
    ): ArtworkInfo? = runCatching {
        val query = listOf(
            "id" to id,
            "title" to title,
            "year" to year,
            "language" to language,
            "includeTrailer" to includeTrailer.toString()
        ).joinToString("&") { (key, value) ->
            "$key=${URLEncoder.encode(value, "UTF-8")}"
        }
        val connection = (URL("$serviceUrl/v1/artwork?$query").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            // The free Render instance may need up to about a minute to wake.
            // Do not discard the featured-film lookup during a normal cold start.
            connectTimeout = 10_000
            readTimeout = 70_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "EinthusanTV-Android/1.0")
        }
        try {
            val status = connection.responseCode
            if (status !in 200..299) throw IllegalStateException("Artwork service HTTP $status")
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val result = JSONObject(body)
            val poster = result.optString("posterUrl").takeIf {
                it.startsWith("https://") || it.startsWith("http://")
            }
            val background = result.optString("backgroundUrl").takeIf {
                it.startsWith("https://") || it.startsWith("http://")
            }
            val languageCode = result.optString("languageCode").takeIf { it.isNotBlank() && it != "null" }
            val detectedLanguage = when (languageCode) {
                "ta" -> "Tamil"; "hi" -> "Hindi"; "te" -> "Telugu"; "ml" -> "Malayalam"
                "kn" -> "Kannada"; "bn" -> "Bengali"; "pa" -> "Punjabi"; "mr" -> "Marathi"
                else -> null
            }
            ArtworkInfo(poster, background, detectedLanguage)
        } finally {
            connection.disconnect()
        }
    }.getOrNull()

    /**
     * Read every page exposed by the Stremio-compatible catalogue. The standard
     * skip parameter is used in 100-item increments. If an addon ignores paging,
     * duplicate IDs terminate the scan instead of looping forever.
     */
    private fun requestAllMetas(path: String): List<JSONObject> {
        val collected = linkedMapOf<String, JSONObject>()
        var skip = 0
        repeat(100) {
            val separator = if (path.contains("?")) "&" else "?"
            val page = requestMetas(path + separator + "skip=" + skip)
            if (page.isEmpty()) return collected.values.toList()
            val before = collected.size
            page.forEach { item ->
                val id = item.optString("id").takeIf { it.isNotBlank() }
                if (id != null) collected.putIfAbsent(id, item)
            }
            if (collected.size == before || page.size < 100) return collected.values.toList()
            skip += page.size
        }
        return collected.values.toList()
    }
    private fun requestMetas(path: String): List<JSONObject> {
        val connection = (URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12_000
            readTimeout = 20_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "EinthusanTV-Android/1.0")
        }
        try {
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (status !in 200..299) throw IllegalStateException("Catalogue HTTP $status")
            val metas = JSONObject(body).optJSONArray("metas") ?: return emptyList()
            return (0 until metas.length()).mapNotNull { metas.optJSONObject(it) }
        } finally {
            connection.disconnect()
        }
    }

    private fun extractYouTubeId(source: String?): String? {
        val value = source?.trim().orEmpty()
        if (value.isBlank()) return null
        return Regex("(?:youtu\\.be/|youtube\\.com/(?:watch\\?v=|embed/|shorts/))([A-Za-z0-9_-]{11})")
            .find(value)?.groupValues?.getOrNull(1)
            ?: Regex("^([A-Za-z0-9_-]{11})").find(value)?.groupValues?.getOrNull(1)
    }

    private fun JSONObject.toMovie(language: String): Movie? {
        val movieId = optString("id").takeIf { it.isNotBlank() } ?: return null
        val movieTitle = optString("name").takeIf { it.isNotBlank() } ?: return null
        val yearText = optString("releaseInfo").takeIf { it.isNotBlank() } ?: optString("year")
        val year = Regex("(19|20)\\d{2}").find(yearText)?.value?.toIntOrNull()
        val genresJson = optJSONArray("genres")
        val genres = if (genresJson == null) emptyList() else
            (0 until genresJson.length()).map { genresJson.optString(it) }.filter { it.isNotBlank() }
        val castJson = optJSONArray("cast")
        val cast = if (castJson == null) emptyList() else
            (0 until castJson.length()).map { castJson.optString(it) }.filter { it.isNotBlank() }
        val rating = optString("imdbRating").toDoubleOrNull()
        val runtime = Regex("(\\d+)").find(optString("runtime"))?.value?.toIntOrNull()
        return Movie(
            id = movieId,
            title = movieTitle,
            einthusanId = optString("EinthusanID").takeIf { it.isNotBlank() } ?: movieId.removePrefix("einthusan_").takeIf { movieId.startsWith("einthusan_") },
            language = language.replaceFirstChar { it.uppercase() },
            year = year,
            genres = genres,
            synopsis = optString("description").takeIf { it.isNotBlank() },
            posterUrl = optString("poster").takeIf { it.startsWith("https://") || it.startsWith("http://") },
            backgroundUrl = optString("background").takeIf { it.startsWith("https://") || it.startsWith("http://") },
            cast = cast,
            director = optString("director").takeIf { it.isNotBlank() },
            rating = rating,
            runtimeMinutes = runtime,
            // Prefer the trailer URL extracted directly from the Einthusan film page.
            trailerId = optJSONArray("trailers")?.optJSONObject(0)?.optString("source")
                ?.let(::extractYouTubeId),
            languageVerified = false
        )
    }

    private fun List<Movie>.toSnapshot() = CatalogSnapshot(
        sections = listOf(CatalogSection("all", "All Movies", movies = this)),
        languages = map { it.language }.distinct().sorted(),
        genres = flatMap { it.genres }.distinct().sorted(),
        years = mapNotNull { it.year }.distinct().sortedDescending(),
        updatedAtEpochMs = System.currentTimeMillis()
    )
}
