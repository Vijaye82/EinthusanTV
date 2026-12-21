package tv.einthusan.app.account

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Pure HTML-to-model parser for the Einthusan PGAccount page.
 * Kept free of Android APIs so the production parser can be exercised by JVM tests.
 */
internal object AccountProfileHtmlParser {
    fun parse(html: String, nowEpochMs: Long = System.currentTimeMillis()): AccountProfile {
        val document = Jsoup.parse(html)
        fun clean(value: String?): String? = value?.replace(Regex("\\s+"), " ")?.trim()
            ?.takeIf { it.isNotBlank() }?.take(180)
        fun key(value: String) = value.replace(Regex("[^A-Za-z]+"), "").lowercase(Locale.ROOT)
        fun titleCaseWords(value: String): String = value.split(" ").joinToString(" ") { word ->
            word.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }
        }

        val account = document.getElementById("PGAccount")
            ?: document.getElementById("PGaccount")
            ?: document.getAllElements().firstOrNull { it.id().equals("PGAccount", true) }
        val profile = account?.selectFirst(".wrapper .profile, .profile")
            ?: document.selectFirst(".profile") ?: document
        val details = profile.selectFirst(".header .details, .details") ?: profile

        fun formatActiveTimestamp(raw: String): String? {
            val value = raw.replace(Regex("(?i)\\s*GMT([+-]\\d{2}:?\\d{2})\\s*$"), "$1").trim()
            val patterns = listOf(
                "MMM dd, yyyy HH:mmXXX",
                "MMM d, yyyy HH:mmXXX",
                "MMMM dd, yyyy HH:mmXXX",
                "MMMM d, yyyy HH:mmXXX",
                "yyyy-MM-dd'T'HH:mm:ssX",
                "yyyy-MM-dd'T'HH:mmXXX",
                "yyyy-MM-dd'T'HH:mm:ss'Z'",
                "yyyy-MM-dd'T'HH:mm'Z'"
            )
            val parsed = patterns.firstNotNullOfOrNull { pattern ->
                runCatching {
                    SimpleDateFormat(pattern, Locale.US).apply {
                        timeZone = TimeZone.getTimeZone("UTC")
                        isLenient = false
                    }.parse(value)
                }.getOrNull()
            } ?: return null
            return SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.UK).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }.format(parsed)
        }

        // Account detail values can be visible text or metadata on an otherwise
        // empty <time> element. Active metadata is converted to relative age.
        fun elementValue(element: Element, allowTimeMetadata: Boolean = true, relativeTime: Boolean = false): String? {
            val time = if (element.tagName() == "time") element else element.selectFirst("time")
            val visible = time?.text()?.takeIf { it.isNotBlank() }
                ?: element.text().takeIf { it.isNotBlank() }
            if (relativeTime && allowTimeMetadata) {
                // Match the account page: display the relative text inside <time>
                // (for example, "26 mins ago") rather than converting its timestamp.
                if (visible != null) return clean(visible)
                val metadata = time?.attr("datetime")?.takeIf { it.isNotBlank() }
                    ?: time?.attr("title")?.takeIf { it.isNotBlank() }
                if (metadata != null) return formatActiveTimestamp(metadata)
            }
            val raw: String = visible
                ?: (if (allowTimeMetadata) time?.attr("title")?.takeIf { it.isNotBlank() } else null)
                ?: (if (allowTimeMetadata) time?.attr("datetime")?.takeIf { it.isNotBlank() } else null)
                ?: (if (allowTimeMetadata) time?.attr("aria-label")?.takeIf { it.isNotBlank() } else null)
                ?: (if (allowTimeMetadata) element.attr("value").takeIf { it.isNotBlank() } else null)
                ?: (if (allowTimeMetadata) element.attr("data-value").takeIf { it.isNotBlank() } else null)
                ?: (if (allowTimeMetadata) element.attr("aria-label").takeIf { it.isNotBlank() } else null)
                ?: return null
            val iso = Regex("""^(\d{4})-(\d{2})-(\d{2})[T ](\d{2}):(\d{2})(?::(\d{2}))?""").find(raw)
            if (iso != null) {
                val (_, month, day, hour, minute) = iso.destructured
                val year = iso.groupValues[1]
                return "$day/$month/$year $hour:$minute"
            }
            return clean(raw)
        }

        fun detail(label: String, allowTimeMetadata: Boolean = true, relativeTime: Boolean = false): String? {
            val labelNode = details.select("label").firstOrNull { key(it.text()) == key(label) } ?: return null

            // Search the smallest ancestor containing this label and no others.
            // Empty time nodes are included because dates may exist only in attributes.
            var field: Element? = labelNode.parent()
            while (field != null && field !== details) {
                val fieldLabels = field.select("label")
                if (fieldLabels.size == 1 && fieldLabels.first() === labelNode) {
                    val currentField = field
                    val value = currentField.getAllElements().firstNotNullOfOrNull { candidate ->
                        if (candidate === currentField || candidate === labelNode || candidate.select("label").isNotEmpty()) null
                        else elementValue(candidate, allowTimeMetadata, relativeTime)
                    }
                    if (value != null && key(value) != key(label)) return value
                }
                field = field.parent()
            }

            // Also handle direct siblings and sibling wrappers, without crossing
            // into the next labelled field.
            var current: Element? = labelNode
            while (current != null && current !== details) {
                var sibling = current.nextElementSibling()
                while (sibling != null) {
                    if (sibling.selectFirst("label") != null) break
                    val value = elementValue(sibling, allowTimeMetadata, relativeTime)
                    if (value != null && key(value) != key(label)) return value
                    sibling = sibling.nextElementSibling()
                }
                current = current.parent()
            }
            return null
        }

        fun cellText(cell: Element): String? {
            val time = cell.selectFirst("time")
            // Prefer the website's human-readable title. Some live responses omit
            // that title but retain the machine-readable datetime attribute.
            fun displayDate(raw: String, patterns: List<String>): String? {
                val value = raw.replace(Regex("(?i)\\s*GMT[+-]\\d{2}:?\\d{2}\\s*$"), "").trim()
                val parsed = patterns.firstNotNullOfOrNull { pattern ->
                    runCatching {
                        SimpleDateFormat(pattern, Locale.US).apply {
                            timeZone = TimeZone.getTimeZone("UTC")
                            isLenient = false
                        }.parse(value)
                    }.getOrNull()
                } ?: return null
                return SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }.format(parsed)
            }
            val title = time?.attr("title")?.takeIf { it.isNotBlank() }?.let {
                displayDate(it, listOf("MMM dd, yyyy HH:mm", "MMM d, yyyy HH:mm", "MMMM dd, yyyy HH:mm", "MMMM d, yyyy HH:mm"))
            }
            val machineDate = time?.attr("datetime")?.takeIf { it.isNotBlank() }?.let { raw ->
                runCatching {
                    val iso = raw.take(19)
                    val parsed = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
                        timeZone = TimeZone.getTimeZone("UTC")
                        isLenient = false
                    }.parse(iso) ?: return@runCatching null
                    SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US).apply {
                        timeZone = TimeZone.getTimeZone("UTC")
                    }.format(parsed)
                }.getOrNull()
            }
            return clean(title ?: machineDate ?: time?.text() ?: cell.text())
                ?.replace(Regex("(?i)\\s*GMT[+-]\\d{2}:?\\d{2}\\s*$"), "")
        }

        fun relativeAge(raw: String, nowEpochMs: Long): String? {
            val value = raw.trim()
            val patterns = listOf(
                "yyyy-MM-dd'T'HH:mm:ssX",
                "yyyy-MM-dd'T'HH:mmXXX",
                "yyyy-MM-dd'T'HH:mm:ss'Z'",
                "yyyy-MM-dd'T'HH:mm'Z'"
            )
            val timestamp = patterns.firstNotNullOfOrNull { pattern ->
                runCatching {
                    SimpleDateFormat(pattern, Locale.US).apply {
                        timeZone = TimeZone.getTimeZone("UTC")
                        isLenient = false
                    }.parse(value)?.time
                }.getOrNull()
            } ?: return null
            val elapsed = (nowEpochMs - timestamp).coerceAtLeast(0L)
            val minute = 60_000L
            val hour = 60L * minute
            val day = 24L * hour
            val week = 7L * day
            val month = 30L * day
            val year = 365L * day
            return when {
                elapsed < minute -> "Just now"
                elapsed < hour -> "${elapsed / minute} mins ago"
                elapsed < day -> "${elapsed / hour} hours ago"
                elapsed < week -> "${elapsed / day} days ago"
                elapsed < month -> "${elapsed / week} weeks ago"
                elapsed < year -> "${elapsed / month} months ago"
                else -> "${elapsed / year} years ago"
            }
        }

        fun relativeDetail(label: String, nowEpochMs: Long): String? {
            val labelNode = details.select("label").firstOrNull { key(it.text()) == key(label) } ?: return null
            var field: Element? = labelNode.parent()
            while (field != null && field !== details) {
                val labels = field.select("label")
                if (labels.size == 1 && labels.first() === labelNode) {
                    val relativePattern = Regex(
                        """(?i)^(?:just now|\d+\s*(?:secs?|seconds?|mins?|minutes?|hrs?|hours?|days?|weeks?|months?|years?)\s+ago|yesterday)$"""
                    )
                    val candidates = field.getAllElements().asSequence()
                        .filter { it !== labelNode && it.select("label").isEmpty() }
                        .toList()
                    val suppliedRelative = candidates.asSequence()
                        .mapNotNull { candidate ->
                            clean(candidate.selectFirst("time")?.text())
                                ?: clean(candidate.text())
                        }
                        .firstOrNull { relativePattern.matches(it) }
                    if (suppliedRelative != null) return suppliedRelative
                    val time = candidates.firstNotNullOfOrNull { candidate ->
                        candidate.takeIf { it.tagName() == "time" }
                            ?: candidate.selectFirst("time")
                    }
                    val datetime = time?.attr("datetime")?.takeIf { it.isNotBlank() }
                    if (datetime != null) {
                        relativeAge(datetime, nowEpochMs)?.let { return it }
                    }
                    // A label can be wrapped separately from its value. In that
                    // case this one-label ancestor has no <time>; keep walking up
                    // until the enclosing detail row containing the timestamp.
                }
                field = field.parent()
            }
            return null
        }

        var headers = emptyList<String>()
        val payments = mutableListOf<AccountPayment>()
        val lists = (account ?: document).select("ul.table")
        for (list in lists) {
            val header = list.children().firstOrNull { it.tagName() == "li" && it.hasClass("th") }
                ?: continue
            val headerCells = header.children().filter { it.tagName() == "p" }
            val labels = headerCells.mapNotNull { clean(it.text()) }
            val normalized = labels.map(::key)
            val indices = listOf(
                normalized.indexOfFirst { it == "status" },
                normalized.indexOfFirst { it == "date" },
                normalized.indexOfFirst { it == "amount" },
                normalized.indexOfFirst { it == "purchaserid" },
                normalized.indexOfFirst { it == "subscription" || it == "membership" || it == "plan" },
                normalized.indexOfFirst { it == "expiry" || it == "expires" || it == "expiration" || it == "validuntil" }
            )
            if (indices.any { it < 0 }) continue
            headers = labels
            val rows = list.children().filter { it.tagName() == "li" && it !== header && !it.hasClass("th") }
            rows.forEach { row ->
                val cells = row.children().filter { it.tagName() == "p" }
                    .ifEmpty { row.select("p").toList() }
                if (cells.size <= (indices.maxOrNull() ?: -1)) return@forEach
                val values = indices.map { index -> cellText(cells[index]).orEmpty() }
                if (values[0].isBlank()) return@forEach
                payments += AccountPayment(
                    status = values[0],
                    date = values[1],
                    amount = values[2],
                    purchaserId = values[3],
                    subscription = values[4],
                    expiry = values[5],
                    isActive = row.hasClass("active") || row.select(".active").isNotEmpty()
                )
            }
        }

        val email = clean(profile.selectFirst(".quickinfo .e-addr, .e-addr")?.text())
        val premium = profile.selectFirst(
            ".quickinfo i.premium[title*=Premium], .quickinfo .premium[title*=Premium], " +
                ".quickinfo [title=Premium Member], .premium[title*=Premium]"
        ) != null

        fun absoluteDateEpochMs(value: String?): Long? {
            if (value.isNullOrBlank()) return null
            return runCatching {
                SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.UK).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                    isLenient = false
                }.parse(value)?.time
            }.getOrNull()
        }

        fun absoluteDetail(label: String): String? {
            val labelNode = details.select("label").firstOrNull { key(it.text()) == key(label) }
                ?: return null
            var field: Element? = labelNode.parent()
            while (field != null && field !== details) {
                if (field.select("label").size == 1) {
                    val time = field.selectFirst("time")
                    val raw = time?.attr("title")?.takeIf { it.isNotBlank() }
                        ?: time?.attr("datetime")?.takeIf { it.isNotBlank() }
                    if (raw != null) return formatActiveTimestamp(raw)
                        ?: detail(label, allowTimeMetadata = true, relativeTime = false)
                }
                field = field.parent()
            }
            return detail(label, allowTimeMetadata = true, relativeTime = false)
        }

        val activeValue = absoluteDetail("Active")
        val registrationValue = absoluteDetail("Registration")

        return AccountProfile(
            email = email,
            // Prefer the server's machine-readable Active timestamp so opening the
            // Account page cannot make an older activity look like "Just Now".
            active = activeValue,
            activeAtEpochMs = absoluteDateEpochMs(activeValue),
            registrationAtEpochMs = absoluteDateEpochMs(registrationValue),
            location = detail("Location"),
            ipAddress = detail("IP Addr") ?: detail("IP Address"),
            registration = registrationValue,
            isPremiumMember = premium,
            paymentHeaders = headers,
            payments = payments.distinctBy {
                listOf(it.status, it.date, it.amount, it.subscription, it.expiry)
            }.takeLast(3).asReversed()
        )
    }
}
