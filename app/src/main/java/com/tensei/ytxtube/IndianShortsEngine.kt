package com.tensei.ytxtube

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.view.TextureView
import android.widget.Toast
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.schabi.newpipe.extractor.stream.StreamInfo

object IndianShortsEngine {
    private const val PREFS_SEEN = "indian_shorts_seen_v2"
    private const val KEY_SEEN_IDS = "seen_ids"
    private const val MAX_PERSISTED_IDS = 600

    private var continuationToken: String? = null
    private var trendingContinuationToken: String? = null
    private var innerTubeNextToken: String? = null
    private var sequenceParams: String? = null
    private var queryCursor = 0

    private val sessionShownIds = LinkedHashSet<String>()
    private val usedTokens = HashSet<String>()
    private val usedSeeds = HashSet<String>()
    private var persistedLoaded = false

    private val viralIndianQueries = listOf(
        "viral shorts india today #shorts",
        "trending shorts india #shorts",
        "bollywood viral song shorts #shorts",
        "cricket viral moments shorts india #shorts",
        "indian comedy viral shorts #shorts",
        "arijit singh viral shorts #shorts",
        "punjabi trending song shorts #shorts",
        "south movie viral scene shorts hindi #shorts",
        "rajasthani viral song shorts #shorts",
        "new trending reels shorts india #shorts",
    )

    @Synchronized
    private fun ensureSeenLoaded(context: Context?) {
        if (persistedLoaded || context == null) return
        persistedLoaded = true
        runCatching {
            val raw = context.getSharedPreferences(PREFS_SEEN, Context.MODE_PRIVATE)
                .getString(KEY_SEEN_IDS, "")
                .orEmpty()
            if (raw.isNotBlank()) {
                raw.split(',').filter { it.length == 11 }.forEach { sessionShownIds.add(it) }
            }
        }
    }

    @Synchronized
    fun markShown(context: Context?, videoId: String) {
        if (videoId.length != 11) return
        ensureSeenLoaded(context)
        sessionShownIds.remove(videoId)
        sessionShownIds.add(videoId)
        while (sessionShownIds.size > MAX_PERSISTED_IDS) {
            val first = sessionShownIds.firstOrNull() ?: break
            sessionShownIds.remove(first)
        }
        context?.let { ctx ->
            runCatching {
                ctx.getSharedPreferences(PREFS_SEEN, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_SEEN_IDS, sessionShownIds.joinToString(","))
                    .apply()
            }
        }
    }

    @Synchronized
    private fun getAllExcluded(extraExclude: Set<String>): HashSet<String> {
        val all = HashSet<String>(sessionShownIds.size + extraExclude.size)
        all.addAll(sessionShownIds)
        all.addAll(extraExclude)
        return all
    }

    fun reset() {
        continuationToken = null
        trendingContinuationToken = null
        innerTubeNextToken = null
        sequenceParams = null
        usedTokens.clear()
        usedSeeds.clear()
    }

    fun preferredShortsMaxHeight(context: Context): Int {
        val saved = context
            .getSharedPreferences("ssyoutube_quality_prefs", Context.MODE_PRIVATE)
            .getInt("default_shorts_height", 0)
        // 0 = Auto (fast 720p H.264 for zero-stutter playback); otherwise exact user setting
        return if (saved > 0) saved else 720
    }

    private fun isViralVerticalShort(v: VideoItem): Boolean {
        if (v.isLive) return false
        val lower = v.title.lowercase()
        val blockedLongForm = listOf(
            "official video", "full video", "full song", "lyrical video",
            "trailer", "teaser", "full movie", "episode", "jukebox",
            "live stream", "podcast", "full match",
        )
        if (blockedLongForm.any { it in lower }) return false
        if (v.durationSec > 61) return false
        // Filter out low-view non-viral uploads when view count is available
        if (v.views in 0..15_000L) return false
        return true
    }

    private fun postIndianReelApi(endpoint: String, payload: JSONObject): JSONObject? {
        return runCatching {
            val client = JSONObject()
                .put("clientName", "WEB")
                .put("clientVersion", Account.clientVersion())
                .put("hl", "hi")
                .put("gl", "IN")
            Account.visitorData()?.takeIf { it.isNotBlank() }?.let { client.put("visitorData", it) }

            val body = JSONObject(payload.toString())
                .put("context", JSONObject().put("client", client))

            val req = Request.Builder()
                .url("https://www.youtube.com/youtubei/v1/$endpoint?prettyPrint=false&hl=hi&gl=IN")
                .post(body.toString().toRequestBody("application/json".toMediaType()))
                .header("User-Agent", Net.USER_AGENT)
                .header("Accept-Language", "hi-IN,hi;q=0.9,en-IN;q=0.8,en;q=0.7")
                .header("Origin", Account.ORIGIN)
                .header("Referer", "${Account.ORIGIN}/shorts")
                .header("X-Youtube-Client-Name", "1")
                .header("X-Youtube-Client-Version", Account.clientVersion())
                .apply {
                    val pref = "PREF=hl=hi&gl=IN"
                    if (Account.signedIn) {
                        header("Cookie", "${Account.cookieHeader()}; $pref")
                        Account.authorization()?.let { header("Authorization", it) }
                    } else {
                        header("Cookie", pref)
                    }
                }
                .build()

            Net.client.newCall(req).execute().use { r ->
                if (!r.isSuccessful) return@use null
                JSONObject(r.body?.string().orEmpty())
            }
        }.getOrNull()
    }

