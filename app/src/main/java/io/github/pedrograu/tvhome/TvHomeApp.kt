package io.github.pedrograu.tvhome

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import io.github.pedrograu.tvhome.net.Http

class TvHomeApp : Application(), ImageLoaderFactory {

    /**
     * Posters go through the shared client, so the Plex token is added as a header by
     * [io.github.pedrograu.tvhome.net.PlexAuthInterceptor] and never appears in the URL.
     * Caches are kept small: the box has 2 GB of RAM.
     */
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .okHttpClient { Http.client }
            .memoryCache { MemoryCache.Builder(this).maxSizePercent(0.15).build() }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("posters"))
                    .maxSizeBytes(64L * 1024 * 1024)
                    .build()
            }
            .respectCacheHeaders(false)
            .crossfade(true)
            .build()
}
