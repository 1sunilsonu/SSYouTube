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
import org.json.JSONObject
import org.schabi.newpipe.extractor.stream.StreamInfo

object IndianShortsEngine {
    private const val PREFS_SEEN = "indian_shorts_seen_v3"
    private const val KEY_SEEN_IDS = "seen_ids"
    private const val MAX_PERSISTED_IDS = 450

    private var innerTubeToken: String? = null
    private var feShortsToken: String? = null
    private var queryCursor = 0

    private val sessionShownIds = LinkedHashSet<String>()
    private val usedTokens = HashSet<String>()
    private val usedSeeds = HashSet<String>()
    private var persistedLoaded = false

    private val viralIndianQueries = listOf(
        "trending shorts india",
        "viral shorts india",
        "bollywood song shorts official",
        "arijit singh shorts",
        "punjabi song shorts official",
        "cricket viral shorts india",
        "stand up comedy shorts india",
        "rajasthani song shorts",
        "south movie scene shorts hindi",
        "indian comedy viral shorts",
        "hindi romantic song shorts",
        "new trending shorts india",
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

    @Synchronized
    private fun clearOldestHalfHistory(context: Context?) {
        val toDrop = sessionShownIds.take(sessionShownIds.size / 2)
        sessionShownIds.removeAll(toDrop.toSet())
        context?.let { ctx ->
            runCatching {
                ctx.getSharedPreferences(PREFS_SEEN, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_SEEN_IDS, sessionShownIds.joinToString(","))
                    .apply()
            }
        }
    }

    fun reset() {
        innerTubeToken = null
        feShortsToken = null
        usedTokens.clear()
        usedSeeds.clear()
    }

    fun preferredShortsMaxHeight(context: Context): Int {
        val saved = context
            .getSharedPreferences("ssyoutube_quality_prefs", Context.MODE_PRIVATE)
            .getInt("default_shorts_height", 0)
        // 0 = Auto (fast 720p H.264 stream so Shorts play smoothly without buffering)
        return if (saved > 0) saved else 720
    }

    private fun isViralVerticalShort(v: VideoItem): Boolean {
        if (v.isLive) return false
        val lower = v.title.lowercase()
        val blockedLongForm = listOf(
            "full video", "full song", "lyrical video", "full movie",
            "episode", "jukebox", "live stream", "podcast", "full match",
        )
        if (blockedLongForm.any { it in lower }) return false
        if (v.durationSec > 65) return false
        // Filter out tiny low-view uploads while keeping Shorts where view count is unparsed (<= 0)
        if (v.views in 1..5_000L) return false
        return true
    }

    private fun isShortSearchHit(v: VideoItem): Boolean {
        if (!isViralVerticalShort(v)) return false
        if (v.durationSec in 5..62) return true
        if (v.durationSec <= 0) {
            val t = v.title.lowercase()
            return t.contains("#short") || t.contains("shorts")
        }
        return false
    }

    suspend fun fetchRandomIndianShorts(
        context: Context?,
        exclude: Set<String>,
        existingVideos: List<VideoItem>,
        seedId: String?,
    ): List<VideoItem> = withContext(Dispatchers.IO) {
        ensureSeenLoaded(context)
        context?.let {
            runCatching { UserTasteStore.ensureInit(it) }
        }

        val blockedIds = getAllExcluded(exclude)
        val tokenSnapshot = innerTubeToken?.takeIf { it !in usedTokens }
        if (tokenSnapshot != null) usedTokens.add(tokenSnapshot)

        val feTokenSnapshot = feShortsToken?.takeIf { it !in usedTokens }
        if (feTokenSnapshot != null) usedTokens.add(feTokenSnapshot)

        val freshSeed = existingVideos
            .asReversed()
            .firstOrNull { it.id !in usedSeeds && it.id.length == 11 }
            ?.id
            ?: seedId?.takeIf { it !in usedSeeds && it.length == 11 }
        if (freshSeed != null) usedSeeds.add(freshSeed)

        val watched = runCatching { UserTasteStore.snapshot() }.getOrDefault(emptyList())
        val tasteQuery = if (watched.isNotEmpty()) {
            val entry = watched[queryCursor % watched.size]
            val topic = entry.topic.ifBlank { entry.channel }.trim()
            if (topic.isNotBlank()) "$topic shorts" else null
        } else null

        val q1 = viralIndianQueries[queryCursor % viralIndianQueries.size]
        val q2 = viralIndianQueries[(queryCursor + 5) % viralIndianQueries.size]
        queryCursor++

        coroutineScope {
            // 1. Official FEshorts browse via native InnerTube client
            val feShortsDef = async {
                withTimeoutOrNull(4_500L) {
                    runCatching {
                        val payload = if (feTokenSnapshot != null) {
                            JSONObject().put("continuation", feTokenSnapshot)
                        } else {
                            JSONObject().put("browseId", "FEshorts")
                        }
                        val root = InnerTube.postAny("browse", payload)
                        val parsed = InnerTube.parseShorts(root)
                        if (!parsed.next.isNullOrBlank()) {
                            feShortsToken = parsed.next
                        }
                        parsed.videos.filter { isViralVerticalShort(it) }
                    }.getOrDefault(emptyList())
                }.orEmpty()
            }

            // 2. Native InnerTube Shorts pagination
            val nativeShortsDef = async {
                withTimeoutOrNull(4_500L) {
                    runCatching {
                        val page = InnerTube.shorts(tokenSnapshot, blockedIds)
                        if (!page.next.isNullOrBlank()) {
                            innerTubeToken = page.next
                        }
                        page.videos.filter { isViralVerticalShort(it) }
                    }.getOrDefault(emptyList())
                }.orEmpty()
            }

            // 3. Official Reel Watch Sequence from latest unseen Short ID
            val reelSeqDef = async {
                val vid = freshSeed ?: return@async emptyList()
                withTimeoutOrNull(4_000L) {
                    runCatching {
                        val body = JSONObject().put("seedVideoId", vid)
                        val root = InnerTube.postAny("reel/reel_watch_sequence", body)
                        InnerTube.parseShorts(root).videos.filter { isViralVerticalShort(it) }
                    }.getOrDefault(emptyList())
                }.orEmpty()
            }

            // 4. High-view viral Indian Shorts queries (using null page token so search always succeeds)
            val search1Def = async {
                withTimeoutOrNull(4_000L) {
                    runCatching { YouTube.searchPage(q1, null).videos }.getOrDefault(emptyList())
                }.orEmpty().filter { isShortSearchHit(it) }.sortedByDescending { it.views }.take(12)
            }

            val search2Def = async {
                withTimeoutOrNull(4_000L) {
                    runCatching { YouTube.searchPage(q2, null).videos }.getOrDefault(emptyList())
                }.orEmpty().filter { isShortSearchHit(it) }.sortedByDescending { it.views }.take(12)
            }

            val tasteDef = async {
                if (tasteQuery.isNullOrBlank()) return@async emptyList()
                withTimeoutOrNull(3_800L) {
                    runCatching { YouTube.searchPage(tasteQuery, null).videos }.getOrDefault(emptyList())
                }.orEmpty().filter { isShortSearchHit(it) }.sortedByDescending { it.views }.take(8)
            }

            val allFetched = (
                feShortsDef.await() +
                    nativeShortsDef.await() +
                    reelSeqDef.await() +
                    search1Def.await() +
                    search2Def.await() +
                    tasteDef.await()
                )

            val freshMerged = LinkedHashMap<String, VideoItem>()
            allFetched
                .filter { it.id !in blockedIds }
                .sortedByDescending { it.views }
                .let { sorted ->
                    val topViral = sorted.take(16).shuffled()
                    val moreViral = sorted.drop(16).shuffled()
                    (topViral + moreViral).forEach { freshMerged.putIfAbsent(it.id, it) }
                }

            // If user has watched so many Shorts that all fetched ones were in persisted history,
            // trim old history and serve items not in the current active list so screen is never empty
            val finalList = if (freshMerged.isNotEmpty()) {
                freshMerged.values.toList()
            } else {
                clearOldestHalfHistory(context)
                val fallbackMap = LinkedHashMap<String, VideoItem>()
                allFetched
                    .filter { it.id !in exclude }
                    .shuffled()
                    .forEach { fallbackMap.putIfAbsent(it.id, it) }
                fallbackMap.values.toList()
            }

            finalList.forEach { markShown(context, it.id) }
            finalList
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
