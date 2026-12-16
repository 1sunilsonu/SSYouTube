package com.tensei.ytxtube

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.dash.manifest.AdaptationSet
import androidx.media3.exoplayer.dash.manifest.DashManifest
import androidx.media3.exoplayer.dash.manifest.DashManifestParser
import androidx.media3.exoplayer.dash.manifest.Period
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultAllocator
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.dashmanifestcreators.YoutubeProgressiveDashManifestCreator
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.Stream
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import java.io.ByteArrayInputStream
import java.util.concurrent.Executors

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private var session: MediaSession? = null
    private val resolver = MoreExecutors.listeningDecorator(Executors.newFixedThreadPool(2))

    override fun onCreate() {
        super.onCreate()

        val heapBudget = (Runtime.getRuntime().maxMemory() / 3L)
            .coerceAtMost(Int.MAX_VALUE.toLong())
            .toInt()
        val targetBufferBytes = minOf(192 * 1024 * 1024, heapBudget)

        val sources = YouTubeMediaSourceFactory(this)
        val player = ExoPlayer.Builder(this, SyncedRenderersFactory(this))
            .setMediaSourceFactory(sources)
            .setBandwidthMeter(PlaybackBandwidth.get())
            .setTrackSelector(
                DefaultTrackSelector(
                    this,
                    AdaptiveTrackSelection.Factory(
                        5_000,
                        62_500,
                        AdaptiveTrackSelection.DEFAULT_MIN_DURATION_TO_RETAIN_AFTER_DISCARD_MS,
                        AdaptiveTrackSelection.DEFAULT_BANDWIDTH_FRACTION,
                    ),
                ).apply {
                    setParameters(
                        buildUponParameters()
                            .setAllowVideoMixedDecoderSupportAdaptiveness(true)
                            .setAllowVideoNonSeamlessAdaptiveness(true),
                    )
                },
            )
            .setLoadControl(
                DefaultLoadControl.Builder()
                    .setAllocator(DefaultAllocator(true, 64 * 1024))
                    .setBufferDurationsMs(50_000, 75_000, 500, 1_500)
                    .setBackBuffer(20_000, true)
                    .setTargetBufferBytes(targetBufferBytes)
                    .setPrioritizeTimeOverSizeThresholds(true)
                    .build(),
            )
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(10_000)
            .build()

        player.setForegroundMode(true)
        player.repeatMode = if (AutoPlaySettings.userLoopEnabled) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF

        val openApp = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        player.setVideoFrameMetadataListener { _, releaseTimeNs, _, _ -> AvSync.onFrameReleased(releaseTimeNs) }
        player.addListener(SponsorSkipper(player))
        player.addListener(SpeedKeeper(player))
        player.addListener(AutoNextController(player))
        BeatSyncBus.attachToPlayer(player)

        if (AudioOnly.enabled) {
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
                .build()
        }

        player.addListener(StreamRecoverer(player, sources, resolver))
        resumeSaver = ResumeSaver(player).also(player::addListener)
        watchTime = WatchTimeReporter(player).also(player::addListener)
        session = MediaSession.Builder(this, player)
            .setSessionActivity(openApp)
            .setCallback(SessionCallback())
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        pauseAllPlayersAndStopSelf()
    }

    private var resumeSaver: ResumeSaver? = null
    private var watchTime: WatchTimeReporter? = null

    override fun onDestroy() {
        BeatSyncBus.releaseVisualizer()
        resumeSaver?.saveNow()
        watchTime?.finish()
        session?.run {
            player.release()
            release()
        }
        session = null
        resolver.shutdown()
        super.onDestroy()
    }

    private inner class SessionCallback : MediaSession.Callback {
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> = resolver.submit<MutableList<MediaItem>> {
            mediaItems.map { item ->
                val local = item.requestMetadata.mediaUri?.takeIf { it.scheme == "file" }
                    ?: item.mediaMetadata.extras?.getString("local_uri")?.let(Uri::parse)
                if (local != null) {
                    item.buildUpon()
                        .setUri(local)
                        .setMediaMetadata(
                            item.mediaMetadata.buildUpon()
                                .setMediaType(MediaMetadata.MEDIA_TYPE_VIDEO)
                                .build(),
                        )
                        .build()
                } else {
                    val info = StreamCache.getOrLoad(item.mediaId)
                    val isLive = info.streamType == StreamType.LIVE_STREAM || info.streamType == StreamType.AUDIO_LIVE_STREAM
                    if (isLive && LiveHlsResolver.peek(item.mediaId).isNullOrBlank()) {
                        LiveHlsResolver.resolve(item.mediaId, info)
                    }
                    Net.prewarmMediaConnection()
                    item.buildUpon()
                        .setUri(YouTube.watchUrl(item.mediaId))
                        .setMediaMetadata(
                            item.mediaMetadata.buildUpon()
                                .setTitle(item.mediaMetadata.title ?: info.name)
                                .setArtist(item.mediaMetadata.artist ?: info.uploaderName)
                                .setMediaType(MediaMetadata.MEDIA_TYPE_VIDEO)
                                .build(),
                        )
                        .build()
                }
            }.toMutableList()
        }
    }
}