    private fun parseVerticalShortsFromRoot(
        root: JSONObject,
        exclude: Set<String>,
        onContinuationFound: ((String) -> Unit)? = null,
    ): List<VideoItem> {
        val items = LinkedHashMap<String, VideoItem>()
        root.walk { key, obj ->
            when (key) {
                "reelWatchSequenceEndpoint" -> {
                    obj.optString("sequenceParams")
                        .takeIf { it.isNotBlank() && it !in usedTokens }
                        ?.let { sequenceParams = it }
                }
                "continuationCommand" -> {
                    val tok = obj.optString("token")
                    if (tok.isNotBlank() && tok !in usedTokens) {
                        onContinuationFound?.invoke(tok)
                    }
                }
                "shortsLockupViewModel" -> {
                    val cmd = obj.optJSONObject("onTap")?.optJSONObject("innertubeCommand")
                    val entity = obj.optString("entityId")
                    val id = cmd?.optJSONObject("reelWatchEndpoint")?.optString("videoId")
                        ?.takeIf { it.length == 11 }
                        ?: obj.collectStrings("videoId").firstOrNull { it.length == 11 }
                        ?: entity.substringAfter("shorts-shelf-item-", "").takeIf { it.length == 11 }
                        ?: return@walk
                    if (id in exclude) return@walk

                    val meta = obj.optJSONObject("overlayMetadata")
                    val title = meta?.optJSONObject("primaryText")?.optString("content")?.ifBlank { null } ?: "Short"
                    val viewsText = meta?.optJSONObject("secondaryText")?.optString("content")
                    val views = InnerTube.parseViews(viewsText)
                    if (views in 0..15_000L) return@walk

                    items.putIfAbsent(
                        id,
                        VideoItem(
                            id = id,
                            title = title,
                            channel = "",
                            channelUrl = null,
                            thumbnail = obj.bestThumbnailUrl() ?: "https://i.ytimg.com/vi/$id/oar2.jpg",
                            avatar = null,
                            durationSec = 0L,
                            views = views,
                            uploaded = null,
                        )
                    )
                }
                "reelItemRenderer" -> {
                    val id = obj.optString("videoId").takeIf { it.length == 11 } ?: return@walk
                    if (id in exclude) return@walk
                    val views = InnerTube.parseViews(obj.text("viewCountText"))
                    if (views in 0..15_000L) return@walk

                    val title = obj.text("headline") ?: obj.text("title") ?: "Short"
                    val channel = obj.text("shortBylineText")?.substringBefore(" • ").orEmpty()
                    val cid = obj.collectStrings("browseId").firstOrNull { it.startsWith("UC") }
                    items.putIfAbsent(
                        id,
                        VideoItem(
                            id = id,
                            title = title,
                            channel = channel,
                            channelUrl = cid?.let { "https://www.youtube.com/channel/$it" },
                            thumbnail = obj.bestThumbnailUrl() ?: "https://i.ytimg.com/vi/$id/oar2.jpg",
                            avatar = null,
                            durationSec = 0L,
                            views = views,
                            uploaded = null,
                        )
                    )
                }
                "reelWatchEndpoint" -> {
                    val id = obj.optString("videoId").takeIf { it.length == 11 } ?: return@walk
                    if (id in exclude) return@walk
                    val overlay = obj.optJSONObject("overlay")?.optJSONObject("reelPlayerOverlayRenderer")
                    val header = overlay?.optJSONObject("reelPlayerHeaderSupportedRenderers")
                        ?.optJSONObject("reelPlayerHeaderRenderer")
                    val title = header?.text("reelTitleText") ?: overlay?.text("headline") ?: "Short"
                    val channel = header?.text("channelTitleText").orEmpty()
                    val cid = header?.collectStrings("browseId")?.firstOrNull { it.startsWith("UC") }
                    val avatar = header?.optJSONObject("channelThumbnail")?.thumbnails()?.lastOrNull()
                    items.putIfAbsent(
                        id,
                        VideoItem(
                            id = id,
                            title = title,
                            channel = channel,
                            channelUrl = cid?.let { "https://www.youtube.com/channel/$it" },
                            thumbnail = "https://i.ytimg.com/vi/$id/oar2.jpg",
                            avatar = avatar,
                            durationSec = 0L,
                            views = -1L,
                            uploaded = null,
                        )
                    )
                }
            }
        }
        return items.values.toList()
    }

