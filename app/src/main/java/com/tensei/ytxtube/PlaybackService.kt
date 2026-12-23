package com.tensei.ytxtube

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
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
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.dashmanifestcreators.YoutubeProgressiveDashManifestCreator
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.Stream
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import java.io.ByteArrayInputStream
import java.util.Locale
import java.util.concurrent.Executors

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private var session: MediaSession? = null
    private val resolver = MoreExecutors.listeningDecorator(Executors.newFixedThreadPool(2))

    private var resumeSaver: ResumeSaver? = null
    private var watchTime: WatchTimeReporter? = null
    private var sponsorSkipper: SponsorSkipper? = null
    private var autoNextController: AutoNextController? = null
    private var streamRecoverer: StreamRecoverer? = null

    override fun onCreate() {
        super.onCreate()

        // Cap buffer RAM safely so ColorOS/MIUI/low-RAM phones don't kill background playback
        val heapBudget = (Runtime.getRuntime().maxMemory() / 4L)
            .coerceAtMost(Int.MAX_VALUE.toLong())
            .toInt()
        val targetBufferBytes = minOf(64 * 1024 * 1024, heapBudget).coerceAtLeast(16 * 1024 * 1024)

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
                    .setBufferDurationsMs(45_000, 75_000, 500, 1_500)
                    .setBackBuffer(15_000, true)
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
        sponsorSkipper = SponsorSkipper(player).also(player::addListener)
        player.addListener(SpeedKeeper(player))
        val autoNext = AutoNextController(player).also {
            autoNextController = it
            player.addListener(it)
        }
        BeatSyncBus.attachToPlayer(player)

        if (AudioOnly.enabled) {
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
                .build()
        }

        streamRecoverer = StreamRecoverer(
            player = player,
            sources = sources,
            resolver = resolver,
            onPermanentFailure = { failedId -> autoNext.advanceAfterError(failedId) },
        ).also(player::addListener)

        resumeSaver = ResumeSaver(player).also(player::addListener)
        watchTime = WatchTimeReporter(player).also(player::addListener)
        session = MediaSession.Builder(this, player)
            .setSessionActivity(openApp)
            .setCallback(SessionCallback())
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Keep playing while app stays in Recents / screen off, but stop immediately when swiped away from Recents
        runCatching {
            session?.player?.let { p ->
                p.playWhenReady = false
                p.pause()
                p.stop()
                p.clearMediaItems()
            }
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        }
        runCatching { pauseAllPlayersAndStopSelf() }
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        BeatSyncBus.releaseVisualizer()
        resumeSaver?.saveNow()
        watchTime?.finish()
        watchTime?.release()
        sponsorSkipper?.release()
        autoNextController?.release()
        streamRecoverer?.release()
        session?.run {
            player.release()
            release()
        }
        session = null
        resolver.shutdownNow()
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

    private data class Candidate(
        val id: String,
        val title: String,
        val channel: String,
        val thumbUrl: String?,
        val durationSec: Long,
        val fromRadioMix: Boolean,
        val rank: Int,
    )

    private data class SeedProfile(
        val id: String,
        val title: String,
        val channel: String,
        val durationSec: Long,
        val tokens: Set<String>,
        val vibeTags: Set<String>,
        val isMusicLike: Boolean,
    )

    private val lock = Any()
    private var seedProfile: SeedProfile? = null
    private var seedId: String? = null
    private val radioMixQueue = ArrayDeque<Candidate>()
    private val fetchedMixIds = HashSet<String>()
    private val crawledRelatedIds = HashSet<String>()
    private val sessionPlayed = LinkedHashSet<String>()
    private val recentChannels = ArrayDeque<String>()
    private var fallbackRound = 0

    fun release() {
        pendingPrequeue?.let(main::removeCallbacks)
        pendingPrequeue = null
        pendingAdvance?.let(main::removeCallbacks)
        pendingAdvance = null
        io.shutdownNow()
    }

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

        val isAutoQueued = mediaItem.mediaMetadata.extras?.getBoolean("auto_queued", false) == true

        // Keep playlist compact during long listening so RAM doesn't grow
        val idx = player.currentMediaItemIndex
        if (idx > 12) {
            runCatching { player.removeMediaItems(0, idx - 8) }
        }

        if (id != currentId) {
            currentId = id
            fetchingForId = null
            AutoPlaySettings.recordPlayed(id)

            synchronized(lock) {
                if (!isAutoQueued) {
                    // User manually picked a new song/video -> lock new genre/vibe anchor here
                    seedId = id
                    seedProfile = null
                    radioMixQueue.clear()
                    fetchedMixIds.clear()
                    crawledRelatedIds.clear()
                    recentChannels.clear()
                    fallbackRound = 0
                } else if (seedId == null) {
                    seedId = id
                }
                rememberPlayedLocked(id)
                val artist = mediaItem.mediaMetadata.artist?.toString()?.trim()?.lowercase(Locale.ROOT)
                if (!artist.isNullOrBlank()) {
                    recentChannels.addLast(artist)
                    while (recentChannels.size > 4) recentChannels.removeFirst()
                }
            }

            if (AutoPlaySettings.enabled && !AutoPlaySettings.userLoopEnabled) {
                schedulePrequeue(id)
            }
        } else if (
            (reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT || reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) &&
            !AutoPlaySettings.userLoopEnabled
        ) {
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

    fun advanceAfterError(failedId: String) {
        main.post {
            if (!AutoPlaySettings.enabled || AutoPlaySettings.userLoopEnabled) return@post
            if (player.currentMediaItem?.mediaId != failedId) return@post
            if (player.currentMediaItemIndex + 1 < player.mediaItemCount) {
                player.seekTo(player.currentMediaItemIndex + 1, 0L)
                player.prepare()
                player.play()
                return@post
            }
            scheduleRelatedAdvance(failedId, delayMs = 250L)
        }
    }

    private fun rememberPlayedLocked(id: String) {
        sessionPlayed.remove(id)
        sessionPlayed.add(id)
        while (sessionPlayed.size > 500) {
            val first = sessionPlayed.firstOrNull() ?: break
            sessionPlayed.remove(first)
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
                player.prepare()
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
                    player.addMediaItem(nextItem)
                    player.seekTo(player.mediaItemCount - 1, 0L)
                    player.prepare()
                    player.play()
                }
            }
        }
        pendingAdvance = task
        if (delayMs <= 0L) main.post(task) else main.postDelayed(task, delayMs)
    }

    private fun resolveNextRelated(currentVideoId: String): MediaItem? {
        val currentInfo = StreamCache.getOrLoad(currentVideoId)
        if (currentInfo.streamType == StreamType.LIVE_STREAM || currentInfo.streamType == StreamType.AUDIO_LIVE_STREAM) {
            return null
        }

        val anchor: SeedProfile = synchronized(lock) {
            if (seedProfile == null || seedId == currentVideoId) {
                val built = buildProfile(currentVideoId, currentInfo)
                if (seedProfile == null || seedId == currentVideoId) {
                    seedProfile = built
                    if (seedId == null) seedId = currentVideoId
                }
                built
            } else {
                seedProfile!!
            }
        }
        val currentProfile = buildProfile(currentVideoId, currentInfo)

        // 1. Official YouTube Radio Mix (RD<videoId>)
        ensureRadioMixPopulated(anchor.id, currentVideoId)

        val playedSnapshot: Set<String>
        val recentChSnapshot: List<String>
        val mixSnapshot: List<Candidate>
        synchronized(lock) {
            playedSnapshot = HashSet(sessionPlayed)
            recentChSnapshot = recentChannels.toList()
            mixSnapshot = radioMixQueue.toList()
        }

        val pool = LinkedHashMap<String, Candidate>()
        val directRelated = extractRelatedCandidates(currentInfo, fromRadioMix = false)

        // Direct related items first (especially accurate for regional/lofi songs)
        directRelated.forEach { c ->
            if (c.id != currentVideoId && !isAlreadyPlayed(c.id, playedSnapshot)) {
                pool[c.id] = c
            }
        }

        // Official Radio Mix items
        mixSnapshot.forEach { c ->
            if (c.id != currentVideoId && !isAlreadyPlayed(c.id, playedSnapshot)) {
                pool.putIfAbsent(c.id, c)
            }
        }

        // Seed video's cached related items to keep genre locked
        if (anchor.id != currentVideoId) {
            StreamCache.get(anchor.id)?.let { seedInfo ->
                extractRelatedCandidates(seedInfo, fromRadioMix = false).forEach { c ->
                    if (c.id != currentVideoId && !isAlreadyPlayed(c.id, playedSnapshot)) {
                        pool.putIfAbsent(c.id, c)
                    }
                }
            }
        }

        // Filter out Shorts and 1-hour jukebox compilations when playing a single song
        val ranked = pool.values
            .filterNot { isUnwantedShort(it, anchor) || isLongCompilation(it, anchor) }
            .sortedByDescending { scoreCandidate(it, anchor, currentProfile, recentChSnapshot) }
            .toMutableList()

        // 2. One-hop graph crawl from an uncrawled related item if pool ran low
        if (ranked.size < 2) {
            val hopId = synchronized(lock) {
                directRelated.firstOrNull { it.id != currentVideoId && it.id !in crawledRelatedIds }
                    ?.id
                    ?.also { crawledRelatedIds.add(it) }
            }
            if (hopId != null) {
                runCatching { StreamCache.getOrLoad(hopId) }.getOrNull()?.let { hopInfo ->
                    extractRelatedCandidates(hopInfo, fromRadioMix = false)
                        .filter {
                            it.id != currentVideoId &&
                                !isAlreadyPlayed(it.id, playedSnapshot) &&
                                !isUnwantedShort(it, anchor) &&
                                !isLongCompilation(it, anchor)
                        }
                        .sortedByDescending { scoreCandidate(it, anchor, currentProfile, recentChSnapshot) }
                        .forEach { c -> if (ranked.none { it.id == c.id }) ranked.add(c) }
                }
            }
        }

        // 3. Smart genre-locked search fallback if graph + RD mix ran dry (zero repeats)
        if (ranked.isEmpty()) {
            val round = synchronized(lock) { fallbackRound++ }
            val fallbackCandidates = fetchGenreLockedFallback(anchor, currentProfile, directRelated, currentVideoId, playedSnapshot, round)
            ranked.addAll(
                fallbackCandidates
                    .filterNot { isUnwantedShort(it, anchor) || isLongCompilation(it, anchor) }
                    .sortedByDescending { scoreCandidate(it, anchor, currentProfile, recentChSnapshot) },
            )
        }

        // 4. Relax compilation filter only if still empty (still never repeating played songs)
        if (ranked.isEmpty()) {
            ranked.addAll(
                pool.values
                    .filterNot { isUnwantedShort(it, anchor) }
                    .sortedByDescending { scoreCandidate(it, anchor, currentProfile, recentChSnapshot) },
            )
        }

        // Try top candidates in order so a single unavailable/blocked video never stops playback
        for (picked in ranked.take(5)) {
            val nextInfo = runCatching { StreamCache.getOrLoad(picked.id) }.getOrNull() ?: continue
            if (nextInfo.streamType == StreamType.LIVE_STREAM || nextInfo.streamType == StreamType.AUDIO_LIVE_STREAM) {
                continue
            }
            synchronized(lock) {
                radioMixQueue.removeAll { it.id == picked.id }
            }
            Net.prewarmMediaConnection()
            val thumbUri = (picked.thumbUrl ?: nextInfo.thumbnails.maxByOrNull { it.width }?.url)?.let(Uri::parse)
            return MediaItem.Builder()
                .setMediaId(picked.id)
                .setUri(YouTube.watchUrl(picked.id))
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(picked.title.ifBlank { nextInfo.name })
                        .setArtist(picked.channel.ifBlank { nextInfo.uploaderName })
                        .setArtworkUri(thumbUri)
                        .setMediaType(MediaMetadata.MEDIA_TYPE_VIDEO)
                        .setExtras(Bundle().apply { putBoolean("auto_queued", true) })
                        .build(),
                )
                .build()
        }
        return null
    }

    private fun ensureRadioMixPopulated(anchorId: String, currentVideoId: String) {
        val targetMixId = synchronized(lock) {
            val remaining = radioMixQueue.count { !isAlreadyPlayed(it.id, sessionPlayed) && it.id != currentVideoId }
            if (remaining >= 4) return
            when {
                !fetchedMixIds.contains(anchorId) -> {
                    fetchedMixIds.add(anchorId)
                    anchorId
                }
                !fetchedMixIds.contains(currentVideoId) -> {
                    fetchedMixIds.add(currentVideoId)
                    currentVideoId
                }
                else -> return
            }
        }

        val mixUrl = "https://www.youtube.com/watch?v=$targetMixId&list=RD$targetMixId"
        val items = runCatching {
            val playlist = PlaylistInfo.getInfo(ServiceList.YouTube, mixUrl)
            playlist.relatedItems.filterIsInstance<StreamInfoItem>()
        }.getOrNull().orEmpty()

        if (items.isEmpty()) return

        val service = ServiceList.YouTube
        val extracted = items.mapIndexedNotNull { idx, item ->
            if (item.streamType != StreamType.VIDEO_STREAM) return@mapIndexedNotNull null
            val cid = runCatching { service.streamLHFactory.getId(item.url) }.getOrNull() ?: return@mapIndexedNotNull null
            if (cid.isBlank()) return@mapIndexedNotNull null
            Candidate(
                id = cid,
                title = item.name.orEmpty(),
                channel = item.uploaderName.orEmpty(),
                thumbUrl = item.thumbnails.maxByOrNull { it.width }?.url,
                durationSec = item.duration,
                fromRadioMix = true,
                rank = idx,
            )
        }

        synchronized(lock) {
            val existing = radioMixQueue.mapTo(HashSet()) { it.id }
            extracted.forEach { c ->
                if (existing.add(c.id)) radioMixQueue.addLast(c)
            }
        }
    }

    private fun extractRelatedCandidates(info: StreamInfo, fromRadioMix: Boolean): List<Candidate> {
        val service = ServiceList.YouTube
        return info.relatedItems
            .filterIsInstance<StreamInfoItem>()
            .filter { it.streamType == StreamType.VIDEO_STREAM }
            .mapIndexedNotNull { idx, item ->
                val cid = runCatching { service.streamLHFactory.getId(item.url) }.getOrNull() ?: return@mapIndexedNotNull null
                if (cid.isBlank()) return@mapIndexedNotNull null
                Candidate(
                    id = cid,
                    title = item.name.orEmpty(),
                    channel = item.uploaderName.orEmpty(),
                    thumbUrl = item.thumbnails.maxByOrNull { it.width }?.url,
                    durationSec = item.duration,
                    fromRadioMix = fromRadioMix,
                    rank = idx,
                )
            }
    }

    private fun fetchGenreLockedFallback(
        anchor: SeedProfile,
        current: SeedProfile,
        directRelated: List<Candidate>,
        currentVideoId: String,
        playedSnapshot: Set<String>,
        round: Int,
    ): List<Candidate> {
        val service = ServiceList.YouTube
        val cleanTitle = anchor.title
            .replace(Regex("\\(.*?\\)|\\[.*?\\]"), " ")
            .replace(Regex("[|\\-–—/•]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        val titleWords = cleanTitle
            .split(" ")
            .filter { it.length >= 2 && it.lowercase(Locale.ROOT) !in STOP_WORDS }

        val freq = HashMap<String, Int>()
        directRelated.take(10).forEach { c ->
            tokenize(c.title).forEach { tok -> freq[tok] = (freq[tok] ?: 0) + 1 }
        }
        val commonTokens = freq.entries
            .filter { it.value >= 2 && it.key.length >= 3 }
            .sortedByDescending { it.value }
            .map { it.key }
            .take(3)

        val vibeHint = anchor.vibeTags.take(2).joinToString(" ")
        val coreTitle = titleWords.take(4).joinToString(" ")
        val query = when (round % 3) {
            0 -> listOf(commonTokens.joinToString(" "), vibeHint).filter { it.isNotBlank() }.joinToString(" ")
                .ifBlank { listOf(coreTitle, vibeHint).filter { it.isNotBlank() }.joinToString(" ") }
            1 -> listOf(coreTitle, vibeHint, anchor.channel.take(22)).filter { it.isNotBlank() }.joinToString(" ")
            else -> listOf(
                directRelated.firstOrNull()?.channel?.take(22).orEmpty(),
                vibeHint,
                titleWords.take(2).joinToString(" "),
            ).filter { it.isNotBlank() }.joinToString(" ")
        }.trim().ifBlank { current.title.take(36) }

        if (query.isBlank()) return emptyList()

        return runCatching {
            val handler = service.searchQHFactory.fromQuery(query, listOf(YoutubeSearchQueryHandlerFactory.VIDEOS), "")
            SearchInfo.getInfo(service, handler).relatedItems
                .filterIsInstance<StreamInfoItem>()
                .filter { it.streamType == StreamType.VIDEO_STREAM }
                .mapIndexedNotNull { idx, item ->
                    val cid = runCatching { service.streamLHFactory.getId(item.url) }.getOrNull() ?: return@mapIndexedNotNull null
                    if (cid.isBlank() || cid == currentVideoId || isAlreadyPlayed(cid, playedSnapshot)) return@mapIndexedNotNull null
                    Candidate(
                        id = cid,
                        title = item.name.orEmpty(),
                        channel = item.uploaderName.orEmpty(),
                        thumbUrl = item.thumbnails.maxByOrNull { it.width }?.url,
                        durationSec = item.duration,
                        fromRadioMix = false,
                        rank = idx + 10,
                    )
                }
        }.getOrDefault(emptyList())
    }

    private fun isAlreadyPlayed(id: String, playedSnapshot: Set<String>): Boolean =
        playedSnapshot.contains(id) || AutoPlaySettings.isRecentlyPlayed(id)

    private fun isLongCompilation(candidate: Candidate, anchor: SeedProfile): Boolean {
        val anchorIsSingle = anchor.durationSec in 1L..660L
        if (!anchorIsSingle) return false
        if (candidate.durationSec > 720L) return true
        val lower = candidate.title.lowercase(Locale.ROOT)
        return COMPILATION_KEYWORDS.any { lower.contains(it) } && (candidate.durationSec == 0L || candidate.durationSec > 540L)
    }

    private fun isUnwantedShort(candidate: Candidate, anchor: SeedProfile): Boolean {
        val lower = candidate.title.lowercase(Locale.ROOT)
        if (lower.contains("#shorts") || lower.contains("#short")) return true
        if (anchor.durationSec > 75L && candidate.durationSec in 1L..65L) return true
        return false
    }

    private fun buildProfile(id: String, info: StreamInfo): SeedProfile {
        val title = info.name.orEmpty()
        val channel = info.uploaderName.orEmpty()
        val tokens = tokenize("$title $channel")
        val vibes = extractVibeTags(tokens)
        val isMusic = vibes.any { it in MUSIC_VIBE_TAGS } ||
            info.duration in 90L..600L && (
                tokens.any { it in MUSIC_SIGNAL_WORDS } ||
                    channel.lowercase(Locale.ROOT).let {
                        it.contains("music") || it.contains("records") || it.contains("t-series") ||
                            it.contains("saregamapa") || it.contains("saregama") || it.contains("tips") ||
                            it.contains("vevo") || it.contains("zee") || it.contains("sony") ||
                            it.contains("shemaroo") || it.contains("gaane") || it.contains("films") ||
                            it.contains("lofi") || it.contains("editz")
                    }
                )
        return SeedProfile(
            id = id,
            title = title,
            channel = channel,
            durationSec = info.duration,
            tokens = tokens,
            vibeTags = vibes,
            isMusicLike = isMusic,
        )
    }

    private fun scoreCandidate(
        c: Candidate,
        anchor: SeedProfile,
        current: SeedProfile,
        recentChannels: List<String>,
    ): Int {
        var score = 0

        if (c.fromRadioMix) {
            score += 44 - (c.rank.coerceAtMost(20) * 2)
        } else {
            score += 34 - c.rank.coerceAtMost(24)
        }

        val cTokens = tokenize("${c.title} ${c.channel}")
        val cVibes = extractVibeTags(cTokens)

        score += cVibes.count { it in anchor.vibeTags } * 22
        score += cVibes.count { it in current.vibeTags } * 10
        score += (cTokens.count { it in anchor.tokens }.coerceAtMost(6)) * 9
        score += (cTokens.count { it in current.tokens }.coerceAtMost(5)) * 5

        if (anchor.isMusicLike) {
            if (cTokens.any { it in NON_MUSIC_NOISE_WORDS }) score -= 50
            if (cTokens.any { it in MUSIC_SIGNAL_WORDS } || cVibes.isNotEmpty()) score += 10
        }

        val dur = c.durationSec
        if (dur > 0L && anchor.durationSec in 60L..660L) {
            when {
                dur in 90L..600L -> score += 26
                dur in 601L..900L -> score -= 12
                dur > 900L -> score -= 80
            }
        } else if (dur > 0L && anchor.durationSec > 1200L) {
            if (dur >= 600L) score += 14
        }

        val chLower = c.channel.trim().lowercase(Locale.ROOT)
        if (chLower.isNotBlank()) {
            val sameAsAnchor = chLower == anchor.channel.trim().lowercase(Locale.ROOT)
            val recentRepeatCount = recentChannels.count { it == chLower }
            if (sameAsAnchor && recentRepeatCount < 2) score += 10
            if (recentRepeatCount >= 2) score -= 12 * recentRepeatCount
        }

        return score
    }

    private fun tokenize(text: String): Set<String> =
        text.lowercase(Locale.ROOT)
            .split(Regex("[^\\p{L}\\p{Nd}]+"))
            .filter { it.length >= 2 && it !in STOP_WORDS }
            .toSet()

    private fun extractVibeTags(tokens: Set<String>): Set<String> =
        tokens.filterTo(HashSet()) { it in KNOWN_VIBE_TAGS }

    private companion object {
        val STOP_WORDS = setOf(
            "the", "and", "for", "with", "from", "this", "that", "your", "official",
            "video", "full", "hd", "4k", "new", "best", "top", "superhit", "hit", "hits",
            "latest", "status", "whatsapp", "lyrics", "lyrical", "audio", "ft", "feat",
            "by", "in", "on", "of", "to", "ka", "ki", "ke", "se", "me", "hai", "ho",
        )

        val COMPILATION_KEYWORDS = listOf(
            "jukebox", "nonstop", "non-stop", "non stop", "full album", "back to back",
            "golden voices", "evergreen hits", "superhit romantic songs", "best of",
            "top 10", "top 20", "top 30", "top 50", "top 100", "mashup", "compilation",
            "1 hour", "2 hour", "collection", "all songs", "hits |"
        )

        val MUSIC_SIGNAL_WORDS = setOf(
            "song", "songs", "gaana", "gaane", "geet", "music", "dj", "remix",
            "lofi", "slowed", "reverb", "unplugged", "acoustic", "cover",
            "bhajan", "aarti", "chalisa", "mantra", "ghazal", "qawwali", "sufi", "rap",
            "soundtrack", "ost", "album", "evergreen", "melody", "melodies",
        )

        val MUSIC_VIBE_TAGS = setOf(
            "old", "retro", "classic", "evergreen", "60s", "70s", "80s", "90s", "2000s",
            "bollywood", "hindi", "rajasthani", "marwadi", "marwari", "meena", "punjabi",
            "haryanvi", "bhojpuri", "gujarati", "marathi", "tamil", "telugu", "kannada",
            "malayalam", "bengali", "english", "lofi", "slowed", "reverb", "remix", "dj",
            "unplugged", "bhajan", "devotional", "aarti", "krishna", "shiv",
            "hanuman", "ghazal", "qawwali", "sufi", "sad", "romantic", "love", "party",
            "rap", "hiphop", "pop", "rock", "kishore", "lata", "rafi", "asha", "mukesh",
            "udit", "alka", "kumar", "sanu", "sonu", "arijit", "shreya", "atif", "rahman",
            "jagjit", "nusrat", "rahat", "sidhu", "karan", "diljit", "yo", "badshah",
            "twinkle", "vaishnav", "raju", "rawal", "govind", "rana", "geet", "folk",
        )

        val KNOWN_VIBE_TAGS = MUSIC_VIBE_TAGS + setOf(
            "podcast", "comedy", "standup", "tech", "coding", "android", "kotlin",
            "cricket", "football", "gaming", "minecraft", "bgmi", "pubg", "cooking",
            "recipe", "news", "documentary", "motivation", "fitness", "workout",
            "travel", "vlog", "anime", "movie", "movies", "cartoon", "kids",
        )

        val NON_MUSIC_NOISE_WORDS = setOf(
            "vlog", "vlogs", "prank", "unboxing", "gameplay", "walkthrough", "reaction",
            "news", "breaking", "interview", "debate", "tutorial", "review", "roast",
            "bgmi", "pubg", "freefire", "minecraft",
        )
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
    private val onPermanentFailure: (String) -> Unit,
) : Player.Listener {
    private val main = Handler(Looper.getMainLooper())
    private var lastId: String? = null
    private var lastPositionMs = 0L
    private var attemptsForCurrent = 0
    private var pendingRetry: Runnable? = null

    fun release() {
        pendingRetry?.let(main::removeCallbacks)
        pendingRetry = null
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        pendingRetry?.let(main::removeCallbacks)
        pendingRetry = null
        attemptsForCurrent = 0
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        if (isPlaying) {
            StreamRecovery.recovering = null
            StreamRecovery.failed = null
        }
    }

    override fun onPlayerError(error: PlaybackException) {
        val item = player.currentMediaItem ?: return
        if (item.localConfiguration?.uri?.scheme == "file") return
        val id = item.mediaId
        if (id.isBlank()) return

        if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
            player.seekToDefaultPosition()
            player.prepare()
            player.play()
            return
        }

        val isLiveStream = !LiveHlsResolver.peek(id).isNullOrBlank()
        val recoverable = isLiveStream || isRecoverableError(error.errorCode)
        if (!recoverable) {
            Log.w("YTXTube", "non-recoverable playback error ${error.errorCode} for $id; advancing")
            onPermanentFailure(id)
            return
        }

        val position = player.currentPosition.coerceAtLeast(0L)
        if (id != lastId || position >= lastPositionMs + PROGRESS_MS) {
            attemptsForCurrent = 0
        }
        lastId = id
        lastPositionMs = position

        if (attemptsForCurrent >= MAX_ATTEMPTS) {
            Log.w("YTXTube", "stream failed $MAX_ATTEMPTS times for $id at ${position / 1000}s; skipping to next")
            StreamRecovery.recovering = null
            StreamRecovery.failed = id to YouTube.friendlyError(error)
            onPermanentFailure(id)
            return
        }

        val attempt = ++attemptsForCurrent
        val delayMs = RETRY_DELAYS_MS.getOrElse(attempt - 1) { RETRY_DELAYS_MS.last() }
        Log.i("YTXTube", "stream error (${error.errorCode}) for $id; retry $attempt/$MAX_ATTEMPTS in ${delayMs}ms")
        StreamRecovery.failed = null
        StreamRecovery.recovering = id

        pendingRetry?.let(main::removeCallbacks)
        val task = Runnable {
            if (player.currentMediaItem?.mediaId != id) {
                StreamRecovery.recovering = null
                return@Runnable
            }
            StreamCache.invalidate(id)
            resolver.execute {
                val result = runCatching {
                    val info = StreamCache.getOrLoad(id)
                    val live = info.streamType == StreamType.LIVE_STREAM || info.streamType == StreamType.AUDIO_LIVE_STREAM
                    if (live) {
                        LiveHlsResolver.resolve(id, info)
                    }
                    info
                }
                main.post {
                    if (player.currentMediaItem?.mediaId != id || player.playerError == null) {
                        StreamRecovery.recovering = null
                        return@post
                    }
                    result
                        .onSuccess {
                            StreamRecovery.recovering = null
                            resume(item, if (isLiveStream) C.TIME_UNSET else position)
                        }
                        .onFailure { err ->
                            Log.w("YTXTube", "re-extracting $id failed (attempt $attempt)", err)
                            if (attemptsForCurrent >= MAX_ATTEMPTS) {
                                StreamRecovery.recovering = null
                                StreamRecovery.failed = id to YouTube.friendlyError(err)
                                onPermanentFailure(id)
                            } else {
                                onPlayerError(error)
                            }
                        }
                }
            }
        }
        pendingRetry = task
        main.postDelayed(task, delayMs)
    }

    private fun isRecoverableError(code: Int): Boolean = when (code) {
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
        PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
        PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
        PlaybackException.ERROR_CODE_TIMEOUT,
        PlaybackException.ERROR_CODE_UNSPECIFIED -> true
        else -> false
    }

    private fun resume(item: MediaItem, positionMs: Long) {
        val index = player.currentMediaItemIndex
        if (index < 0 || index >= player.mediaItemCount) return
        player.addMediaSource(index + 1, sources.createMediaSource(item))
        player.removeMediaItem(index)
        if (positionMs == C.TIME_UNSET || positionMs <= 0L) {
            player.seekToDefaultPosition(index)
        } else {
            player.seekTo(index, positionMs)
        }
        player.prepare()
        player.play()
    }

    private companion object {
        const val PROGRESS_MS = 20_000L
        const val MAX_ATTEMPTS = 4
        val RETRY_DELAYS_MS = longArrayOf(1_200L, 3_000L, 6_000L, 10_000L)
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

    fun release() {
        main.removeCallbacks(tick)
        io.shutdownNow()
    }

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

    fun release() {
        main.removeCallbacksAndMessages(null)
        io.shutdownNow()
    }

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