@OptIn(UnstableApi::class)
private class AutoNextController(private val player: ExoPlayer) : Player.Listener {
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private var currentId: String? = null
    private var fetchingForId: String? = null
    private var pendingPrequeue: Runnable? = null
    private var pendingAdvance: Runnable? = null

    override fun onRepeatModeChanged(repeatMode: Int) {
        if (repeatMode == Player.REPEAT_MODE_ONE && !AutoPlaySettings.userLoopEnabled) {
            player.repeatMode = Player.REPEAT_MODE_OFF
        }
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        val id = mediaItem?.mediaId?.ifBlank { null } ?: return
        pendingPrequeue?.let(main::removeCallbacks)
        pendingPrequeue = null
        pendingAdvance?.let(main::removeCallbacks)
        pendingAdvance = null

        if (!AutoPlaySettings.userLoopEnabled && player.repeatMode == Player.REPEAT_MODE_ONE) {
            player.repeatMode = Player.REPEAT_MODE_OFF
        }

        if (id != currentId) {
            currentId = id
            fetchingForId = null
            AutoPlaySettings.recordPlayed(id)
            if (AutoPlaySettings.enabled && !AutoPlaySettings.userLoopEnabled) {
                schedulePrequeue(id)
            }
        } else if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION && !AutoPlaySettings.userLoopEnabled) {
            player.repeatMode = Player.REPEAT_MODE_OFF
            if (AutoPlaySettings.enabled) {
                scheduleRelatedAdvance(id, delayMs = 0L)
            }
        }
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState != Player.STATE_ENDED) return
        if (AutoPlaySettings.userLoopEnabled) return
        if (player.repeatMode == Player.REPEAT_MODE_ONE) {
            player.repeatMode = Player.REPEAT_MODE_OFF
        }
        val endedId = player.currentMediaItem?.mediaId?.ifBlank { null } ?: return
        if (player.currentMediaItemIndex + 1 < player.mediaItemCount) {
            player.seekTo(player.currentMediaItemIndex + 1, 0L)
            player.play()
            return
        }
        if (AutoPlaySettings.enabled) {
            scheduleRelatedAdvance(endedId, delayMs = 150L)
        }
    }

    private fun schedulePrequeue(forId: String) {
        val task = Runnable {
            if (!AutoPlaySettings.enabled || AutoPlaySettings.userLoopEnabled) return@Runnable
            if (player.currentMediaItem?.mediaId != forId) return@Runnable
            if (player.currentMediaItemIndex + 1 < player.mediaItemCount) return@Runnable
            if (fetchingForId == forId) return@Runnable
            fetchingForId = forId
            io.execute {
                val nextItem = runCatching { resolveNextRelated(forId) }.getOrNull()
                main.post {
                    if (fetchingForId == forId) fetchingForId = null
                    if (nextItem == null) return@post
                    if (!AutoPlaySettings.enabled || AutoPlaySettings.userLoopEnabled) return@post
                    if (player.currentMediaItem?.mediaId != forId) return@post
                    if (player.currentMediaItemIndex + 1 < player.mediaItemCount) return@post
                    Log.i("YTXTube", "AutoNextController: pre-queued ${nextItem.mediaId} after $forId")
                    player.addMediaItem(nextItem)
                }
            }
        }
        pendingPrequeue = task
        main.postDelayed(task, 2_500L)
    }

    private fun scheduleRelatedAdvance(endedId: String, delayMs: Long) {
        pendingAdvance?.let(main::removeCallbacks)
        val task = Runnable {
            if (player.currentMediaItem?.mediaId != endedId) return@Runnable
            if (player.isPlaying && player.playbackState == Player.STATE_READY) return@Runnable
            if (player.currentMediaItemIndex + 1 < player.mediaItemCount) {
                player.seekTo(player.currentMediaItemIndex + 1, 0L)
                player.play()
                return@Runnable
            }
            if (fetchingForId == endedId) return@Runnable
            fetchingForId = endedId
            io.execute {
                val nextItem = runCatching { resolveNextRelated(endedId) }.getOrNull()
                main.post {
                    if (fetchingForId == endedId) fetchingForId = null
                    if (nextItem == null) return@post
                    if (player.currentMediaItem?.mediaId != endedId) return@post
                    if (player.isPlaying && player.playbackState == Player.STATE_READY) return@post
                    Log.i("YTXTube", "AutoNextController: advancing from $endedId to ${nextItem.mediaId}")
                    player.repeatMode = Player.REPEAT_MODE_OFF
                    player.setMediaItem(nextItem)
                    player.prepare()
                    player.play()
                }
            }
        }
        pendingAdvance = task
        if (delayMs <= 0L) main.post(task) else main.postDelayed(task, delayMs)
    }

    private fun resolveNextRelated(endedId: String): MediaItem? {
        val info = StreamCache.getOrLoad(endedId)
        if (info.streamType == StreamType.LIVE_STREAM || info.streamType == StreamType.AUDIO_LIVE_STREAM) {
            return null
        }
        val service = ServiceList.YouTube
        val candidates = info.relatedItems
            .filterIsInstance<StreamInfoItem>()
            .filter { it.streamType == StreamType.VIDEO_STREAM }

        val picked = candidates.firstOrNull { item ->
            val cid = runCatching { service.streamLHFactory.getId(item.url) }.getOrNull()
            !cid.isNullOrBlank() && cid != endedId && !AutoPlaySettings.isRecentlyPlayed(cid)
        } ?: candidates.firstOrNull { item ->
            val cid = runCatching { service.streamLHFactory.getId(item.url) }.getOrNull()
            !cid.isNullOrBlank() && cid != endedId
        }

        val resolvedId: String
        val resolvedTitle: String?
        val resolvedArtist: String?
        val resolvedThumb: String?

        if (picked != null) {
            resolvedId = runCatching { service.streamLHFactory.getId(picked.url) }.getOrNull() ?: return null
            resolvedTitle = picked.name
            resolvedArtist = picked.uploaderName
            resolvedThumb = picked.thumbnails.maxByOrNull { it.width }?.url
        } else {
            val cleanTitle = info.name.orEmpty().replace(Regex("\\(.*?\\)|\\[.*?\\]"), "").trim().take(45)
            val query = listOf(cleanTitle, info.uploaderName.orEmpty())
                .filter { it.isNotBlank() }
                .joinToString(" ")
                .ifBlank { "trending songs india" }
            val handler = service.searchQHFactory.fromQuery(query, listOf(YoutubeSearchQueryHandlerFactory.VIDEOS), "")
            val searchItems = SearchInfo.getInfo(service, handler).relatedItems
                .filterIsInstance<StreamInfoItem>()
                .filter { it.streamType == StreamType.VIDEO_STREAM }
            val fallbackItem = searchItems.firstOrNull { item ->
                val cid = runCatching { service.streamLHFactory.getId(item.url) }.getOrNull()
                !cid.isNullOrBlank() && cid != endedId && !AutoPlaySettings.isRecentlyPlayed(cid)
            } ?: searchItems.firstOrNull { item ->
                val cid = runCatching { service.streamLHFactory.getId(item.url) }.getOrNull()
                !cid.isNullOrBlank() && cid != endedId
            } ?: return null

            resolvedId = runCatching { service.streamLHFactory.getId(fallbackItem.url) }.getOrNull() ?: return null
            resolvedTitle = fallbackItem.name
            resolvedArtist = fallbackItem.uploaderName
            resolvedThumb = fallbackItem.thumbnails.maxByOrNull { it.width }?.url
        }

        val nextInfo = StreamCache.getOrLoad(resolvedId)
        Net.prewarmMediaConnection()
        val thumbUri = (resolvedThumb ?: nextInfo.thumbnails.maxByOrNull { it.width }?.url)?.let(Uri::parse)
        return MediaItem.Builder()
            .setMediaId(resolvedId)
            .setUri(YouTube.watchUrl(resolvedId))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(resolvedTitle ?: nextInfo.name)
                    .setArtist(resolvedArtist ?: nextInfo.uploaderName)
                    .setArtworkUri(thumbUri)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_VIDEO)
                    .setExtras(Bundle().apply { putBoolean("auto_queued", true) })
                    .build(),
            )
            .build()
    }
}

