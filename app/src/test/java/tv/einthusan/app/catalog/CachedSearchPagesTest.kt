package tv.einthusan.app.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CachedSearchPagesTest {
    private val movie = Movie(
        id = "einthusan_12345",
        einthusanId = "12345",
        title = "Jailer 2",
        language = "Tamil",
        year = 2026,
        posterUrl = "https://example.test/jailer2.jpg",
        qualityLabel = "4K",
        isDubbed = true,
        hasSubtitles = true
    )

    @Test
    fun freshCachedYearResultsKeepQualityMetadata() {
        val cached = CachedSearchPages(
            pageCount = 1,
            expectedCount = 1,
            pages = mapOf(1 to listOf(movie)),
            savedAtMs = 10_000L
        )

        val displayed = cached.moviesForDisplay(1..1, nowMs = 20_000L, qualityMetadataMaxAgeMs = 86_400_000L)

        assertEquals("4K", displayed.single().qualityLabel)
        assertEquals(true, displayed.single().isDubbed)
        assertEquals(true, displayed.single().hasSubtitles)
    }

    @Test
    fun expiredCachedYearResultsKeepCardsButSuppressStaleQualityMetadata() {
        val cached = CachedSearchPages(
            pageCount = 1,
            expectedCount = 1,
            pages = mapOf(1 to listOf(movie)),
            savedAtMs = 1_000L
        )

        val displayed = cached.moviesForDisplay(1..1, nowMs = 90_000_000L, qualityMetadataMaxAgeMs = 86_400_000L)

        assertEquals("Jailer 2", displayed.single().title)
        assertEquals(2026, displayed.single().year)
        assertEquals(movie.posterUrl, displayed.single().posterUrl)
        assertNull(displayed.single().qualityLabel)
        assertEquals(false, displayed.single().isDubbed)
        assertEquals(false, displayed.single().hasSubtitles)
    }

    @Test
    fun expiredMetadataIsLimitedToRequestedPages() {
        val other = movie.copy(id = "einthusan_67890", title = "Other movie")
        val cached = CachedSearchPages(
            pageCount = 2,
            expectedCount = 2,
            pages = mapOf(1 to listOf(movie), 2 to listOf(other)),
            savedAtMs = 1_000L
        )

        val displayed = cached.moviesForDisplay(2..2, nowMs = 90_000_000L, qualityMetadataMaxAgeMs = 86_400_000L)

        assertEquals("Other movie", displayed.single().title)
        assertNull(displayed.single().qualityLabel)
    }
}
