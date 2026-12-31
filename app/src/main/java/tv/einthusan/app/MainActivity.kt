package tv.einthusan.app

import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import android.content.ContentValues
import android.content.Intent
import android.content.ClipData
import android.content.ClipboardManager
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import android.os.Bundle
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.core.content.FileProvider
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import tv.einthusan.app.catalog.CatalogSearchCache
import tv.einthusan.app.catalog.Movie
import tv.einthusan.app.catalog.CatalogResult
import tv.einthusan.app.catalog.CatalogQuery
import tv.einthusan.app.catalog.EinthusanCatalogRepository
import tv.einthusan.app.catalog.DiscoveryPerson
import tv.einthusan.app.catalog.EinthusanBrowseData
import tv.einthusan.app.catalog.EinthusanBrowsePerson
import tv.einthusan.app.catalog.CatalogueAuditProgress
import tv.einthusan.app.catalog.CatalogueAuditResult
import tv.einthusan.app.account.AccountState
import tv.einthusan.app.account.AccountProfile
import tv.einthusan.app.account.AccountPayment
import tv.einthusan.app.account.SignInRequest
import tv.einthusan.app.account.EinthusanAccountRepository
import tv.einthusan.app.playback.EinthusanPlaybackRepository
import tv.einthusan.app.playback.PlaybackRequest
import tv.einthusan.app.playback.PlaybackResult
import tv.einthusan.app.playback.PlaybackSource
import tv.einthusan.app.catalogue.GitHubCatalogueStore

private fun classifyFourKAvailability(result: PlaybackResult?): Boolean? = when (result) {
    is PlaybackResult.Ready -> result.sources.any { it.label.equals("4K", true) }
    is PlaybackResult.Unavailable -> {
        val message = result.message.lowercase()
        when {
            listOf("busy", "capacity", "rate-limit", "rate limit", "try again", "temporarily", "timeout").any(message::contains) -> null
            listOf("true 4k stream unavailable", "true 4k is unavailable", "4k stream unavailable", "4k is not available", "4k not available", "no true 4k stream", "no 4k stream").any(message::contains) -> false
            else -> null
        }
    }
    is PlaybackResult.Failure, null -> null
}

private fun hasQuality(movie: CatalogMovie, vararg labels: String): Boolean {
    val available = movie.qualityLabel.orEmpty().split(",").map { it.trim().uppercase() }.toSet()
    return labels.any { it.uppercase() in available }
}

private fun classifyUhdAvailability(result: PlaybackResult?): Boolean? = when (result) {
    is PlaybackResult.Ready -> when {
        result.sources.any { it.label.equals("UHD", true) } -> true
        result.sources.any { it.label.equals("HD", true) } -> false
        // A generic HLS URL does not identify its available renditions. Treat it as
        // unknown rather than caching a false negative and hiding the UHD option.
        else -> null
    }
    is PlaybackResult.Unavailable -> {
        val message = result.message.lowercase()
        when {
            listOf("busy", "capacity", "rate-limit", "rate limit", "try again", "temporarily", "timeout").any(message::contains) -> null
            listOf("premium", "uhd unavailable", "uhd not available", "no uhd").any(message::contains) -> false
            else -> null
        }
    }
    is PlaybackResult.Failure, null -> null
}

private val Background = Color(0xFF080808)
private val SurfaceDark = Color(0xFF181818)
private val SurfaceRaised = Color(0xFF292929)
private val Purple = Color(0xFFE50914)
private val Magenta = Color(0xFFE50914)
private val TextMuted = Color(0xFFBDB5C9)
private val LocalGuestMode = staticCompositionLocalOf { false }

@Composable
private fun RatingFilterDropdown(
    label: String,
    value: Double,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    onSelect: (Double) -> Unit
) {
    var expanded by remember(label) { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    val options = listOf(4.0 to "4+ stars", 3.0 to "3+ stars", 2.0 to "2+ stars", 1.0 to "1+ stars", 0.0 to "ANY")
    Box(modifier, contentAlignment = Alignment.CenterStart) {
        Row(
            Modifier.fillMaxWidth().height(30.dp).clip(RoundedCornerShape(5.dp))
                .background(SurfaceRaised)
                .border(if (focused) 2.dp else 1.dp, if (focused) Color.White else Color(0xFF777777), RoundedCornerShape(5.dp))
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .onFocusChanged { focused = it.isFocused }
                .clickable { expanded = true }
                .focusable()
                .padding(horizontal = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, color = TextMuted, fontSize = 9.sp, maxLines = 1, modifier = Modifier.weight(1f))
            Text(options.firstOrNull { it.first == value }?.second ?: "ANY", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(" ▾", color = Color.White, fontSize = 9.sp)
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = Color(0xFF292929),
            tonalElevation = 8.dp,
            shadowElevation = 10.dp,
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF777777))
        ) {
            options.forEach { (score, title) ->
                DropdownMenuItem(
                    text = { Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) },
                    onClick = { expanded = false; onSelect(score) },
                    modifier = Modifier.height(38.dp),
                    colors = MenuDefaults.itemColors(textColor = Color.White)
                )
            }
        }
    }
}

private data class CatalogMovie(
    val title: String, val language: String, val year: String, val genre: String,
    val leadActor: String, val director: String, val description: String,
    val id: String = title, val einthusanId: String? = null, val posterUrl: String? = null, val backgroundUrl: String? = null,
    val rating: Double? = null, val cast: List<String> = emptyList(), val trailerId: String? = null, val languageVerified: Boolean = false,
    val qualityLabel: String? = null, val mustWatch: Boolean = false, val isDubbed: Boolean = false, val hasSubtitles: Boolean = false,
    val genreRatings: Map<String, Double> = emptyMap(), val ratingCount: Int = 0,
    val directPlaybackUrl: String? = null, val directPlaybackMimeType: String? = null, val directPlaybackLabel: String? = null, val directPlaybackHeaders: Map<String, String> = emptyMap()
)
 
/** Audit fields take precedence; existing live/saved catalogue fields remain the fallback. */
private fun CatalogMovie.enrichedFromAudit(record: ContentValues?): CatalogMovie {
    if (record == null) return this
    fun text(key: String) = record.getAsString(key)?.trim()?.takeIf { it.isNotEmpty() }
    val auditedYear = record.getAsString("year")?.toIntOrNull()?.takeIf { it > 0 }?.toString()
    val auditedPoster = text("poster_url")?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
    val auditedSynopsis = text("synopsis")
    val auditedQuality = text("quality_label")
    val auditedTrailer = text("trailer_url")?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
    val auditedGenres = runCatching {
        val json = JSONObject(text("genre_ratings_json") ?: "{}")
        buildMap { val keys = json.keys(); while (keys.hasNext()) { val key = keys.next(); val value = json.optDouble(key, Double.NaN); if (value.isFinite()) put(key, value) } }
    }.getOrDefault(emptyMap())
    return copy(
        year = auditedYear ?: year,
        posterUrl = auditedPoster ?: posterUrl,
        backgroundUrl = backgroundUrl ?: auditedPoster,
        description = auditedSynopsis ?: description,
        qualityLabel = auditedQuality ?: qualityLabel,
        mustWatch = if (record.containsKey("must_watch")) (record.getAsInteger("must_watch") ?: 0) == 1 else mustWatch,
        isDubbed = if (record.containsKey("is_dubbed")) (record.getAsInteger("is_dubbed") ?: 0) == 1 else isDubbed,
        hasSubtitles = if (record.containsKey("has_subtitles")) (record.getAsInteger("has_subtitles") ?: 0) == 1 else hasSubtitles,
        genreRatings = auditedGenres.ifEmpty { genreRatings },
        ratingCount = (record.getAsInteger("rating_count") ?: 0).takeIf { it > 0 } ?: ratingCount,
        trailerId = auditedTrailer ?: trailerId
    )
}

private const val HOME_CATALOGUE_CACHE_KEY = "home_catalogue_cache_v3"
private const val HOME_CATALOGUE_CACHE_TTL_MS = 7L * 24L * 60L * 60L * 1000L
private const val HOME_CATALOGUE_REFRESH_INTERVAL_MS = 6L * 60L * 60L * 1000L
private const val STREAM_AVAILABILITY_CACHE_TTL_MS = 24L * 60L * 60L * 1000L

private const val MOST_WATCHED_SHELF_CACHE_PREFIX = "most_watched_weekly_"

private const val COMING_SOON_CACHE_PREFIX = "coming_soon_v1_"
private const val COMING_SOON_CACHE_TTL_MS = 24L * 60L * 60L * 1000L

private const val RECENT_SHELF_CACHE_PREFIX = "recent_shelf_v1_"

private fun recentShelfCacheKey(language: String) =
    RECENT_SHELF_CACHE_PREFIX + language.trim().lowercase(Locale.US)

private fun restoreRecentShelf(context: android.content.Context, language: String): List<CatalogMovie> =
    runCatching {
        val root = JSONObject(context.getSharedPreferences("user_preferences", android.content.Context.MODE_PRIVATE)
            .getString(recentShelfCacheKey(language), "{}") ?: "{}")
        val items = root.optJSONArray("movies") ?: return@runCatching emptyList()
        (0 until items.length()).mapNotNull { index ->
            val item = items.optJSONObject(index) ?: return@mapNotNull null
            val title = item.optString("title").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val cast = item.optJSONArray("cast")
            CatalogMovie(
                title = title, language = item.optString("language", language.replaceFirstChar { it.uppercase() }),
                year = item.optString("year", "—"), genre = item.optString("genre", "Cinema"),
                leadActor = item.optString("leadActor"), director = item.optString("director"),
                description = item.optString("description"), id = item.optString("id", title),
                einthusanId = item.optString("einthusanId").takeIf { it.isNotBlank() },
                posterUrl = item.optString("posterUrl").takeIf { it.startsWith("http") },
                backgroundUrl = item.optString("backgroundUrl").takeIf { it.startsWith("http") },
                rating = item.optDouble("rating").takeIf { it > 0.0 },
                cast = cast?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList(),
                trailerId = item.optString("trailerId").takeIf { it.isNotBlank() },
                languageVerified = item.optBoolean("languageVerified"),
                qualityLabel = item.optString("qualityLabel").takeIf { it.isNotBlank() },
                isDubbed = item.optBoolean("isDubbed"), hasSubtitles = item.optBoolean("hasSubtitles")
            )
        }.distinctBy { it.id }
    }.getOrDefault(emptyList())

private fun persistRecentShelf(context: android.content.Context, language: String, movies: List<CatalogMovie>) {
    runCatching {
        val items = JSONArray()
        movies.forEach { movie ->
            items.put(JSONObject()
                .put("title", movie.title).put("language", movie.language).put("year", movie.year)
                .put("genre", movie.genre).put("leadActor", movie.leadActor).put("director", movie.director)
                .put("description", movie.description.take(1200)).put("id", movie.id)
                .put("einthusanId", movie.einthusanId ?: "").put("posterUrl", movie.posterUrl ?: "")
                .put("backgroundUrl", movie.backgroundUrl ?: "").put("rating", movie.rating ?: 0.0)
                .put("cast", JSONArray(movie.cast.take(20))).put("trailerId", movie.trailerId ?: "")
                .put("languageVerified", movie.languageVerified).put("qualityLabel", movie.qualityLabel ?: "")
                .put("isDubbed", movie.isDubbed).put("hasSubtitles", movie.hasSubtitles))
        }
        context.getSharedPreferences("user_preferences", android.content.Context.MODE_PRIVATE).edit()
            .putString(recentShelfCacheKey(language), JSONObject().put("movies", items).toString()).apply()
    }
}

private fun comingSoonCacheKey(language: String) =
    COMING_SOON_CACHE_PREFIX + language.trim().lowercase(Locale.US)

private fun restoreComingSoonShelf(context: android.content.Context, language: String): List<CatalogMovie> =
    runCatching {
        val root = JSONObject(context.getSharedPreferences("user_preferences", android.content.Context.MODE_PRIVATE)
            .getString(comingSoonCacheKey(language), "{}") ?: "{}")
        // Keep the last known-good shelf even after its refresh TTL expires.
        // It is the offline/empty-response fallback while a fresh website query runs.
        val items = root.optJSONArray("movies") ?: return@runCatching emptyList()
        (0 until items.length()).mapNotNull { index ->
            val item = items.optJSONObject(index) ?: return@mapNotNull null
            val title = item.optString("title").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val cast = item.optJSONArray("cast")
            CatalogMovie(
                title = title, language = item.optString("language", language.replaceFirstChar { it.uppercase() }),
                year = item.optString("year", "—"), genre = item.optString("genre", "Cinema"),
                leadActor = item.optString("leadActor"), director = item.optString("director"),
                description = item.optString("description"), id = item.optString("id", title),
                einthusanId = item.optString("einthusanId").takeIf { it.isNotBlank() },
                posterUrl = item.optString("posterUrl").takeIf { it.startsWith("http") },
                backgroundUrl = item.optString("backgroundUrl").takeIf { it.startsWith("http") },
                rating = item.optDouble("rating").takeIf { it > 0.0 },
                cast = cast?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList(),
                trailerId = item.optString("trailerId").takeIf { it.isNotBlank() },
                languageVerified = item.optBoolean("languageVerified"),
                qualityLabel = item.optString("qualityLabel").takeIf { it.isNotBlank() },
                isDubbed = item.optBoolean("isDubbed"), hasSubtitles = item.optBoolean("hasSubtitles")
            )
        }.distinctBy { it.id }
    }.getOrDefault(emptyList())

private fun persistComingSoonShelf(context: android.content.Context, language: String, movies: List<CatalogMovie>) {
    runCatching {
        val items = JSONArray()
        movies.forEach { movie ->
            items.put(JSONObject()
                .put("title", movie.title).put("language", movie.language).put("year", movie.year)
                .put("genre", movie.genre).put("leadActor", movie.leadActor).put("director", movie.director)
                .put("description", movie.description.take(1200)).put("id", movie.id)
                .put("einthusanId", movie.einthusanId ?: "").put("posterUrl", movie.posterUrl ?: "")
                .put("backgroundUrl", movie.backgroundUrl ?: "").put("rating", movie.rating ?: 0.0)
                .put("cast", JSONArray(movie.cast.take(20))).put("trailerId", movie.trailerId ?: "")
                .put("languageVerified", movie.languageVerified).put("qualityLabel", movie.qualityLabel ?: "")
                .put("isDubbed", movie.isDubbed).put("hasSubtitles", movie.hasSubtitles))
        }
        context.getSharedPreferences("user_preferences", android.content.Context.MODE_PRIVATE).edit()
            .putString(comingSoonCacheKey(language), JSONObject()
                .put("savedAt", System.currentTimeMillis()).put("movies", items).toString()).apply()
    }
}

private fun comingSoonLastAttempt(context: android.content.Context, language: String): Long =
    context.getSharedPreferences("user_preferences", android.content.Context.MODE_PRIVATE)
        .getLong(comingSoonCacheKey(language) + "_last_attempt", 0L)

private fun markComingSoonAttempt(context: android.content.Context, language: String) {
    context.getSharedPreferences("user_preferences", android.content.Context.MODE_PRIVATE).edit()
        .putLong(comingSoonCacheKey(language) + "_last_attempt", System.currentTimeMillis()).apply()
}

private fun mostWatchedWeekStart(): String {
    // java.time.LocalDate is unavailable on some older Fire OS runtimes (minSdk 23).
    // Use the long-supported java.util APIs so the weekly shelf cannot crash startup.
    val calendar = java.util.Calendar.getInstance()
    val daysSinceMonday = (calendar.get(java.util.Calendar.DAY_OF_WEEK) -
        java.util.Calendar.MONDAY + 7) % 7
    calendar.add(java.util.Calendar.DAY_OF_MONTH, -daysSinceMonday)
    return java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(calendar.time)
}
private fun restoreMostWatchedShelf(context: android.content.Context, language: String, weekStart: String): List<CatalogMovie> = runCatching {
    val key = MOST_WATCHED_SHELF_CACHE_PREFIX + language.trim().lowercase()
    val root = JSONObject(context.getSharedPreferences("user_preferences", android.content.Context.MODE_PRIVATE).getString(key, "{}") ?: "{}")
    if (root.optString("weekStart") != weekStart) return@runCatching emptyList()
    val items = root.optJSONArray("movies") ?: return@runCatching emptyList()
    (0 until items.length()).mapNotNull { index ->
        val item = items.optJSONObject(index) ?: return@mapNotNull null
        val title = item.optString("title").takeIf { it.isNotBlank() } ?: return@mapNotNull null
        CatalogMovie(title, item.optString("language"), item.optString("year", "—"), item.optString("genre", "Cinema"),
            item.optString("leadActor"), item.optString("director"), item.optString("description"),
            id = item.optString("id", title), einthusanId = item.optString("einthusanId").takeIf { it.isNotBlank() },
            posterUrl = item.optString("posterUrl").takeIf { it.startsWith("http") }, backgroundUrl = item.optString("backgroundUrl").takeIf { it.startsWith("http") },
            rating = item.optDouble("rating").takeIf { it > 0.0 }, trailerId = item.optString("trailerId").takeIf { it.isNotBlank() },
            languageVerified = true, qualityLabel = item.optString("qualityLabel").takeIf { it.isNotBlank() },
            mustWatch = true, isDubbed = item.optBoolean("isDubbed"), hasSubtitles = item.optBoolean("hasSubtitles"))
    }.distinctBy { it.id }
}.getOrDefault(emptyList())
private fun persistMostWatchedShelf(context: android.content.Context, language: String, weekStart: String, movies: List<CatalogMovie>) {
    runCatching {
        val items = JSONArray()
        movies.forEach { movie ->
            items.put(JSONObject().put("title", movie.title).put("language", movie.language).put("year", movie.year).put("genre", movie.genre)
                .put("leadActor", movie.leadActor).put("director", movie.director).put("description", movie.description.take(1200))
                .put("id", movie.id).put("einthusanId", movie.einthusanId ?: "").put("posterUrl", movie.posterUrl ?: "")
                .put("backgroundUrl", movie.backgroundUrl ?: "").put("rating", movie.rating ?: 0.0).put("trailerId", movie.trailerId ?: "")
                .put("qualityLabel", movie.qualityLabel ?: "").put("isDubbed", movie.isDubbed).put("hasSubtitles", movie.hasSubtitles))
        }
        val key = MOST_WATCHED_SHELF_CACHE_PREFIX + language.trim().lowercase()
        context.getSharedPreferences("user_preferences", android.content.Context.MODE_PRIVATE).edit()
            .putString(key, JSONObject().put("weekStart", weekStart).put("movies", items).toString()).apply()
    }
}


private fun restoreHomeCatalogueCache(context: android.content.Context): List<CatalogMovie> =
    runCatching {
        val prefs = context.getSharedPreferences("user_preferences", android.content.Context.MODE_PRIVATE)
        val root = JSONObject(prefs.getString(HOME_CATALOGUE_CACHE_KEY, "{}") ?: "{}")
        val savedAt = root.optLong("savedAt", 0L)
        if (savedAt <= 0L || System.currentTimeMillis() - savedAt > HOME_CATALOGUE_CACHE_TTL_MS) {
            return@runCatching emptyList()
        }
        val items = root.optJSONArray("movies") ?: return@runCatching emptyList()
        (0 until items.length()).mapNotNull { index ->
            val item = items.optJSONObject(index) ?: return@mapNotNull null
            val title = item.optString("title").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val poster = item.optString("posterUrl").takeIf { it.startsWith("https://") || it.startsWith("http://") }
            val background = item.optString("backgroundUrl").takeIf { it.startsWith("https://") || it.startsWith("http://") }
            val castArray = item.optJSONArray("cast")
            CatalogMovie(
                title = title,
                language = item.optString("language"),
                year = item.optString("year", "—"),
                genre = item.optString("genre", "Cinema"),
                leadActor = item.optString("leadActor"),
                director = item.optString("director"),
                description = item.optString("description"),
                id = item.optString("id", title),
                einthusanId = item.optString("einthusanId").takeIf { it.isNotBlank() },
                posterUrl = poster,
                backgroundUrl = background,
                rating = item.optDouble("rating").takeIf { it > 0.0 },
                cast = castArray?.let { array -> (0 until array.length()).map { array.optString(it) } } ?: emptyList(),
                trailerId = item.optString("trailerId").takeIf { it.isNotBlank() },
                languageVerified = item.optBoolean("languageVerified"),
                qualityLabel = item.optString("qualityLabel").takeIf { it.isNotBlank() },
                isDubbed = item.optBoolean("isDubbed", false),
                hasSubtitles = item.optBoolean("hasSubtitles", false)
            )
        }
    }.getOrDefault(emptyList())

private const val SAVED_MOVIE_SNAPSHOTS_KEY = "saved_movie_snapshots_v1"

private fun restoreSavedMovieSnapshots(context: android.content.Context): List<CatalogMovie> =
    runCatching {
        val items = JSONArray(
            context.getSharedPreferences("user_preferences", android.content.Context.MODE_PRIVATE)
                .getString(SAVED_MOVIE_SNAPSHOTS_KEY, "[]") ?: "[]"
        )
        (0 until items.length()).mapNotNull { index ->
            val item = items.optJSONObject(index) ?: return@mapNotNull null
            val title = item.optString("title").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val cast = item.optJSONArray("cast")
            CatalogMovie(
                title = title,
                language = item.optString("language"),
                year = item.optString("year", "—"),
                genre = item.optString("genre", "Cinema"),
                leadActor = item.optString("leadActor"),
                director = item.optString("director"),
                description = item.optString("description"),
                id = item.optString("id", title),
                einthusanId = item.optString("einthusanId").takeIf { it.isNotBlank() },
                posterUrl = item.optString("posterUrl").takeIf { it.startsWith("https://") || it.startsWith("http://") },
                backgroundUrl = item.optString("backgroundUrl").takeIf { it.startsWith("https://") || it.startsWith("http://") },
                rating = item.optDouble("rating").takeIf { it > 0.0 },
                cast = cast?.let { values -> (0 until values.length()).map { values.optString(it) } } ?: emptyList(),
                trailerId = item.optString("trailerId").takeIf { it.isNotBlank() },
                languageVerified = item.optBoolean("languageVerified"),
                qualityLabel = item.optString("qualityLabel").takeIf { it.isNotBlank() },
                isDubbed = item.optBoolean("isDubbed"),
                hasSubtitles = item.optBoolean("hasSubtitles")
            )
        }.distinctBy { it.id }
    }.getOrDefault(emptyList())

private fun persistSavedMovieSnapshots(context: android.content.Context, movies: List<CatalogMovie>) {
    runCatching {
        val items = JSONArray()
        movies.distinctBy { it.id }.forEach { movie ->
            items.put(JSONObject()
                .put("title", movie.title)
                .put("language", movie.language)
                .put("year", movie.year)
                .put("genre", movie.genre)
                .put("leadActor", movie.leadActor)
                .put("director", movie.director)
                .put("description", movie.description.take(1200))
                .put("id", movie.id)
                .put("einthusanId", movie.einthusanId ?: "")
                .put("posterUrl", movie.posterUrl ?: "")
                .put("backgroundUrl", movie.backgroundUrl ?: "")
                .put("rating", movie.rating ?: 0.0)
                .put("cast", JSONArray(movie.cast.take(12)))
                .put("trailerId", movie.trailerId ?: "")
                .put("languageVerified", movie.languageVerified)
                .put("qualityLabel", movie.qualityLabel ?: "")
                .put("isDubbed", movie.isDubbed)
                .put("hasSubtitles", movie.hasSubtitles))
        }
        context.getSharedPreferences("user_preferences", android.content.Context.MODE_PRIVATE)
            .edit().putString(SAVED_MOVIE_SNAPSHOTS_KEY, items.toString()).apply()
    }
}

private fun persistHomeCatalogueCache(context: android.content.Context, movies: List<CatalogMovie>) {
    runCatching {
        // Keep the most useful recent catalogue entries, not an unbounded copy of every board.
        val items = JSONArray()
        movies.take(350).forEach { movie ->
            items.put(JSONObject()
                .put("title", movie.title)
                .put("language", movie.language)
                .put("year", movie.year)
                .put("genre", movie.genre)
                .put("leadActor", movie.leadActor)
                .put("director", movie.director)
                .put("description", movie.description.take(1200))
                .put("id", movie.id)
                .put("einthusanId", movie.einthusanId ?: "")
                .put("posterUrl", movie.posterUrl ?: "")
                .put("backgroundUrl", movie.backgroundUrl ?: "")
                .put("rating", movie.rating ?: 0.0)
                .put("cast", JSONArray(movie.cast.take(12)))
                .put("trailerId", movie.trailerId ?: "")
                .put("languageVerified", movie.languageVerified)
                .put("qualityLabel", movie.qualityLabel ?: "")
                .put("isDubbed", movie.isDubbed)
                .put("hasSubtitles", movie.hasSubtitles))
        }
        val root = JSONObject().put("schema", 1).put("savedAt", System.currentTimeMillis()).put("movies", items)
        context.getSharedPreferences("user_preferences", android.content.Context.MODE_PRIVATE)
            .edit().putString(HOME_CATALOGUE_CACHE_KEY, root.toString()).apply()
    }
}

private data class WatchProgress(
    val movieId: String,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long = System.currentTimeMillis(),
    val movieSnapshot: CatalogMovie? = null,
    val playbackQuality: String = PlaybackRequest.Quality.HD.name
) {
    val fraction: Float get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
}


internal object TrailerDiagnostics {
    private const val FILE_NAME = "trailer-diagnostics.txt"
    private const val LAYOUT_FILE_NAME = "trailer-layout-diagnostics.txt"
    @Volatile private var currentScreenPhase: String = "UNKNOWN"

    fun setScreenPhase(context: android.content.Context, phase: String) {
        val normalized = phase.replace(Regex("[^A-Za-z0-9_:-]"), "_").take(64)
        if (currentScreenPhase != normalized) {
            currentScreenPhase = normalized
            record(context, "SCREEN_PHASE phase=$normalized")
        }
    }

    fun record(context: android.content.Context, message: String) {
        runCatching {
            val file = File(context.filesDir, FILE_NAME)
            synchronized(this) {
                if (file.exists() && file.length() > 24000L) {
                    file.writeText(file.readText().takeLast(16000))
                }
                file.appendText("${System.currentTimeMillis()} ${message.take(700)}\n")
            }
        }
    }

    fun workloadStart(context: android.content.Context, category: String, operation: String): Long {
        val startedAt = android.os.SystemClock.elapsedRealtime()
        record(context, "WORKLOAD_START category=${category.take(40)} operation=${operation.take(80)}")
        return startedAt
    }

    fun workloadEnd(context: android.content.Context, category: String, operation: String, startedAtMs: Long, outcome: String = "ok", itemCount: Int? = null) {
        val durationMs = (android.os.SystemClock.elapsedRealtime() - startedAtMs).coerceAtLeast(0L)
        record(context, "WORKLOAD_END category=${category.take(40)} operation=${operation.take(80)} durationMs=$durationMs outcome=${outcome.take(40)}${itemCount?.let { " itemCount=$it" } ?: ""}")
    }
    private const val PERFORMANCE_PREFS = "trailer_performance_diagnostics"
    private const val PERFORMANCE_ENABLED = "capture_enabled"
    @Volatile private var lastCpuTimeMs = -1L
    @Volatile private var lastCpuSampleAtMs = -1L
    @Volatile private var lastDeviceCpuTotal = -1L
    @Volatile private var lastDeviceCpuIdle = -1L

    private fun readDeviceCpu(): Pair<Long, Long>? = runCatching {
        val firstLine = java.io.File("/proc/stat").useLines { lines -> lines.firstOrNull() }
            ?: return null
        val values = firstLine.trim().split(Regex("\\s+")).drop(1).mapNotNull { it.toLongOrNull() }
        if (values.size < 4) return null
        val total = values.sum()
        val idle = values[3] + (values.getOrNull(4) ?: 0L)
        total to idle
    }.getOrNull()

    private fun readCpuFrequencyMhz(): String = runCatching {
        val paths = listOf(
            "/sys/devices/system/cpu/cpu0/cpufreq/scaling_cur_freq",
            "/sys/devices/system/cpu/cpu0/cpufreq/cpuinfo_cur_freq"
        )
        val khz = paths.firstNotNullOfOrNull { path ->
            runCatching { java.io.File(path).readText().trim().toLongOrNull() }.getOrNull()
                ?.takeIf { it > 0L }
        }
        khz?.let { "%.0f".format(java.util.Locale.US, it / 1000.0) } ?: "unavailable"
    }.getOrDefault("unavailable")

    private fun readNetworkSnapshot(context: android.content.Context): String = runCatching {
        if (android.os.Build.VERSION.SDK_INT < 23) return "unavailable"
        val manager = context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE)
            as android.net.ConnectivityManager
        val network = manager.activeNetwork ?: return "none"
        val caps = manager.getNetworkCapabilities(network) ?: return "unknown"
        val transport = when {
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET) -> "ethernet"
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) -> "cellular"
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN) -> "vpn"
            else -> "other"
        }
        "$transport validated=${caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)} " +
            "downKbps=${caps.linkDownstreamBandwidthKbps} upKbps=${caps.linkUpstreamBandwidthKbps}"
    }.getOrDefault("unavailable")

    fun isPerformanceCaptureEnabled(context: android.content.Context): Boolean =
        context.getSharedPreferences(PERFORMANCE_PREFS, android.content.Context.MODE_PRIVATE)
            .getBoolean(PERFORMANCE_ENABLED, false)

    @Volatile private var lastPlaybackVideoId = "none"
    @Volatile private var lastPlaybackState = "IDLE"
    @Volatile private var lastPlaybackEventAtMs = 0L
    private data class ActivePlayerView(
        val videoId: String,
        val screen: String,
        val creationReason: String,
        val startedAtMs: Long
    )
    private val playerViewIds = java.util.concurrent.atomic.AtomicLong(0L)
    private val activePlayerViews = mutableMapOf<String, ActivePlayerView>()
    private var totalPlayerViewsCreated = 0L
    private var totalPlayerViewsDisposed = 0L

    @Synchronized
    fun playerViewCreated(
        context: android.content.Context,
        videoId: String,
        screen: String,
        creationReason: String
    ): String {
        val instanceId = "player-${playerViewIds.incrementAndGet()}"
        activePlayerViews[instanceId] = ActivePlayerView(
            videoId = videoId,
            screen = screen,
            creationReason = creationReason,
            startedAtMs = android.os.SystemClock.elapsedRealtime()
        )
        totalPlayerViewsCreated++
        record(context, "PLAYER_VIEW_LIFECYCLE event=created instance=$instanceId screen=$screen reason=$creationReason videoId=$videoId restartContext=explicit-owner active=${activePlayerViews.size} created=$totalPlayerViewsCreated disposed=$totalPlayerViewsDisposed")
        return instanceId
    }

    @Synchronized
    fun playerViewDisposed(context: android.content.Context, instanceId: String, videoId: String) {
        val activeView = activePlayerViews.remove(instanceId)
        totalPlayerViewsDisposed++
        val lifetimeMs = activeView?.let {
            (android.os.SystemClock.elapsedRealtime() - it.startedAtMs).coerceAtLeast(0L)
        } ?: -1L
        val screen = activeView?.screen ?: "unknown"
        val creationReason = activeView?.creationReason ?: "unknown"
        record(context, "PLAYER_VIEW_LIFECYCLE event=disposed instance=$instanceId screen=$screen creationReason=$creationReason disposalReason=compose-dispose videoId=$videoId lifetimeMs=$lifetimeMs active=${activePlayerViews.size} created=$totalPlayerViewsCreated disposed=$totalPlayerViewsDisposed")
    }

    @Synchronized
    private fun playerViewSnapshot(): String {
        val now = android.os.SystemClock.elapsedRealtime()
        val oldestAgeMs = activePlayerViews.values.maxOfOrNull { (now - it.startedAtMs).coerceAtLeast(0L) } ?: 0L
        val ids = activePlayerViews.keys.joinToString(",").ifBlank { "none" }
        val byScreen = activePlayerViews.values.groupingBy { it.screen }.eachCount()
            .entries.joinToString(",") { "${it.key}:${it.value}" }.ifBlank { "none" }
        return "playerViewsActive=${activePlayerViews.size} playerViewsCreated=$totalPlayerViewsCreated playerViewsDisposed=$totalPlayerViewsDisposed playerViewOldestAgeMs=$oldestAgeMs playerViewIds=$ids playerViewsActiveByScreen=$byScreen"
    }

    private val threadCpuTicks = mutableMapOf<String, Long>()
    @Volatile private var lastThreadCpuSampleAtMs = -1L
    private var performanceSampleCount = 0L
    private val samplerLock = Any()
    @Volatile private var sampler: java.util.concurrent.ScheduledExecutorService? = null

    fun setPlaybackDiagnosticState(videoId: String, state: String) {
        lastPlaybackVideoId = videoId
        lastPlaybackState = state
        lastPlaybackEventAtMs = android.os.SystemClock.elapsedRealtime()
    }

    fun startPerformanceSampling(context: android.content.Context) {
        if (!isPerformanceCaptureEnabled(context) || sampler?.isShutdown == false) return
        synchronized(samplerLock) {
            if (sampler?.isShutdown == false) return
            sampler = java.util.concurrent.Executors.newSingleThreadScheduledExecutor { runnable ->
                Thread(runnable, "Einthusan-PerfDiagnostics").apply { isDaemon = true }
            }.also { executor ->
                val appContext = context.applicationContext
                executor.scheduleAtFixedRate({
                    if (isPerformanceCaptureEnabled(appContext)) {
                        val now = android.os.SystemClock.elapsedRealtime()
                        val active = lastPlaybackEventAtMs > 0L && now - lastPlaybackEventAtMs <= 7000L
                        recordPerformanceSample(appContext, if (active) lastPlaybackVideoId else "none", if (active) lastPlaybackState else "IDLE")
                    }
                }, 0L, 5L, java.util.concurrent.TimeUnit.SECONDS)
            }
        }
    }

    fun stopPerformanceSampling() {
        synchronized(samplerLock) { sampler?.shutdownNow(); sampler = null }
    }

    fun setPerformanceCaptureEnabled(context: android.content.Context, enabled: Boolean) {
        context.getSharedPreferences(PERFORMANCE_PREFS, android.content.Context.MODE_PRIVATE)
            .edit().putBoolean(PERFORMANCE_ENABLED, enabled).apply()
        record(context, "PERFORMANCE_CAPTURE enabled=$enabled intervalSeconds=5")
        lastCpuTimeMs = -1L; lastCpuSampleAtMs = -1L
        lastDeviceCpuTotal = -1L; lastDeviceCpuIdle = -1L
        lastThreadCpuSampleAtMs = -1L
        synchronized(threadCpuTicks) { threadCpuTicks.clear() }
        if (enabled) startPerformanceSampling(context) else stopPerformanceSampling()
    }

    private fun readBusyAppThreads(sampleAtMs: Long): String = runCatching {
        val tasks = java.io.File("/proc/self/task").listFiles().orEmpty()
        val ticksPerSecond = android.system.Os.sysconf(android.system.OsConstants._SC_CLK_TCK).coerceAtLeast(1L)
        val current = mutableMapOf<String, Long>()
        val deltas = mutableListOf<Pair<String, Long>>()
        val previousAtMs = lastThreadCpuSampleAtMs
        val sampleIntervalMs = if (previousAtMs >= 0L) (sampleAtMs - previousAtMs).coerceAtLeast(1L) else 0L
        tasks.forEach { task ->
            val stat = java.io.File(task, "stat").readText()
            val close = stat.lastIndexOf(')')
            if (close > 0) {
                val fields = stat.substring(close + 1).trim().split(Regex("\\s+"))
                val ticks = (fields.getOrNull(11)?.toLongOrNull() ?: 0L) + (fields.getOrNull(12)?.toLongOrNull() ?: 0L)
                val tid = task.name
                val name = java.io.File(task, "comm").readText().trim().take(28)
                current[tid] = ticks
                val previous = synchronized(threadCpuTicks) { threadCpuTicks[tid] }
                if (previous != null && ticks >= previous) deltas.add(name to (ticks - previous))
            }
        }
        synchronized(threadCpuTicks) { threadCpuTicks.clear(); threadCpuTicks.putAll(current) }
        lastThreadCpuSampleAtMs = sampleAtMs
        deltas.sortedByDescending { it.second }.take(12).joinToString(";") {
            val intervalSeconds = (sampleIntervalMs / 1000.0).coerceAtLeast(0.001)
            "%.1f".format(java.util.Locale.US, it.second * 100.0 / (ticksPerSecond * intervalSeconds)) + "% " + it.first
        }.ifBlank { "warming-up" }
    }.getOrDefault("unavailable")

    @Synchronized
    fun recordPerformanceSample(
        context: android.content.Context,
        videoId: String,
        playerState: String,
        screenPhase: String? = null
    ) {
        if (!isPerformanceCaptureEnabled(context)) return
        val sampleStartedAtMs = android.os.SystemClock.elapsedRealtime()
        performanceSampleCount++
        val sampleNumber = performanceSampleCount
        runCatching {
            val now = android.os.SystemClock.elapsedRealtime()
            val cpuNow = android.os.Process.getElapsedCpuTime()
            val previousCpu = lastCpuTimeMs
            val previousAt = lastCpuSampleAtMs
            val cpuPercent = if (previousCpu >= 0L && previousAt >= 0L && now > previousAt) {
                (((cpuNow - previousCpu).coerceAtLeast(0L).toDouble() / (now - previousAt)) * 100.0)
                    .coerceIn(0.0, 100.0 * Runtime.getRuntime().availableProcessors())
            } else null
            lastCpuTimeMs = cpuNow
            lastCpuSampleAtMs = now
            val deviceCounters = readDeviceCpu()
            val previousDeviceTotal = lastDeviceCpuTotal
            val previousDeviceIdle = lastDeviceCpuIdle
            val deviceCpuPercent = if (deviceCounters != null && previousDeviceTotal >= 0L &&
                previousDeviceIdle >= 0L && deviceCounters.first > previousDeviceTotal) {
                val totalDelta = deviceCounters.first - previousDeviceTotal
                val idleDelta = deviceCounters.second - previousDeviceIdle
                (((totalDelta - idleDelta).coerceAtLeast(0L).toDouble() / totalDelta) * 100.0)
                    .coerceIn(0.0, 100.0)
            } else null
            if (deviceCounters != null) {
                lastDeviceCpuTotal = deviceCounters.first
                lastDeviceCpuIdle = deviceCounters.second
            }
            val runtime = Runtime.getRuntime()
            val manager = context.getSystemService(android.content.Context.ACTIVITY_SERVICE) as android.app.ActivityManager
            val memory = android.app.ActivityManager.MemoryInfo().also(manager::getMemoryInfo)
            val pssMb = android.os.Debug.getPss() / 1024
            val appThreadCount = java.io.File("/proc/self/task").list()?.size ?: -1
            val gcStats = if (android.os.Build.VERSION.SDK_INT >= 23) android.os.Debug.getRuntimeStats()
                .filterKeys { it.contains("gc", true) }.entries.joinToString(";") { it.key + "=" + it.value }
                else "unsupported"
            val thermal = if (android.os.Build.VERSION.SDK_INT >= 29) {
                val power = context.getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager
                power.currentThermalStatus.toString()
            } else "unsupported"
            if (sampleNumber % 3L == 0L) BackgroundTaskMonitor.snapshot(context)
            // Thread enumeration and per-thread /proc reads are relatively expensive on
            // low-powered TV hardware. Keep them to every third sample (15 seconds)
            // while retaining lightweight process/device measurements every 5 seconds.
            val busyThreads = if (sampleNumber % 3L == 0L) {
                readBusyAppThreads(now)
            } else {
                "deferred-until-sample-${(sampleNumber / 3L + 1L) * 3L}"
            }
            val sampleWorkMs = (android.os.SystemClock.elapsedRealtime() - sampleStartedAtMs).coerceAtLeast(0L)
            record(context,
                "PERF_SAMPLE screenPhase=${screenPhase ?: currentScreenPhase} videoId=$videoId playerState=$playerState sampleNumber=$sampleNumber sampleWorkMs=$sampleWorkMs appCpuPercentOneCore=${cpuPercent?.let { "%.1f".format(java.util.Locale.US, it) } ?: "warming-up"} " +
                "deviceCpuPercent=${deviceCpuPercent?.let { "%.1f".format(java.util.Locale.US, it) } ?: "warming-up"} cpu0FreqMhz=${readCpuFrequencyMhz()} " +
                "pssMb=$pssMb heapUsedMb=${(runtime.totalMemory() - runtime.freeMemory()) / 1048576L} heapMaxMb=${runtime.maxMemory() / 1048576L} " +
                "deviceAvailMb=${memory.availMem / 1048576L} deviceLowMemory=${memory.lowMemory} thermal=$thermal processors=${runtime.availableProcessors()} appThreadCount=$appThreadCount gc={${gcStats.take(500)}} busyThreads={$busyThreads} ${playerViewSnapshot()} network={${readNetworkSnapshot(context)}}"
            )
        }.onFailure { record(context, "PERF_SAMPLE failed=${it.javaClass.simpleName}") }
    }

    // Keep measured Compose bounds separate so frequent player events cannot
    // evict the layout evidence needed to diagnose Movie Details overlap.
    fun recordLayout(context: android.content.Context, message: String) {
        runCatching {
            val file = File(context.filesDir, LAYOUT_FILE_NAME)
            synchronized(this) {
                if (file.exists() && file.length() > 12000L) {
                    file.writeText(file.readText().takeLast(8000))
                }
                file.appendText("${System.currentTimeMillis()} ${message.take(700)}\n")
            }
        }
    }

    fun read(context: android.content.Context): String {
        // Keep the evidence needed for this investigation at the front of the
        // upload. The server issue body is bounded, so low-priority layout and
        // catalogue history must never crowd out Account Active or player events.
        fun tailFile(name: String, limit: Int): String = runCatching {
            val file = File(context.filesDir, name)
            if (!file.exists()) return@runCatching ""
            val content = file.readText()
            val clipped = content.length > limit
            (if (clipped) "[older content omitted; fileChars=${content.length}; includedLast=${limit}]\n" else "") +
                content.takeLast(limit)
        }.getOrDefault("")
        val accountActiveHtml = tailFile("account-active-html-diagnostics.txt", 11000)
        val accountSession = tailFile("account-session-diagnostics.txt", 12000)
        val events = tailFile(FILE_NAME, 18000)
        val layout = tailFile(LAYOUT_FILE_NAME, 5000)
        val homeMarkers = runCatching {
            context.getSharedPreferences("catalogueSearchCache", android.content.Context.MODE_PRIVATE)
                .getString("home-search-marker-diagnostics-v1", "").orEmpty().takeLast(2500)
        }.getOrDefault("")
        val codecCapabilities = runCatching { TrailerCodecDiagnostics.read(context) }
            .getOrDefault("Decoder capability inspection failed.")
        val startup = runCatching { StartupDiagnostics.read(context).takeLast(3500) }
            .getOrDefault("Startup/lifecycle diagnostics are currently unavailable.")
        return buildString {
            append("EINTHUSANTV DIAGNOSTIC BUNDLE v2\n")
            append("\n")
            append(codecCapabilities)
            append("\n")
            append("Priority order: Account Active HTML/session, trailer/player and CPU workload, layout, startup, Home markers.\n")
            append("\nACCOUNT ACTIVE HTML STRUCTURE (sanitised)\n")
            append(accountActiveHtml.ifBlank { "No sanitised Active HTML captured yet. Open or refresh Account after installing this build." })
            append("\n\nACCOUNT SESSION / PARSER METADATA\n")
            append(accountSession.ifBlank { "No account session diagnostics recorded yet." })
            append("\n\nTRAILER PLAYER + CPU / MEMORY / THREAD EVENTS\n")
            append(events.ifBlank { "No trailer diagnostic events recorded yet." })
            append("\n\nMOVIE DETAILS LAYOUT MEASUREMENTS\n")
            append(layout.ifBlank { "No Movie Details layout measurements recorded yet." })
            append("\n\nSTARTUP / LIFECYCLE EVENTS\n")
            append(startup)
            append("\n\nHOME / CATALOGUE MARKER EVENTS\n")
            append(homeMarkers.ifBlank { "No Home marker events recorded yet." })
            append("\n\nEND OF DIAGNOSTIC BUNDLE")
        }
    }
}

private object PlayerLabRemoteKeys {
    @Volatile var activePlayer: androidx.media3.common.Player? = null
}

class MainActivity : ComponentActivity() {
    private val crashFile by lazy { File(filesDir, "startup-crash.txt") }

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (event.action == android.view.KeyEvent.ACTION_DOWN) {
            val activePlayer = PlayerLabRemoteKeys.activePlayer
            if (activePlayer != null) {
                when (event.keyCode) {
                    android.view.KeyEvent.KEYCODE_MEDIA_PLAY -> { activePlayer.play(); return true }
                    android.view.KeyEvent.KEYCODE_MEDIA_PAUSE -> { activePlayer.pause(); return true }
                    android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                    android.view.KeyEvent.KEYCODE_HEADSETHOOK -> {
                        if (activePlayer.isPlaying) activePlayer.pause() else activePlayer.play()
                        return true
                    }
                    android.view.KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                        val target = activePlayer.currentPosition + 10_000L
                        val duration = activePlayer.duration
                        activePlayer.seekTo(if (duration > 0L) target.coerceAtMost(duration) else target)
                        return true
                    }
                    android.view.KeyEvent.KEYCODE_MEDIA_REWIND -> {
                        activePlayer.seekTo((activePlayer.currentPosition - 10_000L).coerceAtLeast(0L))
                        return true
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onResume() {
        super.onResume()
        StartupDiagnostics.record(this, "MainActivity onResume")
        if (!crashFile.exists()) resumePendingApkInstall(this)
    }

    override fun onDestroy() {
        StartupDiagnostics.endLaunch(this)
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        StartupDiagnostics.record(this, "MainActivity onCreate device=${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} sdk=${android.os.Build.VERSION.SDK_INT}")
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val details = StringWriter().also { writer ->
                    error.printStackTrace(PrintWriter(writer))
                }.toString()
                crashFile.writeText("EinthusanTV startup diagnostic\\nThread: ${thread.name}\\n\\n${details.take(24000)}")
            }
            previousHandler?.uncaughtException(thread, error)
        }

        if (crashFile.exists()) {
            val report = runCatching { crashFile.readText().take(24000) }.getOrDefault("A previous startup error was recorded, but the report could not be read.")
            setContent { StartupDiagnosticScreen(report, onClear = { crashFile.delete(); recreate() }) }
        } else {
            setContent { EinthusanTvApp() }
        }
    }
}

@Composable
private fun StartupDiagnosticScreen(report: String, onClear: () -> Unit) {
    val scope = rememberCoroutineScope()
    val reportScrollState = rememberScrollState()
    var submissionMessage by remember { mutableStateOf<String?>(null) }
    var showUploadConfirmation by remember { mutableStateOf(false) }
    var uploadInProgress by remember { mutableStateOf(false) }
    var topFocused by remember { mutableStateOf(false) }
    var downFocused by remember { mutableStateOf(false) }
    val headline = report.lineSequence().firstOrNull {
        it.contains("FATAL EXCEPTION", true) || it.contains("Caused by:", true) ||
            it.contains("Exception", true) || it.contains("Error:", true)
    }?.trim()?.take(240) ?: "The app stopped unexpectedly. Full diagnostic details are below."

    if (showUploadConfirmation) {
        AlertDialog(
            onDismissRequest = { if (!uploadInProgress) showUploadConfirmation = false },
            title = { Text("Submit crash report?") },
            text = {
                Text(
                    "Please review the full diagnostic shown on this screen before continuing. " +
                        "If you submit, the app version, device model, Android version and diagnostic text " +
                        "will be sent securely to EinthusanTV support and added to a GitHub issue. " +
                        "Only continue if you are happy to share these details."
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !uploadInProgress,
                    onClick = {
                        showUploadConfirmation = false
                        uploadInProgress = true
                        submissionMessage = "Submitting your reviewed crash report…"
                        scope.launch {
                            try {
                                val result = withContext(Dispatchers.IO) {
                                    CrashReportClient.submit(
                                        endpoint = BuildConfig.CRASH_REPORT_URL,
                                        version = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                                        deviceModel = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}",
                                        androidVersion = "${android.os.Build.VERSION.RELEASE} (SDK ${android.os.Build.VERSION.SDK_INT})",
                                        diagnostic = report
                                    )
                                }
                                submissionMessage = if (result.issueUrl.startsWith("https://github.com/")) {
                                    "Report submitted successfully as GitHub issue #${result.issueNumber}. You can review it in GitHub."
                                } else {
                                    "Report submitted successfully (issue #${result.issueNumber})."
                                }
                            } catch (error: Exception) {
                                submissionMessage = "Could not submit the report: ${error.message ?: "Please try again later."} Your local report is still saved."
                            } finally {
                                uploadInProgress = false
                            }
                        }
                    }
                ) { Text("Submit report") }
            },
            dismissButton = {
                TextButton(enabled = !uploadInProgress, onClick = { showUploadConfirmation = false }) { Text("Cancel") }
            }
        )
    }

    MaterialTheme {
        Surface(Modifier.fillMaxSize(), color = Background) {
            Column(
                Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("EinthusanTV crash report", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text("Review the details below. Nothing is sent until you choose an option and confirm submission.", color = TextMuted, fontSize = 13.sp, lineHeight = 18.sp)
                Text("CRASH SUMMARY", color = Color(0xFFFF6972), fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
                Text(headline, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, lineHeight = 19.sp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        enabled = BuildConfig.CRASH_REPORT_URL.startsWith("https://") && !uploadInProgress,
                        onClick = { showUploadConfirmation = true },
                        modifier = Modifier.weight(1f).height(38.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                    ) {
                        Text(if (uploadInProgress) "Submitting…" else "Submit crash report online", fontWeight = FontWeight.Bold, fontSize = 10.sp, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onClear,
                        modifier = Modifier.weight(1f).height(38.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                    ) {
                        Text("Clear report and retry", fontWeight = FontWeight.Bold, fontSize = 10.sp, maxLines = 1)
                    }
                }
                if (!BuildConfig.CRASH_REPORT_URL.startsWith("https://")) {
                    Text("Online submission is unavailable in this build.", color = TextMuted, fontSize = 11.sp)
                }
                submissionMessage?.let { Text(it, color = Color(0xFFB8D7FF), fontSize = 12.sp, lineHeight = 16.sp) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("FULL DIAGNOSTIC", color = Color(0xFFFF6972), fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            enabled = reportScrollState.value > 0,
                            onClick = { scope.launch { reportScrollState.animateScrollTo(0) } },
                            modifier = Modifier.height(40.dp).onFocusChanged { topFocused = it.isFocused },
                            border = androidx.compose.foundation.BorderStroke(if (topFocused) 2.dp else 1.dp, if (topFocused) Color.White else Color(0xFF9D70FF)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                        ) { Text("↑ Top", fontWeight = FontWeight.Bold) }
                        OutlinedButton(
                            enabled = reportScrollState.value < reportScrollState.maxValue,
                            onClick = { scope.launch { reportScrollState.animateScrollTo((reportScrollState.value + 420).coerceAtMost(reportScrollState.maxValue)) } },
                            modifier = Modifier.height(40.dp).onFocusChanged { downFocused = it.isFocused },
                            border = androidx.compose.foundation.BorderStroke(if (downFocused) 2.dp else 1.dp, if (downFocused) Color.White else Color(0xFF9D70FF)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                        ) { Text("More ↓", fontWeight = FontWeight.Bold) }
                    }
                }
                Box(
                    Modifier.weight(1f).fillMaxWidth()
                        .background(Color(0xFF101018), RoundedCornerShape(12.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
                        .clip(RoundedCornerShape(12.dp))
                ) {
                    Text(report, Modifier.fillMaxWidth().verticalScroll(reportScrollState).padding(14.dp), color = Color(0xFFECEAF4), fontSize = 12.sp, lineHeight = 17.sp)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EinthusanTvApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accountRepository = remember { EinthusanAccountRepository(context.applicationContext) }
    val catalogueSearchCache = remember { CatalogSearchCache(context.applicationContext) }
    // Separate disk-backed audit index used only for Cast landing-page previews.
    val castSnapshotStore = remember { GitHubCatalogueStore(context.applicationContext) }
    val artworkRepository = remember {
        EinthusanCatalogRepository(
            baseUrl = tv.einthusan.app.BuildConfig.EINTHUSAN_CATALOG_BASE_URL,
            artworkServiceBaseUrl = tv.einthusan.app.BuildConfig.ARTWORK_SERVICE_BASE_URL,
            searchCache = catalogueSearchCache,
            // Audit snapshot loading is intentionally disabled for the older Fire TV startup test.
            approvedCatalogueProvider = { null }
        )
    }
    var showSignOutConfirmation by remember { mutableStateOf(false) }
    var accountState by remember { mutableStateOf<AccountState>(AccountState.SignedOut) }
    var guestMode by remember {
        mutableStateOf(context.getSharedPreferences("user_preferences", android.content.Context.MODE_PRIVATE).getBoolean("guest_mode", false))
    }
    val languages = listOf("All", "Tamil", "Telugu", "Hindi", "Malayalam", "Kannada", "Bengali", "Punjabi", "Marathi")
    val genres = listOf("All", "Action", "Drama", "Comedy", "Romance", "Thriller", "Family", "Adventure")
    var catalogueMovies by remember { mutableStateOf(restoreHomeCatalogueCache(context)) }
    var auditSnapshotReady by remember { mutableStateOf(false) }
    var auditSnapshotRevision by remember { mutableIntStateOf(0) }
    var auditEnrichedMovies by remember { mutableStateOf(emptyMap<String, CatalogMovie>()) }
    var auditReleaseDates by remember { mutableStateOf(emptyMap<String, String>()) }
    // Search results are fetched independently; they do not depend on Home's shelf snapshot.
    var remoteSearchMovies by remember { mutableStateOf(emptyList<CatalogMovie>()) }
    var remoteSearchTotalPages by remember { mutableIntStateOf(1) }
    var remoteSearchTotalResults by remember { mutableIntStateOf(0) }
    var discoveryActors by remember { mutableStateOf(emptyList<DiscoveryPerson>()) }
    var discoveryDirectors by remember { mutableStateOf(emptyList<DiscoveryPerson>()) }
    var discoveryLoading by remember { mutableStateOf(false) }
    var language by remember { mutableStateOf(context.getSharedPreferences("user_preferences", android.content.Context.MODE_PRIVATE).getString("catalogue_language", "All") ?: "All") }
    var einthusanBrowseData by remember(language) { mutableStateOf<EinthusanBrowseData?>(null) }
    var browseOptionsLoading by remember { mutableStateOf(false) }
    var websiteBrowseQuery by remember { mutableStateOf<String?>(null) }
    var castBrowseRole by remember { mutableStateOf("Actors") }
    var castDefaultMovies by remember { mutableStateOf(emptyList<CatalogMovie>()) }
    // Shared local catalogue previews are provisional only; live Einthusan results remain authoritative.
    var sharedLocalPreviewMovies by remember { mutableStateOf(emptyList<CatalogMovie>()) }
    var professionalLandingPreviewMovies by remember { mutableStateOf(emptyList<CatalogMovie>()) }
    var searchLoading by remember { mutableStateOf(false) }
    var lastSearchCriteria by remember { mutableStateOf<String?>(null) }
    var searchStatus by remember { mutableStateOf("Enter a title or browse the catalogue.") }
    var catalogStatus by remember { mutableStateOf(if (catalogueMovies.isNotEmpty()) "Showing saved catalogue while refreshing…" else "Loading the latest Einthusan catalogue…") }
    var page by remember { mutableStateOf("HOME") }
    LaunchedEffect(page) { TrailerDiagnostics.setScreenPhase(context, page) }
    // Restore the verified feature for the current language and 24-hour rotation slot.
    // A cached landscape still is shown immediately while the next catalogue loads.
    var featuredMovieSelection by remember(language) {
        mutableStateOf(runCatching {
            val cached = JSONObject(context.getSharedPreferences("user_preferences", android.content.Context.MODE_PRIVATE)
                .getString("verified_feature_cache", "{}") ?: "{}")
            val savedAt = cached.optLong("savedAt", 0L)
            val rotationSlot = System.currentTimeMillis() / (24L * 60L * 60L * 1000L)
            val cachedRotationSlot = cached.optLong("rotationSlot", savedAt / (24L * 60L * 60L * 1000L))
            val movieLanguage = cached.optString("movieLanguage")
            val backdrop = cached.optString("backdropUrl").takeIf { it.startsWith("https://") || it.startsWith("http://") }
            if (cached.optString("language") != language ||
                cachedRotationSlot != rotationSlot ||
                System.currentTimeMillis() - savedAt > 24L * 60L * 60L * 1000L ||
                backdrop == null
            ) return@runCatching null
            val movie = CatalogMovie(
                title = cached.optString("title"),
                language = movieLanguage,
                year = cached.optString("year"),
                genre = cached.optString("genre", "Cinema"),
                leadActor = cached.optString("leadActor"),
                director = cached.optString("director"),
                description = cached.optString("description"),
                id = cached.optString("id"),
                einthusanId = cached.optString("einthusanId").takeIf { it.isNotBlank() },
                posterUrl = cached.optString("posterUrl").takeIf { it.startsWith("https://") || it.startsWith("http://") },
                backgroundUrl = backdrop,
                rating = cached.optDouble("rating").takeIf { !it.isNaN() && it > 0.0 },
                cast = (cached.optJSONArray("cast")?.let { array -> (0 until array.length()).map { array.optString(it) } } ?: emptyList()),
                trailerId = cached.optString("trailerId").takeIf { it.isNotBlank() },
                languageVerified = true
            )
            if (movie.id.isBlank() || movie.title.isBlank() || movie.language.isBlank()) null else movie to backdrop
        }.getOrNull())
    }
    var genre by remember { mutableStateOf("All") }
    var year by remember { mutableStateOf("All") }
    var query by remember { mutableStateOf("") }
    var actor by remember { mutableStateOf("") }
    var director by remember { mutableStateOf("") }
    var alphabetical by remember { mutableStateOf(false) }
    var selectedMovie by remember { mutableStateOf<CatalogMovie?>(null) }
    var playerLoadingArtwork by remember { mutableStateOf<Map<String, Pair<String?, String?>>>(emptyMap()) }
    // Experimental Home shelf: only selections from this shelf use the cinematic reveal.
    var cinematicPreviewActive by remember { mutableStateOf(false) }
    var selectedPlaybackQuality by remember { mutableStateOf(PlaybackRequest.Quality.HD) }
    // UHD availability is cached per Einthusan ID + language. Unknown entries remain
    // eligible for a background scan or an on-demand check when their details are opened.
    val uhdAvailability = remember {
        val prefs = context.getSharedPreferences("user_preferences", android.content.Context.MODE_PRIVATE)
        val stored = runCatching { JSONObject(prefs.getString("uhd_availability", "{}") ?: "{}") }.getOrNull()
        val now = System.currentTimeMillis()
        buildMap {
            stored?.keys()?.forEach { key ->
                val item = stored.optJSONObject(key) ?: return@forEach
                val checkedAt = item.optLong("checkedAt", 0L)
                // Version 2 stores only confirmed UHD stream results. Discard the
                // earlier cache, which could incorrectly treat generic Unavailable
                // responses as proof that UHD existed.
                // Keep confirmed results indefinitely. HD-only entries are still
                // rechecked by the startup/language scan; confirmed UHD stays fast.
                if (item.optInt("schema", 0) == 3 && checkedAt > 0L &&
                    now - checkedAt in 0L..STREAM_AVAILABILITY_CACHE_TTL_MS
                ) {
                    put(key, item.optBoolean("available"))
                }
            }
        }.toMutableMap()
    }
    val uhdAvailabilityState = remember {
        androidx.compose.runtime.mutableStateMapOf<String, Boolean>().apply { putAll(uhdAvailability) }
    }
    val fourKAvailabilityState = remember {
        val prefs = context.getSharedPreferences("user_preferences", android.content.Context.MODE_PRIVATE)
        val stored = runCatching { JSONObject(prefs.getString("fourk_availability", "{}") ?: "{}") }.getOrNull()
        androidx.compose.runtime.mutableStateMapOf<String, Boolean>().apply {
            stored?.keys()?.forEach { key ->
                val item = stored.optJSONObject(key) ?: return@forEach
                val checkedAt = item.optLong("checkedAt", 0L)
                if (item.optInt("schema", 0) == 2 && checkedAt > 0L &&
                    System.currentTimeMillis() - checkedAt in 0L..STREAM_AVAILABILITY_CACHE_TTL_MS
                ) put(key, item.optBoolean("available"))
            }
        }
    }
    fun saveFourKAvailability(key: String, available: Boolean) {
        fourKAvailabilityState[key] = available
        val json = JSONObject()
        fourKAvailabilityState.forEach { (entryKey, value) ->
            json.put(entryKey, JSONObject().put("schema", 2).put("available", value).put("checkedAt", System.currentTimeMillis()))
        }
        context.getSharedPreferences("user_preferences", android.content.Context.MODE_PRIVATE)
            .edit().putString("fourk_availability", json.toString()).apply()
    }
    fun persistUhdAvailability() {
        val json = JSONObject()
        uhdAvailabilityState.forEach { (entryKey, value) ->
            json.put(entryKey, JSONObject().put("schema", 3).put("available", value).put("checkedAt", System.currentTimeMillis()))
        }
        context.getSharedPreferences("user_preferences", android.content.Context.MODE_PRIVATE)
            .edit().putString("uhd_availability", json.toString()).apply()
    }
    fun saveUhdAvailability(key: String, available: Boolean) {
        uhdAvailabilityState[key] = available
        persistUhdAvailability()
    }
    fun pruneUhdAvailability(validKeys: Set<String>) {
        val removed = uhdAvailabilityState.keys.filter { it !in validKeys }
        if (removed.isNotEmpty()) {
            removed.forEach(uhdAvailabilityState::remove)
            persistUhdAvailability()
        }
    }

    val movieFocusRequesters = remember { mutableMapOf<String, FocusRequester>() }
    val movieShelfStates = remember { mutableMapOf<String, LazyListState>() }
    // Keep Search's lazy grid viewport alive while Movie Details temporarily replaces it.
    val searchGridStates = remember { mutableMapOf<String, androidx.compose.foundation.lazy.grid.LazyGridState>() }
    val recentEntryFocus = remember { FocusRequester() }
    val recommendationsEntryFocus = remember { FocusRequester() }
    val testShelfEntryFocus = remember { FocusRequester() }
    val comingSoonEntryFocus = remember { FocusRequester() }
    val regionalHitsEntryFocus = remember { FocusRequester() }
    val popularityEntryFocus = remember { FocusRequester() }
    val playerLabEntryFocus = remember { FocusRequester() }
    val languageFilterEntryFocus = remember { FocusRequester() }
    val genreFilterEntryFocus = remember { FocusRequester() }
    val exploreLanguageEntryFocus = remember { FocusRequester() }
    val exploreGenreEntryFocus = remember { FocusRequester() }
    val exploreYearEntryFocus = remember { FocusRequester() }
    val exploreMoviesEntryFocus = remember { FocusRequester() }
    val searchTitleFocus = remember { FocusRequester() }
    val searchActorFocus = remember { FocusRequester() }
    val searchDirectorFocus = remember { FocusRequester() }
    val searchGenreFocus = remember { FocusRequester() }
    val searchYearFocus = remember { FocusRequester() }
    val searchResultsFocus = remember { FocusRequester() }
    val myListEntryFocus = remember { FocusRequester() }
    var returnFocusKey by remember { mutableStateOf<String?>(null) }
    // Keep Search's sub-screen and pagination state above SearchPage so opening a
    // movie detail screen cannot dispose and reset the viewer's current search.
    var searchSelectedOption by remember { mutableStateOf<String?>(null) }
    var searchAlphabetPage by remember { mutableStateOf(0) }
    val searchPageSession = remember { SearchPageSession() }
    var detailReturnScrollPosition by remember { mutableIntStateOf(0) }
    var playerOpen by remember { mutableStateOf(false) }
    var playerLabOpen by remember { mutableStateOf(false) }
    var playerLabMovie by remember { mutableStateOf<CatalogMovie?>(null) }
    var playerLabLoading by remember { mutableStateOf(false) }
    var playerLabLoadProgress by remember { mutableFloatStateOf(0.08f) }
    var playerLabError by remember { mutableStateOf<String?>(null) }
    val appPreferences = remember { context.getSharedPreferences("user_preferences", android.content.Context.MODE_PRIVATE) }
    // Play the branded intro on every cold app launch. Do not persist completion across launches.
    var introVisible by remember { mutableStateOf(true) }
    val homePlayFocusRequester = remember { FocusRequester() }
    val continueWatchingEntryFocus = remember { FocusRequester() }
    var testPreviewMovie by remember { mutableStateOf<CatalogMovie?>(null) }
    var testShelfComposer by remember { mutableStateOf<String?>(null) }
    var testShelfMovies by remember { mutableStateOf(emptyList<CatalogMovie>()) }
    var comingSoonMovies by remember { mutableStateOf(emptyList<CatalogMovie>()) }
    var recentMovies by remember(language) {
        val startupLanguages = if (language.equals("All", ignoreCase = true)) {
            listOf("tamil", "telugu", "hindi", "malayalam", "kannada", "bengali", "punjabi", "marathi")
        } else {
            listOf(language.trim().lowercase(Locale.US))
        }
        mutableStateOf(startupLanguages.flatMap { restoreRecentShelf(context, it) }.distinctBy { it.id })
    }
    var recentShelfLoading by remember(language) { mutableStateOf(true) }
    var regionalHitMovies by remember { mutableStateOf(emptyList<CatalogMovie>()) }
    var popularityMovies by remember { mutableStateOf(emptyList<CatalogMovie>()) }
    var featuredHeroVisible by remember { mutableStateOf(true) }
    val homeContentScrollState = rememberScrollState()
    var featuredRevealJob by remember { mutableStateOf<Job?>(null) }
    val revealFeatured: (String) -> Unit = { source ->
        // Home navigation and the focused hero button can report the same transition.
        // Let the first reveal finish; don't cancel/restart the animation on the second event.
        if (featuredRevealJob?.isActive != true && homeContentScrollState.value > 0) {
            featuredRevealJob = scope.launch {
                delay(120)
                TrailerDiagnostics.record(context, "FOCUS reveal source=$source scrollBefore=${homeContentScrollState.value}")
                if (homeContentScrollState.value > 0) {
                    homeContentScrollState.animateScrollTo(0, animationSpec = tween(240))
                }
                TrailerDiagnostics.record(context, "FOCUS reveal complete source=$source scrollAfter=${homeContentScrollState.value}")
            }
        } else {
            TrailerDiagnostics.record(context, "FOCUS reveal skipped source=$source scroll=${homeContentScrollState.value} active=${featuredRevealJob?.isActive}")
        }
    }
    val homeNavFocus = remember { FocusRequester() }
    val moviesNavFocus = remember { FocusRequester() }
    val searchNavFocus = remember { FocusRequester() }
    val myListNavFocus = remember { FocusRequester() }
    val signInNavFocus = remember { FocusRequester() }
    val signInEmailFocus = remember { FocusRequester() }
    val settingsEntryFocus = remember { FocusRequester() }
    val signInPasswordFocus = remember { FocusRequester() }
    val signInSubmitFocus = remember { FocusRequester() }
    val detailsBackFocus = remember { FocusRequester() }
    val detailsPlayFocus = remember { FocusRequester() }
    val detailsSaveFocus = remember { FocusRequester() }
    var initialHomeFocusRequested by remember { mutableStateOf(false) }
    var homeContentLaidOut by remember { mutableStateOf(false) }
    var favourites by remember {
        mutableStateOf(
            context.getSharedPreferences("user_preferences", android.content.Context.MODE_PRIVATE)
                .getStringSet("favourites", emptySet())?.toSet() ?: emptySet()
        )
    }
    // Keep a compact movie snapshot for every saved ID so Search/remote results remain
    // available to My List even when they are absent from the Home catalogue.
    var savedMovieSnapshots by remember {
        mutableStateOf(restoreSavedMovieSnapshots(context))
    }

    var watchProgress by remember {
        mutableStateOf(runCatching {
            val json = JSONArray(context.getSharedPreferences("user_preferences", android.content.Context.MODE_PRIVATE).getString("watch_progress", "[]"))
            (0 until json.length()).mapNotNull { index ->
                val item = json.optJSONObject(index) ?: return@mapNotNull null
                WatchProgress(
                    movieId = item.optString("movieId"),
                    positionMs = item.optLong("positionMs"),
                    durationMs = item.optLong("durationMs"),
                    updatedAt = item.optLong("updatedAt"),
                    playbackQuality = item.optString("playbackQuality", PlaybackRequest.Quality.HD.name)
                        .takeIf { it in listOf("AUTO", "SD", "HD", "UHD", "FOUR_K") }
                        ?: PlaybackRequest.Quality.HD.name,
                    movieSnapshot = item.optJSONObject("movie")?.let { saved ->
                        val castArray = saved.optJSONArray("cast")
                        CatalogMovie(
                            title = saved.optString("title"),
                            language = saved.optString("language"),
                            year = saved.optString("year", "—"),
                            genre = saved.optString("genre", "Cinema"),
                            leadActor = saved.optString("leadActor"),
                            director = saved.optString("director"),
                            description = saved.optString("description"),
                            id = saved.optString("id", item.optString("movieId")),
                            einthusanId = saved.optString("einthusanId").takeIf { it.isNotBlank() },
                            posterUrl = saved.optString("posterUrl").takeIf { it.startsWith("https://") || it.startsWith("http://") },
                            backgroundUrl = saved.optString("backgroundUrl").takeIf { it.startsWith("https://") || it.startsWith("http://") },
                            rating = saved.optDouble("rating").takeIf { it > 0.0 },
                            cast = castArray?.let { array -> (0 until array.length()).map { array.optString(it) } } ?: emptyList(),
                            trailerId = saved.optString("trailerId").takeIf { it.isNotBlank() },
                            languageVerified = saved.optBoolean("languageVerified"),
                            qualityLabel = saved.optString("qualityLabel").takeIf { it.isNotBlank() },
                            isDubbed = saved.optBoolean("isDubbed", false),
                            hasSubtitles = saved.optBoolean("hasSubtitles", false)
                        ).takeIf { it.title.isNotBlank() }
                    }
                ).takeIf { it.movieId.isNotBlank() && it.positionMs > 0L && it.durationMs > 0L && it.fraction < 0.97f }
            }.sortedByDescending { it.updatedAt }
        }.getOrDefault(emptyList()))
    }


    LaunchedEffect(catalogueMovies, language) {
        if (catalogueMovies.isEmpty()) return@LaunchedEffect

        val rotationIntervalMs = 24L * 60L * 60L * 1000L
        while (true) {
            val now = System.currentTimeMillis()
            val rotationSlot = now / rotationIntervalMs
            val cached = runCatching {
                JSONObject(context.getSharedPreferences("user_preferences", android.content.Context.MODE_PRIVATE)
                    .getString("verified_feature_cache", "{}") ?: "{}")
            }.getOrNull()
            val cachedSlot = cached?.let { it.optLong("rotationSlot", it.optLong("savedAt", 0L) / rotationIntervalMs) }
            val cachedLanguage = cached?.optString("language")
            val alreadySelectedForSlot = cachedSlot == rotationSlot && cachedLanguage == language

            if (!alreadySelectedForSlot) {
                // Follow the Home language filter. "All" can feature any language;
                // a specific selection only considers titles from that language.
                val languageCandidates = catalogueMovies.filter { movie ->
                    language == "All" || movie.language.equals(language, ignoreCase = true)
                }.take(12)

                if (languageCandidates.isNotEmpty()) {
                    // Rotate the starting point once per day, preserving the feed's
                    // ordering while giving each of its first 12 titles a turn.
                    val startIndex = (rotationSlot % languageCandidates.size).toInt()
                    val candidates = languageCandidates.drop(startIndex) + languageCandidates.take(startIndex)
                    val selected = withTimeoutOrNull(75_000L) {
                        for (batch in candidates.chunked(3)) {
                            val results = coroutineScope {
                                batch.map { movie ->
                                    async {
                                        movie to artworkRepository.lookupVerifiedLanguageBackdrop(
                                            movie.id, movie.title, movie.year, movie.language
                                        )?.second
                                    }
                                }.awaitAll()
                            }
                            val match = results.firstNotNullOfOrNull { (movie, backdrop) ->
                                backdrop?.let { movie to it }
                            }
                            if (match != null) return@withTimeoutOrNull match
                        }
                        null
                    }

                    if (selected != null) {
                        featuredMovieSelection = selected
                        val (movie, backdrop) = selected
                        val savedAt = System.currentTimeMillis()
                        val cacheEntry = JSONObject()
                            .put("language", language)
                            .put("movieLanguage", movie.language)
                            .put("rotationSlot", rotationSlot)
                            .put("id", movie.id)
                            .put("title", movie.title)
                            .put("year", movie.year)
                            .put("genre", movie.genre)
                            .put("leadActor", movie.leadActor)
                            .put("director", movie.director)
                            .put("description", movie.description)
                            .put("einthusanId", movie.einthusanId ?: "")
                            .put("posterUrl", movie.posterUrl ?: "")
                            .put("backdropUrl", backdrop)
                            .put("rating", movie.rating ?: 0.0)
                            .put("cast", JSONArray(movie.cast))
                            .put("trailerId", movie.trailerId ?: "")
                            .put("savedAt", savedAt)
                        context.getSharedPreferences("user_preferences", android.content.Context.MODE_PRIVATE)
                            .edit().putString("verified_feature_cache", cacheEntry.toString()).apply()
                    }
                }
            }

            // Keep the feature stable during the day; rotate at the next 24-hour slot.
            val nextRotation = (rotationSlot + 1L) * rotationIntervalMs
            delay((nextRotation - System.currentTimeMillis()).coerceAtLeast(1_000L))
        }
    }

    LaunchedEffect(Unit) {
        // Restore the saved profile without contacting Einthusan. Account activity
        // should not be refreshed simply because the user opened the app or Account tab.
        accountState = BackgroundTaskMonitor.track(context, "account", "startup_cached_account_restore") { accountRepository.cachedState() }
        if (accountState is AccountState.SignedIn) {
            guestMode = false
            appPreferences.edit().putBoolean("guest_mode", false).apply()
        } else {
            guestMode = appPreferences.getBoolean("guest_mode", false)
        }

        suspend fun refreshCatalogue() {
            // The Home catalogue is restored from disk before this effect runs. Revalidate
            // it at most every six hours across app launches, rather than every launch.
            val refreshPreferences = context.getSharedPreferences("home_catalogue_refresh", android.content.Context.MODE_PRIVATE)
            val now = System.currentTimeMillis()
            val lastSuccessfulRefresh = refreshPreferences.getLong("last_successful_refresh", 0L)
            if (catalogueMovies.isNotEmpty() && lastSuccessfulRefresh > 0L &&
                now >= lastSuccessfulRefresh && now - lastSuccessfulRefresh < HOME_CATALOGUE_REFRESH_INTERVAL_MS
            ) {
                StartupDiagnostics.record(
                    context,
                    "Home catalogue refresh skipped reason=cache_fresh ageMs=${now - lastSuccessfulRefresh}"
                )
                return
            }

            // This effect owns the only Home refresh loop, so refresh attempts cannot overlap.
            // Retry short-lived upstream failures, retaining the last-known-good catalogue.
            StartupDiagnostics.record(context, "Home catalogue refresh started reason=${if (catalogueMovies.isEmpty()) "no_cache" else "cache_stale"}")
            repeat(3) { attempt ->
                val attemptStartedAt = android.os.SystemClock.elapsedRealtime()
                StartupDiagnostics.record(context, "Home catalogue attempt ${attempt + 1} started")
                when (val result = artworkRepository.loadHome()) {
                    is CatalogResult.Success -> {
                        val freshMovies = result.snapshot.sections.flatMap { it.movies }.map { movie ->
                            val known = catalogueMovies.firstOrNull { it.id == movie.id }
                            CatalogMovie(
                                title = movie.title, language = movie.language,
                                year = movie.year?.toString() ?: known?.year?.takeIf { it != "—" } ?: "—",
                                genre = movie.genres.firstOrNull() ?: "Cinema", leadActor = movie.cast.firstOrNull() ?: "",
                                director = movie.director.orEmpty(), description = movie.synopsis.orEmpty(), id = movie.id,
                                einthusanId = movie.einthusanId,
                                posterUrl = movie.posterUrl, backgroundUrl = movie.backgroundUrl, rating = movie.rating, cast = movie.cast,
                                trailerId = movie.trailerId ?: known?.trailerId, languageVerified = movie.languageVerified,
                                qualityLabel = movie.qualityLabel ?: known?.qualityLabel,
                                mustWatch = known?.mustWatch ?: false,
                                isDubbed = movie.isDubbed || known?.isDubbed == true,
                                hasSubtitles = movie.hasSubtitles || known?.hasSubtitles == true
                            )
                        }
                        if (freshMovies.size >= 20) {
                            // This is an authoritative snapshot: add new titles, update
                            // existing metadata, and remove titles no longer listed.
                            catalogueMovies = freshMovies
                            persistHomeCatalogueCache(context, freshMovies)
                            refreshPreferences.edit().putLong("last_successful_refresh", System.currentTimeMillis()).apply()
                            catalogStatus = "${freshMovies.size} movies loaded"
                            StartupDiagnostics.record(context, "Home catalogue success movies=${freshMovies.size} attemptMs=${android.os.SystemClock.elapsedRealtime() - attemptStartedAt}")
                            return
                        }
                        if (catalogueMovies.isEmpty()) {
                            catalogStatus = "The catalogue is still loading. Retrying…"
                        }
                    }
                    is CatalogResult.Failure -> {
                        StartupDiagnostics.record(context, "Home catalogue failure attempt=${attempt + 1} attemptMs=${android.os.SystemClock.elapsedRealtime() - attemptStartedAt} message=${result.message.take(220)}")
                        if (catalogueMovies.isEmpty()) catalogStatus = result.message
                    }
                }
                if (attempt < 2) delay(2500L * (attempt + 1))
            }
        }

        refreshCatalogue()
        // Revalidate on a six-hour cadence. The persisted success timestamp also
        // prevents an immediate repeat after process death or a device restart.
        while (true) {
            delay(HOME_CATALOGUE_REFRESH_INTERVAL_MS)
            refreshCatalogue()
        }
    }

    // Check the audit manifest at most once every 24 hours; download only when it changed.
    LaunchedEffect(Unit) {
        val refreshResult = withContext(Dispatchers.IO) { castSnapshotStore.refreshIfNeededDaily() }
        val mostWatchedCount = withContext(Dispatchers.IO) { castSnapshotStore.mostWatchedRecordCount() }
        StartupDiagnostics.record(
            context,
            "Audit snapshot refresh source=${refreshResult.source} version=${refreshResult.version} records=${refreshResult.recordCount} mostWatched=$mostWatchedCount message=${refreshResult.message.orEmpty().take(180)}"
        )
        auditSnapshotReady = true
    }

    // Enrich only the movies already in memory (Home + saved snapshots) from SQLite.
    // This is a local indexed read: no per-film website requests are introduced.
    LaunchedEffect(auditSnapshotReady, auditSnapshotRevision, catalogueMovies, savedMovieSnapshots, remoteSearchMovies) {
        if (auditSnapshotReady) {
            // Include live Year/Alphabet/Popularity/etc. results in the same batched
            // language+Einthusan-ID audit lookup. Those results are separate from Home.
            val candidates = (catalogueMovies + savedMovieSnapshots + remoteSearchMovies).distinctBy { it.id }
            val rows = withContext(Dispatchers.IO) {
                castSnapshotStore.findByMovieIds(candidates.map { movie ->
                    (movie.einthusanId ?: movie.id.removePrefix("einthusan_")) to movie.language
                })
            }
            auditEnrichedMovies = candidates.associate { movie ->
                val movieId = movie.einthusanId ?: movie.id.removePrefix("einthusan_")
                val row = rows["${movie.language.lowercase()}|${movieId}"]
                movie.id to movie.enrichedFromAudit(row)
            }
            auditReleaseDates = candidates.mapNotNull { movie ->
                val movieId = movie.einthusanId ?: movie.id.removePrefix("einthusan_")
                val date = rows["${movie.language.lowercase()}|${movieId}"]?.getAsString("release_date")
                    ?.takeIf { it.isNotBlank() }
                date?.let { movie.id to it }
            }.toMap()
        } else {
            auditEnrichedMovies = emptyMap()
            auditReleaseDates = emptyMap()
        }
    }

    // The bottom Test Shelf uses only audited Most Watched records. Each selected
    // language has a persisted random set for the ISO week (Monday start).
    LaunchedEffect(auditSnapshotReady, language) {
        testShelfComposer = null
        testShelfMovies = emptyList()
        if (!auditSnapshotReady) return@LaunchedEffect
        val selectedLanguage = language.trim().ifBlank { "All" }
        while (true) {
            val weekStart = mostWatchedWeekStart()
            val cached = restoreMostWatchedShelf(context, selectedLanguage, weekStart)
                .filterNot { it.isDubbed }
            if (cached.isNotEmpty()) {
                testShelfMovies = cached
                StartupDiagnostics.record(context, "MostWatched shelf restored language=$selectedLanguage week=$weekStart nonDubbedCount=${cached.size}")
            } else {
                val auditedRows = withContext(Dispatchers.IO) {
                    castSnapshotStore.findMostWatched(selectedLanguage.takeIf { !it.equals("All", true) })
                }
                val candidates = auditedRows.mapNotNull { record ->
                    if (record.getAsInteger("is_dubbed") == 1) return@mapNotNull null
                    val movieId = record.getAsString("movie_id")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    val title = record.getAsString("title")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    val movieLanguage = record.getAsString("language")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    val poster = record.getAsString("poster_url")?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
                    val genreRatings = runCatching {
                        val json = JSONObject(record.getAsString("genre_ratings_json") ?: "{}")
                        buildMap {
                            val keys = json.keys()
                            while (keys.hasNext()) { val key = keys.next(); val score = json.optDouble(key, Double.NaN); if (score.isFinite()) put(key, score) }
                        }
                    }.getOrDefault(emptyMap())
                    CatalogMovie(title, movieLanguage, record.getAsString("year")?.takeIf { it.isNotBlank() } ?: "—",
                        genreRatings.maxByOrNull { it.value }?.key ?: "Cinema", "", "", record.getAsString("synopsis").orEmpty(),
                        id = "einthusan_$movieId", einthusanId = movieId, posterUrl = poster, backgroundUrl = poster,
                        languageVerified = true, qualityLabel = record.getAsString("quality_label"),
                        mustWatch = record.getAsInteger("must_watch") == 1, isDubbed = record.getAsInteger("is_dubbed") == 1,
                        hasSubtitles = record.getAsInteger("has_subtitles") == 1, genreRatings = genreRatings,
                        ratingCount = record.getAsInteger("rating_count") ?: 0, trailerId = record.getAsString("trailer_url"))
                }.distinctBy { it.id }
                val selected = candidates.shuffled().take(15)
                if (selected.isNotEmpty()) {
                    persistMostWatchedShelf(context, selectedLanguage, weekStart, selected)
                    testShelfMovies = selected
                } else testShelfMovies = emptyList()
                StartupDiagnostics.record(context, "MostWatched shelf generated language=$selectedLanguage week=$weekStart candidates=${candidates.size} selected=${selected.size}")
            }
            // Schedule the next weekly refresh without java.time, which is absent on Fire OS 7 / API 25.
            val nextMondayCalendar = java.util.Calendar.getInstance()
            val daysUntilNextMonday = (java.util.Calendar.MONDAY -
                nextMondayCalendar.get(java.util.Calendar.DAY_OF_WEEK) + 7) % 7
            nextMondayCalendar.add(
                java.util.Calendar.DAY_OF_MONTH,
                if (daysUntilNextMonday == 0) 7 else daysUntilNextMonday
            )
            delay((nextMondayCalendar.timeInMillis - System.currentTimeMillis()).coerceAtLeast(60_000L))
        }
    }

    // Cast and Year metadata are loaded from Einthusan's current language browse page.
    // This is independent of the Alphabet search path and refreshes on entry/language change.
    LaunchedEffect(page, searchSelectedOption, language) {
        if (page == "MOVIES" && (searchSelectedOption == "Cast" || searchSelectedOption == "Year" || searchSelectedOption == "Popularity" || searchSelectedOption == "Director" || searchSelectedOption == "Composer")) {
            browseOptionsLoading = true
            runCatching {
                artworkRepository.loadBrowseOptions(language.takeIf { it != "All" }?.lowercase() ?: "tamil")
            }.onSuccess { einthusanBrowseData = it }
                .onFailure { searchStatus = "Could not refresh Einthusan browse options: ${it.message ?: "network error"}" }
            browseOptionsLoading = false
        }
    }

    // Cast landing previews come from the locally indexed audit snapshot whenever
    // it contains a Lead/Supporting credit. Only missing people use the existing live
    // filmography request as a fallback. Selecting a person still uses the full live search.
    LaunchedEffect(page, searchSelectedOption, castBrowseRole, einthusanBrowseData, language) {
        if (page != "MOVIES" || searchSelectedOption != "Cast") {
            castDefaultMovies = emptyList()
            return@LaunchedEffect
        }
        while (!auditSnapshotReady) delay(100L)
        val people = if (castBrowseRole == "Actors") einthusanBrowseData?.actors.orEmpty() else einthusanBrowseData?.actresses.orEmpty()
        if (people.isEmpty()) {
            castDefaultMovies = emptyList()
            return@LaunchedEffect
        }
        val auditVersion = withContext(Dispatchers.IO) {
            castSnapshotStore.installedVersion().orEmpty()
        }
        val peopleSignature = people.joinToString("|") { it.name.trim().lowercase() }
        val previewCacheKey = "cast-landing-previews-v2|$castBrowseRole|$language"
        val savedPreviewCache = catalogueSearchCache.readTextLastKnown(previewCacheKey)
        if (!savedPreviewCache.isNullOrBlank()) {
            val cached = runCatching { JSONObject(savedPreviewCache) }.getOrNull()
            if (cached != null &&
                cached.optString("auditVersion") == auditVersion &&
                cached.optString("peopleSignature") == peopleSignature
            ) {
                val cachedRows = cached.optJSONArray("previews") ?: JSONArray()
                val cachedByPerson = (0 until cachedRows.length()).mapNotNull { index ->
                    cachedRows.optJSONObject(index)?.let { it.optString("personName").lowercase() to it }
                }.toMap()
                val restored = people.mapNotNull { person ->
                    val row = cachedByPerson[person.name.trim().lowercase()] ?: return@mapNotNull null
                    val movieId = row.optString("movieId").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    val poster = row.optString("posterUrl").takeIf { it.startsWith("http") }
                    CatalogMovie(
                        title = row.optString("title"),
                        language = row.optString("language", "Tamil"),
                        year = row.optString("year", "—"),
                        genre = "Cinema",
                        leadActor = person.name,
                        director = "",
                        description = "",
                        id = "einthusan_$movieId",
                        einthusanId = movieId,
                        posterUrl = poster,
                        backgroundUrl = poster,
                        cast = listOf(person.name),
                        languageVerified = true,
                        qualityLabel = row.optString("qualityLabel").takeIf { it.isNotBlank() },
                        isDubbed = row.optBoolean("isDubbed"),
                        hasSubtitles = row.optBoolean("hasSubtitles")
                    )
                }
                if (restored.isNotEmpty()) {
                    castDefaultMovies = restored
                    return@LaunchedEffect
                }
            }
        }

        castDefaultMovies = emptyList()
        val previews = mutableListOf<CatalogMovie>()
        val usedMovieIds = mutableSetOf<String>()
        val previewCacheRows = JSONArray()
        for (person in people) {
            val profileUrl = runCatching {
                java.net.URI("https://einthusan.tv/").resolve(person.href).toURL()
            }.getOrNull()
            val profileLanguage = profileUrl?.let {
                Uri.parse(it.toString()).getQueryParameter("lang")?.takeIf(String::isNotBlank)
            } ?: language.takeIf { it != "All" }?.lowercase()
            val snapshotLanguage = profileLanguage ?: "tamil"

            // Fetch each person's recent audited credits, then choose the newest
            // movie not already shown for an earlier actor/actress in this row.
            val snapshotMovies = runCatching {
                withContext(Dispatchers.IO) {
                    castSnapshotStore.findMoviesByProfessional(person.name, snapshotLanguage, 20)
                }
            }.getOrDefault(emptyList())
            val snapshotPreview = snapshotMovies.firstNotNullOfOrNull { record ->
                val movieId = record.getAsString("movie_id")?.takeIf { it.isNotBlank() }
                    ?: return@firstNotNullOfOrNull null
                if (movieId in usedMovieIds) return@firstNotNullOfOrNull null
                val poster = record.getAsString("poster_url")?.takeIf { it.startsWith("http") }
                CatalogMovie(
                    title = record.getAsString("title").orEmpty(),
                    language = record.getAsString("language") ?: snapshotLanguage,
                    year = record.getAsString("year") ?: "—",
                    genre = "Cinema",
                    leadActor = person.name,
                    director = "",
                    description = "",
                    id = "einthusan_$movieId",
                    einthusanId = movieId,
                    posterUrl = poster,
                    backgroundUrl = poster,
                    cast = listOf(person.name),
                    languageVerified = true,
                    qualityLabel = record.getAsString("quality_label"),
                    isDubbed = record.getAsInteger("is_dubbed") == 1,
                    hasSubtitles = record.getAsInteger("has_subtitles") == 1
                )
            }

            val preview = if (snapshotPreview != null) {
                snapshotPreview
            } else {
                // Preserve the live filmography fallback, but also skip movies
                // already assigned to an earlier person in this landing row.
                val queryString = profileUrl?.query
                if (queryString.isNullOrBlank()) continue
                val result = runCatching {
                    artworkRepository.search(
                        CatalogQuery(
                            language = profileLanguage,
                            websiteQuery = queryString,
                            sort = CatalogQuery.Sort.RECENT,
                            resultPage = 0
                        )
                    ) { }
                }.getOrNull()
                val candidates = (result as? CatalogResult.Success)?.snapshot?.sections?.flatMap { it.movies }.orEmpty()
                val movie = candidates.firstOrNull { candidate ->
                    val movieId = candidate.einthusanId?.takeIf { it.isNotBlank() }
                        ?: candidate.id.removePrefix("einthusan_").takeIf { it.isNotBlank() }
                    movieId != null && movieId !in usedMovieIds
                } ?: continue
                CatalogMovie(
                    title = movie.title, language = movie.language, year = movie.year?.toString() ?: "—",
                    genre = movie.genres.firstOrNull() ?: "Cinema", leadActor = movie.cast.firstOrNull() ?: "",
                    director = movie.director.orEmpty(), description = movie.synopsis.orEmpty(), id = movie.id,
                    einthusanId = movie.einthusanId, posterUrl = movie.posterUrl, backgroundUrl = movie.backgroundUrl,
                    rating = movie.rating, cast = movie.cast, trailerId = movie.trailerId,
                    languageVerified = movie.languageVerified, qualityLabel = movie.qualityLabel,
                    isDubbed = movie.isDubbed, hasSubtitles = movie.hasSubtitles
                )
            }
            val chosenMovieId = preview.einthusanId?.takeIf { it.isNotBlank() }
                ?: preview.id.removePrefix("einthusan_").takeIf { it.isNotBlank() }
                ?: continue
            if (!usedMovieIds.add(chosenMovieId)) continue
            previews += preview
            previewCacheRows.put(
                JSONObject()
                    .put("personName", person.name)
                    .put("movieId", preview.einthusanId ?: preview.id.removePrefix("einthusan_"))
                    .put("title", preview.title)
                    .put("language", preview.language)
                    .put("year", preview.year)
                    .put("posterUrl", preview.posterUrl ?: JSONObject.NULL)
                    .put("qualityLabel", preview.qualityLabel ?: JSONObject.NULL)
                    .put("isDubbed", preview.isDubbed)
                    .put("hasSubtitles", preview.hasSubtitles)
            )
            castDefaultMovies = previews.toList()
            // Keep a small pause only on the fallback path; local index hits need no
            // per-person network pacing.
            if (snapshotPreview == null) delay(120L)
        }
        if (previewCacheRows.length() > 0) {
            catalogueSearchCache.writeText(
                previewCacheKey,
                JSONObject()
                    .put("auditVersion", auditVersion)
                    .put("peopleSignature", peopleSignature)
                    .put("previews", previewCacheRows)
                    .toString()
            )
        }
        if (previews.isEmpty() && catalogueMovies.isNotEmpty()) {
            castDefaultMovies = withContext(Dispatchers.IO) {
                catalogueMovies.sortedByDescending { it.year.toIntOrNull() ?: 0 }.take(18).map { movie ->
                    val audit = castSnapshotStore.findByMovieId(movie.einthusanId ?: movie.id.removePrefix("einthusan_"), movie.language)
                    val poster = audit?.getAsString("poster_url")?.takeIf { it.startsWith("http") }
                    movie.copy(
                        year = audit?.getAsString("year")?.takeIf { it.isNotBlank() && it != "0" } ?: movie.year,
                        description = audit?.getAsString("synopsis")?.takeIf { it.isNotBlank() } ?: movie.description,
                        posterUrl = poster ?: movie.posterUrl, backgroundUrl = poster ?: movie.backgroundUrl,
                        qualityLabel = audit?.getAsString("quality_label") ?: movie.qualityLabel,
                        isDubbed = (audit?.getAsInteger("is_dubbed") == 1) || movie.isDubbed,
                        hasSubtitles = (audit?.getAsInteger("has_subtitles") == 1) || movie.hasSubtitles
                    )
                }
            }
        }
    }

    // Shared local preview engine: resolve every visible Director/Composer in one
    // batched audit-index query. The official browse page still owns the people and
    // their order; selecting a person continues to use its official filmography URL.
    LaunchedEffect(page, searchSelectedOption, einthusanBrowseData, language) {
        if (page != "MOVIES" || searchSelectedOption !in setOf("Director", "Composer")) {
            professionalLandingPreviewMovies = emptyList()
            return@LaunchedEffect
        }
        while (!auditSnapshotReady) delay(100L)
        val people = if (searchSelectedOption == "Director") {
            einthusanBrowseData?.directors.orEmpty()
        } else {
            einthusanBrowseData?.composers.orEmpty()
        }
        if (people.isEmpty()) {
            professionalLandingPreviewMovies = emptyList()
            return@LaunchedEffect
        }
        val roles = if (searchSelectedOption == "Director") listOf("director") else listOf("composer", "music director")
        val personLanguages = people.associateWith { person ->
            runCatching {
                val profile = java.net.URI("https://einthusan.tv/").resolve(person.href).toURL()
                Uri.parse(profile.toString()).getQueryParameter("lang")?.takeIf(String::isNotBlank)
            }.getOrNull() ?: language.takeIf { it != "All" }?.lowercase() ?: "tamil"
        }
        val recordsByLanguage = withContext(Dispatchers.IO) {
            personLanguages.entries.groupBy({ it.value }, { it.key }).flatMap { (profileLanguage, languagePeople) ->
                castSnapshotStore.findLatestMoviesByProfessionals(
                    languagePeople.map { it.name }, profileLanguage, roles
                ).map { profileLanguage to it }
            }
        }
        val recordsByPerson = recordsByLanguage.associate { (profileLanguage, record) ->
            "${profileLanguage}|${record.getAsString("name_folded")}" to record
        }
        val previews = people.mapNotNull { person ->
            val profileLanguage = personLanguages[person] ?: return@mapNotNull null
            val record = recordsByPerson["${profileLanguage}|${person.name.trim().lowercase()}"] ?: return@mapNotNull null
            val movieId = record.getAsString("movie_id") ?: return@mapNotNull null
            val poster = record.getAsString("poster_url")?.takeIf { it.startsWith("http") }
            CatalogMovie(
                title = record.getAsString("title").orEmpty(),
                language = record.getAsString("language") ?: profileLanguage,
                year = record.getAsString("year") ?: "—",
                genre = "Cinema",
                leadActor = "",
                director = if (searchSelectedOption == "Director") person.name else "",
                description = "",
                id = "einthusan_$movieId",
                einthusanId = movieId,
                posterUrl = poster,
                backgroundUrl = poster,
                cast = emptyList(),
                languageVerified = true,
                qualityLabel = record.getAsString("quality_label"),
                isDubbed = record.getAsInteger("is_dubbed") == 1,
                hasSubtitles = record.getAsInteger("has_subtitles") == 1
            )
        }
        // Resolve audit misses from each person's official Einthusan profile before
        // using the Home Recently Added list as the final landing-grid fallback.
        val resolvedPreviews = previews.toMutableList()
        val auditPeople = recordsByPerson.keys
        for (person in people) {
            val profileLanguage = personLanguages[person] ?: continue
            val key = "${profileLanguage}|${person.name.trim().lowercase()}"
            if (key in auditPeople) continue
            val profileQuery = runCatching {
                java.net.URI("https://einthusan.tv/").resolve(person.href).toURL().query
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: continue
            val result = runCatching {
                artworkRepository.search(
                    CatalogQuery(language = profileLanguage, websiteQuery = profileQuery, sort = CatalogQuery.Sort.RECENT)
                ) { }
            }.getOrNull()
            val movie = (result as? CatalogResult.Success)?.snapshot?.sections?.flatMap { it.movies }?.firstOrNull()
                ?: continue
            resolvedPreviews += CatalogMovie(
                title = movie.title, language = movie.language, year = movie.year?.toString() ?: "—",
                genre = movie.genres.firstOrNull() ?: "Cinema", leadActor = movie.cast.firstOrNull() ?: "",
                director = movie.director.orEmpty(), description = movie.synopsis.orEmpty(), id = movie.id,
                einthusanId = movie.einthusanId, posterUrl = movie.posterUrl, backgroundUrl = movie.backgroundUrl,
                rating = movie.rating, cast = movie.cast, trailerId = movie.trailerId,
                languageVerified = movie.languageVerified, qualityLabel = movie.qualityLabel,
                isDubbed = movie.isDubbed, hasSubtitles = movie.hasSubtitles
            )
            delay(120L)
        }
        // If no person produced a usable audit or website preview, fall back to Home.
        professionalLandingPreviewMovies = if (resolvedPreviews.isNotEmpty()) resolvedPreviews else withContext(Dispatchers.IO) {
            catalogueMovies.sortedByDescending { it.year.toIntOrNull() ?: 0 }.take(18).map { movie ->
                val audit = castSnapshotStore.findByMovieId(movie.einthusanId ?: movie.id.removePrefix("einthusan_"), movie.language)
                val poster = audit?.getAsString("poster_url")?.takeIf { it.startsWith("http") }
                movie.copy(
                    year = audit?.getAsString("year")?.takeIf { it.isNotBlank() && it != "0" } ?: movie.year,
                    description = audit?.getAsString("synopsis")?.takeIf { it.isNotBlank() } ?: movie.description,
                    posterUrl = poster ?: movie.posterUrl, backgroundUrl = poster ?: movie.backgroundUrl,
                    qualityLabel = audit?.getAsString("quality_label") ?: movie.qualityLabel,
                    isDubbed = (audit?.getAsInteger("is_dubbed") == 1) || movie.isDubbed,
                    hasSubtitles = (audit?.getAsInteger("has_subtitles") == 1) || movie.hasSubtitles
                )
            }
        }
    }

    // Title previews appear while the official website-backed text search is in flight.
    // For All languages, search each language-specific index and keep movie identity scoped by language.
    LaunchedEffect(page, searchSelectedOption, query, language) {
        val isTextSearch = page == "SEARCH" || (page == "MOVIES" && searchSelectedOption == "Search")
        val term = query.trim()
        if (!isTextSearch || term.length < 2) {
            sharedLocalPreviewMovies = emptyList()
            return@LaunchedEffect
        }
        val selectedLanguages = if (language == "All") {
            listOf("tamil", "telugu", "hindi", "malayalam", "kannada", "bengali", "punjabi", "marathi")
        } else listOf(language.lowercase())
        val local = withContext(Dispatchers.IO) {
            selectedLanguages.flatMap { selectedLanguage ->
                castSnapshotStore.searchPreviewTitles(term, selectedLanguage, 12)
            }
        }
        sharedLocalPreviewMovies = local.distinctBy {
            "${it.getAsString("movie_id")}|${it.getAsString("language")}"
        }.take(40).mapNotNull { record ->
            val movieId = record.getAsString("movie_id") ?: return@mapNotNull null
            val movieLanguage = record.getAsString("language") ?: return@mapNotNull null
            val poster = record.getAsString("poster_url")?.takeIf { it.startsWith("http") }
            CatalogMovie(
                title = record.getAsString("title").orEmpty(),
                language = movieLanguage,
                year = record.getAsString("year") ?: "—",
                genre = "Cinema",
                leadActor = "",
                director = "",
                description = "",
                id = "einthusan_$movieId",
                einthusanId = movieId,
                posterUrl = poster,
                backgroundUrl = poster,
                languageVerified = true,
                qualityLabel = record.getAsString("quality_label"),
                isDubbed = record.getAsInteger("is_dubbed") == 1,
                hasSubtitles = record.getAsInteger("has_subtitles") == 1
            )
        }
    }

    // Search independently queries the catalogue API. Home's in-memory shelf list
    // is deliberately not used here. Debounce typing to avoid a request per key.
    LaunchedEffect(page, searchSelectedOption, query, language, genre, year, alphabetical, searchAlphabetPage, websiteBrowseQuery, searchSelectedOption == "Rating") {
        // The Cast, Director and Composer landing grids are sourced from the installed
        // local audit catalogue. A selected person always supplies websiteBrowseQuery,
        // which re-enters this effect for authoritative live filmography results.
        // Use only state owned by this scope; person-selection state lives inside MovieScreen.
        val localProfessionalLanding = page == "MOVIES" &&
            searchSelectedOption in setOf("Cast", "Director", "Composer") &&
            websiteBrowseQuery == null
        if (localProfessionalLanding) {
            remoteSearchMovies = emptyList()
            remoteSearchTotalPages = 1
            remoteSearchTotalResults = 0
            searchLoading = false
            searchStatus = "Showing locally cached catalogue previews."
            return@LaunchedEffect
        }
        if (page == "SEARCH" || page == "MOVIES") {
            val browseLanguage = websiteBrowseQuery?.let { Uri.parse("https://einthusan.tv/movie/results/?" + it).getQueryParameter("lang") }
            val criteria = listOf(page, query, language, genre, year, alphabetical, websiteBrowseQuery, searchSelectedOption == "Rating").joinToString("|")
            if (lastSearchCriteria != criteria) {
                remoteSearchMovies = emptyList()
                remoteSearchTotalPages = 1
                remoteSearchTotalResults = 0
                lastSearchCriteria = criteria
            }
            delay(450)
            searchLoading = true
            searchStatus = "Searching the Einthusan catalogue…"
            // On page-only changes, retain the complete results while cached metadata
            // for the newly visible posters is refreshed.
            try {
                if (page == "MOVIES" && searchSelectedOption == "Rating") {
                    // Refresh opportunistically. A missing/stale audit must not block
                    // the authoritative live website results.
                    runCatching { withContext(Dispatchers.IO) { castSnapshotStore.refreshIfNeeded() } }
                }
                val catalogQuery = CatalogQuery(
                        language = browseLanguage ?: language.takeIf { it != "All" },
                        genre = genre.takeIf { it != "All" },
                        year = year.takeIf { it != "All" && !it.endsWith("s") }?.toIntOrNull(),
                        decade = year.takeIf { it.endsWith("s") },
                        websiteQuery = websiteBrowseQuery,
                        search = query.trim().takeIf { !alphabetical && it.isNotBlank() && it.length > 1 },
                        alphabet = query.trim().takeIf { alphabetical && (it == "#" || it.length == 1) },
                        sort = when {
                            alphabetical -> CatalogQuery.Sort.TITLE_ASC
                            else -> CatalogQuery.Sort.RECENT
                        },
                        resultPage = if (alphabetical || (page == "MOVIES" && (searchSelectedOption == "Year" || searchSelectedOption == "Popularity" || searchSelectedOption == "Rating" || (searchSelectedOption == "Cast" && websiteBrowseQuery != null)))) searchAlphabetPage else 0
                    )
                val effectiveQuery = if (page == "MOVIES" && searchSelectedOption == "Composer") catalogQuery.copy(resultPage = searchAlphabetPage) else catalogQuery
                val result = artworkRepository.search(effectiveQuery) { partialSnapshot ->
                    remoteSearchTotalPages = partialSnapshot.totalPages?.coerceAtLeast(1) ?: remoteSearchTotalPages
                    remoteSearchTotalResults = partialSnapshot.totalResults?.takeIf { it > 0 } ?: remoteSearchTotalResults
                    val websiteMovies = partialSnapshot.sections.flatMap { it.movies }
                    val isYearBrowse = websiteBrowseQuery?.let {

                        Regex("(?i)(?:^|[?&])find=(?:Year|Decade)(?:&|$)").containsMatchIn(it)

                    } == true

                    // Every live website result mode is enriched by the same exact ID + language
                    // audit lookup. The website remains authoritative for result membership/order.
                    val useAuditEnrichment = true

                    val auditById = if (useAuditEnrichment) withContext(Dispatchers.IO) {

                        castSnapshotStore.findByMovieIds(websiteMovies.map { movie ->

                            (movie.einthusanId ?: movie.id.removePrefix("einthusan_")) to movie.language

                        })

                    } else emptyMap()
                    remoteSearchMovies = websiteMovies.map { movie ->
                        val knownYear = remoteSearchMovies.firstOrNull { it.id == movie.id }?.year
                            ?.takeIf { it.isNotBlank() && it != "—" }
                        val movieId = movie.einthusanId ?: movie.id.removePrefix("einthusan_")
                            val audit = auditById["${movie.language.lowercase()}|$movieId"]
                        val auditPoster = audit?.getAsString("poster_url")?.takeIf { it.startsWith("http") }
                        val categoryRatings = if (page == "MOVIES" && searchSelectedOption == "Rating") {
                            val ratingsJson = runCatching { JSONObject(audit?.getAsString("genre_ratings_json").orEmpty()) }.getOrNull()
                            listOf("Action", "Comedy", "Romance", "Storyline", "Performance").mapNotNull { key ->
                                val value = ratingsJson?.optDouble(key, Double.NaN) ?: Double.NaN
                                if (value.isFinite() && value > 0.0) key to value else null
                            }.toMap()
                        } else emptyMap()
                        val auditAverage = categoryRatings.values.takeIf { it.isNotEmpty() }?.average()
                        CatalogMovie(
                            title = movie.title, language = movie.language,
                            year = audit?.getAsString("year")?.takeIf { it.isNotBlank() && it != "0" } ?: movie.year?.toString() ?: knownYear ?: "—",
                            genre = movie.genres.firstOrNull() ?: "Cinema", leadActor = movie.cast.firstOrNull() ?: "",
                            director = movie.director.orEmpty(),
                            description = audit?.getAsString("synopsis")?.takeIf { it.isNotBlank() } ?: movie.synopsis.orEmpty(),
                            id = movie.id, einthusanId = movie.einthusanId,
                            posterUrl = auditPoster ?: movie.posterUrl, backgroundUrl = auditPoster ?: movie.backgroundUrl,
                            rating = auditAverage ?: movie.rating, cast = movie.cast, trailerId = movie.trailerId,
                            languageVerified = movie.languageVerified,
                            qualityLabel = audit?.getAsString("quality_label")?.trim()?.takeIf { it.isNotEmpty() } ?: movie.qualityLabel,
                            isDubbed = if (audit?.containsKey("is_dubbed") == true) audit.getAsInteger("is_dubbed") == 1 else movie.isDubbed,
                            hasSubtitles = if (audit?.containsKey("has_subtitles") == true) audit.getAsInteger("has_subtitles") == 1 else movie.hasSubtitles,
                            genreRatings = categoryRatings,
                            ratingCount = audit?.getAsString("rating_count")?.toIntOrNull() ?: 0
                        )
                    }
                    searchStatus = "Loading more catalogue pages…"
                }
                when (result) {
                    is CatalogResult.Success -> {
                        remoteSearchTotalPages = result.snapshot.totalPages?.coerceAtLeast(1) ?: remoteSearchTotalPages
                        remoteSearchTotalResults = result.snapshot.totalResults?.takeIf { it > 0 } ?: remoteSearchTotalResults
                        val websiteMovies = result.snapshot.sections.flatMap { it.movies }
                        val isYearBrowse = websiteBrowseQuery?.let {

                            Regex("(?i)(?:^|[?&])find=(?:Year|Decade)(?:&|$)").containsMatchIn(it)

                        } == true

                        // Apply the same audit enrichment to final results in every browse/search mode.
                        val useAuditEnrichment = true

                        val auditById = if (useAuditEnrichment) withContext(Dispatchers.IO) {

                            castSnapshotStore.findByMovieIds(websiteMovies.map { movie ->

                                (movie.einthusanId ?: movie.id.removePrefix("einthusan_")) to movie.language

                            })

                        } else emptyMap()
                        remoteSearchMovies = websiteMovies.map { movie ->
                            val knownYear = remoteSearchMovies.firstOrNull { it.id == movie.id }?.year
                                ?.takeIf { it.isNotBlank() && it != "—" }
                            val movieId = movie.einthusanId ?: movie.id.removePrefix("einthusan_")
                            val audit = auditById["${movie.language.lowercase()}|$movieId"]
                            val auditPoster = audit?.getAsString("poster_url")?.takeIf { it.startsWith("http") }
                            val categoryRatings = if (page == "MOVIES" && searchSelectedOption == "Rating") {
                                val ratingsJson = runCatching { JSONObject(audit?.getAsString("genre_ratings_json").orEmpty()) }.getOrNull()
                                listOf("Action", "Comedy", "Romance", "Storyline", "Performance").mapNotNull { key ->
                                    val value = ratingsJson?.optDouble(key, Double.NaN) ?: Double.NaN
                                    if (value.isFinite() && value > 0.0) key to value else null
                                }.toMap()
                            } else emptyMap()
                            val auditAverage = categoryRatings.values.takeIf { it.isNotEmpty() }?.average()
                            CatalogMovie(
                                title = movie.title, language = movie.language,
                                year = audit?.getAsString("year")?.takeIf { it.isNotBlank() && it != "0" } ?: movie.year?.toString() ?: knownYear ?: "—",
                                genre = movie.genres.firstOrNull() ?: "Cinema", leadActor = movie.cast.firstOrNull() ?: "",
                                director = movie.director.orEmpty(),
                                description = audit?.getAsString("synopsis")?.takeIf { it.isNotBlank() } ?: movie.synopsis.orEmpty(),
                                id = movie.id, einthusanId = movie.einthusanId,
                                posterUrl = auditPoster ?: movie.posterUrl, backgroundUrl = auditPoster ?: movie.backgroundUrl,
                                rating = auditAverage ?: movie.rating, cast = movie.cast, trailerId = movie.trailerId,
                                languageVerified = movie.languageVerified,
                                qualityLabel = audit?.getAsString("quality_label")?.trim()?.takeIf { it.isNotEmpty() } ?: movie.qualityLabel,
                                isDubbed = if (audit?.containsKey("is_dubbed") == true) audit.getAsInteger("is_dubbed") == 1 else movie.isDubbed,
                                hasSubtitles = if (audit?.containsKey("has_subtitles") == true) audit.getAsInteger("has_subtitles") == 1 else movie.hasSubtitles,
                                genreRatings = categoryRatings,
                                ratingCount = audit?.getAsString("rating_count")?.toIntOrNull() ?: 0
                            )
                        }
                        searchStatus = "Catalogue search complete"
                    }
                    is CatalogResult.Failure -> searchStatus = result.message
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } finally {
                // A cancelled older search must not clear the loading state for the new letter.
                if (kotlinx.coroutines.currentCoroutineContext().isActive) searchLoading = false
            }
        }
    }


    LaunchedEffect(page, language) {
        if (page == "MOVIES") {
            discoveryLoading = true
            val discoveryPrefs = context.getSharedPreferences("user_preferences", android.content.Context.MODE_PRIVATE)
            val cacheKey = "discovery_people_v1_${language.lowercase()}"
            // Restore the last good result immediately; live refresh is optional.
            fun readCachedPeople(role: String): List<DiscoveryPerson> = runCatching {
                val root = JSONObject(discoveryPrefs.getString(cacheKey, "{}") ?: "{}")
                val array = root.optJSONArray(role) ?: return@runCatching emptyList()
                (0 until array.length()).mapNotNull { index ->
                    val item = array.optJSONObject(index) ?: return@mapNotNull null
                    val image = item.optString("profileUrl")
                    if (!image.startsWith("https://")) return@mapNotNull null
                    DiscoveryPerson(
                        id = item.optString("id"),
                        name = item.optString("name"),
                        knownFor = item.optString("knownFor"),
                        profileUrl = image
                    )
                }
            }.getOrDefault(emptyList())
            val cachedActors = readCachedPeople("actors")
            val cachedDirectors = readCachedPeople("directors")
            if (discoveryActors.isEmpty()) discoveryActors = cachedActors
            if (discoveryDirectors.isEmpty()) discoveryDirectors = cachedDirectors
            try {
                val results = kotlinx.coroutines.coroutineScope {
                    val actors = async {
                        kotlinx.coroutines.withTimeoutOrNull(10_000L) {
                            artworkRepository.loadDiscoveryPeople("actors", language)
                        } ?: emptyList()
                    }
                    val directors = async {
                        kotlinx.coroutines.withTimeoutOrNull(10_000L) {
                            artworkRepository.loadDiscoveryPeople("directors", language)
                        } ?: emptyList()
                    }
                    actors.await() to directors.await()
                }
                if (results.first.isNotEmpty() || results.second.isNotEmpty()) {
                    discoveryActors = results.first.ifEmpty { cachedActors }
                    discoveryDirectors = results.second.ifEmpty { cachedDirectors }
                    val root = JSONObject()
                    fun peopleArray(people: List<DiscoveryPerson>) = JSONArray().apply {
                        people.forEach { person ->
                            put(JSONObject().put("id", person.id).put("name", person.name)
                                .put("knownFor", person.knownFor).put("profileUrl", person.profileUrl))
                        }
                    }
                    root.put("actors", peopleArray(discoveryActors))
                    root.put("directors", peopleArray(discoveryDirectors))
                    discoveryPrefs.edit().putString(cacheKey, root.toString()).apply()
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                // Optional discovery content must never take down the Movies page.
                android.util.Log.w("EinthusanDiscovery", "Could not refresh discovery people", error)
                discoveryActors = cachedActors.ifEmpty { discoveryActors }
                discoveryDirectors = cachedDirectors.ifEmpty { discoveryDirectors }
            } finally {
                discoveryLoading = false
            }
        }
    }

    // Focused titles are checked immediately; the background queue then prioritises
    // saved titles, recent releases and catalogue popularity. Keep checks serial because
    // each resolver may create a WebView and Einthusan should not be flooded.
    val uhdCheckInFlight = remember { mutableStateMapOf<String, Boolean>() }
    val uhdCheckMutex = remember { Mutex() }
    fun startUhdCheck(movie: CatalogMovie, debounceMs: Long = 450L, forceRefresh: Boolean = false) {
        val key = "${movie.einthusanId ?: movie.id}|${movie.language.lowercase()}"
        if ((!forceRefresh && uhdAvailabilityState.containsKey(key)) || uhdCheckInFlight.containsKey(key) ||
            accountState !is AccountState.SignedIn) return
        uhdCheckInFlight[key] = true
        scope.launch {
            try {
                if (debounceMs > 0) delay(debounceMs)
                uhdCheckMutex.withLock {
                    if (!forceRefresh && uhdAvailabilityState.containsKey(key)) return@withLock
                    val result = kotlinx.coroutines.withTimeoutOrNull(40_000L) {
                        EinthusanPlaybackRepository(accountRepository).resolve(
                            PlaybackRequest(
                                movie.einthusanId ?: movie.id.removePrefix("einthusan_"),
                                movie.language.lowercase(),
                                PlaybackRequest.Quality.UHD
                            )
                        )
                    }
                    val available = classifyUhdAvailability(result)
                    if (available != null) saveUhdAvailability(key, available)
                }
            } finally {
                uhdCheckInFlight.remove(key)
            }
        }
    }

    // Isolated Jailer 2 TEST-shelf probes: ask Einthusan for every supported quality.
    // This intentionally bypasses poster badges and does not alter the Home badge scan.
    var testSceneQualityMovies by remember { mutableStateOf(emptyList<CatalogMovie>()) }
    LaunchedEffect(catalogueMovies, accountState) {
        testSceneQualityMovies = emptyList()
        if (accountState !is AccountState.SignedIn && !guestMode) return@LaunchedEffect

        // The user's canonical Einthusan watch page is Jailer 2 Tamil / 2ZEY.
        // Prefer the live catalogue record when present, but never make the test depend on it.
        val jailer2 = catalogueMovies.firstOrNull {
            it.einthusanId.equals("2ZEY", ignoreCase = true) &&
                it.language.equals("tamil", ignoreCase = true)
        } ?: catalogueMovies.firstOrNull {
            it.title.trim().equals("Jailer 2", ignoreCase = true) &&
                it.language.equals("tamil", ignoreCase = true) &&
                !it.einthusanId.isNullOrBlank()
        } ?: CatalogMovie(
            title = "Jailer 2",
            language = "tamil",
            year = "—",
            genre = "",
            leadActor = "",
            director = "",
            description = "",
            id = "einthusan_2ZEY",
            einthusanId = "2ZEY",
            languageVerified = true
        )

        val resolver = EinthusanPlaybackRepository(accountRepository)
        val qualities = listOf(
            PlaybackRequest.Quality.SD,
            PlaybackRequest.Quality.HD,
            PlaybackRequest.Quality.UHD,
            PlaybackRequest.Quality.FOUR_K
        )
        for (quality in qualities) {
            val result = kotlinx.coroutines.withTimeoutOrNull(40_000L) {
                resolver.resolve(
                    PlaybackRequest(
                        movieId = jailer2.einthusanId.orEmpty(),
                        language = jailer2.language.lowercase(),
                        preferredQuality = quality,
                        guestMode = guestMode
                    )
                )
            }
            val ready = result as? PlaybackResult.Ready ?: continue
            val cards = ready.sources.mapIndexedNotNull { index, source ->
                if (source.url.isBlank()) return@mapIndexedNotNull null
                val label = source.label.ifBlank {
                    when (quality) {
                        PlaybackRequest.Quality.FOUR_K -> "4K"
                        PlaybackRequest.Quality.UHD -> "UHD"
                        PlaybackRequest.Quality.HD -> "HD"
                        PlaybackRequest.Quality.SD -> "SD"
                        PlaybackRequest.Quality.AUTO -> "Auto"
                    }
                }
                CatalogMovie(
                    title = "Jailer 2 · $label",
                    language = jailer2.language,
                    year = jailer2.year,
                    genre = jailer2.genre,
                    leadActor = jailer2.leadActor,
                    director = jailer2.director,
                    description = jailer2.description,
                    id = "test-jailer-2-${quality.name.lowercase()}-$index",
                    einthusanId = jailer2.einthusanId,
                    posterUrl = jailer2.posterUrl,
                    backgroundUrl = jailer2.backgroundUrl,
                    rating = jailer2.rating,
                    cast = jailer2.cast,
                    trailerId = jailer2.trailerId,
                    languageVerified = jailer2.languageVerified,
                    qualityLabel = label,
                    directPlaybackUrl = source.url,
                    directPlaybackMimeType = source.mimeType,
                    directPlaybackLabel = label,
                    directPlaybackHeaders = source.headers
                )
            }
            if (cards.isNotEmpty()) testSceneQualityMovies = testSceneQualityMovies + cards
        }
    }

    // Keep the saved UHD index aligned with the full live catalogue, then scan every
    // title in the selected Home language. Results for other languages remain cached.
    LaunchedEffect(catalogueMovies) {
        if (catalogueMovies.isEmpty()) return@LaunchedEffect
        val validKeys = catalogueMovies.map {
            "${it.einthusanId ?: it.id}|${it.language.lowercase()}"
        }.toSet()
        pruneUhdAvailability(validKeys)
    }

    var startupUhdScanStarted by remember { mutableStateOf(false) }
    LaunchedEffect(catalogueMovies, accountState, language) {
        if (accountState !is AccountState.SignedIn || catalogueMovies.isEmpty()) return@LaunchedEffect
        // Prioritise the movies actually shown on the Home scene in the selected
        // language, so their poster badges update first. On cold startup, scan the
        // remaining languages only after the selected Home catalogue is covered.
        // On language changes, the newly selected Home catalogue moves to the front.
        val isStartupScan = !startupUhdScanStarted
        if (isStartupScan) startupUhdScanStarted = true
        val selectedHomeMovies = catalogueMovies.filter {
            language == "All" || it.language.equals(language, ignoreCase = true)
        }.distinctBy {
            "${it.einthusanId ?: it.id}|${it.language.lowercase()}"
        }
        val selectedKeys = selectedHomeMovies.map {
            "${it.einthusanId ?: it.id}|${it.language.lowercase()}"
        }.toSet()
        val otherLanguages = if (isStartupScan) catalogueMovies.filter {
            "${it.einthusanId ?: it.id}|${it.language.lowercase()}" !in selectedKeys
        } else emptyList()
        val queued = (selectedHomeMovies + otherLanguages).distinctBy {
            "${it.einthusanId ?: it.id}|${it.language.lowercase()}"
        }
        for (movie in queued) {
            val key = "${movie.einthusanId ?: movie.id}|${movie.language.lowercase()}"
            if (uhdAvailabilityState[key] == true || uhdCheckInFlight.containsKey(key)) continue
            startUhdCheck(movie, debounceMs = 0L, forceRefresh = true)
            while (uhdCheckInFlight.containsKey(key)) delay(250L)
            delay(350L)
        }
    }

    LaunchedEffect(language) {
        appPreferences.edit().putString("catalogue_language", language).apply()
    }

    // Refresh Coming Soon independently for each language. "All" must not silently
    // collapse to Tamil: Einthusan publishes a separate paginated results set per language.
    // Restore each language's last-good cache first, then replace only that language when
    // a complete, non-empty website result has been parsed successfully.
    LaunchedEffect(language) {
        TrailerDiagnostics.record(context, "COMING_SOON_EFFECT_START language=$language")
        val supportedLanguages = listOf(
            "tamil", "telugu", "hindi", "malayalam", "kannada", "bengali", "punjabi", "marathi"
        )
        val selectedLanguages = if (language.equals("All", ignoreCase = true)) {
            supportedLanguages
        } else {
            listOf(language.trim().lowercase(Locale.US))
        }
        TrailerDiagnostics.record(context, "COMING_SOON_LANGUAGES selected=${selectedLanguages.joinToString(",")}")
        val moviesByLanguage = linkedMapOf<String, List<CatalogMovie>>()
        selectedLanguages.forEach { selectedLanguage ->
            moviesByLanguage[selectedLanguage] = restoreComingSoonShelf(context, selectedLanguage)
        }
        comingSoonMovies = moviesByLanguage.values.flatten().distinctBy { it.id }
        TrailerDiagnostics.record(context, "COMING_SOON_CACHE_RESTORED films=${comingSoonMovies.size}")


        // Coming Soon may omit poster URLs even when Movie Details can resolve one.
        // Use the same identity-based artwork lookup, but apply its poster result only
        // to this shelf; do not replace the movie's poster with a landscape backdrop.
        suspend fun fillComingSoonPosters(items: List<CatalogMovie>): List<CatalogMovie> =
            items.map { item ->
                if (!item.posterUrl.isNullOrBlank()) item
                else {
                    val artwork = runCatching {
                        artworkRepository.lookupArtwork(
                            item.id, item.title, item.year.takeIf { it != "—" }.orEmpty(), item.language
                        )
                    }.getOrNull()
                    val poster = artwork?.first?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
                    if (poster != null) item.copy(posterUrl = poster) else item
                }
            }

        val prefs = context.getSharedPreferences("user_preferences", android.content.Context.MODE_PRIVATE)
        for (selectedLanguage in selectedLanguages) {
            val cachedMovies = moviesByLanguage[selectedLanguage].orEmpty()
            val cachedRoot = runCatching {
                JSONObject(prefs.getString(comingSoonCacheKey(selectedLanguage), "{}") ?: "{}")
            }.getOrDefault(JSONObject())
            val savedAt = cachedRoot.optLong("savedAt", 0L)
            val cacheIsFresh = cachedMovies.isNotEmpty() && savedAt > 0L &&
                System.currentTimeMillis() - savedAt < COMING_SOON_CACHE_TTL_MS
            TrailerDiagnostics.record(
                context,
                "COMING_SOON_CACHE language=$selectedLanguage films=${cachedMovies.size} fresh=$cacheIsFresh ageMs=${if (savedAt > 0L) (System.currentTimeMillis() - savedAt).coerceAtLeast(0L) else -1L}"
            )
            if (cachedMovies.isNotEmpty()) {
                val enrichedCached = fillComingSoonPosters(cachedMovies)
                if (enrichedCached != cachedMovies) {
                    persistComingSoonShelf(context, selectedLanguage, enrichedCached)
                    moviesByLanguage[selectedLanguage] = enrichedCached
                    comingSoonMovies = moviesByLanguage.values.flatten().distinctBy { it.id }
                    TrailerDiagnostics.record(context, "COMING_SOON_POSTERS_ENRICHED source=cache language=$selectedLanguage")
                }
            }
            if (cacheIsFresh) continue

            val requestStartedAt = android.os.SystemClock.elapsedRealtime()
            TrailerDiagnostics.record(context, "COMING_SOON_REQUEST_START language=$selectedLanguage query=find=ComingSoon")
            try {
                val result = artworkRepository.search(
                    CatalogQuery(
                        language = selectedLanguage,
                        websiteQuery = "find=ComingSoon&lang=$selectedLanguage"
                    )
                )
                val requestDurationMs = (android.os.SystemClock.elapsedRealtime() - requestStartedAt).coerceAtLeast(0L)
                if (result is CatalogResult.Success) {
                    val websiteMovies = result.snapshot.sections.flatMap { it.movies }
                    TrailerDiagnostics.record(
                        context,
                        "COMING_SOON_REQUEST_SUCCESS language=$selectedLanguage durationMs=$requestDurationMs parsedFilms=${websiteMovies.size} pages=${result.snapshot.totalPages} expected=${result.snapshot.totalResults}"
                    )
                    val fresh = websiteMovies.map { movie ->
                        CatalogMovie(
                            title = movie.title, language = movie.language, year = movie.year?.toString() ?: "—",
                            genre = movie.genres.firstOrNull() ?: "Cinema", leadActor = movie.cast.firstOrNull().orEmpty(),
                            director = movie.director.orEmpty(), description = movie.synopsis.orEmpty(), id = movie.id,
                            einthusanId = movie.einthusanId, posterUrl = movie.posterUrl, backgroundUrl = movie.backgroundUrl,
                            rating = movie.rating, cast = movie.cast, trailerId = movie.trailerId,
                            languageVerified = movie.languageVerified, qualityLabel = movie.qualityLabel,
                            isDubbed = movie.isDubbed, hasSubtitles = movie.hasSubtitles
                        )
                    }.distinctBy { it.id }
                    if (fresh.isNotEmpty()) {
                        val enrichedFresh = fillComingSoonPosters(fresh)
                        persistComingSoonShelf(context, selectedLanguage, enrichedFresh)
                        moviesByLanguage[selectedLanguage] = enrichedFresh
                        comingSoonMovies = moviesByLanguage.values.flatten().distinctBy { it.id }
                        TrailerDiagnostics.record(
                            context,
                            "COMING_SOON_STATE_UPDATED language=$selectedLanguage freshFilms=${enrichedFresh.size} visibleFilms=${comingSoonMovies.size}"
                        )
                    } else {
                        TrailerDiagnostics.record(context, "COMING_SOON_REQUEST_EMPTY language=$selectedLanguage durationMs=$requestDurationMs cachedFilms=${cachedMovies.size}")
                    }
                } else {
                    TrailerDiagnostics.record(
                        context,
                        "COMING_SOON_REQUEST_FAILURE language=$selectedLanguage durationMs=$requestDurationMs result=${result.toString().take(350)}"
                    )
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                TrailerDiagnostics.record(context, "COMING_SOON_REQUEST_CANCELLED language=$selectedLanguage")
                throw cancelled
            } catch (error: Exception) {
                TrailerDiagnostics.record(
                    context,
                    "COMING_SOON_REQUEST_EXCEPTION language=$selectedLanguage type=${error.javaClass.simpleName} message=${error.message.orEmpty().take(250)}"
                )
            }
        }
        TrailerDiagnostics.record(
            context,
            "COMING_SOON_EFFECT_COMPLETE languages=${selectedLanguages.joinToString(",")} visibleFilms=${comingSoonMovies.size}"
        )
    }

    // Refresh Recently Added directly, using the same progressive multi-page
    // lookup pattern as Popularity and Regional Hits. The last good shelf is
    // restored synchronously above so Home never waits for this network request.
    val homeShelfLanguages = if (language.equals("All", ignoreCase = true)) {
        listOf("tamil", "telugu", "hindi", "malayalam", "kannada", "bengali", "punjabi", "marathi")
    } else {
        listOf(language.trim().lowercase(Locale.US))
    }

    LaunchedEffect(language) {
        val cachedByLanguage = linkedMapOf<String, List<CatalogMovie>>()
        homeShelfLanguages.forEach { selectedLanguage ->
            cachedByLanguage[selectedLanguage] = restoreRecentShelf(context, selectedLanguage)
        }
        val cachedMovies = cachedByLanguage.values.flatten().distinctBy { it.id }
        if (cachedMovies.isNotEmpty()) recentMovies = cachedMovies
        TrailerDiagnostics.record(context, "RECENT_SHELF_CACHE_RESTORED languages=${homeShelfLanguages.joinToString(",")} films=${recentMovies.size}")

        fun toRecentMovie(movie: Movie): CatalogMovie = CatalogMovie(
            title = movie.title, language = movie.language, year = movie.year?.toString() ?: "—",
            genre = movie.genres.firstOrNull() ?: "Cinema", leadActor = movie.cast.firstOrNull().orEmpty(),
            director = movie.director.orEmpty(), description = movie.synopsis.orEmpty(), id = movie.id,
            einthusanId = movie.einthusanId, posterUrl = movie.posterUrl, backgroundUrl = movie.backgroundUrl,
            rating = movie.rating, cast = movie.cast, trailerId = movie.trailerId,
            languageVerified = movie.languageVerified, qualityLabel = movie.qualityLabel,
            isDubbed = movie.isDubbed, hasSubtitles = movie.hasSubtitles
        )

        val collectedByLanguage = linkedMapOf<String, LinkedHashMap<String, CatalogMovie>>()
        cachedByLanguage.forEach { (cachedLanguage, movies) ->
            collectedByLanguage[cachedLanguage] = movies.associateByTo(linkedMapOf()) { it.id }
        }
        try {
            for (selectedLanguage in homeShelfLanguages) {
                val collected = collectedByLanguage.getOrPut(selectedLanguage) { linkedMapOf() }
                TrailerDiagnostics.record(context, "RECENT_SHELF_REQUEST_START language=$selectedLanguage pages=1..5")
                val result = artworkRepository.search(
                    CatalogQuery(
                        language = selectedLanguage,
                        websiteQuery = "find=Recent&lang=$selectedLanguage",
                        websiteStartPage = 1,
                        websiteEndPage = 5
                    ),
                    onPartialResults = { snapshot ->
                        snapshot.sections.flatMap { it.movies }.forEach { movie ->
                            collected[movie.id] = toRecentMovie(movie)
                        }
                        val progressive = collectedByLanguage.values.flatMap { it.values }.distinctBy { it.id }
                        if (progressive.isNotEmpty()) {
                            recentMovies = progressive
                            persistRecentShelf(context, selectedLanguage, collected.values.toList())
                        }
                    }
                )
                if (result is CatalogResult.Success) {
                    val fresh = result.snapshot.sections.flatMap { it.movies }
                        .map(::toRecentMovie).distinctBy { it.id }
                    if (fresh.isNotEmpty()) {
                        collected.clear()
                        fresh.forEach { collected[it.id] = it }
                        persistRecentShelf(context, selectedLanguage, fresh)
                        recentMovies = collectedByLanguage.values.flatMap { it.values }.distinctBy { it.id }
                        TrailerDiagnostics.record(context, "RECENT_SHELF_REFRESH_SUCCESS language=$selectedLanguage films=${fresh.size}")
                    } else {
                        TrailerDiagnostics.record(context, "RECENT_SHELF_REFRESH_EMPTY language=$selectedLanguage; retaining cache")
                    }
                } else {
                    TrailerDiagnostics.record(context, "RECENT_SHELF_REFRESH_FAILURE language=$selectedLanguage result=${result.toString().take(250)}")
                }
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            TrailerDiagnostics.record(context, "RECENT_SHELF_CHECK_EXCEPTION type=${error.javaClass.simpleName}")
        } finally {
            recentShelfLoading = false
        }
        TrailerDiagnostics.record(context, "RECENT_SHELF_CHECK_COMPLETE languages=${homeShelfLanguages.joinToString(",")} films=${recentMovies.size}")
    }

    LaunchedEffect(language) {
        regionalHitMovies = emptyList()
        val collected = linkedMapOf<String, CatalogMovie>()
        TrailerDiagnostics.record(context, "REGIONAL_HITS_REQUEST_START languages=${homeShelfLanguages.joinToString(",")} pages=1..4")
        for (selectedLanguage in homeShelfLanguages) {
            try {
                val result = artworkRepository.search(
                    CatalogQuery(
                        language = selectedLanguage,
                        websiteQuery = "find=RegionalHit&lang=$selectedLanguage",
                        websiteStartPage = 1,
                        websiteEndPage = 4
                    ),
                    onPartialResults = { snapshot ->
                        snapshot.sections.flatMap { it.movies }.forEach { movie ->
                            collected[movie.id] = CatalogMovie(
                                title = movie.title, language = movie.language, year = movie.year?.toString() ?: "—",
                                genre = movie.genres.firstOrNull() ?: "Cinema", leadActor = movie.cast.firstOrNull().orEmpty(),
                                director = movie.director.orEmpty(), description = movie.synopsis.orEmpty(), id = movie.id,
                                einthusanId = movie.einthusanId, posterUrl = movie.posterUrl, backgroundUrl = movie.backgroundUrl,
                                rating = movie.rating, cast = movie.cast, trailerId = movie.trailerId,
                                languageVerified = movie.languageVerified, qualityLabel = movie.qualityLabel,
                                isDubbed = movie.isDubbed, hasSubtitles = movie.hasSubtitles
                            )
                        }
                        regionalHitMovies = collected.values.toList()
                    }
                )
                if (result is CatalogResult.Success) {
                    result.snapshot.sections.flatMap { it.movies }.forEach { movie ->
                        collected[movie.id] = CatalogMovie(
                            title = movie.title, language = movie.language, year = movie.year?.toString() ?: "—",
                            genre = movie.genres.firstOrNull() ?: "Cinema", leadActor = movie.cast.firstOrNull().orEmpty(),
                            director = movie.director.orEmpty(), description = movie.synopsis.orEmpty(), id = movie.id,
                            einthusanId = movie.einthusanId, posterUrl = movie.posterUrl, backgroundUrl = movie.backgroundUrl,
                            rating = movie.rating, cast = movie.cast, trailerId = movie.trailerId,
                            languageVerified = movie.languageVerified, qualityLabel = movie.qualityLabel,
                            isDubbed = movie.isDubbed, hasSubtitles = movie.hasSubtitles
                        )
                    }
                    regionalHitMovies = collected.values.toList()
                    TrailerDiagnostics.record(context, "REGIONAL_HITS_LANGUAGE_SUCCESS language=$selectedLanguage films=${result.snapshot.sections.sumOf { it.movies.size }}")
                } else {
                    TrailerDiagnostics.record(context, "REGIONAL_HITS_LANGUAGE_FAILURE language=$selectedLanguage result=${result.toString().take(250)}")
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                TrailerDiagnostics.record(context, "REGIONAL_HITS_LANGUAGE_EXCEPTION language=$selectedLanguage type=${error.javaClass.simpleName}")
            }
        }
        TrailerDiagnostics.record(context, "REGIONAL_HITS_REQUEST_COMPLETE languages=${homeShelfLanguages.joinToString(",")} films=${regionalHitMovies.size}")
    }

    LaunchedEffect(language) {
        popularityMovies = emptyList()
        val collected = linkedMapOf<String, CatalogMovie>()
        TrailerDiagnostics.record(context, "POPULARITY_SHELF_REQUEST_START languages=${homeShelfLanguages.joinToString(",")} pages=1..5")
        for (selectedLanguage in homeShelfLanguages) {
            try {
                val result = artworkRepository.search(
                    CatalogQuery(
                        language = selectedLanguage,
                        websiteQuery = "find=Popularity&lang=$selectedLanguage&ptype=rating&tp=tw",
                        websiteStartPage = 1,
                        websiteEndPage = 5
                    ),
                    onPartialResults = { snapshot ->
                        snapshot.sections.flatMap { it.movies }.forEach { movie ->
                            collected[movie.id] = CatalogMovie(
                                title = movie.title, language = movie.language, year = movie.year?.toString() ?: "—",
                                genre = movie.genres.firstOrNull() ?: "Cinema", leadActor = movie.cast.firstOrNull().orEmpty(),
                                director = movie.director.orEmpty(), description = movie.synopsis.orEmpty(), id = movie.id,
                                einthusanId = movie.einthusanId, posterUrl = movie.posterUrl, backgroundUrl = movie.backgroundUrl,
                                rating = movie.rating, cast = movie.cast, trailerId = movie.trailerId,
                                languageVerified = movie.languageVerified, qualityLabel = movie.qualityLabel,
                                isDubbed = movie.isDubbed, hasSubtitles = movie.hasSubtitles
                            )
                        }
                        popularityMovies = collected.values.toList()
                    }
                )
                if (result is CatalogResult.Success) {
                    result.snapshot.sections.flatMap { it.movies }.forEach { movie ->
                        collected[movie.id] = CatalogMovie(
                            title = movie.title, language = movie.language, year = movie.year?.toString() ?: "—",
                            genre = movie.genres.firstOrNull() ?: "Cinema", leadActor = movie.cast.firstOrNull().orEmpty(),
                            director = movie.director.orEmpty(), description = movie.synopsis.orEmpty(), id = movie.id,
                            einthusanId = movie.einthusanId, posterUrl = movie.posterUrl, backgroundUrl = movie.backgroundUrl,
                            rating = movie.rating, cast = movie.cast, trailerId = movie.trailerId,
                            languageVerified = movie.languageVerified, qualityLabel = movie.qualityLabel,
                            isDubbed = movie.isDubbed, hasSubtitles = movie.hasSubtitles
                        )
                    }
                    popularityMovies = collected.values.toList()
                    TrailerDiagnostics.record(context, "POPULARITY_SHELF_LANGUAGE_SUCCESS language=$selectedLanguage films=${result.snapshot.sections.sumOf { it.movies.size }}")
                } else {
                    TrailerDiagnostics.record(context, "POPULARITY_SHELF_LANGUAGE_FAILURE language=$selectedLanguage result=${result.toString().take(250)}")
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                TrailerDiagnostics.record(context, "POPULARITY_SHELF_LANGUAGE_EXCEPTION language=$selectedLanguage type=${error.javaClass.simpleName}")
            }
        }
        TrailerDiagnostics.record(context, "POPULARITY_SHELF_REQUEST_COMPLETE languages=${homeShelfLanguages.joinToString(",")} films=${popularityMovies.size}")
    }

    LaunchedEffect(favourites) {
        context.getSharedPreferences("user_preferences", android.content.Context.MODE_PRIVATE)
            .edit()
            .putStringSet("favourites", favourites.toSet())
            .apply()
    }

    LaunchedEffect(savedMovieSnapshots) {
        persistSavedMovieSnapshots(context, savedMovieSnapshots)
    }

    LaunchedEffect(watchProgress) {
        val json = JSONArray()
        watchProgress.take(30).forEach { progress ->
            json.put(JSONObject().apply {
                put("movieId", progress.movieId)
                put("positionMs", progress.positionMs)
                put("durationMs", progress.durationMs)
                put("updatedAt", progress.updatedAt)
                put("playbackQuality", progress.playbackQuality)
                progress.movieSnapshot?.let { movie ->
                    put("movie", JSONObject()
                        .put("title", movie.title)
                        .put("language", movie.language)
                        .put("year", movie.year)
                        .put("genre", movie.genre)
                        .put("leadActor", movie.leadActor)
                        .put("director", movie.director)
                        .put("description", movie.description.take(1200))
                        .put("id", movie.id)
                        .put("einthusanId", movie.einthusanId ?: "")
                        .put("posterUrl", movie.posterUrl ?: "")
                        .put("backgroundUrl", movie.backgroundUrl ?: "")
                        .put("rating", movie.rating ?: 0.0)
                        .put("cast", JSONArray(movie.cast.take(12)))
                        .put("trailerId", movie.trailerId ?: "")
                        .put("languageVerified", movie.languageVerified)
                        .put("qualityLabel", movie.qualityLabel ?: ""))
                }
            })
        }
        context.getSharedPreferences("user_preferences", android.content.Context.MODE_PRIVATE)
            .edit().putString("watch_progress", json.toString()).apply()
    }

    LaunchedEffect(introVisible, homeContentLaidOut, catalogueMovies, page, selectedMovie) {
        if (!introVisible && homeContentLaidOut && page == "HOME" && selectedMovie == null &&
            !initialHomeFocusRequested && catalogueMovies.isNotEmpty()
        ) {
            // Wait for the actual Home content layout instead of guessing with fixed delays.
            // Run once only so later catalogue refreshes never pull the viewer back to the top.
            homeContentScrollState.scrollTo(0)
            withFrameNanos { frameTimeNanos -> frameTimeNanos }
            runCatching { homeNavFocus.requestFocus() }
            initialHomeFocusRequested = true
        }
    }

    LaunchedEffect(selectedMovie, playerOpen) {
        if (selectedMovie != null && !playerOpen) {
            // Details begin at the top, but preserve the exact Search/shelf position
            // so Back returns the viewer to the item and row they left.
            homeContentScrollState.scrollTo(0)
            delay(180)
            runCatching { detailsPlayFocus.requestFocus() }
            delay(120)
            homeContentScrollState.scrollTo(0)
        } else if (selectedMovie == null && !playerOpen && detailReturnScrollPosition > 0) {
            // The details screen removes verticalScroll from this container. Wait for
            // Search to be reattached and measured before restoring; scrolling earlier
            // can be clamped to zero and strand the viewer at the top of the results.
            delay(80)
            var layoutFrames = 0
            while (homeContentScrollState.maxValue == 0 && layoutFrames < 30) {
                withFrameNanos { }
                layoutFrames++
            }
            val restorePosition = detailReturnScrollPosition.coerceIn(0, homeContentScrollState.maxValue)
            homeContentScrollState.scrollTo(restorePosition)
            withFrameNanos { }
            detailReturnScrollPosition = 0
        }
    }

    LaunchedEffect(selectedMovie, playerOpen, returnFocusKey, page, introVisible) {
        if (selectedMovie == null && !playerOpen && !introVisible) {
            delay(220)
            if (returnFocusKey != null) {
                movieFocusRequesters[returnFocusKey!!]?.let { runCatching { it.requestFocus() } }
            } else if (page == "HOME") {
                homeContentScrollState.scrollTo(0)
                runCatching { homeNavFocus.requestFocus() }
            }
        }
    }

    BackHandler(enabled = page != "HOME" || selectedMovie != null || playerOpen || playerLabOpen) {
        when {
            playerLabOpen -> playerLabOpen = false
            playerOpen -> {
                playerOpen = false
                if (selectedMovie?.id?.startsWith("test-scene-") == true) selectedMovie = null
            }
            selectedMovie != null -> selectedMovie = null
            // Alphabet/Year/Cast/etc. are sub-pages of the Movies discovery menu.
            // Back must return to that menu, not eject the viewer to Home.
            page == "MOVIES" && searchSelectedOption != null -> {
                searchSelectedOption = null
                searchAlphabetPage = 0
            }
            page != "HOME" -> page = "HOME"
        }
    }

    // Movie Search owns the query/alphabet state. Never apply that transient value
    // to Home: Alphabet "#" would otherwise leave only titles containing "#"
    // (for example #cult) visible when the viewer returns to the Home shelves.
    // Cache the Home/Movies filter result. Focus and unrelated UI state changes
    // should not repeatedly filter and sort the complete catalogue.
    val filtered = remember(catalogueMovies, auditEnrichedMovies, language, genre, year, actor, director, alphabetical) {
        catalogueMovies.filter { movie ->
            (language == "All" || movie.language == language) &&
                (genre == "All" || movie.genre.equals(genre, true)) &&
                (year == "All" || movie.year == year) &&
                (actor.isBlank() || movie.leadActor.contains(actor, true)) &&
                (director.isBlank() || movie.director.contains(director, true))
        }.map { movie ->
            // Apply the exact language + Einthusan-ID audit enrichment to every
            // Movies/Search result, not only the Home recent and saved shelves.
            auditEnrichedMovies[movie.id] ?: movie
        }.let { list -> if (alphabetical) list.sortedBy { it.title.lowercase() } else list }
    }
    val searchFiltered = (when {
        page == "MOVIES" && searchSelectedOption in setOf("Director", "Composer") &&
            websiteBrowseQuery == null && professionalLandingPreviewMovies.isNotEmpty() -> professionalLandingPreviewMovies
        (page == "SEARCH" || (page == "MOVIES" && searchSelectedOption == "Search")) &&
            query.trim().length > 1 && remoteSearchMovies.isEmpty() && searchLoading -> sharedLocalPreviewMovies
        else -> remoteSearchMovies
    }).filter { movie ->
        (actor.isBlank() || movie.leadActor.contains(actor, true) || movie.cast.any { it.contains(actor, true) }) &&
            (searchSelectedOption == "Director" || director.isBlank() || movie.director.contains(director, true))
    }.map { movie ->
        // Use the audit-enriched instance for cards and the selected detail object.
        auditEnrichedMovies[movie.id] ?: movie
    }.let { list -> if (alphabetical) list.sortedBy { it.title.lowercase() } else list }
    // Use the exact same resolved Continue Watching entries for both the
    // featured hero's Down target and the shelf's visibility/navigation.
    // A saved movie snapshot remains a valid shelf entry even when it is no
    // longer present in the currently loaded catalogue.
    // Resolve Continue Watching once per catalogue/progress change, not on every
    // parent recomposition (for example, when focus moves between shelf cards).
    val continueMovies = remember(watchProgress, catalogueMovies) {
        watchProgress.mapNotNull { progress ->
            (catalogueMovies.firstOrNull { it.id == progress.movieId } ?: progress.movieSnapshot)
                ?.let { it to progress }
        }
    }
    val hasContinueMovies = continueMovies.isNotEmpty()
    val continueShelfMovies = remember(continueMovies) { continueMovies.map { it.first } }
    val continueProgressByMovie = remember(continueMovies) {
        continueMovies.associate { (movie, progress) -> movie.id to progress.fraction }
    }
    val continueQualityByMovie = remember(continueMovies) {
        continueMovies.associate { (movie, progress) -> movie.id to progress.playbackQuality }
    }
    val recentShelfMovies = remember(filtered, auditEnrichedMovies, auditReleaseDates) {
        val enriched = filtered.map { auditEnrichedMovies[it.id] ?: it }
        enriched.sortedWith(
            compareByDescending<CatalogMovie> { auditReleaseDates[it.id].orEmpty() }
                .thenByDescending { it.year }
        ).take(18)
    }
    val recommendationShelfMovies = remember(filtered) { filtered.drop(8).take(18) }

    MaterialTheme {
        Surface(Modifier.fillMaxSize(), color = Background) {
            AppUpdateChecker()
            if (showSignOutConfirmation) {
                AlertDialog(
                    onDismissRequest = { showSignOutConfirmation = false },
                    title = { Text("Sign out of Einthusan?") },
                    text = { Text("Are you sure you want to sign out? You will need to sign in again to use account-connected playback.") },
                    confirmButton = {
                        TextButton(onClick = {
                            showSignOutConfirmation = false
                            scope.launch {
                                accountRepository.signOut()
                                accountState = AccountState.SignedOut
                                guestMode = false
                                appPreferences.edit().putBoolean("guest_mode", false).apply()
                                page = "SIGN IN"
                            }
                        }) { Text("Sign out") }
                    },
                    dismissButton = {
                        TextButton(onClick = { showSignOutConfirmation = false }) { Text("Cancel") }
                    },
                    containerColor = SurfaceRaised,
                    titleContentColor = Color.White,
                    textContentColor = TextMuted
                )
            }
            if (introVisible) {
                CinematicIntro(onFinished = { introVisible = false })
            } else {
            if (playerLabOpen) {
                val resolvedLabMovie = playerLabMovie
                // Resolver progress is event-based: hold at the initial stage until a playable source is returned.
                var playerLabBackdropUrl by remember { mutableStateOf<String?>(null) }
                var playerLabLogoUrl by remember { mutableStateOf<String?>(null) }
                LaunchedEffect(Unit) {
                    // Player Lab deliberately requests a different verified TMDB backdrop
                    // and the movie's transparent logo; Movie Details keeps its own artwork.
                    val assets = runCatching {
                        artworkRepository.lookupPlayerLabArtwork("2ZEY", "Jailer 2", "2026", "Tamil")
                    }.getOrNull()
                    playerLabBackdropUrl = assets?.first
                    playerLabLogoUrl = assets?.second
                }
                if (resolvedLabMovie != null) {
                    PlayerLabScreen(
                        movie = resolvedLabMovie,
                        accountRepository = accountRepository,
                        guestMode = guestMode,
                        initialQuality = PlaybackRequest.Quality.UHD,
                        resumePositionMs = 0L,
                        onProgress = { _, _, _ -> },
                        logoUrl = playerLabLogoUrl,
                        backdropUrl = playerLabBackdropUrl,
                        onLookupPlayerLabArtwork = { movie ->
                            artworkRepository.lookupPlayerLabArtwork(movie.einthusanId ?: movie.id.removePrefix("einthusan_"), movie.title, movie.year, movie.language)
                        },
                        loadProgress = playerLabLoadProgress,
                        onLoadProgress = { playerLabLoadProgress = maxOf(playerLabLoadProgress, it) },
                        onBack = { playerLabOpen = false }
                    )
                } else {
                    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
                        if (!playerLabBackdropUrl.isNullOrBlank()) {
                            AsyncImage(model = playerLabBackdropUrl, contentDescription = "Jailer 2 Player Lab background",
                                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().graphicsLayer { alpha = 0.58f })
                        }
                        Box(Modifier.fillMaxSize().background(
                            Brush.verticalGradient(listOf(Color(0x6605070D), Color(0xCC05070D), Color(0xF205070D)))
                        ))
                    Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        PlayerLabLogoProgress(
                            logoUrl = playerLabLogoUrl,
                            title = "Jailer 2",
                            progress = playerLabLoadProgress,
                            modifier = Modifier.width(460.dp).height(142.dp)
                        )
                        Text(playerLabError ?: "Loading film…", color = Color.White.copy(alpha = 0.84f), fontSize = 12.sp)
                        if (!playerLabLoading) SecondaryButton("Retry UHD stream", onClick = {
                            playerLabLoading = true
                            playerLabLoadProgress = 0.12f
                            playerLabError = null
                            scope.launch {
                                val result = kotlinx.coroutines.withTimeoutOrNull(45_000L) {
                                    EinthusanPlaybackRepository(accountRepository).resolve(
                                        PlaybackRequest(movieId = "2ZEY", language = "tamil", preferredQuality = PlaybackRequest.Quality.UHD, guestMode = guestMode)
                                    )
                                }
                                val ready = result as? PlaybackResult.Ready
                                val source = ready?.sources?.firstOrNull { it.url.isNotBlank() }
                                if (source != null) {
                                    playerLabLoadProgress = maxOf(playerLabLoadProgress, 0.58f)
                                    val baseMovie = catalogueMovies.firstOrNull { it.einthusanId.equals("2ZEY", true) && it.language.equals("tamil", true) }
                                        ?: CatalogMovie(title = "Jailer 2", language = "tamil", year = "—", genre = "", leadActor = "", director = "", description = "", id = "einthusan_2ZEY", einthusanId = "2ZEY", languageVerified = true)
                                    playerLabMovie = baseMovie.copy(
                                        title = "Jailer 2",
                                        directPlaybackUrl = source.url,
                                        directPlaybackMimeType = source.mimeType,
                                        directPlaybackLabel = source.label.ifBlank { "UHD requested" },
                                        directPlaybackHeaders = source.headers
                                    )
                                } else {
                                    playerLabError = if (result == null) "Einthusan stream resolution timed out. Please retry." else "Einthusan did not return a playable UHD stream for Jailer 2."
                                }
                                playerLabLoading = false
                            }
                        })
                    }
                    }
                }
            } else if (playerOpen && selectedMovie != null) {
                var normalPlayerProgress by remember(selectedMovie?.id) { mutableFloatStateOf(0.08f) }
                PlayerLabScreen(
                    movie = selectedMovie!!,
                    accountRepository = accountRepository,
                    guestMode = guestMode,
                    initialQuality = selectedPlaybackQuality,
                    resumePositionMs = watchProgress.firstOrNull { it.movieId == selectedMovie!!.id }?.positionMs ?: 0L,
                    onProgress = { positionMs, durationMs, playbackQuality ->
                        if (durationMs > 0L) {
                            watchProgress = if (positionMs >= durationMs - 30_000L) {
                                watchProgress.filterNot { it.movieId == selectedMovie!!.id }
                            } else {
                                (watchProgress.filterNot { it.movieId == selectedMovie!!.id } +
                                    WatchProgress(selectedMovie!!.id, positionMs, durationMs, movieSnapshot = selectedMovie, playbackQuality = playbackQuality))
                                    .sortedByDescending { it.updatedAt }
                            }
                        }
                    },
                    logoUrl = playerLoadingArtwork[selectedMovie!!.id]?.second,
                    backdropUrl = playerLoadingArtwork[selectedMovie!!.id]?.first
                        ?: selectedMovie!!.backgroundUrl?.takeIf { it.isNotBlank() },
                    onLookupPlayerLabArtwork = { movie ->
                        artworkRepository.lookupPlayerLabArtwork(movie.einthusanId ?: movie.id.removePrefix("einthusan_"), movie.title, movie.year, movie.language)
                    },
                    loadProgress = normalPlayerProgress,
                    onLoadProgress = { normalPlayerProgress = maxOf(normalPlayerProgress, it) },
                    onBack = {
                        playerOpen = false
                        if (selectedMovie?.id?.startsWith("test-scene-") == true) selectedMovie = null
                    }
                )
            } else {
                Column(
                    Modifier.fillMaxSize().padding(horizontal = 52.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Keep navigation outside the scrolling content so TV focus and long
                    // shelves can never push the app's primary navigation off-screen.
                    val detailsEntryFocus = if (selectedMovie != null) detailsPlayFocus else null
                    TopNavigation(page, language, accountState is AccountState.SignedIn || accountState is AccountState.Error, guestMode, { destination ->
                        page = if (destination == "GUEST" || destination == "PROFILE" || destination == "SETTINGS") "SETTINGS" else destination
                        selectedMovie = null
                        playerOpen = false
                        // MOVIES is also the way back out of a Search sub-screen.
                        // Reset this even when page is already MOVIES, otherwise the
                        // Alphabet option remains selected and the landing menu is hidden.
                        if (destination == "MOVIES") {
                            searchSelectedOption = null
                            searchAlphabetPage = 0
                        }
                        if (destination == "HOME") revealFeatured("Home navigation selection")
                    }, homeNavFocus, moviesNavFocus, searchNavFocus, myListNavFocus, signInNavFocus,
                        detailsEntryFocus ?: homePlayFocusRequester,
                        detailsEntryFocus ?: exploreLanguageEntryFocus,
                        detailsEntryFocus ?: searchTitleFocus,
                        detailsEntryFocus ?: myListEntryFocus,
                        detailsEntryFocus ?: if (accountState is AccountState.SignedIn || guestMode) settingsEntryFocus else signInEmailFocus)

                    // Keep the featured hero outside the vertically scrolling shelf viewport.
                    // Focus changes inside its buttons can no longer move the banner itself.
                    Column(
                        Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                    // The featured banner and every Home shelf share one scroll container.
                    // The feature banner belongs to the same scroll area as the shelves below it.
                    // Up returns to navigation without changing scroll; Down reveals the next shelf.
                    AnimatedVisibility(
                        visible = selectedMovie == null && page == "HOME" && featuredHeroVisible,
                        enter = fadeIn(animationSpec = tween(240)) +
                            slideInVertically(
                                initialOffsetY = { -it / 10 },
                                animationSpec = tween(280)
                            ) + expandVertically(
                                expandFrom = Alignment.Top,
                                animationSpec = tween(280)
                            ),
                        exit = fadeOut(animationSpec = tween(160)) +
                            slideOutVertically(
                                targetOffsetY = { -it / 10 },
                                animationSpec = tween(220)
                            ) + shrinkVertically(
                                shrinkTowards = Alignment.Top,
                                animationSpec = tween(260)
                            )
                    ) {
                        Box(
                            Modifier.fillMaxWidth()
                                .padding(top = 12.dp)
                                .height(340.dp)
                                // Give the featured synopsis enough vertical room while the inline trailer plays.
                                // on typical TV viewports when a bottom-aligned action receives focus.
                                .focusGroup()
                                // Keep the embedded YouTube WebView outside Compose clipping.
                                // Some Fire TV video surfaces render transparent when an ancestor
                                // applies a rounded clip layer.
                        ) {
                            val verifiedFeature = featuredMovieSelection
                            if (verifiedFeature != null) {
                                // Only show a film independently verified as Tamil and matched
                                // to a landscape backdrop. Never label an unverified title Tamil.
                                val (featuredMovie, featuredBackdrop) = verifiedFeature
                                FeaturedHero(
                                    movie = featuredMovie.copy(backgroundUrl = featuredBackdrop),
                                    enableInlineTrailer = true,
                                    // Do not scroll the parent when Play receives focus.
                                    // Android TV's bring-into-view handling already keeps the focused
                                    // button visible; a second animation here crops the banner.
                                    onHeroFocus = { focused ->
                                        TrailerDiagnostics.record(context, "FOCUS featured hero focused=$focused; hero is outside shelf scroll viewport")
                                    },
                                    // The selected feature already carries its verified still; avoid a duplicate artwork request here.
                                    onLookupArtwork = { null },
                                    onPlay = { returnFocusKey = null; selectedPlaybackQuality = PlaybackRequest.Quality.AUTO; selectedMovie = featuredMovie; playerOpen = true },
                                    onDetails = { returnFocusKey = null; selectedMovie = featuredMovie },
                                    onLookupTrailer = { movie: CatalogMovie ->
                                        // Result-page cards already carry a validated trailer ID.
                                        // Use it directly for website search results; Home/feed
                                        // entries still verify the movie page before trusting a feed ID.
                                        val directWebsiteTrailer = movie.trailerId
                                            ?.takeIf { movie.id.startsWith("einthusan_") && it.matches(Regex("[A-Za-z0-9_-]{11}")) }
                                        val movieWebsiteId = movie.einthusanId ?: movie.id.removePrefix("einthusan_")
                                        val websiteTrailer = directWebsiteTrailer ?: movieWebsiteId.takeIf { it.isNotBlank() }?.let { id ->
                                            artworkRepository.lookupWebsiteTrailer(id, movie.language)
                                        }
                                        // Only dubbed entries may borrow a trailer, and only from
                                        // an original-language record sharing the exact IMDb/Wiki identity.
                                        val originalLanguageTrailer = if (movie.isDubbed && websiteTrailer.isNullOrBlank()) {
                                            val wikiIdentity = movieWebsiteId.takeIf { it.isNotBlank() }
                                                ?.let { castSnapshotStore.findByMovieId(it, movie.language) }
                                                ?.getAsString("wiki_url")
                                            wikiIdentity?.let(castSnapshotStore::findOriginalLanguageTrailerByWikiUrl)
                                                ?.substringAfter("v=", "")?.takeIf { it.matches(Regex("[A-Za-z0-9_-]{11}")) }
                                        } else null
                                        websiteTrailer
                                            ?: originalLanguageTrailer
                                            ?: movie.trailerId?.takeIf { it.matches(Regex("[A-Za-z0-9_-]{11}")) }
                                            ?: artworkRepository.lookupTrailer(
                                                movie.id, movie.title, movie.year, movie.language
                                            ) { message -> TrailerDiagnostics.record(context, message) }
                                    },
                                    onWatchTrailer = { trailerId ->
                                        runCatching {
                                            val youtubeUri = Uri.parse("https://www.youtube.com/watch?v=$trailerId")
                                            val youtubePackages = listOf("com.google.android.youtube.tv", "com.google.android.youtube")
                                            val installedPackage = youtubePackages.firstOrNull { packageName ->
                                                runCatching { context.packageManager.getPackageInfo(packageName, 0) }.isSuccess
                                            }
                                            val youtubeIntent = if (installedPackage != null) {
                                                Intent("com.google.android.youtube.intent.action.WATCH", youtubeUri).setPackage(installedPackage)
                                            } else {
                                                Intent(Intent.ACTION_VIEW, youtubeUri).setPackage("com.amazon.cloud9")
                                            }
                                            context.startActivity(youtubeIntent)
                                        }
                                    },
                                    playFocusRequester = homePlayFocusRequester,
                                    upFocusRequester = homeNavFocus,
                                    downFocusRequester = if (hasContinueMovies) continueWatchingEntryFocus else recentEntryFocus,
                                    onDownPressed = {
                                        // Remove the hero before moving into the shelves so they can
                                        // use the full viewport. Restore it explicitly on Up.
                                        featuredHeroVisible = false
                                        scope.launch {
                                            // Let the hero finish its short exit before moving focus
                                            // into the shelves' newly expanded viewport.
                                            delay(280)
                                            val target = if (hasContinueMovies) continueWatchingEntryFocus else recentEntryFocus
                                            runCatching { target.requestFocus() }
                                        }
                                    },
                                    // Up from either hero action returns to the fixed top navigation.
                                    onUpPressed = {
                                        runCatching { homeNavFocus.requestFocus() }
                                    }
                                )
                            } else {
                                // Keep the featured shelf and a valid focus target present while
                                // Matching-language verification/artwork is unavailable. Never substitute a
                                // potentially mislabelled film or a poster as a cinematic still.
                                Column(
                                    Modifier.fillMaxSize()
                                        .background(
                                            Brush.linearGradient(listOf(Color(0xFF252033), Color(0xFF11131D), Color(0xFF35202B))),
                                            RoundedCornerShape(13.dp)
                                        )
                                        .padding(horizontal = 30.dp, vertical = 24.dp),
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text("FEATURED ON EINTHUSAN", color = Color(0xFFFF6A9D), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                                    Spacer(Modifier.height(12.dp))
                                    Text(if (language == "All") "Discover cinema" else "$language cinema", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        if (language == "All") "We're selecting a film and cinematic artwork from your catalogue." else "We're selecting a verified $language film and its cinematic artwork.",
                                        color = Color.White.copy(alpha = 0.82f), fontSize = 14.sp
                                    )
                                    Spacer(Modifier.height(18.dp))
                                    PrimaryButton(
                                        if (language == "All") "Browse films" else "Browse $language films",
                                        onClick = { page = "MOVIES" },
                                        focusRequester = homePlayFocusRequester
                                    )
                                }
                            }
                        }
                    }


                    // Only shelves and non-Home pages scroll. The featured hero above is fixed.
                    Column(
                        Modifier.weight(1f).fillMaxWidth()
                            .onGloballyPositioned { homeContentLaidOut = true }
                            .then(
                                if (
                                    selectedMovie == null &&
                                    page != "SETTINGS" &&
                                    page != "HOME DIAGNOSTICS" &&
                                    !(page == "MOVIES" && searchSelectedOption != null)
                                ) Modifier.verticalScroll(homeContentScrollState) else Modifier
                            ),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                    if (selectedMovie != null) {
                        AnimatedVisibility(
                            visible = true,
                            enter = if (cinematicPreviewActive) {
                                fadeIn(tween(520, easing = FastOutSlowInEasing)) + scaleIn(initialScale = 0.94f, animationSpec = tween(680, easing = FastOutSlowInEasing))
                            } else fadeIn(tween(120)),
                            exit = if (cinematicPreviewActive) {
                                fadeOut(tween(220, easing = FastOutSlowInEasing)) + scaleOut(targetScale = 0.985f, animationSpec = tween(240, easing = FastOutSlowInEasing))
                            } else fadeOut(tween(80))
                        ) {
                        MovieDetails(
                            selectedMovie!!, selectedMovie!!.id in favourites,
                            guestMode = guestMode,
                            accountRepository = accountRepository,
                            onLookupArtwork = { movie -> artworkRepository.lookupArtwork(movie.id, movie.title, movie.year?.toString() ?: "", movie.language) },
                            onLookupPlayerLabArtwork = { movie ->
                                artworkRepository.lookupPlayerLabArtwork(movie.einthusanId ?: movie.id.removePrefix("einthusan_"), movie.title, movie.year, movie.language)
                            },
                            onPlayerLabArtworkResolved = { movieId, assets ->
                                playerLoadingArtwork = playerLoadingArtwork + (movieId to assets)
                            },
                            onLookupMarkers = { movie ->
                                val identityMovie = tv.einthusan.app.catalog.Movie(
                                    id = movie.id,
                                    title = movie.title,
                                    einthusanId = movie.einthusanId,
                                    language = movie.language,
                                    year = movie.year.toIntOrNull()
                                )
                                artworkRepository.lookupWebsiteSearchMarkersByIdentity(identityMovie)
                            },
                            onMarkersResolved = { markers ->
                                fun applyMarkers(item: CatalogMovie): CatalogMovie =
                                    if (item.id == markers.id ||
                                        (item.title.equals(markers.title, ignoreCase = true) &&
                                            item.language.equals(markers.language, ignoreCase = true) &&
                                            item.year.toIntOrNull() == markers.year)
                                    ) item.copy(
                                        einthusanId = markers.einthusanId ?: item.einthusanId,
                                        year = markers.year?.toString() ?: item.year,
                                        qualityLabel = mergeQualityLabels(item.qualityLabel, markers.qualityLabel),
                                        isDubbed = markers.isDubbed,
                                        hasSubtitles = markers.hasSubtitles
                                    ) else item
                                catalogueMovies = catalogueMovies.map(::applyMarkers)
                                remoteSearchMovies = remoteSearchMovies.map(::applyMarkers)
                                persistHomeCatalogueCache(context, catalogueMovies)
                            },
                            onLookupYear = { movie ->
                                val websiteMovie = tv.einthusan.app.catalog.Movie(
                                    id = movie.id,
                                    title = movie.title,
                                    einthusanId = movie.einthusanId,
                                    language = movie.language,
                                    year = movie.year.toIntOrNull()
                                )
                                val recoveredYear = artworkRepository.lookupWebsiteMovieMetadata(websiteMovie)?.year
                                if (recoveredYear != null) {
                                    // Feed the verified watch-page year back into the
                                    // catalogue lists so the tile is corrected as well
                                    // as the open details panel.
                                    val yearText = recoveredYear.toString()
                                    remoteSearchMovies = remoteSearchMovies.map { item ->
                                        if (item.id == movie.id && (item.year.isBlank() || item.year == "—")) item.copy(year = yearText) else item
                                    }
                                    catalogueMovies = catalogueMovies.map { item ->
                                        if (item.id == movie.id && (item.year.isBlank() || item.year == "—")) item.copy(year = yearText) else item
                                    }
                                }
                                recoveredYear?.toString()
                            },
                            onLookupTrailer = { movie ->
                                // Result-page cards already carry a validated trailer ID.
                                // Use it directly for website search results; Home/feed
                                // entries still verify the movie page before trusting a feed ID.
                                val directWebsiteTrailer = movie.trailerId
                                    ?.takeIf { movie.id.startsWith("einthusan_") && it.matches(Regex("[A-Za-z0-9_-]{11}")) }
                                val movieWebsiteId = movie.einthusanId ?: movie.id.removePrefix("einthusan_")
                                val websiteTrailer = directWebsiteTrailer ?: movieWebsiteId.takeIf { it.isNotBlank() }?.let { id ->
                                    artworkRepository.lookupWebsiteTrailer(id, movie.language)
                                }
                                // Only dubbed entries may borrow a trailer, and only from
                                // an original-language record sharing the exact IMDb/Wiki identity.
                                val originalLanguageTrailer = if (movie.isDubbed && websiteTrailer.isNullOrBlank()) {
                                    val wikiIdentity = movieWebsiteId.takeIf { it.isNotBlank() }
                                        ?.let { castSnapshotStore.findByMovieId(it, movie.language) }
                                        ?.getAsString("wiki_url")
                                    wikiIdentity?.let(castSnapshotStore::findOriginalLanguageTrailerByWikiUrl)
                                        ?.substringAfter("v=", "")?.takeIf { it.matches(Regex("[A-Za-z0-9_-]{11}")) }
                                } else null
                                websiteTrailer
                                    ?: originalLanguageTrailer
                                    ?: movie.trailerId?.takeIf { it.matches(Regex("[A-Za-z0-9_-]{11}")) }
                                    ?: artworkRepository.lookupTrailer(movie.id, movie.title, movie.year, movie.language) { message ->
                                        TrailerDiagnostics.record(context, message)
                                    }
                            },
                            cachedUhdAvailability = uhdAvailabilityState["${selectedMovie!!.einthusanId ?: selectedMovie!!.id}|${selectedMovie!!.language.lowercase()}"],
                            cachedFourKAvailability = fourKAvailabilityState["${selectedMovie!!.einthusanId ?: selectedMovie!!.id}|${selectedMovie!!.language.lowercase()}"],
                            onFourKAvailability = { available ->
                                val detail = selectedMovie
                                if (detail != null) saveFourKAvailability("${detail.einthusanId ?: detail.id}|${detail.language.lowercase()}", available)
                            },
                            onUhdAvailability = { available ->
                                val detail = selectedMovie
                                if (detail != null) saveUhdAvailability("${detail.einthusanId ?: detail.id}|${detail.language.lowercase()}", available)
                            },
                            onBack = { selectedMovie = null; cinematicPreviewActive = false },
                            quality = selectedPlaybackQuality,
                            onQualityChange = { selectedPlaybackQuality = it },
                            onPlay = { playerOpen = true },
                            onToggleSaved = {
                                // Use the same stable movie identity as browse cards.
                                // Titles can differ in punctuation/casing across catalogue sources.
                                val movie = selectedMovie!!
                                val movieId = movie.id
                                if (movieId in favourites) {
                                    favourites = favourites - movieId
                                    savedMovieSnapshots = savedMovieSnapshots.filterNot { it.id == movieId }
                                } else {
                                    favourites = favourites + movieId
                                    savedMovieSnapshots = (savedMovieSnapshots.filterNot { it.id == movieId } + movie)
                                }
                            },
                            backFocus = detailsBackFocus,
                            playFocus = detailsPlayFocus,
                            saveFocus = detailsSaveFocus,
                            upFocusRequester = when (page) {
                                "MOVIES", "SEARCH" -> moviesNavFocus
                                "MY LIST" -> myListNavFocus
                                "SIGN IN", "SETTINGS" -> signInNavFocus
                                else -> homeNavFocus
                            }
                        )
                        }
                    } else when (page) {
                        "MOVIES" -> SearchPage(
                            selectedLanguage = language,
                            selectedOption = searchSelectedOption,
                            onSelectedOption = { searchSelectedOption = it },
                            session = searchPageSession,
                            alphabetPage = searchAlphabetPage,
                            onAlphabetPage = { searchAlphabetPage = it },
                            query = query, onQuery = { query = it },
                            actor = actor, onActor = { actor = it },
                            director = director, onDirector = { director = it },
                            genre = genre, onGenre = { genre = it },
                            year = year, onYear = { year = it },
                            alphabetical = alphabetical, onAlphabetical = { alphabetical = it },
                            movies = searchFiltered, totalPages = remoteSearchTotalPages, totalResults = remoteSearchTotalResults, favourites = favourites,
                            onSelect = { movie, focusKey ->
                                returnFocusKey = focusKey
                                searchPageSession.returningFromYearDetails = searchSelectedOption == "Year"
                                detailReturnScrollPosition = homeContentScrollState.value
                                selectedMovie = movie
                            },
                            onToggleSaved = { title -> favourites = if (title in favourites) favourites - title else favourites + title },
                            focusRequesters = movieFocusRequesters, shelfStates = movieShelfStates,
                            gridStates = searchGridStates, restoreFocusKey = returnFocusKey,
                            titleFocus = searchTitleFocus, actorFocus = searchActorFocus, directorFocus = searchDirectorFocus,
                            homeFocus = homeNavFocus,
                            genreFocus = searchGenreFocus, yearFocus = searchYearFocus, resultsFocus = searchResultsFocus,
                            uhdAvailability = uhdAvailabilityState, fourKAvailability = fourKAvailabilityState, searchStatus = searchStatus, searchLoading = searchLoading,
                            onMovieFocused = { startUhdCheck(it, debounceMs = 250L) },
                            browseData = einthusanBrowseData, browseLoading = browseOptionsLoading,
                            castRole = castBrowseRole, onCastRole = { castBrowseRole = it; castDefaultMovies = emptyList() },
                            castDefaultMovies = castDefaultMovies,
                            onBrowseHref = { href ->
                                websiteBrowseQuery = when {
                                    href.isBlank() -> null
                                    href.startsWith("/") -> Uri.parse("https://einthusan.tv" + href).encodedQuery
                                    else -> Uri.parse("https://einthusan.tv/movie/results/?$href").encodedQuery
                                }
                                searchAlphabetPage = 0
                                query = ""
                                alphabetical = false
                            },
                            actors = discoveryActors, directors = einthusanBrowseData?.directors.orEmpty(), discoveryLoading = browseOptionsLoading,
                            onActorSelected = { actor = it; query = "" }, onDirectorSelected = { director = it; query = "" },
                            onOpenExploreMovies = { page = "SEARCH" }
                        )
                        "MY LIST" -> {
                            // Stable IDs are the canonical watchlist keys. Accept title keys too for
                            // entries saved by older app versions so existing lists survive upgrade.
                            // Merge Home catalogue records with saved Search/discovery snapshots.
                            // Stable IDs win; title matching preserves legacy favourites.
                            val saved = (catalogueMovies + savedMovieSnapshots)
                                .distinctBy { it.id }
                                .filter { it.id in favourites || it.title in favourites }
                                .map { auditEnrichedMovies[it.id] ?: it }
                            Box(
                                Modifier.fillMaxWidth().height(104.dp).background(
                                    Brush.horizontalGradient(listOf(Color(0xFF251116), Color(0xFF171717), SurfaceDark)),
                                    RoundedCornerShape(16.dp)
                                ).border(1.dp, Color(0xFFE50914).copy(alpha = 0.22f), RoundedCornerShape(16.dp))
                                    .padding(horizontal = 22.dp, vertical = 12.dp)
                            ) {
                                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text("YOUR COLLECTION", color = Color(0xFFFF6972), fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                                        Text(
                                            if (saved.isEmpty()) "Build your movie night list" else "Ready when you are",
                                            color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            if (saved.isEmpty()) "Save films from any movie card to keep them here." else "Your saved films, all in one place.",
                                            color = TextMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(
                                        modifier = Modifier.width(76.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(saved.size.toString(), color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Black)
                                        Text("SAVED", color = TextMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                                    }
                                }
                            }
                            if (saved.isEmpty()) {
                                EmptyState(
                                    "Your watchlist is waiting",
                                    "Explore the catalogue and tap + List on a film to add it to your collection.",
                                    actionLabel = "Explore movies",
                                    onAction = { page = "MOVIES" },
                                    actionFocusRequester = myListEntryFocus
                                )
                            } else {
                                ShelfHeading("Saved films", "Pick up where your next movie night begins")
                                MovieShelf(
                                    saved, favourites, "my-list", movieFocusRequesters, movieShelfStates, returnFocusKey,
                                    { movie, focusKey -> returnFocusKey = focusKey; selectedMovie = movie },
                                    { title -> favourites = favourites - title },
                                    firstItemFocusRequester = myListEntryFocus,
                                    onMovieFocused = { startUhdCheck(it) },
                                    uhdAvailability = uhdAvailabilityState, fourKAvailability = fourKAvailabilityState
                                )
                            }
                        }
                        "SIGN IN" -> SignInPage(
                            state = accountState,
                            onSignIn = { email, password ->
                                context.getSharedPreferences("user_preferences", android.content.Context.MODE_PRIVATE)
                                    .edit().putString("remembered_account_username", email.trim()).apply()
                                accountState = AccountState.SigningIn
                                scope.launch {
                                    accountState = accountRepository.signIn(SignInRequest(email, password.toCharArray()))
                                    if (accountState is AccountState.SignedIn) {
                                        guestMode = false
                                        appPreferences.edit().putBoolean("guest_mode", false).apply()
                                        page = "SETTINGS"
                                    }
                                }
                            },
                            onSignOut = { showSignOutConfirmation = true },
                            onContinueGuest = {
                                guestMode = true
                                appPreferences.edit().putBoolean("guest_mode", true).apply()
                                page = "HOME"
                            },
                            emailFocus = signInEmailFocus,
                            passwordFocus = signInPasswordFocus,
                            submitFocus = signInSubmitFocus,
                            rememberedUsername = context.getSharedPreferences("user_preferences", android.content.Context.MODE_PRIVATE)
                                .getString("remembered_account_username", "").orEmpty()
                        )
                        "TRAILER DIAGNOSTICS" -> TrailerDiagnosticsPage(
                            report = TrailerDiagnostics.read(context),
                            onBack = { page = "SETTINGS" }
                        )
                        "SETTINGS" -> SettingsPage(
                            versionName = BuildConfig.VERSION_NAME,
                            catalogueMovies = catalogueMovies,
                            onRunCatalogueAudit = { localIds, progress -> artworkRepository.auditWebsiteCatalogue(localIds, progress) },
                            languages = languages,
                            selectedLanguage = language,
                            onLanguageChange = {
                                language = it
                                appPreferences.edit().putString("catalogue_language", it).apply()
                            },
                            accountState = accountState,
                            guestMode = guestMode,
                            onSignIn = { page = "SIGN IN" },
                            onSignOut = { showSignOutConfirmation = true },
                            onHome = { page = "HOME" },
                            homeNavigationFocus = homeNavFocus,
                            entryFocus = settingsEntryFocus,
                            onShowTrailerDiagnostics = { page = "TRAILER DIAGNOSTICS" },
                            onDiagnosticPhaseChanged = { phase -> TrailerDiagnostics.setScreenPhase(context, phase) },
                            onRefreshAccount = {
                                scope.launch {
                                    val cached = accountRepository.cachedState()
                                    if (cached is AccountState.SignedIn) accountState = cached
                                    val refreshed = accountRepository.currentState()
                                    if (refreshed is AccountState.SignedIn || cached !is AccountState.SignedIn) {
                                        accountState = refreshed
                                    }
                                }
                            },
                            onClearTemporaryFiles = {
                                runCatching {
                                    context.cacheDir.deleteRecursively()
                                    context.cacheDir.mkdirs()
                                }
                            },
                            onAuditSnapshotUpdated = { auditSnapshotRevision++ }
                        )
                        "SEARCH" -> {
                            PageHeading("Explore Movies", "Browse the catalogue by language, genre and release year")
                            Text("LANGUAGE", color = TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                            FilterChips(languages, language, downEntryFocus = exploreGenreEntryFocus, firstChipFocusRequester = exploreLanguageEntryFocus) { language = it }
                            Text("GENRE", color = TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                            FilterChips(genres, genre, upEntryFocus = exploreLanguageEntryFocus, downEntryFocus = exploreYearEntryFocus, firstChipFocusRequester = exploreGenreEntryFocus) { genre = it }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("RELEASE YEAR", color = TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                                FilterChips(listOf("All", "2026", "2025", "2024", "2023", "2022", "2021", "2020"), year, upEntryFocus = exploreGenreEntryFocus, downEntryFocus = exploreMoviesEntryFocus, firstChipFocusRequester = exploreYearEntryFocus) { year = it }
                            }
                            Row(Modifier.fillMaxWidth().focusGroup(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text("${filtered.size} titles", color = TextMuted, fontSize = 12.sp)
                                Spacer(Modifier.weight(1f))
                                SecondaryButton(if (alphabetical) "Sort: A–Z" else "Sort: Featured", onClick = { alphabetical = !alphabetical })
                            }
                            MovieShelf(filtered, favourites, "movies", movieFocusRequesters, movieShelfStates, returnFocusKey, { movie, focusKey -> returnFocusKey = focusKey; selectedMovie = movie }, { title ->
                                favourites = if (title in favourites) favourites - title else favourites + title
                            }, upEntryFocus = exploreYearEntryFocus, firstItemFocusRequester = exploreMoviesEntryFocus,
                                onMovieFocused = { startUhdCheck(it) }, uhdAvailability = uhdAvailabilityState, fourKAvailability = fourKAvailabilityState)
                        }
                        else -> {
                            if (catalogueMovies.isEmpty()) {
                                PageHeading("Welcome to EinthusanTV", "Discover South Asian cinema")
                                EmptyState("Your cinema is getting ready", catalogStatus)
                            } else {
                                // Featured artwork is fixed above this scrolling shelf area.
                                Spacer(Modifier.height(18.dp))
                                if (continueMovies.isNotEmpty()) {
                                    ShelfHeading("Continue watching", "Pick up where you left off")
                                    MovieShelf(
                                        movies = continueShelfMovies,
                                        favourites = favourites,
                                        shelfId = "home-continue",
                                        focusRequesters = movieFocusRequesters,
                                        shelfStates = movieShelfStates,
                                        restoreFocusKey = returnFocusKey,
                                        onSelect = { movie, focusKey ->
                                            returnFocusKey = focusKey
                                            val progress = continueMovies.firstOrNull { it.first.id == movie.id }?.second
                                            selectedPlaybackQuality = runCatching {
                                                PlaybackRequest.Quality.valueOf(progress?.playbackQuality ?: PlaybackRequest.Quality.HD.name)
                                            }.getOrDefault(PlaybackRequest.Quality.HD)
                                            selectedMovie = movie
                                            playerOpen = true
                                        },
                                        onToggleSaved = { },
                                        onRemoveFromContinue = { movieId -> watchProgress = watchProgress.filterNot { it.movieId == movieId } },
                                        upEntryFocus = homePlayFocusRequester,
                                        downEntryFocus = recentEntryFocus,
                                        firstItemFocusRequester = continueWatchingEntryFocus,
                                        progressByMovie = continueProgressByMovie,
                                        playbackQualityByMovie = continueQualityByMovie,
                                        uhdAvailability = uhdAvailabilityState,
                                        fourKAvailability = fourKAvailabilityState,
                                        onMovieFocused = { startUhdCheck(it) },
                                        onUpPressed = {
                                            // The hero is removed while browsing shelves. Reattach it
                                            // before requesting its focus node; wait for layout frames
                                            // rather than relying on a fixed delay that can race on TV.
                                            scope.launch {
                                                homeContentScrollState.scrollTo(0)
                                                featuredHeroVisible = true
                                                var frames = 0
                                                while (frames < 24) {
                                                    withFrameNanos { }
                                                    frames++
                                                    homePlayFocusRequester.requestFocus()
                                                }
                                                homeNavFocus.requestFocus()
                                            }
                                        }
                                    )
                                }
                                        ShelfHeading("Recently Added", "Frequently requested movies. Yep. It's now online.")
                                MovieShelf(recentMovies, favourites, "home-recent", movieFocusRequesters, movieShelfStates, returnFocusKey, { movie, focusKey -> returnFocusKey = focusKey; selectedMovie = movie }, { title ->
                                    favourites = if (title in favourites) favourites - title else favourites + title
                                }, upEntryFocus = if (continueMovies.isNotEmpty()) continueWatchingEntryFocus else homePlayFocusRequester, downEntryFocus = recommendationsEntryFocus, firstItemFocusRequester = recentEntryFocus,
                                    onUpPressed = if (continueMovies.isEmpty()) {
                                        {
                                            // The featured hero is hidden while browsing shelves.
                                            // Restore it before requesting focus, otherwise the
                                            // Home Play FocusRequester points at a detached node.
                                            scope.launch {
                                                homeContentScrollState.scrollTo(0)
                                                featuredHeroVisible = true
                                                delay(320)
                                                runCatching { homePlayFocusRequester.requestFocus() }
                                            }
                                        }
                                    } else null,
                                    onMovieFocused = { startUhdCheck(it) }, uhdAvailability = uhdAvailabilityState, fourKAvailability = fourKAvailabilityState, isLoading = recentShelfLoading, reserveEmptyHeight = true)
                                HomeCatalogShelf(
                                    title = "Popularity",
                                    subtitle = "Popular films · official Einthusan selection · pages 1–5",
                                    movies = popularityMovies,
                                    shelfId = "home-popularity",
                                    favourites = favourites,
                                    focusRequesters = movieFocusRequesters,
                                    shelfStates = movieShelfStates,
                                    restoreFocusKey = returnFocusKey,
                                    onSelect = { movie, focusKey -> returnFocusKey = focusKey; selectedMovie = movie },
                                    onToggleSaved = { title -> favourites = if (title in favourites) favourites - title else favourites + title },
                                    upEntryFocus = recentEntryFocus,
                                    firstItemFocusRequester = popularityEntryFocus,
                                    onUpPressed = { runCatching { recentEntryFocus.requestFocus() } },
                                    onMovieFocused = { startUhdCheck(it) },
                                    uhdAvailability = uhdAvailabilityState,
                                    fourKAvailability = fourKAvailabilityState,
                                    emptyMessage = "No Popularity films are available right now.",
                                    onEmptyUp = { runCatching { recentEntryFocus.requestFocus() } },
                                    onEmptyDown = { runCatching { testShelfEntryFocus.requestFocus() } }
                                )                                val testShelfTitle = "Films you must watch"
                                ShelfHeading(testShelfTitle, "If you only watch a few, make these the ones.")
                                if (testShelfMovies.isNotEmpty()) {
                                    MovieShelf(
                                        testShelfMovies,
                                        favourites,
                                        "home-test-most-watched",
                                        movieFocusRequesters,
                                        movieShelfStates,
                                        returnFocusKey,
                                        { movie, focusKey ->
                                            returnFocusKey = focusKey
                                            selectedMovie = movie
                                        },
                                        { title ->
                                            favourites = if (title in favourites) favourites - title else favourites + title
                                        },
                                        upEntryFocus = popularityEntryFocus,
                                        downEntryFocus = regionalHitsEntryFocus,
                                        firstItemFocusRequester = testShelfEntryFocus,
                                        onUpPressed = {
                                            // Focus relocation already brings the target shelf into view.
                                            // Avoid racing it with a second fixed-distance scroll animation.
                                            runCatching { popularityEntryFocus.requestFocus() }
                                        },
                                        onMovieFocused = { startUhdCheck(it) },
                                        uhdAvailability = uhdAvailabilityState,
                                        fourKAvailability = fourKAvailabilityState
                                    )
                                } else {
                                    Box(
                                        Modifier.fillMaxWidth().height(150.dp)
                                            .background(Color(0xFF101010), RoundedCornerShape(12.dp))
                                            .focusRequester(testShelfEntryFocus)
                                            .onPreviewKeyEvent { event ->
                                                if (event.type == KeyEventType.KeyDown) {
                                                    when (event.key) {
                                                        Key.DirectionUp -> {
                                                            scope.launch {
                                                                // The empty Test Shelf is a focusable placeholder, not a LazyRow.
                                                                // Move the viewport far enough to expose the preceding shelf before
                                                                // handing focus back to its first card.
                                                                // Let Compose's focus relocation scroll the target into view.
                                                                runCatching { recommendationsEntryFocus.requestFocus() }
                                                            }
                                                            true
                                                        }
                                                        Key.DirectionDown -> {
                                                            scope.launch {
                                                                // Let Compose's focus relocation scroll the target into view.
                                                                runCatching { regionalHitsEntryFocus.requestFocus() }
                                                            }
                                                            true
                                                        }
                                                        else -> false
                                                    }
                                                } else false
                                            }
                                            .focusable(),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        Column(
                                            Modifier.padding(horizontal = 20.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(testShelfTitle, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                            Text("No audited Most Watched films available yet.", color = TextMuted, fontSize = 12.sp)
                                        }
                                    }
                                }

                                HomeCatalogShelf(
                                    title = "Coming Soon",
                                    subtitle = "Cinema Releases - in the works for online viewing.",
                                    movies = comingSoonMovies,
                                    shelfId = "home-coming-soon",
                                    favourites = favourites,
                                    focusRequesters = movieFocusRequesters,
                                    shelfStates = movieShelfStates,
                                    restoreFocusKey = returnFocusKey,
                                    onSelect = { movie, focusKey -> returnFocusKey = focusKey; selectedMovie = movie },
                                    onToggleSaved = { title -> favourites = if (title in favourites) favourites - title else favourites + title },
                                    upEntryFocus = testShelfEntryFocus,
                                    firstItemFocusRequester = comingSoonEntryFocus,
                                    onUpPressed = { runCatching { testShelfEntryFocus.requestFocus() } },
                                    onMovieFocused = { startUhdCheck(it) },
                                    uhdAvailability = uhdAvailabilityState,
                                    fourKAvailability = fourKAvailabilityState,
                                    emptyMessage = "No upcoming films are available right now.",
                                    onEmptyUp = { runCatching { testShelfEntryFocus.requestFocus() } },
                                    onEmptyDown = { runCatching { regionalHitsEntryFocus.requestFocus() } }
                                )

                                HomeCatalogShelf(
                                    title = "Regional Hits",
                                    subtitle = "Seriously - films worth the hassle of reading subtitles.",
                                    movies = regionalHitMovies,
                                    shelfId = "home-regional-hits",
                                    favourites = favourites,
                                    focusRequesters = movieFocusRequesters,
                                    shelfStates = movieShelfStates,
                                    restoreFocusKey = returnFocusKey,
                                    onSelect = { movie, focusKey -> returnFocusKey = focusKey; selectedMovie = movie },
                                    onToggleSaved = { title -> favourites = if (title in favourites) favourites - title else favourites + title },
                                    upEntryFocus = testShelfEntryFocus,
                                    firstItemFocusRequester = regionalHitsEntryFocus,
                                    onUpPressed = { runCatching { testShelfEntryFocus.requestFocus() } },
                                    onMovieFocused = { startUhdCheck(it) },
                                    uhdAvailability = uhdAvailabilityState,
                                    fourKAvailability = fourKAvailabilityState,
                                    emptyMessage = "No Regional Hits films are available right now.",
                                    onEmptyUp = { runCatching { testShelfEntryFocus.requestFocus() } },
                                    onEmptyDown = { runCatching { comingSoonEntryFocus.requestFocus() } }
                                )

                                HomeCatalogShelf(
                                    title = "Coming Soon",
                                    subtitle = "Popular films · official Einthusan selection · pages 1–5",
                                    movies = popularityMovies,
                                    shelfId = "home-popularity",
                                    favourites = favourites,
                                    focusRequesters = movieFocusRequesters,
                                    shelfStates = movieShelfStates,
                                    restoreFocusKey = returnFocusKey,
                                    onSelect = { movie, focusKey -> returnFocusKey = focusKey; selectedMovie = movie },
                                    onToggleSaved = { title -> favourites = if (title in favourites) favourites - title else favourites + title },
                                    upEntryFocus = regionalHitsEntryFocus,
                                    firstItemFocusRequester = popularityEntryFocus,
                                    onUpPressed = { runCatching { regionalHitsEntryFocus.requestFocus() } },
                                    onMovieFocused = { startUhdCheck(it) },
                                    uhdAvailability = uhdAvailabilityState,
                                    fourKAvailability = fourKAvailabilityState,
                                    emptyMessage = "No Popularity films are available right now.",
                                    onEmptyUp = { runCatching { regionalHitsEntryFocus.requestFocus() } },
                                    onEmptyDown = { runCatching { playerLabEntryFocus.requestFocus() } }
                                )

                                ShelfHeading("PLAYER LAB", "Experimental ExoPlayer · Jailer 2 UHD")
                                val playerLabUhdReady = testSceneQualityMovies.any { it.directPlaybackLabel?.contains("UHD", ignoreCase = true) == true }
                                Box(
                                    Modifier.fillMaxWidth().height(184.dp)
                                        .focusRequester(playerLabEntryFocus)
                                        .onPreviewKeyEvent { event ->
                                            if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionUp) {
                                                runCatching { popularityEntryFocus.requestFocus() }
                                                true
                                            } else false
                                        }
                                        .background(Color(0xFF101820), RoundedCornerShape(12.dp))
                                        .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(12.dp))
                                        .focusable()
                                        .clickable {
                                            playerLabOpen = true
                                            if (playerLabMovie == null && !playerLabLoading) {
                                                playerLabLoading = true
                                                playerLabLoadProgress = 0.12f
                                                playerLabError = null
                                                scope.launch {
                                                    val result = kotlinx.coroutines.withTimeoutOrNull(45_000L) {
                                                        EinthusanPlaybackRepository(accountRepository).resolve(
                                                            PlaybackRequest(movieId = "2ZEY", language = "tamil", preferredQuality = PlaybackRequest.Quality.UHD, guestMode = guestMode)
                                                        )
                                                    }
                                                    val source = (result as? PlaybackResult.Ready)?.sources?.firstOrNull { it.url.isNotBlank() }
                                                    if (source != null) {
                                                        playerLabLoadProgress = maxOf(playerLabLoadProgress, 0.58f)
                                                        val baseMovie = catalogueMovies.firstOrNull { it.einthusanId.equals("2ZEY", true) && it.language.equals("tamil", true) }
                                                            ?: CatalogMovie(title = "Jailer 2", language = "tamil", year = "—", genre = "", leadActor = "", director = "", description = "", id = "einthusan_2ZEY", einthusanId = "2ZEY", languageVerified = true)
                                                        playerLabMovie = baseMovie.copy(title = "Jailer 2", directPlaybackUrl = source.url, directPlaybackMimeType = source.mimeType, directPlaybackLabel = source.label.ifBlank { "UHD requested" }, directPlaybackHeaders = source.headers)
                                                    } else playerLabError = if (result == null) "Einthusan UHD resolution timed out." else "No playable UHD stream was returned."
                                                    playerLabLoading = false
                                                }
                                            }
                                        },
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color(0xFF102A35), Color(0xFF101018), Color(0xFF263044)))))
                                    Column(Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("EXPERIMENTAL PLAYER", color = Color(0xFF5ED7E8), fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.8.sp)
                                        Text("Jailer 2 · UHD", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                                        Text(if (playerLabUhdReady) "Test the custom cinematic playback experience" else "Waiting for a confirmed UHD stream…", color = Color.White.copy(alpha = 0.72f), fontSize = 12.sp)
                                        Text(if (playerLabUhdReady) "▶  LAUNCH PLAYER LAB" else "UHD STREAM NOT READY", color = if (playerLabUhdReady) Color(0xFF5ED7E8) else TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }



                            }
                        }
                    }
                    }
                    }
                }
            }
            }
        }
        }
    }


@Composable
private fun HomeCatalogShelf(
    title: String,
    subtitle: String,
    movies: List<CatalogMovie>,
    shelfId: String,
    favourites: Set<String>,
    focusRequesters: MutableMap<String, FocusRequester>,
    shelfStates: MutableMap<String, LazyListState>,
    restoreFocusKey: String?,
    onSelect: (CatalogMovie, String) -> Unit,
    onToggleSaved: (String) -> Unit,
    upEntryFocus: FocusRequester?,
    firstItemFocusRequester: FocusRequester,
    onUpPressed: (() -> Unit)?,
    onMovieFocused: (CatalogMovie) -> Unit,
    uhdAvailability: Map<String, Boolean>,
    fourKAvailability: Map<String, Boolean>,
    emptyMessage: String,
    onEmptyUp: () -> Unit,
    onEmptyDown: () -> Unit
) {
    ShelfHeading(title, subtitle)
    if (movies.isNotEmpty()) {
        MovieShelf(
            movies = movies,
            favourites = favourites,
            shelfId = shelfId,
            focusRequesters = focusRequesters,
            shelfStates = shelfStates,
            restoreFocusKey = restoreFocusKey,
            onSelect = onSelect,
            onToggleSaved = onToggleSaved,
            upEntryFocus = upEntryFocus,
            firstItemFocusRequester = firstItemFocusRequester,
            onUpPressed = onUpPressed,
            onMovieFocused = onMovieFocused,
            uhdAvailability = uhdAvailability,
            fourKAvailability = fourKAvailability
        )
    } else {
        Box(
            Modifier.fillMaxWidth().height(150.dp)
                .background(Color(0xFF101010), RoundedCornerShape(12.dp))
                .focusRequester(firstItemFocusRequester)
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionUp) {
                        onEmptyUp()
                        true
                    } else if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionDown) {
                        onEmptyDown()
                        true
                    } else false
                }
                .focusable(),
            contentAlignment = Alignment.CenterStart
        ) {
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(emptyMessage, color = TextMuted, fontSize = 12.sp)
            }
        }
    }
}
private data class PlayerLabSubtitle(val fileId: Long, val fileName: String, val release: String, val language: String, val hearingImpaired: Boolean, val downloads: Int)
private data class PlayerLabSubtitleSearchResult(
    val subtitles: List<PlayerLabSubtitle>,
    val attempts: Int,
    val upstreamMatches: Int,
    val unsupportedFiles: Int,
    val filesSeen: Int,
    val unsupportedExtensions: Int,
    val invalidFileIds: Int,
    val entriesWithoutFiles: Int
)
private suspend fun searchPlayerLabSubtitles(title: String, year: String, language: String): PlayerLabSubtitleSearchResult = withContext(Dispatchers.IO) {
 val base=tv.einthusan.app.BuildConfig.ARTWORK_SERVICE_BASE_URL.trimEnd('/')
 val query="title=${Uri.encode(title.trim())}&year=${Uri.encode(year.trim())}&language=${Uri.encode(language.trim())}"
 val c=(java.net.URL("$base/v1/subtitles/search?$query").openConnection() as java.net.HttpURLConnection).apply { requestMethod="GET"; connectTimeout=12000; readTimeout=30000 }
 try {
  val code=c.responseCode
  val raw=(if(code in 200..299)c.inputStream else c.errorStream)?.bufferedReader()?.use{it.readText()}.orEmpty()
  if(code !in 200..299) throw IllegalStateException(runCatching{JSONObject(raw).optString("error")}.getOrNull().orEmpty().ifBlank{"Subtitle search failed (HTTP $code)."})
  val response=JSONObject(raw)
  val rows=response.optJSONArray("results")?:JSONArray()
  val subtitles=buildList {
   for(i in 0 until rows.length()) {
    val x=rows.optJSONObject(i)?:continue
    val name=x.optString("fileName","").trim()
    val id=x.optLong("fileId",0L)
    // OpenSubtitles file_name is a release label, not a guaranteed extension.
    // The API has already validated the positive file_id; the real format is
    // determined from the downloaded file metadata/content.
    if(id>0) {
     add(PlayerLabSubtitle(id,name.ifBlank { "Subtitle file $id" },x.optString("release").ifBlank{name},x.optString("language",language),x.optBoolean("hearingImpaired"),x.optInt("downloadCount")))
    }
   }
  }
  PlayerLabSubtitleSearchResult(
   subtitles,
   response.optInt("completedAttempts", response.optInt("searchAttempts",0)),
   response.optInt("totalCount",0),
   response.optInt("unsupportedFileCount",0),
   response.optInt("filesSeen",0),
   response.optInt("unsupportedExtensionCount",0),
   response.optInt("invalidFileIdCount",0),
   response.optInt("entriesWithoutFiles",0)
  )
 } finally { c.disconnect() }
}
private suspend fun downloadPlayerLabSubtitle(fileId: Long, fileName: String, context: android.content.Context): File = withContext(Dispatchers.IO) {
 val base=tv.einthusan.app.BuildConfig.ARTWORK_SERVICE_BASE_URL.trimEnd('/')
 val c=(java.net.URL("$base/v1/subtitles/download").openConnection() as java.net.HttpURLConnection).apply { requestMethod="POST"; connectTimeout=12000; readTimeout=25000; doOutput=true; setRequestProperty("Content-Type","application/json") }
 try {
  c.outputStream.bufferedWriter().use{it.write(JSONObject().put("fileId",fileId).toString())}
  val code=c.responseCode; val raw=(if(code in 200..299)c.inputStream else c.errorStream)?.bufferedReader()?.use{it.readText()}.orEmpty()
  if(code !in 200..299) throw IllegalStateException(runCatching{JSONObject(raw).optString("error")}.getOrNull().orEmpty().ifBlank{"Subtitle download failed (HTTP $code)."})
  val response=JSONObject(raw)
  val bytes=android.util.Base64.decode(response.getString("contentBase64"),android.util.Base64.DEFAULT)
  require(bytes.isNotEmpty()&&bytes.size<=5*1024*1024){"Subtitle file is empty or too large."}
  // Search-result file_name is a release label and commonly has no extension.
  // Use the authoritative filename from the /download response; if it also
  // lacks one, inspect the subtitle text signature before defaulting to SRT.
  val downloadedName=response.optString("fileName").ifBlank{fileName}
  val responseExt=downloadedName.substringAfterLast(".", "").lowercase(Locale.ROOT)
  val textPreview=bytes.toString(Charsets.UTF_8).trimStart('\uFEFF',' ','\n','\r')
  val detectedExt=when {
   responseExt in setOf("srt","vtt","ass","ssa") -> responseExt
   textPreview.startsWith("WEBVTT",true) -> "vtt"
   textPreview.startsWith("[Script Info]",true) -> "ass"
   else -> "srt"
  }
  File(context.cacheDir,"playerlab_subtitle_$fileId.$detectedExt").apply{writeBytes(bytes)}
 } finally { c.disconnect() }
}
private data class PlayerLabSubtitleCue(val startMs: Long, val endMs: Long, val text: String)

private fun parsePlayerLabSubtitleTime(value: String, centiseconds: Boolean = false): Long? {
    val parts = value.trim().replace(',', '.').split(':')
    if (parts.size !in 2..3) return null
    val seconds = parts.last().split('.')
    val wholeSeconds = seconds.firstOrNull()?.toLongOrNull() ?: return null
    val fraction = seconds.getOrNull(1)?.padEnd(if (centiseconds) 2 else 3, '0')
        ?.take(if (centiseconds) 2 else 3)?.toLongOrNull() ?: 0L
    val minute = parts[parts.size - 2].toLongOrNull() ?: return null
    val hour = if (parts.size == 3) parts[0].toLongOrNull() ?: return null else 0L
    return hour * 3_600_000L + minute * 60_000L + wholeSeconds * 1_000L +
        if (centiseconds) fraction * 10L else fraction
}

private fun parsePlayerLabSubtitleCues(file: File): List<PlayerLabSubtitleCue> {
    val source = file.readText(Charsets.UTF_8).removePrefix("\uFEFF")
    val extension = file.extension.lowercase(Locale.ROOT)
    val cues = mutableListOf<PlayerLabSubtitleCue>()
    if (extension == "ass" || extension == "ssa") {
        val time = Regex("""^Dialogue:[^,]*,([^,]+),([^,]+),[^,]*,[^,]*,[^,]*,[^,]*,[^,]*,[^,]*,(.*)$""")
        source.lineSequence().forEach { line ->
            val match = time.find(line.trim()) ?: return@forEach
            val start = parsePlayerLabSubtitleTime(match.groupValues[1], true) ?: return@forEach
            val end = parsePlayerLabSubtitleTime(match.groupValues[2], true) ?: return@forEach
            val text = match.groupValues[3].replace(Regex("""\{[^}]*}"""), "")
                .replace("\\N", "\n").replace("\\n", "\n").trim()
            if (text.isNotBlank() && end > start) cues += PlayerLabSubtitleCue(start, end, text)
        }
    } else {
        val block = Regex(
            """(?m)(\d{1,2}:\d{2}(?::\d{2})?[,.]\d{1,3})\s*-->\s*(\d{1,2}:\d{2}(?::\d{2})?[,.]\d{1,3})[^\r\n]*\r?\n([\s\S]*?)(?=\r?\n\s*\r?\n|$)"""
        )
        block.findAll(source).forEach { match ->
            fun normaliseTime(raw: String): String {
                val parts = raw.replace(',', '.').split(':')
                return if (parts.size == 2) "00:$raw" else raw
            }
            val start = parsePlayerLabSubtitleTime(normaliseTime(match.groupValues[1])) ?: return@forEach
            val end = parsePlayerLabSubtitleTime(normaliseTime(match.groupValues[2])) ?: return@forEach
            val text = match.groupValues[3].lineSequence()
                .filterNot { it.trim().matches(Regex("""\d+""")) }
                .joinToString("\n") { it.replace(Regex("""<[^>]+>"""), "").trim() }.trim()
            if (text.isNotBlank() && end > start) cues += PlayerLabSubtitleCue(start, end, text)
        }
    }
    return cues.sortedBy { it.startMs }
}

private fun createShiftedPlayerLabSubtitle(source: File, offsetSeconds: Float, context: android.content.Context): File {
    val extension = source.extension.lowercase(Locale.ROOT)
    val offsetMs = (offsetSeconds * 1000f).toLong()
    val original = source.readText(Charsets.UTF_8)
    val shifted = when (extension) {
        "srt", "vtt" -> {
            val timestamp = Regex("""(?<!\d)(\d{1,2}:\d{2}:\d{2}[,.]\d{3})(?!\d)""")
            timestamp.replace(original) { match ->
                val raw = match.value
                val parts = raw.replace(',', '.').split(':')
                val millisParts = parts[2].split('.')
                val total = (parts[0].toLong() * 3600_000L) +
                    (parts[1].toLong() * 60_000L) +
                    (millisParts[0].toLong() * 1000L) + millisParts[1].toLong()
                val adjusted = (total + offsetMs).coerceAtLeast(0L)
                val hours = adjusted / 3_600_000L
                val minutes = (adjusted % 3_600_000L) / 60_000L
                val seconds = (adjusted % 60_000L) / 1000L
                val millis = adjusted % 1000L
                "%02d:%02d:%02d%s%03d".format(Locale.ROOT, hours, minutes, seconds,
                    if (raw.contains(',')) "," else ".", millis)
            }
        }
        "ass", "ssa" -> {
            val dialogue = Regex("""(?m)^(Dialogue:\s*[^,]*,)(\d+:\d{2}:\d{2}\.\d{2})(,)(\d+:\d{2}:\d{2}\.\d{2})(,)""")
            dialogue.replace(original) { match ->
                fun shiftAss(value: String): String {
                    val p = value.split(':')
                    val sec = p[2].split('.')
                    val ms = (p[0].toLong() * 3600_000L) + (p[1].toLong() * 60_000L) +
                        (sec[0].toLong() * 1000L) + (sec[1].toLong() * 10L)
                    val adjusted = (ms + offsetMs).coerceAtLeast(0L)
                    return "%d:%02d:%02d.%02d".format(Locale.ROOT, adjusted / 3_600_000L,
                        (adjusted % 3_600_000L) / 60_000L, (adjusted % 60_000L) / 1000L,
                        (adjusted % 1000L) / 10L)
                }
                match.groupValues[1] + shiftAss(match.groupValues[2]) + match.groupValues[3] +
                    shiftAss(match.groupValues[4]) + match.groupValues[5]
            }
        }
        else -> original
    }
    return File(context.cacheDir, "playerlab_subtitle_shifted_${source.nameWithoutExtension}_${offsetMs}ms.$extension")
        .apply { writeText(shifted, Charsets.UTF_8) }
}

private fun subtitleLanguageTag(language:String):String=when(language.lowercase(Locale.ROOT)){
 "tamil"->"ta";"telugu"->"te";"hindi"->"hi";"malayalam"->"ml";"kannada"->"kn";"bengali"->"bn";"punjabi"->"pa";"marathi"->"mr";else->language.take(2).lowercase(Locale.ROOT)
}

@Composable
private fun PlayerLabLogoProgress(
    logoUrl: String?,
    title: String,
    progress: Float,
    modifier: Modifier = Modifier,
    onFillComplete: (() -> Unit)? = null
) {
    val targetFill = progress.coerceIn(0f, 1f)
    // Follow real resolver/buffer progress directly. The previous ease-in curve
    // compounded with a low-stiffness spring, making small updates look stalled
    // before the animation rushed to catch up. A responsive spring smooths each
    // real milestone without inventing progress or restarting a long tween.
    val fill by animateFloatAsState(
        targetValue = targetFill,
        animationSpec = spring(dampingRatio = 1f, stiffness = 180f),
        label = "playerLabLogoFillProgress",
        finishedListener = { value -> if (value >= 0.999f) onFillComplete?.invoke() }
    )
    val imageAvailable = !logoUrl.isNullOrBlank()
    Box(modifier = modifier.clipToBounds(), contentAlignment = Alignment.Center) {
        // Both layers are measured at the exact same full size. Only the drawing
        // of the foreground layer is clipped; narrowing its layout would cause
        // Compose to re-scale the image or wrap the fallback title into a second line.
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
            if (imageAvailable) {
                AsyncImage(
                    model = logoUrl,
                    contentDescription = "$title logo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().graphicsLayer { alpha = 0.24f }
                )
            } else {
                Text(
                    title,
                    color = Color.White.copy(alpha = 0.24f),
                    fontSize = 50.sp,
                    fontWeight = FontWeight.Black,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        Box(
            Modifier.fillMaxSize().drawWithContent {
                clipRect(right = size.width * fill) {
                    this@drawWithContent.drawContent()
                }
            },
            contentAlignment = Alignment.CenterStart
        ) {
            if (imageAvailable) {
                AsyncImage(
                    model = logoUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    title,
                    color = Color(0xFF35E2E5),
                    fontSize = 50.sp,
                    fontWeight = FontWeight.Black,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
private fun applyPlayerLabSubtitleStyle(
    playerView: androidx.media3.ui.PlayerView?,
    textSizeSp: Float,
    colourIndex: Int,
    backgroundEnabled: Boolean
) {
    val foreground = when (colourIndex.coerceIn(0, 3)) {
        1 -> android.graphics.Color.YELLOW
        2 -> android.graphics.Color.CYAN
        3 -> android.graphics.Color.GREEN
        else -> android.graphics.Color.WHITE
    }
    val background = if (backgroundEnabled) 0x99000000.toInt() else android.graphics.Color.TRANSPARENT
    playerView?.subtitleView?.apply {
        setStyle(androidx.media3.ui.CaptionStyleCompat(
            foreground, background, android.graphics.Color.TRANSPARENT,
            androidx.media3.ui.CaptionStyleCompat.EDGE_TYPE_OUTLINE, android.graphics.Color.BLACK, null
        ))
        setFixedTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, textSizeSp)
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun PlayerLabScreen(
    movie: CatalogMovie,
    accountRepository: EinthusanAccountRepository,
    guestMode: Boolean,
    initialQuality: PlaybackRequest.Quality,
    resumePositionMs: Long,
    onProgress: (Long, Long, String) -> Unit,
    logoUrl: String?,
    backdropUrl: String?,
    onLookupPlayerLabArtwork: suspend (CatalogMovie) -> Pair<String?, String?>?,
    loadProgress: Float,
    onLoadProgress: (Float) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var activeLogoUrl by remember(movie.id) { mutableStateOf(logoUrl) }
    var activeBackdropUrl by remember(movie.id) { mutableStateOf(backdropUrl) }
    LaunchedEffect(movie.id, logoUrl, backdropUrl) {
        if (activeLogoUrl.isNullOrBlank() || activeBackdropUrl.isNullOrBlank()) {
            val assets = runCatching { onLookupPlayerLabArtwork(movie) }.getOrNull()
            if (activeBackdropUrl.isNullOrBlank()) {
                activeBackdropUrl = assets?.first ?: movie.backgroundUrl?.takeIf { it.isNotBlank() }
            }
            if (activeLogoUrl.isNullOrBlank()) activeLogoUrl = assets?.second
        }
    }
    val player = remember(context) { androidx.media3.exoplayer.ExoPlayer.Builder(context).build().apply {
        volume = 0f // Keep audio behind the logo until the first-frame handoff completes.
        trackSelectionParameters = trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_TEXT, true).build()
    } }
    DisposableEffect(player) {
        PlayerLabRemoteKeys.activePlayer = player
        onDispose {
            if (PlayerLabRemoteKeys.activePlayer === player) PlayerLabRemoteKeys.activePlayer = null
        }
    }
    val rootFocus = remember { FocusRequester() }
    val playPauseFocus = remember { FocusRequester() }
    val rewindFocus = remember { FocusRequester() }
    val forwardFocus = remember { FocusRequester() }
    val subtitleToggleFocus = remember { FocusRequester() }
    val subtitleBackFocus = remember { FocusRequester() }
    val settingsGearFocus = remember { FocusRequester() }
    val settingsMenuFocus = remember { FocusRequester() }
    val seekFocus = remember { FocusRequester() }
    var chromeVisible by remember { mutableStateOf(false) }
    var position by remember { mutableFloatStateOf(0f) }
    var duration by remember { mutableLongStateOf(0L) }
    var playing by remember { mutableStateOf(false) }
    var buffering by remember { mutableStateOf(false) }
    var firstFrameRendered by remember { mutableStateOf(false) }
    var logoFillComplete by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var videoDimensions by remember { mutableStateOf("— × —") }
    var focusedAction by remember { mutableStateOf("") }
    var playbackSpeed by remember { mutableFloatStateOf(1f) }
    var subtitlesEnabled by remember { mutableStateOf(false) }
    var showSubtitleSettings by remember { mutableStateOf(false) }
    var showSubtitleSearch by remember { mutableStateOf(false) }
    var subtitleTextSize by remember { mutableFloatStateOf(24f) }
    var subtitleDelaySeconds by remember { mutableFloatStateOf(0f) }
    var subtitleTextColour by remember { mutableIntStateOf(0) }
    var subtitleBackgroundEnabled by remember { mutableStateOf(true) }
    var playerViewRef by remember { mutableStateOf<androidx.media3.ui.PlayerView?>(null) }
    var audioLanguage by remember { mutableStateOf("Auto") }
    var status by remember { mutableStateOf("Preparing playback…") }
    var quality by remember(movie.id) {
        mutableStateOf(
            if (guestMode && initialQuality in setOf(PlaybackRequest.Quality.AUTO, PlaybackRequest.Quality.UHD, PlaybackRequest.Quality.FOUR_K)) {
                if ("HD" in websiteQualityLabels(movie.qualityLabel)) PlaybackRequest.Quality.HD else PlaybackRequest.Quality.SD
            } else initialQuality
        )
    }
    var resumeApplied by remember(movie.id) { mutableStateOf(false) }
    var availableAudioLanguages by remember { mutableStateOf(emptyList<String>()) }
    var availableTextLanguages by remember { mutableStateOf(emptyList<String>()) }
    var subtitleSearchLanguage by remember { mutableStateOf("English") }
    var subtitleResults by remember { mutableStateOf(emptyList<PlayerLabSubtitle>()) }
    var subtitleBusy by remember { mutableStateOf(false) }
    var subtitleStatus by remember { mutableStateOf("") }
    var activeExternalSubtitle by remember { mutableStateOf("") }
    var externalSubtitleCues by remember { mutableStateOf(emptyList<PlayerLabSubtitleCue>()) }
    var subtitleOverlayText by remember { mutableStateOf("") }
    var pendingExternalSubtitleLanguage by remember { mutableStateOf<String?>(null) }
    var pendingExternalSubtitleResumePositionMs by remember { mutableStateOf<Long?>(null) }
    var externalSubtitleSourceFile by remember { mutableStateOf<File?>(null) }
    var appliedSubtitleDelaySeconds by remember { mutableFloatStateOf(0f) }
    val subtitleSearchFocus = remember { FocusRequester() }
    val subtitleSearchBackFocus = remember { FocusRequester() }
    val subtitleOpenSearchFocus = remember { FocusRequester() }
    val subtitleDelayFocus = remember { FocusRequester() }
    val subtitleTextSizeFocus = remember { FocusRequester() }
    val subtitleAutoFocus = remember { FocusRequester() }
    val subtitleLanguageFocus = remember { FocusRequester() }
    val subtitleTextColourFocus = remember { FocusRequester() }
    val subtitleBackgroundFocus = remember { FocusRequester() }
    val subtitleResultFocus = remember(subtitleResults) {
        List(subtitleResults.take(6).size) { FocusRequester() }
    }

    LaunchedEffect(subtitleDelaySeconds, externalSubtitleSourceFile) {
        if (externalSubtitleSourceFile == null) return@LaunchedEffect
        if (kotlin.math.abs(subtitleDelaySeconds - appliedSubtitleDelaySeconds) < 0.01f) return@LaunchedEffect
        delay(350)
        // Subtitle timing is applied against the live playback clock by the overlay
        // renderer below. Never replace/prepare the video source to change a delay.
        appliedSubtitleDelaySeconds = subtitleDelaySeconds
        subtitleStatus = "Subtitle delay: ${if (subtitleDelaySeconds > 0) "+" else ""}${subtitleDelaySeconds.toInt()} s"
    }

    BackHandler(enabled = showSettings || showSubtitleSettings || showSubtitleSearch) {
        if (showSubtitleSearch) showSubtitleSearch = false else if (showSubtitleSettings) showSubtitleSettings = false else showSettings = false
    }

    DisposableEffect(player) {
        val listener = object : androidx.media3.common.Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                videoDimensions = if (videoSize.width > 0 && videoSize.height > 0) "${videoSize.width} × ${videoSize.height}" else "— × —"
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                buffering = playbackState == androidx.media3.common.Player.STATE_BUFFERING
                if (playbackState == androidx.media3.common.Player.STATE_READY) {
                    status = movie.directPlaybackLabel ?: "Ready"
                    if (!resumeApplied && resumePositionMs > 0L) {
                        player.seekTo(resumePositionMs)
                        resumeApplied = true
                    }
                    // Some Fire TV devices ignore the initial start position while the
                    // replacement media source is still resolving its timeline. Re-apply
                    // the saved position once the new timeline is ready.
                    pendingExternalSubtitleResumePositionMs?.let { savedPosition ->
                        player.seekTo(savedPosition)
                        pendingExternalSubtitleResumePositionMs = null
                    }
                } else if (playbackState == androidx.media3.common.Player.STATE_ENDED) status = "Playback complete"
            }
            override fun onRenderedFirstFrame() {
                onLoadProgress(1f)
                firstFrameRendered = true
            }
            override fun onCues(cueGroup: androidx.media3.common.text.CueGroup) {
                // Preserve any native/embedded cues. External OpenSubtitles files use
                // the non-disruptive playback-clock overlay renderer.
                playerViewRef?.subtitleView?.setCues(cueGroup.cues)
            }
            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
                val audio = linkedSetOf<String>()
                val text = linkedSetOf<String>()
                tracks.groups.forEach { group ->
                    val type = group.type
                    for (i in 0 until group.length) {
                        val format = group.getTrackFormat(i)
                        val label = format.label?.takeIf { it.isNotBlank() }
                            ?: format.language?.takeIf { it.isNotBlank() }?.let { java.util.Locale.forLanguageTag(it).getDisplayName() }
                            ?: if (type == androidx.media3.common.C.TRACK_TYPE_AUDIO) "Audio track ${i + 1}" else "Subtitle ${i + 1}"
                        if (type == androidx.media3.common.C.TRACK_TYPE_AUDIO) audio.add(label)
                        if (type == androidx.media3.common.C.TRACK_TYPE_TEXT) text.add(label)
                    }
                }
                availableAudioLanguages = audio.toList()
                availableTextLanguages = text.toList()

                // Explicitly select the side-loaded track group. Preferred-language
                // matching alone is unreliable on some Fire TV / Media3 builds.
                val pendingLanguage = pendingExternalSubtitleLanguage
                if (pendingLanguage != null) {
                    val matchingGroup = tracks.groups.firstOrNull { group ->
                        group.type == androidx.media3.common.C.TRACK_TYPE_TEXT &&
                            (0 until group.length).any { index ->
                                val trackLanguage = group.getTrackFormat(index).language.orEmpty()
                                trackLanguage.equals(pendingLanguage, true) ||
                                    trackLanguage.startsWith("$pendingLanguage-", true)
                            }
                    }
                    if (matchingGroup != null) {
                        val matchingIndex = (0 until matchingGroup.length).firstOrNull { index ->
                            val trackLanguage = matchingGroup.getTrackFormat(index).language.orEmpty()
                            trackLanguage.equals(pendingLanguage, true) ||
                                trackLanguage.startsWith("$pendingLanguage-", true)
                        } ?: 0
                        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                            .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_TEXT, false)
                            .clearOverridesOfType(androidx.media3.common.C.TRACK_TYPE_TEXT)
                            .addOverride(androidx.media3.common.TrackSelectionOverride(matchingGroup.mediaTrackGroup, listOf(matchingIndex)))
                            .build()
                        pendingExternalSubtitleLanguage = null
                        subtitlesEnabled = true
                        subtitleStatus = "Loaded: " + activeExternalSubtitle
                    }
                }
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            if (player.duration > 0L) onProgress(player.currentPosition, player.duration, quality.name)
            player.release()
        }
    }
    LaunchedEffect(player, movie.id, quality) {
        player.stop()
        firstFrameRendered = false
        logoFillComplete = false
        resumeApplied = false
        status = "Finding your stream…"
        val result = movie.directPlaybackUrl?.let { url ->
            PlaybackResult.Ready(listOf(PlaybackSource(
                url = url,
                label = movie.directPlaybackLabel ?: "Resolved stream",
                mimeType = movie.directPlaybackMimeType,
                headers = movie.directPlaybackHeaders
            )))
        } ?: run {
            val resolverQuality = if (quality == PlaybackRequest.Quality.FOUR_K) PlaybackRequest.Quality.UHD else quality
            EinthusanPlaybackRepository(accountRepository).resolve(
                PlaybackRequest(
                    movie.einthusanId ?: movie.id.removePrefix("einthusan_"),
                    movie.language.lowercase(),
                    resolverQuality,
                    guestMode = guestMode
                )
            )
        }
        when (result) {
            is PlaybackResult.Ready -> {
                val source = result.sources.firstOrNull { it.url.isNotBlank() }
                if (source == null) status = "No playable stream was returned."
                else {
                    val httpFactory = androidx.media3.datasource.DefaultHttpDataSource.Factory()
                        .setDefaultRequestProperties(source.headers)
                    val dataSourceFactory = androidx.media3.datasource.DefaultDataSource.Factory(context, httpFactory)
                    val mediaSource = androidx.media3.exoplayer.source.DefaultMediaSourceFactory(dataSourceFactory)
                        .createMediaSource(androidx.media3.common.MediaItem.fromUri(source.url))
                    player.setMediaSource(mediaSource)
                    player.prepare()
                    player.playWhenReady = true
                    status = source.label.ifBlank { "Loading video…" }
                }
            }
            is PlaybackResult.Unavailable -> status = result.message
            is PlaybackResult.Failure -> status = result.message
            null -> status = "Unable to resolve this stream."
        }
    }
    LaunchedEffect(player) {
        while (true) {
            position = player.currentPosition.coerceAtLeast(0L).toFloat()
            duration = player.duration.takeIf { it > 0L } ?: 0L
            if (!firstFrameRendered) {
                val buffered = player.bufferedPercentage.coerceIn(0, 100) / 100f
                val bufferDriven = loadProgress.coerceAtMost(0.58f) + buffered * 0.40f
                onLoadProgress(maxOf(loadProgress, bufferDriven).coerceAtMost(0.98f))
            }
            delay(200)
        }
    }
    LaunchedEffect(player, quality) {
        while (true) {
            delay(8_000)
            if (player.duration > 0L && player.currentPosition > 0L) {
                onProgress(player.currentPosition, player.duration, quality.name)
            }
        }
    }
    LaunchedEffect(Unit) { runCatching { rootFocus.requestFocus() } }
    LaunchedEffect(subtitleResults, showSubtitleSearch) {
        // Result rows only exist on the dedicated search page. Never request
        // focus on their FocusRequesters while that page is hidden.
        if (showSubtitleSearch && subtitleResults.isNotEmpty()) {
            withFrameNanos { }
            subtitleResultFocus.firstOrNull()?.let { requester ->
                runCatching { requester.requestFocus() }
            }
        }
    }
    LaunchedEffect(player, externalSubtitleCues, subtitleDelaySeconds, subtitlesEnabled) {
        while (true) {
            val playbackMs = player.currentPosition.coerceAtLeast(0L)
            val offsetMs = (subtitleDelaySeconds * 1000f).toLong()
            subtitleOverlayText = if (subtitlesEnabled) {
                externalSubtitleCues.firstOrNull { playbackMs >= it.startMs + offsetMs && playbackMs < it.endMs + offsetMs }?.text.orEmpty()
            } else ""
            delay(80)
        }
    }
    LaunchedEffect(chromeVisible, showSettings, showSubtitleSettings, showSubtitleSearch) {
        // Focus a real, visible target after each overlay transition. When the
        // chrome is hidden, the root owns focus so the next remote key can wake it.
        delay(120)
        runCatching {
            when {
                showSubtitleSearch -> subtitleSearchBackFocus.requestFocus()
                showSubtitleSettings -> subtitleBackFocus.requestFocus()
                showSettings -> settingsMenuFocus.requestFocus()
                chromeVisible -> playPauseFocus.requestFocus()
                else -> rootFocus.requestFocus()
            }
        }
    }
    LaunchedEffect(chromeVisible) {
        if (!chromeVisible) {
            // The controls are removed from composition by AnimatedVisibility.
            // Move focus before that happens, otherwise Fire TV can leave focus
            // attached to a node that no longer exists.
            runCatching { rootFocus.requestFocus() }
        }
    }
    LaunchedEffect(chromeVisible, firstFrameRendered, playing, buffering, showSettings) {
        // Controls are shown only after remote input. Auto-hide after inactivity.
        if (firstFrameRendered && chromeVisible && playing && !buffering && !showSettings) {
            delay(5000)
            chromeVisible = false
        }
    }
    val timeLabel: (Long) -> String = { ms ->
        val sec = ms.coerceAtLeast(0L) / 1000L
        "%d:%02d".format(sec / 60, sec % 60)
    }
    val accent = Color(0xFF20D6DF)
    val glass = Color(0x6612171B)
    fun beginSubtitleSearch() {
        if (subtitleBusy) return
        subtitleBusy = true
        subtitleStatus = "Searching OpenSubtitles…"
        subtitleResults = emptyList()
        scope.launch {
            try {
                val searchResult = searchPlayerLabSubtitles(movie.title, movie.year, subtitleSearchLanguage)
                subtitleResults = searchResult.subtitles
                subtitleStatus = if (searchResult.subtitles.isEmpty()) "No downloadable files after ${searchResult.attempts} searches." else "${searchResult.subtitles.size} subtitle files found. Choose a release:"
            } catch (error: Exception) {
                subtitleStatus = error.message ?: "Subtitle search failed."
            } finally { subtitleBusy = false }
        }
    }
    // Strong, consistent focus treatment for every interactive Settings row.
    fun settingsFocusModifier(action: String): Modifier = Modifier
        .onFocusChanged { state ->
            if (state.isFocused) focusedAction = action
            else if (focusedAction == action) focusedAction = ""
        }
        .background(if (focusedAction == action) accent.copy(alpha = 0.28f) else Color.Transparent, RoundedCornerShape(8.dp))
        .border(if (focusedAction == action) 2.dp else 1.dp,
            if (focusedAction == action) accent else Color.Transparent, RoundedCornerShape(8.dp))
    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .focusRequester(rootFocus).focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) false
                else when {
                    focusedAction == "subtitle-delay" && event.key == Key.DirectionLeft -> {
                        subtitleDelaySeconds = (subtitleDelaySeconds - 1f).coerceAtLeast(-120f)
                        true
                    }
                    focusedAction == "subtitle-delay" && event.key == Key.DirectionRight -> {
                        subtitleDelaySeconds = (subtitleDelaySeconds + 1f).coerceAtMost(120f)
                        true
                    }
                    focusedAction == "subtitle-text-size" && event.key == Key.DirectionLeft -> {
                        subtitleTextSize = (subtitleTextSize - 1f).coerceAtLeast(18f)
                        applyPlayerLabSubtitleStyle(playerViewRef, subtitleTextSize, subtitleTextColour, subtitleBackgroundEnabled)
                        true
                    }
                    focusedAction == "subtitle-text-size" && event.key == Key.DirectionRight -> {
                        subtitleTextSize = (subtitleTextSize + 1f).coerceAtMost(36f)
                        applyPlayerLabSubtitleStyle(playerViewRef, subtitleTextSize, subtitleTextColour, subtitleBackgroundEnabled)
                        true
                    }
                    event.key == Key(AndroidKeyEvent.KEYCODE_MEDIA_PLAY_PAUSE.toLong()) ||
                        event.key == Key(AndroidKeyEvent.KEYCODE_MEDIA_PLAY.toLong()) ||
                        event.key == Key(AndroidKeyEvent.KEYCODE_MEDIA_PAUSE.toLong()) -> {
                        when (event.key) {
                            Key(AndroidKeyEvent.KEYCODE_MEDIA_PLAY.toLong()) -> player.play()
                            Key(AndroidKeyEvent.KEYCODE_MEDIA_PAUSE.toLong()) -> player.pause()
                            else -> if (player.isPlaying) player.pause() else player.play()
                        }
                        true
                    }
                    event.key == Key(AndroidKeyEvent.KEYCODE_MEDIA_FAST_FORWARD.toLong()) -> {
                        player.seekTo((player.currentPosition + 10_000L).coerceAtMost(player.duration.takeIf { it > 0 } ?: Long.MAX_VALUE))
                        true
                    }
                    event.key == Key(AndroidKeyEvent.KEYCODE_MEDIA_REWIND.toLong()) -> {
                        player.seekTo((player.currentPosition - 10_000L).coerceAtLeast(0L))
                        true
                    }
                    event.key == Key.Back || event.key == Key.Escape -> {
                        if (showSubtitleSearch) showSubtitleSearch = false
                        else if (showSubtitleSettings) showSubtitleSettings = false
                        else if (showSettings) showSettings = false
                        else onBack()
                        true
                    }
                    !chromeVisible -> { chromeVisible = true; true }
                    focusedAction == "play" && event.key == Key.DirectionUp -> {
                        // Up moves to the visible gear first. Select on the gear
                        // is the deliberate action that opens the settings panel.
                        showSettings = false
                        showSubtitleSettings = false
                        runCatching { settingsGearFocus.requestFocus() }.isSuccess
                    }
                    focusedAction == "play" && event.key == Key.DirectionDown -> {
                        runCatching { seekFocus.requestFocus() }.isSuccess
                    }
                    focusedAction == "seek" && event.key == Key.DirectionUp -> {
                        runCatching { playPauseFocus.requestFocus() }.isSuccess
                    }
                    else -> false
                }
            }
    ) {
        val playbackEngine = player
        AndroidView(factory = { viewContext ->
            androidx.media3.ui.PlayerView(viewContext).apply {
                this.player = playbackEngine
                setKeepContentOnPlayerReset(true)
                playerViewRef = this
                applyPlayerLabSubtitleStyle(this, subtitleTextSize, subtitleTextColour, subtitleBackgroundEnabled)
                useController = false
                resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
                keepScreenOn = true
                isFocusable = false
                isFocusableInTouchMode = false
            }
        }, update = { it.player = player },
            modifier = Modifier.fillMaxSize().graphicsLayer { alpha = if (logoFillComplete) 1f else 0f })

        if (!logoFillComplete) {
            Box(Modifier.fillMaxSize().background(Color(0xFF05070D))) {
                // Player Lab uses its dedicated verified backdrop only. Never fall
                // back to Movie Details artwork or the portrait poster here; if no
                // separate landscape still is available, keep the cinematic gradient.
                if (!activeBackdropUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(backdropUrl)
                            .diskCachePolicy(coil.request.CachePolicy.ENABLED)
                            .memoryCachePolicy(coil.request.CachePolicy.ENABLED)
                            .crossfade(220)
                            .build(),
                        contentDescription = "Player Lab loading background",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().graphicsLayer { alpha = 0.58f }
                    )
                }
                Box(Modifier.fillMaxSize().background(
                    Brush.verticalGradient(listOf(Color(0x6605070D), Color(0xCC05070D), Color(0xF205070D)))
                ))
                Column(
                    Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    PlayerLabLogoProgress(
                        logoUrl = activeLogoUrl,
                        title = movie.title,
                        progress = loadProgress,
                        modifier = Modifier.width(460.dp).height(142.dp),
                        onFillComplete = { logoFillComplete = true; player.volume = 1f }
                    )
                    Text(
                        "Loading film…",
                        color = Color.White.copy(alpha = 0.84f),
                        fontSize = 12.sp
                    )
                }
            }
        }

        if (firstFrameRendered && subtitlesEnabled && subtitleOverlayText.isNotBlank()) {
            Text(
                subtitleOverlayText,
                color = when (subtitleTextColour) {
                    1 -> Color.Yellow
                    2 -> Color.Cyan
                    3 -> Color.Green
                    else -> Color.White
                },
                fontSize = subtitleTextSize.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.BottomCenter)
                    .padding(start = 56.dp, end = 56.dp, bottom = if (chromeVisible) 158.dp else 42.dp)
                    .background(if (subtitleBackgroundEnabled) Color(0x99000000) else Color.Transparent, RoundedCornerShape(6.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }

        AnimatedVisibility(
            visible = chromeVisible && logoFillComplete,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(300)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(Modifier.fillMaxSize()) {
                // Top title/back row, like the supplied streaming-player reference.
                Row(
                    Modifier.align(Alignment.TopStart).fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color(0xB8000000), Color.Transparent)))
                        .padding(start = 28.dp, end = 30.dp, top = 16.dp, bottom = 34.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onBack) { Text("‹", color = Color.White, fontSize = 30.sp) }
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(movie.title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Text(videoDimensions, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(
                            onClick = { showSettings = true },
                            modifier = Modifier.focusRequester(settingsGearFocus)
                                // The settings menu is conditionally composed. Do not register it as a
                                // directional target while it is hidden: Compose focus search
                                // can otherwise reach an unattached FocusRequester on Fire OS.
                                .onFocusChanged { if (it.isFocused) focusedAction = "settings" }
                                .size(42.dp)
                                .background(if (focusedAction == "settings") accent.copy(alpha = 0.28f) else Color.Transparent, CircleShape)
                                .border(if (focusedAction == "settings") 2.dp else 1.dp,
                                    if (focusedAction == "settings") accent else Color.White.copy(alpha = 0.28f), CircleShape),
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Text("⚙", color = Color.White, fontSize = 22.sp)
                        }
                }

                // Large centre transport controls.
                Row(
                    Modifier.align(Alignment.Center).fillMaxWidth(0.48f).focusGroup(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { player.seekTo((player.currentPosition - 10_000L).coerceAtLeast(0L)) },
                        modifier = Modifier.size(58.dp).focusRequester(rewindFocus)
                            .focusProperties { right = playPauseFocus }
                            .onFocusChanged { if (it.isFocused) focusedAction = "rewind" }
                            .background(if (focusedAction == "rewind") accent.copy(alpha = 0.42f) else Color(0x66000000), CircleShape)
                            .border(if (focusedAction == "rewind") 3.dp else 1.dp, if (focusedAction == "rewind") accent else Color.White.copy(alpha = 0.34f), CircleShape)) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            Text("↶", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, lineHeight = 23.sp)
                            Text("10", color = Color.White.copy(alpha = 0.86f), fontSize = 8.sp, fontWeight = FontWeight.SemiBold, lineHeight = 9.sp)
                        }
                    }
                    TextButton(onClick = { if (player.isPlaying) player.pause() else player.play() },
                        modifier = Modifier.focusRequester(playPauseFocus).size(66.dp)
                            .focusProperties { left = rewindFocus; right = forwardFocus; up = settingsGearFocus; down = seekFocus }
.onFocusChanged { if (it.isFocused) focusedAction = "play" }
                            .background(if (focusedAction == "play") accent.copy(alpha = 0.46f) else Color(0x66000000), CircleShape)
                            .border(if (focusedAction == "play") 3.dp else 1.dp, if (focusedAction == "play") accent else Color.White.copy(alpha = 0.34f), CircleShape)) {
                        Text(if (playing) "Ⅱ" else "▶", color = Color.White, fontSize = 29.sp, fontWeight = FontWeight.Bold)
                    }
                    TextButton(onClick = { player.seekTo((player.currentPosition + 10_000L).coerceAtMost(duration)) },
                        modifier = Modifier.size(58.dp).focusRequester(forwardFocus)
                            .focusProperties { left = playPauseFocus }
                            .onFocusChanged { if (it.isFocused) focusedAction = "forward" }
                            .background(if (focusedAction == "forward") accent.copy(alpha = 0.42f) else Color(0x66000000), CircleShape)
                            .border(if (focusedAction == "forward") 3.dp else 1.dp, if (focusedAction == "forward") accent else Color.White.copy(alpha = 0.34f), CircleShape)) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            Text("↷", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, lineHeight = 23.sp)
                            Text("10", color = Color.White.copy(alpha = 0.86f), fontSize = 8.sp, fontWeight = FontWeight.SemiBold, lineHeight = 9.sp)
                        }
                    }
                }

                

                // Floating translucent timeline and action rail.
                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 42.dp, vertical = 22.dp).focusGroup()
                        .background(glass, RoundedCornerShape(18.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(18.dp))
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        var seekFocused by remember { mutableStateOf(false) }
                        Canvas(
                            Modifier.weight(1f).height(30.dp).focusRequester(seekFocus)
                                .focusProperties { up = playPauseFocus }
                                .onPreviewKeyEvent { event ->
                                    if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionUp) {
                                        runCatching { playPauseFocus.requestFocus() }.isSuccess
                                    } else false
                                }
                                .onFocusChanged { if (it.isFocused) { seekFocused = true; focusedAction = "seek" } else seekFocused = false }
                                .focusable()
                                .onPreviewKeyEvent { event ->
                                    if (duration <= 0L || event.type != KeyEventType.KeyDown) false
                                    else when (event.key) {
                                        Key.DirectionLeft -> { player.seekTo((player.currentPosition - 1_000L).coerceAtLeast(0L)); true }
                                        Key.DirectionRight -> { player.seekTo((player.currentPosition + 1_000L).coerceAtMost(duration)); true }
                                        else -> false
                                    }
                                }
                        ) {
                            val cy = size.height / 2f
                            val endX = size.width
                            val fraction = if (duration > 0L) (position / duration.toFloat()).coerceIn(0f, 1f) else 0f
                            val thumbX = (endX * fraction).coerceIn(0f, endX)
                            val trackWidth = if (seekFocused) 3.dp.toPx() else 2.dp.toPx()
                            drawLine(Color.White.copy(alpha = 0.38f), androidx.compose.ui.geometry.Offset(0f, cy), androidx.compose.ui.geometry.Offset(endX, cy), trackWidth, StrokeCap.Round)
                            if (thumbX > 0f) drawLine(accent, androidx.compose.ui.geometry.Offset(0f, cy), androidx.compose.ui.geometry.Offset(thumbX, cy), trackWidth, StrokeCap.Round)
                            if (seekFocused) drawCircle(accent.copy(alpha = 0.22f), 10.dp.toPx(), androidx.compose.ui.geometry.Offset(thumbX, cy))
                            drawCircle(accent, 5.dp.toPx(), androidx.compose.ui.geometry.Offset(thumbX, cy))
                        }
                        Text("${timeLabel(position.toLong())} / ${timeLabel(duration)}", color = Color.White, fontSize = 11.sp, modifier = Modifier.padding(start = 10.dp))
                    }

                }

                // Compact playback settings; subtitle controls open a dedicated screen.
                AnimatedVisibility(
                    visible = showSettings && !showSubtitleSettings,
                    enter = fadeIn(tween(140)), exit = fadeOut(tween(120)),
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 0.dp)
                ) {
                    Column(
                        Modifier.width(224.dp).heightIn(max = 410.dp).verticalScroll(rememberScrollState()).focusGroup()
                            .focusProperties { exit = { FocusRequester.Cancel } }
                            .background(Color(0xE817191B), RoundedCornerShape(16.dp))
                            .border(1.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(16.dp))
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                        verticalArrangement = Arrangement.spacedBy(0.dp)
                    ) {
                        Text("PLAYBACK SETTINGS", color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.fillMaxWidth().padding(end = 3.dp, bottom = 1.dp), textAlign = TextAlign.End)
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { showSubtitleSettings = true },
                                modifier = Modifier.weight(1f).focusRequester(settingsMenuFocus).then(settingsFocusModifier("settings-menu"))) {
                                Text("CC   Subtitles   ›", color = Color.White, fontSize = 11.sp, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
                            }
                            Switch(checked = subtitlesEnabled, onCheckedChange = { enabled ->
                                subtitlesEnabled = enabled
                                if (!enabled) subtitleOverlayText = "" else if (externalSubtitleCues.isEmpty()) beginSubtitleSearch()
                            }, modifier = Modifier.then(settingsFocusModifier("settings-subtitle-toggle")),
                                colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = Color(0xFF30D158), checkedBorderColor = Color(0xFF30D158), uncheckedThumbColor = Color.White, uncheckedTrackColor = Color(0xFF50545B), uncheckedBorderColor = Color(0xFF737780)))
                        }
                        TextButton(onClick = {
                            val next = when (playbackSpeed) { 0.75f -> 1f; 1f -> 1.25f; 1.25f -> 1.5f; 1.5f -> 2f; else -> 0.75f }
                            playbackSpeed = next; player.setPlaybackSpeed(next)
                        }, modifier = Modifier.fillMaxWidth().then(settingsFocusModifier("settings-speed"))) {
                            Text("◉   Playback speed     ${playbackSpeed}x", color = Color.White, fontSize = 11.sp, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
                        }
                        TextButton(onClick = {
                            val languages = availableAudioLanguages
                            if (languages.isNotEmpty()) {
                                val nextIndex = (languages.indexOf(audioLanguage).coerceAtLeast(-1) + 1) % languages.size
                                audioLanguage = languages[nextIndex]
                                player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                                    .setPreferredAudioLanguage(audioLanguage.takeIf { it != "Auto" } ?: "").build()
                            }
                        }, modifier = Modifier.fillMaxWidth().then(settingsFocusModifier("settings-audio"))) {
                            Text("♫   Audio track     ${audioLanguage}", color = Color.White, fontSize = 11.sp, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
                        }
                        TextButton(onClick = { showSettings = false }, modifier = Modifier.fillMaxWidth().then(settingsFocusModifier("settings-quality"))) {
                            Text("▣   Quality     ${movie.directPlaybackLabel ?: "Current"}", color = Color.White, fontSize = 11.sp, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
                        }
                        TextButton(onClick = { showSettings = false }, modifier = Modifier.fillMaxWidth().then(settingsFocusModifier("settings-close"))) {
                            Text("✕   Close settings", color = Color.White.copy(alpha = 0.82f), fontSize = 10.sp, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }

                AnimatedVisibility(
                    visible = showSettings && showSubtitleSettings && !showSubtitleSearch,
                    enter = fadeIn(tween(140)), exit = fadeOut(tween(120)),
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 0.dp)
                ) {
                    Column(
                        Modifier.width(224.dp).fillMaxHeight(0.96f).focusGroup()
                            .focusProperties { exit = { FocusRequester.Cancel } }
                            .background(Color(0xF0181B20), RoundedCornerShape(18.dp))
                            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(18.dp))
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(0.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { showSubtitleSettings = false }, modifier = Modifier.focusRequester(subtitleBackFocus).then(settingsFocusModifier("subtitle-back"))) { Text("‹  BACK", color = accent, fontSize = 11.sp) }
                            Text("SUBTITLE SETTINGS", color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                        }
                        TextButton(onClick = { showSubtitleSearch = true }, modifier = Modifier.fillMaxWidth()
                            .focusRequester(subtitleOpenSearchFocus).then(settingsFocusModifier("subtitle-open-search"))
                            .focusProperties { down = subtitleDelayFocus }) {
                            Text("⌕  Search external subtitles   ›", color = Color.White, fontSize = 10.sp, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
                        }
                        if (activeExternalSubtitle.isNotBlank()) Text("Active: $activeExternalSubtitle", color = accent, fontSize = 9.sp, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
                            Text("SUBTITLE APPEARANCE", color = accent, fontSize = 9.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
                            Text("Delay  ${if (subtitleDelaySeconds > 0f) "+" else ""}${subtitleDelaySeconds.toInt()} s  (Left: early / Right: late)", color = Color.White, fontSize = 11.sp)
                            Slider(
                                value = subtitleDelaySeconds,
                                onValueChange = { subtitleDelaySeconds = it },
                                valueRange = -120f..120f,
                                steps = 239,
                                colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent,
                                    inactiveTrackColor = accent.copy(alpha = 0.28f), activeTickColor = accent,
                                    inactiveTickColor = accent.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth().height(36.dp)
                                    .focusRequester(subtitleDelayFocus)
                                    .then(settingsFocusModifier("subtitle-delay"))
                                    .focusable()
                                    .focusProperties {
                                        up = subtitleOpenSearchFocus
                                        down = subtitleTextSizeFocus
                                    }
                            )
                            Text("Text size  ${subtitleTextSize.toInt()} sp", color = Color.White, fontSize = 11.sp)
                            Slider(value = subtitleTextSize, onValueChange = {
                                subtitleTextSize = it
                                applyPlayerLabSubtitleStyle(playerViewRef, subtitleTextSize, subtitleTextColour, subtitleBackgroundEnabled)
                            }, valueRange = 18f..36f, steps = 8,
                                colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent,
                                    inactiveTrackColor = accent.copy(alpha = 0.28f), activeTickColor = accent,
                                    inactiveTickColor = accent.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth().height(30.dp)
                                    .focusRequester(subtitleTextSizeFocus)
                                    .then(settingsFocusModifier("subtitle-text-size"))
                                    .focusable()
                                    .focusProperties { up = subtitleDelayFocus; down = subtitleTextColourFocus })
                            TextButton(onClick = {
                                subtitleTextColour = (subtitleTextColour + 1) % 4
                                applyPlayerLabSubtitleStyle(playerViewRef, subtitleTextSize, subtitleTextColour, subtitleBackgroundEnabled)
                            }, modifier = Modifier.fillMaxWidth().focusRequester(subtitleTextColourFocus)
                                .then(settingsFocusModifier("subtitle-colour"))
                                .focusProperties { up = subtitleTextSizeFocus }) {
                                Text("Text colour  ${listOf("White","Yellow","Cyan","Green")[subtitleTextColour]}  ›", color = Color.White, fontSize = 11.sp)
                            }
                            TextButton(onClick = {
                                subtitleBackgroundEnabled = !subtitleBackgroundEnabled
                                applyPlayerLabSubtitleStyle(playerViewRef, subtitleTextSize, subtitleTextColour, subtitleBackgroundEnabled)
                            }, modifier = Modifier.fillMaxWidth().focusRequester(subtitleBackgroundFocus)
                                .then(settingsFocusModifier("subtitle-background"))
                                .focusProperties { up = subtitleTextColourFocus }) {
                                Text("Text background  ${if (subtitleBackgroundEnabled) "On" else "Off"}", color = Color.White, fontSize = 11.sp)
                            }
                        TextButton(onClick = { showSubtitleSettings = false }, modifier = Modifier.fillMaxWidth()) {
                            Text("✕   Back to playback settings", color = Color.White.copy(alpha = 0.82f), fontSize = 11.sp)
                        }
                    }
                }

                AnimatedVisibility(visible = showSettings && showSubtitleSettings && showSubtitleSearch,
                    enter = fadeIn(tween(140)), exit = fadeOut(tween(120)), modifier = Modifier.align(Alignment.CenterEnd)) {
                    Column(Modifier.width(224.dp).heightIn(max = 520.dp).focusGroup()
                        .focusProperties { exit = { FocusRequester.Cancel } }
                        .background(Color(0xF0181B20), RoundedCornerShape(18.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(18.dp))
                        .padding(horizontal = 6.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { showSubtitleSearch = false }, modifier = Modifier.focusRequester(subtitleSearchBackFocus).then(settingsFocusModifier("subtitle-search-back"))) { Text("‹ BACK", color = accent, fontSize = 10.sp) }
                            Text("SEARCH SUBTITLES", color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                        }
                        Text("Language: $subtitleSearchLanguage", color = Color.White, fontSize = 10.sp, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
                        TextButton(onClick = {
                            val options = listOf("English","Tamil","Telugu","Hindi","Malayalam","Kannada","Bengali","Punjabi","Marathi")
                            subtitleSearchLanguage = options[(options.indexOf(subtitleSearchLanguage).coerceAtLeast(-1) + 1) % options.size]
                        }, modifier = Modifier.fillMaxWidth().then(settingsFocusModifier("subtitle-language"))) {
                            Text("Change language", color = accent, fontSize = 10.sp, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
                        }
                        TextButton(enabled = !subtitleBusy, onClick = { beginSubtitleSearch() }, modifier = Modifier.fillMaxWidth().focusRequester(subtitleSearchFocus).then(settingsFocusModifier("subtitle-search"))
                            .focusProperties {
                                // The subtitle-delay control is removed while search is open.
                                // With no results, leave Down to Compose default focus search.
                                if (subtitleResultFocus.isNotEmpty()) down = subtitleResultFocus.first()
                            }) {
                            Text(if (subtitleBusy) "Searching…" else "Search OpenSubtitles", color = Color.White, fontSize = 10.sp, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
                        }
                        if (subtitleStatus.isNotBlank()) Text(subtitleStatus, color = Color.White.copy(alpha = .78f), fontSize = 9.sp, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
                        Column(Modifier.fillMaxWidth().heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
                            subtitleResults.take(6).forEachIndexed { resultIndex, subtitle ->
                                TextButton(enabled = !subtitleBusy, onClick = {
                                    val resumePlayback = player.playWhenReady
                                    subtitleBusy = true; subtitleStatus = "Downloading ${subtitle.fileName}…"
                                    scope.launch {
                                        try {
                                            val file = downloadPlayerLabSubtitle(subtitle.fileId, subtitle.fileName, context)
                                            subtitleStatus = "Preparing subtitles…"
                                            val parsedCues = withContext(Dispatchers.IO) { parsePlayerLabSubtitleCues(file) }
                                            require(parsedCues.isNotEmpty()) { "The downloaded subtitle file contains no readable cues." }
                                            val languageTag = subtitleLanguageTag(subtitle.language.ifBlank { subtitleSearchLanguage })
                                            externalSubtitleCues = parsedCues
                                            activeExternalSubtitle = subtitle.fileName
                                            pendingExternalSubtitleLanguage = languageTag
                                            externalSubtitleSourceFile = file
                                            appliedSubtitleDelaySeconds = subtitleDelaySeconds
                                            subtitlesEnabled = true
                                            subtitleStatus = "Subtitles loaded — playback uninterrupted."
                                            showSubtitleSearch = false
                                        } catch (error: Exception) { player.playWhenReady = resumePlayback; subtitleStatus = error.message ?: "Could not load subtitle." }
                                        finally { subtitleBusy = false }
                                    }
                                }, modifier = Modifier.fillMaxWidth().focusRequester(subtitleResultFocus[resultIndex]).focusProperties {
                                    up = if (resultIndex == 0) subtitleSearchFocus else subtitleResultFocus[resultIndex - 1]
                                    // Do not point the last result at subtitleDelayFocus: that
                                    // control belongs to the hidden settings panel during search.
                                    if (resultIndex < subtitleResultFocus.lastIndex) {
                                        down = subtitleResultFocus[resultIndex + 1]
                                    }
                                }) {
                                    Column(Modifier.fillMaxWidth()) {
                                        Text(subtitle.release.ifBlank { subtitle.fileName }.take(54), color = Color.White, fontSize = 10.sp, maxLines = 2, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
                                        Text("${subtitle.language.uppercase()} • ${subtitle.downloads} downloads${if (subtitle.hearingImpaired) " • SDH" else ""}", color = Color.White.copy(alpha = .62f), fontSize = 8.sp, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
                                    }
                                }
                            }
                        }
                    }
                }
                // Keep the last rendered frame visible during seeks/rebuffering.
            }
        }
    }
}

@Composable
private fun BrandMark(size: androidx.compose.ui.unit.Dp) {
    Box(
        Modifier.size(size).background(
            Brush.linearGradient(
                listOf(Color(0xFF5420B8), Color(0xFF9B25C9), Color(0xFFE84C91), Color(0xFFFF8A36))
            ),
            RoundedCornerShape(size * 0.28f)
        ),
        contentAlignment = Alignment.Center
    ) {
        // A distinctive E monogram instead of a generic play-button placeholder.
        Text(
            "E",
            color = Color.White,
            fontSize = (size.value * 0.70f).sp,
            fontWeight = FontWeight.Black,
            letterSpacing = (-2).sp
        )
        Box(
            Modifier.align(Alignment.BottomEnd)
                .padding(end = size * 0.13f, bottom = size * 0.15f)
                .size(size * 0.19f)
                .background(Color(0xFFFFB15A), RoundedCornerShape(size * 0.05f))
        )
    }
}

@Composable
private fun BrandWordmark(fontSize: androidx.compose.ui.unit.TextUnit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(0.dp)) {
        Text("Einthusan", color = Color.White, fontSize = fontSize, fontWeight = FontWeight.Black, letterSpacing = (-0.7).sp)
        Text("TV", color = Color(0xFFFF6A9D), fontSize = fontSize, fontWeight = FontWeight.Black, letterSpacing = (-0.7).sp)
    }
}

@Composable
private fun CinematicIntro(onFinished: () -> Unit) {
    val context = LocalContext.current
    val player = remember(context) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(
                androidx.media3.common.MediaItem.fromUri(
                    Uri.parse("android.resource://${context.packageName}/${R.raw.einthusantv_intro_thin_smooth_4k}")
                )
            )
            playWhenReady = true
            prepare()
        }
    }
    DisposableEffect(player) {
        val listener = object : androidx.media3.common.Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == androidx.media3.common.Player.STATE_ENDED) onFinished()
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                // Avoid trapping the TV on a blank startup screen if this device cannot decode the clip.
                onFinished()
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }
    AndroidView(
        factory = { viewContext ->
            PlayerView(viewContext).apply {
                this.player = player
                useController = false
                resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
                setShutterBackgroundColor(android.graphics.Color.BLACK)
                keepScreenOn = true
                contentDescription = "EinthusanTV startup animation"
            }
        },
        update = { view ->
            if (view.player !== player) view.player = player
        },
        modifier = Modifier.fillMaxSize().background(Color.Black)
    )
}

@Composable
private fun TopNavigation(
    page: String, selectedLanguage: String, signedIn: Boolean, guestMode: Boolean, onNavigate: (String) -> Unit,
    homeNav: FocusRequester, moviesNav: FocusRequester, searchNav: FocusRequester,
    myListNav: FocusRequester, signInNav: FocusRequester,
    homeEntry: FocusRequester, moviesEntry: FocusRequester, searchEntry: FocusRequester, myListEntry: FocusRequester, signInEntry: FocusRequester,
    onHomeFocused: () -> Unit = {}
) {
    val accountDestination = when { signedIn -> "PROFILE"; guestMode -> "SETTINGS"; else -> "SIGN IN" }
    val items = listOf(
        Triple("HOME", homeNav, homeEntry), Triple("MOVIES", moviesNav, moviesEntry),
        Triple("MY LIST", myListNav, myListEntry),
        Triple(accountDestination, signInNav, signInEntry)
    )
    Column(
        Modifier.fillMaxWidth()
            .background(Brush.horizontalGradient(listOf(Color(0xFF050505), Color(0xFF090909), Color(0xFF050505))), RoundedCornerShape(16.dp))
            .border(1.dp, Color.White.copy(alpha = 0.075f), RoundedCornerShape(16.dp))
             .padding(horizontal = 18.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(Modifier.fillMaxWidth().focusGroup(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Image(
                painter = painterResource(id = R.drawable.einthusantv_brand_banner),
                contentDescription = "EinthusanTV",
                contentScale = ContentScale.Fit,
                modifier = Modifier.width(190.dp).height(64.dp)
            )
            val languageNames = mapOf(
                "Tamil" to "தமிழ்",
                "Telugu" to "తెలుగు",
                "Hindi" to "हिन्दी",
                "Malayalam" to "മലയാളം",
                "Kannada" to "ಕನ್ನಡ",
                "Bengali" to "বাংলা",
                "Punjabi" to "ਪੰਜਾਬੀ",
                "Marathi" to "मराठी"
            )
            val nativeName = languageNames[selectedLanguage]
            Column(
                modifier = Modifier.padding(start = 2.dp),
                verticalArrangement = Arrangement.Center
            ) {
                if (selectedLanguage == "All") {
                    Text(
                        text = "All",
                        color = Color(0xFFD0BBD9).copy(alpha = 0.88f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                } else {
                    Text(
                        text = selectedLanguage.uppercase(),
                        color = Color(0xFFB9C5D6).copy(alpha = 0.82f),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.9.sp,
                        maxLines = 1
                    )
                    Text(
                        text = nativeName ?: selectedLanguage,
                        color = Color(0xFFD0BBD9).copy(alpha = 0.88f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            if (guestMode && !signedIn) {
                Text("GUEST", color = Color(0xFFB8D7FF), fontSize = 10.sp, fontWeight = FontWeight.Black,
                    modifier = Modifier.background(Color(0xFF1D3044), RoundedCornerShape(20.dp)).padding(horizontal = 10.dp, vertical = 6.dp))
            }
            items.forEachIndexed { index, (item, requester, entry) ->
                NavButton(item, (page == item || (item == "PROFILE" && page == "SETTINGS")), { onNavigate(item) }, requester,
                    items.getOrNull(index - 1)?.second, items.getOrNull(index + 1)?.second, entry,
                    onFocused = { if (item == "HOME") onHomeFocused() })
            }
        }
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun FeaturedHero(
    movie: CatalogMovie,
    enableInlineTrailer: Boolean = true,
    previewActive: Boolean? = null,
    autoFocusPlayButton: Boolean = true,
    onHeroFocus: (Boolean) -> Unit,
    onLookupArtwork: suspend (CatalogMovie) -> Pair<String?, String?>?,
    onPlay: () -> Unit,
    onDetails: () -> Unit,
    onLookupTrailer: suspend (CatalogMovie) -> String?,
    onWatchTrailer: (String) -> Unit,
    playFocusRequester: FocusRequester? = null,
    upFocusRequester: FocusRequester? = null,
    downFocusRequester: FocusRequester? = null,
    onDownPressed: (() -> Unit)? = null,
    onUpPressed: (() -> Unit)? = null
) {
    var liveBackgroundUrl by remember(movie.id) { mutableStateOf(movie.backgroundUrl) }
    var backgroundFailed by remember(movie.id) { mutableStateOf(false) }
    var heroHasFocus by remember(movie.id) { mutableStateOf(false) }
    var trailerId by remember(movie.id) { mutableStateOf<String?>(null) }
    var trailerFailed by remember(movie.id) { mutableStateOf(false) }
    var trailerLoading by remember(movie.id) { mutableStateOf(false) }
    var trailerPlaybackStarted by remember(movie.id) { mutableStateOf(false) }
    val diagnosticContext = LocalContext.current
    val heroRecompositionCounter = remember(movie.id) { java.util.concurrent.atomic.AtomicInteger(0) }
    androidx.compose.runtime.SideEffect {
        val count = heroRecompositionCounter.incrementAndGet()
        if (count == 1 || count % 30 == 0) {
            TrailerDiagnostics.record(diagnosticContext, "HERO_RECOMPOSITION movieId=${movie.id} count=$count focused=$heroHasFocus trailerVisible=${enableInlineTrailer && trailerId != null && !trailerFailed} trailerLoading=$trailerLoading trailerPlaying=$trailerPlaybackStarted")
        }
    }

    // The experimental shelf preview must never steal focus from its movie card.
    LaunchedEffect(movie.id, playFocusRequester, autoFocusPlayButton) {
        if (autoFocusPlayButton) {
            delay(250L)
            playFocusRequester?.let { requester ->
                runCatching { requester.requestFocus() }
            }
        }
    }

    // Resolve a real cinematic backdrop independently of remote focus. Prefer the
    // dedicated artwork-service still over generic catalogue background artwork.
    LaunchedEffect(movie.id) {
        val still = runCatching { onLookupArtwork(movie)?.second }.getOrNull()
        if (!still.isNullOrBlank()) {
            liveBackgroundUrl = still
            backgroundFailed = false
        }
    }

    // Start the preview after the hero receives focus, and keep its lifetime
    // inside the featured shelf. Leaving the hero disposes the player immediately.
    LaunchedEffect(movie.id, enableInlineTrailer, previewActive) {
        if (!enableInlineTrailer) return@LaunchedEffect
        while (isActive) {
            snapshotFlow { previewActive ?: heroHasFocus }.first { it }
            TrailerDiagnostics.record(diagnosticContext, "FOCUS hero entered title=${movie.title} movieId=${movie.id}")
            delay(5_000L)
            if (!(previewActive ?: heroHasFocus)) continue

            if (trailerId == null && !trailerFailed) {
                TrailerDiagnostics.record(diagnosticContext, "LOOKUP begin title=${movie.title}")
                val result = runCatching { onLookupTrailer(movie) }
                val candidate = result.getOrNull()
                if (result.isFailure) TrailerDiagnostics.record(diagnosticContext, "LOOKUP exception=${result.exceptionOrNull()?.javaClass?.simpleName}: ${result.exceptionOrNull()?.message}")
                if (!candidate.isNullOrBlank() && !trailerFailed && heroHasFocus) {
                    TrailerDiagnostics.record(diagnosticContext, "LOOKUP success trailerId=$candidate")
                    trailerLoading = true
                    trailerPlaybackStarted = false
                    trailerId = candidate
                } else {
                    TrailerDiagnostics.record(diagnosticContext, "LOOKUP no trailer ID title=${movie.title}")
                }
            }

            snapshotFlow { previewActive ?: heroHasFocus }.first { !it }
            TrailerDiagnostics.record(diagnosticContext, "FOCUS hero left; stopping inline trailer title=${movie.title}")
            TrailerDiagnostics.setScreenPhase(diagnosticContext, "TRAILER_STOPPING")
            trailerId = null
            trailerLoading = false
            trailerPlaybackStarted = false
            TrailerDiagnostics.setScreenPhase(diagnosticContext, "TRAILER_STOPPED")
        }
    }

    // Allow slower TV devices and connections enough time to initialise and buffer.
    // Once YouTube confirms PLAYING, do not impose an arbitrary lifetime on the preview.
    LaunchedEffect(trailerId) {
        val activeTrailerId = trailerId ?: return@LaunchedEffect
        delay(45_000L)
        if (trailerId == activeTrailerId && !trailerPlaybackStarted) {
            TrailerDiagnostics.record(diagnosticContext, "TIMEOUT trailer did not start videoId=$activeTrailerId after=45000ms")
            trailerFailed = true
            trailerLoading = false
        }
    }

    BoxWithConstraints(
        Modifier.fillMaxWidth().fillMaxHeight()
            // Keep focus within the hero as one group; the parent scroll is locked while focused.
            .focusGroup()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) {
                    false
                } else {
                    when (event.key) {
                        Key.DirectionUp -> {
                            if (onUpPressed != null) {
                                onUpPressed()
                                true
                            } else {
                                upFocusRequester?.let { requester ->
                                    runCatching { requester.requestFocus(); true }.getOrDefault(false)
                                } ?: false
                            }
                        }
                        Key.DirectionDown -> {
                            if (onDownPressed != null) {
                                onDownPressed()
                                true
                            } else {
                                downFocusRequester?.let { requester ->
                                    runCatching { requester.requestFocus(); true }.getOrDefault(false)
                                } ?: false
                            }
                        }
                        else -> false
                    }
                }
            }
            .onFocusChanged { state ->
                heroHasFocus = state.hasFocus
                onHeroFocus(state.hasFocus)
            }
            .background(SurfaceDark, RoundedCornerShape(13.dp))
            .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(13.dp))
    ) {
        // The Home hero must use a real landscape movie still from the artwork service.
        // Never substitute the portrait poster: if the still is unavailable or fails to load,
        // keep the cinematic background neutral until a genuine still can be shown.
        if (!liveBackgroundUrl.isNullOrBlank() && !backgroundFailed) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current).data(liveBackgroundUrl).crossfade(true).build(),
                contentDescription = movie.title + " movie still",
                contentScale = ContentScale.Crop,
                // Anchor the cinematic still at the top so the feature shows its upper artwork
                // rather than cropping around the vertical centre of the image.
                alignment = Alignment.TopCenter,
                // Clip only the static backdrop image to the hero's rounded panel.
                // Keep the YouTube player surface completely un-clipped for Fire TV playback.
                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(13.dp)),
                onError = { backgroundFailed = true }
            )
        } else {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.linearGradient(listOf(Color(0xFF252033), Color(0xFF11131D), Color(0xFF35202B)))
                )
            )
        }
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color(0xFF080808).copy(alpha = 0.98f), Color(0xFF080808).copy(alpha = 0.88f), Color(0xFF080808).copy(alpha = 0.34f), Color.Transparent))))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xFF080808).copy(alpha = 0.12f), Color(0xFF080808).copy(alpha = 0.62f)))))
        if (enableInlineTrailer && trailerId != null && !trailerFailed) {
            Box(
                Modifier.align(Alignment.TopEnd)
                    // Match the frame to the YouTube player's native 16:9 video shape.
                    // Derive width from the available height instead of using a screen-width fraction.
                    .padding(top = 22.dp, end = 22.dp)
                    .fillMaxHeight(0.76f)
                    // The height is the fixed dimension: derive the width from it.
                    // Compose otherwise prefers the available width, which can leave
                    // the WebView visibly letterboxed inside a taller outline.
                    .aspectRatio(16f / 9f, matchHeightConstraintsFirst = true)
                    // Keep the YouTube WebView edge-to-edge with no decorative frame.
                    // Do not clip or round the surface; that can break Fire TV playback.
            ) {
                FeaturedYouTubeTrailer(
                    videoId = trailerId!!,
                    screen = "HOME_FEATURED",
                    creationReason = "hero-trailer-visible-after-focus",
                    onPlaybackPrepared = {
                        TrailerDiagnostics.record(diagnosticContext, "PLAYER prepared videoId=$trailerId")
                        trailerLoading = false
                    },
                    onPlaybackReady = {
                        TrailerDiagnostics.record(diagnosticContext, "PLAYER playback progress confirmed videoId=$trailerId")
                        TrailerDiagnostics.setScreenPhase(diagnosticContext, "TRAILER_PLAYING")
                        trailerLoading = false
                        trailerPlaybackStarted = true
                    },
                    onPlaybackError = {
                        TrailerDiagnostics.record(diagnosticContext, "PLAYER error callback videoId=$trailerId")
                        trailerFailed = true
                        trailerLoading = false
                    },
                    onPlaybackEnded = {
                        TrailerDiagnostics.record(diagnosticContext, "PLAYER ended videoId=$trailerId")
                        trailerId = null
                    }
                )
                if (!trailerPlaybackStarted) {
                    Box(
                        Modifier.fillMaxSize().background(Color(0xFF090909)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Preparing trailer…", color = TextMuted, fontSize = 12.sp)
                    }
                }
            }
        }
        // Keep the actions visible from the first frame. When a trailer arrives,
        // animate the whole copy/action column narrower while keeping it bottom-aligned.
        val trailerVisible = enableInlineTrailer && trailerId != null && !trailerFailed
        // Switch the copy column to its compact width immediately; the synopsis
        // itself fades between compact and banner layouts instead of reflowing line by line.
        val detailsWidth = if (trailerVisible) 0.46f else 0.76f
        Column(
            Modifier.align(Alignment.TopStart)
                .fillMaxWidth(detailsWidth)
                .fillMaxHeight()
                .padding(start = 28.dp, top = 24.dp, end = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text("FEATURED ON EINTHUSAN", color = Color(0xFFFF6972), fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
            Text(movie.title, color = Color.White, fontSize = 34.sp, lineHeight = 38.sp, fontWeight = FontWeight.Black, maxLines = 2)
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(movie.language.uppercase(), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text("•", color = TextMuted)
                Text(movie.year, color = Color.White.copy(alpha = 0.86f), fontSize = 12.sp)
                if (movie.isDubbed) {
                    Text("•", color = TextMuted)
                    Text("DUBBED", color = Color.White.copy(alpha = 0.86f), fontSize = 12.sp)
                }
                if (movie.genre.isNotBlank() && !movie.genre.equals("Cinema", ignoreCase = true)) {
                    Text("•", color = TextMuted)
                    Text(movie.genre, color = Color.White.copy(alpha = 0.86f), fontSize = 12.sp)
                }
                movie.rating?.let { Text("★ " + String.format("%.1f", it), color = Color(0xFFFFD166), fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            }
            // The featured hero keeps the DUBBED text beside the year;
            // the separate Dubbed artwork badge is intentionally omitted here.
            if (movie.description.isNotBlank()) {
                // Compact synopsis fades in after the trailer layout has settled.
                // Its width stays fixed while visible, avoiding moving/reflowing text.
                AnimatedVisibility(
                    visible = trailerVisible,
                    enter = fadeIn(animationSpec = tween(320)),
                    exit = fadeOut(animationSpec = tween(220))
                ) {
                    Text(
                        movie.description,
                        modifier = Modifier.fillMaxWidth(),
                        color = Color.White,
                        fontSize = 11.sp,
                        maxLines = 8,
                        softWrap = true,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = 15.sp
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Row(Modifier.focusGroup().padding(top = 3.dp), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                Box(Modifier) {
                    PrimaryButton("▶  Watch Now", onPlay, focusRequester = playFocusRequester)
                }
                Box(Modifier) {
                    SecondaryButton("ⓘ  More Info", onDetails)
                }
                if (trailerFailed && !trailerId.isNullOrBlank()) {
                    SecondaryButton("▶  Watch trailer on YouTube", { onWatchTrailer(trailerId!!) })
                }
            }
        }
        // Full-width synopsis fades back in across the banner when no trailer is shown.
        if (movie.description.isNotBlank()) {
            AnimatedVisibility(
                visible = !trailerVisible,
                modifier = Modifier.align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(start = 28.dp, end = 28.dp, bottom = 82.dp),
                enter = fadeIn(animationSpec = tween(320)),
                exit = fadeOut(animationSpec = tween(220))
            ) {
                Text(
                    movie.description,
                    modifier = Modifier.fillMaxWidth(),
                    color = Color.White,
                    fontSize = 11.sp,
                    maxLines = 3,
                    softWrap = true,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 15.sp
                )
            }
        }
    }
}

@Composable
private fun ShelfHeading(title: String, subtitle: String?) {
    Column(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        if (subtitle != null) Text(subtitle, color = TextMuted, fontSize = 11.sp)
    }
}

private class SearchPageSession {
    val composerQueryState = mutableStateOf("")
    val popularityTypeState = mutableStateOf("view")
    val popularityPeriodState = mutableStateOf("alltime")
    val selectedCastPersonIdState = mutableStateOf<String?>(null)
    val focusedCastPersonIdState = mutableStateOf<String?>(null)
    val yearBrowseModeState = mutableStateOf("Years")
    val directorPageState = mutableIntStateOf(0)
    val ratingFiltersState = mutableStateOf(mapOf("Action" to 4.0, "Comedy" to 4.0, "Romance" to 4.0, "Storyline" to 4.0, "Performance" to 4.0, "Atleast" to 0.0))
    var returningFromYearDetails by mutableStateOf(false)
    var lastDirectorQuery by mutableStateOf<String?>(null)
}

@Composable
private fun SearchPage(
    selectedLanguage: String,
    session: SearchPageSession,
    selectedOption: String?, onSelectedOption: (String?) -> Unit,
    alphabetPage: Int, onAlphabetPage: (Int) -> Unit,
    query: String, onQuery: (String) -> Unit, actor: String, onActor: (String) -> Unit,
    director: String, onDirector: (String) -> Unit, genre: String, onGenre: (String) -> Unit,
    year: String, onYear: (String) -> Unit, alphabetical: Boolean, onAlphabetical: (Boolean) -> Unit,
    movies: List<CatalogMovie>, totalPages: Int, totalResults: Int, favourites: Set<String>, onSelect: (CatalogMovie, String) -> Unit, onToggleSaved: (String) -> Unit,
    focusRequesters: MutableMap<String, FocusRequester>, shelfStates: MutableMap<String, LazyListState>,
    gridStates: MutableMap<String, androidx.compose.foundation.lazy.grid.LazyGridState>, restoreFocusKey: String?,
    titleFocus: FocusRequester, actorFocus: FocusRequester, directorFocus: FocusRequester,
    homeFocus: FocusRequester,
    genreFocus: FocusRequester, yearFocus: FocusRequester, resultsFocus: FocusRequester,
    uhdAvailability: Map<String, Boolean>, fourKAvailability: Map<String, Boolean>, searchStatus: String, searchLoading: Boolean,
    onMovieFocused: (CatalogMovie) -> Unit,
    actors: List<DiscoveryPerson>, directors: List<EinthusanBrowsePerson>, discoveryLoading: Boolean,
    browseData: EinthusanBrowseData?, browseLoading: Boolean, castRole: String, onCastRole: (String) -> Unit,
    castDefaultMovies: List<CatalogMovie>,
    onBrowseHref: (String) -> Unit,
    onActorSelected: (String) -> Unit, onDirectorSelected: (String) -> Unit,
    onOpenExploreMovies: () -> Unit
) {
    val options = listOf("Alphabet", "Year", "Cast", "Popularity", "Rating", "Director", "Composer")
    var composerQuery by session.composerQueryState
    var popularityType by session.popularityTypeState
    var popularityPeriod by session.popularityPeriodState
    var ratingFilters by session.ratingFiltersState
    val numericalFocusRequester = remember { FocusRequester() }
    val castPaginationFocusRequester = remember { FocusRequester() }
    val directorPaginationFocusRequester = remember { FocusRequester() }
    val yearPaginationFocusRequester = remember { FocusRequester() }
    val popularityPaginationFocusRequester = remember { FocusRequester() }
    val yearListStateKey = "year-search|$selectedLanguage|$year|$alphabetPage"
    val yearListState = remember(yearListStateKey) {
        shelfStates.getOrPut(yearListStateKey) { LazyListState() }
    }
    val alphabetOptionFocusRequester = remember { FocusRequester() }
    val websiteSearchFocusRequester = remember { FocusRequester() }
    val alphabetPaginationFocusRequester = remember { FocusRequester() }
    val alphabetSelectedChipFocusRequester = remember { FocusRequester() }
    val yearDecadeFocusRequester = remember { FocusRequester() }
    val yearModeYearsFocusRequester = remember { FocusRequester() }
    val yearDecadeChipFocusRequester = remember { FocusRequester() }
    val castActorsFocusRequester = remember { FocusRequester() }
    val castActressesFocusRequester = remember { FocusRequester() }
    val yearChipFocusRequester = remember { FocusRequester() }
    // TV key events can arrive while a conditional filter chip is being recomposed.
    // A not-yet-attached FocusRequester must never be allowed to crash the main thread.
    fun requestFocusSafely(requester: FocusRequester?): Boolean =
        requester?.let { runCatching { it.requestFocus(); true }.getOrDefault(false) } ?: false
    val castPersonFocusRequesters = remember { mutableMapOf<String, FocusRequester>() }
    var selectedCastPersonId by session.selectedCastPersonIdState
    var focusedCastPersonId by session.focusedCastPersonIdState
    var yearBrowseMode by session.yearBrowseModeState
    // Director discovery keeps its own selection, page, and focus targets separate from Cast.
    var directorPage by session.directorPageState
    val directorPersonFocusRequesters = remember { mutableMapOf<String, FocusRequester>() }
    // Composer has independent focus targets; do not reuse or mutate Director focus state.
    val composerPersonFocusRequesters = remember { mutableMapOf<String, FocusRequester>() }
    val yearDecades = browseData?.decades?.map { it.label }.orEmpty()
    val latestAvailableDecade = yearDecades.maxByOrNull { it.removeSuffix("s").toIntOrNull() ?: Int.MIN_VALUE }.orEmpty()
    val yearDecade = when {
        year.endsWith("s") -> year
        year.toIntOrNull() != null -> "${(year.toInt() / 10) * 10}s"
        latestAvailableDecade.isNotBlank() -> latestAvailableDecade
        else -> ""
    }
    // Keep every source-provided year available in Years mode. The user can scroll
    // across the complete live list instead of being silently restricted to 2020s.
    val yearsInDecade = browseData?.years?.map { it.label }.orEmpty()
    LaunchedEffect(selectedOption, selectedLanguage, popularityType, popularityPeriod, ratingFilters) {
        if (selectedOption == "Popularity") {
            val popularityLanguage = selectedLanguage.lowercase().takeIf { it != "all" } ?: "tamil"
            onAlphabetPage(0)
            onBrowseHref("find=Popularity&lang=$popularityLanguage&ptype=$popularityType&tp=$popularityPeriod")
        } else if (selectedOption == "Rating") {
            // Match Einthusan's actual Rating form request. The website applies these
            // five category thresholds before returning its movie cards; sending only
            // find=Rating omits the filters and is not equivalent to the browser page.
            // ratecount=1 is the website's default minimum rating-count parameter.
            val ratingParameters = listOf(
                "action" to "Action",
                "comedy" to "Comedy",
                "romance" to "Romance",
                "storyline" to "Storyline",
                "performance" to "Performance"
            ).joinToString("&") { (parameter, category) ->
                "$parameter=${(ratingFilters[category] ?: 0.0).toInt()}"
            }
            onAlphabetPage(0)
            onBrowseHref("find=Rating&$ratingParameters&ratecount=1")
        }
    }

    LaunchedEffect(selectedOption) {
        if (selectedOption == "Cast") {
            // Re-entering Cast always returns to the actor/actress landing row.
            // Clear any previous person's results and stale website query so the
            // old selection cannot leave the page showing an empty "no matching" state.
            selectedCastPersonId = null
            focusedCastPersonId = null
            onAlphabetPage(0)
            onQuery("")
            onActor("")
            onAlphabetical(false)
            onBrowseHref("")
        }
    }
    // Declared before the selection effect so Rating's initial focus target is in scope.
    val ratingActionFocusRequester = remember { FocusRequester() }
    LaunchedEffect(selectedOption, directors.size, browseData?.composers?.size) {
        if (selectedOption == null) {
            delay(150)
            runCatching { alphabetOptionFocusRequester.requestFocus() }
        } else if (selectedOption == "Alphabet") {
            delay(100)
            runCatching { numericalFocusRequester.requestFocus() }
        } else if (selectedOption == "Year") {
            delay(100)
            runCatching { yearModeYearsFocusRequester.requestFocus() }
        } else if (selectedOption == "Cast") {
            delay(100)
            runCatching { castActorsFocusRequester.requestFocus() }
        } else if (selectedOption == "Director") {
            delay(100)
            runCatching { directorPersonFocusRequesters.values.firstOrNull()?.requestFocus() }
        } else if (selectedOption == "Composer") {
            delay(100)
            runCatching { composerPersonFocusRequesters.values.firstOrNull()?.requestFocus() }
        } else if (selectedOption == "Rating") {
            delay(120)
            runCatching { ratingActionFocusRequester.requestFocus() }
        } else if (selectedOption == "Search") {
            delay(120)
            runCatching { websiteSearchFocusRequester.requestFocus() }
        }
    }

    LaunchedEffect(selectedOption, yearBrowseMode, browseData?.years?.size, browseData?.decades?.size) {
        if (selectedOption == "Year" && session.returningFromYearDetails) {
            // SearchPage is temporarily removed while Movie Details is visible.
            // Preserve the selected year and server page when returning from a film.
            session.returningFromYearDetails = false
            return@LaunchedEffect
        }
        if (selectedOption == "Year") {
            val latest = if (yearBrowseMode == "Years") {
                browseData?.years?.maxByOrNull { it.label.toIntOrNull() ?: Int.MIN_VALUE }
            } else {
                browseData?.decades?.maxByOrNull { it.label.removeSuffix("s").toIntOrNull() ?: Int.MIN_VALUE }
            } ?: return@LaunchedEffect
            // Entering the Year page or changing mode starts from the latest
            // website-provided option; no calendar year is hard-coded.
            onYear(latest.label)
            onAlphabetPage(0)
            onQuery("")
            onAlphabetical(false)
            onBrowseHref(latest.href)
        }
    }
    LaunchedEffect(director) {
        // Compare against session state so a temporary Movie Details composition
        // cannot reset Director pagination, while a genuinely new person starts at page 1.
        if (session.lastDirectorQuery != director) {
            session.lastDirectorQuery = director
            directorPage = 0
        }
    }
    val castLandingMovies = selectedOption == "Cast" && selectedCastPersonId == null && castDefaultMovies.isNotEmpty()
    val ratingFilterChoices = listOf("Action", "Comedy", "Romance", "Storyline", "Performance", "Atleast")
    val displayedMovies = remember(movies, selectedOption, alphabetical, query, year, castDefaultMovies, selectedCastPersonId, ratingFilters) {
        if (selectedOption == "Cast" && selectedCastPersonId == null && castDefaultMovies.isNotEmpty()) castDefaultMovies else when (selectedOption) {
            "Alphabet" -> movies.filter { movie ->
                when {
                    // Trust the website's Numbers collection rather than inferring it from title characters.
                    query == "#" -> true
                    query.isBlank() -> true
                    else -> movie.title.trimStart().startsWith(query, ignoreCase = true)
                }
            }.sortedBy { it.title.lowercase() }
            // Einthusan already applies the selected decade/year in its browse URL.
            // Filtering again against parsed poster metadata discards valid titles.
            "Year" -> movies
            // Popularity order is supplied by Einthusan. Never re-sort it using local ratings.
            "Popularity" -> movies
            // Keep the website's listing and order. Audit scores refine matching website
            // films; missing audit data falls back to the website result.
            // Rating thresholds are sent to Einthusan in the website query above.
            // Trust that server-filtered result set and preserve its ordering; applying
            // a second local filter can discard valid cards when optional rating metadata
            // is absent or represented differently in the parsed movie record.
            "Rating" -> movies
            else -> movies
        }
    }
    // The Cast landing shelf is a local one-film-per-person preview list, not a server-paged query.
    // Give it the same 30-card page size as the website-backed Alphabet results.
    val castLandingPageSize = 30
    val castLandingPageCount = ((displayedMovies.size + castLandingPageSize - 1) / castLandingPageSize).coerceAtLeast(1)
    val alphabetPageCount = when {
        castLandingMovies -> castLandingPageCount
        else -> totalPages.coerceAtLeast(1)
    }
    // Website-backed browse modes use the repository's server-page window.
    val directorPageSize = 30
    val directorPageCount = ((displayedMovies.size + directorPageSize - 1) / directorPageSize).coerceAtLeast(1)
    val visibleMovies = when {
        castLandingMovies -> displayedMovies.drop(alphabetPage * castLandingPageSize).take(castLandingPageSize)
        selectedOption == "Director" -> displayedMovies.drop(directorPage * directorPageSize).take(directorPageSize)
        else -> displayedMovies
    }
    val gridStateKey = "search-grid|${selectedOption ?: "menu"}|$query|${if (selectedOption == "Year") year else ""}|${if (selectedOption == "Cast") selectedCastPersonId.orEmpty() else ""}|${if (selectedOption == "Director") director else ""}|${if (selectedOption == "Composer") composerQuery else ""}|${if (selectedOption == "Popularity") "$popularityType|$popularityPeriod" else ""}|${if (selectedOption == "Director") directorPage else alphabetPage}"
    val gridState = remember(gridStateKey) {
        gridStates.getOrPut(gridStateKey) { androidx.compose.foundation.lazy.grid.LazyGridState() }
    }
    // When an Alphabet page changes, move TV focus to the first movie on that page.
    // The requester is registered by the tile during composition, so wait for the
    // new page's first card to exist before requesting focus.
    LaunchedEffect(selectedOption, alphabetPage, selectedCastPersonId, visibleMovies.firstOrNull()?.id, restoreFocusKey, year, directorPage) {
        val restoreId = restoreFocusKey?.takeIf { it.startsWith("search|") }?.removePrefix("search|")
        val restoredIndex = restoreId?.let { id -> visibleMovies.indexOfFirst { it.id == id } } ?: -1
        if (restoredIndex >= 0) {
            // The selected result takes priority over the normal first-card focus policy.
            gridState.scrollToItem(restoredIndex)
            delay(280)
            focusRequesters[restoreFocusKey!!]?.let { requester -> runCatching { requester.requestFocus() } }
            return@LaunchedEffect
        }
        if (selectedOption == "Alphabet" || selectedOption == "Year" || selectedOption == "Rating" || selectedOption == "Composer" || (selectedOption == "Cast" && (selectedCastPersonId != null || castLandingMovies))) {
            if (selectedOption == "Year") {
                val restoredIndex = restoreFocusKey?.takeIf { it.startsWith("search|") }
                    ?.let { key -> visibleMovies.indexOfFirst { "search|${it.id}" == key } } ?: -1
                val targetIndex = if (restoredIndex >= 0) restoredIndex else 0
                if (visibleMovies.isNotEmpty()) {
                    gridState.scrollToItem(targetIndex)
                    delay(280)
                    val targetMovie = visibleMovies.getOrNull(targetIndex)
                    targetMovie?.let { focusRequesters["search|${it.id}"] }?.let { requester ->
                        runCatching { requester.requestFocus() }
                    }
                }
            } else {
                val firstMovie = visibleMovies.firstOrNull() ?: return@LaunchedEffect
                delay(280)
                val firstMovieFocusKey = if (castLandingMovies) "cast-preview|0|${firstMovie.id}" else "search|${firstMovie.id}"
                focusRequesters[firstMovieFocusKey]?.let { requester ->
                    runCatching { requester.requestFocus() }
                }
            }
        }
    }
    // Search cards are removed from composition while Movie Details is open. Restore
    // the exact result, including the internal grid position for non-alphabet searches.
    LaunchedEffect(restoreFocusKey, visibleMovies, selectedOption, alphabetPage, gridState) {
        val targetKey = restoreFocusKey?.takeIf { it.startsWith("search|") } ?: return@LaunchedEffect
        val targetId = targetKey.removePrefix("search|")
        val targetIndex = visibleMovies.indexOfFirst { it.id == targetId }
        if (targetIndex >= 0) {
            if (selectedOption != "Alphabet" && selectedOption != "Year") gridState.scrollToItem(targetIndex)
            delay(240)
            focusRequesters[targetKey]?.let { runCatching { it.requestFocus() } }
        }
    }
    Column(
        Modifier.fillMaxWidth().then(if (selectedOption == "Search" || selectedOption == "Alphabet" || selectedOption == "Year" || selectedOption == "Cast" || selectedOption == "Popularity" || selectedOption == "Rating" || selectedOption == "Director" || selectedOption == "Composer") Modifier.fillMaxHeight() else Modifier),
        // Keep discovery headers compact and give Search the same full-height results viewport as Alphabet.
        verticalArrangement = Arrangement.spacedBy(if (selectedOption == "Search" || selectedOption == "Alphabet" || selectedOption == "Year" || selectedOption == "Cast" || selectedOption == "Popularity" || selectedOption == "Rating" || selectedOption == "Director" || selectedOption == "Composer") 5.dp else 14.dp)
    ) {
        if (selectedOption == null) {
            Column(
                Modifier.fillMaxWidth().background(Color(0xFF101214), RoundedCornerShape(14.dp))
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp)).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("DISCOVER", color = Color(0xFFFF6972), fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.6.sp)
                Text("Search Einthusan", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text("Choose how you want to find a movie · $selectedLanguage", color = TextMuted, fontSize = 12.sp)
            }
            val rows = options.chunked(4)
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                rows.forEachIndexed { rowIndex, rowOptions ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        rowOptions.forEach { option ->
                            val icon = when(option) {
                                "Alphabet" -> "A–Z"
                                "Year" -> "YEAR"
                                "Cast" -> "CAST"
                                "Popularity" -> "TOP"
                                "Rating" -> "★"
                                "Director" -> "DIR"
                                else -> "MUSIC"
                            }
                            val tileIconRes = when(option) {
                                "Alphabet" -> R.drawable.ic_discover_alphabet
                                "Year" -> R.drawable.ic_discover_year
                                "Cast" -> R.drawable.ic_discover_cast
                                "Popularity" -> R.drawable.ic_discover_popularity
                                "Rating" -> R.drawable.ic_discover_rating
                                "Director" -> R.drawable.ic_discover_director
                                "Composer" -> R.drawable.ic_composer_guitar
                                else -> null
                            }
                            var optionFocused by remember(option) { mutableStateOf(false) }
                            Column(
                                Modifier.weight(1f).height(112.dp).clip(RoundedCornerShape(12.dp))
                                    .then(if (option == "Alphabet") Modifier.focusRequester(alphabetOptionFocusRequester) else Modifier)
                                    .graphicsLayer {
                                        val focusScale = if (optionFocused) 1.055f else 1f
                                        scaleX = focusScale
                                        scaleY = focusScale
                                        shadowElevation = if (optionFocused) 28f else 0f
                                    }
                                    .background(Color(0xFF202326))
                                    // A clear grey focus ring, matching the Settings navigation cue.
                                    .border(
                                        if (optionFocused) 7.dp else 1.dp,
                                        if (optionFocused) Color.White else Color.White.copy(alpha = 0.10f),
                                        RoundedCornerShape(12.dp)
                                    )
                                    .onFocusChanged { optionFocused = it.isFocused }
                                    .clickable {
                                        onSelectedOption(option)
                                        onBrowseHref("")
                                        // Each discovery mode starts with its own clean criteria.
                                        // In particular, a previous Year selection must not constrain Alphabet.
                                        onYear("All")
                                        onGenre("All")
                                        onActor("")
                                        onDirector("")
                                        onAlphabetPage(0)
                                        if (option == "Alphabet") {
                                            onQuery("#")
                                            onAlphabetical(true)
                                        } else {
                                            onQuery("")
                                            onAlphabetical(false)
                                        }
                                    },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                if (tileIconRes != null) {
                                    Image(
                                        painter = painterResource(tileIconRes),
                                        contentDescription = option,
                                        modifier = Modifier.height(34.dp)
                                    )
                                } else {
                                    Text(icon, color = Color(0xFFFF6972), fontSize = 22.sp, fontWeight = FontWeight.Black)
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(option, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (rowIndex == rows.lastIndex) {
                            var exploreSearchFocused by remember { mutableStateOf(false) }
                            Column(
                                Modifier.weight(1f).height(112.dp).clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF202326))
                                    .border(
                                        if (exploreSearchFocused) 3.dp else 1.dp,
                                        if (exploreSearchFocused) Color(0xFFB8C2CC) else Color.White.copy(alpha = 0.10f),
                                        RoundedCornerShape(12.dp)
                                    )
                                    .onFocusChanged { exploreSearchFocused = it.isFocused }
                                    .clickable {
                                        onSelectedOption("Search")
                                        onBrowseHref("")
                                        onYear("All")
                                        onGenre("All")
                                        onActor("")
                                        onDirector("")
                                        onAlphabetPage(0)
                                        onQuery("")
                                        onAlphabetical(false)
                                    },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text("⌕", color = Color(0xFFFF6972), fontSize = 26.sp, fontWeight = FontWeight.Black)
                                Spacer(Modifier.height(5.dp))
                                Text("Search", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                        } else {
                            repeat(4 - rowOptions.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        } else {
            if (selectedOption == "Search") {
                // Match Alphabet's compact left-hand title/description with the
                // primary control aligned alongside it, rather than stacked below.
                Row(
                    Modifier.fillMaxWidth().height(58.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Column(Modifier.width(126.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Search", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text("Find movies by title", color = TextMuted, fontSize = 9.sp, maxLines = 2, lineHeight = 11.sp)
                    }
                    OutlinedTextField(
                        value = query,
                        onValueChange = { value ->
                            onAlphabetPage(0)
                            onAlphabetical(false)
                            onBrowseHref("")
                            onQuery(value)
                        },
                        modifier = Modifier.weight(1f).height(52.dp).focusRequester(websiteSearchFocusRequester),
                        singleLine = true,
                        placeholder = { Text("Movie name", color = TextMuted, fontSize = 13.sp) },
                        leadingIcon = {
                            Canvas(Modifier.size(18.dp)) {
                                val stroke = 2.dp.toPx()
                                drawCircle(
                                    color = TextMuted,
                                    radius = size.minDimension * 0.31f,
                                    center = androidx.compose.ui.geometry.Offset(size.width * 0.40f, size.height * 0.40f),
                                    style = Stroke(width = stroke)
                                )
                                drawLine(
                                    color = TextMuted,
                                    start = androidx.compose.ui.geometry.Offset(size.width * 0.63f, size.height * 0.63f),
                                    end = androidx.compose.ui.geometry.Offset(size.width * 0.94f, size.height * 0.94f),
                                    strokeWidth = stroke,
                                    cap = StrokeCap.Round
                                )
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFFE50914),
                            unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                            cursorColor = Color(0xFFE50914)
                        )
                    )
                }
            } else if (selectedOption == "Alphabet") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    Column(Modifier.width(126.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Alphabet", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                        Text("Browse $selectedLanguage movies by letter", color = TextMuted, fontSize = 9.sp, maxLines = 2, lineHeight = 11.sp)
                    }
                    Row(
                        Modifier.weight(1f).focusGroup().onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionUp) {
                                requestFocusSafely(homeFocus)
                            } else false
                        },
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        (listOf("#") + ('A'..'Z').map { it.toString() }).forEach { letter ->
                            val selected = query.equals(letter, true)
                            var focused by remember(letter) { mutableStateOf(false) }
                            Box(
                                Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(5.dp))
                                    .background(if (selected) Color(0xFFE50914) else Color(0xFF171B22))
                                    .border(if (focused) 3.dp else 1.dp, if (focused) Color(0xFF7B8490) else if (selected) Color(0xFFE50914) else Color(0xFF3B82F6), RoundedCornerShape(5.dp))
                                    .then(if (letter == "#") Modifier.focusRequester(numericalFocusRequester) else Modifier)
                                    .then(if (selected) Modifier.focusRequester(alphabetSelectedChipFocusRequester) else Modifier)
                                    .onFocusChanged { focused = it.isFocused }
                                    .clickable { onAlphabetPage(0); onQuery(letter); onAlphabetical(true) }.focusable(),
                                contentAlignment = Alignment.Center
                            ) { Text(letter, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold) }
                        }
                    }
                }
            } else if (selectedOption == "Year") {
                Row(
                    Modifier.fillMaxWidth().height(78.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Column(Modifier.width(100.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Year", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                        Text("Browse $selectedLanguage movies by decade and year", color = TextMuted, fontSize = 9.sp, maxLines = 2, lineHeight = 11.sp)
                    }
                    Column(Modifier.width(82.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("Decade", "Years").forEachIndexed { index, mode ->
                            val selected = yearBrowseMode == mode
                            var focused by remember(mode) { mutableStateOf(false) }
                            val modeRequester = if (index == 0) yearDecadeFocusRequester else yearModeYearsFocusRequester
                            Box(
                                Modifier.fillMaxWidth().height(29.dp).clip(RoundedCornerShape(5.dp))
                                    .background(if (selected) Color(0xFFE50914) else Color(0xFF171B22))
                                    .border(if (focused) 3.dp else 1.dp, if (focused) Color(0xFF7B8490) else if (selected) Color(0xFFE50914) else Color(0xFF3B82F6), RoundedCornerShape(5.dp))
                                    .focusRequester(modeRequester)
                                    .onPreviewKeyEvent { event ->
                                        if (event.type != KeyEventType.KeyDown) false else when (event.key) {
                                            Key.DirectionRight -> {
                                                requestFocusSafely(if (index == 0) yearDecadeChipFocusRequester else yearChipFocusRequester)
                                                true
                                            }
                                            Key.DirectionDown -> if (index == 0) { requestFocusSafely(yearModeYearsFocusRequester); true } else false
                                            Key.DirectionUp -> if (index == 1) { requestFocusSafely(yearDecadeFocusRequester); true } else { requestFocusSafely(homeFocus); true }
                                            else -> false
                                        }
                                    }
                                    .onFocusChanged { focused = it.isFocused }
                                    .clickable { yearBrowseMode = mode }.focusable()
                                    .padding(horizontal = 7.dp),
                                contentAlignment = Alignment.Center
                            ) { Text(mode, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold) }
                        }
                    }
                    Box(
                        Modifier.weight(1f).height(70.dp).clip(RoundedCornerShape(9.dp))
                            .background(Color(0xFF202326), RoundedCornerShape(9.dp))
                            .border(2.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(9.dp))
                            .padding(horizontal = 5.dp, vertical = 3.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        YearFilterRow(
                            options = if (yearBrowseMode == "Decade") listOf("All years") + yearDecades else yearsInDecade,
                            selected = if (yearBrowseMode == "Decade") yearDecade else year.takeIf { it.toIntOrNull() != null } ?: "",
                            firstChipFocusRequester = if (yearBrowseMode == "Decade") yearDecadeChipFocusRequester else yearChipFocusRequester,
                            upEntryFocus = if (yearBrowseMode == "Decade") yearDecadeFocusRequester else yearModeYearsFocusRequester,
                            onSelect = { selection ->
                                onAlphabetPage(0)
                                onQuery("")
                                onAlphabetical(false)
                                onYear(if (selection == "All years") "All" else selection)
                                val link = if (selection == "All years") null else if (yearBrowseMode == "Decade") browseData?.decades?.firstOrNull { it.label == selection } else browseData?.years?.firstOrNull { it.label == selection }
                                onBrowseHref(link?.href.orEmpty())
                            }
                        )
                    }
                }
            } else if (selectedOption == "Cast") {
                Row(
                    Modifier.fillMaxWidth().height(74.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(Modifier.width(100.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Cast", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                        Text("Browse $selectedLanguage movies", color = TextMuted, fontSize = 9.sp, maxLines = 2, lineHeight = 11.sp)
                    }
                    Column(
                        Modifier.width(76.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        listOf("Actors", "Actresses").forEach { role ->
                            val selected = castRole == role
                            var focused by remember(role) { mutableStateOf(false) }
                            Box(
                                Modifier.fillMaxWidth().height(25.dp).clip(RoundedCornerShape(5.dp))
                                    .background(if (selected) Color(0xFFE50914) else Color(0xFF171B22))
                                    .border(if (focused) 3.dp else 1.dp, if (focused) Color(0xFF7B8490) else if (selected) Color(0xFFE50914) else Color(0xFF3B82F6), RoundedCornerShape(5.dp))
                                    .then(if (role == "Actors") Modifier.focusRequester(castActorsFocusRequester) else Modifier.focusRequester(castActressesFocusRequester))
                                    .onPreviewKeyEvent { event ->
                                        if (event.type != KeyEventType.KeyDown) false else when (event.key) {
                                            Key.DirectionUp -> if (role == "Actors") requestFocusSafely(homeFocus) else requestFocusSafely(castActorsFocusRequester)
                                            Key.DirectionRight -> requestFocusSafely(castPersonFocusRequesters.values.firstOrNull())
                                            else -> false
                                        }
                                    }
                                    .onFocusChanged { focused = it.isFocused }.clickable {
                                        selectedCastPersonId = null
                                        onAlphabetPage(0)
                                        onCastRole(role)
                                    }.focusable(),
                                contentAlignment = Alignment.Center
                            ) { Text("Top $role", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold) }
                        }
                    }
                    EinthusanCastShelf(
                        modifier = Modifier.weight(1f),
                        people = if (castRole == "Actors") browseData?.actors.orEmpty() else browseData?.actresses.orEmpty(),
                        loading = browseLoading,
                        selectedPersonId = selectedCastPersonId,
                        focusRequesters = castPersonFocusRequesters,
                        onPersonFocused = { focusedCastPersonId = it.id },
                        onSelect = { person ->
                            selectedCastPersonId = person.id
                            onAlphabetPage(0)
                            onBrowseHref(person.href)
                        }
                    )
                }
            } else if (selectedOption == "Popularity") {
                val livePeriods = when (popularityType) {
                    "comment" -> browseData?.popularityComments.orEmpty()
                    "rating" -> browseData?.popularityRates.orEmpty()
                    else -> browseData?.popularityViews.orEmpty()
                }.filterNot { it.label.trim().startsWith("view more", ignoreCase = true) }
                val periodRows = if (livePeriods.isEmpty()) emptyList() else {
                    val rowSize = (livePeriods.size + 2) / 3
                    (0 until 3).map { row -> livePeriods.drop(row * rowSize).take(rowSize) }
                }
                // One horizontal scroll state moves all three period rows as a single block.
                // This keeps the same period column aligned while browsing long date ranges.
                val periodRowsScrollState = rememberScrollState()
                LaunchedEffect(popularityType) {
                    periodRowsScrollState.scrollTo(0)
                }
                Row(
                    Modifier.fillMaxWidth().height(60.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Column(Modifier.width(100.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            "Popularity", color = Color.White, fontSize = 16.sp,
                            fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false
                        )
                        Text("Browse $selectedLanguage top movies", color = TextMuted, fontSize = 9.sp, maxLines = 2, lineHeight = 11.sp)
                    }
                    Column(Modifier.width(68.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        listOf("Views" to "view", "Comments" to "comment", "Rates" to "rating").forEach { (label, value) ->
                            var focused by remember(value) { mutableStateOf(false) }
                            Box(
                                Modifier.fillMaxWidth().height(16.dp).clip(RoundedCornerShape(5.dp))
                                    .background(if (popularityType == value) Color(0xFFE50914) else Color(0xFF171B22))
                                    .border(if (focused) 3.dp else 1.dp, if (focused) Color(0xFF7B8490) else if (popularityType == value) Color(0xFFE50914) else Color(0xFF3B82F6), RoundedCornerShape(5.dp))
                                    .onFocusChanged { focused = it.isFocused }
                                    .clickable { popularityType = value; onAlphabetPage(0) }
                                    .focusable(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    label,
                                    modifier = Modifier.fillMaxWidth(),
                                    color = Color.White,
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    Column(
                        Modifier.weight(1f).horizontalScroll(periodRowsScrollState),
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        periodRows.forEach { rowPeriods ->
                            Row(
                                Modifier.wrapContentWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                rowPeriods.forEach { period ->
                                    val periodValue = Uri.parse(
                                        if (period.href.startsWith("/")) "https://einthusan.tv${period.href}"
                                        else "https://einthusan.tv/movie/results/?${period.href}"
                                    ).getQueryParameter("tp").orEmpty()
                                    PopularityPeriodChip(period.label, popularityPeriod == periodValue) {
                                        if (periodValue.isNotBlank()) {
                                            popularityPeriod = periodValue
                                            onAlphabetPage(0)
                                        }
                                    }
                                }
                            }
                        }
                        if (livePeriods.isEmpty()) {
                            Text("Loading live filters from Einthusan…", color = TextMuted, fontSize = 10.sp)
                        }
                    }
                }
            } else if (selectedOption != "Rating" && selectedOption != "Director" && selectedOption != "Composer") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    ChoiceChip("‹  Back", true, { onSelectedOption(null) })
                    Spacer(Modifier.width(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(selectedOption!!, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text("Browse $selectedLanguage movies", color = TextMuted, fontSize = 11.sp)
                    }
                }
            }
            when (selectedOption) {
                "Alphabet", "Year", "Cast", "Popularity" -> { }
                "Rating" -> {
                    // Keep all six filters on one compact line so the movie grid gets
                    // the vertical space it needs on a TV screen.
                    Row(
                        Modifier.fillMaxWidth().height(42.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Rating", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.width(58.dp), maxLines = 1)
                        ratingFilterChoices.forEach { category ->
                            RatingFilterDropdown(
                                label = category,
                                value = ratingFilters[category] ?: 0.0,
                                modifier = Modifier.weight(1f),
                                focusRequester = if (category == "Action") ratingActionFocusRequester else null,
                                onSelect = { score ->
                                    ratingFilters = ratingFilters.toMutableMap().apply { put(category, score) }
                                    onAlphabetPage(0)
                                }
                            )
                        }
                    }
                }
                "Director" -> {
                    Row(
                        Modifier.fillMaxWidth().height(68.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(Modifier.width(100.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Director", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                            Text("Explore filmographies", color = TextMuted, fontSize = 8.sp, maxLines = 1)
                        }
                        DirectorDiscoveryShelf(
                            modifier = Modifier.weight(1f),
                            people = directors,
                            loading = discoveryLoading,
                            selectedName = director,
                            focusRequesters = directorPersonFocusRequesters,
                            onSelect = { person -> directorPage = 0; onDirectorSelected(person.name); onBrowseHref(person.href) }
                        )
                    }
                }
                "Composer" -> {
                    // Carbon copy of Director's proven layout, with an independent
                    // composer list, selected person, and focus map.
                    Row(
                        Modifier.fillMaxWidth().height(68.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(Modifier.width(100.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Composer", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                            Text("Explore filmographies", color = TextMuted, fontSize = 8.sp, maxLines = 1)
                        }
                        ComposerDiscoveryShelf(
                            modifier = Modifier.weight(1f),
                            people = browseData?.composers.orEmpty(),
                            loading = browseLoading,
                            selectedName = composerQuery,
                            focusRequesters = composerPersonFocusRequesters,
                            onSelect = { person ->
                                onAlphabetPage(0)
                                composerQuery = person.name
                                onQuery("")
                                onBrowseHref(person.href)
                            }
                        )
                    }
                }
                "Popularity" -> { }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("RESULTS", color = Color(0xFFFF6972), fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.3.sp)
                Spacer(Modifier.weight(1f))
                Text(if (searchLoading) "Loading…" else "${if (selectedOption == "Rating") displayedMovies.size else (totalResults.takeIf { it > 0 } ?: displayedMovies.size)} movies", color = TextMuted, fontSize = 11.sp)
            }
            if (displayedMovies.isEmpty()) {
                EmptyState("No matching movies", searchStatus)
            } else {
                if (selectedOption == "Year") {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(5),
                        modifier = Modifier.fillMaxWidth().weight(1f).focusGroup(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        // Recover vertical room for the complete Year cards above the
                        // pagination row; keep the poster/card dimensions unchanged.
                        contentPadding = PaddingValues(start = 8.dp, top = 6.dp, end = 8.dp, bottom = 2.dp)
                    ) {
                        itemsIndexed(visibleMovies, key = { _, movie -> movie.id }) { index, movie ->
                            val qualityKey = "${movie.einthusanId ?: movie.id}|${movie.language.lowercase()}"
                            val focusKey = "search|${movie.id}"
                            val tileFocusRequester = remember(focusKey) {
                                focusRequesters.getOrPut(focusKey) { FocusRequester() }
                            }
                            val lastRowStart = (visibleMovies.lastIndex.coerceAtLeast(0) / 5) * 5
                            SearchMovieTile(
                                movie,
                                tileFocusRequester,
                                favourites.contains(movie.id),
                                uhdAvailable = uhdAvailability[qualityKey],
                                fourKAvailable = fourKAvailability[qualityKey],
                                onFocused = { onMovieFocused(movie) },
                                onOpen = { onSelect(movie, focusKey) },
                                onSave = { onToggleSaved(movie.id) },
                                upFocusRequester = if (index < 5) yearChipFocusRequester else null,
                                downFocusRequester = if (index >= lastRowStart) yearPaginationFocusRequester else null,
                                // Use the same compact poster frame as Cast so Year cards
                                // fit the available TV results viewport without clipping.
                                compactCastPoster = true,
                                stableYearCardLayout = true
                            )
                        }
                    }
                } else if (selectedOption == "Alphabet" || selectedOption == "Popularity" || selectedOption == "Rating" || selectedOption == "Composer") {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(5),
                        modifier = Modifier.fillMaxWidth()
                            .then(if (selectedOption == "Alphabet" || selectedOption == "Popularity" || selectedOption == "Rating" || selectedOption == "Composer") Modifier.weight(1f) else Modifier.heightIn(min = 360.dp, max = 680.dp))
                            .focusGroup(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(if (selectedOption == "Popularity") 6.dp else 8.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 3.dp)
                    ) {
                        itemsIndexed(visibleMovies, key = { _, movie -> movie.id }) { index, movie ->
                            val qualityKey = "${movie.einthusanId ?: movie.id}|${movie.language.lowercase()}"
                            val focusKey = "search|${movie.id}"
                            val tileFocusRequester = remember(focusKey) {
                                focusRequesters.getOrPut(focusKey) { FocusRequester() }
                            }
                            val lastRowStart = (visibleMovies.lastIndex.coerceAtLeast(0) / 5) * 5
                            SearchMovieTile(
                                movie,
                                tileFocusRequester,
                                favourites.contains(movie.id),
                                uhdAvailable = uhdAvailability[qualityKey],
                                fourKAvailable = fourKAvailability[qualityKey],
                                onFocused = { onMovieFocused(movie) },
                                onOpen = { onSelect(movie, focusKey) },
                                onSave = { onToggleSaved(movie.id) },
                                upFocusRequester = when {
                                    index < 5 && selectedOption == "Alphabet" -> alphabetSelectedChipFocusRequester
                                    index < 5 && selectedOption == "Composer" -> browseData?.composers?.firstOrNull { it.name.equals(composerQuery, true) }?.let { composerPersonFocusRequesters[it.id] }
                                    else -> null
                                },
                                downFocusRequester = when {
                                    selectedOption == "Popularity" && index >= lastRowStart -> popularityPaginationFocusRequester
                                    (selectedOption == "Alphabet" || selectedOption == "Rating" || selectedOption == "Composer") && index >= lastRowStart -> alphabetPaginationFocusRequester
                                    else -> null
                                },
                                compactCastPoster = selectedOption == "Composer",
                                compactPopularityPoster = selectedOption == "Popularity",
                                ratingBesideLanguage = selectedOption == "Rating"
                            )
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(5),
                        // Bound only the unselected Director landing grid; selected
                        // Director results retain the full weighted results viewport.
                        modifier = Modifier.fillMaxWidth()
                            .then(if (selectedOption == "Director" && director.isBlank()) Modifier.heightIn(min = 360.dp, max = 680.dp) else Modifier.weight(1f))
                            .focusGroup(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 3.dp)
                    ) {
                        itemsIndexed(visibleMovies, key = { index, movie ->
                            if (castLandingMovies) "cast-preview|$index|${movie.id}" else movie.id
                        }) { index, movie ->
                            val qualityKey = "${movie.einthusanId ?: movie.id}|${movie.language.lowercase()}"
                            // The same film can be the first title for more than one actor.
                            // Keep each actor preview as a distinct shelf item and focus target.
                            val focusKey = if (castLandingMovies) "cast-preview|$index|${movie.id}" else "search|${movie.id}"
                            val tileFocusRequester = remember(focusKey) {
                                focusRequesters.getOrPut(focusKey) { FocusRequester() }
                            }
                            val castColumns = 5
                            val lastCastRowStart = ((visibleMovies.lastIndex.coerceAtLeast(0) / castColumns) * castColumns)
                            val isLastCastRow = selectedOption == "Cast" && (selectedCastPersonId != null || castLandingMovies) && index >= lastCastRowStart
                            SearchMovieTile(
                                movie,
                                tileFocusRequester,
                                favourites.contains(movie.id),
                                uhdAvailable = uhdAvailability[qualityKey],
                                fourKAvailable = fourKAvailability[qualityKey] == true,
                                onFocused = { onMovieFocused(movie) },
                                onOpen = { onSelect(movie, focusKey) },
                                onSave = { onToggleSaved(movie.id) },
                                upFocusRequester = when {
                                    selectedOption == "Cast" && index < 5 -> focusedCastPersonId?.let { castPersonFocusRequesters[it] }
                                    selectedOption == "Director" && index < 5 -> directors.firstOrNull { it.name.equals(director, true) }?.let { directorPersonFocusRequesters[it.id] }
                                    else -> null
                                },
                                downFocusRequester = when {
                                    isLastCastRow -> castPaginationFocusRequester
                                    selectedOption == "Director" && index >= ((visibleMovies.lastIndex.coerceAtLeast(0) / 5) * 5) -> directorPaginationFocusRequester
                                    else -> null
                                },
                                compactCastPoster = selectedOption == "Cast" || selectedOption == "Composer"
                            )
                        }
                    }
                }
                if ((selectedOption == "Alphabet" || selectedOption == "Year" || selectedOption == "Popularity" || selectedOption == "Rating" || selectedOption == "Director" || selectedOption == "Composer" || (selectedOption == "Cast" && (selectedCastPersonId != null || castLandingMovies))) && (if (selectedOption == "Director") directorPageCount > 1 else alphabetPageCount > 1 || selectedOption == "Rating")) {
                    Row(
                        Modifier.fillMaxWidth().padding(top = if (selectedOption == "Cast") 2.dp else 3.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SecondaryButton(
                            "‹ Previous",
                            onClick = { if (selectedOption == "Director") directorPage = (directorPage - 1).coerceAtLeast(0) else onAlphabetPage((alphabetPage - 1).coerceAtLeast(0)) },
                            focusRequester = when {
                                selectedOption == "Cast" && (selectedCastPersonId != null || castLandingMovies) -> castPaginationFocusRequester
                                selectedOption == "Year" -> yearPaginationFocusRequester
                                selectedOption == "Director" -> directorPaginationFocusRequester
                                selectedOption == "Alphabet" || selectedOption == "Rating" || selectedOption == "Composer" -> alphabetPaginationFocusRequester
                                selectedOption == "Popularity" -> popularityPaginationFocusRequester
                                else -> null
                            },
                            compact = true,
                            tightFocus = true,
                            modifier = Modifier.height(if (selectedOption == "Popularity") 26.dp else 32.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("${if (selectedOption == "Director") directorPage + 1 else alphabetPage + 1} / ${if (selectedOption == "Director") directorPageCount else alphabetPageCount}", color = TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(10.dp))
                        PrimaryButton(
                            "Next ›",
                            onClick = { if (selectedOption == "Director") directorPage = (directorPage + 1).coerceAtMost(directorPageCount - 1) else onAlphabetPage((alphabetPage + 1).coerceAtMost(alphabetPageCount - 1)) },
                            compact = true,
                            tightFocus = true,
                            modifier = Modifier.height(if (selectedOption == "Popularity") 26.dp else 32.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SearchMovieTile(
    movie: CatalogMovie,
    focusRequester: FocusRequester,
    saved: Boolean,
    uhdAvailable: Boolean?,
    fourKAvailable: Boolean?,
    onFocused: () -> Unit,
    onOpen: () -> Unit,
    onSave: () -> Unit,
    upFocusRequester: FocusRequester? = null,
    downFocusRequester: FocusRequester? = null,
    compactCastPoster: Boolean = false,
    compactPopularityPoster: Boolean = false,
    ratingBesideLanguage: Boolean = false,
    stableYearCardLayout: Boolean = false,
    modifier: Modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp)
) {
    var focused by remember { mutableStateOf(false) }
    val tileBringIntoView = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    val tileFocusScope = rememberCoroutineScope()
    Column(
        modifier.focusRequester(focusRequester)
            .bringIntoViewRequester(tileBringIntoView)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) false
                else when (event.key) {
                    Key.DirectionUp -> upFocusRequester?.let { runCatching { it.requestFocus(); true }.getOrDefault(false) } ?: false
                    Key.DirectionDown -> downFocusRequester?.let { runCatching { it.requestFocus(); true }.getOrDefault(false) } ?: false
                    else -> false
                }
            }
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) {
                    onFocused()
                    tileFocusScope.launch { tileBringIntoView.bringIntoView() }
                }
            }
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF17191C))
            .border(if (focused) 3.dp else 1.dp, if (focused) Color(0xFF7B8490) else Color.White.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
            .clickable(onClick = onOpen).focusable().padding(7.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        // Use the poster's natural 2:3 portrait frame on every search mode.
        // Fit keeps the full source artwork visible without cropping or stretching.
        val posterFrameModifier = if (stableYearCardLayout) {
            Modifier.fillMaxWidth().aspectRatio(0.84f)
        } else {
            Modifier.fillMaxWidth().aspectRatio(if (compactCastPoster || compactPopularityPoster) 0.78f else 2f / 3f)
        }
        Box(posterFrameModifier) {
            // Cast cards use a shallower frame on TV. Fit preserves every edge of the original poster;
            // the surrounding frame may letterbox rather than cropping artwork.
            PosterArtwork(movie, Modifier.fillMaxSize().clip(RoundedCornerShape(7.dp)), contentScale = ContentScale.Fit)
            // Poster badges mirror the quality tiers extracted from Einthusan Search HTML.
            // Do not let playback availability checks override the website's labels.
            val resolvedQualities = qualityBadgesForMovie(movie.qualityLabel, uhdAvailable, fourKAvailable, guestMode = LocalContext.current.getSharedPreferences("user_preferences", android.content.Context.MODE_PRIVATE).getBoolean("guest_mode", false))
            if (resolvedQualities.isNotEmpty()) {
                Column(
                    Modifier.align(Alignment.BottomEnd).padding(5.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    resolvedQualities.forEach { quality ->
                        QualityIndicator(label = quality, modifier = Modifier.height(19.dp))
                    }
                }
            }
        }
        Text(
            movie.title,
            modifier = Modifier.fillMaxWidth().height(26.dp),
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            lineHeight = 13.sp,
            overflow = TextOverflow.Ellipsis
        )
        val displayLanguage = movie.language.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
        if (ratingBesideLanguage) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 19.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "${movie.year.takeIf { it.isNotBlank() && it != "0" } ?: "Year unavailable"}  ·  $displayLanguage",
                    modifier = Modifier.weight(1f),
                    color = TextMuted,
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                movie.rating?.let {
                    Text(
                        "★ ${"%.1f".format(it)}",
                        modifier = Modifier.padding(start = 4.dp),
                        color = Color(0xFFFFC65C),
                        fontSize = 9.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        } else {
            Text(
                "${movie.year.takeIf { it.isNotBlank() && it != "0" } ?: "Year unavailable"}  ·  $displayLanguage",
                modifier = Modifier.fillMaxWidth().heightIn(min = 19.dp),
                color = TextMuted,
                fontSize = 10.sp,
                lineHeight = 14.sp,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
        // Keep a fixed badge slot so cards stay aligned when a title has no
        // dubbed/subtitle markers.
        Box(Modifier.fillMaxWidth().height(19.dp).clipToBounds(), contentAlignment = Alignment.CenterStart) {
            if (movie.isDubbed || movie.hasSubtitles) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (movie.isDubbed) {
                        Image(
                            painter = painterResource(R.drawable.badge_dubbed),
                            contentDescription = "Dubbed",
                            modifier = Modifier.width(36.dp).height(15.dp),
                            contentScale = ContentScale.Fit
                        )
                    }
                    if (movie.hasSubtitles) {
                        SubtitleBadge(Modifier.width(70.dp).height(11.dp))
                    }
                }
            }
        }
        // Keep the rating row when a rating exists, but avoid reserving a full
        // empty row beneath the Dubbed/CC badges on unrated alphabet results.
        if (!ratingBesideLanguage) {
            Box(Modifier.fillMaxWidth().height(if (movie.rating != null) 12.dp else 2.dp), contentAlignment = Alignment.CenterStart) {
                movie.rating?.let { Text("★ ${"%.1f".format(it)}", color = Color(0xFFFFC65C), fontSize = 10.sp) }
            }
        }
    }
}

@Composable
private fun EinthusanCastShelf(
    modifier: Modifier = Modifier,
    people: List<EinthusanBrowsePerson>,
    loading: Boolean,
    selectedPersonId: String?,
    focusRequesters: MutableMap<String, FocusRequester>,
    onPersonFocused: (EinthusanBrowsePerson) -> Unit,
    onSelect: (EinthusanBrowsePerson) -> Unit
) {
    Box(
        modifier = modifier.height(62.dp).clip(RoundedCornerShape(9.dp))
            .background(Color(0xFF202326), RoundedCornerShape(9.dp))
            .padding(horizontal = 5.dp, vertical = 2.dp)
            .focusGroup(),
        contentAlignment = Alignment.CenterStart
    ) {
        if (people.isEmpty()) {
            Text(
                if (loading) "Loading portraits…" else "Cast information is temporarily unavailable.",
                color = TextMuted, fontSize = 11.sp
            )
        } else {
            LazyRow(
                modifier = Modifier.fillMaxWidth().height(72.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                contentPadding = PaddingValues(horizontal = 3.dp, vertical = 2.dp)
            ) {
                items(people, key = { it.id }) { person ->
                    var focused by remember(person.id) { mutableStateOf(false) }
                    val selected = selectedPersonId == person.id
                    Column(
                        Modifier.width(78.dp).fillMaxHeight()
                            .focusRequester(focusRequesters.getOrPut(person.id) { FocusRequester() })
                            .onFocusChanged {
                                focused = it.isFocused
                                if (it.isFocused) onPersonFocused(person)
                            }
                            .clickable { onSelect(person) }.focusable(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        AsyncImage(
                            model = person.imageUrl,
                            contentDescription = person.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(40.dp)
                                .graphicsLayer { scaleX = if (focused) 1.06f else 1f; scaleY = if (focused) 1.06f else 1f }
                                .clip(CircleShape)
                                .border(
                                    if (focused || selected) 3.dp else 1.dp,
                                    when { focused -> Color.White; selected -> Color(0xFFFF5962); else -> Color(0xFF3B82F6) },
                                    CircleShape
                                )
                        )
                        Text(
                            person.name, color = if (selected) Color(0xFFFF8A9A) else Color.White, fontSize = 9.sp, fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                            modifier = Modifier.fillMaxWidth(), maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            overflow = TextOverflow.Ellipsis, lineHeight = 9.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DirectorDiscoveryShelf(
    modifier: Modifier = Modifier,
    people: List<EinthusanBrowsePerson>,
    loading: Boolean,
    selectedName: String,
    focusRequesters: MutableMap<String, FocusRequester>,
    onSelect: (EinthusanBrowsePerson) -> Unit
) {
    Box(
        modifier.height(62.dp).clip(RoundedCornerShape(9.dp))
            .background(Color(0xFF202326), RoundedCornerShape(9.dp))
            .padding(horizontal = 5.dp, vertical = 2.dp).focusGroup(),
        contentAlignment = Alignment.CenterStart
    ) {
        if (people.isEmpty()) {
            Text(if (loading) "Loading directors…" else "Director list is temporarily unavailable.", color = TextMuted, fontSize = 11.sp)
        } else {
            LazyRow(
                modifier = Modifier.fillMaxWidth().height(72.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                contentPadding = PaddingValues(horizontal = 3.dp, vertical = 2.dp)
            ) {
                items(people, key = { it.id }) { person ->
                    var focused by remember(person.id) { mutableStateOf(false) }
                    val selected = selectedName.equals(person.name, ignoreCase = true)
                    Column(
                        Modifier.width(66.dp).fillMaxHeight()
                            .focusRequester(focusRequesters.getOrPut(person.id) { FocusRequester() })
                            .onFocusChanged { focused = it.isFocused }
                            .clickable { onSelect(person) }.focusable(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        AsyncImage(
                            model = person.imageUrl,
                            contentDescription = person.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(40.dp)
                                .graphicsLayer { scaleX = if (focused) 1.06f else 1f; scaleY = if (focused) 1.06f else 1f }
                                .clip(CircleShape)
                                .border(
                                    width = if (focused || selected) 3.dp else 1.dp,
                                    color = when { focused -> Color.White; selected -> Color(0xFFE50914); else -> Color(0xFF3B82F6) },
                                    shape = CircleShape
                                )
                        )
                        Text(
                            person.name, color = if (selected) Color(0xFFFF8A9A) else Color.White,
                            fontSize = 8.sp, fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                            modifier = Modifier.fillMaxWidth(), maxLines = 2,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            overflow = TextOverflow.Ellipsis, lineHeight = 9.sp
                        )
                    }
                }
            }
        }
    }
}


@Composable
private fun ComposerDiscoveryShelf(
    modifier: Modifier = Modifier,
    people: List<EinthusanBrowsePerson>,
    loading: Boolean,
    selectedName: String,
    focusRequesters: MutableMap<String, FocusRequester>,
    onSelect: (EinthusanBrowsePerson) -> Unit
) {
    Box(
        modifier.height(62.dp).clip(RoundedCornerShape(9.dp))
            .background(Color(0xFF202326), RoundedCornerShape(9.dp))
            .padding(horizontal = 5.dp, vertical = 2.dp).focusGroup(),
        contentAlignment = Alignment.CenterStart
    ) {
        if (people.isEmpty()) {
            Text(if (loading) "Loading composers…" else "Composer list is temporarily unavailable.", color = TextMuted, fontSize = 11.sp)
        } else {
            LazyRow(
                modifier = Modifier.fillMaxWidth().height(72.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                contentPadding = PaddingValues(horizontal = 3.dp, vertical = 2.dp)
            ) {
                items(people, key = { it.id }) { person ->
                    var focused by remember(person.id) { mutableStateOf(false) }
                    val selected = selectedName.equals(person.name, ignoreCase = true)
                    Column(
                        Modifier.width(66.dp).fillMaxHeight()
                            .focusRequester(focusRequesters.getOrPut(person.id) { FocusRequester() })
                            .onFocusChanged { focused = it.isFocused }
                            .clickable { onSelect(person) }.focusable(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        AsyncImage(
                            model = person.imageUrl,
                            contentDescription = person.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(40.dp)
                                .graphicsLayer { scaleX = if (focused) 1.06f else 1f; scaleY = if (focused) 1.06f else 1f }
                                .clip(CircleShape)
                                .border(
                                    width = if (focused || selected) 3.dp else 1.dp,
                                    color = when { focused -> Color.White; selected -> Color(0xFFE50914); else -> Color(0xFF3B82F6) },
                                    shape = CircleShape
                                )
                        )
                        Text(
                            person.name, color = if (selected) Color(0xFFFF8A9A) else Color.White,
                            fontSize = 8.sp, fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                            modifier = Modifier.fillMaxWidth(), maxLines = 2,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            overflow = TextOverflow.Ellipsis, lineHeight = 9.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscoveryPeopleShelf(
    title: String,
    people: List<DiscoveryPerson>,
    loading: Boolean,
    onSelect: (String) -> Unit
) {
    Column(
        Modifier.fillMaxWidth().background(Color(0xFF101214), RoundedCornerShape(12.dp))
            .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(12.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(title, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
        if (people.isEmpty()) {
            Text(if (loading) "Loading portraits…" else "People discovery is temporarily unavailable.", color = TextMuted, fontSize = 12.sp)
        } else {
            LazyRow(
                modifier = Modifier.fillMaxWidth().height(126.dp).focusGroup(),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
            ) {
                items(people, key = { it.id }) { person ->
                    var focused by remember(person.id) { mutableStateOf(false) }
                    Column(
                        Modifier.width(82.dp).fillMaxHeight().onFocusChanged { focused = it.isFocused }
                            .clickable { onSelect(person.name) }.focusable(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        AsyncImage(
                            model = person.profileUrl, contentDescription = person.name, contentScale = ContentScale.Crop,
                            modifier = Modifier.size(66.dp).graphicsLayer {
                                scaleX = if (focused) 1.08f else 1f
                                scaleY = if (focused) 1.08f else 1f
                            }.clip(RoundedCornerShape(50)).border(
                                if (focused) 3.dp else 1.dp,
                                if (focused) Color(0xFF55B9FF) else Color.White.copy(alpha = 0.12f),
                                RoundedCornerShape(50)
                            )
                        )
                        Text(person.name, color = Color.White, fontSize = 9.sp, maxLines = 2,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
            }
        }
    }
}


@Composable
private fun SearchField(label: String, value: String, onValue: (String) -> Unit, modifier: Modifier = Modifier, focusRequester: FocusRequester? = null, downEntryFocus: FocusRequester? = null) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.015f else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
        label = "searchFieldFocusScale"
    )
    OutlinedTextField(
        value = value,
        onValueChange = onValue,
        label = { Text(label, color = if (focused) Color.White else TextMuted, fontSize = 12.sp) },
        singleLine = true,
        modifier = modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .onFocusChanged {
                focused = it.isFocused
            },
        shape = RoundedCornerShape(11.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Color(0xFFFF5962),
            unfocusedBorderColor = Color.White.copy(alpha = 0.18f),
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            cursorColor = Color(0xFFFF5962),
            focusedContainerColor = Color(0xFF202020),
            unfocusedContainerColor = Color(0xFF202020)
        )
    )
}
@Composable
private fun PageHeading(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text(subtitle, color = TextMuted, fontSize = 13.sp)
    }
}

@Composable
private fun FilterChips(options: List<String>, selected: String, upEntryFocus: FocusRequester? = null, downEntryFocus: FocusRequester? = null, firstChipFocusRequester: FocusRequester? = null, onUpPressed: (() -> Unit)? = null, onSelect: (String) -> Unit) {
    LazyRow(modifier = Modifier.focusGroup().onPreviewKeyEvent { event ->
        if (event.type != KeyEventType.KeyDown) {
            false
        } else {
            when (event.key) {
                Key.DirectionUp -> {
                    if (onUpPressed != null) {
                        onUpPressed()
                        true
                    } else {
                        upEntryFocus?.let { requester ->
                            runCatching { requester.requestFocus(); true }.getOrDefault(false)
                        } ?: false
                    }
                }
                Key.DirectionDown -> {
                    downEntryFocus?.let { requester ->
                        // The destination may be in a lazy/off-screen section. If it is not
                        // attached yet, leave focus unchanged rather than throwing.
                        runCatching { requester.requestFocus(); true }.getOrDefault(false)
                    } ?: false
                }
                else -> false
            }
        }
    }, horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 3.dp)) {
        itemsIndexed(options) { index, option ->
            val requester = if (index == 0) firstChipFocusRequester else null
            ChoiceChip(option, selected == option, onClick = { onSelect(option) }, focusRequester = requester)
        }
    }
}

@Composable
private fun YearFilterRow(
    options: List<String>,
    selected: String,
    upEntryFocus: FocusRequester? = null,
    downEntryFocus: FocusRequester? = null,
    firstChipFocusRequester: FocusRequester? = null,
    onSelect: (String) -> Unit
) {
    val selectedIndex = options.indexOf(selected).coerceAtLeast(0)
    val filterListState = rememberLazyListState()
    // Keep the filter strip anchored while a year/decade is selected. Only reposition
    // when Einthusan supplies a different option set, not on every selection.
    LaunchedEffect(options) {
        if (options.isNotEmpty()) filterListState.scrollToItem(selectedIndex.coerceAtMost(options.lastIndex))
    }
    LazyRow(
        state = filterListState,
        modifier = Modifier.focusGroup().onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) {
                false
            } else {
                when (event.key) {
                    Key.DirectionUp -> upEntryFocus?.let { requester ->
                        runCatching { requester.requestFocus(); true }.getOrDefault(false)
                    } ?: false
                    Key.DirectionDown -> downEntryFocus?.let { requester ->
                        runCatching { requester.requestFocus(); true }.getOrDefault(false)
                    } ?: false
                    else -> false
                }
            }
        },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        contentPadding = PaddingValues(vertical = 3.dp)
    ) {
        itemsIndexed(options) { index, option ->
            var focused by remember(option) { mutableStateOf(false) }
            Box(
                Modifier.widthIn(min = 48.dp).height(34.dp).clip(RoundedCornerShape(5.dp))
                    .background(if (selected == option) Color(0xFFE50914) else Color(0xFF171B22))
                    .border(
                        if (focused) 3.dp else 1.dp,
                        if (focused) Color(0xFF7B8490)
                        else if (selected == option) Color(0xFFE50914)
                        else Color(0xFF3B82F6),
                        RoundedCornerShape(5.dp)
                    )
                    .then(if (option == selected && firstChipFocusRequester != null) Modifier.focusRequester(firstChipFocusRequester) else Modifier)
                    .onFocusChanged { focused = it.isFocused }
                    .clickable { onSelect(option) }
                    .focusable()
                    .padding(horizontal = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(option, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            }
        }
    }
}

@Composable
private fun MovieShelf(movies: List<CatalogMovie>, favourites: Set<String>, shelfId: String, focusRequesters: MutableMap<String, FocusRequester>, shelfStates: MutableMap<String, LazyListState>, restoreFocusKey: String?, onSelect: (CatalogMovie, String) -> Unit, onToggleSaved: (String) -> Unit, onRemoveFromContinue: ((String) -> Unit)? = null, upEntryFocus: FocusRequester? = null, downEntryFocus: FocusRequester? = null, firstItemFocusRequester: FocusRequester? = null, progressByMovie: Map<String, Float> = emptyMap(), playbackQualityByMovie: Map<String, String> = emptyMap(), onUpPressed: (() -> Unit)? = null, onDownPressed: (() -> Unit)? = null, onMovieFocused: (CatalogMovie) -> Unit = {}, uhdAvailability: Map<String, Boolean> = emptyMap(), fourKAvailability: Map<String, Boolean> = emptyMap(), isLoading: Boolean = false, reserveEmptyHeight: Boolean = false) {
    if (movies.isEmpty()) {
        if (reserveEmptyHeight) {
            Box(
                Modifier.fillMaxWidth().height(222.dp)
                    .background(Color(0xFF101010), RoundedCornerShape(12.dp))
                    .then(firstItemFocusRequester?.let { Modifier.focusRequester(it) } ?: Modifier)
                    .onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown) {
                            when (event.key) {
                                Key.DirectionUp -> upEntryFocus?.let { runCatching { it.requestFocus(); true }.getOrDefault(false) } ?: false
                                Key.DirectionDown -> downEntryFocus?.let { runCatching { it.requestFocus(); true }.getOrDefault(false) } ?: false
                                else -> false
                            }
                        } else false
                    }
                    .focusable(),
                contentAlignment = Alignment.CenterStart
            ) {
                Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        if (isLoading) "Loading Recently Added…" else "No catalogue titles yet",
                        color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (isLoading) "Fetching the latest films from Einthusan." else "The real Einthusan catalogue will appear here once connected.",
                        color = TextMuted, fontSize = 12.sp
                    )
                }
            }
        } else EmptyState("No catalogue titles yet", "The real Einthusan catalogue will appear here once connected.")
    }
    else {
        val listState = remember(shelfId) { shelfStates.getOrPut(shelfId) { LazyListState() } }
        LaunchedEffect(restoreFocusKey, movies, shelfId) {
            if (restoreFocusKey?.startsWith(shelfId + "|") == true) {
                val targetIndex = movies.indexOfFirst { shelfId + "|" + it.id == restoreFocusKey }
                if (targetIndex >= 0) {
                    listState.scrollToItem(targetIndex)
                    delay(100)
                    focusRequesters[restoreFocusKey]?.let { runCatching { it.requestFocus() } }
                }
            }
        }
        LazyRow(
            state = listState,
            modifier = Modifier.fillMaxWidth().height(222.dp)
                .clipToBounds()
                .background(Color(0xFF101010), RoundedCornerShape(12.dp))
                .focusGroup()
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown) {
                        when (event.key) {
                            Key.DirectionUp -> {
                                if (onUpPressed != null) {
                                    onUpPressed()
                                    true
                                } else {
                                    upEntryFocus?.let { requester ->
                                        runCatching { requester.requestFocus(); true }.getOrDefault(false)
                                    } ?: false
                                }
                            }
                            Key.DirectionDown -> {
                                if (onDownPressed != null) {
                                    onDownPressed()
                                    true
                                } else {
                                    downEntryFocus?.let { requester ->
                                        // A destination in a vertically lazy/off-screen section may not
                                        // be attached yet. Let Compose perform its normal focus search
                                        // instead of crashing on an uninitialised FocusRequester.
                                        runCatching { requester.requestFocus(); true }.getOrDefault(false)
                                    } ?: false
                                }
                            }
                            else -> false
                        }
                    } else false
                },
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
        ) {
            itemsIndexed(movies, key = { _, movie -> movie.id }) { index, movie ->
                val focusKey = shelfId + "|" + movie.id
                val requester = remember(focusKey) {
                    focusRequesters.getOrPut(focusKey) {
                        if (index == 0 && firstItemFocusRequester != null) firstItemFocusRequester else FocusRequester()
                    }
                }
                MovieCard(movie, requester, { onSelect(movie, focusKey) }, progressByMovie[movie.id], onFocused = { onMovieFocused(movie) }, uhdAvailable = uhdAvailability["${movie.einthusanId ?: movie.id}|${movie.language.lowercase()}"], fourKAvailable = fourKAvailability["${movie.einthusanId ?: movie.id}|${movie.language.lowercase()}"], qualityLabel = movie.qualityLabel, playbackQuality = playbackQualityByMovie[movie.id], onRemoveFromContinue = onRemoveFromContinue?.let { remove -> { remove(movie.id) } })
            }
        }
    }
}

@Composable
private fun MovieCard(movie: CatalogMovie, focusRequester: FocusRequester, onSelect: () -> Unit, progress: Float? = null, onFocused: () -> Unit = {}, uhdAvailable: Boolean? = null, fourKAvailable: Boolean? = null, qualityLabel: String? = null, playbackQuality: String? = null, onRemoveFromContinue: (() -> Unit)? = null) {
    var focused by remember { mutableStateOf(false) }
    Box(
        Modifier.width(138.dp).height(204.dp)
            // Keep the card's measured and visual bounds steady while focus moves.
            // A scale transform made the whole shelf appear to bob vertically.
            .graphicsLayer {
                shadowElevation = if (focused) 14f else 0f
            }
            .focusRequester(focusRequester)
            .focusGroup()
            .clip(RoundedCornerShape(11.dp))
            .border(
                if (focused) 3.dp else 1.dp,
                if (focused) Color(0xFF7B8490) else Color.White.copy(alpha = 0.18f),
                RoundedCornerShape(11.dp)
            )
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .clickable(onClick = onSelect)
    ) {
        PosterArtwork(movie, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        if (movie.isDubbed || movie.hasSubtitles) {
            Row(
                Modifier.align(Alignment.TopStart).padding(6.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 5.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (movie.isDubbed) {
                    Image(
                        painter = painterResource(R.drawable.badge_dubbed),
                        contentDescription = "Dubbed",
                        modifier = Modifier.width(34.dp).height(13.dp),
                        contentScale = ContentScale.Fit
                    )
                }
                if (movie.hasSubtitles) {
                    SubtitleBadge(Modifier.width(60.dp))
                }
            }
        }
        if (onRemoveFromContinue != null) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(6.dp).size(28.dp)
                    .clip(CircleShape).background(Color(0xFF30343A))
                    .border(1.dp, Color(0xFF9AA3AD), CircleShape)
                    .clickable(onClick = onRemoveFromContinue)
                    .focusable(),
                contentAlignment = Alignment.Center
            ) {
                Text("×", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
        }
        Box(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().height(82.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.94f))))
        )
        Column(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 9.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                movie.title,
                Modifier.fillMaxWidth().height(26.dp),
                color = Color.White,
                fontSize = 11.sp,
                lineHeight = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
            Text(
                listOf(movie.language.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }, movie.year).filter { it.isNotBlank() && it != "—" }.joinToString("  •  "),
                color = Color.White.copy(alpha = 0.78f), fontSize = 9.sp, maxLines = 1
            )
        }
        if (progress != null) {
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(5.dp).background(Color.Black.copy(alpha = 0.75f))) {
                Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).fillMaxHeight().background(Color(0xFFE50914)))
            }
        }
        Column(
            Modifier.align(Alignment.BottomEnd).padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalAlignment = Alignment.End
        ) {
            // Show every quality tier known for this title, highest first.
            // Einthusan's true 4K selector is a distinct tier above UHD.
            // Home poster badges must mirror Search Results HTML exactly.
            // Playback probes can report unrelated/extra renditions; they must not
            // add or remove the quality markers shown on catalogue posters.
            val availableQualities = if (playbackQuality != null) {
                listOf(
                    when (playbackQuality) {
                        "FOUR_K" -> "4K_ICON"
                        "UHD" -> "UHD"
                        "HD" -> "HD"
                        "SD" -> "SD"
                        else -> playbackQuality
                    }
                )
            } else {
                qualityBadgesForMovie(
                    qualityLabel, uhdAvailable, fourKAvailable,
                    guestMode = LocalContext.current.getSharedPreferences("user_preferences", android.content.Context.MODE_PRIVATE).getBoolean("guest_mode", false)
                )
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(3.dp),
                horizontalAlignment = Alignment.End
            ) {
                availableQualities.forEach { quality ->
                    QualityIndicator(label = quality, modifier = Modifier.height(19.dp))
                }
            }
        }
    }
}

private fun mergeQualityLabels(existing: String?, discovered: String?): String? {
    val labels = (existing.orEmpty().split(",", " ", "|", ";") + discovered.orEmpty().split(",", " ", "|", ";"))
        .mapNotNull { raw ->
            when (raw.trim().uppercase()) {
                "ULTRAHD", "ULTRA_HD" -> "UHD"
                "TRUE4K", "4K_ICON" -> "4K"
                "SD", "HD", "UHD", "4K" -> raw.trim().uppercase()
                else -> null
            }
        }.distinct()
    return labels.joinToString(",").takeIf { it.isNotBlank() }
}

private fun reconcileDiscoveredQualityLabels(existing: String?, fourKAvailable: Boolean): String? {
    val labels = existing.orEmpty().split(",", " ", "|", ";")
        .mapNotNull { raw ->
            when (raw.trim().uppercase()) {
                "ULTRAHD", "ULTRA_HD" -> "UHD"
                "TRUE4K", "4K_ICON" -> "4K"
                "SD", "HD", "UHD", "4K" -> raw.trim().uppercase()
                else -> null
            }
        }.filterNot { it == "4K" || it == "UHD" }
        .toMutableList()
    if (fourKAvailable) labels.add("4K")
    return labels.distinct().joinToString(",").takeIf { it.isNotBlank() }
}

private fun websiteQualityLabels(
    qualityLabel: String?,
    uhdAvailable: Boolean? = null,
    fourKAvailable: Boolean? = null
): List<String> {
    // The parameters remain for source compatibility with existing callers, but
    // playback probes/caches are deliberately ignored. Only source badge metadata
    // can establish a quality tier.
    val source = qualityLabel.orEmpty().uppercase()
        .split(",", " ", "|", ";")
        .mapNotNull { raw ->
            when (raw.trim()) {
                "ULTRAHD", "ULTRA_HD" -> "UHD"
                "TRUE4K", "4K_ICON" -> "4K"
                "SD", "HD", "UHD", "4K" -> raw.trim()
                else -> null
            }
        }.toSet()

    // Valid source combinations are SD, HD, HD+UHD, and HD+4K.
    // SD is mutually exclusive with every other tier; UHD and 4K are alternatives.
    return when {
        "SD" in source -> listOf("SD")
        "HD" in source && "4K" in source -> listOf("4K_ICON", "HD")
        "HD" in source && "UHD" in source -> listOf("UHD", "HD")
        "HD" in source -> listOf("HD")
        else -> emptyList()
    }
}

private fun qualityBadgesForMovie(
    qualityLabel: String?,
    uhdAvailable: Boolean?,
    fourKAvailable: Boolean?,
    guestMode: Boolean = false
): List<String> = websiteQualityLabels(qualityLabel, uhdAvailable, fourKAvailable)
    .filterNot { guestMode && it in setOf("UHD", "4K_ICON", "4K") }
@Composable
private fun PosterArtwork(
    movie: CatalogMovie,
    modifier: Modifier = Modifier,
    imageAlignment: Alignment = Alignment.Center,
    contentScale: ContentScale = ContentScale.Crop,
    backgroundColor: Color? = SurfaceRaised
) {
    var posterFailed by remember(movie.posterUrl) { mutableStateOf(false) }
    if (!movie.posterUrl.isNullOrBlank() && !posterFailed) {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current).data(movie.posterUrl).crossfade(true).build(),
            contentDescription = movie.title,
            contentScale = contentScale,
            alignment = imageAlignment,
            modifier = modifier.then(
                if (backgroundColor != null) Modifier.background(backgroundColor, RoundedCornerShape(10.dp))
                else Modifier
            ),
            onError = { posterFailed = true }
        )
    } else {
        FallbackPosterArtwork(movie, modifier)
    }
}

@Composable
private fun FallbackPosterArtwork(movie: CatalogMovie, modifier: Modifier = Modifier) {
    val colors = when (movie.genre.lowercase()) {
        "thriller" -> listOf(Color(0xFF25152F), Color(0xFF8C315A))
        "family" -> listOf(Color(0xFF174B4B), Color(0xFF96633D))
        "adventure" -> listOf(Color(0xFF173D60), Color(0xFF398B83))
        else -> listOf(Color(0xFF55234F), Color(0xFFB45A73))
    }
    Box(modifier.background(Brush.linearGradient(colors), RoundedCornerShape(10.dp)).padding(10.dp)) {
        Text(movie.language.uppercase(), Modifier.align(Alignment.TopStart), color = Color.White.copy(alpha = 0.75f), fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        Text(movie.title.uppercase(), Modifier.align(Alignment.Center), color = Color.White, fontSize = 17.sp, lineHeight = 19.sp, fontWeight = FontWeight.Black)
        Text("${movie.genre.uppercase()}  •  ${movie.year}", Modifier.align(Alignment.BottomStart), color = Color.White.copy(alpha = 0.8f), fontSize = 8.sp)
    }
}


@Composable
private fun QualityIndicator(
    label: String,
    modifier: Modifier = Modifier
) {
    QualityBadge(label = label, modifier = modifier)
}

@Composable
private fun QualityBadge(
    label: String,
    modifier: Modifier = Modifier
) {
    // Keep true 4K distinct from UHD while using the supplied transparent artwork.
    val normalized = label.uppercase()
    val badgeRes: Int = when (normalized) {
        "4K", "4K_ICON" -> R.drawable.quality_4k_artwork
        "UHD" -> R.drawable.quality_uhd_artwork
        "HD" -> R.drawable.quality_hd_artwork
        "SD" -> R.drawable.quality_sd_artwork
        else -> R.drawable.quality_hd_artwork
    }
    val aspectRatio: Float = when (normalized) {
        "4K", "4K_ICON" -> 2100f / 1100f
        "UHD" -> 2080f / 1080f
        "HD", "SD" -> 1560f / 1080f
        else -> 1560f / 1080f
    }
    Image(
        painter = painterResource(id = badgeRes),
        contentDescription = if (normalized == "4K_ICON") "4K" else normalized,
        contentScale = ContentScale.Fit,
        modifier = modifier.aspectRatio(aspectRatio)
    )
}

@Composable
private fun QualityBadge(
    isUhd: Boolean,
    modifier: Modifier = Modifier,
    large: Boolean = false,
    contentDescription: String = if (isUhd) "UHD" else "HD",
    qualityLabel: String? = null
) {
    val badgeText = qualityLabel?.uppercase()?.takeIf { it in setOf("SD", "HD", "UHD", "4K") }
        ?: if (isUhd) "UHD" else "HD"
    val badgeRes: Int = when (badgeText) {
        "4K" -> R.drawable.quality_4k_artwork
        "UHD" -> R.drawable.quality_uhd_artwork
        "SD" -> R.drawable.quality_sd_artwork
        else -> R.drawable.quality_hd_artwork
    }
    val aspectRatio: Float = when (badgeText) {
        "4K" -> 2100f / 1100f
        "UHD" -> 2080f / 1080f
        "SD", "HD" -> 1560f / 1080f
        else -> 1560f / 1080f
    }
    Image(
        painter = painterResource(id = badgeRes),
        contentDescription = contentDescription,
        contentScale = ContentScale.Fit,
        modifier = modifier.aspectRatio(aspectRatio)
    )
}

@Composable
private fun QualityPlayButton(
    label: String,
    isUhd: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
    qualityLabel: String? = null,
    focusRequester: FocusRequester? = null,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    Button(
        onClick = onClick,
        modifier = modifier.height(44.dp)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .border(if (focused) 2.dp else 1.dp, if (focused) Color.White else Color.White.copy(alpha = 0.12f), RoundedCornerShape(9.dp))
            .onFocusChanged {
                focused = it.isFocused
            },
        colors = ButtonDefaults.buttonColors(
            containerColor = if (focused) Color(0xFF454545) else Color(0xFF242424),
            contentColor = Color.White
        ),
        shape = RoundedCornerShape(9.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QualityBadge(isUhd = isUhd, modifier = Modifier.height(24.dp), large = false,
                contentDescription = contentDescription, qualityLabel = qualityLabel)
            Text("▶  $label", fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
private fun MovieDetails(
    movie: CatalogMovie, saved: Boolean, guestMode: Boolean, accountRepository: EinthusanAccountRepository,
    onLookupArtwork: suspend (CatalogMovie) -> Pair<String?, String?>?,
    onLookupPlayerLabArtwork: suspend (CatalogMovie) -> Pair<String?, String?>?,
    onPlayerLabArtworkResolved: (String, Pair<String?, String?>) -> Unit,
    onLookupMarkers: suspend (CatalogMovie) -> tv.einthusan.app.catalog.Movie?,
    onMarkersResolved: (tv.einthusan.app.catalog.Movie) -> Unit,
    onLookupYear: suspend (CatalogMovie) -> String?,
    onLookupTrailer: suspend (CatalogMovie) -> String?,
    cachedUhdAvailability: Boolean?, onUhdAvailability: (Boolean) -> Unit,
    cachedFourKAvailability: Boolean?, onFourKAvailability: (Boolean) -> Unit,
    quality: PlaybackRequest.Quality, onQualityChange: (PlaybackRequest.Quality) -> Unit,
    onBack: () -> Unit, onPlay: () -> Unit,
    onToggleSaved: () -> Unit, backFocus: FocusRequester, playFocus: FocusRequester, saveFocus: FocusRequester,
    upFocusRequester: FocusRequester
) {
    var artworkMovie by remember(movie.id) { mutableStateOf(movie) }
    var resolvedYear by remember(movie.id) { mutableStateOf(movie.year.takeIf { it.isNotBlank() && it != "—" }) }
    var websiteMarkers by remember(movie.id) { mutableStateOf<tv.einthusan.app.catalog.Movie?>(null) }
    var websiteMarkersLoaded by remember(movie.id) { mutableStateOf(false) }
    var backgroundFailed by remember(artworkMovie.backgroundUrl) { mutableStateOf(false) }
    var posterBackdropFailed by remember(artworkMovie.posterUrl) { mutableStateOf(false) }
    var uhdAvailable by remember(movie.id) { mutableStateOf<Boolean?>(cachedUhdAvailability) }
    var fourKAvailable by remember(movie.id) { mutableStateOf<Boolean?>(cachedFourKAvailability) }
    var hdAvailable by remember(movie.id) { mutableStateOf<Boolean?>(hasQuality(movie, "HD")) }
    // SD stays hidden until a resolver explicitly identifies an SD rendition.
    // Catalogue badges alone are not reliable evidence of a playable SD stream.
    var sdAvailable by remember(movie.id) { mutableStateOf<Boolean?>(false) }
    var alternativeQuality by remember(movie.id) {
        mutableStateOf(
            when {
                cachedUhdAvailability == true -> PlaybackRequest.Quality.UHD
                hasQuality(movie, "HD") -> PlaybackRequest.Quality.HD
                 else -> PlaybackRequest.Quality.AUTO
            }
        )
    }
    var trailerId by remember(movie.id) { mutableStateOf<String?>(null) }
    var trailerFailed by remember(movie.id) { mutableStateOf(false) }
    var trailerLoading by remember(movie.id) { mutableStateOf(false) }
    var trailerStarted by remember(movie.id) { mutableStateOf(false) }
    var trailerPrepared by remember(movie.id) { mutableStateOf(false) }
    var trailerEnded by remember(movie.id) { mutableStateOf(false) }
    var trailerExpanded by remember(movie.id) { mutableStateOf(false) }
    var trailerRestartToken by remember(movie.id) { mutableStateOf(0) }
    var trailerAutoExpandStartSecond by remember(movie.id) { mutableStateOf<Float?>(null) }
    var trailerAutoExpandDone by remember(movie.id) { mutableStateOf(false) }
    var restoreLargeTrailerFocus by remember(movie.id) { mutableStateOf(false) }
    val largeTrailerFocus = remember(movie.id) { FocusRequester() }
    val expandedTrailerFocus = remember(movie.id) { FocusRequester() }
    val deviceModel = android.os.Build.MODEL.trim().uppercase()
    val isFireTv4kMax = android.os.Build.MANUFACTURER.equals("Amazon", ignoreCase = true) &&
        deviceModel in setOf("AFTKA", "AFTKRT")

    // 4K Max renders the trailer behind no startup cover; other TV models
    // retain the readiness-gated cover until the embedded player is prepared.

    var yearLookupComplete by remember(movie.id) { mutableStateOf(false) }

    LaunchedEffect(movie.id) {
        if (resolvedYear == null) {
            resolvedYear = runCatching { onLookupYear(movie) }.getOrNull()
        }
        yearLookupComplete = true
    }

    // Resolve quality/dubbed/CC from Search Results HTML using title + year + language.
    // This deliberately does not depend on the feed's potentially different Einthusan ID.
    LaunchedEffect(movie.id, resolvedYear) {
        val identityYear = resolvedYear?.toIntOrNull() ?: movie.year.toIntOrNull()
        if (identityYear != null) {
            val identityMovie = movie.copy(year = identityYear.toString())
            websiteMarkers = runCatching { onLookupMarkers(identityMovie) }.getOrNull()
            websiteMarkers?.let(onMarkersResolved)
        }
        websiteMarkersLoaded = true
    }

    LaunchedEffect(movie.id) {
        trailerLoading = true
        val result = runCatching { onLookupTrailer(movie) }.getOrNull()
        if (!result.isNullOrBlank()) {
            trailerId = result
        } else {
            trailerLoading = false
        }
    }
    LaunchedEffect(trailerId) {
        val activeId = trailerId ?: return@LaunchedEffect
        delay(45_000L)
        if (trailerId == activeId && !trailerStarted) {
            trailerFailed = true
            trailerLoading = false
            trailerExpanded = false
        }
    }
    LaunchedEffect(trailerExpanded) {
        if (trailerExpanded) {
            // The embedded YouTube surface is deliberately non-focusable on TV.
            // Give the expanded panel a transparent Compose focus target for Back.
            delay(50L)
            runCatching { expandedTrailerFocus.requestFocus() }
        } else if (restoreLargeTrailerFocus) {
            delay(80L)
            // The replay button is hidden until natural completion, so Back from
            // expanded playback restores focus to the stream-quality action.
            runCatching { playFocus.requestFocus() }
            restoreLargeTrailerFocus = false
        }
    }

    // Movie Details always opens on the best available stream-quality action.
    // Return focus there when the trailer finishes or fails, because Play Trailer
    // is intentionally hidden throughout playback.
    LaunchedEffect(movie.id) {
        delay(160L)
        runCatching { playFocus.requestFocus() }
    }
    LaunchedEffect(trailerEnded, trailerFailed) {
        if (trailerEnded || trailerFailed) {
            delay(160L)
            runCatching { playFocus.requestFocus() }
        }
    }

    // Wait for the Einthusan watch-page year recovery before asking TMDB.
    // Without the year, a same-title film from another release can win the artwork match.
    LaunchedEffect(movie.id, resolvedYear, yearLookupComplete) {
        if (!yearLookupComplete) return@LaunchedEffect
        val artworkQuery = movie.copy(year = resolvedYear ?: movie.year)
        val artwork = runCatching { onLookupArtwork(artworkQuery) }.getOrNull()
        if (artwork != null && (artwork.first != null || artwork.second != null)) {
            artworkMovie = movie.copy(
                posterUrl = artwork.first ?: movie.posterUrl,
                backgroundUrl = artwork.second ?: movie.backgroundUrl
            )
        }
    }

    LaunchedEffect(movie.id, resolvedYear, yearLookupComplete) {
        if (!yearLookupComplete) return@LaunchedEffect
        val loadingArtwork = runCatching {
            onLookupPlayerLabArtwork(movie.copy(year = resolvedYear ?: movie.year))
        }.getOrNull()
        if (loadingArtwork != null && (loadingArtwork.first != null || loadingArtwork.second != null)) {
            onPlayerLabArtworkResolved(movie.id, loadingArtwork)
        }
    }

    // Quality choices are metadata-only: the audited catalogue badge is authoritative,
    // with the live Einthusan search-page badge used when it has resolved. Playback
    // resolution must never add, remove, upgrade or downgrade a displayed tier.
    LaunchedEffect(movie.id, websiteMarkers?.qualityLabel) {
        val authoritativeLabel = websiteMarkers?.qualityLabel ?: movie.qualityLabel
        val tiers = websiteQualityLabels(authoritativeLabel)
        val bestQuality = when {
            "4K_ICON" in tiers -> PlaybackRequest.Quality.FOUR_K
            "UHD" in tiers -> PlaybackRequest.Quality.UHD
            "HD" in tiers -> PlaybackRequest.Quality.HD
            "SD" in tiers -> PlaybackRequest.Quality.SD
            else -> PlaybackRequest.Quality.AUTO
        }
        fourKAvailable = "4K_ICON" in tiers
        uhdAvailable = "UHD" in tiers
        hdAvailable = "HD" in tiers
        sdAvailable = "SD" in tiers
        alternativeQuality = bestQuality
        onQualityChange(bestQuality)
    }

    // The synopsis reports its real wrapped line count from Text.onTextLayout.
    // Recalculate the details panel height from those measured lines, rather than
    // estimating from character count or truncating the synopsis to a fixed number.
    var synopsisLineCount by remember(movie.id) { mutableIntStateOf(1) }
    var detailsHeaderHeight by remember(movie.id) { mutableIntStateOf(180) }
    val density = LocalDensity.current
    val layoutDiagnosticContext = LocalContext.current
    fun recordDetailsBounds(region: String, coordinates: LayoutCoordinates) {
        val bounds = coordinates.boundsInRoot()
        val scale = density.density
        TrailerDiagnostics.recordLayout(
            layoutDiagnosticContext,
            "DETAILS_LAYOUT region=$region xDp=${(bounds.left / scale).toInt()} yDp=${(bounds.top / scale).toInt()} widthDp=${(bounds.width / scale).toInt()} heightDp=${(bounds.height / scale).toInt()} title=${movie.title.take(60)}"
        )
    }
    val detailContentHeight = (detailsHeaderHeight + 8 + synopsisLineCount * 20 + 6 + 44)
        .coerceAtLeast(405)

    val detailPanelShape = RoundedCornerShape(18.dp)
    BoxWithConstraints(
        Modifier.fillMaxWidth()
            .heightIn(min = (detailContentHeight + 52).dp)
            .onPreviewKeyEvent { event ->
                when {
                    event.type == KeyEventType.KeyDown &&
                        event.key == androidx.compose.ui.input.key.Key.Back && trailerExpanded -> {
                        restoreLargeTrailerFocus = true
                        trailerExpanded = false
                        true
                    }
                    event.type == KeyEventType.KeyDown && event.key == Key.DirectionUp -> {
                        runCatching { upFocusRequester.requestFocus(); true }.getOrDefault(false)
                    }
                    else -> false
                }
            }
            // Keep clipping off the panel container: the embedded YouTube
            // AndroidView must remain outside ancestor clip layers on Fire TV.
            // Clip only the decorative backdrop layers below.
            .background(if (trailerExpanded) Color.Black else SurfaceDark, detailPanelShape)
            .border(1.dp, Color.White.copy(alpha = 0.08f), detailPanelShape)
    ) {
        // Keep the cinematic artwork and gradient in compact details mode only.
        // Expanded playback uses a clean black panel behind the video.
        val backdropUrl = if (!trailerExpanded) {
            artworkMovie.backgroundUrl?.takeIf { it.isNotBlank() && !backgroundFailed }
                ?: artworkMovie.posterUrl?.takeIf { it.isNotBlank() && !posterBackdropFailed }
        } else null
        if (backdropUrl != null) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(backdropUrl)
                    .diskCachePolicy(coil.request.CachePolicy.ENABLED)
                    .memoryCachePolicy(coil.request.CachePolicy.ENABLED)
                    .crossfade(true)
                    .build(),
                contentDescription = movie.title + " backdrop",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth()
                    .height((detailContentHeight + 52).dp)
                    .clip(detailPanelShape),
                onError = {
                    if (backdropUrl == artworkMovie.backgroundUrl) {
                        backgroundFailed = true
                    } else {
                        posterBackdropFailed = true
                    }
                }
            )
            Box(
                Modifier.fillMaxWidth().height((detailContentHeight + 52).dp)
                    .clip(detailPanelShape)
                    .background(
                        Brush.horizontalGradient(
                            0f to Color(0xFF101010).copy(alpha = 0.93f),
                            0.48f to Color(0xFF101010).copy(alpha = 0.78f),
                            1f to Color(0xFF101010).copy(alpha = 0.38f)
                        )
                    )
            )
        }
        if (!trailerExpanded) {
        Row(
            Modifier.fillMaxWidth().padding(26.dp),
            horizontalArrangement = Arrangement.spacedBy(30.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PosterArtwork(
                artworkMovie,
                Modifier.width(270.dp).height(detailContentHeight.dp)
                    .clip(RoundedCornerShape(14.dp)),
                contentScale = ContentScale.Fit,
                backgroundColor = null
            )
            Column(Modifier.weight(1f).height(detailContentHeight.dp), verticalArrangement = Arrangement.Top) {
                // Audit metadata is the initial authority; once the live Einthusan
                // badge resolves it becomes the current authority for this details view.
                val effectiveQualityLabel = websiteMarkers?.qualityLabel ?: movie.qualityLabel
                val effectiveDubbed = websiteMarkers?.isDubbed ?: movie.isDubbed
                val effectiveSubtitles = websiteMarkers?.hasSubtitles ?: movie.hasSubtitles
                val catalogueQualities = websiteQualityLabels(effectiveQualityLabel)
                // Keep the synopsis in its own flexible area above the fixed controls.
                // Longer synopses give the text area more room by reducing the trailer band.
                // Give the trailer a proper cinematic 16:9 frame with more height.
                // The frame itself is sized from the available slot, so its outline
                // always follows the video rather than enclosing spare letterbox space.
                val trailerBandHeight = 180.dp
                Row(
                    Modifier.fillMaxWidth().heightIn(min = trailerBandHeight)
                        .onGloballyPositioned { recordDetailsBounds("header-row", it) },
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        Modifier.weight(0.92f)
                            .heightIn(min = trailerBandHeight)
                            .onGloballyPositioned { coordinates ->
                                recordDetailsBounds("title-column", coordinates)
                                val measuredHeight = with(density) { coordinates.size.height.toDp().value.toInt() }
                                if (measuredHeight > 0 && detailsHeaderHeight != measuredHeight) {
                                    detailsHeaderHeight = measuredHeight
                                }
                            },
                        verticalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Text("MOVIE DETAILS", color = Color(0xFFFF6972), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                        Text(
                            movie.title,
                            color = Color.White,
                            fontSize = 23.sp,
                            lineHeight = 27.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = if (trailerId != null && !trailerEnded && !trailerFailed) 4 else 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth()
                                .onGloballyPositioned { recordDetailsBounds("title-text", it) }
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(movie.language.uppercase(), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Text("•", color = TextMuted)
                            Text(resolvedYear ?: "Year unavailable", color = TextMuted, fontSize = 12.sp)
                        }
                        // Einthusan Search-result HTML is the single source of truth
                        // for displayed quality tiers. Do not let playback probes override it.
                        val detailQualities = catalogueQualities
                            .filterNot { guestMode && it in setOf("UHD", "4K_ICON", "4K") }
                            .map { if (it == "4K_ICON") "4K" else it }
                        if (detailQualities.isNotEmpty()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                                detailQualities.forEach { tier ->
                                    QualityIndicator(label = tier, modifier = Modifier.height(19.dp))
                                }
                            }
                        }
                        // Keep accessibility/language badges directly beneath the
                        // stream-quality row on the details page, matching movie cards.
                        if (effectiveDubbed || effectiveSubtitles) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                if (effectiveDubbed) {
                                    Image(
                                        painter = painterResource(R.drawable.badge_dubbed),
                                        contentDescription = "Dubbed",
                                        modifier = Modifier.width(38.dp).height(15.dp),
                                        contentScale = ContentScale.Fit
                                    )
                                }
                                if (effectiveSubtitles) {
                                    SubtitleBadge(Modifier.height(15.dp))
                                }
                            }
                        }
                    }
                    // The single player view is hosted at the details-panel level
                    // so expanding it never recreates the underlying AndroidView.
                    if (trailerId == null || trailerEnded || trailerFailed) {
                        // Reuse the trailer's right-hand space for credits whenever no
                        // trailer is available, rather than leaving that half of the row empty.
                        Column(
                            Modifier.weight(1.25f).height(trailerBandHeight),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.Start
                        ) {
                            if (movie.cast.isNotEmpty() || movie.leadActor.isNotBlank()) {
                                Text(
                                    "CAST",
                                    color = TextMuted,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.3.sp
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    (movie.cast.ifEmpty { listOf(movie.leadActor) }).take(4).joinToString("  •  "),
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (movie.director.isNotBlank()) {
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    "DIRECTOR",
                                    color = TextMuted,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.3.sp
                                )
                                Spacer(Modifier.height(5.dp))
                                Text(
                                    movie.director,
                                    color = Color(0xFFD0CBD3),
                                    fontSize = 12.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    } else {
                        // Reserve the trailer's right-hand column while its player is
                        // overlaid at the details-panel level. Without this spacer the
                        // title column expands to the full row width and can run beneath
                        // the inline trailer preview.
                        Spacer(Modifier.weight(1.25f).height(trailerBandHeight))
                    }
                }
                // Keep the synopsis below the title/trailer-or-credits row so the playback controls remain visible.
                Spacer(Modifier.height(8.dp))
                if (movie.description.isNotBlank()) {
                    Text(
                        movie.description,
                        color = Color(0xFFE0DCE2),
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        softWrap = true,
                        modifier = Modifier.fillMaxWidth(),
                        onTextLayout = { layout ->
                            val measuredLines = layout.lineCount.coerceAtLeast(1)
                            if (synopsisLineCount != measuredLines) {
                                synopsisLineCount = measuredLines
                            }
                        }
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth().focusGroup(), horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.CenterVertically) {
                    SecondaryButton(if (saved) "♥  In My List" else "+  My List", onToggleSaved, focusRequester = saveFocus, modifier = Modifier.height(44.dp))
                    // Play choices mirror the exact quality tiers extracted from
                    // Einthusan Search-result HTML; playback probes do not rewrite the list.
                    val playOptions = catalogueQualities
                        .filterNot { guestMode && it in setOf("UHD", "4K_ICON", "4K") }
                        .mapNotNull { tier ->
                            when (tier) {
                                "4K_ICON", "4K" -> "4K" to PlaybackRequest.Quality.FOUR_K
                                "UHD" -> "UHD" to PlaybackRequest.Quality.UHD
                                "HD" -> "HD" to PlaybackRequest.Quality.HD
                                "SD" -> "SD" to PlaybackRequest.Quality.SD
                                else -> null
                            }
                        }.distinctBy { it.second }
                    val optionsToShow = playOptions
                    Row(
                        Modifier.weight(1f).horizontalScroll(rememberScrollState()).focusGroup(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        optionsToShow.forEachIndexed { index, (tier, streamQuality) ->
                            QualityPlayButton(
                                label = "Play",
                                isUhd = tier == "4K" || tier == "UHD",
                                contentDescription = "$tier stream",
                                onClick = { onQualityChange(streamQuality); onPlay() },
                                qualityLabel = tier,
                                focusRequester = if (index == 0) playFocus else null
                            )
                        }
                        if (optionsToShow.isEmpty()) {
                            Text("Stream qualities unavailable", color = TextMuted, fontSize = 11.sp)
                        }
                        if (trailerId != null && trailerEnded && !trailerFailed) {
                            SecondaryButton(
                                "Play Trailer",
                                onClick = {
                                    // Explicit replay starts a fresh player at zero and opens
                                    // the cinematic layout immediately. Back later only changes
                                    // the same player's layout, so compact playback continues.
                                    trailerAutoExpandStartSecond = null
                                    trailerAutoExpandDone = true
                                    trailerPrepared = false
                                    trailerStarted = false
                                    trailerEnded = false
                                    trailerFailed = false
                                    trailerLoading = true
                                    trailerRestartToken += 1
                                    trailerExpanded = true
                                },
                                focusRequester = largeTrailerFocus,
                                modifier = Modifier.height(44.dp)
                            )
                        }
                    }
                }
            }
        }
        }
        // This is the only trailer player instance. Its AndroidView remains in the
        // same Compose parent while the modifier changes between preview and expanded.
        if (trailerId != null && !trailerEnded && !trailerFailed) {
            val playerModifier = if (trailerExpanded) {
                // Keep the expanded video comfortably inside the details panel.
                // Size the AndroidView as a centred 16:9 frame instead of letting it
                // fill the full panel height and run up against the app banner.
                Modifier.align(Alignment.Center)
                    .width(maxWidth * 0.88f)
                    .aspectRatio(16f / 9f)
            } else {
                Modifier.align(Alignment.TopEnd)
                    .padding(top = 26.dp, end = 26.dp)
                    .width(maxWidth * 0.37f)
                    .height(180.dp)
            }
            val playerFrameModifier = if (trailerExpanded) {
                // The expanded trailer is cinematic/full-panel: do not draw the
                // thin preview outline or inset the video with frame padding.
                Modifier
            } else {
                // Keep the subtle outline around the compact inline preview only.
                Modifier.background(Color.White.copy(alpha = 0.45f)).padding(1.dp)
            }
            Box(
                playerModifier
                    .onGloballyPositioned { recordDetailsBounds(if (trailerExpanded) "trailer-expanded" else "trailer-preview", it) }
                    .then(playerFrameModifier)
            ) {
                key(trailerRestartToken) {
                    FeaturedYouTubeTrailer(
                    videoId = trailerId!!,
                    restartToken = trailerRestartToken,
                    screen = "MOVIE_DETAILS",
                    creationReason = if (trailerRestartToken > 0) "details-replay" else "details-trailer-visible",
                    onPlaybackPrepared = { trailerPrepared = true; trailerLoading = false },
                    onPlaybackReady = { trailerStarted = true; trailerLoading = false },
                    onPlaybackProgress = { second ->
                        if (trailerStarted && !trailerAutoExpandDone && !trailerExpanded && !trailerEnded && !trailerFailed) {
                            val startedAt = trailerAutoExpandStartSecond
                            if (startedAt == null) {
                                // Begin counting only from real PLAYING progress after
                                // the device-specific startup/buffer readiness gate.
                                trailerAutoExpandStartSecond = second
                            } else if (second - startedAt >= 5f) {
                                trailerAutoExpandDone = true
                                trailerExpanded = true
                            }
                        }
                    },
                    onPlaybackError = { trailerFailed = true; trailerLoading = false; trailerExpanded = false },
                    onPlaybackEnded = {
                        trailerEnded = true
                        // Keep the video ID so Play Trailer can replay it after natural completion.
                        trailerLoading = false
                        trailerExpanded = false
                    },
                    modifier = Modifier.fillMaxSize()
                    )
                }
                if (!trailerPrepared && !isFireTv4kMax) {
                    Box(
                        Modifier.fillMaxSize().background(Color(0xFF090909)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Preparing trailer…", color = TextMuted, fontSize = 12.sp)
                    }
                }
            }
            if (trailerExpanded) {
                Box(
                    Modifier.fillMaxSize()
                        .focusRequester(expandedTrailerFocus)
                        .focusable()
                )
            }
        }
    }
}

@Composable
private fun SubtitleBadge(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val bitmap = remember(context) {
        val source = android.graphics.BitmapFactory.decodeResource(context.resources, R.drawable.badge_subtitle)
        // The supplied CC artwork includes transparent vertical canvas padding.
        // Trim only fully transparent pixels so its visible lettering reaches the
        // same 15dp badge height as the adjacent Dubbed artwork on Movie Details.
        var left = source.width
        var top = source.height
        var right = -1
        var bottom = -1
        val row = IntArray(source.width)
        for (y in 0 until source.height) {
            source.getPixels(row, 0, source.width, 0, y, source.width, 1)
            for (x in row.indices) {
                if ((row[x] ushr 24) != 0) {
                    left = minOf(left, x)
                    top = minOf(top, y)
                    right = maxOf(right, x)
                    bottom = maxOf(bottom, y)
                }
            }
        }
        val visible = if (right >= left && bottom >= top) {
            android.graphics.Bitmap.createBitmap(source, left, top, right - left + 1, bottom - top + 1)
        } else source
        source.recycle()
        visible.asImageBitmap()
    }
    Image(
        bitmap = bitmap,
        contentDescription = "CC subtitles",
        // Preserve the visible artwork's aspect ratio after removing transparent padding.
        modifier = modifier.aspectRatio(bitmap.width.toFloat() / bitmap.height.toFloat()),
        contentScale = ContentScale.Fit,
        filterQuality = FilterQuality.High
    )
}

private fun formatStorageBytes(bytes: Long): String {
    val gigabyte = 1024.0 * 1024.0 * 1024.0
    val megabyte = 1024.0 * 1024.0
    return when {
        bytes >= gigabyte -> String.format(Locale.getDefault(), "%.1f GB", bytes / gigabyte)
        bytes >= megabyte -> String.format(Locale.getDefault(), "%.0f MB", bytes / megabyte)
        else -> String.format(Locale.getDefault(), "%.0f KB", bytes / 1024.0)
    }
}

private data class CacheCategory(val label: String, val bytes: Long)

private fun getCacheBreakdown(cacheDirectory: java.io.File): List<CacheCategory> {
    var artworkBytes = 0L
    var catalogueBytes = 0L
    var otherBytes = 0L

    cacheDirectory.walkTopDown().forEach { file ->
        if (!file.isFile) return@forEach
        val relativePath = runCatching { file.relativeTo(cacheDirectory).invariantSeparatorsPath }.getOrDefault("")
        when {
            relativePath.startsWith("coil_artwork_cache/") -> artworkBytes += file.length()
            relativePath.contains("approved_catalogue", ignoreCase = true) -> catalogueBytes += file.length()
            else -> otherBytes += file.length()
        }
    }

    return listOf(
        CacheCategory("Artwork images", artworkBytes),
        CacheCategory("Catalogue downloads", catalogueBytes),
        CacheCategory("Other temporary files", otherBytes)
    )
}

@Composable
private fun HealthMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier.background(Color(0xFF202020), RoundedCornerShape(10.dp)).padding(9.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(label, color = TextMuted, fontSize = 8.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(value, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun HomeMarkerDiagnosticsPage(report: String, onBack: () -> Unit) {
    val context = LocalContext.current
    Column(
        Modifier.fillMaxSize().padding(24.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("HOME MARKER DIAGNOSTICS", color = Color(0xFFFF6972), fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
        Text("Copy this report and send it in your ChatGPT conversation.", color = TextMuted, fontSize = 13.sp)
        if (report.isBlank()) {
            Text("No Home diagnostic report yet. Return to Home, allow the catalogue refresh to finish, then come back here.", color = Color.White, fontSize = 14.sp)
        } else {
            Text(report, color = Color.White, fontSize = 10.sp, lineHeight = 14.sp)
            SecondaryButton("Copy diagnostics", onClick = {
                val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("EinthusanTV Home diagnostics", report))
            })
        }
        SecondaryButton("Back to Settings", onClick = onBack)
    }
}

@Composable
private fun AccountProfilePanel(
    displayName: String?,
    profile: AccountProfile,
    registration: String?,
    subscription: String?,
    expiry: String?
) {
    val initials = displayName.orEmpty().trim().split(Regex("\\s+"))
        .filter { it.isNotBlank() }.take(2).mapNotNull { it.firstOrNull()?.uppercaseChar() }
        .joinToString("").ifBlank { "?" }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            Modifier.fillMaxWidth().background(Color(0xFF20242D), RoundedCornerShape(14.dp))
                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp)).padding(horizontal = 9.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Box(Modifier.size(44.dp).background(Color(0xFF555B64), CircleShape), contentAlignment = Alignment.Center) {
                    Text(initials, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                }
                Text(
                    "SIGNED IN",
                    color = Color(0xFF63D69A),
                    fontSize = 7.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.7.sp,
                    maxLines = 1
                )
            }
            Column(Modifier.weight(1.35f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        displayName?.takeIf { it.isNotBlank() } ?: "Einthusan member",
                        color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                        maxLines = 2, lineHeight = 19.sp
                    )
                    if (profile.isPremiumMember) {
                        // Einthusan places its gold premium crown immediately after the account name.
                        Text("♛", color = Color(0xFFFFD36A), fontSize = 19.sp, fontWeight = FontWeight.Black)
                    }
                }
                if (profile.isPremiumMember) {
                    Text("PREMIUM MEMBER", color = Color(0xFFFFD36A), fontSize = 8.sp, fontWeight = FontWeight.Black, maxLines = 1)
                }
                Text(profile.email ?: "Email not provided by Einthusan", color = TextMuted, fontSize = 11.sp, maxLines = 1)
            }
            Column(Modifier.weight(0.85f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                // Active is the account's last-activity timestamp, never a membership fallback.
                AccountInlineDetail("ACTIVE", profile.active ?: "Not available")
                rememberAccountRelativeTime(profile.active)?.let { relative ->
                    Text(relative, color = TextMuted, fontSize = 9.sp, maxLines = 1)
                }
            }
            Column(Modifier.weight(0.85f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                AccountInlineDetail("REGISTRATION", profile.registration ?: registration ?: "Not available")
                rememberAccountRelativeTime(profile.registration ?: registration)?.let { relative ->
                    Text(relative, color = TextMuted, fontSize = 9.sp, maxLines = 1)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AccountDetailCard("LOCATION", profile.location ?: "Not available", Modifier.weight(1.35f))
            AccountDetailCard("IP ADDRESS", profile.ipAddress ?: "Not available", Modifier.weight(1f))
        }
        Text("Payment History", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        if (profile.payments.isNotEmpty()) {
            AccountPaymentTable(profile.paymentHeaders, profile.payments)
        } else if (!subscription.isNullOrBlank() || !expiry.isNullOrBlank()) {
            Text("Latest membership record", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AccountDetailCard("SUBSCRIPTION", subscription ?: "Not available", Modifier.weight(1f))
                AccountDetailCard("EXPIRY", expiry ?: "Not available", Modifier.weight(1f))
            }
            Text("Detailed transaction rows were not available in Einthusan's account response.", color = TextMuted, fontSize = 11.sp)
        } else {
            Text("Einthusan did not return payment-history details.", color = TextMuted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun rememberAccountRelativeTime(displayDate: String?): String? {
    // Derive the label from the same absolute date already shown on the Account page.
    // remember() samples the TV clock once when the page/date is composed; no ticker.
    return remember(displayDate) {
        val value = displayDate?.takeIf { it.isNotBlank() } ?: return@remember null
        val timestamp = runCatching {
            SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.UK).apply {
                timeZone = java.util.TimeZone.getTimeZone("UTC")
                isLenient = false
            }.parse(value)?.time
        }.getOrNull() ?: return@remember null
        val seconds = ((System.currentTimeMillis() - timestamp) / 1_000L)
        val future = seconds < 0L
        val age = kotlin.math.abs(seconds)
        val amount = when {
            age < 60L -> "${age} secs"
            age < 3_600L -> "${age / 60L} mins"
            age < 86_400L -> "${age / 3_600L} hours"
            age < 2_592_000L -> "${age / 86_400L} days"
            age < 31_536_000L -> "${age / 2_592_000L} months"
            else -> "${age / 31_536_000L} years"
        }
        if (future) "in $amount" else "$amount ago"
    }
}

@Composable
private fun AccountDetailCard(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier.background(Color(0xFF20242D), RoundedCornerShape(10.dp))
            .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(10.dp))
            .padding(horizontal = 9.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(label, color = Color(0xFFFF6972), fontSize = 8.sp, fontWeight = FontWeight.Black, letterSpacing = 0.6.sp, maxLines = 1)
        Text(value, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, lineHeight = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun AccountInlineDetail(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, color = Color(0xFFFF6972), fontSize = 8.sp, fontWeight = FontWeight.Black, letterSpacing = 0.5.sp, maxLines = 1)
        Text(value, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, lineHeight = 13.sp, maxLines = 2)
    }
}

@Composable
private fun AccountPaymentCells(
    values: List<String>,
    header: Boolean,
    weights: List<Float>,
    activeRow: Boolean = false
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        values.forEachIndexed { index, value ->
            Box(Modifier.weight(weights[index])) {
                Text(
                    value.ifBlank { "Not available" },
                    color = if (header) Color(0xFFFF6972) else Color.White,
                    fontSize = if (header) 6.sp else 7.sp,
                    fontWeight = when {
                        header -> FontWeight.Black
                        activeRow -> FontWeight.Bold
                        else -> FontWeight.SemiBold
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun AccountPaymentTable(headers: List<String>, payments: List<AccountPayment>) {
    val fields = listOf(
        headers.getOrNull(0)?.takeIf { it.isNotBlank() } ?: "Status",
        "Purchase Date",
        headers.getOrNull(2)?.takeIf { it.isNotBlank() } ?: "Amount",
        headers.getOrNull(3)?.takeIf { it.isNotBlank() } ?: "Purchaser ID",
        headers.getOrNull(4)?.takeIf { it.isNotBlank() } ?: "Subscription",
        headers.getOrNull(5)?.takeIf { it.isNotBlank() } ?: "Expiry"
    )
    val columnWeights = listOf(0.72f, 0.92f, 0.68f, 1.18f, 1.28f, 0.92f)
    Column(
        Modifier.fillMaxWidth()
            .background(Color(0xFF20242D), RoundedCornerShape(10.dp))
            .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        AccountPaymentCells(fields.map { it.uppercase() }, header = true, weights = columnWeights)
        payments.take(3).forEachIndexed { index, payment ->
            if (payment.isActive) {
                Box(
                    Modifier.fillMaxWidth()
                        .drawBehind {
                            val outlineShift = 4.dp.toPx()
                            drawRoundRect(
                                color = Color(0xFF63D69A),
                                topLeft = androidx.compose.ui.geometry.Offset(-outlineShift, 0f),
                                size = androidx.compose.ui.geometry.Size(size.width + outlineShift, size.height),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(6.dp.toPx()),
                                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5.dp.toPx())
                            )
                        }
                        .padding(vertical = 3.dp)
                ) {
                    AccountPaymentCells(
                        listOf(payment.status, payment.date, payment.amount, payment.purchaserId, payment.subscription, payment.expiry),
                        header = false,
                        weights = columnWeights,
                        activeRow = true
                    )
                }
            } else {
                AccountPaymentCells(
                    listOf(payment.status, payment.date, payment.amount, payment.purchaserId, payment.subscription, payment.expiry),
                    header = false,
                    weights = columnWeights
                )
            }
            if (index < payments.take(3).lastIndex) {
                androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(1.dp)) {
                    drawLine(Color.White.copy(alpha = 0.10f), androidx.compose.ui.geometry.Offset.Zero, androidx.compose.ui.geometry.Offset(size.width, 0f), 1.dp.toPx())
                }
            }
        }
    }
}
@Composable
private fun SettingsPage(
    versionName: String,
    catalogueMovies: List<CatalogMovie>,
    onRunCatalogueAudit: suspend (Set<String>, suspend (CatalogueAuditProgress) -> Unit) -> CatalogueAuditResult,
    languages: List<String>,
    selectedLanguage: String,
    onLanguageChange: (String) -> Unit,
    accountState: AccountState,
    guestMode: Boolean,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
    onHome: () -> Unit,
    homeNavigationFocus: FocusRequester,
    entryFocus: FocusRequester,
    onShowTrailerDiagnostics: () -> Unit,
    onDiagnosticPhaseChanged: (String) -> Unit,
    onRefreshAccount: () -> Unit,
    onClearTemporaryFiles: () -> Unit,
    onAuditSnapshotUpdated: () -> Unit
) {
    val sections = listOf("Account", "Language", "App update", "Playback", "Diagnostics", "Catalogue Health", "Storage", "About")
    val menuItems = sections + "Back to Home"
    var selectedSection by remember { mutableStateOf("Account") }
    val leftSectionFocus = remember { sections.associateWith { FocusRequester() } }
    val backHomeFocus = remember { FocusRequester() }
    val menuFocus = remember { menuItems.associateWith { item -> if (item == "Back to Home") backHomeFocus else leftSectionFocus.getValue(item) } }
    val rightSectionFocus = remember { sections.associateWith { FocusRequester() } }
    fun requestSettingsFocus(requester: FocusRequester?): Boolean =
        requester?.let { runCatching { it.requestFocus(); true }.getOrDefault(false) } ?: false
    val settingsDetailScrollState = rememberScrollState()
    LaunchedEffect(entryFocus) {
        // When Settings opens from the top-right account/settings icon, land on
        // the first left-menu item instead of leaving focus on the Home tab.
        kotlinx.coroutines.delay(120)
        runCatching { leftSectionFocus.getValue("Account").requestFocus() }
    }
    LaunchedEffect(selectedSection) {
        settingsDetailScrollState.scrollTo(0)
        onDiagnosticPhaseChanged(if (selectedSection == "Diagnostics") "DIAGNOSTICS_IDLE" else "SETTINGS_${selectedSection.uppercase().replace(Regex("[^A-Z0-9]+"), "_")}")
    }

    Row(
        Modifier.fillMaxSize().padding(start = 18.dp, top = 14.dp, end = 18.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(
            Modifier.weight(0.30f).fillMaxHeight()
                .background(SurfaceDark, RoundedCornerShape(16.dp))
                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
                .padding(horizontal = 9.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text("SETTINGS", color = Color(0xFFFF6972), fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.3.sp)
            Text("Manage EinthusanTV", color = TextMuted, fontSize = 10.sp, maxLines = 1)
            Spacer(Modifier.height(1.dp))
            menuItems.forEach { item ->
                val isHome = item == "Back to Home"
                var focused by remember(item) { mutableStateOf(false) }
                Box(
                    Modifier.fillMaxWidth().weight(1f).heightIn(min = 32.dp)
                        .focusRequester(menuFocus.getValue(item))
                        .clip(RoundedCornerShape(8.dp))
                        // Keep the settings menu calm: focus is shown by the outline,
                        // not a solid red fill. The active section uses the same surface.
                        .background(SurfaceRaised)
                        .border(if (focused) 2.dp else 1.dp, if (focused) Color.White else Color.White.copy(alpha = 0.08f), RoundedCornerShape(8.dp))
                        .onFocusChanged {
                            focused = it.isFocused
                            if (it.isFocused && !isHome) selectedSection = item
                        }
                        .onPreviewKeyEvent { event ->
                            if (event.type != KeyEventType.KeyDown) false else {
                                val index = menuItems.indexOf(item)
                                when (event.key) {
                                    Key.DirectionUp -> {
                                        if (index > 0) {
                                            requestSettingsFocus(menuFocus.getValue(menuItems[index - 1]))
                                        } else {
                                            // Account is the first left-menu row: Up must
                                            // leave Settings and move to the primary Home tab.
                                            runCatching { homeNavigationFocus.requestFocus() }
                                        }
                                        true
                                    }
                                    Key.DirectionDown -> {
                                        if (index < menuItems.lastIndex) requestSettingsFocus(menuFocus.getValue(menuItems[index + 1]))
                                        true
                                    }
                                    Key.DirectionRight, Key.Enter, Key.DirectionCenter -> {
                                        if (isHome) onHome() else requestSettingsFocus(rightSectionFocus.getValue(item))
                                        true
                                    }
                                    else -> false
                                }
                            }
                        }
                        .clickable { if (isHome) onHome() else selectedSection = item },
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        if (isHome) "   Back to Home" else (if (selectedSection == item) "›  " else "   ") + item,
                        Modifier.padding(horizontal = 9.dp),
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = if (!isHome && selectedSection == item) FontWeight.Bold else FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }

        Column(
            Modifier.weight(0.70f).fillMaxHeight()
                .background(SurfaceDark, RoundedCornerShape(16.dp))
                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) false
                    else when (event.key) {
                        Key.DirectionLeft -> {
                            requestSettingsFocus(leftSectionFocus.getValue(selectedSection))
                            true
                        }
                        Key.DirectionUp -> {
                            if (selectedSection == "App update" || selectedSection == "Diagnostics" || selectedSection == "Catalogue Health" || selectedSection == "Storage") {
                                // Long report panels must retain D-pad Up for in-panel navigation.
                                false
                            } else {
                                runCatching { homeNavigationFocus.requestFocus(); true }.getOrDefault(false)
                            }
                        }
                        Key.DirectionDown -> {
                            if (selectedSection == "Storage") {
                                // Storage has one focusable action. Keep Down from escaping
                                // the right panel into the unrelated left Settings menu.
                                true
                            } else false
                        }
                        else -> false
                    }
                }
                .padding(
                    horizontal = if (selectedSection == "Account" || selectedSection == "Diagnostics") 18.dp else 26.dp,
                    vertical = when (selectedSection) { "Account" -> 10.dp; "Diagnostics" -> 8.dp; else -> 22.dp }
                )
                .verticalScroll(settingsDetailScrollState)
                .then(if (selectedSection == "Diagnostics") Modifier.focusGroup() else Modifier),
            verticalArrangement = Arrangement.spacedBy(if (selectedSection == "Account" || selectedSection == "Diagnostics") 7.dp else 13.dp)
        ) {
            if (selectedSection != "Account") {
                Text(selectedSection.uppercase(), color = Color(0xFFFF6972), fontSize = 11.sp, fontWeight = FontWeight.Black, letterSpacing = 1.7.sp)
            }
            when (selectedSection) {
                "Account" -> {
                    when (val state = accountState) {
                        is AccountState.SignedIn -> {
                            AccountProfilePanel(
                                displayName = state.displayName,
                                profile = state.profile,
                                registration = state.registrationLabel,
                                subscription = state.membershipSubscriptionLabel,
                                expiry = state.membershipExpiresAtEpochMs?.let { value ->
                                    SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(value))
                                } ?: state.membershipExpiryLabel?.removePrefix("Membership expires ")
                                    ?.removePrefix("Membership expired ")
                                    ?.removePrefix("Membership ")
                            )
                            SecondaryButton("Sign out", onSignOut, focusRequester = rightSectionFocus.getValue(selectedSection))
                        }
                        is AccountState.Error -> {
                            Text(
                                if (state.sessionRejected) "TV session rejected by Einthusan" else "Session needs attention",
                                color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold
                            )
                            Text(state.message, color = TextMuted, fontSize = 12.sp, lineHeight = 17.sp)
                            SecondaryButton("Refresh account", onRefreshAccount, focusRequester = rightSectionFocus.getValue(selectedSection))
                            SecondaryButton("Sign in again", onSignIn)
                        }
                        AccountState.SigningIn -> Text("Signing in…", color = TextMuted, fontSize = 13.sp)
                        AccountState.SignedOut -> {
                            Text(if (guestMode) "Guest mode" else "Not signed in", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                if (guestMode) "Guest access is active on this TV. Sign in to see your Einthusan profile and payment history."
                                else "Sign in to view your Einthusan profile, subscription and payment history.",
                                color = TextMuted, fontSize = 12.sp, lineHeight = 17.sp
                            )
                            SecondaryButton("Sign in to Einthusan", onSignIn, focusRequester = rightSectionFocus.getValue(selectedSection))
                        }
                    }
                }
                "Language" -> {
                    Text("Catalogue language", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text("Choose which language appears across Home and catalogue browsing. Your choice is saved automatically and takes effect immediately.", color = TextMuted, fontSize = 11.sp, lineHeight = 14.sp)
                    val nativeLanguageNames = mapOf(
                        "Tamil" to "தமிழ்",
                        "Telugu" to "తెలుగు",
                        "Hindi" to "हिन्दी",
                        "Malayalam" to "മലയാളം",
                        "Kannada" to "ಕನ್ನಡ",
                        "Bengali" to "বাংলা",
                        "Punjabi" to "ਪੰਜਾਬੀ",
                        "Marathi" to "मराठी"
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        languages.chunked(3).forEachIndexed { rowIndex, rowLanguages ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                rowLanguages.forEachIndexed { optionIndex, option ->
                                    LanguageTile(
                                        englishName = option,
                                        nativeName = nativeLanguageNames[option],
                                        selected = selectedLanguage == option,
                                        onClick = { onLanguageChange(option) },
                                        focusRequester = if (rowIndex == 0 && optionIndex == 0) rightSectionFocus.getValue(selectedSection) else null,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                repeat(3 - rowLanguages.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
                "App update" -> {
                    Text("Keep EinthusanTV up to date", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                    Text("Installed version: ${BuildConfig.VERSION_NAME}", color = TextMuted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text("Check for the latest release whenever you want. If a newer version is available, you can download it and open Android's installer from here.", color = TextMuted, fontSize = 13.sp, lineHeight = 19.sp)
                    AppUpdateSettingsControls(
                        focusRequester = rightSectionFocus.getValue(selectedSection),
                        homeFocusRequester = homeNavigationFocus
                    )
                }
                "Playback" -> {
                    Text("Playback quality", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                    Text("Quality options", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text("Choose Auto, HD or UHD in the video player. Actual quality depends on the title and your Einthusan account.", color = TextMuted, fontSize = 13.sp, lineHeight = 19.sp)
                    SecondaryButton("Back to Settings menu", onClick = { requestSettingsFocus(leftSectionFocus.getValue("Playback")) }, focusRequester = rightSectionFocus.getValue(selectedSection))
                }
                "Diagnostics" -> {
                    val context = LocalContext.current
                    val diagnosticScope = rememberCoroutineScope()
                    var performanceCapture by remember(context) {
                        mutableStateOf(TrailerDiagnostics.isPerformanceCaptureEnabled(context))
                    }
                    var diagnosticArchive by remember { mutableStateOf<File?>(null) }
                    var diagnosticStatus by remember { mutableStateOf("") }
                    var uploadedArchiveUrl by remember { mutableStateOf("") }
                    var uploadedIssueUrl by remember { mutableStateOf("") }
                    var diagnosticBusy by remember { mutableStateOf(false) }
                    var confirmDiagnosticSend by remember { mutableStateOf(false) }
                    var confirmDiagnosticClear by remember { mutableStateOf(false) }
                    Text("Diagnostics", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text("Review evidence, then save and send the ZIP. Upload only after you confirm.", color = TextMuted, fontSize = 10.sp, lineHeight = 12.sp)
                    Row(
                        Modifier.fillMaxWidth().focusGroup(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SecondaryButton(
                            "Review Diagnostics",
                            onClick = onShowTrailerDiagnostics,
                            compact = true,
                            focusRequester = rightSectionFocus.getValue(selectedSection),
                            modifier = Modifier.weight(1f).height(34.dp)
                        )
                        SecondaryButton(
                            if (diagnosticBusy) "Working…" else "Save & Send ZIP",
                            onClick = {
                                if (!diagnosticBusy) diagnosticScope.launch {
                                    diagnosticBusy = true
                                    diagnosticStatus = "Building sanitised diagnostic ZIP…"
                                    val result = runCatching { withContext(Dispatchers.IO) { ManualDiagnosticArchive.create(context) } }
                                    diagnosticArchive = result.getOrNull()
                                    diagnosticBusy = false
                                    result.onSuccess { confirmDiagnosticSend = true }
                                        .onFailure { diagnosticStatus = "Could not create ZIP: ${it.message ?: "unknown error"}" }
                                }
                            },
                            compact = true,
                            modifier = Modifier.weight(1f).height(34.dp)
                        )
                        SecondaryButton(
                            "Clear Diagnostics",
                            onClick = { confirmDiagnosticClear = true },
                            compact = true,
                            modifier = Modifier.weight(1f).height(34.dp)
                        )
                    }
                    if (diagnosticArchive != null) {
                        Text("Prepared archive: ${diagnosticArchive!!.name} • ${"%.2f".format(Locale.US, diagnosticArchive!!.length() / 1024.0)} KB", color = TextMuted, fontSize = 10.sp)
                    }
                    if (diagnosticStatus.isNotBlank()) {
                        Text(diagnosticStatus, color = Color(0xFF9AD9B5), fontSize = 11.sp, lineHeight = 15.sp)
                    }
                    if (uploadedArchiveUrl.isNotBlank()) {
                        SecondaryButton("Open uploaded private ZIP", onClick = {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uploadedArchiveUrl)))
                        })
                    }
                    if (uploadedIssueUrl.isNotBlank()) {
                        SecondaryButton("Open diagnostic GitHub issue", onClick = {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uploadedIssueUrl)))
                        })
                    }
                    if (confirmDiagnosticSend) {
                        AlertDialog(
                            onDismissRequest = { confirmDiagnosticSend = false },
                            title = { Text("Save and send diagnostic ZIP?") },
                            text = { Text("A local copy will be kept on this Fire Stick, and the same ZIP will be uploaded to the private EinthusanTV diagnostics repository with a GitHub issue link. Sensitive values are redacted. Continue?") },
                            confirmButton = {
                                TextButton(onClick = {
                                    confirmDiagnosticSend = false
                                    val file = diagnosticArchive
                                    if (file != null && !diagnosticBusy) diagnosticScope.launch {
                                        diagnosticBusy = true
                                        diagnosticStatus = "Uploading diagnostic ZIP…"
                                        val result = runCatching { withContext(Dispatchers.IO) {
                                            DiagnosticZipUploadClient.submit(BuildConfig.DIAGNOSTIC_ZIP_URL, file)
                                        } }
                                        result.onSuccess {
                                            uploadedArchiveUrl = it.archiveUrl
                                            uploadedIssueUrl = it.issueUrl
                                            diagnosticStatus = "Upload accepted. GitHub issue #${it.issueNumber} created; private archive stored."
                                        }.onFailure {
                                            diagnosticStatus = "Upload failed: ${it.message ?: "unknown error"}"
                                        }
                                        diagnosticBusy = false
                                    }
                                }) { Text("Save & Send") }
                            },
                            dismissButton = { TextButton(onClick = { confirmDiagnosticSend = false }) { Text("Cancel") } }
                        )
                    }
                    if (confirmDiagnosticClear) {
                        AlertDialog(
                            onDismissRequest = { confirmDiagnosticClear = false },
                            title = { Text("Clear diagnostic logs?") },
                            text = { Text("This deletes the diagnostic logs and local ZIP copies stored by EinthusanTV on this device. Uploaded private archives are not deleted.") },
                            confirmButton = {
                                TextButton(onClick = {
                                    confirmDiagnosticClear = false
                                    ManualDiagnosticArchive.clear(context)
                                    diagnosticArchive = null
                                    uploadedArchiveUrl = ""
                                    uploadedIssueUrl = ""
                                    diagnosticStatus = "Local diagnostic logs and ZIP copies cleared."
                                }) { Text("Clear") }
                            },
                            dismissButton = { TextButton(onClick = { confirmDiagnosticClear = false }) { Text("Cancel") } }
                        )
                    }
                    Text("Trailer performance capture", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text("5-second samples: app/device CPU, busiest threads, memory, CPU frequency, network and thermal state. Playback state is tagged.", color = TextMuted, fontSize = 9.sp, lineHeight = 11.sp)
                    SecondaryButton(
                        if (performanceCapture) "Stop performance capture" else "Start performance capture",
                        onClick = {
                            performanceCapture = !performanceCapture
                            TrailerDiagnostics.setPerformanceCaptureEnabled(context, performanceCapture)
                        },
                        compact = true,
                        modifier = Modifier.height(34.dp)
                    )
                    Text("Catalogue lookup benchmark", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    SecondaryButton("Download Catalogue Benchmark APK", onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Vijaye82/EinthusanTV/releases/download/catalogue-benchmark-latest/Einthusan-Catalogue-Benchmark.apk")))
                        }
                    }, compact = true, modifier = Modifier.height(34.dp))
                }
                "Catalogue Health" -> {
                    val context = LocalContext.current
                    val healthScope = rememberCoroutineScope()
                    val store = remember(context) { GitHubCatalogueStore(context) }
                    var manifest by remember(context) { mutableStateOf(store.readHealthManifest()) }
                    var refreshing by remember { mutableStateOf(false) }
                    var refreshMessage by remember { mutableStateOf("") }

                    val comparison = manifest?.optJSONObject("comparison")
                    val metadata = comparison?.optJSONObject("metadata_records_with_field")
                    val languages = comparison?.optJSONObject("per_language")
                    val recordCount = manifest?.optInt("record_count", 0) ?: 0
                    val uniqueIds = manifest?.optInt("unique_movie_ids_across_languages", 0) ?: 0
                    val catalogueVersion = manifest?.optInt("catalogue_version", 0) ?: 0
                    val decision = manifest?.optString("decision", "Unknown") ?: "No accepted snapshot"
                    val generatedAt = manifest?.optString("generated_at_utc", "") ?: ""
                    val installedVersion = store.installedVersion()
                    val installedCount = store.installedRecordCount()
                    val hasSnapshot = manifest != null && installedCount > 0L
                    val metadataFields = listOf(
                        "HD / UHD indicator" to "hd_indicator",
                        "Subtitles listed" to "subtitle_available",
                        "Synopsis" to "synopsis",
                        "Cast and crew" to "professionals",
                        "Trailer links" to "trailer_url",
                        "Wiki links" to "wiki_url",
                        "Genre ratings" to "genre_ratings",
                        "Dubbed marker" to "dubbed"
                    )

                    val refreshButtonFocus = remember { FocusRequester() }
                    val healthScrollStepPx = with(LocalDensity.current) { 220.dp.toPx() }
                    Text(
                        "Catalogue Health",
                        Modifier.focusRequester(rightSectionFocus.getValue(selectedSection)).focusable()
                            .onPreviewKeyEvent { event ->
                                if (event.type != KeyEventType.KeyDown) false
                                else when (event.key) {
                                    Key.DirectionDown -> {
                                        healthScope.launch {
                                            settingsDetailScrollState.animateScrollTo(
                                                (settingsDetailScrollState.value + healthScrollStepPx.toInt())
                                                    .coerceAtMost(settingsDetailScrollState.maxValue)
                                            )
                                        }
                                        true
                                    }
                                    Key.DirectionUp -> {
                                        healthScope.launch {
                                            settingsDetailScrollState.animateScrollTo(
                                                (settingsDetailScrollState.value - healthScrollStepPx.toInt())
                                                    .coerceAtLeast(0)
                                            )
                                        }
                                        true
                                    }
                                    Key.Enter, Key.DirectionCenter -> {
                                        requestSettingsFocus(refreshButtonFocus)
                                        true
                                    }
                                    else -> false
                                }
                            },
                        color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Health and coverage from the accepted Einthusan audit snapshot installed on this device. This page no longer launches a second full website crawl.",
                        color = TextMuted, fontSize = 10.sp, lineHeight = 13.sp
                    )
                    if (hasSnapshot) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            HealthMetric("LISTINGS", recordCount.toString(), Modifier.weight(1f))
                            HealthMetric("UNIQUE IDs", uniqueIds.toString(), Modifier.weight(1f))
                            HealthMetric("LANGUAGES", (languages?.length() ?: 0).toString(), Modifier.weight(1f))
                            HealthMetric("INSTALLED", installedCount.toString(), Modifier.weight(1f))
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            HealthMetric("NEW", (comparison?.optInt("new_listings", 0) ?: 0).toString(), Modifier.weight(1f))
                            HealthMetric("REMOVED", (comparison?.optInt("removed_listings", 0) ?: 0).toString(), Modifier.weight(1f))
                            HealthMetric("CORE CHANGES", (comparison?.optInt("core_listing_records_changed", 0) ?: 0).toString(), Modifier.weight(1f))
                            HealthMetric("METADATA CHANGES", (comparison?.optInt("metadata_records_changed", 0) ?: 0).toString(), Modifier.weight(1f))
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            HealthMetric("PAGE FAILURES", (comparison?.optInt("page_failures", 0) ?: 0).toString(), Modifier.weight(1f))
                            HealthMetric("TRUNCATED", (comparison?.optInt("truncated_filters", 0) ?: 0).toString(), Modifier.weight(1f))
                            HealthMetric("COUNT WARNINGS", (comparison?.optInt("expected_count_mismatches", 0) ?: 0).toString(), Modifier.weight(1f))
                            HealthMetric("VERSION", if (catalogueVersion > 0) catalogueVersion.toString() else (installedVersion ?: "—"), Modifier.weight(1f))
                        }

                        Text(
                            "AUDIT STATUS  •  $decision",
                            color = if (decision.startsWith("ACCEPTED") || decision == "UNCHANGED") Color(0xFF7ED6A5) else Color(0xFFFFD166),
                            fontSize = 11.sp, fontWeight = FontWeight.Bold
                        )
                        Text("Snapshot generated: " + generatedAt.ifBlank { "Date not supplied" }, color = TextMuted, fontSize = 10.sp)
                        Text("Installed index: version " + (installedVersion ?: "unknown") + " • " + installedCount + " records", color = TextMuted, fontSize = 10.sp)

                        Text("METADATA COVERAGE", color = Color(0xFFFF6972), fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp)
                        metadataFields.forEach { (label, key) ->
                            val count = metadata?.optInt(key, 0) ?: 0
                            val fraction = if (recordCount > 0) (count.toFloat() / recordCount.toFloat()).coerceIn(0f, 1f) else 0f
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(label, color = TextMuted, fontSize = 10.sp)
                                    Text(count.toString() + " / " + recordCount, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                }
                                LinearProgressIndicator(
                                    progress = { fraction },
                                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(5.dp)),
                                    color = Color(0xFFE50914),
                                    trackColor = Color.White.copy(alpha = 0.12f)
                                )
                            }
                        }

                        Text("LISTINGS & CHANGES BY LANGUAGE", color = Color(0xFFFF6972), fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp)
                        var expandedLanguage by remember { mutableStateOf("") }
                        languages?.keys()?.asSequence()?.toList()?.sorted()?.forEach { language ->
                            val entry = languages.optJSONObject(language)
                            val rowFocus = remember(language) { FocusRequester() }
                            var rowFocused by remember(language) { mutableStateOf(false) }
                            val toggleLanguage = {
                                expandedLanguage = if (expandedLanguage == language) "" else language
                            }
                            Column(
                                Modifier.fillMaxWidth()
                                    .focusRequester(rowFocus)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (expandedLanguage == language) Color(0x332D8CFF) else Color.Transparent)
                                    .border(
                                        width = if (rowFocused) 2.dp else 1.dp,
                                        color = if (rowFocused) Color.White else Color.Transparent,
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                    .onFocusChanged { rowFocused = it.isFocused }
                                    .onPreviewKeyEvent { event ->
                                        if (event.type == KeyEventType.KeyDown &&
                                            (event.key == Key.Enter || event.key == Key.DirectionCenter)
                                        ) {
                                            toggleLanguage()
                                            true
                                        } else false
                                    }
                                    .clickable(onClick = toggleLanguage)
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        (if (expandedLanguage == language) "▾ " else "› ") + language.replaceFirstChar { it.uppercase() },
                                        color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        (entry?.optInt("current", 0) ?: 0).toString() + " listings • net " + (entry?.optInt("delta", 0) ?: 0),
                                        color = Color.White, fontSize = 11.sp
                                    )
                                }
                                if (expandedLanguage == language) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("New " + (entry?.opt("new_listings")?.takeUnless { it == JSONObject.NULL }?.toString() ?: "—"), color = Color(0xFF7ED6A5), fontSize = 10.sp)
                                        Text("Removed " + (entry?.opt("removed_listings")?.takeUnless { it == JSONObject.NULL }?.toString() ?: "—"), color = Color(0xFFFFA0A0), fontSize = 10.sp)
                                        Text("Core " + (entry?.opt("core_listing_records_changed")?.takeUnless { it == JSONObject.NULL }?.toString() ?: "—"), color = TextMuted, fontSize = 10.sp)
                                        Text("Metadata " + (entry?.opt("metadata_records_changed")?.takeUnless { it == JSONObject.NULL }?.toString() ?: "—"), color = TextMuted, fontSize = 10.sp)
                                    }
                                }
                            }
                        }
                    } else {
                        Text(
                            "No accepted audit snapshot is installed yet. Once the publisher provides a valid manifest and catalogue file, the downloaded snapshot will appear here.",
                            color = TextMuted, fontSize = 11.sp, lineHeight = 15.sp
                        )
                        Text("Installed catalogue index: $installedCount records", color = Color.White, fontSize = 12.sp)
                    }

                    if (refreshMessage.isNotBlank()) Text(refreshMessage, color = TextMuted, fontSize = 10.sp)
                    if (!refreshing) {
                        PrimaryButton(
                            "Check for latest audit snapshot",
                            onClick = {
                                refreshing = true
                                refreshMessage = "Checking the published audit manifest…"
                                healthScope.launch {
                                    val result = store.refreshIfNeeded()
                                    manifest = store.readHealthManifest()
                                    refreshMessage = when (result.source) {
                                        GitHubCatalogueStore.Source.UNCHANGED -> "Already up to date • version " + result.version
                                        GitHubCatalogueStore.Source.DOWNLOADED -> "Downloaded and indexed " + result.recordCount + " listings • version " + result.version
                                        GitHubCatalogueStore.Source.CACHED -> "Update unavailable; keeping the previous installed snapshot."
                                        GitHubCatalogueStore.Source.NO_SNAPSHOT -> "No usable published snapshot: " + (result.message ?: "not available")
                                    }
                                    if (result.source == GitHubCatalogueStore.Source.DOWNLOADED) onAuditSnapshotUpdated()
                                    refreshing = false
                                }
                            },
                            focusRequester = refreshButtonFocus
                        )
                    } else {
                        Text("Checking the audit snapshot…", color = Color(0xFFFFD54F), fontSize = 11.sp)
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = Color(0xFFE50914))
                    }
                }
                "Storage" -> {
                    val context = LocalContext.current
                    var storageRefresh by remember { mutableIntStateOf(0) }
                    val storageSnapshot = remember(storageRefresh) {
                        val dataStats = android.os.StatFs(android.os.Environment.getDataDirectory().path)
                        val total = dataStats.totalBytes.coerceAtLeast(0L)
                        val available = dataStats.availableBytes.coerceAtLeast(0L)
                        val cacheBreakdown = getCacheBreakdown(context.cacheDir)
                        Triple(total, available, cacheBreakdown)
                    }
                    val totalBytes = storageSnapshot.first
                    val availableBytes = storageSnapshot.second
                    val cacheBreakdown = storageSnapshot.third
                    val cacheBytes = cacheBreakdown.sumOf { it.bytes }
                    val usedFraction = if (totalBytes > 0L) {
                        ((totalBytes - availableBytes).toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                    } else 0f

                    Text("Fire Stick storage", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "View device space and clear EinthusanTV temporary files. Your account and settings are kept.",
                        color = TextMuted, fontSize = 11.sp, lineHeight = 15.sp
                    )
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(
                            Modifier.weight(1f).background(Color(0xFF202020), RoundedCornerShape(12.dp)).padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Text("DEVICE STORAGE", color = Color(0xFFFF6972), fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                            Text("Available", color = TextMuted, fontSize = 11.sp)
                            Text(formatStorageBytes(availableBytes), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                            LinearProgressIndicator(
                                progress = { usedFraction },
                                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(8.dp)),
                                color = Color(0xFFE50914),
                                trackColor = Color.White.copy(alpha = 0.16f)
                            )
                            Text(
                                "Used ${formatStorageBytes((totalBytes - availableBytes).coerceAtLeast(0L))} of ${formatStorageBytes(totalBytes)}",
                                color = TextMuted, fontSize = 10.sp
                            )
                        }
                        Column(
                            Modifier.weight(1f).background(Color(0xFF202020), RoundedCornerShape(12.dp)).padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Text("TEMPORARY CACHE", color = Color(0xFFFF6972), fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                            Text(formatStorageBytes(cacheBytes), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "Cached artwork and temporary files. Cleared images may need to load again.",
                                color = TextMuted, fontSize = 10.sp, lineHeight = 13.sp, minLines = 2
                            )
                            SecondaryButton(
                                "Clean EinthusanTV cache",
                                onClick = {
                                    onClearTemporaryFiles()
                                    storageRefresh++
                                },
                                focusRequester = rightSectionFocus.getValue(selectedSection)
                            )
                        }
                    }
                    Column(
                        Modifier.fillMaxWidth().background(Color(0xFF202020), RoundedCornerShape(12.dp)).padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("TEMPORARY CACHE BREAKDOWN", color = Color(0xFFFF6972), fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                        cacheBreakdown.forEach { category ->
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(category.label, color = TextMuted, fontSize = 11.sp)
                                Text(formatStorageBytes(category.bytes), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                            LinearProgressIndicator(
                                progress = { if (cacheBytes > 0L) (category.bytes.toFloat() / cacheBytes.toFloat()).coerceIn(0f, 1f) else 0f },
                                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(5.dp)),
                                color = Color(0xFFE50914),
                                trackColor = Color.White.copy(alpha = 0.12f)
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Total temporary cache", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Text(formatStorageBytes(cacheBytes), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Text(
                        "Artwork is Coil's on-disk image cache. Catalogue downloads are temporary snapshot files. Anything not recognised is listed as other. Cleaning removes these temporary files; your sign-in, My List and settings are kept.",
                        color = TextMuted, fontSize = 10.sp, lineHeight = 14.sp
                    )
                }
                "About" -> {
                    Text("About EinthusanTV", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                    Text("EinthusanTV • Android TV / Fire TV", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text("Version $versionName", color = Color.White.copy(alpha = 0.88f), fontSize = 13.sp)
                    Text("Catalogue and playback require an internet connection.", color = TextMuted, fontSize = 13.sp)
                    Text("HD / UHD badge artwork: Vecteezy.com", color = TextMuted, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun StartupDiagnosticsPage(report: String, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val reportFocus = remember { FocusRequester() }
    var showSubmitConfirmation by remember { mutableStateOf(false) }
    var submitting by remember { mutableStateOf(false) }
    var submissionMessage by remember { mutableStateOf<String?>(null) }

    if (showSubmitConfirmation) {
        AlertDialog(
            onDismissRequest = { if (!submitting) showSubmitConfirmation = false },
            title = { Text("Submit diagnostics?") },
            text = {
                Text(
                    "Please review the diagnostic report on this screen. If you confirm, " +
                        "the app version, device model, Android version and diagnostic event text " +
                        "will be sent securely to EinthusanTV support and added to a GitHub issue. " +
                        "This report may describe app activity and device events. Only continue if you are happy to share it."
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !submitting,
                    onClick = {
                        showSubmitConfirmation = false
                        submitting = true
                        submissionMessage = "Submitting diagnostics…"
                        scope.launch {
                            try {
                                val result = withContext(Dispatchers.IO) {
                                    CrashReportClient.submit(
                                        endpoint = BuildConfig.CRASH_REPORT_URL,
                                        version = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                                        deviceModel = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}",
                                        androidVersion = "${android.os.Build.VERSION.RELEASE} (SDK ${android.os.Build.VERSION.SDK_INT})",
                                        diagnostic = report
                                    )
                                }
                                submissionMessage = if (result.issueUrl.startsWith("https://github.com/")) {
                                    "Diagnostics submitted successfully as GitHub issue #${result.issueNumber}."
                                } else {
                                    "Diagnostics submitted successfully (issue #${result.issueNumber})."
                                }
                            } catch (error: Exception) {
                                submissionMessage = "Could not submit diagnostics: ${error.message ?: "Please try again later."} The report remains on this TV."
                            } finally {
                                submitting = false
                            }
                        }
                    }
                ) { Text("Confirm and submit") }
            },
            dismissButton = {
                TextButton(enabled = !submitting, onClick = { showSubmitConfirmation = false }) { Text("Cancel") }
            }
        )
    }

    // This page is hosted inside SettingsPage's vertically scrolling detail
    // pane. Do not add a second verticalScroll container: nested unbounded
    // scrolling crashes on some Android TV / Fire TV Compose versions.
    Column(
        Modifier.fillMaxWidth().padding(bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PageHeading("Startup and memory diagnostics", "Full app startup, lifecycle and memory event report")
        Text(
            "This report contains technical diagnostics only. It does not include your Einthusan password or cookie values.",
            color = TextMuted, fontSize = 12.sp, lineHeight = 18.sp
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton("Back to Settings", onBack)
        }
        if (BuildConfig.CRASH_REPORT_URL.startsWith("https://")) {
            SecondaryButton(
                if (submitting) "Submitting diagnostics…" else "Submit diagnostics online",
                onClick = { if (!submitting) showSubmitConfirmation = true }
            )
        }
        submissionMessage?.let {
            Text(it, color = if (it.startsWith("Could not")) Color(0xFFFFA0A0) else Color(0xFFB8E6C1), fontSize = 12.sp, lineHeight = 17.sp)
        }
        Box(
            Modifier.fillMaxWidth()
                .background(Color(0xFF101018), RoundedCornerShape(12.dp))
                .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(12.dp))
                .clip(RoundedCornerShape(12.dp))
                .focusRequester(reportFocus)
                .focusable()
        ) {
            Text(
                report.replace("\\n", "\n").ifBlank { "No startup or memory diagnostic events have been recorded yet." },
                Modifier.fillMaxWidth().padding(16.dp),
                color = Color(0xFFECEAF4), fontSize = 13.sp, lineHeight = 19.sp
            )
        }
        Text(
            "Focus the report box, then press Up or Down. Page Up/Down moves further. You can also use the on-screen controls above.",
            color = TextMuted, fontSize = 11.sp, lineHeight = 16.sp
        )
    }
}

@Composable
private fun SignInDiagnosticsPage(report: String, onBack: () -> Unit) {
    // Keep the latest Active timestamp parse visible even when newer cookie events
    // push it outside the five-event session summary.
    val entries = report.lineSequence().filter { it.isNotBlank() }.toList()
    val latestActiveParse = entries.lastOrNull { it.contains("account parse ") }
    val recentReport = entries.takeLast(5).joinToString("\n")
    Column(
        Modifier.fillMaxWidth().padding(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PageHeading("Sign-in diagnostics", "Recent account-session events")
        Text(
            "Cookie names and expiry details only — no passwords or cookie values.",
            color = TextMuted, fontSize = 11.sp, lineHeight = 15.sp
        )
        SecondaryButton("Back to Settings", onBack)
        Text("ACTIVE TIMESTAMP PARSE", color = Color(0xFFFF6B7A), fontSize = 11.sp)
        Box(
            Modifier.fillMaxWidth().height(104.dp)
                .background(Color(0xFF101018), RoundedCornerShape(12.dp))
                .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(12.dp))
                .clip(RoundedCornerShape(12.dp))
        ) {
            Text(
                latestActiveParse ?: "No Active timestamp parse recorded yet. Open Account and press Refresh once, then return to this report.",
                Modifier.fillMaxWidth().padding(10.dp),
                color = Color(0xFFECEAF4), fontSize = 9.sp, lineHeight = 12.sp
            )
        }
        Text("RECENT SESSION EVENTS", color = Color(0xFFFF6B7A), fontSize = 11.sp)
        Box(
            Modifier.fillMaxWidth().height(190.dp)
                .background(Color(0xFF101018), RoundedCornerShape(12.dp))
                .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(12.dp))
                .clip(RoundedCornerShape(12.dp))
        ) {
            Text(
                recentReport.ifBlank { "No sign-in diagnostic events recorded yet. Use the app and return here to check again." },
                Modifier.fillMaxWidth().padding(10.dp),
                color = Color(0xFFECEAF4), fontSize = 9.sp, lineHeight = 12.sp
            )
        }
        Text(
            "Showing the latest Active parse and 5 most recent events.",
            color = TextMuted, fontSize = 10.sp
        )
    }
}

@Composable
private fun TrailerDiagnosticsPage(report: String, onBack: () -> Unit) {
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val reportFocus = remember { FocusRequester() }
    var showSubmitConfirmation by remember { mutableStateOf(false) }
    var submitting by remember { mutableStateOf(false) }
    var submissionMessage by remember { mutableStateOf<String?>(null) }

    if (showSubmitConfirmation) {
        AlertDialog(
            onDismissRequest = { if (!submitting) showSubmitConfirmation = false },
            title = { Text("Send workload diagnostics?") },
            text = { Text("If you confirm, the app version, device model, Android version and this technical workload report will be sent securely to EinthusanTV support and added to a GitHub issue. It does not include your password or viewing history. Only continue if you are happy to share it.") },
            confirmButton = {
                TextButton(enabled = !submitting, onClick = {
                    showSubmitConfirmation = false
                    submitting = true
                    submissionMessage = "Sending diagnostics…"
                    scope.launch {
                        try {
                            val result = withContext(Dispatchers.IO) {
                                CrashReportClient.submit(
                                    endpoint = BuildConfig.CRASH_REPORT_URL,
                                    version = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                                    deviceModel = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}",
                                    androidVersion = "${android.os.Build.VERSION.RELEASE} (SDK ${android.os.Build.VERSION.SDK_INT})",
                                    diagnostic = report
                                )
                            }
                            submissionMessage = "Diagnostics sent successfully as GitHub issue #${result.issueNumber}."
                        } catch (error: Exception) {
                            submissionMessage = "Could not send diagnostics: ${error.message ?: "Please try again later."} The report remains on this TV."
                        } finally { submitting = false }
                    }
                }) { Text("Confirm and send") }
            },
            dismissButton = { TextButton(enabled = !submitting, onClick = { showSubmitConfirmation = false }) { Text("Cancel") } }
        )
    }

    Column(Modifier.fillMaxWidth().padding(bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PageHeading("App Workload Diagnostics", "CPU, memory, catalogue, cache and artwork activity")
        Text("Technical diagnostics only. No password or viewing history is included. Sending is always manual and requires confirmation.", color = TextMuted, fontSize = 12.sp, lineHeight = 18.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton("Back to Settings", onBack)
            SecondaryButton("↑ Top", onClick = { scope.launch { scrollState.animateScrollTo(0) }; reportFocus.requestFocus() })
            SecondaryButton("More ↓", onClick = { scope.launch { scrollState.animateScrollBy(300f) }; reportFocus.requestFocus() })
            SecondaryButton("↓ Bottom", onClick = { scope.launch { scrollState.animateScrollTo(scrollState.maxValue) }; reportFocus.requestFocus() })
        }
        if (BuildConfig.CRASH_REPORT_URL.startsWith("https://")) {
            SecondaryButton(if (submitting) "Sending diagnostics…" else "Send diagnostics report", onClick = { if (!submitting) showSubmitConfirmation = true })
        }
        submissionMessage?.let { Text(it, color = if (it.startsWith("Could not")) Color(0xFFFFA0A0) else Color(0xFFB8E6C1), fontSize = 12.sp, lineHeight = 17.sp) }
        Box(Modifier.fillMaxWidth().height(330.dp).background(Color(0xFF101018), RoundedCornerShape(12.dp)).border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(12.dp)).clip(RoundedCornerShape(12.dp)).focusRequester(reportFocus).focusable().onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) false else when (event.key) {
                Key.DirectionDown, Key.PageDown -> { scope.launch { scrollState.animateScrollBy(if (event.key == Key.PageDown) 360f else 180f) }; true }
                Key.DirectionUp, Key.PageUp -> { scope.launch { scrollState.animateScrollBy(if (event.key == Key.PageUp) -360f else -180f) }; true }
                else -> false
            }
        }) {
            Text(report, Modifier.fillMaxWidth().verticalScroll(scrollState).padding(16.dp), color = Color(0xFFECEAF4), fontSize = 13.sp, lineHeight = 19.sp)
        }
        Text("Focus the report box, then press Up or Down. Page Up/Down moves further.", color = TextMuted, fontSize = 11.sp, lineHeight = 16.sp)
    }
}

@Composable
private fun SignInPage(
    state: AccountState,
    onSignIn: (String, String) -> Unit,
    onSignOut: () -> Unit,
    onContinueGuest: () -> Unit,
    emailFocus: FocusRequester,
    passwordFocus: FocusRequester,
    submitFocus: FocusRequester,
    rememberedUsername: String = ""
) {
    var email by remember(rememberedUsername) { mutableStateOf(rememberedUsername) }
    var password by remember { mutableStateOf("") }
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        Row(
            Modifier.fillMaxWidth().widthIn(max = 1040.dp).heightIn(min = 320.dp)
                .background(SurfaceDark, RoundedCornerShape(20.dp))
                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(20.dp))
                .clip(RoundedCornerShape(20.dp))
        ) {
            Column(
                Modifier.weight(0.9f).padding(24.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.einthusantv_brand_banner),
                    contentDescription = "EinthusanTV",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth().height(76.dp)
                )
                Spacer(Modifier.height(12.dp))
                Text("YOUR CINEMA. YOUR ACCOUNT.", color = Color(0xFFFF8790), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                Text("A world of films,\nall in one place.", color = Color.White, fontSize = 25.sp, lineHeight = 30.sp, fontWeight = FontWeight.Black)
                Text("Sign in with your existing Einthusan account to access available playback features.", color = Color(0xFFD7C9CE), fontSize = 12.sp, lineHeight = 17.sp)
            }
            Column(
                Modifier.weight(1.1f).padding(horizontal = 26.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (state) {
                    is AccountState.SignedIn -> {
                        Text("ACCOUNT", color = Color(0xFFFF6972), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                        Text("You’re signed in" + (state.displayName?.let { " as $it" } ?: ""), color = Color(0xFF8DE6B2), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text("Your account session is stored securely on this device.", color = TextMuted, fontSize = 12.sp, lineHeight = 17.sp)
                        SecondaryButton("Sign out", onSignOut, focusRequester = emailFocus)
                    }
                    else -> {
                        Text("WATCH WITHOUT SIGNING IN", color = Color(0xFFFF6972), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                        PrimaryButton("Continue as Guest", onContinueGuest, modifier = Modifier.fillMaxWidth())
                        Text("Browse with SD/HD where available. My List and Continue Watching stay on this device. UHD and 4K are not included.", color = TextMuted, fontSize = 10.sp, lineHeight = 13.sp)
                        Text("OR SIGN IN", color = Color.White.copy(alpha = 0.72f), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                        if (rememberedUsername.isNotBlank()) {
                            Text("Your account is remembered on this TV. Enter your password to sign in again.", color = TextMuted, fontSize = 10.sp, lineHeight = 13.sp)
                        }
                        OutlinedTextField(
                            value = email, onValueChange = { email = it },
                            label = { Text("Email address", fontSize = 14.sp) }, singleLine = true,
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 18.sp),
                            modifier = Modifier.fillMaxWidth().height(68.dp).focusRequester(emailFocus),
                            shape = RoundedCornerShape(10.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFFFF5962), unfocusedBorderColor = Color.White.copy(alpha = 0.18f),
                                focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                                cursorColor = Color(0xFFFF5962), focusedContainerColor = Color(0xFF202020),
                                unfocusedContainerColor = Color(0xFF202020)
                            )
                        )
                        OutlinedTextField(
                            value = password, onValueChange = { password = it },
                            label = { Text("Password", fontSize = 14.sp) }, singleLine = true,
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 18.sp),
                            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth().height(68.dp).focusRequester(passwordFocus),
                            shape = RoundedCornerShape(10.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFFFF5962), unfocusedBorderColor = Color.White.copy(alpha = 0.18f),
                                focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                                cursorColor = Color(0xFFFF5962), focusedContainerColor = Color(0xFF202020),
                                unfocusedContainerColor = Color(0xFF202020)
                            )
                        )
                        if (state is AccountState.Error) Text(state.message, color = Color(0xFFFF8A9A), fontSize = 10.sp, lineHeight = 13.sp, maxLines = 2)
                        PrimaryButton(
                            if (state is AccountState.SigningIn) "Signing in…" else "Sign in",
                            { if (state !is AccountState.SigningIn && email.isNotBlank() && password.isNotBlank()) onSignIn(email.trim(), password) },
                            focusRequester = submitFocus
                        )
                    }
                }
            }
        }
    }
}
@Composable
private fun EmptyState(
    title: String, message: String, actionLabel: String? = null,
    onAction: (() -> Unit)? = null, actionFocusRequester: FocusRequester? = null
) {
    Column(Modifier.fillMaxWidth().background(SurfaceDark, RoundedCornerShape(13.dp)).padding(18.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text(message, color = TextMuted, fontSize = 12.sp, lineHeight = 18.sp)
        if (actionLabel != null && onAction != null) SecondaryButton(actionLabel, onAction, focusRequester = actionFocusRequester)
    }
}

@Composable
private fun PlayerScreen(
    movie: CatalogMovie,
    accountRepository: EinthusanAccountRepository,
    guestMode: Boolean,
    initialQuality: PlaybackRequest.Quality = PlaybackRequest.Quality.HD,
    resumePositionMs: Long = 0L,
    onProgress: (Long, Long, String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val player = remember(context) { ExoPlayer.Builder(context).build().apply { playWhenReady = false } }
    var playbackStatus by remember(movie.id) { mutableStateOf("Finding your stream…") }
    var playbackReady by remember(movie.id) { mutableStateOf(false) }
    var logoFillProgress by remember(movie.id) { mutableFloatStateOf(0.08f) }
    var quality by remember(movie.id) {
        mutableStateOf(
            if (guestMode && initialQuality in setOf(PlaybackRequest.Quality.AUTO, PlaybackRequest.Quality.UHD, PlaybackRequest.Quality.FOUR_K)) {
                if ("HD" in websiteQualityLabels(movie.qualityLabel)) PlaybackRequest.Quality.HD else PlaybackRequest.Quality.SD
            } else initialQuality
        )
    }
    var playerChromeVisible by remember(movie.id) { mutableStateOf(true) }
    DisposableEffect(player) {
        val readinessListener = object : androidx.media3.common.Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                playbackReady = playbackState == androidx.media3.common.Player.STATE_READY
                if (playbackReady) playbackStatus = "Playing"
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                playbackReady = false
                playbackStatus = error.message ?: "Unable to load this stream."
            }
        }
        player.addListener(readinessListener)
        onDispose {
            player.removeListener(readinessListener)
            if (player.duration > 0L) onProgress(player.currentPosition, player.duration, quality.name)
            player.release()
        }
    }

    // Keep one loading surface visible while stream resolution and preparation run.
    LaunchedEffect(playbackReady) {
        if (playbackReady) {
            logoFillProgress = 1f
        } else {
            while (logoFillProgress < 0.88f) {
                delay(180)
                logoFillProgress = (logoFillProgress + 0.008f).coerceAtMost(0.88f)
            }
        }
    }
    LaunchedEffect(player, quality) {
        while (true) {
            delay(8_000)
            if (player.duration > 0L && player.currentPosition > 0L) {
                onProgress(player.currentPosition, player.duration, quality.name)
            }
        }
    }

    // The app's own title/quality/status overlays are separate from Media3's controls.
    // Hide those overlays once playback starts so the film uses the full TV screen.
    LaunchedEffect(playbackStatus, playerChromeVisible) {
        if (playbackStatus.startsWith("Playing")) {
            delay(3500)
            playerChromeVisible = false
        }
    }

    LaunchedEffect(movie.id, quality) {
        player.stop()
        playbackReady = false
        logoFillProgress = 0.08f
        playbackStatus = "Finding your stream…"
        val playbackResult = movie.directPlaybackUrl?.let { url ->
            PlaybackResult.Ready(
                listOf(
                    PlaybackSource(
                        url = url,
                        label = movie.directPlaybackLabel ?: "Test stream",
                        mimeType = movie.directPlaybackMimeType,
                        headers = movie.directPlaybackHeaders
                    )
                )
            )
        } ?: run {
            // Keep the UI's 4K option and availability badges unchanged, but route
            // its actual playback through Einthusan's confirmed UHD watch-page flow.
            val resolverQuality = if (quality == PlaybackRequest.Quality.FOUR_K) {
                PlaybackRequest.Quality.UHD
            } else {
                quality
            }
            EinthusanPlaybackRepository(accountRepository).resolve(
                PlaybackRequest(
                    movie.einthusanId ?: movie.id.removePrefix("einthusan_"),
                    movie.language.lowercase(),
                    resolverQuality,
                    guestMode = guestMode
                )
            )
        }
        when (val result = playbackResult) {
            is PlaybackResult.Ready -> {
                val source = result.sources.first()
                val httpFactory = androidx.media3.datasource.DefaultHttpDataSource.Factory()
                    .setDefaultRequestProperties(source.headers)
                val dataSourceFactory = androidx.media3.datasource.DefaultDataSource.Factory(context, httpFactory)
                val mediaSource = androidx.media3.exoplayer.source.DefaultMediaSourceFactory(dataSourceFactory)
                    .createMediaSource(androidx.media3.common.MediaItem.fromUri(source.url))
                player.setMediaSource(mediaSource)
                player.prepare()
                if (resumePositionMs > 0L) player.seekTo(resumePositionMs)
                player.playWhenReady = true
                playbackStatus = "Loading video…"
            }
            is PlaybackResult.Unavailable -> playbackStatus = result.message
            is PlaybackResult.Failure -> playbackStatus = result.message
        }
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) playerChromeVisible = true
                false
            }
    ) {
        AndroidView(
            factory = { viewContext ->
                PlayerView(viewContext).apply {
                    this.player = player
                    setKeepContentOnPlayerReset(true)
                    useController = true
                    controllerAutoShow = true
                    keepScreenOn = true
                    contentDescription = "Video player for " + movie.title
                }
            },
            update = { it.player = player },
            modifier = Modifier.fillMaxSize()
        )
        if (!playbackReady) {
            Box(
                Modifier.fillMaxSize().background(Color(0xFF080615)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    val logo = painterResource(R.drawable.einthusantv_current_app_icon)
                    Image(painter = logo, contentDescription = "EinthusanTV", modifier = Modifier.size(156.dp), alpha = 0.18f)
                    Image(
                        painter = logo,
                        contentDescription = null,
                        modifier = Modifier.size(156.dp).drawWithContent {
                            clipRect(right = size.width * logoFillProgress) {
                                this@drawWithContent.drawContent()
                            }
                        }
                    )
                    Text(
                        if (playbackStatus.startsWith("Finding") || playbackStatus.startsWith("Loading")) playbackStatus else "Preparing video…",
                        color = Color.White.copy(alpha = 0.82f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
        if (playbackReady && playerChromeVisible) {
            Row(
                Modifier.align(Alignment.TopStart).fillMaxWidth().background(Color(0xCC10091A)).padding(horizontal = 28.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SecondaryButton("‹ Back", onBack)
                Spacer(Modifier.width(18.dp))
                Text(movie.title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                SecondaryButton("Quality: " + quality.name, {
                    quality = when (quality) {
                        PlaybackRequest.Quality.AUTO -> PlaybackRequest.Quality.SD
                        PlaybackRequest.Quality.SD -> PlaybackRequest.Quality.HD
                        PlaybackRequest.Quality.HD -> PlaybackRequest.Quality.UHD
                        PlaybackRequest.Quality.UHD -> PlaybackRequest.Quality.FOUR_K
                        PlaybackRequest.Quality.FOUR_K -> PlaybackRequest.Quality.AUTO
                    }
                })
            }
            Text(
                playbackStatus,
                Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Color(0xCC10091A)).padding(16.dp),
                color = Color(0xFFFFA9E5), fontSize = 11.sp, fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun NavButton(
    label: String, active: Boolean, onClick: () -> Unit,
    focusRequester: FocusRequester? = null, leftFocus: FocusRequester? = null,
    rightFocus: FocusRequester? = null, downFocus: FocusRequester? = null,
    onFocused: () -> Unit = {}
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.075f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "navFocusScale"
    )
    Button(
        onClick = onClick,
        modifier = Modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .then(if (label == "SETTINGS" || label == "PROFILE") Modifier.size(48.dp) else Modifier)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                shadowElevation = if (focused) 7f else 0f
                shape = if (label == "SETTINGS" || label == "PROFILE") CircleShape else RoundedCornerShape(10.dp)
                clip = false
            }
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) {
                    false
                } else {
                    val target = when (event.key) {
                        Key.DirectionLeft -> leftFocus
                        Key.DirectionRight -> rightFocus
                        Key.DirectionDown -> downFocus
                        else -> null
                    }
                    target?.let { requester ->
                        runCatching { requester.requestFocus(); true }.getOrDefault(false)
                    } ?: false
                }
            }
            // Use the filled focus state as the sole focus treatment. A second
            // modifier stroke on Material buttons creates a distracting double rim.
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .then(
                if ((label == "SETTINGS" || label == "PROFILE") && focused) Modifier.border(
                    width = 2.dp,
                    color = Color(0xFF43536A),
                    shape = CircleShape
                ) else Modifier
            ),
        colors = ButtonDefaults.buttonColors(
            // Settings is a floating circular icon: no rectangular button fill.
            // Focus is shown by a subtle circular outline in the same grey-blue
            // used by the surrounding navigation treatment.
            containerColor = if (label == "SETTINGS" || label == "PROFILE") Color.Transparent
                else if (focused) Color(0xFF43536A) else Color(0xFF242A33),
            contentColor = Color.White
        ),
        shape = if (label == "SETTINGS") CircleShape else RoundedCornerShape(10.dp),
        contentPadding = if (label == "SETTINGS" || label == "PROFILE") PaddingValues(0.dp)
            else PaddingValues(horizontal = 12.dp, vertical = 6.dp)
    ) {
        if (label == "SETTINGS" || label == "PROFILE") {
            Canvas(Modifier.size(29.dp)) {
                val stroke = if (label == "PROFILE") Color(0xFFFF424D) else Color(0xFF9AA4B2)
                val center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
                if (label == "PROFILE") {
                    drawCircle(color = stroke, radius = size.minDimension / 2f - 1.5.dp.toPx(),
                        style = Stroke(width = if (focused) 2.8.dp.toPx() else 2.2.dp.toPx()))
                    drawCircle(color = Color.White, radius = size.minDimension * 0.13f,
                        center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height * 0.36f))
                    drawRoundRect(color = Color.White,
                        topLeft = androidx.compose.ui.geometry.Offset(size.width * 0.27f, size.height * 0.57f),
                        size = androidx.compose.ui.geometry.Size(size.width * 0.46f, size.height * 0.25f),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.width * 0.18f, size.width * 0.18f))
                } else {
                    drawCircle(stroke, radius = size.minDimension * 0.30f, style = Stroke(width = 3.dp.toPx()))
                    for (angle in 0 until 8) {
                        val radians = Math.toRadians(angle * 45.0)
                        val inner = size.minDimension * 0.31f
                        val outer = size.minDimension * 0.46f
                        drawLine(stroke,
                            androidx.compose.ui.geometry.Offset(center.x + kotlin.math.cos(radians).toFloat() * inner, center.y + kotlin.math.sin(radians).toFloat() * inner),
                            androidx.compose.ui.geometry.Offset(center.x + kotlin.math.cos(radians).toFloat() * outer, center.y + kotlin.math.sin(radians).toFloat() * outer),
                            strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
                    }
                    drawCircle(stroke, radius = size.minDimension * 0.10f)
                }
            }
        } else {
            Text(label, fontSize = 10.sp, fontWeight = if (focused) FontWeight.ExtraBold else FontWeight.Bold, letterSpacing = 0.35.sp)
        }
    }
}

@Composable
private fun ChoiceChip(label: String, active: Boolean, onClick: () -> Unit, focusRequester: FocusRequester? = null) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.085f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 360f),
        label = "filterFocusScale"
    )
    Button(
        onClick = onClick,
        modifier = Modifier.height(42.dp)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                shadowElevation = if (focused) 13f else 0f
                shape = RoundedCornerShape(11.dp)
                clip = false
            }
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = when {
                    focused -> Color.White
                    active -> Color(0xFFFF5962)
                    else -> Color.White.copy(alpha = 0.035f)
                },
                shape = RoundedCornerShape(11.dp)
            )
            .onFocusChanged { focused = it.isFocused },
        shape = RoundedCornerShape(11.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = when {
                active && focused -> Color(0xFFFF303B)
                active -> Purple
                focused -> Color(0xFF484848)
                else -> SurfaceRaised
            },
            contentColor = Color.White
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
    ) { Text(label, fontSize = 11.sp, fontWeight = if (active || focused) FontWeight.Bold else FontWeight.SemiBold) }
}
@Composable
private fun LanguageTile(
    englishName: String,
    nativeName: String?,
    selected: Boolean,
    onClick: () -> Unit,
    focusRequester: FocusRequester? = null,
    modifier: Modifier = Modifier
) {
    var focused by remember(englishName) { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier = modifier.height(66.dp)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .graphicsLayer {
                val scale = if (focused) 1.045f else 1f
                scaleX = scale
                scaleY = scale
                shadowElevation = if (focused) 18f else 0f
            }
            .clip(shape)
            .background(if (selected) Color(0xFF30343A) else Color(0xFF202326))
            .border(
                width = when {
                    focused -> 5.dp
                    selected -> 2.dp
                    else -> 1.dp
                },
                color = when {
                    focused -> Color.White
                    selected -> Color(0xFFFF6972)
                    else -> Color.White.copy(alpha = 0.10f)
                },
                shape = shape
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .focusable()
            .padding(horizontal = 7.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            englishName,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
        if (nativeName != null) {
            Spacer(Modifier.height(3.dp))
            Text(
                nativeName,
                color = Color(0xFFFF6972),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun PopularityPeriodChip(
    label: String,
    active: Boolean,
    focusRequester: FocusRequester? = null,
    onClick: () -> Unit
) {
    var focused by remember(label) { mutableStateOf(false) }
    val shape = RoundedCornerShape(5.dp)
    val background = when {
        active && focused -> Color(0xFFFF303B)
        active -> Purple
        focused -> Color(0xFF484848)
        else -> SurfaceRaised
    }
    // Use a compact, exact-size focus target instead of Material Button's
    // minimum interactive height, which makes the focus border look detached.
    Box(
        modifier = Modifier
            .height(18.dp)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .clip(shape)
            .background(background, shape)
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = when {
                    focused -> Color.White
                    active -> Color(0xFFFF5962)
                    else -> Color.White.copy(alpha = 0.08f)
                },
                shape = shape
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .focusable(),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            modifier = Modifier.fillMaxWidth().align(Alignment.Center).padding(horizontal = 5.dp),
            color = Color.White,
            fontSize = 7.sp,
            lineHeight = 8.sp,
            fontWeight = if (active || focused) FontWeight.Bold else FontWeight.SemiBold,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            maxLines = 1
        )
    }
}

@Composable
private fun PrimaryButton(
    label: String, onClick: () -> Unit, compact: Boolean = false,
    focusRequester: FocusRequester? = null, leftFocus: FocusRequester? = null, rightFocus: FocusRequester? = null,
    tightFocus: Boolean = false,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused && !tightFocus) 1.06f else 1f,
        animationSpec = spring(dampingRatio = 0.76f, stiffness = 480f),
        label = "primaryButtonFocusScale"
    )
    Button(
        onClick = onClick,
        modifier = modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .then(if (tightFocus) Modifier else Modifier.border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) Color.White else Color.Transparent,
                shape = RoundedCornerShape(9.dp)
            ))
            .onFocusChanged { focused = it.isFocused },
        colors = ButtonDefaults.buttonColors(containerColor = Magenta, contentColor = Color.White),
        shape = RoundedCornerShape(9.dp),
        border = if (tightFocus && focused) androidx.compose.foundation.BorderStroke(2.dp, Color.White) else null,
        contentPadding = PaddingValues(horizontal = if (compact) 9.dp else 17.dp, vertical = if (compact) 3.dp else 8.dp)
    ) { Text(label, fontSize = if (compact) 10.sp else 12.sp, fontWeight = FontWeight.Bold) }
}

@Composable
private fun SecondaryButton(
    label: String, onClick: () -> Unit, compact: Boolean = false,
    focusRequester: FocusRequester? = null, leftFocus: FocusRequester? = null, rightFocus: FocusRequester? = null,
    tightFocus: Boolean = false,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused && !tightFocus) 1.045f else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 500f),
        label = "secondaryButtonFocusScale"
    )
    Button(
        onClick = onClick,
        modifier = modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .then(if (tightFocus) Modifier else Modifier.border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) Color.White else Color.Transparent,
                shape = RoundedCornerShape(9.dp)
            ))
            .onFocusChanged { focused = it.isFocused },
        colors = ButtonDefaults.buttonColors(
            containerColor = if (focused) Color(0xFF454545) else SurfaceRaised,
            contentColor = Color.White
        ),
        shape = RoundedCornerShape(9.dp),
        border = if (tightFocus && focused) androidx.compose.foundation.BorderStroke(2.dp, Color.White) else null,
        contentPadding = PaddingValues(horizontal = if (compact) 9.dp else 15.dp, vertical = if (compact) 3.dp else 8.dp)
    ) { Text(label, fontSize = if (compact) 10.sp else 12.sp, fontWeight = FontWeight.SemiBold) }
}
