package tv.einthusan.app.catalog

/**
 * UI-facing catalogue model. Source-specific Kodi/Stremio payloads are mapped into this type
 * so the Compose UI never depends on either add-on's wire format.
 */
data class Movie(
    val id: String,
    val title: String,
    val einthusanId: String? = null,
    val language: String,
    val year: Int?,
    val genres: List<String> = emptyList(),
    val synopsis: String? = null,
    val posterUrl: String? = null,
    val backgroundUrl: String? = null,
    val cast: List<String> = emptyList(),
    val director: String? = null,
    val rating: Double? = null,
    val runtimeMinutes: Int? = null,
    val trailerId: String? = null,
    val languageVerified: Boolean = false,
    val qualityLabel: String? = null,
    val isDubbed: Boolean = false,
    val hasSubtitles: Boolean = false,
    /** Temporary, explicitly supplied test stream. Never use as a catalogue identity. */
    val directPlaybackUrl: String? = null,
    val directPlaybackMimeType: String? = null,
    val directPlaybackLabel: String? = null
)

data class CatalogueAuditProgress(
    val language: String,
    val languageIndex: Int,
    val languageCount: Int,
    val pagesCompleted: Int,
    val pagesTotal: Int,
    val moviesDiscovered: Int,
    val pagesFailed: Int,
    val totalPagesChecked: Int = 0
)

data class CatalogueAuditResult(
    val moviesDiscovered: Int,
    val pagesChecked: Int,
    val pagesFailed: Int,
    val missingPosters: List<String>,
    val missingYears: List<String>,
    val missingTrailers: List<String>,
    val missingQuality: List<String>,
    val missingFromLocal: List<String> = emptyList()
)

data class CatalogSection(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val movies: List<Movie>
)

data class CatalogSnapshot(
    val sections: List<CatalogSection>,
    val languages: List<String>,
    val genres: List<String>,
    val years: List<Int>,
    val updatedAtEpochMs: Long? = null,
    /** Total app-level result pages reported by the source, even before later pages are fetched. */
    val totalPages: Int? = null,
    /** Total matching source results, independent of how many movies are currently loaded. */
    val totalResults: Int? = null
)

data class CatalogQuery(
    val language: String? = null,
    val genre: String? = null,
    val year: Int? = null,
    val search: String? = null,
    val alphabet: String? = null,
    val sort: Sort = Sort.RECENT,
    val resultPage: Int = 0,
    val decade: String? = null,
    /** Exact query string from an Einthusan browse link (Cast or Year). */
    val websiteQuery: String? = null,
    /** First 1-based Einthusan website page to include in this feed. */
    val websiteStartPage: Int = 1,
    /** Optional inclusive 1-based final Einthusan website page for a bounded feed. */
    val websiteEndPage: Int? = null
) {
    enum class Sort { RECENT, TITLE_ASC, YEAR_DESC, RATING_DESC }
}

sealed interface CatalogResult {
    data class Success(val snapshot: CatalogSnapshot) : CatalogResult
    data class Failure(val message: String, val cause: Throwable? = null) : CatalogResult
}

/**
 * Implementations adapt the authorised Einthusan catalogue source. Keep HTTP/auth details
 * outside the UI and map source responses to Movie/CatalogSnapshot here.
 */
interface CatalogRepository {
    suspend fun loadHome(): CatalogResult
    suspend fun search(query: CatalogQuery, onPartialResults: suspend (CatalogSnapshot) -> Unit = {}): CatalogResult
    suspend fun loadBrowseOptions(language: String): EinthusanBrowseData
}

/** A real person portrait returned by the live discovery service. */
data class DiscoveryPerson(
    val id: String,
    val name: String,
    val knownFor: String,
    val profileUrl: String
)

/** Live Cast and Year links parsed directly from Einthusan's language browse page. */
data class EinthusanBrowsePerson(val id: String, val name: String, val imageUrl: String, val href: String)
data class EinthusanBrowseLink(val label: String, val href: String)
data class EinthusanBrowseData(
    val actors: List<EinthusanBrowsePerson>,
    val actresses: List<EinthusanBrowsePerson>,
    val directors: List<EinthusanBrowsePerson> = emptyList(),
    val composers: List<EinthusanBrowsePerson> = emptyList(),
    val decades: List<EinthusanBrowseLink>,
    val years: List<EinthusanBrowseLink>,
    val popularityViews: List<EinthusanBrowseLink> = emptyList(),
    val popularityComments: List<EinthusanBrowseLink> = emptyList(),
    val popularityRates: List<EinthusanBrowseLink> = emptyList()
)
