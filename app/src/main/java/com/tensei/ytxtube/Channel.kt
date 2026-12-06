package com.tensei.ytxtube

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

val LocalChannelOpener = staticCompositionLocalOf<(String) -> Unit> { {} }

internal fun normalizeChannelUrl(raw: String): String {
    val trimmed = raw.trim()
    return when {
        trimmed.startsWith("http://") || trimmed.startsWith("https://") ->
            trimmed.replace("https://music.youtube.com/", "https://www.youtube.com/")
        trimmed.startsWith("@") -> "https://www.youtube.com/$trimmed"
        trimmed.startsWith("UC") && !trimmed.contains('/') -> "https://www.youtube.com/channel/$trimmed"
        trimmed.startsWith("/") -> "https://www.youtube.com$trimmed"
        else -> "https://www.youtube.com/$trimmed"
    }
}

enum class ChannelTab(val label: String) {
    Videos("Videos"),
    Shorts("Shorts"),
    Live("Live"),
    Community("Community"),
}

enum class ChannelVideoSort(val label: String) {
    Latest("Latest"),
    Popular("Popular"),
    Oldest("Oldest"),
}

@Stable
class ChannelState(rawUrl: String, private val scope: CoroutineScope) {
    val url: String = normalizeChannelUrl(rawUrl)

    var details by mutableStateOf<ChannelDetails?>(null)
        private set
    var videos by mutableStateOf<List<VideoItem>>(emptyList())
        private set
    var loading by mutableStateOf(true)
        private set
    var refreshing by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var subscribed by mutableStateOf<Boolean?>(null)
        private set
    var activeTab by mutableStateOf(ChannelTab.Videos)
        private set
    var sort by mutableStateOf(ChannelVideoSort.Latest)
        private set
    var liveVideos by mutableStateOf<List<VideoItem>>(emptyList())
        private set
    var liveLoading by mutableStateOf(false)
        private set
    var shorts by mutableStateOf<List<VideoItem>>(emptyList())
        private set
    var shortsLoading by mutableStateOf(false)
        private set
    var communityPosts by mutableStateOf<List<CommunityPost>>(emptyList())
        private set
    var communityLoading by mutableStateOf(false)
        private set

    private var next: String? = null
    private var shortsNext: String? = null
    val hasMore get() = next != null

    val sortedVideos: List<VideoItem>
        get() = when (sort) {
            ChannelVideoSort.Latest -> videos
            ChannelVideoSort.Popular -> videos.sortedByDescending { it.views }
            ChannelVideoSort.Oldest -> videos.asReversed()
        }

    init { load() }

    fun selectSort(nextSort: ChannelVideoSort) {
        sort = nextSort
    }

    fun selectTab(tab: ChannelTab) {
        activeTab = tab
        when (tab) {
            ChannelTab.Shorts -> if (shorts.isEmpty() && !shortsLoading) loadShorts()
            ChannelTab.Live -> if (liveVideos.isEmpty() && !liveLoading) loadLive()
            ChannelTab.Community -> if (communityPosts.isEmpty() && !communityLoading) loadCommunity()
            ChannelTab.Videos -> {}
        }
    }

    fun refresh() {
        if (refreshing) return
        refreshing = true
        scope.launch {
            runCatching { YouTube.channel(url) }
                .onSuccess { base ->
                    var d = base
                    details = d
                    if (Account.signedIn) launch { subscribed = runCatching { InnerTube.channelSubscribed(d.id) }.getOrNull() }
                    runCatching { YouTube.channelVideos(d, null) }
                        .onSuccess { p ->
                            videos = p.videos.distinctBy { it.id }
                            next = p.next
                            p.channelHeader?.let { d = d.withHeader(it) }
                            details = d
                            StreamCache.prefetchAll(videos.take(2).map { it.id })
                        }
                    when (activeTab) {
                        ChannelTab.Shorts -> loadShorts()
                        ChannelTab.Live -> loadLive()
                        ChannelTab.Community -> loadCommunity()
                        ChannelTab.Videos -> {}
                    }
                }
            refreshing = false
        }
    }

    fun load() {
        loading = true
        error = null
        scope.launch {
            runCatching { YouTube.channel(url) }
                .onSuccess { base ->
                    var d = base
                    details = d
                    if (Account.signedIn) launch { subscribed = runCatching { InnerTube.channelSubscribed(d.id) }.getOrNull() }
                    runCatching { YouTube.channelVideos(d, null) }
                        .onSuccess { p ->
                            videos = p.videos.distinctBy { it.id }
                            next = p.next
                            p.channelHeader?.let { d = d.withHeader(it) }
                            details = d
                            StreamCache.prefetchAll(videos.take(2).map { it.id })
                        }
                        .onFailure {
                            details = d
                            error = YouTube.friendlyError(it)
                        }
                }
                .onFailure { error = YouTube.friendlyError(it) }
            loading = false
        }
    }

