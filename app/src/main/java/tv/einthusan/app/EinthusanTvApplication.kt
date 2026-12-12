package tv.einthusan.app

import android.app.Application
import android.util.Log
import org.json.JSONObject
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import tv.einthusan.app.catalogue.GitHubCatalogueStore

/**
 * Configures Coil's shared image loader so artwork caching stays bounded.
 *
 * The approved catalogue is fetched into a separate, dormant cache on startup.
 * No existing screen or catalogue repository reads it yet, so the live app behaviour
 * remains unchanged while the snapshot pipeline is proven.
 */
class EinthusanTvApplication : Application(), ImageLoaderFactory {
    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Parsed snapshot retained in memory but deliberately not consumed by existing UI/data paths. */
    @Volatile
    var approvedCatalogueSnapshot: JSONObject? = null
        private set

    override fun onCreate() {
        super.onCreate()
        backgroundScope.launch {
            runCatching {
                val result = GitHubCatalogueStore(this@EinthusanTvApplication).refreshAndLoad()
                approvedCatalogueSnapshot = result.catalogue
                Log.i("GitHubCatalogueStore", "Snapshot preload source: ${result.source}")
            }.onFailure { error ->
                Log.w("GitHubCatalogueStore", "Background snapshot preload failed; current catalogue path is unaffected", error)
            }
        }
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
