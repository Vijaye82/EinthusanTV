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
            text = "Standalone test. Downloads the approved snapshot, then checks up to 30 movie-ID/language pairs against it and makes at most 30 official Einthusan watch-page requests for the legacy comparison. Nothing runs until you press Start."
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

        // Parse the downloaded file incrementally. Never create a giant String or JSONObject tree.
        val samples = ArrayList<Sample>()
        val seen = HashSet<String>()
        val firstPass = scanRecords(snapshotFile) { id, lang, title ->
            val key = pairKey(id, lang)
            if (id.isNotBlank() && lang.isNotBlank() && seen.add(key) && samples.size < SAMPLE_SIZE) {
                samples += Sample(id, lang, title.ifBlank { id })
            }
        }
        check(firstPass.schemaVersion == 1) { "Unsupported snapshot schema" }
        check(samples.isNotEmpty()) { "No usable movie/language pairs in snapshot" }

        // Scan the file once more, retaining only matches for the small sample.
        // Language matching is case-insensitive, just like the production comparison.
        val wantedKeys = samples.map { pairKey(it.id, it.language) }.toHashSet()
        val matchedKeys = HashSet<String>()
        val lookupStart = System.nanoTime()
        val secondPass = scanRecords(snapshotFile) { id, lang, _ ->
            val key = pairKey(id, lang)
            if (wantedKeys.contains(key)) matchedKeys += key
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
        val pool = Executors.newFixedThreadPool(3)
        try {
            val tasks = samples.map { sample -> pool.submit {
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
        val lines = mutableListOf<String>()
        lines += "BENCHMARK COMPLETE"
        lines += "Snapshot file: ${snapshotFile.length() / 1024} KB | records: ${firstPass.recordCount} | sample: ${samples.size} ID/language pairs"
        lines += "Snapshot download: ${fmt(downloadMs)} ms"
        lines += "Streaming JSON parse + sample selection: ${fmt(firstPass.elapsedMs)} ms"
        lines += ""
        lines += "AUDIT SNAPSHOT LOOKUP (streaming full-catalogue scan + small in-memory sample index)"
        lines += "Matches: $matched / ${samples.size}"
        lines += "Self-consistency: ${if (matched == samples.size) "PASS" else "CHECK REQUIRED"} (sample records are selected from this same snapshot)"
        lines += "Full streaming scan: ${fmt(auditScanMs)} ms"
        lines += "Indexed sample lookup average ${fmt(auditAvg)} ms | median ${fmt(pct(auditLookupTimes,.5))} ms | p95 ${fmt(pct(auditLookupTimes,.95))} ms"
        lines += ""
        lines += "LEGACY LIVE LOOKUP (official Einthusan watch pages; max 3 concurrent)"
        lines += "Successful HTTP/parse: ${legacy.values.count { it.ok }} / ${samples.size}"
        lines += "Year found: ${legacy.values.count { it.year }} | poster found: ${legacy.values.count { it.poster }} | trailer found: ${legacy.values.count { it.trailer }}"
        lines += "Average ${fmt(oldAvg)} ms | median ${fmt(pct(oldTimes,.5))} ms | p95 ${fmt(pct(oldTimes,.95))} ms"
        lines += ""
        lines += "Live requests attempted: ${samples.size} (official einthusan.tv only)"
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
        lines += "Audit uses a memory-light streaming scan; the full scan time is reported separately from tiny in-memory lookups. Live timing includes network + HTML parsing. First 30 unique pairs are sampled. Results depend on network and Einthusan response time."
        return lines.joinToString("\n")
    }

    private fun pairKey(id: String, language: String): String = id.trim() + "|" + language.trim().lowercase(Locale.ROOT)

    private data class ScanResult(val schemaVersion: Int, val recordCount: Int, val elapsedMs: Double)

    private fun scanRecords(file: java.io.File, onRecord: (String, String, String) -> Unit): ScanResult {
        var schemaVersion = -1
        var recordCount = 0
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
                                if (id.isNotBlank() && language.isNotBlank()) onRecord(id, language, title)
                            }
                            reader.endArray()
                        }
                        else -> reader.skipValue()
                    }
                }
                reader.endObject()
            }
        }
        return ScanResult(schemaVersion, recordCount, (System.nanoTime() - started) / 1_000_000.0)
    }

    private fun readJsonString(reader: android.util.JsonReader): String {
        return when (reader.peek()) {
            android.util.JsonToken.STRING, android.util.JsonToken.NUMBER -> reader.nextString()
            android.util.JsonToken.NULL -> { reader.nextNull(); "" }
            else -> { reader.skipValue(); "" }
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
        private const val SNAPSHOT_URL="https://raw.githubusercontent.com/Vijaye82/EinthusanTV/feature/live-artwork-service/catalogue/current/catalogue.json"
    }
}
