package com.tensei.ytxtube

import android.content.Context
import android.content.Intent
import android.view.TextureView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Comment
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.source.preload.DefaultPreloadManager
import androidx.media3.exoplayer.source.preload.PreloadException
import androidx.media3.exoplayer.source.preload.PreloadManagerListener
import androidx.media3.exoplayer.source.preload.TargetPreloadStatusControl
import androidx.media3.exoplayer.upstream.DefaultAllocator
import coil.compose.AsyncImage
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.Stream
import org.schabi.newpipe.extractor.stream.StreamInfo
import kotlin.math.absoluteValue

@Stable
private class ShortsFeedState(
    private val scope: kotlinx.coroutines.CoroutineScope,
    private val seed: VideoItem? = null,
) {
    var videos by mutableStateOf(seed?.let { listOf(it) } ?: emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var refreshing by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    private var loaded = false
    private var batchCursor = 0
    private var innerTubeToken: String? = null
    private var lastSeedId: String? = seed?.id

    private val seen = HashSet<String>()

    private val curatedViralQueries = listOf(
        "viral shorts india trending",
        "bollywood song shorts official",
        "arijit singh shorts status",
        "punjabi song shorts official",
        "cricket viral shorts india",
        "stand up comedy shorts india",
        "rajasthani song shorts",
        "indian viral comedy shorts",
        "hindi romantic song shorts",
        "south movie scene shorts hindi",
    )

    private fun isSpamLowQuality(v: VideoItem): Boolean {
        val hashtags = v.title.count { it == '#' }
        val lower = v.title.lowercase()
        val hasSpamTags = "#viralshorts" in lower || "#viralvideo" in lower || "#youtubeshorts" in lower
        if (hashtags >= 4) return true
        if (hasSpamTags && v.views in 0..15_000L) return true
        if (v.views in 0..1_000L) return true
        return false
    }

    private fun isShortFormat(v: VideoItem): Boolean {
        if (v.isLive) return false
        if (isSpamLowQuality(v)) return false
        if (v.durationSec in 5..65) return true
        if (v.durationSec <= 0) {
            val t = v.title.lowercase()
            return t.contains("#short") || t.contains("shorts")
        }
        return false
    }

    private suspend fun fetchNativeFeShorts(exclude: Set<String>): List<VideoItem> {
        return withTimeoutOrNull(4_000L) {
            runCatching {
                val root = InnerTube.postAny("browse", JSONObject().put("browseId", "FEshorts"))
                val parsed = InnerTube.parseShorts(root)
                if (!parsed.next.isNullOrBlank()) {
                    innerTubeToken = parsed.next
                }
                parsed.videos
                    .filter { it.id !in exclude && !it.isLive && !isSpamLowQuality(it) }
                    .shuffled()
            }.getOrDefault(emptyList())
        }.orEmpty()
    }

    private suspend fun fetchReelSequenceShorts(seedId: String?, exclude: Set<String>): List<VideoItem> {
        val vid = seedId?.takeIf { it.length == 11 } ?: return emptyList()
        return withTimeoutOrNull(3_500L) {
            runCatching {
                val body = JSONObject().put("seedVideoId", vid)
                val root = InnerTube.postAny("reel/reel_watch_sequence", body)
                InnerTube.parseShorts(root).videos
                    .filter { it.id !in exclude && !it.isLive && !isSpamLowQuality(it) }
            }.getOrDefault(emptyList())
        }.orEmpty()
    }

    private suspend fun searchShortsForQuery(query: String, exclude: Set<String>): List<VideoItem> {
        val page = withTimeoutOrNull(3_800L) {
            runCatching { YouTube.searchPage(query, null) }.getOrNull()
        } ?: return emptyList()

        val strict = page.videos.filter { it.id !in exclude && isShortFormat(it) }
        val pool = if (strict.size >= 3) {
            strict
        } else {
            page.videos.filter { it.id !in exclude && !it.isLive && !isSpamLowQuality(it) && it.durationSec <= 70 }
        }
        return pool.sortedByDescending { it.views }.take(12).shuffled()
    }

    private suspend fun fetchPersonalizedOfficialShorts(ctx: Context?, exclude: Set<String>): List<VideoItem> {
        ctx?.let {
            runCatching { SearchHistory.init(it) }
            runCatching { UserTasteStore.ensureInit(it) }
        }

        val searches = runCatching { SearchHistory.queries }.getOrDefault(emptyList())
        val watched = runCatching { UserTasteStore.snapshot() }.getOrDefault(emptyList())

        val searchQuery = if (searches.isNotEmpty()) {
            val raw = searches[batchCursor % searches.size].trim()
            if (raw.contains("short", ignoreCase = true)) raw else "$raw shorts"
        } else null

        val tasteQuery = if (watched.isNotEmpty()) {
            val entry = watched[batchCursor % watched.size]
            val topic = entry.topic.ifBlank { entry.channel }.trim()
            if (topic.isNotBlank()) "$topic shorts" else null
        } else null

        val curated1 = curatedViralQueries[batchCursor % curatedViralQueries.size]
        val curated2 = curatedViralQueries[(batchCursor + 4) % curatedViralQueries.size]
        val tokenSnapshot = innerTubeToken
        val seedSnapshot = lastSeedId
        batchCursor++

        return coroutineScope {
            val nativeDef = async { fetchNativeFeShorts(exclude).take(16) }
            val innerTubeDef = async {
                withTimeoutOrNull(4_000L) {
                    runCatching {
                        val page = InnerTube.shorts(tokenSnapshot, exclude)
                        innerTubeToken = page.next
                        page.videos.filter { it.id !in exclude && !it.isLive && !isSpamLowQuality(it) }
                    }.getOrDefault(emptyList())
                }.orEmpty().take(16)
            }
            val reelSeqDef = async { fetchReelSequenceShorts(seedSnapshot, exclude).take(14) }
            val searchDef = async {
                if (!searchQuery.isNullOrBlank()) searchShortsForQuery(searchQuery, exclude).take(8) else emptyList()
            }
            val tasteDef = async {
                if (!tasteQuery.isNullOrBlank() && tasteQuery != searchQuery) {
                    searchShortsForQuery(tasteQuery, exclude).take(6)
                } else emptyList()
            }
            val curatedDef1 = async { searchShortsForQuery(curated1, exclude).take(8) }
            val curatedDef2 = async { searchShortsForQuery(curated2, exclude).take(8) }

            val fromNative = nativeDef.await()
            val fromInnerTube = innerTubeDef.await()
            val fromReelSeq = reelSeqDef.await()
            val fromSearch = searchDef.await()
            val fromTaste = tasteDef.await()
            val fromCurated1 = curatedDef1.await()
            val fromCurated2 = curatedDef2.await()

            val merged = ArrayList<VideoItem>()
            val batchIds = HashSet<String>()
            fun addUnique(v: VideoItem?) {
                if (v != null && v.id !in exclude && batchIds.add(v.id)) {
                    merged.add(v)
                }
            }

            val maxRows = 16
            for (i in 0 until maxRows) {
                addUnique(fromNative.getOrNull(i))
                addUnique(fromInnerTube.getOrNull(i))
                addUnique(fromReelSeq.getOrNull(i))
                addUnique(fromSearch.getOrNull(i))
                addUnique(fromTaste.getOrNull(i))
                addUnique(fromCurated1.getOrNull(i))
                addUnique(fromCurated2.getOrNull(i))
            }
            merged.firstOrNull()?.id?.let { lastSeedId = it }
            merged
        }
    }

    fun load(ctx: Context? = null) {
        if (loading || loaded) return
        loading = true
        error = null
        scope.launch {
            val items = fetchPersonalizedOfficialShorts(ctx, seen)
            val merged = merge(items)
            if (merged.isNotEmpty()) {
                videos = merged
                seen += merged.map { it.id }
                loaded = true
                error = null
            } else {
                error = "No Shorts available right now."
            }
            loading = false
        }
    }

    fun refresh(ctx: Context? = null) {
        if (refreshing || loading) return
        refreshing = true
        error = null
        innerTubeToken = null
        scope.launch {
            val fresh = fetchPersonalizedOfficialShorts(ctx, seen)
            val list = if (fresh.isNotEmpty()) fresh else fetchPersonalizedOfficialShorts(ctx, emptySet())
            if (list.isNotEmpty()) {
                videos = list
                seen += list.map { it.id }
                loaded = true
                error = null
            } else {
                error = "Couldn't load new Shorts. Check your connection."
            }
            refreshing = false
        }
    }

    private fun merge(page: List<VideoItem>): List<VideoItem> {
        val merged = LinkedHashMap<String, VideoItem>()
        seed?.let { merged[it.id] = it }
        page.forEach { merged.putIfAbsent(it.id, it) }
        return merged.values.toList()
    }

    fun loadMore(ctx: Context? = null) {
        if (loading) return
        loading = true
        scope.launch {
            val known = videos.mapTo(HashSet()) { it.id }
            val newItems = fetchPersonalizedOfficialShorts(ctx, known)
            if (newItems.isNotEmpty()) {
                videos = videos + newItems
                seen += newItems.map { it.id }
            }
            loading = false
        }
    }
}

@Composable
fun ShortsScreen(
    onBack: () -> Unit,
    onSignIn: () -> Unit,
    onSearch: () -> Unit,
    bottomInset: Dp = 0.dp,
    startItem: VideoItem? = null,
    active: Boolean = true,
    onOpenChannel: (String) -> Unit = {},
    onCommentsOpenChange: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val haptic = LocalHapticFeedback.current

    val view = androidx.compose.ui.platform.LocalView.current
    val dark = isDarkTheme()
    DisposableEffect(dark) {
        val activity = view.context as? androidx.activity.ComponentActivity
        val window = activity?.window ?: (view.context as? android.app.Activity)?.window
        val controller = window?.let { androidx.core.view.WindowCompat.getInsetsController(it, view) }
        controller?.isAppearanceLightStatusBars = false
        controller?.isAppearanceLightNavigationBars = false
        onDispose {
            controller?.isAppearanceLightStatusBars = !dark
            controller?.isAppearanceLightNavigationBars = !dark
            if (activity != null) {
                val barStyle = if (dark) {
                    androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    androidx.activity.SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                }
                runCatching {
                    activity.enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
                    controller?.isAppearanceLightStatusBars = !dark
                    controller?.isAppearanceLightNavigationBars = !dark
                }
            }
        }
    }
    val feed = remember(startItem?.id) { ShortsFeedState(scope, startItem) }
    LaunchedEffect(feed) { feed.load(context) }

    val pager = rememberPagerState(pageCount = { feed.videos.size })
    val page = if (feed.videos.isEmpty()) 0 else pager.currentPage.coerceIn(0, feed.videos.lastIndex)
    val current = feed.videos.getOrNull(page)

    LaunchedEffect(page, feed.videos.size) {
        if (feed.videos.isNotEmpty() && page >= feed.videos.lastIndex - 3) {
            feed.loadMore(context)
        }
    }

    val preload = remember { ShortsPreloader(context) }
    val exo = preload.player
    DisposableEffect(Unit) {
        onDispose {
            exo.release()
            preload.release()
        }
    }

    val pip = LocalPictureInPicture.current
    val inPip = pip?.active == true

    DisposableEffect(exo) {
        (context as? MainActivity)?.shortsPlayerHolder = exo
        onDispose {
            if ((context as? MainActivity)?.shortsPlayerHolder == exo) {
                (context as? MainActivity)?.shortsPlayerHolder = null
            }
            pip?.updateAutoPip(false)
        }
    }

    LaunchedEffect(Unit) {
        pip?.updateAutoPip(false)
    }

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, exo) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_PAUSE || event == androidx.lifecycle.Lifecycle.Event.ON_STOP) {
                exo.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    var resumeAfterOverlay by remember { mutableStateOf(false) }
    LaunchedEffect(active) {
        if (!active) {
            resumeAfterOverlay = exo.playWhenReady
            exo.pause()
        } else if (resumeAfterOverlay) {
            resumeAfterOverlay = false
            exo.playWhenReady = true
        }
    }

    var info by remember { mutableStateOf<StreamInfo?>(null) }
    var playError by remember { mutableStateOf<String?>(null) }
    var playing by remember { mutableStateOf(true) }
    var buffering by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var firstFrameRendered by remember { mutableStateOf(false) }
    var activeVideoSize by remember { mutableStateOf(VideoSize(0, 0)) }
    var muted by remember { mutableStateOf(false) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var liked by remember { mutableStateOf(false) }
    var disliked by remember { mutableStateOf(false) }
    var likeCount by remember { mutableLongStateOf(-1L) }
    var dislikes by remember { mutableLongStateOf(-1L) }
    var likeBump by remember { mutableIntStateOf(0) }
    var dislikeBump by remember { mutableIntStateOf(0) }
    var subscribed by remember { mutableStateOf(false) }
    var doubleTapHeartVisible by remember { mutableStateOf(false) }
    val comments = remember { CommentsState(scope) }
    var commentsOpen by remember { mutableStateOf(false) }
    LaunchedEffect(commentsOpen) { onCommentsOpenChange(commentsOpen) }
    var overlayWasPlaying by remember { mutableStateOf(false) }
    var scrubbing by remember { mutableStateOf(false) }
    var scrubPosition by remember { mutableLongStateOf(0L) }

    LaunchedEffect(doubleTapHeartVisible) {
        if (doubleTapHeartVisible) {
            delay(750L)
            doubleTapHeartVisible = false
        }
    }

    fun togglePlayback() {
        if (exo.playWhenReady && exo.playbackState == Player.STATE_READY) {
            exo.pause()
        } else {
            exo.playWhenReady = true
        }
    }

    fun triggerLike(item: VideoItem, forceLikeOnly: Boolean = false) {
        val beforeLiked = liked
        val beforeDisliked = disliked
        val next = if (forceLikeOnly) true else !beforeLiked
        if (forceLikeOnly && beforeLiked) {
            doubleTapHeartVisible = true
            return
        }
        liked = next
        if (next) disliked = false
        likeBump += (if (next) 1 else 0) - (if (beforeLiked) 1 else 0)
        if (beforeDisliked) dislikeBump -= 1
        if (forceLikeOnly) doubleTapHeartVisible = true
        if (Account.signedIn) {
            val target = if (next) LikeStatus.Like else LikeStatus.None
            scope.launch {
                runCatching { InnerTube.setLike(item.id, target) }
            }
        }
    }

    fun startSafeShortDownload(item: VideoItem) {
        Toast.makeText(context, "Starting Short download...", Toast.LENGTH_SHORT).show()
        scope.launch(Dispatchers.IO) {
            val loadedInfo = info ?: StreamCache.get(item.id) ?: runCatching {
                StreamCache.getOrLoad(item.id)
            }.getOrNull()
            val streamUrl = loadedInfo?.videoStreams
                ?.filter { it.isUrl && !it.content.isNullOrBlank() }
                ?.maxByOrNull { it.height }
                ?.content
                ?: loadedInfo?.videoOnlyStreams
                    ?.filter { it.isUrl && !it.content.isNullOrBlank() }
                    ?.maxByOrNull { it.height }
                    ?.content

            withContext(Dispatchers.Main) {
                if (streamUrl.isNullOrBlank()) {
                    Toast.makeText(context, "Download link unavailable for this Short.", Toast.LENGTH_SHORT).show()
                    return@withContext
                }
                runCatching {
                    val safeTitle = (loadedInfo?.name ?: item.title)
                        .replace(Regex("[^a-zA-Z0-9._ -]"), "")
                        .trim()
                        .ifBlank { "Short_${item.id}" }
                        .take(45)
                    val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as android.app.DownloadManager
                    val req = android.app.DownloadManager.Request(android.net.Uri.parse(streamUrl))
                        .setTitle(safeTitle)
                        .setDescription("Downloading Short")
                        .addRequestHeader("User-Agent", Net.USER_AGENT)
                        .setNotificationVisibility(android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                        .setDestinationInExternalPublicDir(
                            android.os.Environment.DIRECTORY_DOWNLOADS,
                            "$safeTitle.mp4"
                        )
                    dm.enqueue(req)
                    Toast.makeText(context, "Downloading to Downloads/$safeTitle.mp4", Toast.LENGTH_SHORT).show()
                }.onFailure {
                    Toast.makeText(context, "Couldn't start download.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun pauseForOverlay() {
        overlayWasPlaying = exo.playWhenReady
        if (overlayWasPlaying) exo.pause()
    }

    fun resumeAfterOverlayPanel() {
        if (overlayWasPlaying && active) exo.playWhenReady = true
        overlayWasPlaying = false
    }

    DisposableEffect(exo) {
        val listener = object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                playing = playWhenReady
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) playing = true
            }

            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) {
                    loading = false
                    playError = null
                }
            }

            override fun onRenderedFirstFrame() {
                firstFrameRendered = true
                loading = false
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    activeVideoSize = videoSize
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                loading = false
                playError = error.message ?: "Playback failed."
            }

            override fun onTracksChanged(tracks: Tracks) {
                if (tracks.groups.isNotEmpty()) {
                    preload.releaseAdoptedIfCurrent(exo.currentMediaItem?.mediaId)
                }
            }
        }
        exo.addListener(listener)
        onDispose { exo.removeListener(listener) }
    }
    LaunchedEffect(exo) {
        while (true) {
            position = exo.currentPosition.coerceAtLeast(0L)
            duration = exo.duration.takeIf { it > 0 } ?: 0L
            delay(250)
        }
    }

    val currentId = current?.id
    LaunchedEffect(currentId) {
        if (currentId == null) return@LaunchedEffect
        SessionWarmup.onPlaybackRequested()

        val preloadedSource = preload.take(currentId)
        val fastCached = StreamCache.get(currentId)
        firstFrameRendered = false
        activeVideoSize = VideoSize(0, 0)
        loading = preloadedSource == null && fastCached == null
        info = fastCached
        playError = null
        position = 0L
        duration = 0L
        liked = false
        disliked = false
        likeCount = fastCached?.likeCount ?: -1L
        dislikes = -1L
        likeBump = 0
        dislikeBump = 0
        subscribed = false
        doubleTapHeartVisible = false
        commentsOpen = false
        scrubbing = false

        if (preloadedSource != null) {
            exo.setMediaSource(preloadedSource)
            exo.prepare()
            exo.playWhenReady = active
        }

        val loaded = fastCached ?: withContext(Dispatchers.IO) {
            runCatching { StreamCache.getOrLoad(currentId) }.getOrNull()
        }
        if (current?.id != currentId) return@LaunchedEffect
        info = loaded
        if (loaded == null) {
            if (preloadedSource == null) {
                loading = false
                playError = "Couldn't load this Short."
            }
            return@LaunchedEffect
        }
        likeCount = loaded.likeCount

        if (preloadedSource == null) {
            val source = shortsSource(context, loaded, currentId)
            if (source == null) {
                loading = false
                playError = "This Short has no playable stream."
                return@LaunchedEffect
            }
            exo.setMediaSource(source)
            exo.prepare()
            exo.playWhenReady = active
        }

        launch(Dispatchers.IO) {
            delay(350L)
            if (current?.id != currentId) return@launch
            SeenShorts.markSeen(context, currentId)
            current?.let { runCatching { UserTasteStore.recordWatch(it) } }
            val count = fetchDislikeCount(currentId)
            if (current?.id == currentId) {
                withContext(Dispatchers.Main) { dislikes = count }
            }
            if (Account.signedIn) {
                runCatching { InnerTube.videoState(currentId) }.getOrNull()?.let { st ->
                    if (current?.id == currentId) {
                        withContext(Dispatchers.Main) {
                            liked = st.like == LikeStatus.Like
                            disliked = st.like == LikeStatus.Dislike
                            subscribed = st.subscribed == true
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(feed.videos, page) {
        val upcoming = feed.videos.drop(page + 1).take(4)
        val keep = upcoming.mapTo(HashSet()) { it.id }
        feed.videos.getOrNull(page)?.let { keep.add(it.id) }
        preload.setCurrentPlayingIndex(page)
        preload.keepOnly(keep)
        if (upcoming.isEmpty()) return@LaunchedEffect

        StreamCache.prefetchAll(upcoming.map { it.id })
        coroutineScope {
            upcoming.mapIndexed { index, item ->
                async(Dispatchers.IO) {
                    if (preload.has(item.id)) return@async
                    val loaded = StreamCache.get(item.id) ?: StreamCache.getSpeculative(item.id) ?: return@async
                    if (index == 0) {
                        val picked = StreamSelection.pickShorts(loaded)
                        Net.noteMediaHost((picked.video ?: picked.muxed)?.content)
                    }
                    val source = shortsSource(context, loaded, item.id) ?: return@async
                    withContext(Dispatchers.Main) {
                        preload.prepare(item.id, source, page + 1 + index)
                    }
                }
            }.awaitAll()
        }
    }

    LaunchedEffect(muted) { exo.volume = if (muted) 0f else 1f }

    fun requireSignIn(): Boolean {
        if (Account.signedIn) return true
        onSignIn()
        return false
    }

    fun share(item: VideoItem) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "https://www.youtube.com/shorts/${item.id}")
        }
        context.startActivity(Intent.createChooser(intent, "Share Short"))
    }

    val glassTint = glassOverlayFill(0.5f)
    val sharedBackdrop = rememberLayerBackdrop()

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (feed.videos.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (feed.loading) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp)
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            feed.error ?: "No Shorts right now.",
                            color = Color.White.copy(alpha = 0.8f),
                            fontSize = 14.sp,
                        )
                        Spacer(Modifier.height(16.dp))
                        PillButton("Retry", { feed.load(context) })
                    }
                }
            }
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .layerBackdrop(sharedBackdrop)
                    .graphicsLayer {
                        translationY = -pager.currentPageOffsetFraction * size.height
                    },
            ) {
                if (playError == null) {
                    PersistentShortsSurface(
                        player = exo,
                        video = activeVideoSize,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            VerticalPager(
                state = pager,
                modifier = Modifier.fillMaxSize(),
                beyondViewportPageCount = 1,
                pageSpacing = 0.dp,
            ) { index ->
                val item = feed.videos.getOrNull(index) ?: return@VerticalPager
                val isCurrentPage = index == page
                val pageOffset = ((pager.currentPage - index) + pager.currentPageOffsetFraction)
                    .absoluteValue.coerceIn(0f, 1f)
                val pageFocus = remember { FocusRequester() }
                var selfFocused by remember { mutableStateOf(false) }
                LaunchedEffect(index, page) {
                    if (TvMode.isTv && isCurrentPage && feed.videos.isNotEmpty()) {
                        runCatching { pageFocus.requestFocus() }
                    }
                }
                val glass = glassSpec(
                    shape = CircleShape,
                    tint = glassTint,
                    blur = 16.dp,
                    refractionHeight = 9.dp,
                    refractionAmount = 14.dp,
                )
                Box(
                    Modifier
                        .fillMaxSize()
                        .clipToBounds()
                        .graphicsLayer {
                            alpha = 1f - 0.15f * pageOffset
                        }
                        .then(
                            if (TvMode.isTv) Modifier
                                .focusRequester(pageFocus)
                                .onFocusChanged { selfFocused = it.isFocused }
                                .onPreviewKeyEvent { e ->
                                    if (!selfFocused || e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                    when (e.key) {
                                        Key.DirectionUp -> {
                                            if (pager.currentPage > 0) scope.launch { pager.animateScrollToPage(pager.currentPage - 1) }
                                            true
                                        }
                                        Key.DirectionDown -> {
                                            if (pager.currentPage < feed.videos.lastIndex) {
                                                scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
                                            }
                                            true
                                        }
                                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                                            togglePlayback()
                                            true
                                        }
                                        Key.MediaPlayPause -> {
                                            togglePlayback()
                                            true
                                        }
                                        Key.DirectionRight -> {
                                            focusManager.moveFocus(FocusDirection.Right)
                                            true
                                        }
                                        else -> false
                                    }
                                }
                                .focusable()
                            else Modifier,
                        ),
                ) {
                    val showThumbnail = !isCurrentPage || !firstFrameRendered || playError != null
                    if (showThumbnail) {
                        val ratio = if (isCurrentPage && activeVideoSize.width > 0 && activeVideoSize.height > 0) {
                            (activeVideoSize.width * activeVideoSize.pixelWidthHeightRatio) / activeVideoSize.height
                        } else {
                            9f / 16f
                        }
                        val isVertical = ratio <= 0.85f
                        if (!isVertical) {
                            AsyncImage(
                                model = item.thumbnail ?: feedThumbnailUrl(item.id),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .blur(36.dp)
                                    .graphicsLayer { alpha = 0.45f },
                            )
                        }
                        AsyncImage(
                            model = item.thumbnail ?: feedThumbnailUrl(item.id),
                            contentDescription = null,
                            contentScale = if (isVertical) ContentScale.Crop else ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    if (!inPip) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(230.dp)
                                .align(Alignment.BottomCenter)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)),
                                    ),
                                ),
                        )
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(110.dp)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Black.copy(alpha = 0.50f), Color.Transparent),
                                    ),
                                ),
                        )
                    }

                    var is2xSpeed by remember { mutableStateOf(false) }
                    Box(
                        Modifier
                            .fillMaxSize()
                            .pointerInput(isCurrentPage, item.id) {
                                if (!isCurrentPage) return@pointerInput
                                detectTapGestures(
                                    onTap = { togglePlayback() },
                                    onDoubleTap = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        triggerLike(item, forceLikeOnly = true)
                                    },
                                    onPress = {
                                        var activated = false
                                        val holdJob = scope.launch {
                                            kotlinx.coroutines.delay(220)
                                            activated = true
                                            is2xSpeed = true
                                            exo.setPlaybackSpeed(2.0f)
                                        }
                                        try {
                                            tryAwaitRelease()
                                        } finally {
                                            holdJob.cancel()
                                            if (activated) {
                                                exo.setPlaybackSpeed(1.0f)
                                                is2xSpeed = false
                                            }
                                        }
                                    }
                                )
                            },
                    )

                    AnimatedVisibility(
                        visible = doubleTapHeartVisible && isCurrentPage,
                        enter = scaleIn(spring(dampingRatio = 0.45f, stiffness = 420f)) + fadeIn(tween(120)),
                        exit = scaleOut(tween(220)) + fadeOut(tween(220)),
                        modifier = Modifier.align(Alignment.Center),
                    ) {
                        Icon(
                            Icons.Rounded.Favorite,
                            contentDescription = null,
                            tint = Color(0xFFFF2D55),
                            modifier = Modifier.size(92.dp),
                        )
                    }

                    if (is2xSpeed && isCurrentPage) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 70.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(Color.Black.copy(alpha = 0.65f))
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.FastForward,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "2X Speed",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp,
                                )
                            }
                        }
                    }

                    if (isCurrentPage && playError == null && (loading || (buffering && exo.playWhenReady))) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(36.dp).align(Alignment.Center),
                        )
                    }

                    if (isCurrentPage && !playing && !loading && playError == null) {
                        Box(
                            Modifier
                                .size(56.dp)
                                .align(Alignment.Center)
                                .pressable(pressedScale = 0.9f) { exo.playWhenReady = true }
                                .clip(CircleShape)
                                .liquidGlass(sharedBackdrop, glass),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.PlayArrow,
                                contentDescription = "Play",
                                tint = Color.White,
                                modifier = Modifier.size(30.dp),
                            )
                        }
                    }

                    if (playError != null && isCurrentPage) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(playError.orEmpty(), color = Color.White, fontSize = 14.sp)
                                Spacer(Modifier.height(12.dp))
                                PillButton("Retry", {
                                    info = null
                                    loading = true
                                    playError = null
                                    scope.launch {
                                        val retryId = item.id
                                        StreamCache.invalidate(retryId)
                                        val loaded = withContext(Dispatchers.IO) {
                                            runCatching { StreamCache.getOrLoad(retryId) }.getOrNull()
                                        }
                                        info = loaded
                                        val source = loaded?.let { shortsSource(context, it, retryId) }
                                        if (source != null) {
                                            playError = null
                                            exo.setMediaSource(source)
                                            exo.prepare()
                                            exo.play()
                                        } else {
                                            loading = false
                                        }
                                    }
                                })
                            }
                        }
                    }

                    if (!inPip) {
                        ShortsTopBar(
                            onBack = onBack,
                            muted = muted,
                            onToggleMute = { muted = !muted },
                            onSearch = onSearch,
                            refreshing = feed.refreshing,
                            onRefresh = {
                                feed.refresh(context)
                                scope.launch { if (feed.videos.isNotEmpty()) pager.scrollToPage(0) }
                            },
                            backdrop = if (isCurrentPage) sharedBackdrop else null,
                            glass = glass,
                        )
                    }

                    if (!inPip) {
                        val currentLikeCount = if (isCurrentPage) {
                            if (likeCount >= 0) (likeCount + likeBump).coerceAtLeast(0L) else if (liked) 1L else -1L
                        } else -1L
                        val currentDislikes = if (isCurrentPage) {
                            if (dislikes >= 0) (dislikes + dislikeBump).coerceAtLeast(0L) else if (disliked) 1L else -1L
                        } else -1L
                        ShortsRail(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(
                                    end = 8.dp,
                                    bottom = bottomInset + 22.dp,
                                ),
                            item = item,
                            info = if (isCurrentPage) info else null,
                            liked = isCurrentPage && liked,
                            disliked = isCurrentPage && disliked,
                            likeCount = currentLikeCount,
                            dislikes = currentDislikes,
                            onLike = { if (isCurrentPage) triggerLike(item, forceLikeOnly = false) },
                            onDislike = {
                                if (!isCurrentPage) return@ShortsRail
                                val beforeLiked = liked
                                val beforeDisliked = disliked
                                val next = !beforeDisliked
                                disliked = next
                                if (next) liked = false
                                dislikeBump += (if (next) 1 else 0) - (if (beforeDisliked) 1 else 0)
                                if (beforeLiked) likeBump -= 1
                                if (Account.signedIn) {
                                    val target = if (next) LikeStatus.Dislike else LikeStatus.None
                                    scope.launch {
                                        runCatching { InnerTube.setLike(item.id, target) }
                                    }
                                }
                            },
                            onShare = { share(item) },
                            onComments = {
                                if (!isCurrentPage) return@ShortsRail
                                pauseForOverlay()
                                comments.load(item.id)
                                commentsOpen = true
                            },
                            onDownload = {
                                if (isCurrentPage) startSafeShortDownload(item)
                            },
                            backdrop = if (isCurrentPage) sharedBackdrop else null,
                            glass = glass,
                        )

                        ShortsDetails(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(
                                    start = 16.dp,
                                    end = 82.dp,
                                    bottom = bottomInset + 20.dp,
                                ),
                            item = item,
                            info = if (isCurrentPage) info else null,
                            subscribed = isCurrentPage && subscribed,
                            onSubscribe = {
                                if (!isCurrentPage || !requireSignIn()) return@ShortsDetails
                                val channelId = info?.uploaderUrl?.substringAfter("/channel/")?.substringBefore('?')
                                    ?.takeIf { it.startsWith("UC") }
                                if (channelId == null) {
                                    Toast.makeText(context, "Channel unavailable", Toast.LENGTH_SHORT).show()
                                    return@ShortsDetails
                                }
                                val target = !subscribed
                                subscribed = target
                                scope.launch {
                                    runCatching { InnerTube.setSubscribed(channelId, target) }.onFailure {
                                        subscribed = !target
                                        Toast.makeText(context, "Couldn't update subscription.", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            onOpenChannel = {
                                val url = (if (isCurrentPage) info?.uploaderUrl else null)
                                    ?: item.channelUrl
                                    ?: item.channelId()?.let { "https://www.youtube.com/channel/$it" }
                                if (url != null) {
                                    exo.pause()
                                    onOpenChannel(url)
                                } else {
                                    Toast.makeText(context, "Channel unavailable", Toast.LENGTH_SHORT).show()
                                }
                            },
                        )

                        if (isCurrentPage && duration > 0) {
                            val shownPosition = if (scrubbing) scrubPosition else position
                            val fraction = (shownPosition.toFloat() / duration).coerceIn(0f, 1f)
                            Canvas(
                                Modifier
                                    .align(Alignment.BottomStart)
                                    .fillMaxWidth()
                                    .padding(bottom = bottomInset + 2.dp)
                                    .height(20.dp)
                                    .pointerInput(duration) {
                                        awaitEachGesture {
                                            val down = awaitFirstDown(requireUnconsumed = false)
                                            var target = (down.position.x / size.width * duration)
                                                .toLong().coerceIn(0L, duration)
                                            var moved = false
                                            scrubbing = true
                                            scrubPosition = target
                                            try {
                                                while (true) {
                                                    val event = awaitPointerEvent()
                                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                                    if (!change.pressed) break
                                                    if (kotlin.math.abs(change.position.x - down.position.x) > 4f) moved = true
                                                    if (moved) {
                                                        target = (change.position.x / size.width * duration)
                                                            .toLong().coerceIn(0L, duration)
                                                        scrubPosition = target
                                                        exo.seekTo(target)
                                                        change.consume()
                                                    }
                                                }
                                                if (!moved) exo.seekTo(target)
                                                position = target
                                            } finally {
                                                scrubbing = false
                                            }
                                        }
                                    },
                            ) {
                                val y = size.height / 2f
                                val stroke = 2.5.dp.toPx()
                                drawLine(
                                    Color.White.copy(alpha = 0.24f),
                                    Offset(0f, y),
                                    Offset(size.width, y),
                                    strokeWidth = stroke,
                                    cap = StrokeCap.Round,
                                )
                                drawLine(
                                    Color.White.copy(alpha = 0.92f),
                                    Offset(0f, y),
                                    Offset(size.width * fraction, y),
                                    strokeWidth = stroke,
                                    cap = StrokeCap.Round,
                                )
                                drawCircle(
                                    Color.White,
                                    radius = if (scrubbing) 5.5.dp.toPx() else 4.dp.toPx(),
                                    center = Offset(size.width * fraction, y),
                                )
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = feed.refreshing,
            enter = fadeIn(tween(160)) + slideInVertically(tween(220)) { -it / 2 },
            exit = fadeOut(tween(140)) + slideOutVertically(tween(160)) { -it / 2 },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 58.dp),
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.62f))
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(15.dp),
                    color = Color.White,
                    strokeWidth = 2.dp,
                )
                Spacer(Modifier.width(9.dp))
                Text(
                    I18n.t("finding_shorts", "Finding new Shorts…"),
                    color = Color.White,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        if (commentsOpen) {
            CommentsPanel(
                state = comments,
                partialTop = 0.dp,
                onClose = {
                    commentsOpen = false
                    resumeAfterOverlayPanel()
                },
                creatorAvatar = info?.uploaderAvatars?.maxByOrNull { it.width }?.url,
                creatorName = info?.uploaderName.orEmpty(),
            )
        }
    }
}

@Composable
private fun ShortsTopBar(
    onBack: () -> Unit,
    muted: Boolean,
    onToggleMute: () -> Unit,
    onSearch: () -> Unit,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    backdrop: Backdrop?,
    glass: GlassSpec,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(WindowInsets.statusBars.asPaddingValues())
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ShortsCircleButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack, backdrop, glass)
        Spacer(Modifier.width(8.dp))
        Text(
            "Shorts",
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.weight(1f))
        ShortsCircleButton(if (muted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp, "Sound", onToggleMute, backdrop, glass)
        Spacer(Modifier.width(6.dp))
        ShortsCircleButton(
            Icons.Rounded.Refresh,
            if (refreshing) "Loading new Shorts" else "Load new Shorts",
            onRefresh,
            backdrop,
            glass,
            loading = refreshing,
            enabled = !refreshing,
        )
        Spacer(Modifier.width(6.dp))
        ShortsCircleButton(Icons.Rounded.Search, "Search", onSearch, backdrop, glass)
    }
}

@Composable
private fun ShortsCircleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    backdrop: Backdrop?,
    glass: GlassSpec,
    loading: Boolean = false,
    enabled: Boolean = true,
) {
    Box(
        Modifier
            .size(32.dp)
            .pressable(enabled = enabled, onClick = onClick)
            .clip(CircleShape)
            .then(
                if (backdrop != null) Modifier.liquidGlass(backdrop, glass)
                else Modifier
                    .background(Color.Black.copy(alpha = 0.42f))
                    .border(0.8.dp, Color.White.copy(alpha = 0.25f), CircleShape),
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(15.dp),
                color = Color.White,
                strokeWidth = 2.dp,
            )
        } else {
            Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun ShortsRail(
    modifier: Modifier,
    item: VideoItem,
    info: StreamInfo?,
    liked: Boolean,
    disliked: Boolean,
    likeCount: Long,
    dislikes: Long,
    onLike: () -> Unit,
    onDislike: () -> Unit,
    onShare: () -> Unit,
    onComments: () -> Unit,
    onDownload: () -> Unit,
    backdrop: Backdrop?,
    glass: GlassSpec,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ShortsAction(
            icon = Icons.Rounded.ThumbUp,
            label = countLabel(likeCount, I18n.t("like", "Like")),
            tint = if (liked) Color(0xFFFF2D55) else Color.White,
            active = liked,
            backdrop = backdrop,
            glass = glass,
            onClick = onLike,
        )
        ShortsAction(
            icon = Icons.Rounded.ThumbDown,
            label = countLabel(dislikes, I18n.t("dislike", "Dislike")),
            tint = if (disliked) Color(0xFFFF2D55) else Color.White,
            active = disliked,
            backdrop = backdrop,
            glass = glass,
            onClick = onDislike,
        )
        ShortsAction(Icons.Rounded.Comment, I18n.t("comments", "Comments"), backdrop = backdrop, glass = glass, onClick = onComments)
        ShortsAction(Icons.Rounded.Download, I18n.t("download", "Download"), backdrop = backdrop, glass = glass, onClick = onDownload)
        ShortsAction(Icons.Rounded.Share, I18n.t("share", "Share"), backdrop = backdrop, glass = glass, onClick = onShare)
    }
}

@Composable
private fun ShortsAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color = Color.White,
    active: Boolean = false,
    backdrop: Backdrop?,
    glass: GlassSpec,
    onClick: () -> Unit,
) {
    val scale by animateFloatAsState(
        targetValue = if (active) 1.16f else 1f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = 450f),
        label = "actionScale",
    )
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(38.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .pressable(onClick = onClick)
                .clip(CircleShape)
                .then(
                    if (backdrop != null) Modifier.liquidGlass(backdrop, glass)
                    else Modifier
                        .background(Color.Black.copy(alpha = 0.42f))
                        .border(0.8.dp, Color.White.copy(alpha = 0.25f), CircleShape),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.height(3.dp))
        Text(
            label,
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun ShortsDetails(
    modifier: Modifier,
    item: VideoItem,
    info: StreamInfo?,
    subscribed: Boolean,
    onSubscribe: () -> Unit,
    onOpenChannel: () -> Unit,
) {
    val channel = info?.uploaderName?.ifBlank { null } ?: item.channel.ifBlank { "YouTube" }
    var expandedTitle by remember(item.id) { mutableStateOf(false) }
    val audioTitle = remember(channel) {
        "Original sound · $channel"
    }
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.pressable(onClick = onOpenChannel)) {
                ChannelAvatar(
                    info?.uploaderAvatars?.maxByOrNull { it.width }?.url ?: item.avatar,
                    channel,
                    size = 34,
                )
            }
            Spacer(Modifier.width(9.dp))
            Text(
                channel,
                color = Color.White,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .pressable(onClick = onOpenChannel),
            )
            if (!subscribed) {
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White)
                        .pressable(onClick = onSubscribe)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(I18n.t("subscribe", "Subscribe"), color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            } else {
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                        .pressable(onClick = onSubscribe)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(I18n.t("subscribed", "Subscribed"), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = info?.name?.ifBlank { null } ?: item.title,
            color = Color.White,
            fontSize = 14.sp,
            lineHeight = 19.sp,
            fontWeight = FontWeight.Medium,
            maxLines = if (expandedTitle) 5 else 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.clickable(interactionSource = null, indication = null) {
                expandedTitle = !expandedTitle
            },
        )
        Spacer(Modifier.height(7.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(5.dp))
            Text(
                text = audioTitle,
                color = Color.White.copy(alpha = 0.88f),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun countLabel(value: Long, fallback: String = "Like"): String = when {
    value < 0 -> fallback
    value >= 1_000_000 -> String.format("%.1fM", value / 1_000_000f).replace(".0M", "M")
    value >= 1_000 -> String.format("%.1fK", value / 1_000f).replace(".0K", "K")
    value <= 0 -> fallback
    else -> value.toString()
}

@Composable
private fun PersistentShortsSurface(
    player: ExoPlayer,
    video: VideoSize,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.fillMaxSize().clipToBounds(), contentAlignment = Alignment.Center) {
        val ratio = if (video.width > 0 && video.height > 0) {
            (video.width * video.pixelWidthHeightRatio) / video.height
        } else {
            9f / 16f
        }
        val containerRatio = if (maxHeight.value > 0f) maxWidth / maxHeight else ratio
        val isVertical = ratio <= 0.85f

        // Vertical Shorts fill edge-to-edge without stretching; square/landscape Shorts preserve natural aspect ratio
        val videoWidth = if (isVertical) {
            if (ratio <= containerRatio) maxWidth else maxHeight * ratio
        } else {
            if (ratio >= containerRatio) maxWidth else maxHeight * ratio
        }
        val videoHeight = if (isVertical) {
            if (ratio <= containerRatio) maxWidth / ratio else maxHeight
        } else {
            if (ratio >= containerRatio) maxWidth / ratio else maxHeight
        }

        AndroidView(
            factory = { context ->
                TextureView(context).apply {
                    runCatching { player.setVideoTextureView(this) }
                }
            },
            modifier = Modifier.size(videoWidth, videoHeight),
            update = { view ->
                view.requestLayout()
            },
            onRelease = { view -> runCatching { player.clearVideoTextureView(view) } },
        )
    }
}

@OptIn(UnstableApi::class)
private class ShortsPreloader(context: Context) {
    private val loadControl = DefaultLoadControl.Builder()
        .setAllocator(DefaultAllocator(true, 64 * 1024))
        .setBufferDurationsMs(
            350,
            6_000,
            100,
            220,
        )
        .setBackBuffer(2_000, true)
        .setPrioritizeTimeOverSizeThresholds(true)
        .setTargetBufferBytes(14 * 1024 * 1024)
        .build()

    @Volatile
    private var currentIndex = 0

    private val builder = DefaultPreloadManager.Builder(
        context,
        TargetPreloadStatusControl<Int, DefaultPreloadManager.PreloadStatus> { rank ->
            val distance = (rank - currentIndex).coerceAtLeast(1)
            val targetMs = when (distance) {
                1 -> 6_000L
                2 -> 4_000L
                else -> 2_500L
            }
            DefaultPreloadManager.PreloadStatus.specifiedRangeLoaded(targetMs)
        },
    )
        .setLoadControl(loadControl)
        .setBandwidthMeter(PlaybackBandwidth.get())
        .setDataSourceFactory(MediaCache.dataSourceFactory(context))

    private val manager = builder.build()

    val player: ExoPlayer = builder.buildExoPlayer(
        ExoPlayer.Builder(context).setBandwidthMeter(PlaybackBandwidth.get()),
    ).apply {
        videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT
        repeatMode = Player.REPEAT_MODE_ONE
        playWhenReady = true
        setForegroundMode(true)
    }

    private val owned = HashMap<String, MediaSource>()
    private val wrapped = HashMap<String, MediaSource>()
    private var adoptedId: String? = null
    private var adoptedWrapped: MediaSource? = null
    private var released = false

    init {
        manager.addListener(object : PreloadManagerListener {
            override fun onError(error: PreloadException) {
                val id = error.mediaItem.mediaId
                if (id.isBlank() || id == adoptedId) return
                removeInternal(id)
            }
        })
    }

    private fun removeInternal(id: String) {
        val prepared = wrapped.remove(id)
        val raw = owned.remove(id)
        when {
            prepared != null -> runCatching { manager.remove(prepared) }
            raw != null -> runCatching { manager.remove(raw.mediaItem) }
        }
    }

    fun has(id: String): Boolean = owned.containsKey(id) || wrapped.containsKey(id)

    fun prepare(id: String, source: MediaSource, rank: Int) {
        if (released || has(id)) return
        runCatching {
            manager.add(source, rank)
            owned[id] = source
            wrapped[id] = manager.getMediaSource(source.mediaItem)
                ?: throw IllegalStateException("No preload source")
            manager.invalidate()
        }.onFailure {
            removeInternal(id)
        }
    }

    fun take(id: String): MediaSource? {
        if (released) return null
        releaseAdopted()
        val source = wrapped.remove(id) ?: run {
            owned.remove(id)
            return null
        }
        owned.remove(id)
        adoptedId = id
        adoptedWrapped = source
        return source
    }

    fun releaseAdoptedIfCurrent(mediaId: String?) {
        if (mediaId != null && mediaId == adoptedId) releaseAdopted()
    }

    fun releaseAdopted() {
        if (adoptedId == null) return
        adoptedId = null
        val source = adoptedWrapped
        adoptedWrapped = null
        if (source != null) runCatching { manager.remove(source) }
    }

    fun keepOnly(ids: Set<String>) {
        if (released) return
        (owned.keys + wrapped.keys).toSet()
            .filter { it !in ids && it != adoptedId }
            .forEach(::removeInternal)
    }

    fun setCurrentPlayingIndex(index: Int) {
        if (released) return
        currentIndex = index
        manager.setCurrentPlayingIndex(index)
    }

    fun release() {
        if (released) return
        released = true
        adoptedId = null
        adoptedWrapped = null
        owned.clear()
        wrapped.clear()
        runCatching { manager.release() }
    }
}

@OptIn(UnstableApi::class)
private fun createStreamSource(context: Context, stream: Stream, mediaId: String): MediaSource {
    val url = stream.content
    val dsFactory = MediaCache.dataSourceFactory(context)
    val mediaItem = MediaItem.Builder()
        .setUri(url)
        .setMediaId(mediaId)
        .build()
    return ProgressiveMediaSource.Factory(dsFactory).createMediaSource(mediaItem)
}

@OptIn(UnstableApi::class)
private fun shortsSource(context: Context, info: StreamInfo, mediaId: String): MediaSource? {
    val mode = QualityPreference.shortsQualityMode
    val maxTier = when (mode) {
        PlaybackQualityMode.DATA_SAVER -> 480
        PlaybackQualityMode.SPECIFIC -> QualityPreference.specificShortsHeight ?: 1080
        else -> 1080
    }

    val sdrDashVideos = info.videoOnlyStreams.filter {
        it.isUrl &&
            it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP &&
            it.height > 0 &&
            !HdrSupport.isHdrCodec(it)
    }
    val fastVideo = if (mode == PlaybackQualityMode.DATA_SAVER) {
        sdrDashVideos.minByOrNull { qualityTier(it.width, it.height) }
    } else {
        sdrDashVideos
            .filter { qualityTier(it.width, it.height) <= maxTier }
            .maxWithOrNull(
                compareBy<org.schabi.newpipe.extractor.stream.VideoStream> { qualityTier(it.width, it.height) }
                    .thenBy { if (it.format == MediaFormat.MPEG_4) 2 else 0 }
                    .thenBy { it.fps }
                    .thenBy { it.bitrate }
            )
    }

    val fastAudio = info.audioStreams
        .filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
        .maxWithOrNull(
            compareBy<org.schabi.newpipe.extractor.stream.AudioStream> { if (it.format == MediaFormat.M4A) 2 else 0 }
                .thenBy { it.averageBitrate }
        )

    if (fastVideo != null && fastAudio != null &&
        !fastVideo.content.isNullOrBlank() && !fastAudio.content.isNullOrBlank()
    ) {
        val videoSource = createStreamSource(context, fastVideo, mediaId)
        val audioSource = createStreamSource(context, fastAudio, mediaId)
        return MergingMediaSource(videoSource, audioSource)
    }

    val picked = StreamSelection.pickShorts(info)
    val video = picked.video
    val audio = picked.audio
    if (video != null && audio != null && !video.content.isNullOrBlank() && !audio.content.isNullOrBlank()) {
        val videoSource = createStreamSource(context, video, mediaId)
        val audioSource = createStreamSource(context, audio, mediaId)
        return MergingMediaSource(videoSource, audioSource)
    }

    val muxed = picked.muxed
    if (muxed != null && !muxed.content.isNullOrBlank()) {
        return createStreamSource(context, muxed, mediaId)
    }

    val fallback = info.videoStreams.firstOrNull { it.isUrl }
        ?: info.videoOnlyStreams.firstOrNull { it.isUrl }
    return fallback?.let { createStreamSource(context, it, mediaId) }
}