object StreamRecovery {
    var recovering by mutableStateOf<String?>(null)
        internal set

    var failed by mutableStateOf<Pair<String, String>?>(null)
        internal set
}

@OptIn(UnstableApi::class)
private class StreamRecoverer(
    private val player: ExoPlayer,
    private val sources: MediaSource.Factory,
    private val resolver: java.util.concurrent.Executor,
) : Player.Listener {
    private val main = Handler(Looper.getMainLooper())
    private var lastId: String? = null
    private var lastPositionMs = 0L

    override fun onPlayerError(error: PlaybackException) {
        val item = player.currentMediaItem ?: return
        if (item.localConfiguration?.uri?.scheme == "file") return
        val id = item.mediaId
        val isLiveStream = !LiveHlsResolver.peek(id).isNullOrBlank()
        if (!isLiveStream && error.errorCode != PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS) return

        val position = player.currentPosition
        if (id == lastId && position < lastPositionMs + PROGRESS_MS) {
            Log.w("YTXTube", "stream refused again for $id at ${position / 1000}s; giving up")
            return
        }
        lastId = id
        lastPositionMs = position
        Log.i("YTXTube", "stream error for $id; re-extracting and resuming")
        StreamRecovery.failed = null
        StreamRecovery.recovering = id
        StreamCache.invalidate(id)
        resolver.execute {
            val result = runCatching { StreamCache.getOrLoad(id) }
            main.post {
                StreamRecovery.recovering = null

                if (player.currentMediaItem?.mediaId != id || player.playerError == null) return@post
                result
                    .onSuccess { resume(item, if (isLiveStream) C.TIME_UNSET else position) }
                    .onFailure {
                        Log.w("YTXTube", "re-extracting $id failed", it)
                        StreamRecovery.failed = id to YouTube.friendlyError(it)
                    }
            }
        }
    }

    private fun resume(item: MediaItem, positionMs: Long) {
        val index = player.currentMediaItemIndex
        player.addMediaSource(index + 1, sources.createMediaSource(item))
        player.removeMediaItem(index)
        if (positionMs == C.TIME_UNSET) {
            player.seekToDefaultPosition(index)
        } else {
            player.seekTo(index, positionMs)
        }
        player.prepare()
    }

    private companion object {
        const val PROGRESS_MS = 30_000L
    }
}

