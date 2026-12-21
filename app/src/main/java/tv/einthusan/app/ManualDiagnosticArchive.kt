package tv.einthusan.app

import android.content.Context
import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal object ManualDiagnosticArchive {
    private const val MAX_FILE_BYTES = 384 * 1024
    private val sensitivePatterns = listOf(
        Regex("(?i)(Bearer\\s+)[A-Za-z0-9._~+/-]+=*") to "$1[REDACTED]",
        Regex("(?i)((?:password|passwd|authorization|cookie|set-cookie|access[_-]?token|refresh[_-]?token|session[_-]?id|secret)\\s*[:=]\\s*)[^\\s,;<>]+") to "$1[REDACTED]",
        Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}") to "[EMAIL REDACTED]",
        Regex("(?i)((?:account|user|customer)[ _-]?(?:id|number)\\s*[:=]\\s*)[^\\s,;<>]+") to "$1[REDACTED]"
    )

    private fun sanitise(value: String): String {
        var result = value
        sensitivePatterns.forEach { (pattern, replacement) -> result = pattern.replace(result, replacement) }
        return result
    }

    private fun readTail(context: Context, name: String, maxBytes: Int = MAX_FILE_BYTES): String =
        runCatching {
            val file = File(context.filesDir, name)
            if (!file.isFile) return@runCatching "No diagnostics recorded yet.\n"
            val bytes = file.readBytes()
            val start = (bytes.size - maxBytes).coerceAtLeast(0)
            val prefix = if (start > 0) "[Older data omitted; sourceBytes=${bytes.size}; includedLastBytes=$maxBytes]\n" else ""
            prefix + String(bytes, start, bytes.size - start, Charsets.UTF_8)
        }.getOrDefault("Could not read this diagnostic source.\n")

    fun create(context: Context): File {
        val now = System.currentTimeMillis()
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date(now))
        val dir = File(context.filesDir, "diagnostic-archives").apply { mkdirs() }
        val archive = File(dir, "EinthusanTV-diagnostics-$stamp.zip")
        val trailer = readTail(context, "trailer-diagnostics.txt")
        val layout = readTail(context, "trailer-layout-diagnostics.txt", 128 * 1024)
        val account = readTail(context, "account-session-diagnostics.txt") + "\\nACCOUNT ACTIVE HTML (sanitised)\\n" + readTail(context, "account-active-html-diagnostics.txt", 192 * 1024)
        val home = context.getSharedPreferences("catalogueSearchCache", Context.MODE_PRIVATE)
            .getString("home-search-marker-diagnostics-v1", "").orEmpty()
        val startup = runCatching { StartupDiagnostics.read(context) }
            .getOrDefault("Startup diagnostics unavailable.")
        val files = linkedMapOf(
            "trailer-player.log" to trailer,
            "account-session.log" to (account.ifBlank { "No account/session parser diagnostics recorded.\n" }),
            "startup.log" to startup,
            "home-layout.log" to (layout + "\nHOME / CATALOGUE MARKER EVENTS\n" + home),
            "device-info.txt" to buildString {
                appendLine("Manufacturer: ${Build.MANUFACTURER}")
                appendLine("Model: ${Build.MODEL}")
                appendLine("Device: ${Build.DEVICE}")
                appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                appendLine("App version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                appendLine("Collected at UTC epoch ms: $now")
            },
            "summary.txt" to buildString {
                appendLine("EinthusanTV manual diagnostic archive")
                appendLine("Collected at UTC epoch ms: $now")
                appendLine("Files: trailer/player, account-session/parser, startup/lifecycle, Home/layout, device metadata.")
                appendLine("Sensitive values are redacted before writing this archive.")
                appendLine("This archive was created only after the user selected a diagnostics action.")
            }
        )
        ZipOutputStream(archive.outputStream().buffered()).use { zip ->
            files.forEach { (name, value) ->
                zip.putNextEntry(ZipEntry(name))
                val safe = sanitise(value).take(MAX_FILE_BYTES)
                zip.write(safe.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
        require(archive.length() in 1..(8L * 1024L * 1024L)) { "Diagnostic ZIP exceeds the 8 MiB upload limit." }
        return archive
    }

    fun clear(context: Context) {
        listOf(
            "trailer-diagnostics.txt",
            "trailer-layout-diagnostics.txt",
            "account-session-diagnostics.txt",
            "account-active-html-diagnostics.txt",
            "startup-diagnostics.txt",
            "startup-crash.txt"
        ).forEach { File(context.filesDir, it).delete() }
        context.getSharedPreferences("catalogueSearchCache", Context.MODE_PRIVATE).edit()
            .remove("home-search-marker-diagnostics-v1").apply()
        File(context.filesDir, "diagnostic-archives").listFiles().orEmpty().forEach { it.delete() }
    }
}
