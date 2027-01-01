package tv.einthusan.app.account

import android.content.Context
import android.text.Html
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager as WebCookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.net.HttpCookie
import java.net.URI
import java.net.CookieManager
import java.net.CookiePolicy
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import android.util.Base64
import android.util.Log
import tv.einthusan.app.BackgroundTaskMonitor
import tv.einthusan.app.playback.PlaybackRequest
import tv.einthusan.app.playback.PlaybackResult
import tv.einthusan.app.playback.PlaybackSource

/**
 * Einthusan web login adapter based on the site's CSRF-backed AJAX login flow.
 * Session cookies and optional Remember Me credentials are persisted with encrypted preferences.
 */
class EinthusanAccountRepository(
    context: Context,
    private val baseUrl: String = "https://einthusan.tv"
) : AccountRepository {
    companion object {
        @Volatile private var signedInName: String? = null
        @Volatile private var signedIn = false
    }

    private val appContext = context.applicationContext
    private val cookies = CookieManager(null, CookiePolicy.ACCEPT_ALL)
    @Volatile private var lastResponsePath: String? = null

    // Diagnostics deliberately record cookie metadata only: never cookie values, passwords or page contents.
    private fun recordSessionDiagnostic(message: String) {
        runCatching {
            val file = java.io.File(appContext.filesDir, "account-session-diagnostics.txt")
            synchronized(this) {
                if (file.exists() && file.length() > 24_000L) {
                    file.writeText(file.readText().takeLast(16_000))
                }
                file.appendText("${System.currentTimeMillis()} ${message.take(500)}\n")
            }
        }
    }

    private fun cookieKey(name: String, domain: String?, path: String?): String =
        "${name.lowercase()}@${domain.orEmpty().lowercase()}:${path ?: "/"}"

    private fun hasActiveSessionCookie(): Boolean =
        cookies.cookieStore.cookies.any { it.name.equals("sid", ignoreCase = true) && !it.hasExpired() }

    private fun cookieNames(): String =
        cookies.cookieStore.cookies.filter { !it.hasExpired() }.map { it.name }.distinct().sorted().joinToString(",").ifBlank { "none" }

    private fun cookieSummary(): String {
        val saved = runCatching { org.json.JSONArray(sessionPrefs.getString("cookies", "[]")) }.getOrNull()
        val expiries = mutableMapOf<String, Long>()
        if (saved != null) for (index in 0 until saved.length()) {
            val item = saved.optJSONObject(index) ?: continue
            expiries[cookieKey(item.optString("name"), item.optString("domain"), item.optString("path", "/"))] =
                item.optLong("expiresAt", -1L)
        }
        val now = System.currentTimeMillis()
        return cookies.cookieStore.cookies.joinToString(";") { cookie ->
            val expiresAt = expiries[cookieKey(cookie.name, cookie.domain, cookie.path)]
            val expiry = when {
                expiresAt == null || expiresAt < 0L -> "session"
                else -> "${((expiresAt - now) / 1000L).coerceAtLeast(0L)}s"
            }
            "${cookie.name}@${cookie.domain ?: "?"} path=${cookie.path ?: "/"} expiry=$expiry expired=${cookie.hasExpired()}"
        }.take(1200).ifBlank { "none" }
    }
    private val sessionPrefs by lazy {
        val masterKey = MasterKey.Builder(appContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            appContext,
            "einthusan_encrypted_session",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    init {
        restoreCookies()
    }

    /**
     * Persist cookies without extending their lifetime on unrelated requests.
     * An unchanged cookie keeps its previously calculated absolute expiry; a newly
     * received/rotated cookie gets a fresh expiry from its Set-Cookie max-age.
     * Diagnostics are emitted only when cookie state or the saved display name changes.
     */
    private fun persistCookies(refreshExpiryNames: Set<String> = emptySet()) {
        val previous = runCatching { org.json.JSONArray(sessionPrefs.getString("cookies", "[]")) }
            .getOrDefault(org.json.JSONArray())
        val previousByKey = mutableMapOf<String, JSONObject>()
        for (index in 0 until previous.length()) {
            val item = previous.optJSONObject(index) ?: continue
            previousByKey[cookieKey(item.optString("name"), item.optString("domain"), item.optString("path", "/"))] = item
        }

        val now = System.currentTimeMillis()
        val array = org.json.JSONArray()
        val currentKeys = mutableSetOf<String>()
        val changedNames = linkedSetOf<String>()
        cookies.cookieStore.cookies.forEach { cookie ->
            val domain = cookie.domain ?: "einthusan.tv"
            val path = cookie.path ?: "/"
            val key = cookieKey(cookie.name, domain, path)
            currentKeys += key
            val old = previousByKey[key]
            val sameValue = old != null && old.optString("value") == cookie.value
            val expiresAt = when {
                sameValue && cookie.name !in refreshExpiryNames -> old!!.optLong("expiresAt", -1L)
                cookie.maxAge >= 0L -> now + cookie.maxAge * 1000L
                else -> -1L
            }
            if (!sameValue) changedNames += cookie.name
            array.put(JSONObject()
                .put("name", cookie.name)
                .put("value", cookie.value)
                .put("domain", domain)
                .put("path", path)
                .put("secure", cookie.secure)
                .put("httpOnly", cookie.isHttpOnly)
                .put("expiresAt", expiresAt)
                .put("maxAge", cookie.maxAge)
                .put("version", cookie.version)
                .put("discard", cookie.discard)
                .put("portlist", cookie.portlist ?: JSONObject.NULL))
        }
        previousByKey.forEach { (key, item) ->
            if (key !in currentKeys) changedNames += item.optString("name") + "(removed)"
        }

        val previousName = sessionPrefs.getString("display_name", "").orEmpty()
        val newName = signedInName.orEmpty()
        val cookiesChanged = changedNames.isNotEmpty() || previous.length() != array.length()
        val nameChanged = previousName != newName
        val expiryRefreshed = refreshExpiryNames.isNotEmpty()
        if (cookiesChanged || nameChanged || expiryRefreshed) {
            // Session cookies must be on disk before sign-in returns or Android
            // replaces the process during an app update. apply() is asynchronous;
            // commit() makes this small encrypted session snapshot durable now.
            val saved = sessionPrefs.edit()
                .putString("cookies", array.toString())
                .putString("display_name", newName)
                .commit()
            val changes = changedNames.joinToString(",").ifBlank {
                when {
                    previous.length() != array.length() -> "cookie-count"
                    expiryRefreshed -> "expiry-refresh"
                    else -> "metadata"
                }
            }
            recordSessionDiagnostic(
                "session storage updated durable=$saved cookieChanges=$changes count=${cookies.cookieStore.cookies.size} displayNameChanged=$nameChanged summary=${cookieSummary()}"
            )
        }
    }

    private fun saveRememberedCredentials(username: String, password: String) {
        sessionPrefs.edit()
            .putString("remembered_login_username", username)
            .putString("remembered_login_password", password)
            .putBoolean("remember_me_enabled", true)
            .commit()
        recordSessionDiagnostic("remember-me credentials saved encrypted=true")
    }

    private fun readRememberedCredentials(): Pair<String, String>? = runCatching {
        if (!sessionPrefs.getBoolean("remember_me_enabled", false)) return@runCatching null
        val username = sessionPrefs.getString("remembered_login_username", null)?.takeIf { it.isNotBlank() }
            ?: return@runCatching null
        val password = sessionPrefs.getString("remembered_login_password", null)?.takeIf { it.isNotBlank() }
            ?: return@runCatching null
        username to password
    }.getOrNull()

    private fun clearRememberedCredentials() {
        sessionPrefs.edit()
            .remove("remembered_login_username")
            .remove("remembered_login_password")
            .putBoolean("remember_me_enabled", false)
            .commit()
    }

    private fun restoreCookies() {
        runCatching {
            cookies.cookieStore.removeAll()
            signedInName = sessionPrefs.getString("display_name", null)?.takeIf { it.isNotBlank() }
            val array = org.json.JSONArray(sessionPrefs.getString("cookies", "[]"))
            val now = System.currentTimeMillis()
            for (index in 0 until array.length()) {
                val item = array.getJSONObject(index)
                val storedExpiry = item.optLong("expiresAt", Long.MIN_VALUE)
                val remainingMaxAge = when {
                    storedExpiry != Long.MIN_VALUE && storedExpiry >= 0L ->
                        ((storedExpiry - now) / 1000L).coerceAtLeast(0L)
                    else -> item.optLong("maxAge", -1L)
                }
                val cookie = HttpCookie(item.getString("name"), item.getString("value")).apply {
                    domain = item.optString("domain", "einthusan.tv")
                    path = item.optString("path", "/")
                    secure = item.optBoolean("secure")
                    isHttpOnly = item.optBoolean("httpOnly")
                    maxAge = remainingMaxAge
                    version = item.optInt("version", 0)
                    discard = item.optBoolean("discard")
                    if (!item.isNull("portlist")) portlist = item.optString("portlist")
                }
                if (!cookie.hasExpired()) {
                    val domain = cookie.domain.removePrefix(".")
                    cookies.cookieStore.add(URI("https://$domain/"), cookie)
                }
            }
            signedIn = hasActiveSessionCookie()
            recordSessionDiagnostic("restore complete storedCount=${array.length()} restoredCount=${cookies.cookieStore.cookies.size} activeSid=$signedIn cookieNames=${cookieNames()} summary=${cookieSummary()}")
        }.onFailure {
            // A damaged/stale preference must not crash app startup or silently wipe the session.
            signedIn = hasActiveSessionCookie()
            recordSessionDiagnostic("restore failed type=${it.javaClass.simpleName} message=${it.message?.take(160)} restoredCount=${cookies.cookieStore.cookies.size} activeSid=$signedIn cookieNames=${cookieNames()}")
        }
    }

    private fun cleanDisplayName(raw: String?): String? {
        val decoded = Html.fromHtml(raw.orEmpty(), Html.FROM_HTML_MODE_LEGACY).toString()
        val cleaned = decoded.filter { character ->
            character.isLetterOrDigit() || character.isWhitespace() || character in setOf(' ', '-', '\'', '.', '_')
        }.replace(Regex("\\s+"), " ").trim()
        return cleaned.takeIf { it.isNotBlank() }?.take(80)
    }

    private fun extractRegistrationLabel(html: String): String? {
        val document = Jsoup.parse(
            html.replace(Regex("(?is)<script[^>]*>.*?</script>"), " ")
                .replace(Regex("(?is)<style[^>]*>.*?</style>"), " ")
        )
        fun normalized(value: String): String =
            value.replace(Regex("\\s+"), " ").trim()
                .replace(Regex("[^A-Za-z]+"), "").lowercase(Locale.ROOT)

        val details = document.selectFirst("#PGAccount .profile .header .details")
            ?: document.selectFirst(".profile .details")
            ?: return null
        val block = details.children().firstOrNull { candidate ->
            candidate.children().firstOrNull { it.tagName() == "label" }
                ?.let { normalized(it.text()) } == "registration"
        } ?: return null
        val value = block.children().firstOrNull { it.tagName() == "p" }
            ?.text()?.replace(Regex("\\s+"), " ")?.trim()
        return value?.takeIf { it.isNotBlank() && it.length <= 60 }
            
    }

    private data class PaymentHistoryRow(val subscription: String, val expiry: String)

    /**
     * Record only structural details around Payment History. This lets us identify
     * a changed site layout without writing names, transaction values or account data
     * into the troubleshooting report.
     */
    private fun paymentHistoryStructureDiagnostic(html: String): String = runCatching {
        val document = Jsoup.parse(html)
        fun normalized(value: String) = value.replace(Regex("\\s+"), " ").trim()
            .replace(Regex("[^A-Za-z]+"), "").lowercase(Locale.ROOT)
        val heading = document.getAllElements().firstOrNull {
            normalized(it.ownText()).contains("paymenthistory")
        } ?: document.getAllElements().firstOrNull {
            normalized(it.text()).equals("paymenthistory")
        }
        if (heading == null) return@runCatching "heading=missing tables=${document.select("table").size}"
        val ancestors = heading.parents().take(5).toList()
        val section = ancestors.firstOrNull { candidate ->
            val text = normalized(candidate.text())
            text.contains("paymenthistory") && text.contains("subscription") &&
                (text.contains("expiry") || text.contains("expires") || text.contains("validuntil"))
        } ?: heading.parent() ?: heading
        val elements = section.getAllElements()
        val subscriptionLabels = elements.count {
            normalized(it.ownText()).let { text -> text == "subscription" || text == "membership" || text == "plan" }
        }
        val expiryLabels = elements.count {
            normalized(it.ownText()).let { text -> text in setOf("expiry", "expires", "validuntil", "expiration") }
        }
        val shape = elements.take(12).joinToString(",") {
            "${it.tagName()}.${it.classNames().take(2).joinToString(".")}"
        }
        // Show only ordered direct-child text in the Payment History list.
        // These are membership labels/values, not credentials or cookie data.
        val paymentLists = section.select("ul.table").take(2).mapIndexed { index, list ->
            val rows = list.children().take(4).mapIndexed { rowIndex, item ->
                val cells = item.getAllElements().drop(1).map { cell ->
                    normalized(cell.ownText())
                }.filter { it.isNotBlank() }
                // The Purchaser ID column is deliberately omitted from diagnostics.
                val safeCells = cells.mapIndexedNotNull { cellIndex, value ->
                    if (cellIndex == 3 || normalized(value).contains("purchaserid")) null
                    else "c$cellIndex=${value.take(20)}"
                }.take(7)
                "r$rowIndex[${safeCells.joinToString(",")}]"
            }
            "list$index/${list.childrenSize()}rows:${rows.joinToString(";")}"
        }
        "heading=found ancestors=${ancestors.take(4).joinToString("/") { "${it.tagName()}#${it.id().take(30)}.${it.classNames().take(2).joinToString(".")}" }} tables=${document.select("table").size} divNodes=${elements.size} subscriptionLabels=$subscriptionLabels expiryLabels=$expiryLabels shape=$shape paymentLists=${paymentLists.joinToString("/")}"
    }.getOrDefault("parse=failed")

    /**
     * Read the latest actual Payment History row. Do not infer the current plan
     * from generic "Premium" or "Lifetime" text elsewhere on the profile page:
     * those labels can describe older purchases or account badges.
     */
    private fun latestPaymentHistoryRow(html: String): PaymentHistoryRow? {
        val document = Jsoup.parse(
            html.replace(Regex("(?is)<script[^>]*>.*?</script>"), " ")
                .replace(Regex("(?is)<style[^>]*>.*?</style>"), " ")
                .replace(Regex("(?is)<!--.*?-->"), " ")
        )

        fun clean(value: String): String = Html.fromHtml(value, Html.FROM_HTML_MODE_LEGACY)
            .toString().replace(Regex("\\s+"), " ").trim()
        fun normalized(value: String): String =
            clean(value).replace(Regex("[^A-Za-z]+"), "").lowercase(Locale.ROOT)

        // The live PGAccount page uses ul.table > li > p, not table/tr
        // or li.flex. Resolve the two membership fields by their real headings.
        val paymentList = document.select("#PGAccount .payments ul.table, .payments ul.table")
            .firstOrNull()
        if (paymentList != null) {
            val headerRow = paymentList.children().firstOrNull {
                it.tagName() == "li" && it.hasClass("th")
            }
            val headers = headerRow?.children()?.filter { it.tagName() == "p" }
                ?.map { normalized(it.text()) }.orEmpty()
            fun column(vararg names: String): Int =
                headers.indexOfFirst { key -> names.any { key == it || key.startsWith(it) } }
            val subscriptionColumn = column("subscription", "membership", "plan")
            val expiryColumn = column("expiry", "expires", "expiration", "validuntil")
            val rows = paymentList.children().filter {
                it.tagName() == "li" && it !== headerRow && !it.hasClass("th")
            }
            val latest = rows.asReversed().firstNotNullOfOrNull { row ->
                val cells = row.children().filter { it.tagName() == "p" }
                if (subscriptionColumn < 0 || expiryColumn < 0 ||
                    cells.size <= maxOf(subscriptionColumn, expiryColumn)) return@firstNotNullOfOrNull null
                fun cellValue(index: Int): String {
                    val cell = cells[index]
                    val time = cell.selectFirst("time")
                    return clean(time?.attr("title")?.takeIf { it.isNotBlank() }
                        ?: time?.text() ?: cell.text())
                }
                val subscription = cellValue(subscriptionColumn)
                val expiryRaw = cellValue(expiryColumn)
                val expiryPattern = Regex(
                    """(?i)\b(in\s+\d+\s+(?:years?|months?|weeks?|days?)|\d{1,2}\s+(?:years?|months?|weeks?|days?)\s+ago|expired|lifetime|[A-Za-z]{3,9}\s+\d{1,2},?\s+\d{4}|\d{4}-\d{2}-\d{2})\b"""
                )
                val expiry = expiryPattern.find(expiryRaw)?.value ?: expiryRaw
                if (subscription.isBlank() || expiry.isBlank()) null
                else PaymentHistoryRow(subscription, expiry)
            }
            if (latest != null) return latest
        }

        val tables = document.select("table")
        for (table in tables) {
            val rows = table.select("tr").map { row ->
                row.select("th,td").map { clean(it.text()) }
            }.filter { it.isNotEmpty() }
            val headerIndex = rows.indexOfFirst { cells ->
                cells.any { normalized(it).contains("subscription") } &&
                    cells.any { normalized(it).contains("expiry") }
            }
            if (headerIndex < 0) continue
            val header = rows[headerIndex]
            val subscriptionColumn = header.indexOfFirst { normalized(it).contains("subscription") }
            val expiryColumn = header.indexOfFirst { normalized(it).contains("expiry") }
            val expiryPattern = Regex(
                """(?i)\b(in\s+\d+\s+(?:years?|months?|weeks?|days?)|\d{1,2}\s+(?:years?|months?|weeks?|days?)\s+ago|expired|lifetime|[A-Za-z]{3,9}\s+\d{1,2},?\s+\d{4}|\d{4}-\d{2}-\d{2})\b"""
            )
            val latest = rows.drop(headerIndex + 1).asReversed().firstNotNullOfOrNull { cells ->
                if (cells.size <= maxOf(subscriptionColumn, expiryColumn)) return@firstNotNullOfOrNull null
                val subscription = cells[subscriptionColumn].trim()
                val expiry = expiryPattern.find(cells[expiryColumn])?.value
                if (subscription.isBlank() || expiry.isNullOrBlank()) null
                else PaymentHistoryRow(subscription, expiry)
            }
            if (latest != null) return latest
        }

        // Current Einthusan account pages can render Payment History as nested divs
        // rather than a table. Find the smallest section containing the heading and
        // both field labels, then read values from adjacent elements in DOM order.
        val heading = document.getAllElements().firstOrNull {
            normalized(it.ownText()).contains("paymenthistory")
        } ?: document.getAllElements().firstOrNull {
            normalized(it.text()).equals("paymenthistory")
        } ?: return null

        val section = heading.parents().firstOrNull { candidate ->
            val text = normalized(candidate.text())
            text.contains("paymenthistory") &&
                text.contains("subscription") &&
                (text.contains("expiry") || text.contains("expires") || text.contains("validuntil"))
        } ?: heading.parent() ?: heading

        // Some account-page versions render the payment grid with nested divs
        // rather than ul.table or table/tr. Pair the header cells with the
        // corresponding value row by column position.
        fun directCells(row: Element): List<String> =
            row.children().mapNotNull { clean(it.text()) }.filter { it.isNotBlank() }
        val divRows = section.getAllElements().mapNotNull { element ->
            directCells(element).takeIf { it.size >= 2 }
        }
        val divHeaderIndex = divRows.indexOfFirst { cells ->
            val keys = cells.map(::normalized)
            keys.any { it == "subscription" } &&
                keys.any { it in setOf("expiry", "expires", "expiration", "validuntil") }
        }
        if (divHeaderIndex >= 0) {
            val headers = divRows[divHeaderIndex].map(::normalized)
            val subscriptionColumn = headers.indexOfFirst { it == "subscription" || it == "membership" || it == "plan" }
            val expiryColumn = headers.indexOfFirst { it in setOf("expiry", "expires", "expiration", "validuntil") }
            val values = divRows.drop(divHeaderIndex + 1).lastOrNull { row ->
                row.size > maxOf(subscriptionColumn, expiryColumn) &&
                    row.none { normalized(it) in setOf("subscription", "expiry", "expires", "expiration", "validuntil") }
            }
            if (values != null && subscriptionColumn >= 0 && expiryColumn >= 0) {
                val subscription = values[subscriptionColumn]
                val expiryRaw = values[expiryColumn]
                val expiryPattern = Regex(
                    """(?i)\b(in\s+\d+\s+(?:years?|months?|weeks?|days?)|\d{1,2}\s+(?:years?|months?|weeks?|days?)\s+ago|expired|lifetime|[A-Za-z]{3,9}\s+\d{1,2},?\s+\d{4}|\d{4}-\d{2}-\d{2})\b"""
                )
                val expiry = expiryPattern.find(expiryRaw)?.value ?: expiryRaw
                if (subscription.isNotBlank() && expiry.isNotBlank()) {
                    return PaymentHistoryRow(subscription, expiry)
                }
            }
        }

        fun valueAfterLabel(root: org.jsoup.nodes.Element, labels: Set<String>): String? {
            val elements = root.getAllElements()
            val allColumnLabels = labels + setOf(
                "status", "date", "amount", "purchaserid", "subscription",
                "membership", "plan", "expiry", "expires", "expiration", "validuntil"
            )
            fun isColumnLabel(value: String): Boolean {
                val key = normalized(value).removeSuffix("label")
                return allColumnLabels.any { key == it || key.startsWith(it) }
            }
            for (element in elements) {
                val own = normalized(element.ownText()).removeSuffix("label")
                if (labels.none { own == it || own.startsWith(it) }) continue
                val next = element.nextElementSibling()?.let { clean(it.text()) }
                    ?.takeIf { !it.isNullOrBlank() && !isColumnLabel(it) }
                if (next != null) return next
                val siblings = element.parent()?.children()
                val index = siblings?.indexOf(element) ?: -1
                if (siblings != null && index >= 0 && index + 1 < siblings.size) {
                    clean(siblings[index + 1].text()).takeIf { it.isNotBlank() }?.let { return it }
                }
                // Einthusan's current account page uses a non-semantic
                // ul.table/li/th/p layout. A label's value is sometimes a later
                // paragraph inside the same list item, not its immediate sibling.
                val listItem = element.parents().firstOrNull { it.tagName() == "li" }
                if (listItem != null) {
                    val rowElements = listItem.getAllElements()
                    val labelIndex = rowElements.indexOf(element)
                    if (labelIndex >= 0) {
                        val rowValue = rowElements.drop(labelIndex + 1).firstNotNullOfOrNull { candidate ->
                            if (candidate.tagName() !in setOf("p", "span", "strong", "b", "td")) {
                                null
                            } else {
                                clean(candidate.ownText()).takeIf { value ->
                                    value.isNotBlank() && labels.none { normalized(value).startsWith(it) }
                                }
                            }
                        }
                        if (rowValue != null) return rowValue
                    }
                    val nextRow = listItem.nextElementSibling()
                        ?.let { clean(it.text()) }
                        ?.takeIf { it.isNotBlank() && labels.none { label -> normalized(it).startsWith(label) } }
                    if (nextRow != null) return nextRow
                }
                val combined = clean(element.parent()?.text().orEmpty())
                val labelText = element.ownText().trim()
                val remainder = combined.removePrefix(labelText).trim().trimStart(':', '-', '—')
                if (remainder.isNotBlank() && !labels.any { normalized(remainder).startsWith(it) }) return remainder
            }
            return null
        }

        // Einthusan renders Payment History as three horizontal list rows:
        // the first row contains column labels and the bottom row contains the
        // latest values. The old parser treated each list item as a column and
        // paired a heading with a paragraph from that same item, which swapped
        // Subscription and Expiry. Read by column index from header -> bottom row.
        fun rowCells(item: Element): List<String> {
            // Einthusan's current payment list mixes th and p elements inside
            // each li instead of using a semantic table. Read the deepest
            // text-bearing nodes in DOM order so labels and values stay aligned.
            val leafCells = item.getAllElements().drop(1)
                .filter { element -> element.children().none { child -> child.text().isNotBlank() } }
                .mapNotNull { element -> clean(element.ownText())?.takeIf { it.isNotBlank() } }
            if (leafCells.isNotEmpty()) return leafCells
            return item.select("th, td, p, span, time").mapNotNull { element ->
                clean(element.text())?.takeIf { it.isNotBlank() }
            }.distinct()
        }

        fun valueFromBottomRow(labels: Set<String>): String? {
            val candidates = section.select("ul.table").mapNotNull { list ->
                val rows = list.children()
                if (rows.size < 2) return@mapNotNull null
                val headerRow = rows.firstOrNull() ?: return@mapNotNull null
                val valueRow = rows.lastOrNull() ?: return@mapNotNull null
                val headers = rowCells(headerRow)
                val values = rowCells(valueRow)
                if (headers.isEmpty() || values.isEmpty()) return@mapNotNull null
                val column = headers.indexOfFirst { header ->
                    val text = normalized(header).removeSuffix("label")
                    labels.any { text == it || text.startsWith(it) }
                }
                if (column < 0 || column >= values.size) return@mapNotNull null
                values[column].takeIf { it.isNotBlank() }
            }
            return candidates.lastOrNull()
        }

        val subscription = valueFromBottomRow(setOf("subscription", "membership", "plan"))
            ?: valueAfterLabel(section, setOf("subscription", "membership", "plan"))
        val expiryRaw = valueFromBottomRow(setOf("expiry", "expires", "validuntil", "expiration"))
            ?: valueAfterLabel(section, setOf("expiry", "expires", "validuntil", "expiration"))
        val expiryPattern = Regex(
            """(?i)\b(in\s+\d+\s+(?:years?|months?|weeks?|days?)|\d{1,2}\s+(?:years?|months?|weeks?|days?)\s+ago|expired|lifetime|[A-Za-z]{3,9}\s+\d{1,2},?\s+\d{4}|\d{4}-\d{2}-\d{2})\b"""
        )
        val expiry = expiryRaw?.let { expiryPattern.find(it)?.value ?: it.takeIf { value ->
            value.matches(Regex("""(?i)(?:lifetime|expired|in\s+\d+\s+\w+|\d{1,2}\s+\w+\s+ago)"""))
        } }
        return if (!subscription.isNullOrBlank() && !expiry.isNullOrBlank()) {
            PaymentHistoryRow(subscription, expiry)
        } else null
    }

    private fun extractMembershipSubscriptionLabel(html: String): String? =
        latestPaymentHistoryRow(html)?.subscription

    private fun extractMembershipExpiryLabel(html: String): String? {
        val expiry = latestPaymentHistoryRow(html)?.expiry?.takeIf { it.isNotBlank() } ?: return null
        return formatMembershipExpiry(expiry)
    }

        private fun formatMembershipExpiry(raw: String): String {
        val expiry = raw.trim()
        return when {
            expiry.startsWith("in ", true) -> "Membership expires $expiry"
            expiry.contains("ago", true) || expiry.equals("expired", true) ->
                "Membership expired $expiry"
            expiry.equals("lifetime", true) -> "Lifetime membership"
            else -> "Membership expiry: $expiry"
        }
    }

    private fun extractMembershipExpiryEpochMs(html: String): Long? {
        val text = Html.fromHtml(
            html.replace(Regex("(?is)<script[^>]*>.*?</script>"), " ")
                .replace(Regex("(?is)<style[^>]*>.*?</style>"), " "),
            Html.FROM_HTML_MODE_LEGACY
        ).toString().replace(Regex("\\s+"), " ").trim()
        val datePattern = """([A-Za-z]{3,9}\s+\d{1,2},?\s+\d{4}|\d{1,2}[/-]\d{1,2}[/-]\d{2,4}|\d{4}-\d{2}-\d{2})"""
        val patterns = listOf(
            Regex("""(?i)(?:membership|premium|subscription)[^.;]{0,100}?(?:expires?|expiry|expiration|valid\s+until)[^.;]{0,35}?$datePattern"""),
            Regex("""(?i)(?:expires?|expiry|expiration|valid\s+until)[^.;]{0,35}?$datePattern[^.;]{0,80}?(?:membership|premium|subscription)""")
        )
        val rawDate = patterns.firstNotNullOfOrNull { it.find(text)?.groupValues?.getOrNull(1) } ?: return null
        val formats = listOf("MMMM d, yyyy", "MMM d, yyyy", "MMMM d yyyy", "MMM d yyyy",
            "d MMMM yyyy", "d MMM yyyy", "dd/MM/yyyy", "d/M/yyyy", "MM/dd/yyyy", "M/d/yyyy",
            "dd-MM-yyyy", "d-M-yyyy", "dd-MMM-yyyy", "d-MMM-yyyy", "dd MMM yyyy", "d MMM yyyy",
            "yyyy-MM-dd", "yyyy/MM/dd")
        return formats.firstNotNullOfOrNull { format ->
            runCatching { SimpleDateFormat(format, Locale.ENGLISH).apply { isLenient = false }.parse(rawDate)?.time }.getOrNull()
        }
    }

    /**
     * Extract only the visible account profile and Payment History fields.
     * IP addresses and account secrets are deliberately excluded from the profile model.
     */
    private fun extractAccountProfile(html: String): AccountProfile = runCatching {
        AccountProfileHtmlParser.parse(html)
    }.onFailure { error ->
        Log.w("EinthusanAccount", "Account profile parse failed: ${error.javaClass.simpleName}: ${error.message}")
    }.getOrDefault(AccountProfile())

    /**
     * Safe structural diagnostics for the account response. Never record account values,
     * email, IP address, purchaser IDs, credentials, or cookie contents.
     */
    private fun accountParseDiagnostic(html: String, profile: AccountProfile): String = runCatching {
        val document = Jsoup.parse(html)
        val account = document.getElementById("PGAccount")
            ?: document.getAllElements().firstOrNull { it.id().equals("PGAccount", true) }
        val details = account?.selectFirst(".profile .header .details, .profile .details")
        val labels = details?.select("label").orEmpty().map {
            it.text().replace(Regex("\\s+"), " ").trim().lowercase(Locale.ROOT)
        }.toSet()
        // Log only Active's time metadata and parsed result; never profile identity,
        // visible account text, email, IP, payment details, or credentials.
        val activeLabel = details?.select("label")?.firstOrNull {
            it.text().replace(Regex("[^A-Za-z]+"), "").equals("active", ignoreCase = true)
        }
        var activeField: org.jsoup.nodes.Element? = activeLabel?.parent()
        while (activeField != null && activeField !== details) {
            if (activeField.select("label").size == 1) break
            activeField = activeField.parent()
        }
        val activeTime = activeField?.selectFirst("time")
        val activeTimeDiagnostic = "activeTimePresent=${activeTime != null} activeDatetime=${activeTime?.attr("datetime")?.takeIf { it.isNotBlank() } ?: "missing"} activeTitle=${activeTime?.attr("title")?.takeIf { it.isNotBlank() } ?: "missing"} activeParsed=${profile.active ?: "missing"}"
        val paymentRoot = account?.selectFirst(".payments, #payment, .payment")
        val lists = paymentRoot?.select("ul.table").orEmpty()
        val firstList = lists.firstOrNull()
        val header = firstList?.children()?.firstOrNull { it.hasClass("th") }
        val headerLabels = header?.children()?.map {
            it.text().replace(Regex("\\s+"), " ").trim().lowercase(Locale.ROOT)
        }.orEmpty()
        val rowCount = firstList?.children()?.count { it.tagName() == "li" && !it.hasClass("th") } ?: 0
        "account parse path=${lastResponsePath ?: "unknown"} bytes=${html.length} pgAccount=${account != null} profile=${account?.selectFirst(".profile") != null} labels=${labels.contains("active")}/${labels.contains("ip addr") || labels.contains("ip address")}/${labels.contains("location")}/${labels.contains("registration")} values=${profile.active != null}/${profile.ipAddress != null}/${profile.location != null}/${profile.registration != null} $activeTimeDiagnostic paymentRoot=${paymentRoot != null} lists=${lists.size} header=${headerLabels.joinToString(",").take(100)} rows=$rowCount parsed=${profile.payments.size} activePayments=${profile.payments.count { it.isActive }}"
    }.getOrDefault("account parse diagnostics failed")



    /** Store the full account container structure after removing personal/payment values. */
    private fun recordSanitisedActiveHtml(html: String) {
        runCatching {
            val document = Jsoup.parse(html)
            val account = document.getElementById("PGAccount")
                ?: document.getAllElements().firstOrNull { it.id().equals("PGAccount", true) }
            val safe = account?.clone()
            if (safe != null) {
                safe.select("script, style, form, input, textarea, select, button, .payments, #payment, .payment").remove()
                safe.select("h1, h2, h3, [href^=mailto]").forEach { it.text("[REDACTED]") }
                safe.select("label").toList().forEach { label ->
                    val key = label.text().replace(Regex("[^A-Za-z]+"), "").lowercase(Locale.ROOT)
                    if (key in setOf("email", "ipaddr", "ipaddress", "location", "purchaserid", "accountid", "username")) {
                        label.parent()?.text(label.text() + " [REDACTED]")
                    }
                }
                safe.getAllElements().forEach { element ->
                    element.attributes().asList().map { it.key }.forEach { key ->
                        if (key !in setOf("class", "id", "datetime", "title", "aria-label")) element.removeAttr(key)
                    }
                }
            }
            val fragment = safe?.outerHtml()?.take(12000) ?: "<PGAccount-not-found>"
            val file = java.io.File(appContext.filesDir, "account-active-html-diagnostics.txt")
            synchronized(this) {
                file.writeText(
                    "SANITISED PGAccount HTML (identity/payment values and form controls excluded)\\n" +
                    "capturedAt=" + System.currentTimeMillis() +
                    " responsePath=" + (lastResponsePath ?: "unknown") +
                    " responseBytes=" + html.length + "\\n" + fragment + "\\n"
                )
            }
            recordSessionDiagnostic("sanitised PGAccount html saved accountFound=" + (safe != null) + " fragmentBytes=" + fragment.length)
        }
    }

    /**
     * A partial account response must never erase previously verified fields.
     * Einthusan can return profile markup without its detail/payment sections
     * while its page scripts or edge response are incomplete. Treat blanks as
     * "not supplied", not as changes to the member's account.
     */
    private suspend fun mergeWithCachedState(fresh: AccountState.SignedIn): AccountState.SignedIn {
        val cached = cachedState() as? AccountState.SignedIn ?: return fresh
        val old = cached.profile
        val new = fresh.profile
        val mergedProfile = new.copy(
            email = new.email?.takeIf { it.isNotBlank() } ?: old.email,
            // Avoid reviving a cached absolute timestamp when no visible relative Active text was returned.
            active = new.active?.takeIf { it.isNotBlank() },
            activeRelative = new.activeRelative?.takeIf { it.isNotBlank() },
            registrationRelative = new.registrationRelative?.takeIf { it.isNotBlank() },
            activeAtEpochMs = new.activeAtEpochMs ?: old.activeAtEpochMs,
            location = new.location?.takeIf { it.isNotBlank() } ?: old.location,
            ipAddress = new.ipAddress?.takeIf { it.isNotBlank() } ?: old.ipAddress,
            registration = new.registration?.takeIf { it.isNotBlank() } ?: old.registration,
            registrationAtEpochMs = new.registrationAtEpochMs ?: old.registrationAtEpochMs,
            isPremiumMember = new.isPremiumMember || old.isPremiumMember,
            paymentHeaders = new.paymentHeaders.takeIf { it.isNotEmpty() } ?: old.paymentHeaders,
            payments = new.payments.takeIf { it.isNotEmpty() } ?: old.payments
        )
        return fresh.copy(
            displayName = fresh.displayName?.takeIf { it.isNotBlank() } ?: cached.displayName,
            membershipExpiresAtEpochMs = fresh.membershipExpiresAtEpochMs ?: cached.membershipExpiresAtEpochMs,
            membershipSubscriptionLabel = fresh.membershipSubscriptionLabel?.takeIf { it.isNotBlank() }
                ?: cached.membershipSubscriptionLabel,
            membershipExpiryLabel = fresh.membershipExpiryLabel?.takeIf { it.isNotBlank() }
                ?: cached.membershipExpiryLabel,
            registrationLabel = fresh.registrationLabel?.takeIf { it.isNotBlank() } ?: cached.registrationLabel,
            profile = mergedProfile
        )
    }

    private fun saveAccountCache(state: AccountState.SignedIn) {
        val profile = state.profile
        val payments = org.json.JSONArray()
        profile.payments.take(3).forEach { payment ->
            payments.put(JSONObject()
                .put("status", payment.status).put("date", payment.date).put("amount", payment.amount)
                .put("purchaserId", payment.purchaserId).put("subscription", payment.subscription)
                .put("expiry", payment.expiry).put("isActive", payment.isActive))
        }
        val value = JSONObject()
            .put("displayName", state.displayName ?: JSONObject.NULL)
            .put("membershipExpiresAtEpochMs", state.membershipExpiresAtEpochMs ?: JSONObject.NULL)
            .put("membershipSubscriptionLabel", state.membershipSubscriptionLabel ?: JSONObject.NULL)
            .put("membershipExpiryLabel", state.membershipExpiryLabel ?: JSONObject.NULL)
            .put("registrationLabel", state.registrationLabel ?: JSONObject.NULL)
            .put("email", profile.email ?: JSONObject.NULL)
            .put("active", profile.active ?: JSONObject.NULL)
            .put("activeRelative", profile.activeRelative ?: JSONObject.NULL)
            .put("registrationRelative", profile.registrationRelative ?: JSONObject.NULL)
            .put("activeAtEpochMs", profile.activeAtEpochMs ?: JSONObject.NULL)
            .put("location", profile.location ?: JSONObject.NULL)
            .put("ipAddress", profile.ipAddress ?: JSONObject.NULL)
            .put("registration", profile.registration ?: JSONObject.NULL)
            .put("registrationAtEpochMs", profile.registrationAtEpochMs ?: JSONObject.NULL)
            .put("isPremiumMember", profile.isPremiumMember)
            .put("paymentHeaders", org.json.JSONArray(profile.paymentHeaders))
            .put("payments", payments).toString()
        if (sessionPrefs.getString("account_profile_cache", null) != value) {
            sessionPrefs.edit().putString("account_profile_cache", value).commit()
        }
    }

    override suspend fun cachedState(): AccountState = withContext(Dispatchers.IO) {
        if (!hasActiveSessionCookie()) {
            val saved = readRememberedCredentials()
            if (saved != null) {
                recordSessionDiagnostic("automatic sign-in started reason=no_active_session")
                val restored = signIn(SignInRequest(saved.first, saved.second.toCharArray(), rememberMe = true))
                recordSessionDiagnostic("automatic sign-in finished reason=no_active_session result=${restored.javaClass.simpleName}")
                return@withContext restored
            }
            return@withContext AccountState.SignedOut
        }
        val cached = runCatching { JSONObject(sessionPrefs.getString("account_profile_cache", "{}")) }.getOrNull()
            ?: return@withContext AccountState.SignedIn(displayName = cleanDisplayName(signedInName))
        fun nullableString(key: String) = cached.optString(key).takeIf { it.isNotBlank() && it != "null" }
        fun nullableLong(key: String) = if (cached.isNull(key) || !cached.has(key)) null else cached.optLong(key).takeIf { it > 0L }
        val paymentsJson = cached.optJSONArray("payments") ?: org.json.JSONArray()
        val payments = (0 until paymentsJson.length()).mapNotNull { i ->
            paymentsJson.optJSONObject(i)?.let { p -> AccountPayment(
                status=p.optString("status"), date=p.optString("date"), amount=p.optString("amount"),
                purchaserId=p.optString("purchaserId"), subscription=p.optString("subscription"),
                expiry=p.optString("expiry"), isActive=p.optBoolean("isActive")
            ) }
        }.take(3)
        AccountState.SignedIn(
            displayName=nullableString("displayName"),
            membershipExpiresAtEpochMs=nullableLong("membershipExpiresAtEpochMs"),
            membershipSubscriptionLabel=nullableString("membershipSubscriptionLabel"),
            membershipExpiryLabel=nullableString("membershipExpiryLabel"),
            registrationLabel=nullableString("registrationLabel"),
            profile=AccountProfile(
                email=nullableString("email"), active=nullableString("active"),
                activeRelative=nullableString("activeRelative"),
                registrationRelative=nullableString("registrationRelative"),
                activeAtEpochMs=nullableLong("activeAtEpochMs"), location=nullableString("location"),
                ipAddress=nullableString("ipAddress"), registration=nullableString("registration"),
                registrationAtEpochMs=nullableLong("registrationAtEpochMs"),
                isPremiumMember=cached.optBoolean("isPremiumMember"),
                paymentHeaders=(0 until (cached.optJSONArray("paymentHeaders")?.length() ?: 0))
                    .mapNotNull { cached.optJSONArray("paymentHeaders")?.optString(it) },
                payments=payments
            )
        )
    }

    override suspend fun currentState(): AccountState = withContext(Dispatchers.IO) {
        // The encrypted cookie store is authoritative. The in-memory flag can
        // be reset when Android recreates the app process during an APK update.
        signedIn = hasActiveSessionCookie()
        if (!signedIn) {
            recordSessionDiagnostic("account check skipped reason=no_restored_active_sid cookies=${cookieSummary()}")
            return@withContext AccountState.SignedOut
        }
        recordSessionDiagnostic("account check begin path=/account/?lang=tamil activeSid=${hasActiveSessionCookie()} cookieNames=${cookieNames()} cookies=${cookieSummary()}")
        runCatching {
            val accountPage = request("GET", "/account/?lang=tamil", "$baseUrl/")
            val responsePath = lastResponsePath
            if (responsePath?.trimEnd('/') == "/login") {
                recordSessionDiagnostic("account check rejected reason=server_login_redirect finalPath=$responsePath action=retain_saved_cookies")
                val saved = readRememberedCredentials()
                if (saved != null) {
                    recordSessionDiagnostic("automatic sign-in started reason=session_rejected")
                    val restored = signIn(SignInRequest(saved.first, saved.second.toCharArray(), rememberMe = true))
                    recordSessionDiagnostic("automatic sign-in finished reason=session_rejected result=${restored.javaClass.simpleName}")
                    return@withContext restored
                }
                return@withContext AccountState.Error(
                    "Einthusan no longer accepts this TV's saved session. Sign in again on this TV. Your saved session data has been retained.",
                    sessionRejected = true
                )
            }
            val hasProfile = accountPage.contains("profile", true)
            val hasLogout = accountPage.contains("logout", true)
            val hasSignOut = accountPage.contains("sign out", true)
            val looksSignedIn = hasProfile || hasLogout || hasSignOut
            recordSessionDiagnostic("account check result markers profile=$hasProfile logout=$hasLogout signOut=$hasSignOut responseLength=${accountPage.length} activeSid=${hasActiveSessionCookie()} cookieNames=${cookieNames()} cookies=${cookieSummary()}")
            if (!looksSignedIn) {
                recordSessionDiagnostic("account check inconclusive action=retain_saved_cookies")
                // Einthusan may return a challenge, maintenance page or changed account markup.
                // Do not erase a valid saved session based on an inconclusive HTML response.
                // Only an explicit user sign-out clears the encrypted cookies.
                AccountState.Error("Einthusan could not confirm the saved session. Your sign-in has been kept; try again shortly.")
            } else {
                recordSessionDiagnostic("account check confirmed signed_in=true")
                persistCookies()
                val subscriptionLabel = extractMembershipSubscriptionLabel(accountPage)
                val expiryLabel = extractMembershipExpiryLabel(accountPage)
                val registrationLabel = extractRegistrationLabel(accountPage)
                val parsedProfile = extractAccountProfile(accountPage)
                recordSessionDiagnostic(accountParseDiagnostic(accountPage, parsedProfile))
                recordSanitisedActiveHtml(accountPage)
                val paymentHistoryVisible = accountPage.contains("Payment History", true)
                val premiumVisible = accountPage.contains("Premium", true)
                val relativeExpiryVisible = Regex(
                    """(?i)\bin\s+\d+\s+(?:years?|months?|weeks?|days?)\b"""
                ).containsMatchIn(Html.fromHtml(accountPage, Html.FROM_HTML_MODE_LEGACY).toString())
                recordSessionDiagnostic(
                    "account membership parse paymentHistory=$paymentHistoryVisible premium=$premiumVisible subscriptionFound=${subscriptionLabel != null} subscription=${subscriptionLabel?.take(60)} relativeExpiry=$relativeExpiryVisible expiryFound=${expiryLabel != null} expiry=${expiryLabel?.take(60)} registrationFound=${registrationLabel != null} htmlLength=${accountPage.length} structure=${paymentHistoryStructureDiagnostic(accountPage)}"
                )
                AccountState.SignedIn(
                    displayName = cleanDisplayName(signedInName),
                    membershipExpiresAtEpochMs = extractMembershipExpiryEpochMs(accountPage),
                    membershipSubscriptionLabel = subscriptionLabel,
                    membershipExpiryLabel = expiryLabel,
                    registrationLabel = registrationLabel,
                    profile = parsedProfile
                ).let { mergeWithCachedState(it).also(::saveAccountCache) }
            }
        }.getOrElse {
            recordSessionDiagnostic("account check failed type=${it.javaClass.simpleName} message=${it.message?.take(160)} cookies=${cookieSummary()}")
            AccountState.Error("Could not verify your Einthusan session: " + (it.message ?: "connection error"))
        }
    }

    override suspend fun signIn(signInRequest: SignInRequest): AccountState = withContext(Dispatchers.IO) {
        val email = signInRequest.usernameOrEmail.trim()
        val password = String(signInRequest.password)
        signInRequest.password.fill('\u0000')
        if (email.isBlank() || password.isBlank()) return@withContext AccountState.Error("Enter your email and password.")
        try {
            val language = "tamil"
            // Sign-out must not discard Einthusan's CSRF/device cookies. If this
            // installation has no CSRF cookie, visit the site root first so the
            // server can issue a fresh one before requesting the login form.
            if (cookies.cookieStore.cookies.none { it.name.equals("_gorilla_csrf", true) && !it.hasExpired() }) {
                request("GET", "/?lang=$language", referer = "$baseUrl/")
            }
            recordSessionDiagnostic("login preflight cookieNames=${cookieNames()}")
            val loginPage = request("GET", "/login/?lang=$language", referer = "$baseUrl/")
            val loginPagePath = lastResponsePath?.trimEnd('/')
            val csrfCookiePresent = cookies.cookieStore.cookies.any {
                it.name.equals("_gorilla_csrf", true) && !it.hasExpired()
            }
            val csrf = Regex("""data-pageid=["'](.*?)["']""", RegexOption.IGNORE_CASE)
                .find(loginPage)?.groupValues?.getOrNull(1)
                ?.replace("&#43;", "+") ?: return@withContext AccountState.Error("Einthusan did not provide a sign-in token. Please try again.")
            val loginDocument = Jsoup.parse(loginPage)
            val loginFormPresent = loginDocument.select("input[type=password], input[name=Password], input[name=password]").isNotEmpty()
            recordSessionDiagnostic(
                "login page path=${loginPagePath ?: "unknown"} csrfPresent=true csrfCookie=$csrfCookiePresent csrfLength=${csrf.length} loginForm=$loginFormPresent htmlLength=${loginPage.length} cookieNames=${cookieNames()}"
            )
            if (!loginFormPresent) {
                return@withContext AccountState.Error(
                    "Einthusan did not return its sign-in form. Please wait a little and try again; your password was not submitted."
                )
            }
            if (!csrfCookiePresent) {
                return@withContext AccountState.Error(
                    "Einthusan did not issue its sign-in security cookie. Please try again shortly; your password was not submitted."
                )
            }
            val payload = JSONObject().put("Email", email).put("Password", password)
            val form = listOf(
                "xEvent" to "Login",
                "xJson" to payload.toString(),
                "arcVersion" to "3",
                "appVersion" to "59",
                "tabID" to csrf + "48",
                "gorilla.csrf.Token" to csrf
            ).joinToString("&") { (key, value) ->
                URLEncoder.encode(key, "UTF-8") + "=" + URLEncoder.encode(value, "UTF-8")
            }
            val response = request(
                "POST", "/ajax/login/?lang=$language",
                referer = "$baseUrl/login/?lang=$language",
                body = form
            )
            val loginJson = runCatching { JSONObject(response) }.getOrNull()
            val event = loginJson?.optString("Event")?.takeIf { it.isNotBlank() }
            val responseMessage = loginJson?.optString("Message")
                ?.takeIf { it.isNotBlank() }
                ?: loginJson?.optString("message")?.takeIf { it.isNotBlank() }
            val responseKeys = loginJson?.keys()?.asSequence()?.toList()?.sorted()?.joinToString(",") ?: "non-json"
            val messageClass = when {
                responseMessage.isNullOrBlank() -> "none"
                Regex("(?i)captcha|robot|challenge").containsMatchIn(responseMessage) -> "challenge"
                Regex("(?i)csrf|token").containsMatchIn(responseMessage) -> "csrf"
                Regex("(?i)password|credential|email|invalid|incorrect").containsMatchIn(responseMessage) -> "credentials"
                Regex("(?i)limit|busy|try again|temporar").containsMatchIn(responseMessage) -> "temporary"
                else -> "other"
            }
            recordSessionDiagnostic(
                "login response json=${loginJson != null} keys=$responseKeys event=${event ?: "none"} messageClass=$messageClass messagePresent=${!responseMessage.isNullOrBlank()} responseLength=${response.length} activeSid=${hasActiveSessionCookie()} cookieNames=${cookieNames()}"
            )
            if (event != "redirect" && !response.contains("success", true)) {
                return@withContext AccountState.Error(
                    runCatching { JSONObject(response).optString("message") }.getOrNull()
                        ?.takeIf { it.isNotBlank() } ?: "Einthusan did not accept those sign-in details."
                )
            }
            val accountPage = request(
                "GET",
                "/account/?flashmessage=success%3A%3A%3AYou+are+now+logged+in.&lang=$language",
                referer = "$baseUrl/login/?lang=$language"
            )
            // A cached account page can still contain the full PGAccount profile and
            // payment history after the server has rejected authentication. Those
            // fields remain available for display, but they are not proof of a live
            // session. Only accept sign-in when Einthusan issued its active sid cookie
            // and the account request stayed on the account page.
            val activeSession = hasActiveSessionCookie()
            val accountResponsePath = lastResponsePath?.trimEnd('/')
            val accountMarkupPresent = accountPage.contains("PGAccount", true) ||
                accountPage.contains("profile", true)
            recordSessionDiagnostic(
                "sign-in verification activeSid=$activeSession accountPath=${accountResponsePath ?: "unknown"} accountMarkup=$accountMarkupPresent"
            )
            if (!activeSession || accountResponsePath != "/account" || !accountMarkupPresent) {
                signedIn = false
                signedInName = null
                return@withContext AccountState.Error(
                    "Einthusan did not establish a valid session. Please try signing in again."
                )
            }
            signedInName = Regex("<h2[^>]*>(.*?)</h2>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                .find(accountPage)?.groupValues?.getOrNull(1)?.let(::cleanDisplayName)
            signedIn = true
            if (signInRequest.rememberMe) saveRememberedCredentials(email, password)
            else clearRememberedCredentials()
            persistCookies()
            val parsedProfile = extractAccountProfile(accountPage)
            recordSessionDiagnostic(accountParseDiagnostic(accountPage, parsedProfile))
                recordSanitisedActiveHtml(accountPage)
            AccountState.SignedIn(
                displayName = cleanDisplayName(signedInName),
                membershipExpiresAtEpochMs = extractMembershipExpiryEpochMs(accountPage),
                membershipSubscriptionLabel = extractMembershipSubscriptionLabel(accountPage),
                membershipExpiryLabel = extractMembershipExpiryLabel(accountPage),
                registrationLabel = extractRegistrationLabel(accountPage),
                profile = parsedProfile
            ).let { mergeWithCachedState(it).also(::saveAccountCache) }
        } catch (error: Exception) {
            AccountState.Error(error.message ?: "Unable to sign in.")
        } finally {
            signInRequest.password.fill('\u0000')
        }
    }


    private data class BrowserExtraction(val url: String? = null, val error: String? = null)

    /**
     * Mirrors the published Einthusan Stremio resolver: let Einthusan's own page JavaScript
     * populate #download-content, then read the resulting short-lived media URL.
     */
    private suspend fun extractDownloadUrlInWebView(pageUrl: String, quality: PlaybackRequest.Quality): BrowserExtraction =
        withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { continuation ->
                val handler = Handler(Looper.getMainLooper())
                val webView = WebView(appContext)
                var completed = false
                lateinit var poll: Runnable
                lateinit var timeout: Runnable

                fun finish(result: BrowserExtraction) {
                    if (completed) return
                    completed = true
                    handler.removeCallbacks(poll)
                    handler.removeCallbacks(timeout)
                    runCatching {
                        webView.stopLoading()
                        webView.webViewClient = WebViewClient()
                        webView.destroy()
                    }
                    if (continuation.isActive) continuation.resume(result)
                }

                poll = object : Runnable {
                    override fun run() {
                        if (completed) return
                        val script = """
                            (function() {
                              var body = (document.body && document.body.innerText) || '';
                              if (/Go Premium/i.test(body)) return JSON.stringify({error:'PREMIUM'});
                              if (/SERVERS ARE ALMOST AT CAPACITY/i.test(body)) return JSON.stringify({error:'BUSY'});
                              if ('${quality.name}' === 'FOUR_K') {
                                window.__etvTrue4kPollCount = (window.__etvTrue4kPollCount || 0) + 1;
                                if (!window.__etvTrue4kRequested) {
                                  var qualityButton = document.querySelector('#quality_true4k');
                                  if (!qualityButton) {
                                    if (window.__etvTrue4kPollCount >= 10) {
                                      function safeUrlInfo(raw) {
                                        if (!raw) return null;
                                        try {
                                          var parsed = new URL(raw, location.href);
                                          return {
                                            protocol: parsed.protocol,
                                            host: parsed.host,
                                            path: parsed.pathname.slice(0, 180),
                                            extension: (parsed.pathname.lastIndexOf('.') > parsed.pathname.lastIndexOf('/') ? parsed.pathname.slice(parsed.pathname.lastIndexOf('.') + 1, parsed.pathname.lastIndexOf('.') + 6) : ''),
                                            queryKeys: Array.from(parsed.searchParams.keys()).slice(0, 12)
                                          };
                                        } catch (e) { return {parseable:false}; }
                                      }
                                      var download = document.querySelector('#download-content');
                                      var downloadHref = download ? (download.href || download.getAttribute('href') || download.getAttribute('data-href') || download.getAttribute('data-url') || '') : '';
                                      var controls = Array.from(document.querySelectorAll('button,a,[role="button"],[id],[class]'))
                                        .filter(function(el) {
                                          var label = [el.id, el.className, el.getAttribute('aria-label'), el.getAttribute('title'), el.innerText]
                                            .join(' ');
                                          return /4k|true.?4k|quality/i.test(label);
                                        })
                                        .slice(0, 12)
                                        .map(function(el) {
                                          return {
                                            tag: el.tagName,
                                            id: el.id || '',
                                            className: (typeof el.className === 'string' ? el.className : '').slice(0, 160),
                                            text: (el.innerText || '').trim().slice(0, 100),
                                            ariaLabel: el.getAttribute('aria-label') || '',
                                            title: el.getAttribute('title') || '',
                                            hrefPresent: !!(el.href || el.getAttribute('href')),
                                            hrefInfo: safeUrlInfo(el.href || el.getAttribute('href') || ''),
                                            onclickPresent: el.hasAttribute('onclick'),
                                            dataAttributeNames: Array.from(el.attributes).map(function(attr) { return attr.name; }).filter(function(name) { return name.indexOf('data-') === 0; }).slice(0, 12)
                                          };
                                        });
                                      return JSON.stringify({
                                        error:'QUALITY_UNAVAILABLE',
                                        diagnostics:{
                                          pageReady: document.readyState,
                                          urlPath: location.pathname,
                                          qualitySelector:'#quality_true4k',
                                          qualityControls:controls,
                                          downloadElement: download ? {
                                            tag: download.tagName,
                                            id: download.id || '',
                                            className: (typeof download.className === 'string' ? download.className : '').slice(0, 160),
                                            text: (download.innerText || '').trim().slice(0, 100),
                                            hrefPresent: !!downloadHref,
                                            hrefInfo: safeUrlInfo(downloadHref),
                                            hrefAttributePresent: download.hasAttribute('href'),
                                            dataHrefPresent: download.hasAttribute('data-href'),
                                            dataUrlPresent: download.hasAttribute('data-url')
                                          } : null
                                        }
                                      });
                                    }
                                    return JSON.stringify({waiting:true, stage:'waiting_for_selector'});
                                  }
                                  qualityButton.click();
                                  window.__etvTrue4kRequested = true;
                                  return JSON.stringify({waiting:true, stage:'selector_clicked'});
                                }
                              }
                              function safeUrlInfo(raw) {
                                if (!raw) return null;
                                try {
                                  var parsed = new URL(raw, location.href);
                                  return {
                                    protocol: parsed.protocol,
                                    host: parsed.host,
                                    path: parsed.pathname.slice(0, 180),
                                    extension: (parsed.pathname.lastIndexOf('.') > parsed.pathname.lastIndexOf('/') ? parsed.pathname.slice(parsed.pathname.lastIndexOf('.') + 1, parsed.pathname.lastIndexOf('.') + 6) : ''),
                                    queryKeys: Array.from(parsed.searchParams.keys()).slice(0, 12)
                                  };
                                } catch (e) { return {parseable:false}; }
                              }
                              var button = document.querySelector('#download-content');
                              var href = button ? (
                                button.href ||
                                button.getAttribute('href') ||
                                button.getAttribute('data-href') ||
                                button.getAttribute('data-url') ||
                                ''
                              ) : '';
                              return JSON.stringify({
                                href: href,
                                stage: 'checking_download_link',
                                selectorFound: !!document.querySelector('#quality_true4k'),
                                selectorClicked: !!window.__etvTrue4kRequested,
                                downloadElementFound: !!button,
                                hrefPresent: !!href
                              });
                            })();
                        """.trimIndent()
                        webView.evaluateJavascript(script) { raw ->
                            if (completed) return@evaluateJavascript
                            val jsonText = runCatching {
                                org.json.JSONTokener(raw ?: "null").nextValue() as? String
                            }.getOrNull()
                            val payload = jsonText?.let { runCatching { JSONObject(it) }.getOrNull() }
                            when (payload?.optString("error")) {
                                "PREMIUM" -> finish(BrowserExtraction(error = "PREMIUM"))
                                "BUSY" -> finish(BrowserExtraction(error = "BUSY"))
                                "QUALITY_UNAVAILABLE" -> finish(
                                    BrowserExtraction(error = "4K selector was not found. Diagnostics: ${payload.optJSONObject("diagnostics") ?: payload}")
                                )
                                else -> {
                                    val href = payload?.optString("href")?.takeIf { it.isNotBlank() && it != "null" }
                                    if (href != null) finish(BrowserExtraction(url = href))
                                    else handler.postDelayed(this, 500)
                                }
                            }
                        }
                    }
                }

                timeout = Runnable {
                    val diagnosticScript = if (quality == PlaybackRequest.Quality.FOUR_K) {
                        """
                            (function() {
                              var button = document.querySelector('#download-content');
                              var href = button ? (button.href || button.getAttribute('href') || button.getAttribute('data-href') || button.getAttribute('data-url') || '') : '';
                              var controls = Array.from(document.querySelectorAll('button,a,[role="button"],[id],[class]'))
                                .filter(function(el) {
                                  var label = [el.id, el.className, el.getAttribute('aria-label'), el.getAttribute('title'), el.innerText].join(' ');
                                  return /4k|true.?4k|quality/i.test(label);
                                })
                                .slice(0, 12)
                                .map(function(el) {
                                  return {
                                    tag: el.tagName,
                                    id: el.id || '',
                                    className: (typeof el.className === 'string' ? el.className : '').slice(0, 160),
                                    text: (el.innerText || '').trim().slice(0, 100),
                                    ariaLabel: el.getAttribute('aria-label') || '',
                                    title: el.getAttribute('title') || '',
                                    hrefPresent: !!(el.href || el.getAttribute('href')),
                                    hrefInfo: safeUrlInfo(el.href || el.getAttribute('href') || ''),
                                    onclickPresent: el.hasAttribute('onclick'),
                                    dataAttributeNames: Array.from(el.attributes).map(function(attr) { return attr.name; }).filter(function(name) { return name.indexOf('data-') === 0; }).slice(0, 12)
                                  };
                                });
                              return JSON.stringify({
                                selectorFound: !!document.querySelector('#quality_true4k'),
                                selectorClicked: !!window.__etvTrue4kRequested,
                                pageReady: document.readyState,
                                urlPath: location.pathname,
                                qualityControls: controls,
                                downloadElementFound: !!button,
                                downloadElement: button ? {
                                  tag: button.tagName,
                                  id: button.id || '',
                                  className: (typeof button.className === 'string' ? button.className : '').slice(0, 160),
                                  text: (button.innerText || '').trim().slice(0, 100),
                                  hrefPresent: !!href,
                                  hrefInfo: safeUrlInfo(href),
                                  hrefAttributePresent: button.hasAttribute('href'),
                                  dataHrefPresent: button.hasAttribute('data-href'),
                                  dataUrlPresent: button.hasAttribute('data-url')
                                } : null
                              });
                            })();
                        """.trimIndent()
                    } else null
                    if (diagnosticScript == null) {
                        finish(BrowserExtraction(error = "Einthusan's page did not expose a download link after running its player scripts."))
                    } else {
                        webView.evaluateJavascript(diagnosticScript) { raw ->
                            val details = runCatching {
                                val text = org.json.JSONTokener(raw ?: "null").nextValue() as? String
                                text?.let(::JSONObject)
                            }.getOrNull()
                            finish(BrowserExtraction(error =
                                "4K link extraction timed out. Diagnostics: ${details ?: "unavailable"}"
                            ))
                        }
                    }
                }

                webView.settings.javaScriptEnabled = true
                webView.settings.domStorageEnabled = true
                webView.settings.loadsImagesAutomatically = false
                webView.settings.mediaPlaybackRequiresUserGesture = false
                webView.settings.userAgentString =
                    "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
                webView.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, url: String?) {
                        if (!completed) handler.postDelayed(poll, 900)
                    }
                }

                val webCookies = WebCookieManager.getInstance()
                webCookies.setAcceptCookie(true)
                cookies.cookieStore.cookies.filterNot { it.hasExpired() }.forEach { cookie ->
                    val cookieText = buildString {
                        append(cookie.name).append('=').append(cookie.value)
                        append("; path=").append(cookie.path ?: "/")
                        if (cookie.secure) append("; secure")
                    }
                    webCookies.setCookie(baseUrl, cookieText)
                }
                webCookies.flush()

                continuation.invokeOnCancellation {
                    handler.post { finish(BrowserExtraction(error = "Playback resolution cancelled.")) }
                }
                handler.postDelayed(timeout, 35_000)
                webView.loadUrl(pageUrl, mapOf("Referer" to "$baseUrl/"))
            }
        }

    private fun toEinthusanCdnUrl(mediaUrl: String): String = runCatching {
        val uri = Uri.parse(mediaUrl)
        if (!uri.encodedPath.orEmpty().contains("/etv/")) return mediaUrl
        val path = uri.encodedPath.orEmpty()
        val cdnPath = if (path.startsWith("/d/")) path else "/d$path"
        uri.buildUpon()
            .scheme("https")
            .authority("cdn2.einthusan.io")
            .encodedPath(cdnPath)
            .apply {
                if (uri.getQueryParameter("p") == null) appendQueryParameter("p", "priority")
            }
            .build()
            .toString()
    }.getOrDefault(mediaUrl)

    /**
     * Resolves a movie through Einthusan's own watch page and AJAX player handshake.
     * The site's response controls access and quality; no stream URL is fabricated or cached.
     */
    suspend fun resolveMovie(movieId: String, language: String, quality: PlaybackRequest.Quality, allowGuest: Boolean = false): PlaybackResult =
        withContext(Dispatchers.IO) {
            if (!signedIn && !allowGuest) return@withContext PlaybackResult.Unavailable("Sign in or choose Guest Mode before playing this title.")
            if (allowGuest && quality in setOf(PlaybackRequest.Quality.UHD, PlaybackRequest.Quality.FOUR_K, PlaybackRequest.Quality.AUTO)) {
                return@withContext PlaybackResult.Unavailable("UHD and 4K streaming are not available in Guest Mode.")
            }
            val safeId = movieId.trim()
            val safeLanguage = language.trim().lowercase()
            if (safeId.isBlank() || !safeLanguage.matches(Regex("[a-z]+"))) {
                return@withContext PlaybackResult.Unavailable("This title is missing a valid Einthusan movie ID or language.")
            }
            try {
                val encodedMovieId = URLEncoder.encode(safeId, "UTF-8")
                val browserPageUrl = buildString {
                    append("$baseUrl/movie/watch/").append(encodedMovieId).append("/?lang=").append(safeLanguage)
                    if (quality == PlaybackRequest.Quality.UHD) append("&uhd=true")
                }

                // Fast path for pages that already include the final UHD download anchor
                // in their server-rendered HTML. This avoids starting a WebView and waiting
                // for page JavaScript when Einthusan has already supplied the direct link.
                if (quality == PlaybackRequest.Quality.UHD) {
                    val fastHtml = runCatching {
                        request(
                            "GET",
                            "/movie/watch/$encodedMovieId/?lang=$safeLanguage&uhd=true",
                            "$baseUrl/",
                            connectTimeoutMs = 3_500,
                            readTimeoutMs = 3_500
                        )
                    }.getOrDefault("")
                    val anchor = Regex(
                        """<[^>]+\bid=["']download-content["'][^>]*>""",
                        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
                    ).find(fastHtml)?.value
                    val href = anchor?.let {
                        Regex("""href=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                            .find(it)?.groupValues?.getOrNull(1)
                    }?.replace("&amp;", "&")
                    if (!href.isNullOrBlank()) {
                        val absoluteUrl = if (href.startsWith("/")) "$baseUrl$href" else href
                        val cdnUrl = toEinthusanCdnUrl(absoluteUrl)
                        if (Regex("/B[^/]+\\.mp4", RegexOption.IGNORE_CASE).containsMatchIn(cdnUrl)) {
                            return@withContext PlaybackResult.Ready(listOf(PlaybackSource(
                                url = cdnUrl,
                                label = "UHD",
                                mimeType = "video/mp4",
                                headers = mapOf(
                                    "Referer" to browserPageUrl,
                                    "User-Agent" to "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
                                )
                            )))
                        }
                    }
                }

                // Primary resolver: execute Einthusan's page scripts in Android WebView and
                // read the same #download-content URL used by the published Stremio addon.
                val browserResult = extractDownloadUrlInWebView(browserPageUrl, quality)
                when (browserResult.error) {
                    "PREMIUM" -> return@withContext PlaybackResult.Unavailable("This title or quality requires an eligible Einthusan Premium account.")
                    "BUSY" -> return@withContext PlaybackResult.Unavailable("Einthusan servers are busy. Please try again shortly.")
                    "QUALITY_UNAVAILABLE" -> return@withContext PlaybackResult.Unavailable("Einthusan does not expose the true 4K selector on this title's watch page.")
                }
                browserResult.url?.let { rawUrl ->
                    val mediaUrl = if (rawUrl.startsWith("/")) "$baseUrl$rawUrl" else rawUrl
                    if (mediaUrl.startsWith("https://") || mediaUrl.startsWith("http://")) {
                        val cdnUrl = toEinthusanCdnUrl(mediaUrl)
                        val isUhd = Regex("/B[^/]+\\.mp4", RegexOption.IGNORE_CASE).containsMatchIn(cdnUrl)
                        // A requested tier is not evidence of the returned stream's
                        // quality. Only a positively identified UHD MP4 is labelled;
                        // generic direct links remain unclassified for badge purposes.
                        val sourceLabel = when {
                            quality == PlaybackRequest.Quality.FOUR_K && isUhd -> "4K"
                            isUhd -> "UHD"
                            else -> "Einthusan Direct"
                        }
                        return@withContext PlaybackResult.Ready(listOf(PlaybackSource(
                            url = cdnUrl,
                            label = sourceLabel,
                            mimeType = "video/mp4",
                            headers = mapOf(
                                "Referer" to browserPageUrl,
                                "User-Agent" to "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
                            )
                        )))
                    }
                }

                // True 4K is a separate selector/direct-link flow; the legacy AJAX/HLS
                // handshake does not resolve it. Preserve the WebView failure details instead
                // of replacing them with a generic "no direct link" message.
                if (quality == PlaybackRequest.Quality.FOUR_K) {
                    return@withContext PlaybackResult.Unavailable(
                        browserResult.error ?: "Einthusan did not expose a usable direct true 4K stream link."
                    )
                }

                // Fallback to the legacy AJAX/HLS resolver if the page does not expose a direct link.
                val referer = "$baseUrl/"
                var watchPath = "/movie/watch/${URLEncoder.encode(safeId, "UTF-8")}/?lang=$safeLanguage"
                val watchHtml = request("GET", watchPath, referer)
                if (watchHtml.contains("Go Premium", true)) {
                    return@withContext PlaybackResult.Unavailable("This quality or title requires an eligible Einthusan Premium account.")
                }
                if (watchHtml.contains("SERVERS ARE ALMOST AT CAPACITY", true)) {
                    return@withContext PlaybackResult.Unavailable("Einthusan servers are busy. Please try again shortly.")
                }
                if (quality == PlaybackRequest.Quality.UHD) watchPath += "&uhd=true"
                if (quality == PlaybackRequest.Quality.FOUR_K) return@withContext PlaybackResult.Unavailable("Einthusan true 4K selection did not return a direct stream link.")
                val page = if (quality == PlaybackRequest.Quality.UHD) request("GET", watchPath, referer) else watchHtml
                if (page.contains("Go Premium", true)) {
                    return@withContext PlaybackResult.Unavailable("UHD playback requires an eligible Einthusan Premium account.")
                }
                if (page.contains("SERVERS ARE ALMOST AT CAPACITY", true)) {
                    return@withContext PlaybackResult.Unavailable("Einthusan servers are busy. Please try again shortly.")
                }
                val ejp = Regex("""data-ejpingables=["'](.*?)["']""", RegexOption.IGNORE_CASE)
                    .find(page)?.groupValues?.getOrNull(1)
                    ?.takeIf { it.isNotBlank() }
                    ?: return@withContext PlaybackResult.Unavailable("Einthusan did not provide a playback token for this title.")
                val csrf = Regex("""data-pageid=["'](.*?)["']""", RegexOption.IGNORE_CASE)
                    .find(page)?.groupValues?.getOrNull(1)
                    ?.replace("&#43;", "+")
                    ?.replace("&amp;", "&")
                    ?: return@withContext PlaybackResult.Unavailable("Einthusan did not provide a playback security token.")
                val payload = JSONObject().put("EJOutcomes", ejp).put("NativeHLS", false)
                val form = listOf(
                    "xEvent" to "UIVideoPlayer.PingOutcome",
                    "xJson" to payload.toString(),
                    "arcVersion" to "3",
                    "appVersion" to "59",
                    "gorilla.csrf.Token" to csrf
                ).joinToString("&") { (key, value) ->
                    URLEncoder.encode(key, "UTF-8") + "=" + URLEncoder.encode(value, "UTF-8")
                }
                // Einthusan expects the language on the AJAX endpoint as well as on
                // the watch page. UHD requests must carry the same quality flag on both.
                val ajaxPath = buildString {
                    append("/ajax/movie/watch/${URLEncoder.encode(safeId, "UTF-8")}/?lang=")
                    append(URLEncoder.encode(safeLanguage, "UTF-8"))
                    if (quality == PlaybackRequest.Quality.UHD) append("&uhd=true")
                }
                // Match Einthusan's player handshake: the AJAX ping is referred from the
                // language browse page, not from the watch URL itself.
                val browseReferer = "$baseUrl/movie/browse/?lang=$safeLanguage"
                val response = request("POST", ajaxPath, browseReferer, form)
                val responseJson = runCatching { JSONObject(response) }.getOrNull()
                    ?: return@withContext PlaybackResult.Unavailable("Einthusan returned an unexpected playback response: " + response.take(180))
                val data = responseJson.optJSONObject("Data")
                val encoded = data?.optString("EJLinks")?.takeIf { it.isNotBlank() }
                if (encoded == null) {
                    val eventMessage = data?.optString("Message")?.takeIf { it.isNotBlank() }
                        ?: responseJson.optString("Message").takeIf { it.isNotBlank() }
                    return@withContext PlaybackResult.Unavailable(eventMessage ?: "Einthusan did not return a stream link. The title or server may not be available.")
                }
                if (encoded.startsWith("/ratelimited/", true)) {
                    return@withContext PlaybackResult.Unavailable("Einthusan has temporarily rate-limited playback. Please wait a few minutes and try again.")
                }
                // Match the public Kodi integration's EJLinks envelope decoding; the decoded URL
                // is still issued by Einthusan after its own watch-page and entitlement checks.
                if (encoded.length < 14) return@withContext PlaybackResult.Unavailable("Einthusan returned an incomplete playback response.")
                val decodedEnvelope = encoded.take(10) + encoded.last() + encoded.substring(12, encoded.length - 1)
                val envelope = String(Base64.decode(decodedEnvelope, Base64.DEFAULT), Charsets.UTF_8)
                val hls = JSONObject(envelope).optString("HLSLink")
                    .takeIf { it.startsWith("https://") }
                    ?: return@withContext PlaybackResult.Unavailable("Einthusan returned an invalid playback link.")
                PlaybackResult.Ready(listOf(PlaybackSource(
                    url = hls,
                    // A generic HLS response does not prove that the selected
                    // rendition is UHD. Only the direct UHD MP4 path above is
                    // positively identifiable, so keep this source unclassified.
                    // The generic HLS fallback does not expose its actual rendition,
                    // even when an SD/HD probe was requested. Keep it unclassified so
                    // availability checks cannot invent a quality badge.
                    label = "Einthusan HLS",
                    mimeType = "application/x-mpegURL",
                    headers = mapOf("Referer" to "$baseUrl$watchPath", "User-Agent" to "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36")
                )))
            } catch (error: Exception) {
                PlaybackResult.Failure(error.message ?: "Unable to resolve Einthusan playback.", error)
            }
        }

    override suspend fun signOut() = withContext(Dispatchers.IO) {
        recordSessionDiagnostic("explicit sign out requested")
        signedIn = false
        signedInName = null
        clearRememberedCredentials()
        // Remove only the authenticated session. Keep _gorilla_csrf and tid:
        // Einthusan's login POST requires the CSRF/device context created before
        // sign-in, and clearing every cookie made the next login fail on this TV.
        cookies.cookieStore.cookies.toList()
            .filter { it.name.equals("sid", ignoreCase = true) }
            .forEach { cookie ->
                val domain = (cookie.domain ?: "einthusan.tv").removePrefix(".")
                val path = cookie.path ?: "/"
                runCatching { cookies.cookieStore.remove(URI("https://$domain$path"), cookie) }
            }
        persistCookies()
        recordSessionDiagnostic("sign out complete retainedCookieNames=${cookieNames()} activeSid=${hasActiveSessionCookie()}")
        Unit
    }

    private fun decodeHtml(value: String): String =
        android.text.Html.fromHtml(value, android.text.Html.FROM_HTML_MODE_LEGACY).toString()

    private fun request(
        method: String,
        path: String,
        referer: String,
        body: String? = null,
        connectTimeoutMs: Int = 15_000,
        readTimeoutMs: Int = 20_000
    ): String {
        val url = URL(baseUrl.trimEnd('/') + path)
        val requestCookies = cookies.get(url.toURI(), emptyMap())
        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36")
            setRequestProperty("Origin", baseUrl)
            setRequestProperty("Referer", referer)
            setRequestProperty("Accept", "text/html,application/json")
            requestCookies.forEach { (key, values) ->
                values.forEach { setRequestProperty(key, it) }
            }
            if (body != null) {
                doOutput = true
                setRequestProperty("X-Requested-With", "XMLHttpRequest")
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            }
        }
        try {
            if (body != null) connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            lastResponsePath = connection.url.path
            val responseHeaders = connection.headerFields
            cookies.put(url.toURI(), responseHeaders)
            val refreshedCookieNames = responseHeaders.entries
                .filter { it.key.equals("Set-Cookie", ignoreCase = true) }
                .flatMap { it.value.orEmpty() }
                .mapNotNull { header -> header.substringBefore('=')?.trim()?.takeIf { it.isNotBlank() } }
                .toSet()
            if (path.startsWith("/account/") || path.startsWith("/login/") || path.startsWith("/ajax/login/")) {
                val sentNames = requestCookies.values.flatten().flatMap { header ->
                    header.split(";").mapNotNull { it.trim().substringBefore('=').takeIf(String::isNotBlank) }
                }.distinct().sorted().joinToString(",").ifBlank { "none" }
                val receivedNames = responseHeaders.entries
                    .filter { it.key.equals("Set-Cookie", ignoreCase = true) }
                    .flatMap { it.value.orEmpty() }
                    .mapNotNull { it.substringBefore('=').trim().takeIf(String::isNotBlank) }
                    .distinct().sorted().joinToString(",").ifBlank { "none" }
                recordSessionDiagnostic("HTTP $method ${url.path} status=$status finalPath=${connection.url.path} sentCookieNames=$sentNames receivedCookieNames=$receivedNames activeSidAfter=${hasActiveSessionCookie()} cookieNamesAfter=${cookieNames()}")
            }
            persistCookies(refreshedCookieNames)
            val stream = if (status in 200..299 || status in 300..399) connection.inputStream else connection.errorStream
            return stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        } finally {
            connection.disconnect()
        }
    }
}
