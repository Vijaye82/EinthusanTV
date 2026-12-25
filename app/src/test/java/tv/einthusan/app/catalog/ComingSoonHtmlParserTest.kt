package tv.einthusan.app.catalog

import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ComingSoonHtmlParserTest {
    private val repository = EinthusanCatalogRepository(baseUrl = "https://catalogue.example.test")

    private val html = """
        <html><body>
          <h2>Comingsoon</h2>
          <p>Page 1 of 1 (2 results)</p>
          <section id="UIMovieSummary"><ul>
            <li>
              <div class="block1"><a data-disabled="true" href="#"><img src="//cdn2.einthusan.io/etv/s3/moviecovers/abc-1234.jpg"></a></div>
              <div class="block2">
                <a class="title" href="#"><h3>Udumbanchola Vision</h3><span class="dubbed">Dubbed</span></a>
                <div class="info"><p>2026 <span>Tamil</span></p><p class="cc">Subtitle</p></div>
                <p class="synopsis">A young man takes over a cable channel.</p>
              </div>
              <div class="block3"><div class="extras">
                <a href="https://en.wikipedia.org/wiki/Example">Wiki</a>
                <a href="https://www.youtube.com/watch?v=zi7-R7kiUHk">Trailer</a>
              </div></div>
            </li>
            <li>
              <div class="block1"><a data-disabled="true" href="#"><img src="//cdn2.einthusan.io/etv/s3/etc/img/default-img.png"></a></div>
              <div class="block2">
                <a class="title" href="#"><h3>Iruttarai</h3></a>
                <div class="info"><p>2026 <span>Tamil</span></p><p class="cc">Subtitle</p></div>
                <p class="synopsis">A horror game unleashes a spirit.</p>
              </div>
              <div class="block3"><div class="extras">
                <a data-disabled="true">Wiki</a>
                <a href="https://www.youtube.com/watch?v=8trwfbSGB34">Trailer</a>
              </div></div>
            </li>
          </ul></section>
        </body></html>
    """.trimIndent()

    @Test
    fun parsesComingSoonCardsWithoutWatchLinks() {
        val document = Jsoup.parse(html, "https://einthusan.tv/movie/results/?find=ComingSoon&lang=tamil")
        assertTrue(document.select("a[href]").none { it.attr("href").contains("/watch/") })

        val movies = repository.parseComingSoonMovies(
            document,
            "https://einthusan.tv/movie/results/?find=ComingSoon&lang=tamil",
            "tamil"
        )

        assertEquals(2, movies.size)
        val dubbed = movies[0]
        assertEquals("Udumbanchola Vision", dubbed.title)
        assertEquals("Tamil", dubbed.language)
        assertEquals(2026, dubbed.year)
        assertTrue(dubbed.isDubbed)
        assertTrue(dubbed.hasSubtitles)
        assertEquals("A young man takes over a cable channel.", dubbed.synopsis)
        assertEquals("https://cdn2.einthusan.io/etv/s3/moviecovers/abc-1234.jpg", dubbed.posterUrl)
        assertEquals("zi7-R7kiUHk", dubbed.trailerId)
        assertNull(dubbed.einthusanId)
        assertTrue(dubbed.id.startsWith("comingsoon_tamil_"))

        val plain = movies[1]
        assertEquals("Iruttarai", plain.title)
        assertFalse(plain.isDubbed)
        assertTrue(plain.hasSubtitles)
        assertNull(plain.posterUrl)
        assertEquals("8trwfbSGB34", plain.trailerId)
    }

    @Test
    fun parsesAvailableCardsWhenTotalResultsSpanMultiplePages() {
        val multiPageHtml = html.replace("(2 results)", "(8 results)")
        val url = "https://einthusan.tv/movie/results/?find=ComingSoon&lang=tamil"
        val movies = repository.parseComingSoonMovies(Jsoup.parse(multiPageHtml, url), url, "tamil")

        // The page contains only its local cards; the displayed result count is
        // the total across all pages and must not be used as a page-local minimum.
        assertEquals(2, movies.size)
    }

    @Test
    fun comingSoonIdentityIsStableAcrossRefreshes() {
        val url = "https://einthusan.tv/movie/results/?find=ComingSoon&lang=tamil"
        val first = repository.parseComingSoonMovies(Jsoup.parse(html, url), url, "tamil")
        val second = repository.parseComingSoonMovies(Jsoup.parse(html, url), url, "tamil")
        assertEquals(first.map { it.id }, second.map { it.id })
        assertNotNull(first.first().trailerId)
    }
}
