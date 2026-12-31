package tv.einthusan.app.catalog

import android.util.Log

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import org.json.JSONArray
import org.jsoup.Jsoup
import java.net.URI
import java.net.URLDecoder
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/**
 * Adapter for the Stremio-compatible Einthusan addon catalogue routes.
 * It consumes only the addon's published JSON catalog API; credentials and streams are not
 * requested by this catalogue client.
 */
private const val BROWSE_INDEX_REFRESH_MS = 24L * 60L * 60L * 1000L
private const val HOME_SEARCH_MARKER_CACHE_TTL_MS = 30L * 60L * 1000L
private const val HOME_SEARCH_MARKER_CACHE_KEY = "home-search-markers-v3"
private const val YEAR_SEARCH_QUALITY_CACHE_TTL_MS = 24L * 60L * 60L * 1000L

class EinthusanCatalogRepository(
    private val baseUrl: String,
    private val artworkServiceBaseUrl: String = "",
    private val languages: List<String> = listOf(
        "tamil", "telugu", "hindi", "malayalam", "kannada", "bengali", "punjabi", "marathi"
    ),
    private val searchCache: CatalogSearchCache? = null,
    private val approvedCatalogueProvider: () -> JSONObject? = { null }
) : CatalogRepository {
    override suspend fun loadHome(): CatalogResult = withContext(Dispatchers.IO) {
        try {
            // Fetch language boards concurrently. Serial requests made cold-start wait
            // for every language in turn; the Einthusan posters are sufficient for the
            // first Home render, while TMDB artwork is resolved lazily for the featured film.
            val languageBoards = coroutineScope {
                languages.map { language ->
                    async(Dispatchers.IO) {
                        language to requestMetas("/$language/catalog/movie/${language}_board.json")
                            .mapNotNull { it.toMovie(language) }
                    }
                }.awaitAll()
            }
            // Only a complete refresh is authoritative. An empty language board
            // may be a transient upstream response, not a real catalogue deletion.
            val emptyBoards = languageBoards.filter { it.second.isEmpty() }.map { it.first }
            val movies = languageBoards.flatMap { it.second }.distinctBy { it.id }.take(500)
            if (emptyBoards.isNotEmpty() || movies.size < 20) {
                val reason = if (emptyBoards.isNotEmpty()) "empty language boards: " + emptyBoards.joinToString()
                    else "only " + movies.size + " titles returned"
                return@withContext CatalogResult.Failure(
                    "The catalogue refresh was incomplete (" + reason + "). Keeping the saved Home catalogue and retrying later."
                )
            }

            // Enrich the Home snapshot from Einthusan Search Results HTML. The
            // per-title marker cache avoids repeating successful lookups on every refresh.
            val homeMoviesWithWebsiteMetadata = enrichHomeWithSearchResults(movies)
            if (homeMoviesWithWebsiteMetadata.isEmpty()) CatalogResult.Failure(
                "The catalogue service returned no titles. Check its availability and language configuration."
            ) else CatalogResult.Success(homeMoviesWithWebsiteMetadata.toSnapshot())
        } catch (error: Exception) {
            CatalogResult.Failure("Could not load the Einthusan catalogue: ${error.message ?: "network error"}", error)
        }
    }

    override suspend fun search(
        query: CatalogQuery,
        onPartialResults: suspend (CatalogSnapshot) -> Unit
    ): CatalogResult = withContext(Dispatchers.IO) {
        try {
            val selectedLanguages = query.language?.let { listOf(it.lowercase()) } ?: languages
            val searchTerm = query.search?.trim().orEmpty()
            val alphabet = query.alphabet?.trim()?.uppercase()
            val websiteQuery = query.websiteQuery?.trim()?.trimStart('?')
            val isWebsiteQuery = !websiteQuery.isNullOrBlank() || searchTerm.isNotBlank() || alphabet != null
            val isYearBrowse = websiteQuery?.contains("find=Year", ignoreCase = true) == true ||
                websiteQuery?.contains("find=Decade", ignoreCase = true) == true
            val isRatingBrowse = websiteQuery
                ?.let { Regex("(?i)(?:^|&)find=Rating(?:&|$)").containsMatchIn(it) }
                ?: false
            val isRecentBrowse = websiteQuery
                ?.let { Regex("(?i)(?:^|&)find=Recent(?:&|$)").containsMatchIn(it) }
                ?: false
            val isRegionalHitsBrowse = websiteQuery
                ?.let { Regex("(?i)(?:^|&)find=RegionalHit(?:&|$)").containsMatchIn(it) }
                ?: false
            val isPopularityBrowse = websiteQuery
                ?.let { Regex("(?i)(?:^|&)find=Popularity(?:&|$)").containsMatchIn(it) }
                ?: false
            fun cacheKey(language: String) = if (isYearBrowse) {
                // Keep Year/Decade page membership in its own cache namespace.
                // Alphabet, text Search and Cast retain their existing website-v17 keys.
                "website-year-v1|" + language + "|" + websiteQuery.orEmpty()
            } else {
                "website-v17|" + language + "|" + alphabet.orEmpty() + "|" + searchTerm.lowercase() + "|" + websiteQuery.orEmpty() + "|start=" + query.websiteStartPage.coerceAtLeast(1) + "|end=" + (query.websiteEndPage ?: 0)
            }

            val cachedSearchPages = if (isWebsiteQuery) {
                selectedLanguages.associateWith { language ->
                    searchCache?.readSearchPages(cacheKey(language))
                }
            } else emptyMap()
            val cachedWebsitePageSize = if (selectedLanguages.size > 1) 1 else 5
            val requestedWebsiteFirstPage = query.websiteStartPage.coerceAtLeast(1) + query.resultPage.coerceAtLeast(0) * cachedWebsitePageSize
            val requestedWebsiteLastPage = requestedWebsiteFirstPage + cachedWebsitePageSize - 1
            val partialMoviesByLanguage = selectedLanguages.associateWith { language ->
                val cached = cachedSearchPages[language]
                if (isYearBrowse && cached != null) {
                    val ageMs = System.currentTimeMillis() - cached.savedAtMs
                    if (ageMs > YEAR_SEARCH_QUALITY_CACHE_TTL_MS) {
                        Log.i(
                            "EinthusanCatalog",
                            "YEAR_SEARCH cached quality metadata expired ageMs=$ageMs; retaining cached cards without quality markers while refreshing"
                        )
                    }
                    cached.moviesForDisplay(
                        requestedWebsiteFirstPage..requestedWebsiteLastPage,
                        System.currentTimeMillis(),
                        YEAR_SEARCH_QUALITY_CACHE_TTL_MS,
                        tv.einthusan.app.BuildConfig.VERSION_CODE
                    )
                } else {
                    cached?.pages.orEmpty()
                        .filterKeys { it in requestedWebsiteFirstPage..requestedWebsiteLastPage }
                        .toSortedMap().values.flatten()
                }
            }.toMutableMap()
            val partialResultCounts = selectedLanguages.associateWith { language ->
                cachedSearchPages[language]?.expectedCount ?: 0
            }.toMutableMap()
            val partialPageCounts = selectedLanguages.associateWith { language ->
                cachedSearchPages[language]?.let { cached ->
                    if (isYearBrowse) ((cached.expectedCount ?: (cached.pageCount * 6)) + 29) / 30
                    else if (selectedLanguages.size > 1) ((cached.expectedCount ?: (cached.pageCount * 6)) + 29) / 30
                    else (cached.pageCount + 4) / 5
                } ?: 1
            }.toMutableMap()
            val partialMutex = kotlinx.coroutines.sync.Mutex()
            suspend fun publishLanguagePartial(language: String, snapshot: CatalogSnapshot) {
                partialMutex.withLock {
                    partialMoviesByLanguage[language] = snapshot.sections.flatMap { it.movies }
                    snapshot.totalPages?.let { partialPageCounts[language] = it }
                    snapshot.totalResults?.let { partialResultCounts[language] = it }
                    val combined = selectedLanguages.flatMap { partialMoviesByLanguage[it].orEmpty() }
                        .distinctBy { it.id }
                    // Each language's website request enriches its own bounded 30-title
                    // batches before publishing. Do not run a second, stale global
                    // recovery pass here; it duplicated network work and referenced the
                    // pre-refactor helper that no longer exists.
                    val combinedSnapshot = filterAndSort(combined, query).toSnapshot(partialPageCounts.values.maxOrNull(), partialResultCounts.values.sum().takeIf { it > 0 })
                    withContext(Dispatchers.Main.immediate) {
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        onPartialResults(combinedSnapshot)
                    }
                }
            }
            if (isWebsiteQuery) {
                val cachedMovies = partialMoviesByLanguage.values.flatten().distinctBy { it.id }
                if (cachedMovies.isNotEmpty()) {
                    // Stale-while-revalidate: show saved pages immediately, then refresh
                    // the active and next app-page windows from Einthusan.
                    val cachedTotalPages = partialPageCounts.values.maxOrNull()
                    val cachedSnapshot = filterAndSort(cachedMovies, query).toSnapshot(cachedTotalPages, partialResultCounts.values.sum().takeIf { it > 0 })
                    withContext(Dispatchers.Main.immediate) {
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        onPartialResults(cachedSnapshot)
                    }
                    Log.i("EinthusanCatalog", "SEARCH page-cache hit movies=${cachedMovies.size}; refreshing active window")
                }
            }

            val movies = coroutineScope {
                selectedLanguages.map { language ->
                    async(Dispatchers.IO) {
                        if (isWebsiteQuery) {
                            requestWebsiteResults(
                                language, searchTerm, alphabet, query,
                                cachedSearchPages[language], cacheKey(language),
                                pagesPerAppPage = if (selectedLanguages.size > 1) 1 else 5,
                                prepareVisiblePerLanguage = false,
                                // Rating spans several live Einthusan pages. Keep successful
                                // pages visible if one page times out or is challenged, rather than
                                // failing the whole category and leaving the grid empty.
                                allowPartialPageFailures = isYearBrowse || isRatingBrowse || isRecentBrowse || isRegionalHitsBrowse || isPopularityBrowse,
                                onPartialResults = { languageSnapshot ->
                                    publishLanguagePartial(language, languageSnapshot)
                                }
                            )
                        } else {
                            requestAllMetas("/$language/catalog/movie/$language.json")
                                .mapNotNull { it.toMovie(language) }
                        }
                    }
                }.awaitAll().flatten()
            }.distinctBy { it.id }

            val indexedMovies = if (isWebsiteQuery) movies else {
                // The blank Search landing page is built from addon catalogue metas, just
                // like Home. Reuse Home’s identity-keyed Search-results marker cache so
                // its first-render cards receive the same real quality/Dubbed/CC labels
                // as typed website searches. The browse index remains the fallback source.
                enrichHomeWithSearchResults(enrichWithBrowseIndex(movies))
            }
            // Website result batches already carry their own parsed Einthusan result-card
            // markers and verified poster enrichment.
            val finalTotalPages = partialPageCounts.values.maxOrNull()
            val finalSnapshot = filterAndSort(indexedMovies, query).toSnapshot(finalTotalPages, partialResultCounts.values.sum().takeIf { it > 0 })
            if (isWebsiteQuery) {
                kotlinx.coroutines.withContext(Dispatchers.Main.immediate) {
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    onPartialResults(finalSnapshot)
                }
            }
            CatalogResult.Success(finalSnapshot)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            CatalogResult.Failure("Catalogue search failed: ${error.message ?: "network error"}", error)
        }
    }

    /**
     * Populate Home's movie records from the same Search Results HTML parser used by
     * interactive Search. A result is accepted only on exact Einthusan ID + language.
     * One consolidated cache file retains markers for the whole Home catalogue.
     */
    private fun markerIdentityKey(movie: Movie): String? {
        val year = movie.year ?: return null
        val title = movie.title.trim().lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
        if (title.isBlank()) return null
        return "${movie.language.lowercase()}|$year|$title"
    }

    private suspend fun enrichHomeWithSearchResults(movies: List<Movie>): List<Movie> = coroutineScope {
        val cachedByIdentity = searchCache
            ?.read(HOME_SEARCH_MARKER_CACHE_KEY, HOME_SEARCH_MARKER_CACHE_TTL_MS)
            .orEmpty()
            .mapNotNull { cached -> markerIdentityKey(cached)?.let { it to cached } }
            .toMap()
        val semaphore = kotlinx.coroutines.sync.Semaphore(3)
        val results = movies.map { movie ->
            async(Dispatchers.IO) {
                val identity = markerIdentityKey(movie)
                if (identity == null) {
                    Log.w("EinthusanCatalog", "HOME_SEARCH_MARKERS title=${movie.title} language=${movie.language} year=${movie.year} id=${movie.einthusanId} result=SKIPPED reason=missing_identity_field labels=[]")
                    return@async movie to null
                }
                val cached = cachedByIdentity[identity]
                val websiteMovie = if (cached != null) {
                    Log.i("EinthusanCatalog", "HOME_SEARCH_MARKERS title=${movie.title} language=${movie.language} year=${movie.year} catalogueId=${movie.einthusanId} result=CACHE_HIT websiteId=${cached.einthusanId} labels=${cached.qualityLabel.orEmpty()}")
                    cached
                } else {
                    val lookedUp = try {
                        semaphore.withPermit { lookupWebsiteSearchMarkersByIdentity(movie) }
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        Log.w("EinthusanCatalog", "HOME_SEARCH_MARKERS title=${movie.title} language=${movie.language} year=${movie.year} catalogueId=${movie.einthusanId} result=ERROR reason=${error.message} labels=[]")
                        null
                    }
                    if (lookedUp == null) {
                        Log.w("EinthusanCatalog", "HOME_SEARCH_MARKERS title=${movie.title} language=${movie.language} year=${movie.year} catalogueId=${movie.einthusanId} result=NOT_FOUND labels=[]")
                    } else {
                        Log.i("EinthusanCatalog", "HOME_SEARCH_MARKERS title=${movie.title} language=${movie.language} year=${movie.year} catalogueId=${movie.einthusanId} result=MATCH websiteId=${lookedUp.einthusanId} labels=${lookedUp.qualityLabel.orEmpty()} dubbed=${lookedUp.isDubbed} cc=${lookedUp.hasSubtitles}")
                    }
                    lookedUp
                }
                val enriched = if (websiteMovie == null) movie else movie.copy(
                    einthusanId = websiteMovie.einthusanId ?: movie.einthusanId,
                    qualityLabel = websiteMovie.qualityLabel,
                    isDubbed = websiteMovie.isDubbed,
                    hasSubtitles = websiteMovie.hasSubtitles
                )
                enriched to websiteMovie
            }
        }.awaitAll()

        val enriched = results.map { it.first }
        val markerRecords = results.mapNotNull { (original, matched) ->
            matched?.let { markerIdentityKey(original)?.let { key -> key to it } }
        }.toMap()
        if (markerRecords.isNotEmpty()) {
            // Keep successful detail/search lookups for identities outside the current Home feed.
            val mergedRecords = cachedByIdentity + markerRecords
            searchCache?.write(HOME_SEARCH_MARKER_CACHE_KEY, mergedRecords.values.toList())
        }
        val report = buildString {
            appendLine("EinthusanTV Home marker diagnostics")
            appendLine("Generated: ${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).format(java.util.Date())}")
            appendLine("Movies: ${movies.size} | Matched: ${markerRecords.size} | Missing: ${movies.size - markerRecords.size}")
            appendLine()
            results.forEach { (movie, matched) ->
                val status = when {
                    matched == null -> "NOT_FOUND"
                    cachedByIdentity[markerIdentityKey(movie)] != null -> "CACHE_HIT"
                    else -> "MATCH"
                }
                val source = matched ?: movie
                appendLine("[$status] ${movie.title} | language=${movie.language} | year=${movie.year ?: "unknown"} | catalogueId=${movie.einthusanId ?: "missing"} | websiteId=${matched?.einthusanId ?: "not matched"} | labels=${source.qualityLabel.orEmpty().ifBlank { "none" }} | dubbed=${source.isDubbed} | cc=${source.hasSubtitles}")
            }
        }
        searchCache?.writeText("home-search-marker-diagnostics-v1", report)
        Log.i("EinthusanCatalog", "HOME_SEARCH_MARKERS summary total=${movies.size} matched=${markerRecords.size} missing=${movies.size - markerRecords.size}")
        enriched
    }

    private fun browseIndexCacheKey(language: String) = "einthusan-browse-index-v4|" + language.lowercase()

    /** Refresh a complete browse index at most once per day; stale data remains usable offline. */
    private suspend fun loadBrowseIndex(language: String): Map<String, Movie> {
        val key = browseIndexCacheKey(language)
        fun asIndex(movies: List<Movie>) =
            movies.mapNotNull { movie -> movie.einthusanId?.let { it to movie } }.toMap()

        val fresh = searchCache?.read(key, BROWSE_INDEX_REFRESH_MS).orEmpty()
        if (fresh.isNotEmpty()) {
            Log.i("EinthusanCatalog", "BROWSE_INDEX fresh cache language=$language movies=${fresh.size}")
            return asIndex(fresh)
        }
        // Keep the last complete snapshot available while attempting the daily refresh.
        val stale = searchCache?.read(key).orEmpty()
        try {
            val base = "https://einthusan.tv/movie/browse/"
            val query = "lang=" + URLEncoder.encode(language, Charsets.UTF_8)
            val first = fetchWebsitePage(base, query, 1, language)
            val found = linkedMapOf<String, Movie>()
            first.movies.forEach { movie -> movie.einthusanId?.let { found[it] = movie } }
            val remainingPages = (2..first.pageCount).toList()
            if (remainingPages.isNotEmpty()) {
                val semaphore = kotlinx.coroutines.sync.Semaphore(3)
                val pages = coroutineScope {
                    remainingPages.map { page ->
                        async(Dispatchers.IO) {
                            semaphore.withPermit { fetchWebsitePage(base, query, page, language) }
                        }
                    }.awaitAll()
                }
                pages.forEach { page ->
                    page.movies.forEach { movie -> movie.einthusanId?.let { found.putIfAbsent(it, movie) } }
                }
            }
            if (first.expectedCount != null && found.size != first.expectedCount) {
                throw IllegalStateException("Incomplete Einthusan browse index for $language: expected ${first.expectedCount}, extracted ${found.size}; keeping previous snapshot.")
            }
            if (found.isEmpty()) throw IllegalStateException("Einthusan returned an empty browse index for $language")
            // Replacing the full snapshot naturally incorporates additions, removals,
            // and changes to quality, dubbed and CC markers.
            val previousByWebsiteId = stale.mapNotNull { old -> old.einthusanId?.let { it to old } }.toMap()
            val complete = found.values.map { movie ->
                val previous = movie.einthusanId?.let(previousByWebsiteId::get)
                movie.copy(
                    year = movie.year ?: previous?.year,
                    qualityLabel = movie.qualityLabel,
                    trailerId = movie.trailerId ?: previous?.trailerId,
                    isDubbed = movie.isDubbed,
                    hasSubtitles = movie.hasSubtitles
                )
            }
            searchCache?.write(key, complete)
            Log.i("EinthusanCatalog", "BROWSE_INDEX daily refresh language=$language pages=${first.pageCount} movies=${complete.size} previous=${stale.size}")
            return found
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            if (stale.isNotEmpty()) {
                Log.w("EinthusanCatalog", "BROWSE_INDEX refresh failed; retaining stale language=$language movies=${stale.size}: ${error.message}")
                return asIndex(stale)
            }
            throw error
        }
    }

    /** Join Home, Search and Alphabet records using exact language + Einthusan ID. */

    /**
     * Fetch the language-specific Einthusan browse page and parse its own Cast portraits
     * and Year/Decade links. A short disk cache provides last-known-good fallback.
     */
    override suspend fun loadBrowseOptions(language: String): EinthusanBrowseData = withContext(Dispatchers.IO) {
        val key = "einthusan-browse-v5|" + language.lowercase()
        fun decode(raw: String): EinthusanBrowseData? = runCatching {
            val root = JSONObject(raw)
            fun people(name: String): List<EinthusanBrowsePerson> {
                val array = root.optJSONArray(name) ?: JSONArray()
                return (0 until array.length()).mapNotNull { index ->
                    val item = array.optJSONObject(index) ?: return@mapNotNull null
                    val id = item.optString("id")
                    val label = item.optString("name")
                    val image = item.optString("image")
                    val href = item.optString("href")
                    if (id.isBlank() || label.isBlank() || href.isBlank()) null
                    else EinthusanBrowsePerson(id, label, image, href)
                }
            }
            fun links(name: String): List<EinthusanBrowseLink> {
                val array = root.optJSONArray(name) ?: JSONArray()
                return (0 until array.length()).mapNotNull { index ->
                    val item = array.optJSONObject(index) ?: return@mapNotNull null
                    val label = item.optString("label")
                    val href = item.optString("href")
                    if (label.isBlank() || href.isBlank()) null else EinthusanBrowseLink(label, href)
                }
            }
            EinthusanBrowseData(
                actors = people("actors"),
                actresses = people("actresses"),
                directors = people("directors"),
                composers = people("composers"),
                decades = links("decades"),
                years = links("years"),
                popularityViews = links("popularityViews"),
                popularityComments = links("popularityComments"),
                popularityRates = links("popularityRates")
            )
        }.getOrNull()
        val cachedRaw = searchCache?.readText(key)
        val cached = cachedRaw?.let(::decode)
        // A cache is a last-known-good fallback, not a permanent source of filter options.
        // Always refresh the official browse page so new decades/years appear when Einthusan changes.
        val lastKnownGood = cached ?: searchCache?.readTextLastKnown(key)?.let(::decode)
        try {
            val browseUrl = "https://einthusan.tv/movie/browse/?lang=" + URLEncoder.encode(language.lowercase(), "UTF-8")
            val connection = (URL(browseUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 12_000
                readTimeout = 25_000
                instanceFollowRedirects = true
                setRequestProperty("Accept", "text/html,application/xhtml+xml")
                setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36")
            }
            val html = try {
                val status = connection.responseCode
                if (status !in 200..299) throw IllegalStateException("Einthusan browse HTTP $status")
                connection.inputStream.bufferedReader().use { it.readText() }
            } finally {
                connection.disconnect()
            }
            val document = Jsoup.parse(html, browseUrl)
            fun people(selector: String): List<EinthusanBrowsePerson> = document.select(selector).mapNotNull { anchor ->
                val href = anchor.attr("href")
                val id = Regex("[?&]id=([^&]+)").find(href)?.groupValues?.getOrNull(1).orEmpty()
                // Einthusan may render the visible person name as a label or as plain anchor text.
                // Keep valid browse entries when the optional label element is absent.
                val label = anchor.selectFirst("label")?.text()?.trim()?.takeIf { it.isNotBlank() }
                    ?: anchor.text().trim()
                val image = anchor.selectFirst("img")?.let { image ->
                    image.absUrl("src").ifBlank { image.absUrl("data-src") }
                }.orEmpty()
                if (id.isBlank() || label.isBlank() || href.isBlank()) null
                else EinthusanBrowsePerson(id, label, image, href)
            }
            fun links(selector: String): List<EinthusanBrowseLink> = document.select(selector).mapNotNull { anchor ->
                val label = anchor.text().trim()
                val href = anchor.attr("href")
                if (label.isBlank() || href.isBlank()) null else EinthusanBrowseLink(label, href)
            }
            // The browse page's year links are not consistently nested under the
            // historical _year_* tab siblings. Read the actual Einthusan result URLs
            // instead, so newly added years and decades are not silently omitted.
            val decadeLinks = document.select("a[href*=\"find=Decade\"][href*=\"decade=\"]")
            val yearLinks = document.select("a[href*=\"find=Year\"][href*=\"year=\"]")
            // Top Directors uses the same person-filmography route as Cast:
            // find=Cast&id=<person>&role=Director (not find=Director).
            // Locate the innertab associated with the named heading even when the
            // website inserts wrapper elements between the heading and its links.
            val directorHeading = document.getElementById("_cast_top_director")
            fun nextDirectorTab(start: org.jsoup.nodes.Element?): org.jsoup.nodes.Element? {
                var sibling = start?.nextElementSibling()
                while (sibling != null) {
                    if (sibling.id() == "_cast_top_composer") return null
                    if (sibling.hasClass("innertab")) return sibling
                    val nested = sibling.selectFirst(".innertab")
                    if (nested != null) return nested
                    sibling = sibling.nextElementSibling()
                }
                return null
            }
            val directorTab = nextDirectorTab(directorHeading)
                ?: nextDirectorTab(directorHeading?.parent())
            val directorLinks = directorTab?.select("a[href]")?.filter { anchor ->
                val query = anchor.attr("href").substringAfter('?', "")
                val params = query.split('&').associate { part ->
                    val key = part.substringBefore('=', "").let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
                    val value = part.substringAfter('=', "").let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
                    key.lowercase() to value
                }
                params["find"].equals("Cast", true) && params["role"].equals("Director", true) &&
                    params["id"].orEmpty().isNotBlank()
            }.orEmpty().ifEmpty {
                // Some Einthusan language pages omit the heading wrapper but keep
                // the exact official director filmography query in the link itself.
                document.select("a[href*=\"find=Cast\"][href*=\"role=Director\"]")
            }
            fun decodedQueryParams(href: String): Map<String, String> =
                href.substringAfter('?', "").substringBefore('#').split('&').mapNotNull { part ->
                    if (part.isBlank()) return@mapNotNull null
                    val key = part.substringBefore('=', "").let {
                        runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it)
                    }
                    val value = part.substringAfter('=', "").let {
                        runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it)
                    }
                    key.lowercase() to value
                }.toMap()
            // The live browse DOM exposes Top Composers as a radio input, not a heading:
            // <input id="_composer_top" name="composer_innertab"> followed by
            // <div class="innertab"> containing the person links. Read that exact
            // sibling panel so blank-role Cast links are scoped to Composer only.
            val composerTab = document.selectFirst(
                "input#_composer_top[name=\"composer_innertab\"] + .innertab"
            ) ?: document.selectFirst("#_composer_top + .innertab")
            val composerLinks = composerTab?.select("a[href]")?.filter { anchor ->
                val params = decodedQueryParams(anchor.attr("href"))
                // The official Top Composers panel itself is the role scope.
                // Current Einthusan markup uses role=MUSIC DIRECTOR (and may
                // change the role label again), so validate the Cast route + ID
                // here and do not reject a link based on role text.
                params["find"].equals("Cast", true) &&
                    params["id"].orEmpty().isNotBlank()
            }.orEmpty().distinctBy { anchor ->
                decodedQueryParams(anchor.attr("href"))["id"].orEmpty()
            }
            fun popularityLinks(type: String): List<EinthusanBrowseLink> =
                document.select("a[href*=\"find=Popularity\"]")
                    .mapNotNull { anchor ->
                        val href = anchor.attr("href").trim()
                        val label = anchor.text().trim()
                        if (label.isBlank() || href.isBlank()) return@mapNotNull null
                        // Do not depend on query-parameter order or letter casing in
                        // Einthusan's browse links. Extract ptype from the actual URL.
                        val query = href.substringAfter('?', "")
                        val params = query.split('&').mapNotNull { part ->
                            val key = part.substringBefore('=', "").let {
                                runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it)
                            }
                            val value = part.substringAfter('=', "").let {
                                runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it)
                            }
                            if (key.equals("ptype", ignoreCase = true)) value else null
                        }
                        if (params.none { it.equals(type, ignoreCase = true) }) null
                        else EinthusanBrowseLink(label, href)
                    }.distinctBy { it.href }

            val fresh = EinthusanBrowseData(
                actors = people("#_cast_top_actor + .innertab a[href]"),
                actresses = people("#_cast_top_actress + .innertab a[href]"),
                directors = directorLinks.mapNotNull { anchor ->
                    val href = anchor.attr("href").trim()
                    val params = href.substringAfter('?', "").split('&').mapNotNull { part ->
                        val key = part.substringBefore('=', "").let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
                        val value = part.substringAfter('=', "").let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
                        if (key.equals("id", true)) value else null
                    }
                    val id = params.firstOrNull().orEmpty()
                    val label = anchor.selectFirst("label")?.text()?.trim()?.takeIf { it.isNotBlank() } ?: anchor.text().trim()
                    val image = anchor.selectFirst("img")?.let { it.absUrl("src").ifBlank { it.absUrl("data-src") } }.orEmpty()
                    if (id.isBlank() || label.isBlank() || href.isBlank()) null else EinthusanBrowsePerson(id, label, image, href)
                }.distinctBy { it.href },
                composers = composerLinks.mapNotNull { anchor ->
                    val href = anchor.attr("href").trim()
                    val params = href.substringAfter('?', "").split('&').mapNotNull { part ->
                        val key = part.substringBefore('=', "").let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
                        val value = part.substringAfter('=', "").let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
                        if (key.equals("id", true)) value else null
                    }
                    val id = params.firstOrNull().orEmpty()
                    val label = anchor.selectFirst("label")?.text()?.trim()?.takeIf { it.isNotBlank() }
                        ?: anchor.text().trim().takeIf { it.isNotBlank() }
                        ?: anchor.selectFirst("img")?.let { it.attr("alt").ifBlank { it.attr("title") } }?.trim().orEmpty()
                    val image = anchor.selectFirst("img")?.let { it.absUrl("src").ifBlank { it.absUrl("data-src") } }.orEmpty()
                    if (id.isBlank() || label.isBlank() || href.isBlank()) null else EinthusanBrowsePerson(id, label, image, href)
                }.distinctBy { it.href },
                decades = decadeLinks.mapNotNull { anchor ->
                    val href = anchor.attr("href")
                    val label = anchor.text().trim()
                    if (label.isBlank() || href.isBlank()) null else EinthusanBrowseLink(label, href)
                },
                years = yearLinks.mapNotNull { anchor ->
                    val href = anchor.attr("href")
                    val label = anchor.text().trim()
                    if (label.isBlank() || href.isBlank()) null else EinthusanBrowseLink(label, href)
                },
                popularityViews = popularityLinks("view"),
                popularityComments = popularityLinks("comment"),
                popularityRates = popularityLinks("rating")
            )
            // Browse sections are independent on the official page. A markup change in
            // one section must not erase valid options cached for another section.
            val hasAnyBrowseOptions = fresh.actors.isNotEmpty() ||
                fresh.actresses.isNotEmpty() ||
                fresh.directors.isNotEmpty() ||
                fresh.composers.isNotEmpty() ||
                fresh.decades.isNotEmpty() ||
                fresh.years.isNotEmpty() ||
                fresh.popularityViews.isNotEmpty() ||
                fresh.popularityComments.isNotEmpty() ||
                fresh.popularityRates.isNotEmpty()
            Log.i(
                "EinthusanCatalog",
                "BROWSE_OPTIONS language=$language actors=${fresh.actors.size} actresses=${fresh.actresses.size} directors=${fresh.directors.size} composers=${fresh.composers.size} decades=${fresh.decades.size} years=${fresh.years.size} composerSample=${fresh.composers.take(3).joinToString { it.name + ":" + it.href }} directorSample=${fresh.directors.take(3).joinToString { it.name + ":" + it.href }}"
            )
            if (!hasAnyBrowseOptions) {
                throw IllegalStateException("Einthusan browse page did not contain usable filter options")
            }
            val resolved = fresh.copy(
                actors = fresh.actors.ifEmpty { lastKnownGood?.actors.orEmpty() },
                actresses = fresh.actresses.ifEmpty { lastKnownGood?.actresses.orEmpty() },
                directors = fresh.directors.ifEmpty { lastKnownGood?.directors.orEmpty() },
                composers = fresh.composers.ifEmpty { lastKnownGood?.composers.orEmpty() },
                decades = fresh.decades.ifEmpty { lastKnownGood?.decades.orEmpty() },
                years = fresh.years.ifEmpty { lastKnownGood?.years.orEmpty() },
                popularityViews = fresh.popularityViews.ifEmpty { lastKnownGood?.popularityViews.orEmpty() },
                popularityComments = fresh.popularityComments.ifEmpty { lastKnownGood?.popularityComments.orEmpty() },
                popularityRates = fresh.popularityRates.ifEmpty { lastKnownGood?.popularityRates.orEmpty() }
            )
            fun peopleJson(items: List<EinthusanBrowsePerson>) = JSONArray().also { array ->
                items.forEach { item -> array.put(JSONObject().put("id", item.id).put("name", item.name).put("image", item.imageUrl).put("href", item.href)) }
            }
            fun linksJson(items: List<EinthusanBrowseLink>) = JSONArray().also { array ->
                items.forEach { item -> array.put(JSONObject().put("label", item.label).put("href", item.href)) }
            }
            val raw = JSONObject().put("actors", peopleJson(resolved.actors))
                .put("actresses", peopleJson(resolved.actresses))
                .put("directors", peopleJson(resolved.directors))
                .put("composers", peopleJson(resolved.composers))
                .put("decades", linksJson(resolved.decades))
                .put("years", linksJson(resolved.years))
                .put("popularityViews", linksJson(resolved.popularityViews))
                .put("popularityComments", linksJson(resolved.popularityComments))
                .put("popularityRates", linksJson(resolved.popularityRates)).toString()
            searchCache?.writeText(key, raw)
            resolved
        } catch (error: Exception) {
            Log.w("EinthusanCatalog", "BROWSE_OPTIONS refresh failed language=$language: ${error.message}")
            lastKnownGood ?: throw error
        }
    }

    private suspend fun enrichWithBrowseIndex(movies: List<Movie>): List<Movie> = coroutineScope {
        val requestedLanguages = movies.map { it.language.lowercase() }.distinct()
        val languageSemaphore = kotlinx.coroutines.sync.Semaphore(2)
        val indexes = requestedLanguages.map { language ->
            async(Dispatchers.IO) {
                language to languageSemaphore.withPermit {
                    runCatching { loadBrowseIndex(language) }.onFailure {
                        Log.w("EinthusanCatalog", "BROWSE_INDEX unavailable language=$language: ${it.message}")
                    }.getOrDefault(emptyMap())
                }
            }
        }.awaitAll().toMap()
        movies.map { movie ->
            val indexed = movie.einthusanId?.let { indexes[movie.language.lowercase()]?.get(it) }
            if (indexed == null) movie else movie.copy(
                // Current results win; fill omitted fields from the complete Einthusan browse index.
                year = movie.year ?: indexed.year,
                qualityLabel = movie.qualityLabel ?: indexed.qualityLabel,
                trailerId = movie.trailerId ?: indexed.trailerId,
                isDubbed = movie.isDubbed || indexed.isDubbed,
                hasSubtitles = movie.hasSubtitles || indexed.hasSubtitles
            )
        }
    }

    private fun filterAndSort(movies: List<Movie>, query: CatalogQuery): List<Movie> {
        // Year and Decade URLs already represent Einthusan's authoritative filtered
        // result set. Poster-card metadata can omit the release year, so applying a
        // second local year/decade filter here can incorrectly erase every result.
        // Keep local metadata filtering for all other search types unchanged.
        val websiteAppliesYearFilter = query.websiteQuery
            ?.let { Regex("(?i)(?:^|&)find=(?:Year|Decade)(?:&|$)").containsMatchIn(it.trimStart('?')) }
            ?: false
        return movies.filter { movie ->
            (query.genre == null || movie.genres.any { it.equals(query.genre, true) }) &&
                (websiteAppliesYearFilter || query.year == null || movie.year == query.year) &&
                (websiteAppliesYearFilter || query.decade == null || movie.year?.toString()?.startsWith(query.decade.removeSuffix("s")) == true)
        }.let { list ->
            when (query.sort) {
                CatalogQuery.Sort.TITLE_ASC -> list.sortedBy { it.title.lowercase() }
                CatalogQuery.Sort.YEAR_DESC -> list.sortedByDescending { it.year ?: 0 }
                CatalogQuery.Sort.RATING_DESC -> list.sortedByDescending { it.rating ?: 0.0 }
                CatalogQuery.Sort.RECENT -> list
            }
        }
    }

    /**
     * Search and A–Z browsing follow the same public results pages as the Einthusan Kodi
     * add-on. The Stremio feed is intentionally retained for Home and non-search discovery,
     * because it is a recently-added feed rather than the complete website archive.
     */
    /**
     * Fetch only the active 30-title app page and the next 30-title preload window.
     * Einthusan serves six titles per page, so each app window is five website pages.
     * Page membership is persisted independently, allowing additions/removals to be
     * reconciled when a page is refreshed without downloading the entire alphabet.
     */
    private suspend fun requestWebsiteResults(
        language: String,
        searchTerm: String,
        alphabet: String?,
        query: CatalogQuery,
        cached: CachedSearchPages?,
        cacheKey: String,
        pagesPerAppPage: Int,
        prepareVisiblePerLanguage: Boolean,
        allowPartialPageFailures: Boolean,
        onPartialResults: suspend (CatalogSnapshot) -> Unit
    ): List<Movie> = coroutineScope {
        // Identify browse types from the actual Einthusan results query.
        // Curated Home shelves can publish page one and retain successful later pages.
        val isYearBrowse = query.websiteQuery
            ?.let { Regex("(?i)(?:^|&)find=(?:Year|Decade)(?:&|$)").containsMatchIn(it.trimStart('?')) }
            ?: false
        val isRatingBrowse = query.websiteQuery
            ?.let { Regex("(?i)(?:^|&)find=Rating(?:&|$)").containsMatchIn(it.trimStart('?')) }
            ?: false
        val isComingSoonBrowse = query.websiteQuery
            ?.let { Regex("(?i)(?:^|&)find=ComingSoon(?:&|$)").containsMatchIn(it.trimStart('?')) }
            ?: false
        val base = "https://einthusan.tv/movie/results/"
        val firstQuery = query.websiteQuery?.trim()?.trimStart('?')?.takeIf { it.isNotBlank() }?.let { website ->
            if (Regex("(?i)(?:^|&)lang=").containsMatchIn(website)) website
            else website + "&lang=" + URLEncoder.encode(language, "UTF-8")
        } ?: buildList {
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

        // Page one supplies authoritative page-count metadata on every validation pass.
        // Retry it just like later pages: a proxy/challenge response can still contain
        // pagination text while omitting the actual movie cards.
        var firstPage: WebsitePage? = null
        var firstPageError: Exception? = null
        for (attempt in 0..3) {
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            try {
                firstPage = fetchWebsitePage(base, firstQuery, 1, language)
                break
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                firstPageError = error
                Log.w("EinthusanCatalog", "YEAR_SEARCH page=1 attempt=${attempt + 1} failed: ${error.message}")
                if (attempt < 3) delay(750L * (attempt + 1))
            }
        }
        val validatedFirstPage = firstPage ?: throw IllegalStateException(
            "Could not load the first year-results page after four attempts: ${firstPageError?.message ?: "network error"}. Please retry.",
            firstPageError
        )
        val pageCount = validatedFirstPage.pageCount.coerceAtLeast(1)
        val expectedCount = validatedFirstPage.expectedCount
        val pages = cached?.pages?.toMutableMap() ?: linkedMapOf()
        val oldFirstIds = pages[1].orEmpty().map { it.id }
        val newFirstIds = validatedFirstPage.movies.map { it.id }
        if (oldFirstIds.isNotEmpty() && oldFirstIds != newFirstIds) {
            // An insertion/removal near the start shifts every later page. Discard
            // downstream membership so the refreshed window cannot mix old ordering.
            pages.keys.filter { it > 1 }.forEach { pages.remove(it) }
            Log.i("EinthusanCatalog", "SEARCH page=1 membership changed; invalidated downstream cached pages")
        }
        val oldFirstById = pages[1].orEmpty().associateBy { it.id }
        pages[1] = validatedFirstPage.movies.map { fresh ->
            val old = oldFirstById[fresh.id]
            if (old == null) fresh else {
                if (fresh.year == null && old.year != null) {
                    Log.w("EinthusanCatalog", "YEAR_CACHE_FALLBACK title=${fresh.title} id=${fresh.id} cachedYear=${old.year}; fresh parser returned MISSING")
                }
                fresh.copy(
                    year = fresh.year ?: old.year,
                    qualityLabel = fresh.qualityLabel,
                    trailerId = fresh.trailerId ?: old.trailerId,
                    isDubbed = fresh.isDubbed,
                    hasSubtitles = fresh.hasSubtitles
                )
            }
        }
        // A single-language search maps five website pages to one 30-title app page.
        // With "All" languages, one page per language per window keeps the combined
        // cross-language preload bounded while still supplying enough titles globally.
        val pageSize = pagesPerAppPage.coerceAtLeast(1)
        val requestedPage = query.resultPage.coerceAtLeast(0)
        val startPage = query.websiteStartPage.coerceAtLeast(1)
        val targetFirstPage = startPage + requestedPage * pageSize
        // Coming Soon is a finite curated shelf, not an interactive paged search.
        // Fetch the complete website result set rather than the normal two-window preload.
        val requestedLastPage = minOf(pageCount, targetFirstPage + (2 * pageSize) - 1)
        val targetLastPage = query.websiteEndPage?.let { minOf(requestedLastPage, it.coerceAtLeast(startPage)) } ?: if (isComingSoonBrowse) pageCount else requestedLastPage
        pages.keys.filter { it > targetLastPage || it > pageCount }.forEach { pages.remove(it) }
        val prefixIsCached = (startPage until targetFirstPage).all { pages.containsKey(it) }
        val refreshStart = if (isComingSoonBrowse) 1 else if (prefixIsCached) targetFirstPage else startPage
        val firstWindowEnd = minOf(targetLastPage, if (isComingSoonBrowse) pageCount else targetFirstPage + pageSize - 1)
        val targetPages = (refreshStart..targetLastPage).filter { it in 1..pageCount && it != 1 }
        Log.i(
            "EinthusanCatalog",
            "SEARCH staged language=$language alphabet=$alphabet appPage=$requestedPage " +
                "websitePages=$refreshStart..$targetLastPage pageCount=$pageCount cachedPages=${pages.size}"
        )

        val preparedPageNumbers = mutableSetOf<Int>()
        suspend fun publish(batchPageNumbers: List<Int>, enrich: Boolean = true) {
            val pagesToPrepare = if (enrich) {
                batchPageNumbers.filter { it in pages && it !in preparedPageNumbers }
            } else {
                batchPageNumbers.filter { it in pages }
            }
            val batchMovies = pagesToPrepare.flatMap { pages[it].orEmpty() }.distinctBy { it.id }
            // Browse results first publish parsed cards without waiting for per-title
            // watch-page or artwork lookups. Enrichment is a later pass.
            if (enrich && !isComingSoonBrowse && batchMovies.isNotEmpty()) {
                val preparedBatch = enrichWebsiteBatch(batchMovies)
                val preparedById = preparedBatch.associateBy { it.id }
                pagesToPrepare.forEach { pageNumber ->
                    pages[pageNumber] = pages[pageNumber].orEmpty().map { preparedById[it.id] ?: it }
                    preparedPageNumbers += pageNumber
                }
            }
            val requestedPageMovies = (targetFirstPage..firstWindowEnd)
                .flatMap { pages[it].orEmpty() }
                .distinctBy { it.id }
            searchCache?.writeSearchPages(
                cacheKey,
                CachedSearchPages(pageCount, expectedCount, pages.toMap())
            )
            // Year/Decade pagination is based on Einthusan's visible total
            // movie count when available; website page count is only a fallback.
            val appPageCount = if (isYearBrowse) {
                ((expectedCount ?: (pageCount * 6)) + 29) / 30
            } else if (pagesPerAppPage > 1) {
                (pageCount + pagesPerAppPage - 1) / pagesPerAppPage
            } else {
                ((expectedCount ?: (pageCount * 6)) + 29) / 30
            }
            val snapshot = filterAndSort(requestedPageMovies, query).toSnapshot(appPageCount.coerceAtLeast(1), expectedCount)
            withContext(Dispatchers.Main.immediate) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                onPartialResults(snapshot)
            }
        }

        // Refresh in two bounded stages. The first 30 are published as soon as their
        // five website pages are ready; only then do we fetch the next 30.
        val firstBatchPages = (refreshStart..firstWindowEnd).filter { it in 1..pageCount }
        val secondBatchPages = ((firstWindowEnd + 1)..targetLastPage).filter { it in 1..pageCount }

        suspend fun fetchBatch(pageNumbers: List<Int>) {
            if (pageNumbers.isEmpty()) return
            if (allowPartialPageFailures) {
                // Curated/category results should not wait for every page in the window.
                // Page one is published before this batch starts; publish each later
                // successful page as it arrives.
                val successfulPages = mutableSetOf<Int>()
                val semaphore = kotlinx.coroutines.sync.Semaphore(5)
                val outcomes = kotlinx.coroutines.channels.Channel<Pair<Int, Result<WebsitePage>>>(
                    kotlinx.coroutines.channels.Channel.UNLIMITED
                )
                val jobs = pageNumbers.map { pageNumber ->
                    launch(Dispatchers.IO) {
                        val outcome = try {
                            semaphore.withPermit {
                                var lastError: Exception? = null
                                var fetched: WebsitePage? = null
                                for (attempt in 0..3) {
                                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                                    try {
                                        fetched = fetchWebsitePage(base, firstQuery, pageNumber, language)
                                        break
                                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                        throw cancelled
                                    } catch (error: Exception) {
                                        lastError = error
                                        Log.w("EinthusanCatalog", "SEARCH_PARTIAL page=$pageNumber attempt=${attempt + 1} failed: ${error.message}")
                                        if (attempt < 3) delay(750L * (attempt + 1))
                                    }
                                }
                                fetched?.let { Result.success(it) } ?: Result.failure(
                                    IllegalStateException(
                                        "Could not load year-results page $pageNumber: ${lastError?.message ?: "network error"}",
                                        lastError
                                    )
                                )
                            }
                        } catch (cancelled: kotlinx.coroutines.CancellationException) {
                            throw cancelled
                        } catch (error: Exception) {
                            Result.failure(error)
                        }
                        outcomes.send(pageNumber to outcome)
                    }
                }
                repeat(pageNumbers.size) {
                    val (number, outcome) = outcomes.receive()
                    outcome.onSuccess { result ->
                        val oldById = pages[number].orEmpty().associateBy { it.id }
                        pages[number] = result.movies.map { fresh ->
                            val old = oldById[fresh.id]
                            if (old == null) fresh else fresh.copy(
                                year = fresh.year ?: old.year,
                                qualityLabel = fresh.qualityLabel,
                                trailerId = fresh.trailerId ?: old.trailerId,
                                isDubbed = fresh.isDubbed,
                                hasSubtitles = fresh.hasSubtitles
                            )
                        }
                        successfulPages += number
                        searchCache?.writeSearchPages(cacheKey, CachedSearchPages(pageCount, expectedCount, pages.toMap()))
                        Log.i("EinthusanCatalog", "SEARCH_PARTIAL page=$number loaded movies=${result.movies.size}; publishing partial")
                        publish((listOf(1) + successfulPages).sorted(), enrich = false)
                    }.onFailure { error ->
                        Log.w("EinthusanCatalog", "SEARCH_PARTIAL page=$number exhausted retries; continuing with other pages: ${error.message}")
                    }
                }
                jobs.joinAll()
                outcomes.close()
                return
            }
            val semaphore = kotlinx.coroutines.sync.Semaphore(5)
            val outcomes = pageNumbers.map { pageNumber ->
                async(Dispatchers.IO) {
                    semaphore.withPermit {
                        var lastError: Exception? = null
                        for (attempt in 0..3) {
                            kotlinx.coroutines.currentCoroutineContext().ensureActive()
                            try {
                                return@async pageNumber to fetchWebsitePage(base, firstQuery, pageNumber, language)
                            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                throw cancelled
                            } catch (error: Exception) {
                                lastError = error
                                Log.w("EinthusanCatalog", "SEARCH page=$pageNumber attempt=${attempt + 1} failed: ${error.message}")
                                if (attempt < 3) delay(750L * (attempt + 1))
                            }
                        }
                        throw IllegalStateException(
                            "Could not load catalogue page $pageNumber: ${lastError?.message ?: "network error"}",
                            lastError
                        )
                    }
                }
            }.awaitAll()
            val earliestChangedPage = outcomes.firstOrNull { (number, result) ->
                pages[number]?.map { it.id }?.let { it != result.movies.map { movie -> movie.id } } ?: true
            }?.first
            if (earliestChangedPage != null) {
                pages.keys.filter { it > earliestChangedPage }.forEach { pages.remove(it) }
            }
            outcomes.forEach { (number, result) ->
                val oldById = pages[number].orEmpty().associateBy { it.id }
                pages[number] = result.movies.map { fresh ->
                    val old = oldById[fresh.id]
                    if (old == null) fresh else {
                        if (fresh.year == null && old.year != null) {
                            Log.w("EinthusanCatalog", "YEAR_CACHE_FALLBACK title=${fresh.title} id=${fresh.id} cachedYear=${old.year}; fresh parser returned MISSING")
                        }
                        fresh.copy(
                            year = fresh.year ?: old.year,
                            qualityLabel = fresh.qualityLabel,
                            trailerId = fresh.trailerId ?: old.trailerId,
                            isDubbed = fresh.isDubbed,
                            hasSubtitles = fresh.hasSubtitles
                        )
                    }
                }
            }
            searchCache?.writeSearchPages(cacheKey, CachedSearchPages(pageCount, expectedCount, pages.toMap()))
        }

        // Persist and publish the already-parsed first page before waiting on any
        // additional website requests. This lets curated Home shelves show useful
        // results even when a later page is challenged or times out.
        searchCache?.writeSearchPages(cacheKey, CachedSearchPages(pageCount, expectedCount, pages.toMap()))
        if (allowPartialPageFailures && pages[1].orEmpty().isNotEmpty()) {
            Log.i("EinthusanCatalog", "SEARCH page=1 initial publish movies=${pages[1].orEmpty().size}")
            publish(listOf(1), enrich = false)
        }
        fetchBatch(firstBatchPages.filter { it != 1 })
        if (!allowPartialPageFailures) publish(firstBatchPages)

        // Preload the next 30 titles after the first 30 have already been published.
        // For Year/Decade, keep this fetch independent of expensive artwork recovery:
        // result-card posters are visible immediately, then the first visible batch is
        // enriched after the next batch has been fetched.
        fetchBatch(secondBatchPages)
        if (!allowPartialPageFailures && secondBatchPages.isNotEmpty()) publish(secondBatchPages)
        if (allowPartialPageFailures && firstBatchPages.isNotEmpty()) publish(firstBatchPages)

        val completeCachedPrefix = (1..pageCount).all { pages.containsKey(it) }
        val allMovies = pages.toSortedMap().values.flatten().distinctBy { it.id }
        val requestedPageMovies = if (isComingSoonBrowse) allMovies else (targetFirstPage..firstWindowEnd)
            .flatMap { pages[it].orEmpty() }
            .distinctBy { it.id }
        if (completeCachedPrefix && expectedCount != null && allMovies.size != expectedCount) {
            Log.w(
                "EinthusanCatalog",
                "SEARCH refreshed page window but full cached count differs expected=$expectedCount actual=${allMovies.size}"
            )
        }
        Log.i(
            "EinthusanCatalog",
            "SEARCH staged complete language=$language alphabet=$alphabet cachedPages=${pages.size}/$pageCount " +
                "cachedMovies=${allMovies.size} expectedCount=$expectedCount"
        )
        if (allowPartialPageFailures && requestedPageMovies.isEmpty()) {
            if (isRatingBrowse) {
                Log.e(
                    "EinthusanCatalog",
                    "RATING_EMPTY language=$language pageWindow=$targetFirstPage..$firstWindowEnd " +
                        "pageCount=$pageCount expectedCount=$expectedCount cachedPages=${pages.keys.sorted()}"
                )
                throw IllegalStateException(
                    "Einthusan's Rating listing reported ${expectedCount ?: "an unknown number of"} results, " +
                        "but the app received no movie cards for $language. Check the connection and retry."
                )
            }
            throw IllegalStateException(
                "Einthusan returned no movie cards for this year. The result count may be available, but the movie-card data could not be extracted. Please retry in a moment."
            )
        }
        requestedPageMovies
    }

    private fun applyApprovedSnapshot(movie: Movie): Movie? {
        val records = approvedCatalogueProvider()?.optJSONArray("records") ?: return null
        val movieId = movie.einthusanId ?: movie.id.removePrefix("einthusan_")
        val record = (0 until records.length()).asSequence()
            .mapNotNull { records.optJSONObject(it) }
            .firstOrNull {
                it.optString("movie_id") == movieId &&
                    it.optString("language").equals(movie.language, ignoreCase = true)
            } ?: return null
        val quality = record.optJSONArray("quality_indicators")
        val qualityLabels = (0 until (quality?.length() ?: 0)).mapNotNull { quality?.optString(it) }
            .filter { it.isNotBlank() }.map { it.uppercase() }.distinct()
        val professionals = record.optJSONArray("professionals")
        val people = (0 until (professionals?.length() ?: 0)).mapNotNull { professionals?.optJSONObject(it) }
        val cast = people.filter { it.optString("role").lowercase() in setOf("lead", "supporting") }
            .map { it.optString("name") }.filter { it.isNotBlank() }
        val director = people.firstOrNull { it.optString("role").equals("Director", true) }
            ?.optString("name")?.takeIf { it.isNotBlank() }
        val year = record.optInt("year", 0).takeIf { it > 0 }
        val synopsis = record.optString("synopsis").takeIf { it.isNotBlank() }
        val poster = record.optString("poster_url").takeIf { it.startsWith("http") }
        val trailer = record.optString("trailer_url").takeIf { it.isNotBlank() }?.let(::extractYouTubeId)
        Log.i("EinthusanCatalog", "POPULARITY snapshot match title=" + movie.title + " language=" + movie.language + " id=" + record.optString("movie_id"))
        return movie.copy(
            posterUrl = poster ?: movie.posterUrl,
            year = year ?: movie.year,
            synopsis = synopsis ?: movie.synopsis,
            cast = cast.ifEmpty { movie.cast },
            director = director ?: movie.director,
            qualityLabel = qualityLabels.joinToString(",").ifBlank { movie.qualityLabel },
            isDubbed = record.optBoolean("dubbed", movie.isDubbed),
            hasSubtitles = record.optBoolean("subtitle_available", movie.hasSubtitles),
            trailerId = trailer ?: movie.trailerId
        )
    }

    private suspend fun enrichWebsiteBatch(movies: List<Movie>): List<Movie> =
        coroutineScope {
            // The approved audit snapshot is the first metadata source. Only unmatched
            // movie-ID/language pairs use the existing Alphabet watch-page recovery.
            val snapshotPairs = movies.map { it to applyApprovedSnapshot(it) }
            val snapshotEnriched = snapshotPairs.map { (original, matched) -> matched ?: original }
            val unmatchedIds = snapshotPairs.filter { it.second == null }.map { it.first.id }.toSet()
            val visible = snapshotEnriched.filter { it.id in unmatchedIds }.distinctBy { it.id }.take(30)
            // A result-card thumbnail is not always the film poster: some Einthusan
            // layouts expose a cast/profile image in the card while the watch page
            // publishes the actual title artwork via og:image. Re-check every visible
            // A–Z title against its own watch page and prefer that page's artwork.
            if (visible.isEmpty()) return@coroutineScope snapshotEnriched
            val semaphore = kotlinx.coroutines.sync.Semaphore(4)
            val recovered = visible.map { movie ->
                async(Dispatchers.IO) {
                    semaphore.withPermit {
                        var metadata = runCatching { fetchWebsiteMovieMetadata(movie) }.getOrNull()
                        // A transient watch-page response can omit release metadata even
                        // when the detail page exposes it. Retry only the missing-year case;
                        // this does not alter or infer any stream-quality information.
                        if (movie.year == null && metadata?.year == null) {
                            repeat(2) { retry ->
                                if (metadata?.year == null) {
                                    delay(350L * (retry + 1))
                                    metadata = runCatching { fetchWebsiteMovieMetadata(movie) }.getOrNull()
                                }
                            }
                        }
                        if (metadata != null) Log.i("EinthusanCatalog", "SEARCH metadata recovered title=${movie.title} year=${metadata.year} poster=${metadata.posterUrl != null}")
                        movie.id to metadata
                    }
                }
            }.awaitAll().toMap()
            // Watch-page recovery is retained for poster/year only. Browse-index
            // metadata is the single source of truth for quality, dubbed and CC.
            val withWebsiteMetadata = snapshotEnriched.map { movie ->
                val watchPageMetadata = recovered[movie.id]
                if (watchPageMetadata == null) movie else movie.copy(
                    // The results card is the authoritative source for its own poster
                    // and year. Watch-page Open Graph images can be cast/profile photos,
                    // so use watch-page metadata only to fill genuinely missing fields.
                    posterUrl = movie.posterUrl ?: watchPageMetadata.posterUrl,
                    year = movie.year ?: watchPageMetadata.year,
                    // Refresh stream quality and trailer from the movie's own watch
                    // page; dubbed and CC remain sourced from the results/browse listing.
                    qualityLabel = movie.qualityLabel,
                    trailerId = watchPageMetadata.trailerId ?: movie.trailerId,
                    isDubbed = movie.isDubbed,
                    hasSubtitles = movie.hasSubtitles
                )
            }
            // TMDB is a fallback only when Einthusan's result card and watch page
            // both failed to provide a poster. Preserve every nonblank website poster.
            val artworkCandidates = withWebsiteMetadata.filter { it.posterUrl.isNullOrBlank() }.take(30)
            val serviceUrl = artworkServiceBaseUrl.trim().trimEnd('/')
            if (serviceUrl.isBlank() || artworkCandidates.isEmpty()) return@coroutineScope withWebsiteMetadata
            val artwork = artworkCandidates.map { movie ->
                async(Dispatchers.IO) {
                    semaphore.withPermit {
                        val result = runCatching {
                            requestArtwork(
                                movie.id, movie.title, movie.year?.toString() ?: "",
                                movie.language, serviceUrl, includeTrailer = false
                            )
                        }.getOrNull()
                        movie.id to result?.posterUrl
                    }
                }
            }.awaitAll().toMap()
            withWebsiteMetadata.map { movie ->
                val poster = artwork[movie.id]
                if (!poster.isNullOrBlank()) {
                    Log.i("EinthusanCatalog", "SEARCH verified artwork poster applied title=${movie.title}")
                    movie.copy(posterUrl = movie.posterUrl?.takeIf { it.isNotBlank() } ?: poster)
                } else movie
            }
        }

    /**
     * Audit every published results page for each supported language. This uses the
     * website's own pagination rather than the smaller Home/Stremio snapshot.
     * Page failures are counted separately and never treated as empty catalogue pages.
     */
    /**
     * Crawl the public A-Z and numeric results indexes for every supported language.
     * The browse feed is deliberately not used: it is a small discovery feed, not
     * the complete archive. Each letter's own pagination is followed independently.
     */
    suspend fun auditWebsiteCatalogue(
        localMovieIds: Set<String>,
        onProgress: suspend (CatalogueAuditProgress) -> Unit
    ): CatalogueAuditResult = withContext(Dispatchers.IO) {
        val allMovies = linkedMapOf<String, Movie>()
        var pagesChecked = 0
        var pagesFailed = 0
        val alphabetFilters = listOf("#") + ('A'..'Z').map { it.toString() }
        val totalBoards = languages.size * alphabetFilters.size
        var boardIndex = 0

        languages.forEach { language ->
            alphabetFilters.forEach { alphabet ->
                boardIndex++
                val base = "https://einthusan.tv/movie/results/"
                val query = buildList {
                    add("lang=" + URLEncoder.encode(language, "UTF-8"))
                    if (alphabet == "#") add("find=Numbers")
                    else {
                        add("find=Alphabets")
                        add("alpha=" + URLEncoder.encode(alphabet, "UTF-8"))
                    }
                }.joinToString("&")

                var first: WebsitePage? = null
                var firstError: String? = null
                for (attempt in 0..2) {
                    try {
                        first = fetchWebsitePage(base, query, 1, language)
                        break
                    } catch (error: Exception) {
                        firstError = error.message
                        if (attempt < 2) delay(600L * (attempt + 1))
                    }
                }
                if (first == null) {
                    pagesFailed++
                    onProgress(CatalogueAuditProgress("$language · $alphabet", boardIndex, totalBoards, 0, 0, allMovies.size, pagesFailed, pagesChecked))
                    Log.w("EinthusanCatalog", "CATALOGUE_AUDIT first page failed language=$language alpha=$alphabet: $firstError")
                    return@forEach
                }

                pagesChecked++
                first.movies.forEach { allMovies.putIfAbsent(it.id, it) }
                val pageCount = first.pageCount.coerceIn(1, 500)
                onProgress(CatalogueAuditProgress(language, boardIndex, totalBoards, 1, pageCount, allMovies.size, pagesFailed, pagesChecked))

                if (pageCount > 1) {
                    val semaphore = kotlinx.coroutines.sync.Semaphore(3)
                    val outcomes = coroutineScope {
                        (2..pageCount).map { pageNumber ->
                            async(Dispatchers.IO) {
                                semaphore.withPermit {
                                    var page: WebsitePage? = null
                                    var errorMessage: String? = null
                                    for (attempt in 0..2) {
                                        try {
                                            page = fetchWebsitePage(base, query, pageNumber, language)
                                            break
                                        } catch (error: Exception) {
                                            errorMessage = error.message
                                            if (attempt < 2) delay(500L * (attempt + 1))
                                        }
                                    }
                                    pageNumber to (page to errorMessage)
                                }
                            }
                        }.awaitAll()
                    }
                    outcomes.forEachIndexed { index, outcome ->
                        val page = outcome.second.first
                        if (page == null) {
                            pagesFailed++
                            Log.w("EinthusanCatalog", "CATALOGUE_AUDIT page failed language=$language alpha=$alphabet page=${outcome.first}: ${outcome.second.second}")
                        } else {
                            pagesChecked++
                            page.movies.forEach { allMovies.putIfAbsent(it.id, it) }
                        }
                        onProgress(CatalogueAuditProgress(language, boardIndex, totalBoards, index + 2, pageCount, allMovies.size, pagesFailed, pagesChecked))
                    }
                }
                kotlinx.coroutines.yield()
            }
        }

        val movies = allMovies.values.toList()
        val result = CatalogueAuditResult(
            moviesDiscovered = movies.size,
            pagesChecked = pagesChecked,
            pagesFailed = pagesFailed,
            missingPosters = movies.filter { it.posterUrl.isNullOrBlank() }.map { "${it.title} (${it.language})" },
            missingYears = movies.filter { it.year == null }.map { "${it.title} (${it.language})" },
            missingTrailers = movies.filter { it.trailerId.isNullOrBlank() }.map { "${it.title} (${it.language})" },
            missingQuality = movies.filter { it.qualityLabel.isNullOrBlank() }.map { "${it.title} (${it.language})" },
            missingFromLocal = movies.filter { movie -> movie.einthusanId.orEmpty().ifBlank { movie.id } !in localMovieIds }
                .map { "${it.title} (${it.language})" }
        )
        Log.i("EinthusanCatalog", "CATALOGUE_AUDIT complete movies=${result.moviesDiscovered} pages=${pagesChecked} failed=${pagesFailed}")
        result
    }


    /**
     * Coming Soon entries are editorial cards, not playable result links. Their title
     * and poster anchors intentionally use href="#", so parse the card container itself
     * rather than requiring a /watch/ URL or Einthusan movie ID.
     */
    internal fun parseComingSoonMovies(
        document: org.jsoup.nodes.Document,
        pageUrl: String,
        language: String
    ): List<Movie> {
        val cards = document.select("#UIMovieSummary li").ifEmpty {
            document.select("li:has(.block1):has(.block2)")
        }
        val yearPattern = Regex("""\b(19\d{2}|20\d{2})\b""")
        return cards.mapNotNull { movieRoot ->
            val detailsBlock = movieRoot.selectFirst(".block2") ?: return@mapNotNull null
            val title = (
                detailsBlock.selectFirst(".title h3")?.text()?.takeIf { it.isNotBlank() }
                    ?: detailsBlock.selectFirst("h3")?.text()?.takeIf { it.isNotBlank() }
                    ?: detailsBlock.selectFirst(".title")?.text()?.takeIf { it.isNotBlank() }
            )?.trim().orEmpty()
            if (title.isBlank()) return@mapNotNull null

            val infoParagraph = detailsBlock.select(".info > p, .info p").firstOrNull { paragraph ->
                !paragraph.hasClass("cc") && yearPattern.containsMatchIn(paragraph.ownText())
            }
            val year = yearPattern.find(infoParagraph?.ownText().orEmpty())
                ?.groupValues?.getOrNull(1)?.toIntOrNull()
            val cardLanguage = infoParagraph?.selectFirst("span")?.text()?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: language.replaceFirstChar { it.uppercase() }

            val posterBlock = movieRoot.selectFirst(".block1") ?: movieRoot
            val posterImage = posterBlock.selectFirst("img")
            val poster = posterImage
                ?.takeUnless { it.attr("src").contains("default-img", ignoreCase = true) }
                ?.let { extractPosterUrl(it, pageUrl) }
                ?: extractPosterFromStyles(posterBlock, pageUrl)
            val synopsis = detailsBlock.selectFirst(".synopsis")?.text()
                ?.trim()?.takeIf { it.isNotBlank() }

            fun isEnabledMarker(selector: String): Boolean {
                val marker = detailsBlock.selectFirst(selector) ?: return false
                val disabledAncestor = marker.parents().any { parent ->
                    parent !== detailsBlock && parent !== movieRoot &&
                        (parent.hasAttr("disabled") ||
                            parent.classNames().any { it.contains("disabled", ignoreCase = true) } ||
                            parent.attr("aria-disabled").equals("true", ignoreCase = true))
                }
                return !marker.hasAttr("disabled") &&
                    !marker.classNames().any { it.contains("disabled", ignoreCase = true) } &&
                    !marker.attr("aria-disabled").equals("true", ignoreCase = true) &&
                    !disabledAncestor
            }
            val qualityLabels = buildList {
                if (isEnabledMarker("i.hd, .hd")) add("HD")
                if (isEnabledMarker("i.ultra, .ultra, i.ultrahd, i.uhd, .uhd, span.badge-uhd")) add("UHD")
                if (isEnabledMarker("i.sd, .sd, span.badge-sd")) add("SD")
                if (isEnabledMarker(".badge-4k")) add("4K_ICON")
            }.distinct().sortedBy { listOf("4K_ICON", "UHD", "HD", "SD").indexOf(it) }
            val trailerLink = movieRoot.select(".extras a[href]").firstOrNull { link ->
                !link.attr("data-disabled").equals("true", ignoreCase = true) &&
                    link.text().trim().contains("Trailer", ignoreCase = true) &&
                    extractYouTubeId(link.attr("abs:href")) != null
            }
            val trailerId = trailerLink?.let { extractYouTubeId(it.attr("abs:href")) }

            val normalizedTitle = title.lowercase(Locale.ROOT)
            val slug = normalizedTitle.replace(Regex("[^\\p{L}\\p{N}]+"), "_")
                .trim('_').take(64).ifBlank { "film" }
            val stableHash = Integer.toHexString(normalizedTitle.hashCode())
            Movie(
                id = "comingsoon_${cardLanguage.lowercase(Locale.ROOT)}_${slug}_$stableHash",
                einthusanId = null,
                title = title,
                language = cardLanguage,
                year = year,
                synopsis = synopsis,
                posterUrl = poster,
                languageVerified = false,
                qualityLabel = qualityLabels.takeIf { it.isNotEmpty() }?.joinToString(","),
                isDubbed = detailsBlock.selectFirst(".title .dubbed, .dubbed") != null,
                hasSubtitles = detailsBlock.selectFirst(".info p.cc, .info .cc") != null,
                trailerId = trailerId
            )
        }.distinctBy { it.id }
    }

    private data class WebsitePage(val movies: List<Movie>, val pageCount: Int, val expectedCount: Int?)

    private fun fetchWebsitePage(base: String, firstQuery: String, pageNumber: Int, language: String): WebsitePage {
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
        var responseStatus = -1
        var responseContentType = ""
        var responseFinalUrl = pageUrl
        val html = try {
            responseStatus = connection.responseCode
            responseContentType = connection.contentType.orEmpty()
            responseFinalUrl = connection.url?.toString().orEmpty().ifBlank { pageUrl }
            if (responseStatus !in 200..299) {
                val errorBody = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                Log.w(
                    "EinthusanCatalog",
                    "YEAR_HTTP status=$responseStatus requestedUrl=$pageUrl finalUrl=$responseFinalUrl contentType=$responseContentType errorBodyChars=${errorBody.length}"
                )
                throw IllegalStateException("Einthusan search HTTP $responseStatus")
            }
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }

        val document = Jsoup.parse(html, responseFinalUrl)
        Log.i(
            "EinthusanCatalog",
            "YEAR_HTTP status=$responseStatus requestedUrl=$pageUrl finalUrl=$responseFinalUrl contentType=$responseContentType htmlChars=${html.length} title=${document.title()}"
        )
        // Confirm that Einthusan actually returned the requested page. Some edge/cache
        // responses are HTTP 200 but contain a stale page or a challenge document; those
        // must be retried rather than silently counted as successfully fetched pages.
        val pageHeading = Regex(
            """Page\s+(\d+)\s+of\s+(\d+)""",
            RegexOption.IGNORE_CASE
        ).find(document.text())
        val returnedPage = pageHeading?.groupValues?.getOrNull(1)?.toIntOrNull()
        val returnedPageCount = pageHeading?.groupValues?.getOrNull(2)?.toIntOrNull()
        if (returnedPage != null && returnedPage != pageNumber) {
            throw IllegalStateException("Einthusan returned page $returnedPage when page $pageNumber was requested")
        }
        if (pageNumber > 1 && returnedPage == null) {
            throw IllegalStateException("Einthusan page $pageNumber did not contain its pagination marker")
        }
        val pageCount = if (pageNumber == 1) {
            // Read the total from Einthusan's own pagination heading; numbered links
            // only expose a moving window (usually the first ten pages).
            val textPageCount = returnedPageCount
            val linkedPageCount = document.select("a[href]").mapNotNull { link ->
                runCatching { URI(link.attr("abs:href")).rawQuery.orEmpty() }
                    .getOrNull()
                    ?.split("&")
                    ?.firstOrNull { it.startsWith("page=") }
                    ?.substringAfter("=")
                    ?.toIntOrNull()
            }.maxOrNull()
            (textPageCount ?: linkedPageCount ?: 1).coerceIn(1, 500)
        } else (returnedPageCount ?: 1)
        val expectedCount = if (pageNumber == 1) {
            Regex("""(?i)\b(\d+)\s+results?\b""")
                .find(document.text())?.groupValues?.getOrNull(1)?.toIntOrNull()
        } else null

        val isComingSoonQuery = runCatching {
            URI(pageUrl).rawQuery.orEmpty().split("&")
                .any { it.substringBefore("=").equals("find", ignoreCase = true) &&
                    URLDecoder.decode(it.substringAfter("=", ""), "UTF-8").equals("ComingSoon", ignoreCase = true) }
        }.getOrDefault(false)
        if (isComingSoonQuery) {
            val comingSoonMovies = parseComingSoonMovies(document, pageUrl, language)
            val cardCount = document.select("#UIMovieSummary li").size
            Log.i(
                "EinthusanCatalog",
                "COMING_SOON_PARSE page=$pageNumber requestedUrl=$pageUrl finalUrl=$responseFinalUrl " +
                    "httpStatus=$responseStatus contentType=$responseContentType htmlChars=${html.length} " +
                    "cards=$cardCount parsedFilms=${comingSoonMovies.size} " +
                    "expectedCount=$expectedCount pageCount=$pageCount"
            )
            if (comingSoonMovies.isEmpty()) {
                throw IllegalStateException(
                    "Einthusan ComingSoon page contained no parsed cards. Keeping the previous Coming Soon cache and retrying."
                )
            }
            // expectedCount is the total across the complete result set, not the
            // number of cards on this individual page. Coming Soon can span multiple
            // pages, so rejecting page 1 when (for example) it contains 6 of 8 films
            // prevents requestWebsiteResults from ever fetching page 2.
            return WebsitePage(comingSoonMovies, pageCount, expectedCount)
        }

        val isRatingQuery = runCatching {
            URI(pageUrl).rawQuery.orEmpty().split("&").any { parameter ->
                parameter.substringBefore("=").equals("find", ignoreCase = true) &&
                    URLDecoder.decode(parameter.substringAfter("=", ""), "UTF-8").equals("Rating", ignoreCase = true)
            }
        }.getOrDefault(false)
        val watchAnchors = document.select("a[href]").filter {
            it.attr("href").contains("/watch/", ignoreCase = true)
        }
        Log.i(
            "EinthusanCatalog",
            "YEAR_PARSE_COUNTS page=$pageNumber requestedUrl=$pageUrl finalUrl=$responseFinalUrl watchLinks=${watchAnchors.size} listItems=${document.select("li").size} block1=${document.select(".block1").size} block2=${document.select(".block2").size}"
        )
        if (isRatingQuery) {
            val candidateLinks = document.select("a[href], [data-href], [data-url]").mapNotNull { element ->
                val href = element.attr("href").ifBlank { element.attr("data-href") }.ifBlank { element.attr("data-url") }
                href.takeIf { it.contains("watch", ignoreCase = true) }
                    ?.let { "${element.tagName()}.${element.className()} -> $it" }
            }.distinct().take(12)
            val summaryCards = document.select("#UIMovieSummary li, .block1, .block2, [class*=movie]")
            Log.i(
                "EinthusanCatalog",
                "RATING_PAGE_DIAGNOSTICS page=$pageNumber requestedUrl=$pageUrl finalUrl=$responseFinalUrl " +
                    "status=$responseStatus contentType=$responseContentType htmlChars=${html.length} title=${document.title()} " +
                    "watchLinks=${watchAnchors.size} summaryCards=${document.select("#UIMovieSummary li").size} " +
                    "movieLikeNodes=${summaryCards.size} candidateLinks=${candidateLinks.joinToString(" || ")} " +
                    "bodyStart=${document.body()?.text().orEmpty().take(500)}"
            )
        }
        val movies = watchAnchors.mapNotNull { anchor ->
            val watchUrl = runCatching { URI(anchor.attr("abs:href")) }.getOrNull() ?: return@mapNotNull null
            val movieId = Regex("/watch/([^/]+)/?").find(watchUrl.path.orEmpty())
                ?.groupValues?.getOrNull(1) ?: return@mapNotNull null

            val ancestors = anchor.parents()
            // A website result is a single <li> containing sibling .block1 (poster)
            // and .block2 (title + metadata) sections. Treat that <li> as the record.
            // Previously we stopped at .block1, which excluded .block2 and allowed
            // professional/cast thumbnails to be mistaken for the movie poster.
            val movieRoot = ancestors.firstOrNull { candidate ->
                val links = candidate.select("a[href]").filter {
                    it.attr("href").contains("/watch/", ignoreCase = true)
                }
                candidate.tagName().equals("li", ignoreCase = true) &&
                    links.isNotEmpty() &&
                    links.mapNotNull { Regex("/watch/([^/?]+)").find(it.attr("href"))?.groupValues?.getOrNull(1) }
                        .distinct().size == 1 &&
                    candidate.selectFirst(".block1") != null &&
                    candidate.selectFirst(".block2") != null
            } ?: ancestors.firstOrNull { candidate ->
                candidate.selectFirst(".block1") != null && candidate.selectFirst(".block2") != null &&
                    candidate.select("a[href]").any { it.attr("href").contains("/watch/", ignoreCase = true) }
            } ?: ancestors.firstOrNull { it.hasClass("block1") }
                ?: anchor.parent()
                ?: anchor

            val posterBlock = movieRoot.selectFirst(".block1") ?: movieRoot
            val detailsBlock = movieRoot.selectFirst(".block2") ?: movieRoot
            val posterImage = posterBlock.selectFirst("img")
            val title = (
                detailsBlock.selectFirst(".title h3")?.text()?.takeIf { it.isNotBlank() }
                    ?: detailsBlock.selectFirst("h3")?.text()?.takeIf { it.isNotBlank() }
                    ?: detailsBlock.selectFirst(".title")?.text()?.takeIf { it.isNotBlank() }
                    ?: anchor.text().takeIf { it.isNotBlank() }
                    ?: posterImage?.attr("alt").orEmpty()
            ).trim()
            if (title.isBlank()) return@mapNotNull null

            val movieLanguage = watchUrl.rawQuery.orEmpty().split("&")
                .firstOrNull { it.startsWith("lang=") }
                ?.substringAfter("=")?.let { URLDecoder.decode(it, "UTF-8") }
                ?.takeIf { it.isNotBlank() } ?: language

            // The .block1 image is the actual movie-cover URL. Never search .block2
            // professionals/.imgwrap images for artwork: those are actor portraits.
            val poster = extractPosterUrl(posterImage, pageUrl)
                ?: extractPosterFromStyles(posterBlock, pageUrl)
            val synopsis = detailsBlock.selectFirst(".synopsis")?.text()?.trim()?.takeIf { it.isNotBlank() }

            // Read the release year only from this movie card’s own .info paragraph.
            // Avoid arbitrary paragraphs: synopsis text can contain unrelated years.
            val yearPattern = Regex("""\b(19\d{2}|20\d{2})\b""")
            val infoParagraph = detailsBlock.select(".info > p, .info p").firstOrNull { paragraph ->
                !paragraph.hasClass("cc") && !paragraph.hasClass("synopsis") &&
                    yearPattern.containsMatchIn(paragraph.ownText())
            }
            val yearCandidates = buildList {
                add("result-card-info" to infoParagraph?.ownText().orEmpty())
                add("result-card-data-year" to detailsBlock.selectFirst(".info [data-year]")?.attr("data-year").orEmpty())
                add("result-card-release-year" to detailsBlock.selectFirst("[data-release-year]")?.attr("data-release-year").orEmpty())
                listOf("[itemprop=releaseDate]", "[itemprop=datePublished]", ".movie-year", ".year").forEach { selector ->
                    detailsBlock.select(selector).forEach { element ->
                        add("result-card-explicit-field" to listOf(element.text(), element.attr("content"), element.attr("datetime")).joinToString(" "))
                    }
                }
            }
            val yearMatch = yearCandidates.firstNotNullOfOrNull { (source, value) ->
                yearPattern.find(value)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { it to source }
            }
            val year = yearMatch?.first
            Log.i("EinthusanCatalog", "YEAR_PARSE source=${yearMatch?.second ?: "missing"} title=${title} einthusanId=${movieId} year=${year ?: "MISSING"} infoText=${infoParagraph?.ownText().orEmpty()}")

            fun isEnabledResultMarker(selector: String): Boolean {
                val marker = detailsBlock.selectFirst(selector) ?: return false
                val disabledAncestor = marker.parents().any { parent ->
                    parent !== detailsBlock && parent !== movieRoot &&
                        (parent.hasAttr("disabled") ||
                            parent.classNames().any { it.contains("disabled", ignoreCase = true) } ||
                            parent.attr("aria-disabled").equals("true", ignoreCase = true))
                }
                return !marker.hasAttr("disabled") &&
                    !marker.classNames().any { it.contains("disabled", ignoreCase = true) } &&
                    !marker.attr("aria-disabled").equals("true", ignoreCase = true) &&
                    !disabledAncestor
            }
            val qualityLabels = buildList {
                if (isEnabledResultMarker("i.hd, .hd")) add("HD")
                if (isEnabledResultMarker("i.ultra, .ultra, i.ultrahd, i.uhd, .uhd, span.badge-uhd")) add("UHD")
                if (isEnabledResultMarker("i.sd, .sd, span.badge-sd")) add("SD")
                if (isEnabledResultMarker(".badge-4k")) add("4K_ICON")
            }.distinct().sortedBy { listOf("4K_ICON", "UHD", "HD", "SD").indexOf(it) }
            val qualityLabel = qualityLabels.takeIf { it.isNotEmpty() }?.joinToString(",")
            val isDubbed = detailsBlock.selectFirst(".title .dubbed, .dubbed") != null
            val hasSubtitles = detailsBlock.selectFirst("p.cc, .cc") != null
            // Search result cards sometimes publish a direct Trailer link in .extras.
            // Ignore disabled placeholders and unrelated extras (for example Wiki).
            // Store only a validated YouTube ID so the UI can use it without another
            // watch-page request; missing links still use the existing watch-page fallback.
            val trailerLink = movieRoot.select(".extras a[href]").firstOrNull { link ->
                !link.attr("data-disabled").equals("true", ignoreCase = true) &&
                    link.text().trim().equals("Trailer", ignoreCase = true) &&
                    extractYouTubeId(link.attr("abs:href")) != null
            }
            val trailerId = trailerLink?.let { extractYouTubeId(it.attr("abs:href")) }
            Movie(
                id = "einthusan_${movieLanguage}_$movieId",
                einthusanId = movieId,
                title = title,
                language = movieLanguage.replaceFirstChar { it.uppercase() },
                year = year,
                synopsis = synopsis,
                posterUrl = poster,
                languageVerified = false,
                qualityLabel = qualityLabel,
                isDubbed = isDubbed,
                hasSubtitles = hasSubtitles,
                trailerId = trailerId
            )
        }.distinctBy { it.id }
        if (watchAnchors.isNotEmpty() && movies.isEmpty()) {
            throw IllegalStateException("Einthusan page $pageNumber contained movie links but none could be parsed")
        }
        if (pageNumber > 1 && movies.isEmpty()) {
            throw IllegalStateException("Einthusan page $pageNumber returned no movie cards; retrying instead of accepting an empty page")
        }
        if (pageNumber == 1 && pageCount > 1 && movies.isEmpty()) {
            throw IllegalStateException(
                "Einthusan returned pagination for $pageCount pages but no movie cards on page 1 " +
                    "(watch links found: ${watchAnchors.size}). Treating this as an incomplete response and retrying."
            )
        }
        val posterUrlsExtracted = movies.count { !it.posterUrl.isNullOrBlank() }
        Log.i(
            "EinthusanCatalog",
            "YEAR_PARSE_RESULT page=$pageNumber requestedUrl=$pageUrl finalUrl=$responseFinalUrl watchLinks=${watchAnchors.size} parsedCards=${movies.size} posterUrls=${posterUrlsExtracted} pageCount=$pageCount returnedPage=$returnedPage expectedCount=$expectedCount"
        )
        Log.i("EinthusanCatalog", "SEARCH page=$pageNumber pageCount=$pageCount returnedPage=$returnedPage watchAnchors=${watchAnchors.size} parsedMovies=${movies.size} expectedCount=$expectedCount url=$pageUrl")
        return WebsitePage(movies, pageCount, expectedCount)
    }

    /**
     * Resolve a catalogue/feed movie against Einthusan's own Search Results HTML.
     * The search is narrowed by title, but a result is accepted only when its website ID
     * exactly matches the supplied Einthusan ID. Quality, dubbed and CC therefore come
     * exclusively from the same result-card parser used by Search.
     */
    suspend fun lookupWebsiteSearchMarkers(movie: Movie): Movie? =
        lookupWebsiteSearchMarkersByIdentity(movie)

    /**
     * Match the Search Results card by the full human identity: normalized title,
     * release year and language. The catalogue/feed ID is deliberately not used as
     * the identity key because upstream catalogues can assign a different ID.
     */
    suspend fun lookupWebsiteSearchMarkersByIdentity(movie: Movie): Movie? = withContext(Dispatchers.IO) {
        val language = movie.language.lowercase().takeIf { it in languages }
            ?: return@withContext null
        val year = movie.year ?: return@withContext null
        val title = movie.title.trim().takeIf { it.isNotBlank() } ?: return@withContext null
        fun normalize(value: String) = value.lowercase()
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
        val wantedTitle = normalize(title)
        val base = "https://einthusan.tv/movie/results/"
        val query = "lang=${URLEncoder.encode(language, "UTF-8")}&query=${URLEncoder.encode(title, "UTF-8")}"
        val first = fetchWebsitePage(base, query, 1, language)
        fun exactIdentityMatch(candidate: Movie): Boolean =
            candidate.language.equals(language, ignoreCase = true) &&
                candidate.year == year &&
                normalize(candidate.title) == wantedTitle
        val matched = first.movies.firstOrNull(::exactIdentityMatch) ?: run {
            var found: Movie? = null
            for (page in 2..first.pageCount.coerceAtMost(50)) {
                found = fetchWebsitePage(base, query, page, language).movies.firstOrNull(::exactIdentityMatch)
                if (found != null) break
            }
            found
        }
        if (matched == null) {
            Log.w("EinthusanCatalog", "WEBSITE_MARKERS identity not found title=$title year=$year language=$language catalogueId=${movie.einthusanId}")
            return@withContext null
        }
        // Details lookups and Home enrichment share the same identity-keyed marker cache.
        markerIdentityKey(matched)?.let { identity ->
            searchCache?.upsertMovie(HOME_SEARCH_MARKER_CACHE_KEY, identity, matched)
        }
        matched
    }

    /** Recover missing release year and poster metadata from the title's own Einthusan watch page. */
    suspend fun lookupWebsiteMovieMetadata(movie: Movie): Movie? =
        withContext(Dispatchers.IO) { fetchWebsiteMovieMetadata(movie) }

    private fun fetchWebsiteMovieMetadata(movie: Movie): Movie? {
        val movieId = movie.einthusanId ?: return null
        val language = movie.language.lowercase()
        val pageUrl = "https://einthusan.tv/movie/watch/$movieId/?lang=${URLEncoder.encode(language, "UTF-8")}"
        val connection = (URL(pageUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 18_000
            instanceFollowRedirects = true
            setRequestProperty("Accept", "text/html,application/xhtml+xml")
            setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36")
        }
        val html = try {
            val status = connection.responseCode
            if (status !in 200..299) return null
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
        val document = Jsoup.parse(html, pageUrl)
        val imageCandidates = buildList {
            add(document.selectFirst("meta[property=og:image]")?.attr("content").orEmpty())
            add(document.selectFirst("meta[name=twitter:image]")?.attr("content").orEmpty())
            document.select("img").forEach { image ->
                if (image.attr("alt").contains(movie.title, true) ||
                    image.attr("title").contains(movie.title, true) ||
                    image.className().contains("poster", true)
                ) addAll(listOf("data-src", "data-original", "data-lazy-src", "src").map(image::attr))
            }
        }
        val poster = imageCandidates.firstNotNullOfOrNull { raw ->
            if (raw.isBlank() || raw.startsWith("data:", true) ||
                raw.contains("placeholder", true) || raw.contains("loading", true)
            ) null else runCatching { URL(URL(pageUrl), raw).toString() }.getOrNull()
                ?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
        } ?: extractPosterFromStyles(document.body(), pageUrl)
        // Accept only explicitly labelled release-date fields; page titles and arbitrary
        // JSON/script text may contain unrelated years.
        val yearSources = buildList {
            listOf("meta[name=release_date]", "meta[property=og:release_date]",
                "meta[itemprop=datePublished]", "meta[itemprop=releaseDate]",
                "[itemprop=datePublished]", "[itemprop=releaseDate]", "time[datetime]",
                "[data-year]", "[data-release-year]", ".info > p", ".info p",
                ".release-info", ".movie-year", ".year").forEach { selector ->
                document.select(selector).forEach { element ->
                    add(element.attr("content")); add(element.attr("datetime"))
                    add(element.attr("data-year")); add(element.attr("data-release-year"))
                    add(element.ownText())
                }
            }
            document.select("script[type=application/ld+json]").forEach { script ->
                Regex("""(?i)["\u0027](?:releaseDate|datePublished)["\u0027]\s*:\s*["\u0027]([^"\u0027]+)["\u0027]""")
                    .findAll(script.data()).forEach { match -> add(match.groupValues[1]) }
            }
        }
        val year = yearSources.firstNotNullOfOrNull { source ->
            Regex("""\b(19\d{2}|20\d{2})\b""").find(source)?.groupValues?.getOrNull(1)?.toIntOrNull()
        }
        Log.i("EinthusanCatalog", "YEAR_PARSE source=${if (year == null) "watch-page-missing" else "watch-page-explicit"} title=${movie.title} einthusanId=${movieId} year=${year ?: "MISSING"}")
        // The watch-page title can explicitly advertise SD (e.g. "Tamil in SD").
        // Prefer available selectors, then the page's own title/meta quality label.
        // Never retain a stale browse-card HD label when the watch page says SD.
        fun isWebsiteQualityAvailable(selector: String): Boolean {
            val option = document.selectFirst(selector) ?: return false
            fun isHidden(element: org.jsoup.nodes.Element): Boolean {
                val classes = element.classNames()
                val style = element.attr("style").lowercase().replace(" ", "")
                return element.hasAttr("hidden") ||
                    element.attr("aria-hidden").equals("true", ignoreCase = true) ||
                    element.hasAttr("disabled") ||
                    element.attr("aria-disabled").equals("true", ignoreCase = true) ||
                    classes.any { token ->
                        token.contains("disabled", ignoreCase = true) ||
                            token in setOf("hidden", "hide", "inactive", "unavailable")
                    } ||
                    style.contains("display:none") ||
                    style.contains("visibility:hidden") ||
                    style.contains("opacity:0")
            }
            return (listOf(option) + option.parents().toList()).none(::isHidden)
        }
        // The watch page's enabled quality controls are the authoritative list of
        // playable tiers. Keep every tier independently; never infer from the title.
        val availableQualityLabels = buildList {
            if (isWebsiteQualityAvailable("#quality_true4k")) add("4K_ICON")
            if (isWebsiteQualityAvailable("#quality_uhd")) add("UHD")
            if (isWebsiteQualityAvailable("#quality_hd")) add("HD")
            if (isWebsiteQualityAvailable("#quality_sd")) add("SD")
        }
        val qualityLabel = availableQualityLabels.takeIf { it.isNotEmpty() }?.joinToString(",")
        val trailerPattern = Regex("""(?i)(?:youtube(?:-nocookie)?\.com/(?:embed/|watch\?v=)|youtu\.be/)([A-Za-z0-9_-]{11})""")
        val trailerId = trailerPattern.find(html)?.groupValues?.getOrNull(1)
            ?: document.select("iframe[src], a[href], video[src], source[src]").firstNotNullOfOrNull { element ->
                trailerPattern.find(element.attr("abs:src").ifBlank { element.attr("abs:href") })
                    ?.groupValues?.getOrNull(1)
            }
        if (poster == null && year == null && qualityLabel == movie.qualityLabel && trailerId == movie.trailerId) return null
        return movie.copy(
            year = movie.year ?: year,
            posterUrl = poster ?: movie.posterUrl,
            qualityLabel = qualityLabel.orEmpty(),
            trailerId = trailerId ?: movie.trailerId
        )
    }

    private fun extractPosterFromStyles(element: org.jsoup.nodes.Element, pageUrl: String): String? {
        val candidates = (listOf(element) + element.select("[style], [data-bg], [data-background]"))
            .flatMap { node ->
                listOf(
                    node.attr("data-bg"), node.attr("data-background"),
                    Regex("""background-image\s*:\s*url\(['"]?([^)'"]+)""")
                        .find(node.attr("style"))?.groupValues?.getOrNull(1).orEmpty()
                )
            }
        return candidates.firstNotNullOfOrNull { raw ->
            if (raw.isBlank() || raw.startsWith("data:", true) ||
                raw.contains("placeholder", true) || raw.contains("loading", true)
            ) null else runCatching { URL(URL(pageUrl), raw).toString() }.getOrNull()
                ?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
        }
    }

    private fun extractPosterUrl(image: org.jsoup.nodes.Element?, pageUrl: String): String? {
        if (image == null) return null
        // Prefer the largest candidate supplied by srcset. Einthusan commonly
        // puts a small card thumbnail first and a larger artwork variant later;
        // choosing the first URL can make posters look soft or tightly cropped.
        fun srcsetCandidates(value: String): List<String> = value.split(',')
            .mapNotNull { candidate ->
                val parts = candidate.trim().split(Regex("\\s+"))
                val url = parts.firstOrNull()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val descriptor = parts.getOrNull(1).orEmpty()
                val size = descriptor.removeSuffix("w").removeSuffix("x").toDoubleOrNull() ?: 0.0
                Triple(url, size, descriptor.endsWith("w"))
            }
            .sortedWith(compareByDescending<Triple<String, Double, Boolean>> { it.third }.thenByDescending { it.second })
            .map { it.first }
        val candidates = listOf(
            image.attr("data-srcset"), image.attr("srcset")
        ).filter { it.isNotBlank() }.flatMap(::srcsetCandidates) +
            listOf("data-original", "data-original-src", "data-lazy-src", "data-src",
                "data-poster", "data-image", "data-thumb", "data-url", "src") 
                .map { image.attr(it).trim() }.filter { it.isNotBlank() } +
            Regex("""background-image\s*:\s*url\(['"]?([^)'"]+)""")
                .find(image.attr("style"))?.groupValues?.getOrNull(1)?.let(::listOf).orEmpty()

        return candidates.firstNotNullOfOrNull { raw ->
            if (raw.startsWith("data:", ignoreCase = true) || raw.contains("placeholder", true) ||
                raw.contains("spacer", true) || raw.contains("loading", true)
            ) return@firstNotNullOfOrNull null
            val resolved = runCatching { URL(URL(pageUrl), raw).toString() }.getOrNull() ?: return@firstNotNullOfOrNull null
            resolved.takeIf { it.startsWith("https://") || it.startsWith("http://") }
        }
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

    /** Player Lab uses a distinct verified TMDB backdrop and transparent title logo. */
    suspend fun lookupPlayerLabArtwork(id: String, title: String, year: String, language: String): Pair<String?, String?>? =
        withContext(Dispatchers.IO) {
            val serviceUrl = artworkServiceBaseUrl.trim().trimEnd('/')
            if (serviceUrl.isBlank()) null else requestArtwork(id, title, year, language, serviceUrl, includePlayerLabAssets = true)
                ?.let { it.playerLabBackgroundUrl to it.logoUrl }
        }

    /**
     * Read the trailer link published on the actual Einthusan movie page.
     * This is preferred to a title-based third-party guess for movie details.
     */
    suspend fun lookupWebsiteTrailer(movieId: String, language: String): String? =
        withContext(Dispatchers.IO) {
            val safeId = movieId.trim().takeIf { it.matches(Regex("[A-Za-z0-9_-]+")) }
                ?: return@withContext null
            val pageUrl = "https://einthusan.tv/movie/watch/$safeId/?lang=${URLEncoder.encode(language.lowercase(), "UTF-8")}"
            val connection = (URL(pageUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 20_000
                instanceFollowRedirects = true
                setRequestProperty("Accept", "text/html,application/xhtml+xml")
                setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36")
            }
            try {
                if (connection.responseCode !in 200..299) return@withContext null
                val html = connection.inputStream.bufferedReader().use { it.readText() }
                val document = Jsoup.parse(html, pageUrl)
                val candidates = buildList {
                    document.select("iframe[src], a[href], video[src], source[src]").forEach { element ->
                        add(element.attr("abs:src").ifBlank { element.attr("abs:href") })
                    }
                    Regex("""(?i)(?:youtube(?:-nocookie)?\.com/(?:embed/|watch\?v=)|youtu\.be/)([A-Za-z0-9_-]{11})""")
                        .findAll(html).forEach { add("https://www.youtube.com/watch?v=${it.groupValues[1]}") }
                }
                candidates.firstNotNullOfOrNull { raw ->
                    Regex("""(?i)(?:youtube(?:-nocookie)?\.com/(?:embed/|watch\?v=)|youtu\.be/)([A-Za-z0-9_-]{11})""")
                        .find(raw)?.groupValues?.getOrNull(1)
                }
            } catch (_: Exception) {
                null
            } finally {
                connection.disconnect()
            }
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
            var connection: HttpURLConnection? = null
            try {
                connection = (URL("$serviceUrl/v1/discovery/people?$query").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    // Discovery is optional enrichment. Keep its network budget short so
                    // a slow artwork service cannot disrupt browsing or tie up IO threads.
                    connectTimeout = 5_000
                    readTimeout = 8_000
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", "EinthusanTV-Android/1.0")
                }
                if (connection.responseCode !in 200..299) {
                    Log.w("EinthusanDiscovery", "Discovery request returned HTTP ${connection.responseCode} (kind=$kind, language=$language)")
                    return@withContext emptyList()
                }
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
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                // This endpoint is deliberately best-effort. A timeout, DNS error or
                // malformed response must not escape into the Compose startup coroutine.
                Log.w("EinthusanDiscovery", "Discovery unavailable (kind=$kind, language=$language): ${error.javaClass.simpleName}")
                emptyList()
            } finally {
                connection?.disconnect()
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

    private data class ArtworkInfo(val posterUrl: String?, val backgroundUrl: String?, val language: String?, val playerLabBackgroundUrl: String?, val logoUrl: String?)

    private fun requestArtwork(
        id: String, title: String, year: String, language: String, serviceUrl: String,
        includeTrailer: Boolean = true,
        includePlayerLabAssets: Boolean = false
    ): ArtworkInfo? = runCatching {
        val query = listOf(
            "id" to id,
            "title" to title,
            "year" to year,
            "language" to language,
            "includeTrailer" to includeTrailer.toString(),
            "playerLab" to includePlayerLabAssets.toString()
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
            val playerLabBackground = result.optString("playerLabBackgroundUrl").takeIf { it.startsWith("https://") || it.startsWith("http://") }
            val logo = result.optString("logoUrl").takeIf { it.startsWith("https://") || it.startsWith("http://") }
            ArtworkInfo(poster, background, detectedLanguage, playerLabBackground, logo)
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
        return Regex("""(?:youtu\.be/|youtube\.com/(?:watch\?v=|embed/|shorts/))([A-Za-z0-9_-]{11})""")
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

    private fun List<Movie>.toSnapshot(totalPages: Int? = null, totalResults: Int? = null) = CatalogSnapshot(
        sections = listOf(CatalogSection("all", "All Movies", movies = this)),
        languages = map { it.language }.distinct().sorted(),
        genres = flatMap { it.genres }.distinct().sorted(),
        years = mapNotNull { it.year }.distinct().sortedDescending(),
        updatedAtEpochMs = System.currentTimeMillis(),
        totalPages = totalPages,
        totalResults = totalResults
    )
}