@OptIn(UnstableApi::class)
private class WatchTimeReporter(private val player: ExoPlayer) : Player.Listener {
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private var videoId: String? = null
    private var session: InnerTube.WatchSession? = null
    private var startedAt = 0L

    private val starts = ArrayList<Double>()
    private val ends = ArrayList<Double>()

    private var stretchFrom: Long? = null
    private var pings = 0
    private val tick = Runnable { onTick() }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        val id = mediaItem?.mediaId?.ifBlank { null }

        if (id == videoId) return
        finish()
        videoId = id
        if (id == null || !Account.signedIn) return
        startedAt = android.os.SystemClock.elapsedRealtime()
        if (player.isPlaying) startStretch()
        io.execute {
            val started = runCatching { InnerTube.startWatch(id) }
                .onFailure { Log.w("YTXTube", "watch start for $id", it) }.getOrNull()
            main.post { if (videoId == id) session = started }
        }
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        if (videoId == null || !Account.signedIn) return
        if (isPlaying) {
            startStretch()
        } else {
            endStretch(player.currentPosition)
            send(playing = false, final = false)
        }
    }

    override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
        if (stretchFrom == null) return
        endStretch(oldPosition.positionMs)

        if (oldPosition.mediaItemIndex == newPosition.mediaItemIndex && player.isPlaying) stretchFrom = newPosition.positionMs
    }

    fun finish() {
        main.removeCallbacks(tick)
        if (stretchFrom != null && player.currentMediaItem?.mediaId == videoId) endStretch(player.currentPosition)
        stretchFrom = null
        send(playing = false, final = true)
        videoId = null
        session = null
        starts.clear(); ends.clear()
        pings = 0
    }

    private fun startStretch() {
        stretchFrom = player.currentPosition
        schedule()
    }

    private fun endStretch(atMs: Long) {
        val from = stretchFrom ?: return
        stretchFrom = null
        main.removeCallbacks(tick)
        if (atMs > from + 250) { starts += from / 1000.0; ends += atMs / 1000.0 }
    }

    private fun schedule() {
        main.removeCallbacks(tick)
        main.postDelayed(tick, PING_DELAYS_MS.getOrElse(pings) { PING_DELAYS_MS.last() })
    }

    private fun onTick() {
        if (!player.isPlaying) return
        val now = player.currentPosition
        endStretch(now)
        stretchFrom = now
        send(playing = true, final = false)
        schedule()
    }

    private fun send(playing: Boolean, final: Boolean) {
        val s = session ?: return
        if (starts.isEmpty() && !final) return
        pings++
        val position = player.currentPosition / 1000.0
        val elapsed = (android.os.SystemClock.elapsedRealtime() - startedAt) / 1000.0
        val st = starts.toList()
        val et = ends.toList()
        starts.clear(); ends.clear()
        io.execute {
            runCatching { InnerTube.pingWatchtime(s, position, st, et, playing, elapsed, final) }
                .onFailure { Log.w("YTXTube", "watch time for ${s.videoId}", it) }
        }
    }

    private companion object {
        val PING_DELAYS_MS = longArrayOf(10_000, 10_000, 10_000, 40_000).toList()
    }
}

