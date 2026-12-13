package tv.einthusan.app

import android.app.Application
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
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        StartupDiagnostics.recordMemory(this, "onTrimMemory level=$level")
    }

    override fun onLowMemory() {
        super.onLowMemory()
        StartupDiagnostics.recordMemory(this, "onLowMemory")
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
