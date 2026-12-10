package tv.einthusan.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache

/**
 * Configures Coil's shared image loader so artwork caching stays bounded.
 *
 * The disk cache lives in the app cache directory (not the installed APK) and
 * Coil automatically evicts least-recently-used entries when it reaches 100 MB.
 */
class EinthusanTvApplication : Application(), ImageLoaderFactory {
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
                MemoryCache.Builder()
                    .maxSizePercent(appContext, 0.20)
                    .build()
            }
            .build()
    }
}