private class SpeedKeeper(private val player: ExoPlayer) : Player.Listener {
    private var videoId: String? = null

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        val id = mediaItem?.mediaId?.ifBlank { null } ?: return
        if (id == videoId) return
        videoId = id
        player.setPlaybackSpeed(PlaybackSpeed.forNewVideo)
    }
}

@OptIn(UnstableApi::class)
private class SponsorSkipper(private val player: ExoPlayer) : Player.Listener {
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        val id = mediaItem?.mediaId?.takeIf { it.isNotBlank() } ?: return
        io.execute {
            val segments = SponsorBlock.fetch(id)
            main.post {
                SponsorBlock.forUi[id] = segments

                if (player.currentMediaItem?.mediaId != id) return@post
                val index = player.currentMediaItemIndex
                segments.forEach { segment ->
                    player.createMessage { _, _ -> skip(id, segment) }
                        .setLooper(Looper.getMainLooper())
                        .setPosition(index, segment.startMs)
                        .send()
                }
            }
        }
    }

    private fun skip(videoId: String, segment: SponsorBlock.Segment) {
        if (!SponsorBlock.enabled || segment.action != SponsorBlock.Action.Auto) return
        if (player.currentMediaItem?.mediaId != videoId) return
        if (player.currentPosition > segment.endMs - 500) return
        Log.i("YTXTube", "SponsorBlock: skipping ${segment.category.key} ${segment.startMs}-${segment.endMs} in $videoId")
        ramp(from = 1f, to = 0f, durationMs = 300) {
            player.seekTo(segment.endMs)
            SponsorBlock.lastSkip = SponsorBlock.Skip(videoId, segment)
            ramp(from = 0f, to = 1f, durationMs = 450) {}
        }
    }

    private fun ramp(from: Float, to: Float, durationMs: Long, then: () -> Unit) {
        val start = android.os.SystemClock.uptimeMillis()
        val step = object : Runnable {
            override fun run() {
                val t = ((android.os.SystemClock.uptimeMillis() - start).toFloat() / durationMs).coerceIn(0f, 1f)
                player.volume = from + (to - from) * t
                if (t < 1f) main.postDelayed(this, 16) else then()
            }
        }
        main.post(step)
    }
}

