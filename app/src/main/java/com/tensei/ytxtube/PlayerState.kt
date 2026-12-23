package com.tensei.ytxtube

import android.content.ComponentName
import android.os.Bundle
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType

object AutoPlaySettings {
    var enabled by mutableStateOf(true)
    var userLoopEnabled by mutableStateOf(false)
    private val recentIds = LinkedHashSet<String>()

    @Synchronized
    fun recordPlayed(id: String?) {
        if (id.isNullOrBlank()) return
        recentIds.remove(id)
        recentIds.add(id)
        while (recentIds.size > 500) {
            val first = recentIds.firstOrNull() ?: break
            recentIds.remove(first)
        }
    }

    @Synchronized
    fun isRecentlyPlayed(id: String): Boolean = id in recentIds
}

@Stable
class PlayerState(private val scope: CoroutineScope) {
    private val crashGuard = CoroutineExceptionHandler { _, throwable ->
        Log.w(TAG, "Recovered from background player coroutine error", throwable)
        isBuffering = false
        loading = false
        relatedLoadingMore = false
    }
    private val safeScope = CoroutineScope(scope.coroutineContext + SupervisorJob() + crashGuard)

    var controller by mutableStateOf<MediaController?>(null)
        internal set

    var current by mutableStateOf<VideoItem?>(null)
        private set
    var details by mutableStateOf<VideoDetails?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    var relatedLoadingMore by mutableStateOf(false)
        private set
    var relatedHasMore by mutableStateOf(true)
        private set

    var isPlaying by mutableStateOf(false)
        private set
    var isBuffering by mutableStateOf(false)
        private set
    var positionMs by mutableLongStateOf(0L)
        private set
    var bufferedMs by mutableLongStateOf(0L)
        private set
    var durationMs by mutableLongStateOf(0L)
        private set

    var speed by mutableFloatStateOf(1f)
        private set
    var loopEnabled by mutableStateOf(false)
        private set
    var shuffleEnabled by mutableStateOf(false)
        private set
    var isMusicMode by mutableStateOf(false)
    var autoPlayEnabled: Boolean
        get() = AutoPlaySettings.enabled
        private set(value) {
            AutoPlaySettings.enabled = value
        }
    var videoZoom by mutableFloatStateOf(1f)
    var zoomToFill by mutableStateOf(false)

    private var autoAdvancing = false

    // Session seed + endless related-graph crawler state
    private var seedVideo: VideoItem? = null
    private var rawRelatedCache: List<VideoItem> = emptyList()
    private var radioMixItems: List<VideoItem> = emptyList()
    private val crawledIds = LinkedHashSet<String>()
    private val fetchedMixForIds = LinkedHashSet<String>()
    private var searchPageRound = 0
    private var emptyMoreRounds = 0
    private var radioMixJob: Job? = null
    private var loadMoreRelatedJob: Job? = null

    fun resetZoom() { videoZoom = 1f; zoomToFill = false }

    fun toggleZoomToFill() {
        zoomToFill = !zoomToFill
        actionMessage = if (zoomToFill) "Zoomed to fill screen" else "Fit to screen"
    }

    fun toggleAutoPlay() {
        val next = !AutoPlaySettings.enabled
        AutoPlaySettings.enabled = next
        actionMessage = if (next) "Autoplay on" else "Autoplay off"
        val player = controller ?: return
        if (!next) {
            removeAutoQueuedItems(player)
        }
    }

    private fun removeAutoQueuedItems(player: MediaController) {
        runCatching {
            for (i in player.mediaItemCount - 1 downTo player.currentMediaItemIndex + 1) {
                val isAuto = player.getMediaItemAt(i).mediaMetadata.extras?.getBoolean("auto_queued", false) == true
                if (isAuto) {
                    player.removeMediaItem(i)
                }
            }
        }
    }

    fun toggleShuffle() {
        val player = controller ?: return
        val next = !player.shuffleModeEnabled
        player.shuffleModeEnabled = next
        shuffleEnabled = next
        actionMessage = if (shuffleEnabled) "Shuffle on" else "Shuffle off"
    }

    fun skipNext() {
        val player = controller
        if (player != null && player.currentMediaItemIndex + 1 < player.mediaItemCount) {
            runCatching {
                player.seekTo(player.currentMediaItemIndex + 1, 0L)
                player.play()
            }
            return
        }
        if (queue.isNotEmpty()) {
            playFromQueue(0)
        } else {
            autoPlayNext()
        }
    }

    fun skipPrevious() {
        val player = controller ?: return
        runCatching { player.seekTo(0) }
    }

