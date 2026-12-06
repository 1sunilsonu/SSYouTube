package com.tensei.ytxtube

import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Context
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.tensei.ytxtube.potoken.PoTokenGenerator
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.services.youtube.extractors.YoutubeStreamExtractor

class YTXTubeApplication : Application(), ImageLoaderFactory {

    companion object {
        lateinit var appContext: Context
            private set
    }

    override fun onCreate() {
        super.onCreate()
        appContext = applicationContext

        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                getSharedPreferences("crash_log", MODE_PRIVATE)
                    .edit()
                    .putString("last_crash", throwable.stackTraceToString().take(2000))
                    .commit()
            }
            defaultHandler?.uncaughtException(thread, throwable)
        }

        try {
            TvMode.init(this)
            LanguageSettings.init(this)
            GlassQuality.init(this)
            GlassSettings.init(this)
            NetworkSpeed.init(this)
            PlaybackBandwidth.init(this)
            NewPipe.init(NewPipeDownloader.instance)

            runCatching {
                val poTokenGenerator = PoTokenGenerator()
                poTokenGenerator.initialize()
                YoutubeStreamExtractor.setPoTokenProvider(YtxPoTokenProvider(poTokenGenerator))
            }

            YoutubeStreamExtractor.setFetchIosClient(true)
            HdrItags.install()
            ThemeSettings.init(this)
            HdrSupport.init(this)
            QualityPreference.init(this)
            PlaybackSpeed.init(this)
            AudioOnly.init(this)
            AudioTrackPreference.init(this)
            CaptionPreference.init(this)
            VideoGestureSettings.init(this)
            PlayerControlSettings.init(this)
            PipSettings.init(this)
            MiniPlayerSettings.init(this)
            ResumeStore.init(this)
            Account.init(this)
            SponsorBlock.init(this)
            SearchHistory.init(this)
            Downloads.init(this)
            SessionWarmup.init(this)

            getSystemService(android.net.ConnectivityManager::class.java)?.registerDefaultNetworkCallback(
                object : android.net.ConnectivityManager.NetworkCallback() {
                    private var last: android.net.Network? = null
                    override fun onAvailable(network: android.net.Network) {
                        if (last != null && last != network) {
                            StreamCache.invalidateAll()
                        }
                        last = network
                    }
                },
            )
        } catch (t: Throwable) {
            getSharedPreferences("crash_log", MODE_PRIVATE)
                .edit()
                .putString("last_crash", t.stackTraceToString().take(2000))
                .commit()
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            SessionWarmup.onMemoryPressure()
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        SessionWarmup.onMemoryPressure()
    }

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .okHttpClient(Net.client)
        .crossfade(false)
        .allowHardware(true)
        .allowRgb565(true)
        .respectCacheHeaders(false)
        .memoryCache {
            MemoryCache.Builder(this)
                .maxSizePercent(0.30)
                .build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(cacheDir.resolve("image_cache"))
                .maxSizeBytes(180L * 1024 * 1024)
                .build()
        }
        .build()
}