    suspend fun fetchRandomIndianShorts(
        context: Context?,
        exclude: Set<String>,
        existingVideos: List<VideoItem>,
        seedId: String?,
    ): List<VideoItem> = withContext(Dispatchers.IO) {
        ensureSeenLoaded(context)
        val blockedIds = getAllExcluded(exclude)

        coroutineScope {
            // 1. India Trending Shorts shelves (FEtrending gl=IN)
            val trendingDef = async {
                withTimeoutOrNull(4_500L) {
                    val tok = trendingContinuationToken?.takeIf { it !in usedTokens }
                    val payload = if (tok != null) {
                        usedTokens.add(tok)
                        JSONObject().put("continuation", tok)
                    } else {
                        JSONObject().put("browseId", "FEtrending")
                    }
                    val root = postIndianReelApi("browse", payload) ?: return@withTimeoutOrNull emptyList()
                    var nextTok: String? = null
                    val parsed = parseVerticalShortsFromRoot(root, blockedIds) { t ->
                        if (nextTok == null) nextTok = t
                    }
                    trendingContinuationToken = nextTok
                    parsed
                }.orEmpty()
            }

            // 2. Official Indian FEshorts feed with paginated continuation
            val feShortsDef = async {
                withTimeoutOrNull(4_800L) {
                    val tok = continuationToken?.takeIf { it !in usedTokens }
                    val payload = if (tok != null) {
                        usedTokens.add(tok)
                        JSONObject().put("continuation", tok)
                    } else {
                        JSONObject().put("browseId", "FEshorts")
                    }
                    val root = postIndianReelApi("browse", payload) ?: return@withTimeoutOrNull emptyList()
                    var nextTok: String? = null
                    var parsed = parseVerticalShortsFromRoot(root, blockedIds) { t ->
                        if (nextTok == null) nextTok = t
                    }
                    continuationToken = nextTok

                    if (parsed.size < 4 && !nextTok.isNullOrBlank() && nextTok !in usedTokens) {
                        usedTokens.add(nextTok!!)
                        val root2 = postIndianReelApi("browse", JSONObject().put("continuation", nextTok))
                        if (root2 != null) {
                            var nextTok2: String? = null
                            parsed = parsed + parseVerticalShortsFromRoot(root2, blockedIds) { t ->
                                if (nextTok2 == null) nextTok2 = t
                            }
                            continuationToken = nextTok2
                        }
                    }
                    parsed
                }.orEmpty()
            }

            // 3. Built-in InnerTube Shorts stream
            val innerTubeDef = async {
                withTimeoutOrNull(4_200L) {
                    runCatching {
                        val tok = innerTubeNextToken?.takeIf { it !in usedTokens }
                        if (tok != null) usedTokens.add(tok)
                        val page = InnerTube.shorts(tok, blockedIds)
                        innerTubeNextToken = page.next
                        page.videos.filter { it.id !in blockedIds && isViralVerticalShort(it) }
                    }.getOrDefault(emptyList())
                }.orEmpty()
            }

            // 4. Forward-advancing Indian Reel Watch Sequence (never repeats a seed)
            val seqDef = async {
                withTimeoutOrNull(4_000L) {
                    val seq = sequenceParams?.takeIf { it !in usedTokens }
                    val freshSeed = existingVideos
                        .asReversed()
                        .firstOrNull { it.id !in usedSeeds }
                        ?.id
                        ?: seedId?.takeIf { it !in usedSeeds }

                    val payload = when {
                        seq != null -> {
                            usedTokens.add(seq)
                            sequenceParams = null
                            JSONObject().put("sequenceParams", seq)
                        }
                        freshSeed != null && freshSeed.length == 11 -> {
                            usedSeeds.add(freshSeed)
                            JSONObject().put("seedVideoId", freshSeed)
                        }
                        else -> return@withTimeoutOrNull emptyList()
                    }
                    val root = postIndianReelApi("reel/reel_watch_sequence", payload)
                        ?: return@withTimeoutOrNull emptyList()
                    parseVerticalShortsFromRoot(root, blockedIds)
                }.orEmpty()
            }

            val merged = LinkedHashMap<String, VideoItem>()
            val primaryPool = (trendingDef.await() + feShortsDef.await() + innerTubeDef.await() + seqDef.await())
                .filter { it.id !in blockedIds && isViralVerticalShort(it) }
                .sortedByDescending { it.views }

            // Mix top viral items with randomized order so high-view trending Shorts come first without repeats
            val topHalf = primaryPool.take(14).shuffled()
            val restHalf = primaryPool.drop(14).shuffled()
            (topHalf + restHalf).forEach { merged.putIfAbsent(it.id, it) }

            // 5. High-view viral Indian #shorts fallback using native Shorts duration filter (sp = EgIYAQ%3D%3D)
            if (merged.size < 8) {
                val q1 = viralIndianQueries[queryCursor % viralIndianQueries.size]
                val q2 = viralIndianQueries[(queryCursor + 4) % viralIndianQueries.size]
                queryCursor++

                val search1 = async {
                    withTimeoutOrNull(4_000L) {
                        runCatching { YouTube.searchPage(q1, "EgIYAQ%3D%3D").videos }.getOrDefault(emptyList())
                    }.orEmpty()
                }
                val search2 = async {
                    withTimeoutOrNull(4_000L) {
                        runCatching { YouTube.searchPage(q2, "EgIYAQ%3D%3D").videos }.getOrDefault(emptyList())
                    }.orEmpty()
                }

                (search1.await() + search2.await())
                    .filter { it.id !in blockedIds && it.durationSec in 5..60 && isViralVerticalShort(it) }
                    .sortedByDescending { it.views }
                    .take(16)
                    .shuffled()
                    .forEach { merged.putIfAbsent(it.id, it) }
            }

            val result = merged.values.toList()
            result.forEach { markShown(context, it.id) }
            result
        }
    }

