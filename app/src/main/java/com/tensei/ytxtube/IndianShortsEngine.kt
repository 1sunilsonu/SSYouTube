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
    private var continuationToken: String? = null
    private var innerTubeNextToken: String? = null
    private var sequenceParams: String? = null
    private var queryCursor = 0

    private val indianShortsQueries = listOf(
        "trending shorts india #shorts",
        "bollywood song shorts #shorts",
        "hindi comedy shorts #shorts",
        "cricket shorts india #shorts",
        "punjabi song shorts #shorts",
        "arijit singh shorts #shorts",
        "rajasthani song shorts #shorts",
        "viral shorts india #shorts",
    )

    fun reset() {
        continuationToken = null
        innerTubeNextToken = null
        sequenceParams = null
    }

    fun preferredShortsMaxHeight(context: Context): Int {
        val saved = context
            .getSharedPreferences("ssyoutube_quality_prefs", Context.MODE_PRIVATE)
            .getInt("default_shorts_height", 1080)
        return if (saved > 0) saved else 1080
    }

    private fun isTrueVerticalShort(v: VideoItem): Boolean {
        if (v.isLive) return false
        val lower = v.title.lowercase()
        val blocked16x9 = listOf(
            "official video", "full video", "full song", "lyrical video",
            "trailer", "teaser", "full movie", "episode", "jukebox",
        )
        if (blocked16x9.any { it in lower }) return false
        if (v.durationSec > 61) return false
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

    private fun parseOnlyVerticalShorts(root: JSONObject, exclude: Set<String>): List<VideoItem> {
        val items = LinkedHashMap<String, VideoItem>()
        root.walk { key, obj ->
            when (key) {
                "reelWatchSequenceEndpoint" -> {
                    obj.optString("sequenceParams").takeIf { it.isNotBlank() }?.let {
                        sequenceParams = it
                    }
                }
                "continuationCommand" -> {
                    obj.optString("token").takeIf { it.isNotBlank() }?.let {
                        continuationToken = it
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
                            views = InnerTube.parseViews(viewsText),
                            uploaded = null,
                        )
                    )
                }
                "reelItemRenderer" -> {
                    val id = obj.optString("videoId").takeIf { it.length == 11 } ?: return@walk
                    if (id in exclude) return@walk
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
                            views = InnerTube.parseViews(obj.text("viewCountText")),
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
        exclude: Set<String>,
        existingVideos: List<VideoItem>,
        seedId: String?,
    ): List<VideoItem> = withContext(Dispatchers.IO) {
        coroutineScope {
            // 1. Official Indian FEshorts browse (with automatic 2-hop continuation follow)
            val feBrowseDef = async {
                withTimeoutOrNull(5_000L) {
                    val payload = if (!continuationToken.isNullOrBlank()) {
                        JSONObject().put("continuation", continuationToken)
                    } else {
                        JSONObject().put("browseId", "FEshorts")
                    }
                    val root = postIndianReelApi("browse", payload) ?: return@withTimeoutOrNull emptyList()
                    var parsed = parseOnlyVerticalShorts(root, exclude)
                    if (parsed.size < 4 && !continuationToken.isNullOrBlank()) {
                        val root2 = postIndianReelApi(
                            "browse",
                            JSONObject().put("continuation", continuationToken),
                        )
                        if (root2 != null) {
                            parsed = parsed + parseOnlyVerticalShorts(root2, exclude)
                        }
                    }
                    parsed
                }.orEmpty()
            }

            // 2. Built-in InnerTube Shorts feed
            val nativeInnerTubeDef = async {
                withTimeoutOrNull(4_500L) {
                    runCatching {
                        val page = InnerTube.shorts(innerTubeNextToken, exclude)
                        innerTubeNextToken = page.next
                        page.videos.filter { it.id !in exclude && isTrueVerticalShort(it) }
                    }.getOrDefault(emptyList())
                }.orEmpty()
            }

            // 3. Seeded Indian Reel Watch Sequence (only using verified Short IDs)
            val seqDef = async {
                withTimeoutOrNull(4_000L) {
                    val activeShortId = existingVideos.randomOrNull()?.id ?: seedId
                    val seq = sequenceParams
                    val payload = when {
                        !seq.isNullOrBlank() -> JSONObject().put("sequenceParams", seq)
                        !activeShortId.isNullOrBlank() && activeShortId.length == 11 ->
                            JSONObject().put("seedVideoId", activeShortId)
                        else -> return@withTimeoutOrNull emptyList()
                    }
                    val root = postIndianReelApi("reel/reel_watch_sequence", payload)
                        ?: return@withTimeoutOrNull emptyList()
                    parseOnlyVerticalShorts(root, exclude)
                }.orEmpty()
            }

            val merged = LinkedHashMap<String, VideoItem>()
            (feBrowseDef.await() + nativeInnerTubeDef.await() + seqDef.await())
                .shuffled()
                .forEach { item ->
                    if (item.id !in exclude && isTrueVerticalShort(item)) {
                        merged.putIfAbsent(item.id, item)
                    }
                }

            // 4. Guaranteed Indian #shorts search fallback so feed is never empty
            if (merged.size < 6) {
                val q1 = indianShortsQueries[queryCursor % indianShortsQueries.size]
                val q2 = indianShortsQueries[(queryCursor + 3) % indianShortsQueries.size]
                queryCursor++

                val s1Def = async {
                    withTimeoutOrNull(4_000L) {
                        runCatching { YouTube.searchPage(q1, null).videos }.getOrDefault(emptyList())
                    }.orEmpty()
                }
                val s2Def = async {
                    withTimeoutOrNull(4_000L) {
                        runCatching { YouTube.searchPage(q2, null).videos }.getOrDefault(emptyList())
                    }.orEmpty()
                }

                (s1Def.await() + s2Def.await())
                    .filter { it.id !in exclude && it.durationSec in 5..60 && isTrueVerticalShort(it) }
                    .shuffled()
                    .forEach { merged.putIfAbsent(it.id, it) }
            }

            merged.values.toList()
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