    fun loadLive() {
        val d = details ?: return
        liveLoading = true
        scope.launch {
            runCatching { YouTube.channelLive(d, null) }
                .onSuccess { p ->
                    liveVideos = p.videos.ifEmpty { videos.filter { it.isLive } }.distinctBy { it.id }
                }
                .onFailure {
                    liveVideos = videos.filter { it.isLive }.distinctBy { it.id }
                }
            liveLoading = false
        }
    }

    fun loadShorts() {
        val d = details ?: return
        if (shortsLoading) return
        shortsLoading = true
        scope.launch {
            runCatching { YouTube.channelShorts(d, null) }
                .onSuccess { p ->
                    shorts = p.videos.distinctBy { it.id }
                    shortsNext = p.next
                    StreamCache.prefetchAll(shorts.take(2).map { it.id })
                }
            shortsLoading = false
        }
    }

    fun loadMoreShorts() {
        val d = details ?: return
        val page = shortsNext ?: return
        if (shortsLoading) return
        shortsLoading = true
        scope.launch {
            runCatching { YouTube.channelShorts(d, page) }
                .onSuccess { p ->
                    val seen = shorts.mapTo(HashSet()) { it.id }
                    shorts = shorts + p.videos.filter { seen.add(it.id) }
                    shortsNext = p.next
                }
            shortsLoading = false
        }
    }

    fun loadCommunity() {
        val d = details ?: return
        communityLoading = true
        scope.launch {
            runCatching { YouTube.channelCommunity(d, null) }
                .onSuccess { p ->
                    communityPosts = p.posts.distinctBy { it.id }
                }
                .onFailure {
                    communityPosts = emptyList()
                }
            communityLoading = false
        }
    }

    fun loadMore() {
        val d = details ?: return
        val page = next ?: return
        if (loading) return
        loading = true
        scope.launch {
            runCatching { YouTube.channelVideos(d, page) }
                .onSuccess { p ->
                    val seen = videos.mapTo(HashSet()) { it.id }
                    videos = videos + p.videos.filter { seen.add(it.id) }
                    next = p.next
                }
            loading = false
        }
    }

    fun toggleSubscribe(onError: (String) -> Unit) {
        val id = details?.id ?: return
        val before = subscribed ?: return
        subscribed = !before
        scope.launch {
            runCatching { InnerTube.setSubscribed(id, !before) }
                .onFailure { subscribed = before; onError("Couldn't update your subscription.") }
        }
    }
}

@Composable
fun ChannelTabStrip(selected: ChannelTab, onSelect: (ChannelTab) -> Unit, modifier: Modifier = Modifier) {
    val entries = ChannelTab.entries
    val selectedIndex = entries.indexOf(selected).coerceAtLeast(0)
    // Use null backdrop inside LazyColumn items to avoid nested layerBackdrop GPU crash
    LiquidGlassSliderTabs(
        options = entries.map { it.label },
        selectedIndex = selectedIndex,
        onSelect = { idx -> entries.getOrNull(idx)?.let(onSelect) },
        backdrop = null,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        height = 40.dp,
        fontSize = 12.5.sp,
        accentSelectedText = true,
    )
}

@Composable
private fun ChannelSortStrip(selected: ChannelVideoSort, onSelect: (ChannelVideoSort) -> Unit) {
    val entries = ChannelVideoSort.entries
    val selectedIndex = entries.indexOf(selected).coerceAtLeast(0)
    LiquidGlassSliderTabs(
        options = entries.map { it.label },
        selectedIndex = selectedIndex,
        onSelect = { idx -> entries.getOrNull(idx)?.let(onSelect) },
        backdrop = null,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        height = 34.dp,
        fontSize = 11.5.sp,
        accentSelectedText = true,
    )
}

