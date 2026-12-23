package tv.einthusan.app

import android.app.Application
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import tv.einthusan.app.catalogue.GitHubCatalogueStore
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache

/**
 * Configures Coil's shared image loader so artwork caching stays bounded.
 *
 * The approved catalogue is fetched into a separate, dormant cache on startup.
 * No existing screen or catalogue repository reads it yet, so the live app behaviour
 * remains unchanged while the snapshot pipeline is proven.
 */
class EinthusanTvApplication : Application(), ImageLoaderFactory, android.content.ComponentCallbacks2 {
    override fun onCreate() {
        super.onCreate()
        StartupDiagnostics.beginLaunch(this)
        if (TrailerDiagnostics.isPerformanceCaptureEnabled(this)) TrailerDiagnostics.startPerformanceSampling(this)
        scheduleCatalogueVersionCheck()
    }

    /**
     * Check the small catalogue manifest once per UK day, after the 03:00 audit window.
     * This is delayed and background-only: it never blocks the first screen or startup.
     */
    private fun scheduleCatalogueVersionCheck() {
        catalogueScope.launch {
            BackgroundTaskMonitor.track(this@EinthusanTvApplication, "catalogue", "daily_manifest_check") {
            delay(30_000L)
            val ukTime = TimeZone.getTimeZone("Europe/London")
            val calendar = Calendar.getInstance(ukTime)
            if (calendar.get(Calendar.HOUR_OF_DAY) >= 3) {
                val day = SimpleDateFormat("yyyy-MM-dd", Locale.UK).apply {
                    timeZone = ukTime
                }.format(calendar.time)
                val preferences = getSharedPreferences("catalogue_refresh", MODE_PRIVATE)
                if (preferences.getString("last_manifest_check_uk_day", null) != day) {
                    val result = GitHubCatalogueStore(this@EinthusanTvApplication).refreshIfNeeded()
                    preferences.edit().putString("last_manifest_check_uk_day", day).apply()
                    Log.i("EinthusanCatalogue", "Daily catalogue check: ${result.source}, version=${result.version}, records=${result.recordCount}")
                }
            }
            }
        }
    }

    private companion object {
        val catalogueScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }

    override fun onTrimMemory(level: Int) {
        // Deliberately keep this callback allocation-free. Android can invoke it
        // while the process is already critically low on memory; do not format
        // strings, query PSS, access services, or write diagnostic files here.
        super.onTrimMemory(level)
    }

    override fun onLowMemory() {
        // Do not perform diagnostic I/O or allocate report strings during OOM pressure.
        super.onLowMemory()
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        // No configuration-specific application state.
    }

    override fun newImageLoader(): ImageLoader {
        val appContext = this
        return ImageLoader.Builder(appContext)
            .diskCache {
                DiskCache.Builder()
                    .directory(appContext.cacheDir.resolve("coil_artwork_cache"))
                    .maxSizeBytes(100L * 1024L * 1024L)
                    .build()
            }
            .memoryCache {
                MemoryCache.Builder(appContext)
                    .maxSizePercent(0.20)
                    .build()
            }
            .build()
    }
}