    fun downloadShortSafely(
        context: Context,
        scope: CoroutineScope,
        item: VideoItem,
        loadedInfo: StreamInfo?,
    ) {
        Toast.makeText(context, "Downloading Short...", Toast.LENGTH_SHORT).show()
        scope.launch(Dispatchers.IO) {
            val streamInfo = loadedInfo ?: StreamCache.get(item.id) ?: runCatching {
                StreamCache.getOrLoad(item.id)
            }.getOrNull()

            val streamUrl = streamInfo?.videoStreams
                ?.filter { it.isUrl && !it.content.isNullOrBlank() }
                ?.maxByOrNull { it.height }
                ?.content
                ?: streamInfo?.videoOnlyStreams
                    ?.filter { it.isUrl && !it.content.isNullOrBlank() }
                    ?.maxByOrNull { it.height }
                    ?.content

            withContext(Dispatchers.Main) {
                if (streamUrl.isNullOrBlank()) {
                    Toast.makeText(context, "Download link unavailable.", Toast.LENGTH_SHORT).show()
                    return@withContext
                }
                runCatching {
                    val cleanName = (streamInfo?.name ?: item.title)
                        .replace(Regex("[^a-zA-Z0-9._ -]"), "")
                        .trim()
                        .ifBlank { "Short_${item.id}" }
                        .take(45)
                    val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                    val req = DownloadManager.Request(Uri.parse(streamUrl))
                        .setTitle(cleanName)
                        .setDescription("Saving Short video")
                        .addRequestHeader("User-Agent", Net.USER_AGENT)
                        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                        .setDestinationInExternalPublicDir(
                            Environment.DIRECTORY_DOWNLOADS,
                            "$cleanName.mp4"
                        )
                    dm.enqueue(req)
                    Toast.makeText(context, "Saved to Downloads/$cleanName.mp4", Toast.LENGTH_SHORT).show()
                }.onFailure {
                    Toast.makeText(context, "Couldn't start download.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}

@Composable
fun VerticalShortsVideoSurface(
    player: ExoPlayer,
    video: VideoSize,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.fillMaxSize().clipToBounds(), contentAlignment = Alignment.Center) {
        val hasSize = video.width > 0 && video.height > 0
        val ratio = if (hasSize) {
            (video.width * video.pixelWidthHeightRatio) / video.height
        } else {
            9f / 16f
        }
        val screenRatio = if (maxHeight.value > 0f) maxWidth / maxHeight else ratio
        val isPortrait = ratio <= 0.85f

        val targetW = if (!hasSize || isPortrait) {
            if (ratio <= screenRatio) maxWidth else maxHeight * ratio
        } else {
            if (ratio >= screenRatio) maxWidth else maxHeight * ratio
        }
        val targetH = if (!hasSize || isPortrait) {
            if (ratio <= screenRatio) maxWidth / ratio else maxHeight
        } else {
            if (ratio >= screenRatio) maxWidth / ratio else maxHeight
        }

        AndroidView(
            factory = { ctx ->
                TextureView(ctx).apply {
                    runCatching { player.setVideoTextureView(this) }
                }
            },
            modifier = Modifier.size(targetW, targetH),
            onRelease = { view -> runCatching { player.clearVideoTextureView(view) } },
        )
    }
}
