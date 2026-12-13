package tv.einthusan.benchmark

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.widget.*
import org.json.JSONObject
import org.jsoup.Jsoup
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.Collections
import java.util.Random
import java.util.concurrent.Executors
import kotlin.concurrent.thread
import kotlin.math.ceil
import kotlin.system.measureNanoTime

/** Isolated opt-in benchmark. No production app classes are imported or invoked. */
class BenchmarkActivity : Activity() {
    private lateinit var output: TextView
    private lateinit var runButton: Button
    private lateinit var reportScroll: ScrollView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(28, 20, 28, 20); gravity = Gravity.CENTER_HORIZONTAL }
        root.addView(TextView(this).apply { text = "Einthusan catalogue lookup benchmark"; textSize = 23f })
        root.addView(TextView(this).apply {
            text = "Standalone test. Downloads the approved snapshot, checks official result-listing pages across languages, and makes at most 30 official requests total (listing pages plus watch pages). Nothing runs until you press Start."
            textSize = 15f; setPadding(0, 12, 0, 16)
        })
        runButton = Button(this).apply { text = "Start benchmark (up to 30 live requests)"; setOnClickListener { startBenchmark() } }
        root.addView(runButton)
        root.addView(TextView(this).apply {
            text = "Results: use the remote's UP/DOWN arrows to scroll."
            textSize = 12f
            setPadding(0, 4, 0, 6)
        })
        output = TextView(this).apply {
            textSize = 14f
            setTextIsSelectable(false)
            isFocusable = false
            text = "Ready. Connect the TV to the internet, then start the test."
            setPadding(4, 4, 12, 16)
        }
        reportScroll = ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = true
            isFocusable = true
            isFocusableInTouchMode = true
            descendantFocusability = android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS
            addView(output, android.view.ViewGroup.LayoutParams(-1, -2))
            setOnKeyListener { _, keyCode, event ->
                if (event.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener false
                val distance = maxOf(120, height / 2)
                when (keyCode) {
                    KeyEvent.KEYCODE_DPAD_DOWN -> { smoothScrollBy(0, 90); true }
                    KeyEvent.KEYCODE_DPAD_UP -> { smoothScrollBy(0, -90); true }
                    KeyEvent.KEYCODE_PAGE_DOWN -> { smoothScrollBy(0, distance); true }
                    KeyEvent.KEYCODE_PAGE_UP -> { smoothScrollBy(0, -distance); true }
                    KeyEvent.KEYCODE_MOVE_HOME -> { smoothScrollTo(0, 0); true }
                    KeyEvent.KEYCODE_MOVE_END -> { smoothScrollTo(0, output.bottom); true }
                    else -> false
                }
            }
        }
        root.addView(reportScroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
    }

    private fun startBenchmark() {
        runButton.isEnabled = false
        output.text = "Downloading audit snapshot…"
        thread(name = "catalogue-benchmark") {
            val report = runCatching { executeBenchmark() }.getOrElse { "Benchmark failed: ${it.javaClass.simpleName}: ${it.message}" }
            runOnUiThread {
                output.text = report
                runButton.isEnabled = true
                reportScroll.post { reportScroll.scrollTo(0, 0); reportScroll.requestFocus() }
            }
        }
    }

    private data class Sample(val id: String, val language: String, val title: String)
    private data class Legacy(val ms: Double, val ok: Boolean, val year: Boolean, val poster: Boolean, val trailer: Boolean)
    private data class ListingCheck(val language: String, val alpha: String, val keys: Set<String>, val ms: Double, val ok: Boolean, val error: String)
    private data class ScanResult(
        val schemaVersion: Int,
        val recordCount: Int,
        val elapsedMs: Double,
        val uniquePairCount: Int,
        val duplicatePairCount: Int,
        val uniqueMovieIdCount: Int,
        val perLanguageCounts: Map<String, Int>
    )

    private fun executeBenchmark(): String {
        val snapshotFile = java.io.File(cacheDir, "catalogue-benchmark-snapshot.json")
        val startSnapshot = System.nanoTime()
        val connection = (URL(SNAPSHOT_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000; readTimeout = 45_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "EinthusanTV-Catalogue-Benchmark/1.0")
        }
        try {
            val status = connection.responseCode
            check(status in 200..299) { "Snapshot HTTP $status" }
            connection.inputStream.use { input ->
                java.io.FileOutputStream(snapshotFile).use { output -> input.copyTo(output) }
            }
        } finally { connection.disconnect() }
        val downloadMs = (System.nanoTime() - startSnapshot) / 1_000_000.0
        check(snapshotFile.length() > 0L) { "Downloaded snapshot is empty" }

        // Parse incrementally and use deterministic reservoir sampling per language.
        // This avoids the previous first-30 bias (which selected Bengali only).
        val reservoirs = LinkedHashMap<String, MutableList<Sample>>()
        val languageSeen = HashMap<String, Int>()
        val sampledPairs = HashSet<String>()
        val random = Random(SAMPLE_SEED)
        val firstPass = scanRecords(snapshotFile) { id, lang, title ->
            if (id.isNotBlank() && lang.isNotBlank()) {
                val normalizedLanguage = lang.trim().lowercase(Locale.ROOT)
                val key = pairKey(id, normalizedLanguage)
                if (sampledPairs.add(key)) {
                    val bucket = reservoirs.getOrPut(normalizedLanguage) { ArrayList() }
                    val seenInLanguage = (languageSeen[normalizedLanguage] ?: 0) + 1
                    languageSeen[normalizedLanguage] = seenInLanguage
                    val candidate = Sample(id.trim(), lang.trim(), title.ifBlank { id })
                    if (bucket.size < PER_LANGUAGE_RESERVOIR) {
                        bucket += candidate
                    } else {
                        val replacement = random.nextInt(seenInLanguage)
                        if (replacement < PER_LANGUAGE_RESERVOIR) bucket[replacement] = candidate
                    }
                }
            }
        }
        check(firstPass.schemaVersion == 1) { "Unsupported snapshot schema" }
        val samples = ArrayList<Sample>(SAMPLE_SIZE)
        val orderedLanguages = reservoirs.keys.sorted()
        var round = 0
        while (samples.size < SAMPLE_SIZE && orderedLanguages.any { (reservoirs[it]?.size ?: 0) > round }) {
            orderedLanguages.forEach { language ->
                reservoirs[language]?.getOrNull(round)?.let { if (samples.size < SAMPLE_SIZE) samples += it }
            }
            round++
        }
        check(samples.isNotEmpty()) { "No usable movie/language pairs in snapshot" }

        // Independently fetch one official result-listing page per language.
        // These pages, not the snapshot, supply the records used for this cross-check.
        val listingChecks = fetchOfficialListingChecks(samples)
        val officialListingKeys = listingChecks.filter { it.ok }.flatMap { it.keys }.toSet()
        val listingMatchedKeys = HashSet<String>()

        // Scan the snapshot once, checking both its own sample and independent official listing rows.
        val wantedKeys = samples.map { pairKey(it.id, it.language) }.toHashSet()
        val matchedKeys = HashSet<String>()
        val lookupStart = System.nanoTime()
        val secondPass = scanRecords(snapshotFile) { id, lang, _ ->
            val key = pairKey(id, lang)
            if (wantedKeys.contains(key)) matchedKeys += key
            if (officialListingKeys.contains(key)) listingMatchedKeys += key
        }
        val auditScanMs = (System.nanoTime() - lookupStart) / 1_000_000.0
        val auditMatchFlags = samples.map { matchedKeys.contains(pairKey(it.id, it.language)) }
        val matched = auditMatchFlags.count { it }
        val auditLookupTimes = samples.map {
            val t = System.nanoTime()
            matchedKeys.contains(pairKey(it.id, it.language))
            (System.nanoTime() - t) / 1_000_000.0
        }

        // Legacy path: explicit, bounded GET of the official movie watch page.
        val legacy = Collections.synchronizedMap(mutableMapOf<String, Legacy>())
        val liveSamples = samples.take(LEGACY_REQUEST_LIMIT)
        val pool = Executors.newFixedThreadPool(3)
        try {
            val tasks = liveSamples.map { sample -> pool.submit {
                val started = System.nanoTime()
                runCatching { legacyFetch(sample) }.fold(
                    { parsed -> legacy["${sample.id}|${sample.language}"] = Legacy((System.nanoTime()-started)/1_000_000.0, true, parsed.first, parsed.second, parsed.third) },
                    { legacy["${sample.id}|${sample.language}"] = Legacy((System.nanoTime()-started)/1_000_000.0, false, false, false, false) }
                )
            } }
            tasks.forEach { it.get() }
        } finally { pool.shutdownNow() }

        val oldTimes = samples.mapNotNull { legacy["${it.id}|${it.language}"]?.ms }
        val auditAvg = auditLookupTimes.average()
        val oldAvg = oldTimes.average()
        val runtime = Runtime.getRuntime()
        val heapUsedMb = (runtime.totalMemory() - runtime.freeMemory()) / (1024.0 * 1024.0)
        val lines = mutableListOf<String>()
        lines += "BENCHMARK COMPLETE"
        lines += "Snapshot file: ${snapshotFile.length() / 1024} KB | records: ${firstPass.recordCount} | unique ID/language pairs: ${firstPass.uniquePairCount}"
        lines += "Global unique movie IDs: ${firstPass.uniqueMovieIdCount} | repeated ID/language rows: ${firstPass.duplicatePairCount}"
        lines += "Sample: ${samples.size} pairs across ${samples.map { it.language.lowercase(Locale.ROOT) }.distinct().size} languages (stratified, deterministic)"
        lines += "Per-language catalogue counts: " + firstPass.perLanguageCounts.toSortedMap().entries.joinToString(" | ") { "${it.key}=${it.value}" }
        lines += "Snapshot download: ${fmt(downloadMs)} ms"
        lines += "Streaming JSON parse + stratified sample selection: ${fmt(firstPass.elapsedMs)} ms"
        lines += "Approx. heap in use after benchmark: ${fmt(heapUsedMb)} MB (point-in-time JVM reading, not peak)"
        lines += ""
        lines += "OFFICIAL RESULT-LISTING CROSS-CHECK (one first-page request per sampled language)"
        lines += "Listing pages succeeded: ${listingChecks.count { it.ok }} / ${listingChecks.size} | official listing rows: ${officialListingKeys.size}"
        lines += "Official listing rows found in snapshot: ${listingMatchedKeys.size} / ${officialListingKeys.size}"
        listingChecks.forEach { check ->
            lines += "${check.language} | filter ${check.alpha} | ${if (check.ok) "HTTP OK" else "FAILED"} | rows ${check.keys.size} | ${fmt(check.ms)} ms${if (check.error.isNotBlank()) " | ${check.error}" else ""}"
        }
        if (officialListingKeys.isNotEmpty() && listingMatchedKeys.size != officialListingKeys.size) {
            lines += "OFFICIAL LISTING ROWS MISSING FROM SNAPSHOT:"
            (officialListingKeys - listingMatchedKeys).sorted().forEach { lines += it }
        }
        lines += ""
        lines += "AUDIT SNAPSHOT LOOKUP (streaming full-catalogue scan + small in-memory sample index)"
        lines += "Matches: $matched / ${samples.size}"
        lines += "Self-consistency: ${if (matched == samples.size) "PASS" else "CHECK REQUIRED"} (sample records are selected from this same snapshot)"
        lines += "Full streaming scan: ${fmt(auditScanMs)} ms"
        lines += "Indexed sample lookup average ${fmt(auditAvg)} ms | median ${fmt(pct(auditLookupTimes,.5))} ms | p95 ${fmt(pct(auditLookupTimes,.95))} ms"
        lines += ""
        lines += "OFFICIAL WATCH-PAGE COMPARISON (max 3 concurrent)"
        lines += "Successful HTTP/parse: ${legacy.values.count { it.ok }} / ${liveSamples.size}"
        lines += "Year found: ${legacy.values.count { it.year }} | poster found: ${legacy.values.count { it.poster }} | trailer found: ${legacy.values.count { it.trailer }}"
        lines += "Average ${fmt(oldAvg)} ms | median ${fmt(pct(oldTimes,.5))} ms | p95 ${fmt(pct(oldTimes,.95))} ms"
        lines += ""
        lines += "Official requests attempted: ${listingChecks.size + liveSamples.size} total (${listingChecks.size} result-listing + ${liveSamples.size} watch-page; max 30)"
        lines += ""
        lines += "PER MOVIE/LANGUAGE"
        samples.forEachIndexed { index, s ->
            val old = legacy["${s.id}|${s.language}"]
            val auditStatus = if (auditMatchFlags[index]) "AUDIT MATCH" else "AUDIT NO MATCH"
            lines += "${s.language} | ${s.title} | ${s.id} | $auditStatus | audit lookup ${fmt(auditLookupTimes[index])} ms | live ${old?.let { fmt(it.ms) } ?: "n/a"} ms | ${if (old?.ok == true) "OK" else "FAILED"}"
        }
        if (matched != samples.size) {
            lines += ""
            lines += "UNMATCHED SAMPLE KEYS (ID case preserved; language comparison case-insensitive)"
            samples.filterIndexed { index, _ -> !auditMatchFlags[index] }.forEach { s ->
                lines += "ID=${s.id} | language=${s.language} | title=${s.title}"
            }
        }
        lines += ""
        lines += "Audit uses a memory-light streaming scan; full scan time is separate from tiny in-memory lookups. Official listing checks compare first-page rows for one selected filter per language; they are independent spot-checks, not proof of full catalogue completeness. Watch-page timing includes network + HTML parsing. Snapshot sample selection is stratified and deterministic. Results depend on network and Einthusan response time."
        return lines.joinToString("\n")
    }

    private fun pairKey(id: String, language: String): String = id.trim() + "|" + language.trim().lowercase(Locale.ROOT)

    private fun scanRecords(file: java.io.File, onRecord: (String, String, String) -> Unit): ScanResult {
        var schemaVersion = -1
        var recordCount = 0
        val uniquePairs = HashSet<String>()
        val uniqueMovieIds = HashSet<String>()
        val languageCounts = HashMap<String, Int>()
        var duplicatePairs = 0
        val started = System.nanoTime()
        java.io.FileInputStream(file).use { stream ->
            android.util.JsonReader(java.io.InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                reader.isLenient = false
                reader.beginObject()
                while (reader.hasNext()) {
                    when (reader.nextName()) {
                        "schema_version" -> schemaVersion = reader.nextInt()
                        "records" -> {
                            reader.beginArray()
                            while (reader.hasNext()) {
                                var id = ""
                                var language = ""
                                var title = ""
                                reader.beginObject()
                                while (reader.hasNext()) {
                                    when (reader.nextName()) {
                                        "movie_id" -> id = readJsonString(reader)
                                        "language" -> language = readJsonString(reader)
                                        "title" -> title = readJsonString(reader)
                                        else -> reader.skipValue()
                                    }
                                }
                                reader.endObject()
                                recordCount++
                                if (id.isNotBlank() && language.isNotBlank()) {
                                    val normalizedLanguage = language.trim().lowercase(Locale.ROOT)
                                    val normalizedId = id.trim()
                                    val isNewPair = uniquePairs.add(pairKey(normalizedId, normalizedLanguage))
                                    if (!isNewPair) duplicatePairs++
                                    uniqueMovieIds.add(normalizedId)
                                    if (isNewPair) languageCounts[normalizedLanguage] = (languageCounts[normalizedLanguage] ?: 0) + 1
                                    onRecord(normalizedId, language.trim(), title)
                                }
                            }
                            reader.endArray()
                        }
                        else -> reader.skipValue()
                    }
                }
                reader.endObject()
            }
        }
        return ScanResult(
            schemaVersion, recordCount, (System.nanoTime() - started) / 1_000_000.0,
            uniquePairs.size, duplicatePairs, uniqueMovieIds.size, languageCounts.toSortedMap()
        )
    }

    private fun readJsonString(reader: android.util.JsonReader): String {
        return when (reader.peek()) {
            android.util.JsonToken.STRING, android.util.JsonToken.NUMBER -> reader.nextString()
            android.util.JsonToken.NULL -> { reader.nextNull(); "" }
            else -> { reader.skipValue(); "" }
        }
    }

    private fun fetchOfficialListingChecks(samples: List<Sample>): List<ListingCheck> {
        val byLanguage = samples.groupBy { it.language.lowercase(Locale.ROOT) }
        val pool = Executors.newFixedThreadPool(3)
        return try {
            val tasks = byLanguage.entries.map { (language, entries) ->
                val title = entries.first().title.trim()
                val first = title.firstOrNull()?.uppercaseChar()
                val alpha = if (first != null && first in 'A'..'Z') first.toString() else "#"
                pool.submit<ListingCheck> { officialListingCheck(language, alpha) }
            }
            tasks.map { it.get() }
        } finally {
            pool.shutdownNow()
        }
    }

    private fun officialListingCheck(language: String, alpha: String): ListingCheck {
        val encodedLanguage = java.net.URLEncoder.encode(language, "UTF-8")
        val query = if (alpha == "#") {
            "lang=$encodedLanguage&find=Numbers"
        } else {
            "lang=$encodedLanguage&find=Alphabets&alpha=$alpha"
        }
        val url = "https://einthusan.tv/movie/results/?$query"
        val started = System.nanoTime()
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000
            readTimeout = 20_000
            instanceFollowRedirects = true
            setRequestProperty("Accept", "text/html,application/xhtml+xml")
            setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36")
        }
        return try {
            val status = connection.responseCode
            check(status in 200..299) { "HTTP $status" }
            val html = connection.inputStream.bufferedReader().use { it.readText() }
            val document = Jsoup.parse(html, url)
            val keys = document.select("a[href*='/watch/']").mapNotNull { link ->
                val href = link.absUrl("href")
                val id = Regex("/watch/([^/?#]+)/?").find(href)?.groupValues?.getOrNull(1)
                if (id.isNullOrBlank()) null else pairKey(id, language)
            }.toSet()
            check(keys.isNotEmpty()) { "No movie links found on official result page" }
            ListingCheck(language, alpha, keys, (System.nanoTime() - started) / 1_000_000.0, true, "")
        } catch (error: Exception) {
            ListingCheck(language, alpha, emptySet(), (System.nanoTime() - started) / 1_000_000.0, false, "${error.javaClass.simpleName}: ${error.message ?: "request failed"}")
        } finally {
            connection.disconnect()
        }
    }

    private fun legacyFetch(s: Sample): Triple<Boolean,Boolean,Boolean> {
        val url = "https://einthusan.tv/movie/watch/${s.id}/?lang=${s.language}"
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod="GET"; connectTimeout=12_000; readTimeout=20_000; instanceFollowRedirects=true
            setRequestProperty("Accept","text/html,application/xhtml+xml")
            setRequestProperty("User-Agent","Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36")
        }
        val html = try { val status=c.responseCode; if(status !in 200..299) error("HTTP $status"); c.inputStream.bufferedReader().use { it.readText() } } finally { c.disconnect() }
        val doc=Jsoup.parse(html,url); val text=doc.text()
        val year=Regex("\\b(19|20)\\d{2}\\b").containsMatchIn(text)
        val poster=!doc.selectFirst("meta[property=og:image]")?.attr("content").isNullOrBlank() || doc.select("img[src]").any { it.absUrl("src").startsWith("http") }
        val trailer=Regex("(?i)(youtube\\.com/embed/|youtu\\.be/|youtube\\.com/watch\\?v=)").containsMatchIn(html)
        return Triple(year,poster,trailer)
    }

    private fun pct(values:List<Double>,p:Double):Double { if(values.isEmpty()) return 0.0; val s=values.sorted(); return s[(ceil(p*s.size).toInt()-1).coerceIn(0,s.lastIndex)] }
    private fun fmt(v:Double)=String.format(Locale.US,"%.2f",v)
    companion object {
        private const val SAMPLE_SIZE=30
        private const val PER_LANGUAGE_RESERVOIR=4
        private const val LEGACY_REQUEST_LIMIT=22
        private const val SAMPLE_SEED=20261213L
        private const val SNAPSHOT_URL="https://raw.githubusercontent.com/Vijaye82/EinthusanTV/feature/live-artwork-service/catalogue/current/catalogue.json"
    }
}