@OptIn(UnstableApi::class)
private class YouTubeMediaSourceFactory(context: Context) : MediaSource.Factory {
    // Share disk MediaCache with Shorts so VOD init segments, seeks, and replays hit local storage
    private val dataSourceFactory: DataSource.Factory = MediaCache.dataSourceFactory(context)

    // Uncached HTTP DataSource specifically for Live HLS (.m3u8) manifests & live segments
    private val liveDataSourceFactory: DataSource.Factory = DefaultHttpDataSource.Factory()
        .setUserAgent(Net.USER_AGENT)
        .setAllowCrossProtocolRedirects(true)
        .setConnectTimeoutMs(15_000)
        .setReadTimeoutMs(15_000)

    private val fallback = DefaultMediaSourceFactory(dataSourceFactory)

    override fun setDrmSessionManagerProvider(provider: DrmSessionManagerProvider): MediaSource.Factory =
        apply { fallback.setDrmSessionManagerProvider(provider) }

    override fun setLoadErrorHandlingPolicy(policy: LoadErrorHandlingPolicy): MediaSource.Factory =
        apply { fallback.setLoadErrorHandlingPolicy(policy) }

    override fun getSupportedTypes(): IntArray = fallback.supportedTypes

    override fun createMediaSource(mediaItem: MediaItem): MediaSource =
        buildSource(mediaItem)

    private fun buildLiveHlsSource(hlsUrl: String, mediaItem: MediaItem): MediaSource {
        val liveItem = MediaItem.Builder()
            .setUri(hlsUrl)
            .setMediaId(mediaItem.mediaId)
            .setMediaMetadata(mediaItem.mediaMetadata)
            .setLiveConfiguration(
                MediaItem.LiveConfiguration.Builder()
                    .setTargetOffsetMs(6_000L)
                    .build(),
            )
            .build()
        return HlsMediaSource.Factory(liveDataSourceFactory)
            .setAllowChunklessPreparation(true)
            .createMediaSource(liveItem)
    }