    fun toggleLoop() {
        val player = controller ?: return
        val nextLoop = !AutoPlaySettings.userLoopEnabled
        AutoPlaySettings.userLoopEnabled = nextLoop
        val nextMode = if (nextLoop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        player.repeatMode = nextMode
        loopEnabled = nextLoop
        actionMessage = if (loopEnabled) "Loop on" else "Loop off"
    }

    var speedPanelOpen by mutableStateOf(false)

    var holdSpeedActive by mutableStateOf(false)
        internal set

    var scrubPreviewMs by mutableStateOf<Long?>(null)
        internal set
    var scrubDragging by mutableStateOf(false)
        internal set
    private var resumePlayAfterScrub = false
    private var speedBeforeHold: Float? = null
    var videoControlsVisible by mutableStateOf(false)
        internal set

    init {
        safeScope.launch {
            snapshotFlow { StreamRecovery.recovering to StreamRecovery.failed }.collect { (recovering, failed) ->
                syncFromPlayer()
                if (recovering != null && recovering == current?.id) {
                    error = null
                    isBuffering = true
                }
                if (failed != null && failed.first == current?.id) {
                    error = failed.second
                    isBuffering = false
                }
            }
        }
    }

    var videoAspect by mutableFloatStateOf(16f / 9f)
        private set

    private var aspectFromFrames = false

    val stageAspect: Float get() = if (AudioOnly.enabled) AudioStageAspect else {
        min(videoAspect.coerceIn(StageMinAspect, StageMaxAspect), StageFrameAspect)
    }
    var firstFrameRendered by mutableStateOf(false)
        private set

    var playingFormat by mutableStateOf<String?>(null)
        private set

    var decodedHeight by mutableStateOf<Int?>(null)
        private set

    var playingFps by mutableStateOf<Int?>(null)
        private set

    var expanded by mutableStateOf(false)

    var fullscreen by mutableStateOf(false)

    var portraitFullscreen by mutableStateOf(false)

    val portraitVideo get() = videoAspect < 1.02f

    var sheet by mutableStateOf<PlayerSheet?>(null)

    var downloadFor by mutableStateOf<VideoItem?>(null)

    val comments = CommentsState(safeScope)

    val liveChat = LiveChatState(safeScope)

    var accountState by mutableStateOf<VideoAccountState?>(null)
        private set
    private var originalLike = LikeStatus.None
    var inWatchLater by mutableStateOf(false)
        private set

    var audioOptions by mutableStateOf<List<AudioTrackOption>>(emptyList())
        private set

    var captionText by mutableStateOf<String?>(null)
        private set

    private val emptyLikeMap: Map<String, LikeStatus> = emptyMap()
    private val emptyDeltaMap: Map<String, Long> = emptyMap()
    private var likeOverrides by mutableStateOf(emptyLikeMap)
    private var likeDeltas by mutableStateOf(emptyDeltaMap)
    private var dislikeDeltas by mutableStateOf(emptyDeltaMap)

    val currentLike: LikeStatus
        get() = current?.id?.let { likeOverrides[it] } ?: accountState?.like ?: LikeStatus.None

    var actionMessage by mutableStateOf<String?>(null)

    private var loadJob: Job? = null

    private var pendingStart: Pair<VideoItem, Boolean>? = null

    private val known = LinkedHashMap<String, VideoItem>()

    private var preloadedNextId: String? = null

    var queue by mutableStateOf<List<VideoItem>>(emptyList())
        private set

    var musicQueue by mutableStateOf<List<VideoItem>>(emptyList())
        private set

    private fun rememberKnown(item: VideoItem) {
        known.remove(item.id)
        known[item.id] = item
        while (known.size > 400) {
            val first = known.keys.firstOrNull() ?: break
            known.remove(first)
        }
    }

    fun open(item: VideoItem, expand: Boolean = true) {
        openInternal(item, expand = expand, autoQueued = false)
    }

    private fun openInternal(item: VideoItem, expand: Boolean, autoQueued: Boolean) {
        SessionWarmup.onPlaybackRequested()
        if (item.localUri == null) StreamCache.prefetch(item.id)
        if (!autoQueued) {
            isMusicMode = false
            AudioOnly.set(false)
            runCatching { applyVideoTrack() }
            // User manually picked this video -> reset seed to match this exact song/vibe
            seedVideo = item
            radioMixItems = emptyList()
            crawledIds.clear()
            fetchedMixForIds.clear()
            searchPageRound = 0
            emptyMoreRounds = 0
        } else if (seedVideo == null) {
            seedVideo = item
        }
        if (expand) expanded = true
        if (current?.id == item.id && error == null) {
            WatchHistoryStore.record(item)
            seekTo(0L)
            controller?.play()
            return
        }
        rememberKnown(item)
        show(item, startPlayback = true, autoQueued = autoQueued)
    }

    fun openMusic(item: VideoItem, expand: Boolean = true) {
        open(item, expand)
    }

    fun openMusicQueue(items: List<VideoItem>, index: Int, expand: Boolean = true) {
        val item = items.getOrNull(index) ?: return
        open(item, expand)
        items.drop(index + 1).filter { it.id != item.id }.forEach { addToQueue(it) }
    }

    fun playNextMusic(item: VideoItem) {
        playNext(item)
    }

    private var openedAt = 0L

    private fun show(item: VideoItem, startPlayback: Boolean, autoQueued: Boolean = false) {
        endHoldSpeed()
        loadJob?.cancel()
        radioMixJob?.cancel()
        loadMoreRelatedJob?.cancel()
        relatedLoadingMore = false
        relatedHasMore = item.localUri == null && !item.isLive
        emptyMoreRounds = 0
        rawRelatedCache = emptyList()
        preloadedNextId = null
        autoAdvancing = false
        if (startPlayback && !autoQueued) {
            isMusicMode = false
            AudioOnly.set(false)
        }
        if (seedVideo == null) {
            seedVideo = item
        }
        AutoPlaySettings.recordPlayed(item.id)
        WatchHistoryStore.record(item)
        if (startPlayback) {
            runCatching { controller?.pause() }
            isPlaying = false
            isBuffering = true
            positionMs = 0L
            bufferedMs = 0L
            durationMs = 0L
            Net.prewarmMediaConnection()
        } else {
            isPlaying = controller?.isPlaying == true
            isBuffering = controller?.playbackState == Player.STATE_BUFFERING
        }
        openedAt = android.os.SystemClock.elapsedRealtime()
        Log.i("YTXTubeTime", "open ${item.id}")
        current = item
        details = null
        error = null
        firstFrameRendered = false
        videoAspect = 16f / 9f
        aspectFromFrames = false
        decodedHeight = null
        playingFps = null
        playingFormat = null
        loading = true
        sheet = null
        comments.clearFor(item.id)
        liveChat.stop()
        accountState = null
        inWatchLater = false
        audioOptions = emptyList()
        captionText = null
        speedPanelOpen = false
        videoZoom = 1f
        portraitFullscreen = false
        if (item.localUri != null) {
            details = VideoDetails(
                item = item,
                description = "",
                likes = 0,
                dislikes = -1,
                subscribers = 0,
                related = emptyList(),
                playable = true,
                quality = null,
                qualities = emptyList(),
                aspect = null,
            )
            loading = false
            if (startPlayback) startPlayback(item, autoQueued = autoQueued)
            return
        }
        if (Account.signedIn) {
            safeScope.launch {
                runCatching { InnerTube.videoState(item.id) }
                    .onSuccess { if (current?.id == item.id) { accountState = it; originalLike = it.like } }
                    .onFailure { Log.w(TAG, "account state for ${item.id}", it) }
            }
        }
        loadJob = safeScope.launch {
            var lastErr: Throwable? = null
            var loaded: VideoDetails? = null
            for (attempt in 1..3) {
                val res = runCatching { YouTube.details(item.id) }
                val d = res.getOrNull()
                if (d != null) {
                    loaded = d
                    break
                }
                lastErr = res.exceptionOrNull()
                if (lastErr is kotlinx.coroutines.CancellationException) throw lastErr
                if (attempt < 3) {
                    StreamCache.invalidate(item.id)
                    Net.prewarmMediaConnection()
                    delay(250L * attempt)
                }
            }
            if (current?.id != item.id) return@launch
            if (loaded != null) {
                val d = loaded
                Log.i("YTXTubeTime", "details +${android.os.SystemClock.elapsedRealtime() - openedAt}ms")
                if (seedVideo?.id == d.item.id) {
                    seedVideo = d.item
                }
                crawledIds.add(d.item.id)
                rawRelatedCache = d.related
                val anchor = seedVideo ?: d.item
                val rankedInitial = withContext(Dispatchers.Default) {
                    rankSuggestions(
                        currentVideo = d.item,
                        seed = anchor,
                        rawRelated = d.related,
                        mixItems = radioMixItems,
                    )
                }
                details = d.copy(related = rankedInitial)
                relatedHasMore = !d.item.isLive
                if (current?.title.isNullOrBlank() && d.item.title.isNotBlank()) {
                    current = d.item
                }
                WatchHistoryStore.record(d.item)
                refreshTracks()

                if (!aspectFromFrames) d.aspect?.let { videoAspect = it }

                comments.load(item.id)
                rememberKnown(d.item)
                rankedInitial.forEach(::rememberKnown)
                if (!d.playable) {
                    isBuffering = false
                    error = "No playable stream was found for this video."
                } else if (startPlayback) {
                    startPlayback(d.item, autoQueued = autoQueued)
                }
                maybePreloadNext()

                // Enrich with RD Radio Mix in background without jumping UI
                if (!d.item.isLive) {
                    launchRadioMixSync(d.item)
                }

                safeScope.launch(Dispatchers.IO) {
                    val dislikes = runCatching { fetchDislikeCount(item.id) }.getOrDefault(-1L)
                    if (current?.id == item.id && dislikes >= 0) {
                        withContext(Dispatchers.Main) {
                            details = details?.copy(dislikes = dislikes)
                        }
                    }
                }
            } else {
                isBuffering = false
                Log.w(TAG, "details failed for ${item.id}", lastErr)
                error = YouTube.friendlyError(lastErr ?: Exception("Network connection issue"))
                comments.load(item.id)
            }
            loading = false
        }
    }

    /**
     * Endless related-song loader:
     * 1) Crawls YouTube.details(nextRelatedId).related (works for ALL videos, including regional/small channels)
     * 2) Chains official YouTube RD Radio Mix when available
     * 3) Supplements with smart keyword/artist search derived from the actual song (zero repeats, never stops)
     */
    fun loadMoreRelated() {
        val curr = current ?: return
        if (curr.localUri != null || curr.isLive) {
            relatedHasMore = false
            return
        }
        if (relatedLoadingMore || !relatedHasMore) return
        val curDetails = details ?: return
        val anchor = seedVideo ?: curr
        val existingList = curDetails.related
        val existingIds = existingList.mapTo(HashSet()) { it.id }.apply { add(curr.id) }

        relatedLoadingMore = true
        loadMoreRelatedJob?.cancel()
        loadMoreRelatedJob = safeScope.launch {
            try {
                val rankedAdditions = withContext(Dispatchers.IO) {
                    val collected = ArrayList<VideoItem>()

                    // 1. Crawl up to 2 uncrawled related videos via YouTube.details() — guaranteed same-genre graph expansion
                    val crawlTargets = existingList
                        .asSequence()
                        .filter { it.id !in crawledIds && !isLongCompilation(it, anchor) && !it.isLive }
                        .take(2)
                        .map { it.id }
                        .toList()

                    for (targetId in crawlTargets) {
                        crawledIds.add(targetId)
                        val hopRelated = runCatching { YouTube.details(targetId).related }.getOrDefault(emptyList())
                        collected += hopRelated
                    }

                    // 2. Try official YouTube RD Radio Mix if we haven't pulled enough fresh items yet
                    val freshAfterCrawl = countFreshUnique(collected, existingIds, anchor)
                    if (freshAfterCrawl < 8) {
                        val mixSeed = existingList
                            .firstOrNull { it.id !in fetchedMixForIds && !isLongCompilation(it, anchor) }
                            ?.id
                            ?: curr.id.takeIf { it !in fetchedMixForIds }
                        if (mixSeed != null) {
                            fetchedMixForIds.add(mixSeed)
                            collected += fetchYouTubeRadioMix(mixSeed)
                        }
                    }

                    // 3. Smart title/artist-matched search backup (adapts to Rajasthani/Hindi/Punjabi/Lofi/anything)
                    if (countFreshUnique(collected, existingIds, anchor) < 8) {
                        val query = buildSmartRelatedQuery(anchor, curr, existingList, searchPageRound++)
                        if (query.isNotBlank()) {
                            val hits = runCatching { YouTube.searchPage(query, null).videos }.getOrDefault(emptyList())
                            collected += hits
                        }
                    }

                    val freshFiltered = collected
                        .distinctBy { it.id }
                        .filter { v ->
                            v.id !in existingIds &&
                                !v.isLive &&
                                !AutoPlaySettings.isRecentlyPlayed(v.id) &&
                                !isUnwantedShortItem(v, anchor) &&
                                !isLongCompilation(v, anchor)
                        }
                        .ifEmpty {
                            collected
                                .distinctBy { it.id }
                                .filter { v ->
                                    v.id !in existingIds &&
                                        !v.isLive &&
                                        !AutoPlaySettings.isRecentlyPlayed(v.id) &&
                                        !isUnwantedShortItem(v, anchor)
                                }
                        }

                    if (freshFiltered.isEmpty()) {
                        emptyList()
                    } else {
                        rankSuggestions(
                            currentVideo = curr,
                            seed = anchor,
                            rawRelated = freshFiltered,
                            mixItems = emptyList(),
                        ).take(18)
                    }
                }

                if (current?.id != curr.id) return@launch

                if (rankedAdditions.isNotEmpty()) {
                    emptyMoreRounds = 0
                    val latestDetails = details ?: return@launch
                    val latestIds = latestDetails.related.mapTo(HashSet()) { it.id }.apply { add(curr.id) }
                    val uniqueAdditions = rankedAdditions.filter { it.id !in latestIds }
                    if (uniqueAdditions.isNotEmpty()) {
                        details = latestDetails.copy(related = latestDetails.related + uniqueAdditions)
                        uniqueAdditions.forEach(::rememberKnown)
                        val seenMix = radioMixItems.mapTo(HashSet()) { it.id }
                        radioMixItems = (radioMixItems + uniqueAdditions.filter { seenMix.add(it.id) }).takeLast(250)
                    }
                } else {
                    emptyMoreRounds++
                    if (emptyMoreRounds >= 6) {
                        relatedHasMore = false
                    }
                }
            } finally {
                relatedLoadingMore = false
            }
        }
    }

    private fun countFreshUnique(items: List<VideoItem>, existingIds: Set<String>, anchor: VideoItem): Int {
        val seen = HashSet<String>()
        var count = 0
        for (v in items) {
            if (v.id !in existingIds &&
                seen.add(v.id) &&
                !v.isLive &&
                !AutoPlaySettings.isRecentlyPlayed(v.id) &&
                !isUnwantedShortItem(v, anchor) &&
                !isLongCompilation(v, anchor)
            ) {
                count++
            }
        }
        return count
    }

    private fun launchRadioMixSync(currentVideo: VideoItem) {
        val anchor = seedVideo ?: currentVideo
        val targetMixId = when {
            !fetchedMixForIds.contains(anchor.id) -> anchor.id
            !fetchedMixForIds.contains(currentVideo.id) -> currentVideo.id
            else -> null
        } ?: return

        fetchedMixForIds.add(targetMixId)
        radioMixJob?.cancel()
        radioMixJob = safeScope.launch {
            val rankedAdditions = withContext(Dispatchers.IO) {
                val fetched = fetchYouTubeRadioMix(targetMixId)
                if (fetched.isEmpty()) return@withContext emptyList<VideoItem>()
                val curIds = details?.related.orEmpty().mapTo(HashSet()) { it.id }.apply { add(currentVideo.id) }
                val fresh = fetched
                    .distinctBy { it.id }
                    .filter { v ->
                        v.id !in curIds &&
                            !v.isLive &&
                            !AutoPlaySettings.isRecentlyPlayed(v.id) &&
                            !isUnwantedShortItem(v, anchor) &&
                            !isLongCompilation(v, anchor)
                    }
                if (fresh.isEmpty()) emptyList()
                else rankSuggestions(currentVideo, anchor, fresh, fresh)
            }
            if (rankedAdditions.isEmpty() || current?.id != currentVideo.id) return@launch
            val curDetails = details ?: return@launch
            val existingIds = curDetails.related.mapTo(HashSet()) { it.id }.apply { add(currentVideo.id) }
            val unique = rankedAdditions.filter { it.id !in existingIds }
            if (unique.isNotEmpty()) {
                // Append cleanly at the end so visible items NEVER jump while user is scrolling
                details = curDetails.copy(related = curDetails.related + unique)
                unique.forEach(::rememberKnown)
                val seenMix = radioMixItems.mapTo(HashSet()) { it.id }
                radioMixItems = (radioMixItems + unique.filter { seenMix.add(it.id) }).takeLast(250)
                maybePreloadNext()
            }
        }
    }

    private fun buildSmartRelatedQuery(
        anchor: VideoItem,
        current: VideoItem,
        existingRelated: List<VideoItem>,
        round: Int,
    ): String {
        val cleanTitle = anchor.title
            .replace(Regex("\\(.*?\\)|\\[.*?\\]"), " ")
            .replace(Regex("[|\\-–—/•]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        val titleWords = cleanTitle
            .split(" ")
            .filter { it.length >= 2 && it.lowercase(Locale.ROOT) !in STOP_WORDS }

        // Discover recurring artist/genre tokens from the current related list (works for regional artists too)
        val freq = HashMap<String, Int>()
        existingRelated.take(12).forEach { v ->
            tokenize(v.title).forEach { tok -> freq[tok] = (freq[tok] ?: 0) + 1 }
        }
        val topCommonTokens = freq.entries
            .filter { it.value >= 2 && it.key.length >= 3 }
            .sortedByDescending { it.value }
            .map { it.key }
            .take(4)

        val anchorVibes = extractVibeTags(tokenize("${anchor.title} ${anchor.channel}")).toList()
        val vibeSuffix = anchorVibes.take(2).joinToString(" ")
        val coreTitle = titleWords.take(4).joinToString(" ")
        val tailTitle = titleWords.drop(2).take(4).joinToString(" ")
        val relatedSample = existingRelated.getOrNull((round * 3) % existingRelated.size.coerceAtLeast(1))

        return when (round % 5) {
            0 -> listOf(topCommonTokens.take(3).joinToString(" "), vibeSuffix).filter { it.isNotBlank() }.joinToString(" ")
                .ifBlank { "$coreTitle song" }
            1 -> listOf(coreTitle, vibeSuffix).filter { it.isNotBlank() }.joinToString(" ")
            2 -> listOf(relatedSample?.channel?.take(24).orEmpty(), topCommonTokens.take(2).joinToString(" "), vibeSuffix)
                .filter { it.isNotBlank() }.joinToString(" ")
            3 -> listOf(tailTitle.ifBlank { coreTitle }, anchor.channel.take(22)).filter { it.isNotBlank() }.joinToString(" ")
            else -> listOf(
                relatedSample?.title?.replace(Regex("\\(.*?\\)|\\[.*?\\]|\\|.*"), " ")?.trim()?.take(28).orEmpty(),
                vibeSuffix,
            ).filter { it.isNotBlank() }.joinToString(" ")
        }.trim().ifBlank { current.title.take(36) }
    }

    private fun fetchYouTubeRadioMix(videoId: String): List<VideoItem> {
        val mixUrl = "https://www.youtube.com/watch?v=$videoId&list=RD$videoId"
        return runCatching {
            val service = ServiceList.YouTube
            val playlist = PlaylistInfo.getInfo(service, mixUrl)
            playlist.relatedItems
                .filterIsInstance<StreamInfoItem>()
                .filter { it.streamType == StreamType.VIDEO_STREAM }
                .mapNotNull { item ->
                    val cid = runCatching { service.streamLHFactory.getId(item.url) }.getOrNull()
                    if (cid.isNullOrBlank()) return@mapNotNull null
                    VideoItem(
                        id = cid,
                        title = item.name.orEmpty(),
                        channel = item.uploaderName.orEmpty(),
                        channelUrl = item.uploaderUrl,
                        thumbnail = item.thumbnails.maxByOrNull { it.width }?.url
                            ?: "https://i.ytimg.com/vi/$cid/hqdefault.jpg",
                        avatar = null,
                        durationSec = item.duration.coerceAtLeast(0L),
                        views = item.viewCount,
                        uploaded = null,
                    )
                }
        }.getOrDefault(emptyList())
    }

    private fun rankSuggestions(
        currentVideo: VideoItem,
        seed: VideoItem,
        rawRelated: List<VideoItem>,
        mixItems: List<VideoItem>,
    ): List<VideoItem> {
        val mixIds = mixItems.mapTo(HashSet()) { it.id }
        val mixRankMap = HashMap<String, Int>()
        mixItems.forEachIndexed { idx, v -> mixRankMap.putIfAbsent(v.id, idx) }
        val rawRankMap = HashMap<String, Int>()
        rawRelated.forEachIndexed { idx, v -> rawRankMap.putIfAbsent(v.id, idx) }

        val merged = LinkedHashMap<String, VideoItem>()
        rawRelated.forEach { v ->
            if (v.id != currentVideo.id) merged.putIfAbsent(v.id, v)
        }
        mixItems.forEach { v ->
            if (v.id != currentVideo.id) merged.putIfAbsent(v.id, v)
        }

        val anchorTokens = tokenize("${seed.title} ${seed.channel}")
        val anchorVibes = extractVibeTags(anchorTokens)
        val currentTokens = tokenize("${currentVideo.title} ${currentVideo.channel}")
        val currentVibes = extractVibeTags(currentTokens)
        val anchorIsMusic = isMusicLikeVideo(seed, anchorTokens, anchorVibes)
        val anchorChannelLower = seed.channel.trim().lowercase(Locale.ROOT)

        val primaryPool = merged.values.filter { v ->
            !isUnwantedShortItem(v, seed) &&
                (currentVideo.isLive || !v.isLive) &&
                !AutoPlaySettings.isRecentlyPlayed(v.id) &&
                !isLongCompilation(v, seed)
        }

        val candidates = primaryPool.ifEmpty {
            merged.values.filter { v ->
                !isUnwantedShortItem(v, seed) &&
                    (currentVideo.isLive || !v.isLive) &&
                    !AutoPlaySettings.isRecentlyPlayed(v.id)
            }
        }

        val scored = candidates.sortedByDescending { v ->
            var score = 0
            val fromMix = v.id in mixIds
            if (fromMix) {
                val r = mixRankMap[v.id] ?: 20
                score += 44 - (r.coerceAtMost(20) * 2)
            } else {
                val r = rawRankMap[v.id] ?: 20
                score += 36 - r.coerceAtMost(24)
            }

            val vTokens = tokenize("${v.title} ${v.channel}")
            val vVibes = extractVibeTags(vTokens)

            score += vVibes.count { it in anchorVibes } * 22
            score += vVibes.count { it in currentVibes } * 10
            score += (vTokens.count { it in anchorTokens }.coerceAtMost(6)) * 9
            score += (vTokens.count { it in currentTokens }.coerceAtMost(5)) * 5

            if (anchorIsMusic) {
                if (vTokens.any { it in NON_MUSIC_NOISE_WORDS }) score -= 50
                if (vTokens.any { it in MUSIC_SIGNAL_WORDS } || vVibes.isNotEmpty()) score += 10
            }

            val dur = v.durationSec
            if (dur > 0L && seed.durationSec in 60L..660L) {
                when {
                    dur in 90L..600L -> score += 26
                    dur in 601L..900L -> score -= 12
                    dur > 900L -> score -= 80
                }
            } else if (dur > 0L && seed.durationSec > 1200L) {
                if (dur >= 600L) score += 14
            }

            if (anchorChannelLower.isNotBlank() && v.channel.trim().lowercase(Locale.ROOT) == anchorChannelLower) {
                score += 10
            }

            score
        }

        return scored.ifEmpty { rawRelated.filter { it.id != currentVideo.id && !AutoPlaySettings.isRecentlyPlayed(it.id) } }
    }

    private fun isLongCompilation(candidate: VideoItem, anchor: VideoItem): Boolean {
        val anchorIsSingle = anchor.durationSec in 1L..660L
        if (!anchorIsSingle) return false
        if (candidate.durationSec > 720L) return true
        val lower = candidate.title.lowercase(Locale.ROOT)
        return COMPILATION_KEYWORDS.any { lower.contains(it) } && (candidate.durationSec == 0L || candidate.durationSec > 540L)
    }

    private fun isUnwantedShortItem(candidate: VideoItem, anchor: VideoItem): Boolean {
        val lower = candidate.title.lowercase(Locale.ROOT)
        if (lower.contains("#shorts") || lower.contains("#short")) return true
        if (anchor.durationSec > 75L && candidate.durationSec in 1L..65L) return true
        return false
    }

    private fun isMusicLikeVideo(video: VideoItem, tokens: Set<String>, vibes: Set<String>): Boolean {
        if (vibes.any { it in MUSIC_VIBE_TAGS }) return true
        val ch = video.channel.lowercase(Locale.ROOT)
        return video.durationSec in 90L..600L && (
            tokens.any { it in MUSIC_SIGNAL_WORDS } ||
                ch.contains("music") || ch.contains("records") || ch.contains("t-series") ||
                ch.contains("saregama") || ch.contains("tips") || ch.contains("vevo") ||
                ch.contains("zee") || ch.contains("sony") || ch.contains("shemaroo") ||
                ch.contains("gaane") || ch.contains("films") || ch.contains("lofi") || ch.contains("editz")
            )
    }

    private fun tokenize(text: String): Set<String> =
        text.lowercase(Locale.ROOT)
            .split(Regex("[^\\p{L}\\p{Nd}]+"))
            .filter { it.length >= 2 && it !in STOP_WORDS }
            .toSet()

    private fun extractVibeTags(tokens: Set<String>): Set<String> =
        tokens.filterTo(HashSet()) { it in KNOWN_VIBE_TAGS }

    private fun mediaItemFor(item: VideoItem, autoQueued: Boolean = false): MediaItem {
        val localUri = item.localUri
        val extras = Bundle().apply {
            if (localUri != null) putString("local_uri", localUri)
            if (autoQueued) putBoolean("auto_queued", true)
        }
        val metadata = MediaMetadata.Builder()
            .setTitle(item.title)
            .setArtist(item.channel)
            .setArtworkUri(item.thumbnail?.toUri())
            .apply {
                if (!extras.isEmpty) {
                    setExtras(extras)
                }
            }
            .build()
        return MediaItem.Builder()
            .setMediaId(item.id)
            .setMediaMetadata(metadata)
            .apply {
                if (localUri != null) {
                    setRequestMetadata(
                        MediaItem.RequestMetadata.Builder().setMediaUri(localUri.toUri()).build(),
                    )
                }
            }
            .build()
    }

    private fun startPlayback(item: VideoItem, autoQueued: Boolean = false) {
        val player = controller ?: run { pendingStart = item to autoQueued; return }
        runCatching {
            replaceCurrent(player, item, positionMs = 0L, autoQueued = autoQueued)
            player.seekTo(0L)
            player.play()
            if (selectedSubtitleLanguage != null) setSubtitleLanguage(selectedSubtitleLanguage)
            refreshTracks()
        }.onFailure {
            Log.w(TAG, "startPlayback error for ${item.id}", it)
            error = "Couldn't start playback."
            isBuffering = false
        }
    }

    private fun replaceCurrent(player: MediaController, item: VideoItem, positionMs: Long, autoQueued: Boolean = false) {
        swapping = true
        try {
            if (!AutoPlaySettings.userLoopEnabled && player.repeatMode == Player.REPEAT_MODE_ONE) {
                player.repeatMode = Player.REPEAT_MODE_OFF
            }
            player.setMediaItem(mediaItemFor(item, autoQueued = autoQueued), positionMs)
            player.prepare()
        } finally {
            swapping = false
        }
    }

    fun playNext(item: VideoItem) {
        val player = controller ?: return
        rememberKnown(item)
        if (current == null || player.mediaItemCount == 0) { open(item, expand = false); return }
        removeAutoQueuedItems(player)
        runCatching {
            player.addMediaItem(player.currentMediaItemIndex + 1, mediaItemFor(item))
        }
        actionMessage = "Playing next"
        continueIfEnded(player)
        maybePreloadNext()
    }

    private fun continueIfEnded(player: MediaController) {
        if (player.playbackState == Player.STATE_ENDED && player.currentMediaItemIndex + 1 < player.mediaItemCount) {
            runCatching {
                player.seekTo(player.currentMediaItemIndex + 1, 0L)
                player.play()
            }
        }
    }

    fun addToQueue(item: VideoItem) {
        val player = controller ?: return
        rememberKnown(item)
        if (current == null || player.mediaItemCount == 0) { open(item, expand = false); return }
        removeAutoQueuedItems(player)
        runCatching { player.addMediaItem(mediaItemFor(item)) }
        actionMessage = "Added to queue"
        continueIfEnded(player)
        maybePreloadNext()
    }

    fun playFromQueue(index: Int) {
        val player = controller ?: return
        val target = player.currentMediaItemIndex + 1 + index
        if (target in 0 until player.mediaItemCount) {
            runCatching {
                player.seekTo(target, 0L)
                player.play()
            }
        }
    }

    fun removeFromQueue(index: Int) {
        val player = controller ?: return
        val target = player.currentMediaItemIndex + 1 + index
        if (target in 0 until player.mediaItemCount) {
            runCatching { player.removeMediaItem(target) }
        }
    }

    fun clearQueue() {
        val player = controller ?: return
        val from = player.currentMediaItemIndex + 1
        if (from in 0 until player.mediaItemCount) {
            runCatching { player.removeMediaItems(from, player.mediaItemCount) }
        }
    }

    private fun rebuildQueue() {
        val player = controller ?: return
        val from = player.currentMediaItemIndex + 1
        if (from >= player.mediaItemCount) {
            queue = emptyList()
            maybePreloadNext()
            return
        }
        queue = runCatching {
            (from until player.mediaItemCount)
                .map { i -> player.getMediaItemAt(i) }
                .filter { it.mediaMetadata.extras?.getBoolean("auto_queued", false) != true }
                .map { itemFor(it) }
        }.getOrDefault(emptyList())
        maybePreloadNext()
    }

    private fun itemFor(media: MediaItem): VideoItem = known[media.mediaId] ?: VideoItem(
        id = media.mediaId,
        title = media.mediaMetadata.title?.toString().orEmpty(),
        channel = media.mediaMetadata.artist?.toString().orEmpty(),
        channelUrl = null,
        thumbnail = media.mediaMetadata.artworkUri?.toString(),
        avatar = null,
        durationSec = 0,
        views = -1,
        uploaded = null,
    ).also(::rememberKnown)

    private fun nextCandidate(): VideoItem? {
        val curr = current ?: return null
        val currId = curr.id
        val anchor = seedVideo ?: curr
        if (queue.isNotEmpty()) return queue.firstOrNull { it.id != currId }
        if (!autoPlayEnabled) return null
        return details?.related.orEmpty()
            .firstOrNull {
                it.id != currId &&
                    !it.isLive &&
                    !AutoPlaySettings.isRecentlyPlayed(it.id) &&
                    !isLongCompilation(it, anchor)
            }
    }

    private fun maybePreloadNext() {
        val aheadMs = (bufferedMs - positionMs).coerceAtLeast(0L)
        if (!isPlaying || isBuffering || aheadMs < 10_000L) return
        val candidate = nextCandidate() ?: return
        if (candidate.localUri != null || candidate.id == preloadedNextId) return
        preloadedNextId = candidate.id
        StreamCache.prefetch(candidate.id)
    }

    private fun autoPlayNext() {
        if (autoAdvancing) return
        val curr = current ?: return
        val currId = curr.id
        val anchor = seedVideo ?: curr
        val existingList = details?.related.orEmpty()

        val immediateNext = existingList
            .firstOrNull {
                it.id != currId &&
                    !it.isLive &&
                    !AutoPlaySettings.isRecentlyPlayed(it.id) &&
                    !isLongCompilation(it, anchor)
            }
            ?: radioMixItems.firstOrNull {
                it.id != currId &&
                    !it.isLive &&
                    !AutoPlaySettings.isRecentlyPlayed(it.id) &&
                    !isLongCompilation(it, anchor)
            }

        if (immediateNext != null) {
            actionMessage = "Up next: ${immediateNext.title}"
            openInternal(immediateNext, expand = expanded, autoQueued = true)
            return
        }

        autoAdvancing = true
        isBuffering = true
        safeScope.launch {
            try {
                val resolvedNext = withContext(Dispatchers.IO) {
                    val fromDetails = runCatching { YouTube.details(currId).related }.getOrDefault(emptyList())
                    val mixHits = fetchYouTubeRadioMix(currId).ifEmpty { fetchYouTubeRadioMix(anchor.id) }
                    val ranked = rankSuggestions(curr, anchor, fromDetails, mixHits)
                    val picked = ranked.firstOrNull {
                        it.id != currId &&
                            !it.isLive &&
                            !AutoPlaySettings.isRecentlyPlayed(it.id) &&
                            !isLongCompilation(it, anchor)
                    }
                    if (picked != null) return@withContext picked

                    val query = buildSmartRelatedQuery(anchor, curr, existingList, searchPageRound++)
                    if (query.isNotBlank()) {
                        val searchHits = runCatching { YouTube.searchPage(query, null).videos }.getOrDefault(emptyList())
                        searchHits.firstOrNull {
                            it.id != currId &&
                                !it.isLive &&
                                !isUnwantedShortItem(it, anchor) &&
                                !isLongCompilation(it, anchor) &&
                                !AutoPlaySettings.isRecentlyPlayed(it.id)
                        }
                    } else null
                }

                if (resolvedNext != null && current?.id == currId) {
                    actionMessage = "Up next: ${resolvedNext.title}"
                    openInternal(resolvedNext, expand = expanded, autoQueued = true)
                } else {
                    isBuffering = false
                }
            } finally {
                autoAdvancing = false
            }
        }
    }

    private var swapping = false

    private fun onPlayerMovedTo(media: MediaItem) {
        val player = controller ?: return
        if (swapping || media.mediaId.isBlank()) return

        val isAutoQueued = media.mediaMetadata.extras?.getBoolean("auto_queued", false) == true
        runCatching {
            if (player.currentMediaItemIndex > 0) player.removeMediaItems(0, player.currentMediaItemIndex)
        }
        if (media.mediaId != current?.id) {
            val movedItem = itemFor(media)
            if (!isAutoQueued) {
                seedVideo = movedItem
                radioMixItems = emptyList()
                crawledIds.clear()
                fetchedMixForIds.clear()
                searchPageRound = 0
                emptyMoreRounds = 0
            }
            show(movedItem, startPlayback = false, autoQueued = isAutoQueued)
        }
    }

    val segments: List<SponsorBlock.Segment>
        get() = current?.id?.let { SponsorBlock.forUi[it] }.orEmpty()

    val askSegment: SponsorBlock.Segment?
        get() = if (!SponsorBlock.enabled) null else segments.firstOrNull {
            it.action == SponsorBlock.Action.Button && positionMs in it.startMs until it.endMs - 500
        }

    fun skipSegment(segment: SponsorBlock.Segment) = seekTo(segment.endMs)

    fun undoSkip(skip: SponsorBlock.Skip) {
        if (skip.videoId == current?.id) seekTo(skip.segment.startMs)
        SponsorBlock.lastSkip = null
    }

    fun refreshAccountState() {
        val item = current ?: return
        accountState = null
        inWatchLater = false
        if (!Account.signedIn) return
        safeScope.launch {
            runCatching { InnerTube.videoState(item.id) }
                .onSuccess { if (current?.id == item.id) { accountState = it; originalLike = it.like } }
                .onFailure { Log.w(TAG, "account state for ${item.id}", it) }
        }
    }

    val displayLikes: Long
        get() {
            val base = details?.likes ?: return -1
            val delta = current?.id?.let { likeDeltas[it] } ?: 0L
            return (base + delta).coerceAtLeast(0)
        }

    val displayDislikes: Long
        get() {
            val base = details?.dislikes ?: return -1
            if (base < 0) return -1
            val delta = current?.id?.let { dislikeDeltas[it] } ?: 0L
            return (base + delta).coerceAtLeast(0)
        }

    private fun likeWeight(status: LikeStatus): Long = when (status) {
        LikeStatus.Like -> 1L
        LikeStatus.Dislike -> -1L
        LikeStatus.None -> 0L
    }

    private fun dislikeWeight(status: LikeStatus): Long = if (status == LikeStatus.Dislike) 1L else 0L

    fun setLike(target: LikeStatus) {
        val id = current?.id ?: return
        val before = currentLike
        val next = if (before == target) LikeStatus.None else target
        val wDiff: Long = likeWeight(next) - likeWeight(before)
        val dDiff: Long = dislikeWeight(next) - dislikeWeight(before)
        likeOverrides = likeOverrides + (id to next)
        likeDeltas = likeDeltas + (id to ((likeDeltas[id] ?: 0L) + wDiff))
        dislikeDeltas = dislikeDeltas + (id to ((dislikeDeltas[id] ?: 0L) + dDiff))
        actionMessage = when (next) {
            LikeStatus.Like -> "Liked"
            LikeStatus.Dislike -> "Not for me"
            LikeStatus.None -> "Rating removed"
        }

        if (!Account.signedIn) return
        val previousAccount = accountState
        accountState = previousAccount?.copy(like = next)
        safeScope.launch {
            runCatching { InnerTube.setLike(id, next) }
                .onFailure {
                    if (current?.id == id) {
                        likeOverrides = likeOverrides + (id to before)
                        likeDeltas = likeDeltas + (id to ((likeDeltas[id] ?: 0L) - wDiff))
                        dislikeDeltas = dislikeDeltas + (id to ((dislikeDeltas[id] ?: 0L) - dDiff))
                        accountState = previousAccount
                        actionMessage = "Couldn't update your like."
                    }
                }
        }
    }

    fun toggleLike() = setLike(LikeStatus.Like)

    fun toggleDislike() = setLike(LikeStatus.Dislike)

    fun toggleSubscribe() {
        val before = accountState ?: return
        val channelId = before.channelId
            ?: details?.item?.channelUrl?.substringAfter("/channel/", "")?.takeIf { it.startsWith("UC") }
            ?: return
        val subscribe = before.subscribed != true
        accountState = before.copy(subscribed = subscribe, channelId = channelId)
        safeScope.launch {
            runCatching { InnerTube.setSubscribed(channelId, subscribe) }
                .onFailure { accountState = before; actionMessage = "Couldn't update your subscription." }
        }
    }

    fun toggleWatchLater() {
        val id = current?.id ?: return
        val add = !inWatchLater
        inWatchLater = add
        safeScope.launch {
            runCatching { InnerTube.setInWatchLater(id, add) }
                .onSuccess { actionMessage = if (add) "Saved to Watch later" else "Removed from Watch later" }
                .onFailure { inWatchLater = !add; actionMessage = "Couldn't update Watch later."; Log.w(TAG, "watch later $id", it) }
        }
    }

    fun saveToWatchLater(video: VideoItem) {
        safeScope.launch {
            runCatching { InnerTube.setInWatchLater(video.id, true) }
                .onSuccess {
                    if (current?.id == video.id) inWatchLater = true
                    actionMessage = "Saved to Watch later"
                }
                .onFailure { actionMessage = "Couldn't save to Watch later."; Log.w(TAG, "watch later ${video.id}", it) }
        }
    }

    fun setQuality(height: Int?, preferHdr: Boolean = QualityPreference.hdr) {
        QualityPreference.set(height, preferHdr)
        val player = controller ?: return
        val item = details?.item ?: current ?: return

        if (item.isLive) {
            details = details?.copy(quality = height?.let { "${it}p" } ?: "Live")
            return
        }

        val position = player.currentPosition
        val playWhenReady = player.playWhenReady
        replaceCurrent(player, item, position, autoQueued = seedVideo?.id != item.id)
        player.playWhenReady = playWhenReady
        val info = StreamCache.get(item.id) ?: return
        val picked = StreamSelection.pick(info)
        val pickedFps = picked.playedFps?.takeIf { it > 30 }
        playingFps = pickedFps
        val fpsTag = pickedFps?.toString().orEmpty()
        details = details?.copy(
            quality = picked.playedHeight?.let { "${it}p${fpsTag}${if (picked.hdr) " HDR" else ""}" },
        )
    }

    fun refreshTracks() {
        val id = current?.id ?: return
        val cached = StreamCache.get(id)
        if (cached != null) {
            syncAudioPreference(cached)
            audioOptions = StreamSelection.audioOptions(cached)
            if (selectedSubtitleLanguage != null) setSubtitleLanguage(selectedSubtitleLanguage)
            return
        }
        safeScope.launch {
            val info = withContext(Dispatchers.IO) {
                runCatching { StreamCache.getOrLoad(id) }.getOrNull()
            } ?: return@launch
            if (current?.id != id) return@launch
            syncAudioPreference(info)
            audioOptions = StreamSelection.audioOptions(info)
            if (selectedSubtitleLanguage != null) setSubtitleLanguage(selectedSubtitleLanguage)
        }
    }

    private fun syncAudioPreference(info: org.schabi.newpipe.extractor.stream.StreamInfo) {
        val wanted = AudioTrackPreference.key ?: return
        val offered = StreamSelection.audioTracks(info)
        if (offered.none { it.key == wanted || wanted.startsWith(it.key) }) AudioTrackPreference.reset()
    }

    fun setAudioTrack(option: AudioTrackOption?) {
        AudioTrackPreference.set(if (option == null || option.isOriginal) null else option.key, option?.label ?: "Original")
        val player = controller ?: return
        val item = details?.item ?: current ?: return
        val position = player.currentPosition
        val playWhenReady = player.playWhenReady
        replaceCurrent(player, item, position, autoQueued = seedVideo?.id != item.id)
        player.playWhenReady = playWhenReady
        actionMessage = "Audio: ${option?.label ?: "Original"}"
    }

    var selectedSubtitleLanguage by mutableStateOf<String?>(null)
        private set

    private var activeCues by mutableStateOf<List<ParsedCue>>(emptyList())
    private var subtitleFetchJob: Job? = null

    fun setSubtitleLanguage(code: String?, trackUrl: String? = null) {
        selectedSubtitleLanguage = code
        subtitleFetchJob?.cancel()
        val p = controller
        try {
            if (code == null) {
                p?.trackSelectionParameters = p?.trackSelectionParameters
                    ?.buildUpon()
                    ?.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    ?.build() ?: return
                activeCues = emptyList()
                captionText = null
                actionMessage = "Captions off"
                return
            } else {
                p?.trackSelectionParameters = p?.trackSelectionParameters
                    ?.buildUpon()
                    ?.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                    ?.setPreferredTextLanguage(code)
                    ?.build() ?: return
                actionMessage = "Captions on"
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error setting subtitle language", e)
        }

        val videoId = current?.id ?: return
        val url = trackUrl ?: run {
            val info = StreamCache.get(videoId)
            info?.subtitles?.firstOrNull { it.languageTag == code }?.content
                ?: CaptionTracks.get(videoId)?.firstOrNull { it.languageTag == code }?.url
        }

        if (url != null) {
            subtitleFetchJob = safeScope.launch(Dispatchers.IO) {
                val cues = SubtitleParser.fetchAndParse(url)
                withContext(Dispatchers.Main) {
                    activeCues = cues
                    val pos = controller?.currentPosition ?: 0L
                    captionText = cues.firstOrNull { pos in it.startMs..it.endMs }?.text
                }
            }
        }
    }

    fun setCaptions(on: Boolean) {
        if (!on) {
            setSubtitleLanguage(null)
        } else {
            val videoId = current?.id
            val info = videoId?.let { StreamCache.get(it) }
            val firstCode = info?.subtitles?.firstOrNull { it.isUrl && it.content.isNotBlank() }?.languageTag
                ?: CaptionTracks.get(videoId.orEmpty())?.firstOrNull()?.languageTag
                ?: "en"
            setSubtitleLanguage(firstCode)
        }
    }

    fun retry() = current?.let { item -> StreamCache.invalidate(item.id); current = null; open(item) }

    fun togglePlay() {
        val player = controller ?: return
        if (player.isPlaying) player.pause() else {
            if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            player.play()
        }
    }

    fun seekBy(deltaMs: Long): Long {
        val player = controller ?: return 0L
        val from = player.currentPosition
        seekTo(from + deltaMs)
        return positionMs - from
    }

    fun seekTo(ms: Long) {
        val player = controller ?: return
        val max = player.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
        val target = ms.coerceIn(0L, max)
        positionMs = target
        runCatching { player.seekTo(target) }
    }

    fun beginScrubDragging() {
        if (scrubDragging) return
        val player = controller
        resumePlayAfterScrub = player?.isPlaying == true
        if (resumePlayAfterScrub) player?.pause()
        scrubDragging = true
    }

    fun endScrubDragging(seekMs: Long? = null) {
        if (!scrubDragging) return
        val player = controller
        val resume = resumePlayAfterScrub
        resumePlayAfterScrub = false
        scrubDragging = false
        scrubPreviewMs = null
        if (seekMs != null) seekTo(seekMs)
        if (resume) player?.play()
    }

    fun beginHoldSpeed(): Boolean {
        val player = controller ?: return false
        if (scrubDragging || speedBeforeHold != null) return false
        if (!player.isPlaying) return false
        speedBeforeHold = player.playbackParameters.speed
        holdSpeedActive = true
        previewSpeed(2f)
        return true
    }

    fun endHoldSpeed() {
        val restore = speedBeforeHold ?: return
        speedBeforeHold = null
        holdSpeedActive = false
        previewSpeed(restore)
    }

    fun previewSpeed(value: Float) {
        val player = controller ?: return
        val s = PlaybackSpeed.snap(value)
        if (player.playbackParameters.speed != s) player.setPlaybackSpeed(s)
        speed = s
    }

    fun commitSpeed(value: Float) {
        previewSpeed(value)
        val s = PlaybackSpeed.snap(value)
        if (!PlaybackSpeed.remember) return
        if (PlaybackSpeed.isNormal(s) && !PlaybackSpeed.isNormal(PlaybackSpeed.saved)) PlaybackSpeed.setRemember(false, 1f)
        else PlaybackSpeed.save(s)
    }

    fun toggleRememberSpeed() = PlaybackSpeed.setRemember(!PlaybackSpeed.remember, speed)

    fun setAudioOnly(on: Boolean) {
        AudioOnly.set(on)
        applyVideoTrack()
    }

    fun setBackground(background: Boolean) {
        if (wantBackground == background) return
        wantBackground = background
        applyVideoTrack()
    }

    private var wantBackground = false

    private fun applyVideoTrack() {
        runCatching {
            val off = AudioOnly.enabled || wantBackground
            val player = controller ?: return
            if (player.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_VIDEO) == off) return
            Log.i(TAG, if (off) "video off (${if (AudioOnly.enabled) "audio only" else "background"})" else "video on")
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, off)
                .build()
        }
    }

    fun close() {
        loadJob?.cancel()
        radioMixJob?.cancel()
        loadMoreRelatedJob?.cancel()
        relatedLoadingMore = false
        relatedHasMore = false
        preloadedNextId = null
        autoAdvancing = false
        seedVideo = null
        rawRelatedCache = emptyList()
        radioMixItems = emptyList()
        crawledIds.clear()
        fetchedMixForIds.clear()
        searchPageRound = 0
        emptyMoreRounds = 0
        runCatching { controller?.run { stop(); clearMediaItems() } }
        queue = emptyList()
        musicQueue = emptyList()
        expanded = false
        fullscreen = false
        portraitFullscreen = false
        sheet = null
        current = null
        details = null
        error = null
        loading = false
    }

    internal fun onConnected() {
        syncFromPlayer()
        applyVideoTrack()
        controller?.videoSize?.let(::takeVideoSize)
        pendingStart?.let { (item, auto) ->
            pendingStart = null
            startPlayback(item, autoQueued = auto)
            return
        }
        val player = controller ?: return
        rebuildQueue()
        val playing = player.currentMediaItem ?: return
        if (current != null || playing.mediaId.isBlank()) return
        val meta = playing.mediaMetadata
        val item = VideoItem(
            id = playing.mediaId,
            title = meta.title?.toString().orEmpty(),
            channel = meta.artist?.toString().orEmpty(),
            channelUrl = null,
            thumbnail = meta.artworkUri?.toString(),
            avatar = null,
            durationSec = player.duration.takeIf { it > 0 }?.div(1000) ?: 0L,
            views = -1,
            uploaded = null,
        )
        current = item
        if (seedVideo == null) seedVideo = item
        WatchHistoryStore.record(item)
        loadJob = safeScope.launch {
            runCatching { YouTube.details(item.id) }.onSuccess { d ->
                if (seedVideo?.id == d.item.id) seedVideo = d.item
                crawledIds.add(d.item.id)
                rawRelatedCache = d.related
                val ranked = withContext(Dispatchers.Default) {
                    rankSuggestions(d.item, seedVideo ?: d.item, d.related, radioMixItems)
                }
                details = d.copy(related = ranked)
                relatedHasMore = !d.item.isLive
                current = d.item
                WatchHistoryStore.record(d.item)
                refreshTracks()
                maybePreloadNext()
                if (!d.item.isLive) launchRadioMixSync(d.item)
            }
        }
    }

    internal fun syncFromPlayer() {
        val player = controller ?: return
        isPlaying = player.isPlaying

        if ((isPlaying || player.playbackState == Player.STATE_READY) && player.playerError == null) {
            error = null
        }

        isBuffering = player.playbackState == Player.STATE_BUFFERING ||
            StreamRecovery.recovering == current?.id ||
            autoAdvancing
        positionMs = player.currentPosition.coerceAtLeast(0L)
        bufferedMs = player.bufferedPosition.coerceAtLeast(0L)
        durationMs = player.duration.takeIf { it > 0 } ?: ((current?.durationSec ?: 0L) * 1000L)
        speed = player.playbackParameters.speed
        if (!AutoPlaySettings.userLoopEnabled && player.repeatMode == Player.REPEAT_MODE_ONE) {
            player.repeatMode = Player.REPEAT_MODE_OFF
        }
        loopEnabled = AutoPlaySettings.userLoopEnabled && player.repeatMode == Player.REPEAT_MODE_ONE
        maybePreloadNext()

        if (selectedSubtitleLanguage != null && activeCues.isNotEmpty()) {
            val pos = positionMs
            captionText = activeCues.firstOrNull { pos in it.startMs..it.endMs }?.text
        } else if (selectedSubtitleLanguage == null) {
            captionText = null
        }
    }

    internal val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            syncFromPlayer()
            if (events.contains(Player.EVENT_TIMELINE_CHANGED) || events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION)) rebuildQueue()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) {
                val p = controller ?: return
                if (AutoPlaySettings.userLoopEnabled) return
                if (p.repeatMode == Player.REPEAT_MODE_ONE) {
                    p.repeatMode = Player.REPEAT_MODE_OFF
                }
                if (p.currentMediaItemIndex + 1 < p.mediaItemCount) {
                    runCatching {
                        p.seekTo(p.currentMediaItemIndex + 1, 0L)
                        p.play()
                    }
                } else if (autoPlayEnabled) {
                    val endedId = current?.id ?: return
                    safeScope.launch {
                        delay(1_800L)
                        val ctrl = controller
                        if (current?.id == endedId &&
                            ctrl != null &&
                            ctrl.playbackState == Player.STATE_ENDED &&
                            !ctrl.isPlaying &&
                            ctrl.currentMediaItemIndex + 1 >= ctrl.mediaItemCount
                        ) {
                            autoPlayNext()
                        }
                    }
                }
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (mediaItem != null) onPlayerMovedTo(mediaItem)
            val lang = selectedSubtitleLanguage
            if (lang != null) {
                setSubtitleLanguage(lang)
            } else {
                captionText = null
                activeCues = emptyList()
            }
        }