@Composable
fun ChannelScreen(
    state: ChannelState,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onOpen: (VideoItem) -> Unit,
    onOpenShort: (VideoItem) -> Unit,
    onMessage: (String) -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val videosListState = rememberLazyListState()
    val shortsListState = rememberLazyListState()
    val liveListState = rememberLazyListState()
    val communityListState = rememberLazyListState()
    val list = when (state.activeTab) {
        ChannelTab.Videos -> videosListState
        ChannelTab.Shorts -> shortsListState
        ChannelTab.Live -> liveListState
        ChannelTab.Community -> communityListState
    }

    val nearEnd by remember(list) {
        derivedStateOf { (list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= list.layoutInfo.totalItemsCount - 4 }
    }
    LaunchedEffect(nearEnd, state.activeTab, state.videos.size, state.shorts.size) {
        if (!nearEnd) return@LaunchedEffect
        when (state.activeTab) {
            ChannelTab.Videos -> if (state.videos.isNotEmpty() && state.sort == ChannelVideoSort.Latest) state.loadMore()
            ChannelTab.Shorts -> if (state.shorts.isNotEmpty()) state.loadMoreShorts()
            else -> {}
        }
    }
    Box(Modifier.fillMaxSize().background(c.surface)) {
        CollapsingHeaderLayout(
            header = {
                BackScreenHeader(onBack = onBack) {
                    ChannelNameWithBadge(
                        state.details?.name.orEmpty(),
                        verified = state.details?.verified == true,
                        modifier = Modifier.weight(1f),
                        fontSize = 22.sp,
                        maxLines = 1,
                        letterSpacing = (-0.6).sp,
                    )
                }
            },
        ) { top ->
            val d = state.details
            when {
                d == null && state.error != null -> Box(Modifier.padding(top = top)) {
                    EmptyState(
                        Icons.Rounded.CloudOff, "Couldn't load this channel", state.error.orEmpty(),
                        action = { PillButton("Try again", state::load) },
                    )
                }
                d == null -> Box(Modifier.fillMaxWidth().padding(top = top + 60.dp), Alignment.Center) {
                    CircularProgressIndicator(color = c.primary, strokeWidth = 4.dp, modifier = Modifier.size(36.dp))
                }
                else -> PullToRefresh(
                    enabled = true,
                    refreshing = state.refreshing,
                    onRefresh = state::refresh,
                    topPadding = top,
                ) {
                    LazyColumn(state = list, contentPadding = contentPadding.withTop(top)) {
                        item(key = "header") {
                            AnimatedVisibility(
                                visible = true,
                                enter = fadeIn(tween(220, easing = Motion.Emphasized)) +
                                    slideInVertically(tween(260, easing = Motion.Emphasized)) { it / 8 },
                            ) {
                                Column(Modifier.padding(horizontal = 16.dp)) {
                                    if (d.banner != null) {
                                        Thumbnail(d.banner, Modifier.fillMaxWidth().aspectRatio(5.6f), radius = 12)
                                        Spacer(Modifier.height(16.dp))
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        ChannelAvatar(d.avatar, d.name, size = 76)
                                        Spacer(Modifier.width(14.dp))
                                        Column(Modifier.weight(1f)) {
                                            ChannelNameWithBadge(d.name, verified = d.verified, maxLines = 2)
                                            d.handle?.let { handle ->
                                                Spacer(Modifier.height(2.dp))
                                                Text("@$handle", color = c.onSurfaceVariant, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                            channelStatLine(d.subscribers, d.videoCount).takeIf { it.isNotBlank() }?.let { stats ->
                                                Text(stats, color = c.onSurfaceVariant, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                            }
                                        }
                                    }
                                    state.subscribed?.let { subscribed ->
                                        Spacer(Modifier.height(14.dp))
                                        ChannelSubscribeButton(subscribed) { state.toggleSubscribe(onMessage) }
                                    }
                                    if (d.description.isNotBlank()) {
                                        Spacer(Modifier.height(12.dp))
                                        Text(d.description, color = c.onSurfaceVariant, fontSize = 13.5.sp, lineHeight = 19.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                        item(key = "tabs") {
                            ChannelTabStrip(selected = state.activeTab, onSelect = { state.selectTab(it) })
                        }
                        when (state.activeTab) {
                            ChannelTab.Videos -> {
                                if (state.videos.size > 1) {
                                    item(key = "sort") {
                                        ChannelSortStrip(selected = state.sort, onSelect = { state.selectSort(it) })
                                    }
                                }
                                itemsIndexed(state.sortedVideos, key = { idx, video -> "cv_${idx}_${video.id}" }) { _, video ->
                                    VideoCard(video, onClick = { onOpen(video) })
                                }
                                if (state.loading || (state.hasMore && state.sort == ChannelVideoSort.Latest)) item(key = "cv_loader") {
                                    Box(Modifier.fillMaxWidth().padding(28.dp), Alignment.Center) {
                                        CircularProgressIndicator(color = c.primary, strokeWidth = 4.dp, modifier = Modifier.size(32.dp))
                                    }
                                }
                            }
                            ChannelTab.Shorts -> {
                                if (state.shortsLoading && state.shorts.isEmpty()) {
                                    item(key = "cs_loader_init") {
                                        Box(Modifier.fillMaxWidth().padding(48.dp), Alignment.Center) {
                                            CircularProgressIndicator(color = c.primary, strokeWidth = 4.dp, modifier = Modifier.size(32.dp))
                                        }
                                    }
                                } else if (state.shorts.isEmpty()) {
                                    item(key = "cs_empty") {
                                        EmptyState(
                                            Icons.Rounded.CloudOff,
                                            "No Shorts yet",
                                            "This channel hasn't posted any Shorts.",
                                        )
                                    }
                                } else {
                                    val chunkedShorts = state.shorts.chunked(3)
                                    itemsIndexed(chunkedShorts, key = { idx, row -> "cs_row_${idx}_${row.first().id}" }) { _, row ->
                                        ShortsRow(row, onOpenShort)
                                    }
                                    if (state.shortsLoading) item(key = "cs_loader_more") {
                                        Box(Modifier.fillMaxWidth().padding(28.dp), Alignment.Center) {
                                            CircularProgressIndicator(color = c.primary, strokeWidth = 4.dp, modifier = Modifier.size(32.dp))
                                        }
                                    }
                                }
                            }
                            ChannelTab.Live -> {
                                if (state.liveLoading) {
                                    item(key = "cl_loader") {
                                        Box(Modifier.fillMaxWidth().padding(48.dp), Alignment.Center) {
                                            CircularProgressIndicator(color = c.primary, strokeWidth = 4.dp, modifier = Modifier.size(32.dp))
                                        }
                                    }
                                } else if (state.liveVideos.isEmpty()) {
                                    item(key = "cl_empty") {
                                        EmptyState(
                                            Icons.Rounded.CloudOff,
                                            "No live streams",
                                            "This channel has no active live streams or past live broadcasts.",
                                        )
                                    }
                                } else {
                                    itemsIndexed(state.liveVideos, key = { idx, video -> "cl_${idx}_${video.id}" }) { _, video ->
                                        VideoCard(video, onClick = { onOpen(video) })
                                    }
                                }
                            }
                            ChannelTab.Community -> {
                                if (state.communityLoading) {
                                    item(key = "cc_loader") {
                                        Box(Modifier.fillMaxWidth().padding(48.dp), Alignment.Center) {
                                            CircularProgressIndicator(color = c.primary, strokeWidth = 4.dp, modifier = Modifier.size(32.dp))
                                        }
                                    }
                                } else if (state.communityPosts.isEmpty()) {
                                    item(key = "cc_empty") {
                                        EmptyState(
                                            Icons.Rounded.CloudOff,
                                            "No community posts",
                                            "This channel hasn't posted anything to their community tab yet.",
                                        )
                                    }
                                } else {
                                    itemsIndexed(state.communityPosts, key = { idx, post -> "cc_${idx}_${post.id}" }) { _, post ->
                                        CommunityCard(post)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelSubscribeButton(subscribed: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val container by animateColorAsState(
        targetValue = if (subscribed) c.secondaryContainer else c.onSurface,
        animationSpec = tween(220, easing = Motion.Emphasized),
        label = "subscribeContainer",
    )
    val content by animateColorAsState(
        targetValue = if (subscribed) c.onSecondaryContainer else c.surface,
        animationSpec = tween(220, easing = Motion.Emphasized),
        label = "subscribeContent",
    )
    Row(
        Modifier
            .squishOn(subscribed)
            .fillMaxWidth()
            .height(46.dp)
            .pressable(onClick = onClick)
            .clip(CircleShape)
            .background(container),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (subscribed) {
            FlourishIcon(Icons.Rounded.NotificationsActive, null, active = true, kind = Flourish.Ring, tint = content, size = 18.dp)
            Spacer(Modifier.width(6.dp))
        }
        Text(if (subscribed) I18n.t("subscribed", "Subscribed") else I18n.t("subscribe", "Subscribe"), color = content, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
    }
}

@Composable
private fun ShortsRow(row: List<VideoItem>, onOpen: (VideoItem) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        row.forEach { video -> ShortTile(video, Modifier.weight(1f), onOpen) }
        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
    }
}

@Composable
private fun ShortTile(video: VideoItem, modifier: Modifier, onOpen: (VideoItem) -> Unit) {
    Box(
        modifier
            .fillMaxWidth()
            .aspectRatio(9f / 16f)
            .clip(RoundedCornerShape(14.dp))
            .pressable(pressedScale = 0.95f) { onOpen(video) },
    ) {
        Thumbnail(video.thumbnail, Modifier.fillMaxSize(), radius = 0, videoId = video.id)
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.5f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.78f),
                    ),
                ),
        )
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .padding(9.dp),
        ) {
            Text(
                video.title,
                color = Color.White,
                fontSize = 12.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            video.views.takeIf { it > 0 }?.let {
                Spacer(Modifier.height(3.dp))
                Text(
                    "${formatCount(it)} views",
                    color = Color.White.copy(alpha = 0.82f),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}