    private fun buildSource(mediaItem: MediaItem): MediaSource {
        if (mediaItem.localConfiguration?.uri?.scheme == "file") {
            return fallback.createMediaSource(mediaItem)
        }
        val info = StreamCache.get(mediaItem.mediaId)
        val cachedHls = LiveHlsResolver.peek(mediaItem.mediaId)
        if (info == null) {
            if (!cachedHls.isNullOrBlank()) {
                return buildLiveHlsSource(cachedHls, mediaItem)
            }
            return fallback.createMediaSource(mediaItem)
        }

        val isLive = info.streamType == StreamType.LIVE_STREAM || info.streamType == StreamType.AUDIO_LIVE_STREAM
        val hlsUrl = cachedHls ?: info.hlsUrl?.ifBlank { null }
        if (isLive && !hlsUrl.isNullOrBlank()) {
            Log.i("YTXTube", "media source ${mediaItem.mediaId}: playing live HLS stream")
            return buildLiveHlsSource(hlsUrl, mediaItem)
        }

        val picked = StreamSelection.pick(info)
        if (picked.video == null && picked.muxed == null && !hlsUrl.isNullOrBlank()) {
            Log.i("YTXTube", "media source ${mediaItem.mediaId}: no progressive streams, playing HLS")
            return buildLiveHlsSource(hlsUrl, mediaItem)
        }

        if (QualityPreference.height == null && picked.audio != null) {
            val adaptive = adaptiveVideo(info, mediaItem)
            if (adaptive != null) {
                Log.i("YTXTube", "media source ${mediaItem.mediaId}: adaptive video up to ${NetworkSpeed.linkHeight()}p + audio itag ${picked.audio.itag}")
                return MergingMediaSource(true, true, adaptive, source(picked.audio, info.duration, mediaItem))
            }
        }
        Log.i(
            "YTXTube",
            "media source ${mediaItem.mediaId}: " + if (picked.usesSeparate) "video itag ${picked.video?.itag} (${picked.video?.height}p) + audio itag ${picked.audio?.itag}"
            else "combined fallback itag ${picked.muxed?.itag} (${picked.muxed?.height}p); video=${picked.video != null} audio=${picked.audio != null}; " +
                "audio offered: " + info.audioStreams.joinToString { "${it.itag}/${it.format}/${it.deliveryMethod}/url=${it.isUrl}/${it.audioTrackType}" },
        )
        val video = picked.video
        val audio = picked.audio
        return when {
            video != null && audio != null -> MergingMediaSource(
                true,
                true,
                source(video, info.duration, mediaItem),
                source(audio, info.duration, mediaItem),
            )
            picked.muxed != null -> source(picked.muxed, info.duration, mediaItem)
            else -> fallback.createMediaSource(mediaItem)
        }
    }

    private fun adaptiveVideo(info: org.schabi.newpipe.extractor.stream.StreamInfo, mediaItem: MediaItem): MediaSource? {
        val durationSec = info.duration.takeIf { it > 0 } ?: return null
        val maxTier = NetworkSpeed.linkHeight()
        val ladder = StreamSelection.autoLadder(info, maxTier)
        val manifests = ladder.mapNotNull { stream ->
            runCatching {
                val xml = YoutubeProgressiveDashManifestCreator.fromProgressiveStreamingUrl(stream.content, stream.itagItem!!, durationSec)
                DashManifestParser().parse(Uri.parse(stream.content), ByteArrayInputStream(xml.toByteArray()))
            }.getOrNull()
        }
        if (manifests.size < 2) return null
        val representations = manifests.map { it.getPeriod(0).adaptationSets[0].representations[0] }
        val base = manifests.first()
        val manifest = DashManifest(
            base.availabilityStartTimeMs, base.durationMs, base.minBufferTimeMs, false,
            C.TIME_UNSET, C.TIME_UNSET, C.TIME_UNSET, C.TIME_UNSET, null, null, null, null,
            listOf(Period("0", 0, listOf(AdaptationSet(0, C.TRACK_TYPE_VIDEO, representations, emptyList(), emptyList(), emptyList())))),
        )
        return DashMediaSource.Factory(dataSourceFactory).createMediaSource(manifest, mediaItem)
    }

    private fun source(stream: Stream, durationSec: Long, mediaItem: MediaItem): MediaSource {
        val url = stream.content
        val itag = stream.itagItem
        if (itag != null && durationSec > 0) {
            val dash = runCatching {
                val xml = YoutubeProgressiveDashManifestCreator.fromProgressiveStreamingUrl(url, itag, durationSec)
                val manifest = DashManifestParser().parse(Uri.parse(url), ByteArrayInputStream(xml.toByteArray()))
                DashMediaSource.Factory(dataSourceFactory).createMediaSource(manifest, mediaItem)
            }.getOrNull()
            if (dash != null) return dash
        }

        return ProgressiveMediaSource.Factory(dataSourceFactory)
            .createMediaSource(mediaItem.buildUpon().setUri(url).build())
    }
}