        override fun onCues(cueGroup: androidx.media3.common.text.CueGroup) {
            val text = cueGroup.cues
                .mapNotNull { cue -> cue.text?.toString()?.takeIf { it.isNotBlank() } }
                .joinToString("\n")
            if (text.isNotBlank()) {
                captionText = text
            }
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) = takeVideoSize(videoSize)

        override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
            val vs = controller?.videoSize ?: return
            if (vs.width <= 0 || vs.height <= 0) return
            val w = (vs.width * vs.pixelWidthHeightRatio).roundToInt()
            describeFormat(w, vs.height)
        }

        override fun onRenderedFirstFrame() {
            Log.i("YTXTubeTime", "first frame +${android.os.SystemClock.elapsedRealtime() - openedAt}ms")
            firstFrameRendered = true
            error = null
        }

        override fun onPlayerError(e: PlaybackException) {
            val status = (e.cause as? androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException)?.responseCode
            Log.w(TAG, "playback error ${e.errorCodeName}${status?.let { " (HTTP $it)" } ?: ""} for ${current?.id}", e)

            val isRemote = current?.localUri == null
            val recoverable = isRemote && when (e.errorCode) {
                PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW,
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

            if (recoverable && (StreamRecovery.recovering == current?.id || StreamRecovery.failed?.first != current?.id)) {
                isBuffering = true
                return
            }

            error = when (e.errorCode) {
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> "Lost the connection. Check your network and try again."
                PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> "YouTube refused the stream. Try again."
                else -> "This video couldn't be played."
            }
        }
    }

    private fun takeVideoSize(videoSize: VideoSize) {
        if (videoSize.width <= 0 || videoSize.height <= 0) return
        videoAspect = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
        aspectFromFrames = true

        val w = (videoSize.width * videoSize.pixelWidthHeightRatio).roundToInt()
        describeFormat(w, videoSize.height)
    }

    private fun describeFormat(width: Int, height: Int) {
        val tier = qualityTier(width, height)
        if (decodedHeight != tier) {
            Log.i("YTXTubeTime", "now ${tier}p (${width}×${height}) at +${android.os.SystemClock.elapsedRealtime() - openedAt}ms")
        }
        decodedHeight = tier
        val formats = controller?.currentTracks?.groups.orEmpty()
            .filter { it.type == C.TRACK_TYPE_VIDEO }
            .flatMap { g -> (0 until g.length).map { g.getTrackFormat(it) } }
        val format = formats.firstOrNull { it.height == height }
        val resolvedFps = format?.frameRate?.takeIf { it > 30f }?.roundToInt()
            ?: details?.fpsByHeight?.get(tier)?.takeIf { it > 30 }
        playingFps = resolvedFps
        val fpsSuffix = resolvedFps?.toString().orEmpty()
        if (format == null) {
            playingFormat = "${tier}p${fpsSuffix}"
            return
        }
        run {
            val codec = when {
                format.codecs?.startsWith("avc") == true -> "H.264"
                format.codecs?.startsWith("vp9") == true || format.codecs?.startsWith("vp09") == true -> "VP9"
                format.codecs?.startsWith("av01") == true -> "AV1"
                else -> format.codecs ?: format.sampleMimeType ?: "?"
            }
            val auto = if (formats.size > 1) "Auto" else null
            val labelTier = qualityTier(format.width, format.height)
            val codecText = format.codecs?.lowercase(Locale.US).orEmpty()
            val hdr = format.colorInfo?.let {
                it.colorTransfer == C.COLOR_TRANSFER_ST2084 || it.colorTransfer == C.COLOR_TRANSFER_HLG ||
                    it.hdrStaticInfo != null
            } == true || codecText.contains("vp09.02") || codecText.contains("vp9.2") ||
                (codecText.startsWith("av01") &&
                    (codecText.split('.').getOrNull(3)?.take(2)?.toIntOrNull() ?: 0) >= 10)
            playingFormat = listOfNotNull(
                auto,
                "${labelTier}p${fpsSuffix}",
                if (hdr) "HDR" else null,
                codec,
                format.id?.substringAfterLast(":")?.let { "itag $it" },
            ).joinToString(" · ")
        }
    }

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

        val ARTIST_VIBE_TAGS = setOf(
            "kishore", "lata", "rafi", "asha", "mukesh", "udit", "alka", "kumar", "sanu",
            "sonu", "arijit", "shreya", "atif", "rahman", "jagjit", "nusrat", "rahat",
            "sidhu", "karan", "diljit", "badshah", "mangeshkar", "bhosle", "bappi", "rd", "burman",
            "raju", "rawal", "govind", "rana", "twinkle", "vaishnav",
        )

        val MUSIC_VIBE_TAGS = ARTIST_VIBE_TAGS + setOf(
            "old", "retro", "classic", "evergreen", "60s", "70s", "80s", "90s", "2000s",
            "bollywood", "hindi", "rajasthani", "marwadi", "marwari", "meena", "punjabi",
            "haryanvi", "bhojpuri", "gujarati", "marathi", "tamil", "telugu", "kannada",
            "malayalam", "bengali", "english", "lofi", "slowed", "reverb", "remix", "dj",
            "unplugged", "bhajan", "devotional", "aarti", "krishna", "shiv",
            "hanuman", "ghazal", "qawwali", "sufi", "sad", "romantic", "love", "party",
            "rap", "hiphop", "pop", "rock", "geet", "folk",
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

@Composable
fun rememberPlayerState(): PlayerState {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = remember { PlayerState(scope) }
    LaunchedEffect(context) {
        WatchHistoryStore.init(context)
    }
    DisposableEffect(context) {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener({
            runCatching { future.get() }.getOrNull()?.let { controller ->
                state.controller = controller
                controller.addListener(state.listener)
                state.onConnected()
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            state.controller?.removeListener(state.listener)
            MediaController.releaseFuture(future)
            state.controller = null
        }
    }

    LaunchedEffect(state.isPlaying) {
        while (isActive && state.isPlaying) {
            state.syncFromPlayer()
            delay(250)
        }
    }
    return state
}

enum class PlayerSheet { Quality, Comments, Queue, Settings, Speed, Audio, Subtitles }

private const val TAG = "YTXTube"
