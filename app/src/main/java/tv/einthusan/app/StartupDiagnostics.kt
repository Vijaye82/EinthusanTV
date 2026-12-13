package tv.einthusan.app

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.os.Debug
import android.os.Process
import java.io.File

/**
 * Small, local-only startup diagnostics. No account details, browsing history or cookies
 * are recorded. The report is copied only when the user chooses the Diagnostics action.
 */
internal object StartupDiagnostics {
    private const val FILE_NAME = "startup-diagnostics.txt"
    private const val PREFS = "startup_diagnostics"
    private const val ACTIVE_KEY = "launch_active"

    fun beginLaunch(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val previousWasActive = prefs.getBoolean(ACTIVE_KEY, false)
        record(context, "Application onCreate previousLaunchUnclean=$previousWasActive")
        recordMemory(context, "application start")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
                manager.getHistoricalProcessExitReasons(context.packageName, 0, 5).forEach { info: ApplicationExitInfo ->
                    record(context, "previousExit timestamp=${info.timestamp} reason=${info.reason} status=${info.status} importance=${info.importance} pssKb=${info.pss} rssKb=${info.rss} description=${info.description.orEmpty().take(180)}")
                }
            }.onFailure { record(context, "previousExit lookup failed: ${it.javaClass.simpleName}") }
        } else {
            record(context, "previousExit details unavailable: Android API below 30")
        }
        prefs.edit().putBoolean(ACTIVE_KEY, true).commit()
    }

    fun endLaunch(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(ACTIVE_KEY, false).commit()
        record(context, "MainActivity onDestroy")
    }

    fun record(context: Context, message: String) {
        runCatching {
            val file = File(context.filesDir, FILE_NAME)
            synchronized(this) {
                if (file.exists() && file.length() > 28000L) {
                    file.writeText(file.readText().takeLast(18000))
                }
                file.appendText("${System.currentTimeMillis()} ${message.take(900)}\\n")
            }
        }
    }

    fun recordMemory(context: Context, label: String) {
        runCatching {
            val runtime = Runtime.getRuntime()
            val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val memory = ActivityManager.MemoryInfo().also(manager::getMemoryInfo)
            val pssKb = Debug.getPss()
            record(
                context,
                "memory[$label] device=${Build.MANUFACTURER} ${Build.MODEL} " +
                    "availMb=${memory.availMem / 1024L / 1024L} lowMemory=${memory.lowMemory} " +
                    "thresholdMb=${memory.threshold / 1024L / 1024L} " +
                    "heapUsedMb=${(runtime.totalMemory() - runtime.freeMemory()) / 1024L / 1024L} " +
                    "heapMaxMb=${runtime.maxMemory() / 1024L / 1024L} pssMb=${pssKb / 1024}"
            )
        }.onFailure { record(context, "memory[$label] unavailable: ${it.javaClass.simpleName}") }
    }

    fun read(context: Context): String {
        val fileReport = runCatching {
            File(context.filesDir, FILE_NAME).takeIf { it.exists() }?.readText()?.takeLast(18000)
        }.getOrNull().orEmpty()
        val exitSummary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
                manager.getHistoricalProcessExitReasons(context.packageName, 0, 5).joinToString("\\n") { info ->
                    "reason=${info.reason}, status=${info.status}, pssKb=${info.pss}, rssKb=${info.rss}, time=${info.timestamp}, description=${info.description.orEmpty().take(180)}"
                }
            }.getOrDefault("Could not read process exit history.")
        } else "Process exit history requires Android API 30 or newer; unavailable on this device."
        return buildString {
            appendLine("EinthusanTV startup diagnostics")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Process ID: ${Process.myPid()}")
            appendLine()
            appendLine("Recent OS process exits:")
            appendLine(exitSummary.ifBlank { "No historical process exits reported." })
            appendLine()
            appendLine("Startup and memory events:")
            append(fileReport.ifBlank { "No startup events recorded yet." })
        }
    }
}
