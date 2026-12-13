package tv.einthusan.benchmark

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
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
        output = TextView(this).apply { textSize = 14f; setTextIsSelectable(true); text = "Ready. Connect the TV to the internet, then start the test." }
        root.addView(ScrollView(this).apply { addView(output) }, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
    }

    private fun startBenchmark() {
        runButton.isEnabled = false
        output.text = "Downloading audit snapshot…"
        thread(name = "catalogue-benchmark") {
            val report = runCatching { executeBenchmark() }.getOrElse { "Benchmark failed: ${it.javaClass.simpleName}: ${it.message}" }
            runOnUiThread { output.text = report; runButton.isEnabled = true }
        }
    }

    private data class Sample(val id: String, val language: String, val title: String)
    private data class Legacy(val ms: Double, val ok: Boolean, val year: Boolean, val poster: Boolean, val trailer: Boolean)

    private fun executeBenchmark(): String {
        val startSnapshot = System.nanoTime()
        val connection = (URL(SNAPSHOT_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000; readTimeout = 45_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "EinthusanTV-Catalogue-Benchmark/1.0")
        }
        val snapshot = try {
            val status = connection.responseCode
            check(status in 200..299) { "Snapshot HTTP $status" }
            JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        } finally { connection.disconnect() }
        val snapshotMs = (System.nanoTime() - startSnapshot) / 1_000_000.0
        check(snapshot.optInt("schema_version") == 1) { "Unsupported snapshot schema" }
        val records = snapshot.optJSONArray("records") ?: error("Snapshot has no records array")
        val samples = ArrayList<Sample>()
        val seen = HashSet<String>()
        for (i in 0 until records.length()) {
            val r = records.optJSONObject(i) ?: continue
            val id = r.optString("movie_id"); val lang = r.optString("language")
            if (id.isNotBlank() && lang.isNotBlank() && seen.add("$id|$lang")) samples += Sample(id, lang, r.optString("title", id))
            if (samples.size == SAMPLE_SIZE) break
        }
        check(samples.isNotEmpty()) { "No usable movie/language pairs in snapshot" }

        // Same lookup semantics as production applyApprovedSnapshot: exact ID + case-insensitive language.
        val auditTimes = ArrayList<Double>(); var matched = 0
        samples.forEach { sample ->
            var found = false
            val elapsed = measureNanoTime {
                for (i in 0 until records.length()) {
                    val r = records.optJSONObject(i) ?: continue
                    if (r.optString("movie_id") == sample.id && r.optString("language").equals(sample.language, true)) { found = true; break }
                }
            } / 1_000_000.0
            auditTimes += elapsed
            if (found) matched++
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

        val legacyInSampleOrder = samples.mapNotNull { legacy["${it.id}|${it.language}"] }\n        val oldTimes = legacyInSampleOrder.map { it.ms }
        val auditAvg = auditTimes.average(); val oldAvg = oldTimes.average()
        val lines = mutableListOf<String>()
        lines += "BENCHMARK COMPLETE"
        lines += "Snapshot records: ${records.length()} | sample: ${samples.size} ID/language pairs"
        lines += "Snapshot download + JSON parse: ${fmt(snapshotMs)} ms"
        lines += ""
        lines += "AUDIT SNAPSHOT LOOKUP (local linear ID + language scan)"
        lines += "Matches: $matched / ${samples.size}"
        lines += "Average ${fmt(auditAvg)} ms | median ${fmt(pct(auditTimes,.5))} ms | p95 ${fmt(pct(auditTimes,.95))} ms"
        lines += ""
        lines += "LEGACY LIVE LOOKUP (official Einthusan watch pages; max 3 concurrent)"
        lines += "Successful HTTP/parse: ${legacy.values.count { it.ok }} / ${samples.size}"
        lines += "Year found: ${legacy.values.count { it.year }} | poster found: ${legacy.values.count { it.poster }} | trailer found: ${legacy.values.count { it.trailer }}"
        lines += "Average ${fmt(oldAvg)} ms | median ${fmt(pct(oldTimes,.5))} ms | p95 ${fmt(pct(oldTimes,.95))} ms"
        lines += ""
        lines += "Lookup speed ratio (legacy ÷ audit): ${fmt(oldAvg / auditAvg.coerceAtLeast(0.0001))}x"
        lines += "Live requests attempted: ${samples.size} (official einthusan.tv only)"
        lines += ""
        lines += "PER MOVIE/LANGUAGE"
        samples.forEachIndexed { i, s ->
            val old = legacy["${s.id}|${s.language}"]
            lines += "${s.language} | ${s.title} | ${s.id} | audit ${fmt(auditTimes[i])} ms | live ${old?.let { fmt(it.ms) } ?: "n/a"} ms | ${if (old?.ok == true) "OK" else "FAILED"}"
        }
        lines += ""
        lines += "Audit timing excludes snapshot download/parse (reported separately). Live timing includes network + HTML parsing. First 30 unique pairs are sampled. Results depend on network and Einthusan response time."
        return lines.joinToString("\n")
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
