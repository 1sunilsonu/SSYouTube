package com.tensei.ytxtube

import android.content.Context
import android.view.inputmethod.InputMethodManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.WatchLater
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
private fun isDarkScreensTheme(): Boolean =
    isSystemInDarkTheme() || ThemeSettings.mode == "dark" || ThemeSettings.mode == "amoled"

@Composable
private fun AnonHomeBanner(onSignIn: () -> Unit, onSearch: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val dark = isDarkScreensTheme()
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .clip(shape)
            .background(if (dark) Color(0xFF171C26) else c.surfaceContainerLow)
            .border(1.dp, c.onSurface.copy(alpha = if (dark) 0.12f else 0.06f), shape)
            .clickable(onClick = onSignIn)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(c.primary.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.AccountCircle, contentDescription = null, tint = c.primary, modifier = Modifier.size(24.dp))
        }
        Column(Modifier.weight(1f)) {
            Text("Sign in for recommendations", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = c.onSurface)
            Text("Showing popular videos · Tap to personalise", color = c.onSurfaceVariant, fontSize = 12.sp)
        }
    }
}

enum class HomeFilter(val raw: String) {
    All("All"),
    Today("Today"),
    Videos("Videos"),
    Subscribed("Subscribed"),
    Live("Live");

    val label: String get() = when (this) {
        All -> I18n.t("filter_all", "All")
        Today -> I18n.t("filter_today", "Today")
        Videos -> I18n.t("filter_videos", "Videos")
        Subscribed -> I18n.t("filter_subscribed", "Subscribed")
        Live -> I18n.t("filter_live", "Live")
    }
}

@Composable
fun HomeFilterChips(
    selected: HomeFilter,
    onSelect: (HomeFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    val entries = HomeFilter.entries
    val selectedIndex = entries.indexOf(selected).coerceAtLeast(0)
    val dark = isDarkScreensTheme()
    val pillShape = CircleShape
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .then(
                if (dark) {
                    Modifier
                        .clip(pillShape)
                        .background(Color(0xFF191F2C).copy(alpha = 0.90f))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), pillShape)
                } else {
                    Modifier
                }
            ),
    ) {
        LiquidGlassSliderTabs(
            options = entries.map { it.label },
            selectedIndex = selectedIndex,
            onSelect = { idx -> entries.getOrNull(idx)?.let(onSelect) },
            backdrop = LocalGlassBackdrop.current,
            modifier = Modifier.fillMaxWidth(),
            height = 38.dp,
            fontSize = 11.5.sp,
            accentSelectedText = true,
        )
    }
}

@Composable
fun HomeScreen(
    lib: LibraryData,
    contentPadding: PaddingValues,
    onOpen: (VideoItem) -> Unit,
    onSearch: () -> Unit,
    onSignIn: () -> Unit,
    onAccount: () -> Unit,
    scrollToTop: Int = 0,
) {
    val signedIn = Account.signedIn
    val c = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var activeFilter by remember { mutableStateOf(HomeFilter.All) }

    var liveVideos by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    var liveLoading by remember { mutableStateOf(false) }
    var liveRefreshing by remember { mutableStateOf(false) }
    var liveLoadingMore by remember { mutableStateOf(false) }
    var liveNextToken by remember { mutableStateOf<String?>(null) }
    var liveError by remember { mutableStateOf<String?>(null) }

    fun loadLive(refresh: Boolean = false) {
        if (liveLoading || liveRefreshing) return
        if (refresh) liveRefreshing = true else liveLoading = true
        liveError = null
        scope.launch {
            runCatching { YouTube.liveFeed() }
                .onSuccess { page ->
                    liveVideos = page.videos.distinctBy { it.id }
                    liveNextToken = page.next
                }
                .onFailure { err ->
                    if (liveVideos.isEmpty()) {
                        liveError = YouTube.friendlyError(err)
                    }
                }
            liveLoading = false
            liveRefreshing = false
        }
    }

    fun loadMoreLive() {
        val token = liveNextToken
        if (token.isNullOrBlank() || liveLoading || liveLoadingMore) return
        liveLoadingMore = true
        scope.launch {
            runCatching { YouTube.liveFeed(token) }
                .onSuccess { page ->
                    val seen = liveVideos.mapTo(HashSet()) { it.id }
                    liveVideos = liveVideos + page.videos.filter { seen.add(it.id) }
                    liveNextToken = page.next
                }
            liveLoadingMore = false
        }
    }

    LaunchedEffect(signedIn) {
        if (lib.home.videos.isEmpty()) lib.home.ensureLoaded()
        if (signedIn && lib.channels.isEmpty()) lib.loadChannels()
    }
    LaunchedEffect(activeFilter) {
        if (activeFilter == HomeFilter.Subscribed && lib.channels.isEmpty()) {
            lib.loadChannels()
        }
        if (activeFilter == HomeFilter.Live && liveVideos.isEmpty() && !liveLoading) {
            loadLive(refresh = false)
        }
    }

    val combinedLiveVideos = remember(liveVideos, lib.home.videos) {
        val homeLive = lib.home.videos.filter { it.isLive }
        if (homeLive.isEmpty()) liveVideos.distinctBy { it.id }
        else {
            val seen = HashSet<String>()
            (homeLive + liveVideos).filter { seen.add(it.id) }
        }
    }

    val filteredVideos = remember(lib.home.videos, activeFilter, lib.channels) {
        when (activeFilter) {
            HomeFilter.All -> null
            HomeFilter.Today -> lib.home.videos.filter {
                val up = it.uploaded?.lowercase().orEmpty()
                up.contains("hour") || up.contains("minute") || up.contains("second") || up.contains("just now") || up.contains("1 day") || up == "today"
            }
            HomeFilter.Videos -> lib.home.videos.filter { !it.isLive }
            HomeFilter.Subscribed -> {
                val channelNames = lib.channels.map { it.name.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
                val channelIds = lib.channels.map { it.id.trim() }.filter { it.isNotBlank() }.toSet()
                lib.home.videos.filter { video ->
                    val vidId = video.channelId()
                    val author = video.channel.trim().lowercase()
                    (vidId != null && channelIds.contains(vidId)) ||
                        channelNames.contains(author) ||
                        lib.channels.any { video.fromChannel(it) }
                }
            }
            HomeFilter.Live -> emptyList()
        }
    }

    CollapsingHeaderLayout(
        resetKey = scrollToTop to (lib.home.generation to activeFilter),
        header = {
            Column(Modifier.fillMaxWidth()) {
                ScreenHeader(title = "SSYoutube", brandMark = true) { HeaderActions(onSearch, onAccount) }
                HomeFilterChips(selected = activeFilter, onSelect = { activeFilter = it })
            }
        },
    ) { top ->
        when {
            activeFilter == HomeFilter.Live -> {
                when {
                    liveLoading && combinedLiveVideos.isEmpty() -> {
                        Box(Modifier.fillMaxSize().padding(top = top), Alignment.Center) {
                            CircularProgressIndicator(
                                color = c.primary,
                                strokeWidth = 4.dp,
                                modifier = Modifier.size(36.dp),
                            )
                        }
                    }
                    liveError != null && combinedLiveVideos.isEmpty() -> {
                        Box(Modifier.fillMaxSize().padding(contentPadding.withTop(top))) {
                            EmptyState(
                                icon = Icons.Rounded.CloudOff,
                                title = "Live streams didn't load",
                                body = liveError.orEmpty(),
                                action = { PillButton("Try again", { loadLive(refresh = false) }) },
                            )
                        }
                    }
                    combinedLiveVideos.isEmpty() -> {
                        Box(Modifier.fillMaxSize().padding(contentPadding.withTop(top))) {
                            EmptyState(
                                icon = Icons.Rounded.LiveTv,
                                title = "No live videos",
                                body = "There are no live streams available right now.",
                                action = { PillButton("Refresh", { loadLive(refresh = false) }) },
                            )
                        }
                    }
                    else -> {
                        val liveListState = rememberScrollToTop(scrollToTop)
                        PullToRefresh(
                            enabled = true,
                            refreshing = liveRefreshing,
                            onRefresh = { loadLive(refresh = true) },
                            topPadding = top,
                        ) {
                            LazyColumn(
                                state = liveListState,
                                contentPadding = contentPadding.withTop(top),
                            ) {
                                items(combinedLiveVideos, key = { "live-" + it.id }) { video ->
                                    VideoCard(video, onClick = { onOpen(video) })
                                }
                                if (!liveNextToken.isNullOrBlank() || liveLoadingMore) {
                                    item(key = "live-load-more-${combinedLiveVideos.size}") {
                                        LaunchedEffect(combinedLiveVideos.size, liveNextToken) {
                                            if (!liveNextToken.isNullOrBlank() && !liveLoadingMore) {
                                                loadMoreLive()
                                            }
                                        }
                                        Box(
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            CircularProgressIndicator(
                                                color = c.primary,
                                                strokeWidth = 3.dp,
                                                modifier = Modifier.size(26.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            filteredVideos != null && filteredVideos.isEmpty() && !lib.home.loading -> {
                Box(Modifier.fillMaxSize().padding(contentPadding.withTop(top))) {
                    EmptyState(
                        icon = if (activeFilter == HomeFilter.Subscribed) Icons.Rounded.Subscriptions else Icons.Rounded.TravelExplore,
                        title = "No ${activeFilter.label.lowercase()} videos",
                        body = if (activeFilter == HomeFilter.Subscribed)
                            "No videos from your subscribed channels were found in the current home feed."
                        else
                            "There are no ${activeFilter.label.lowercase()} videos in your home feed right now.",
                        action = { PillButton(I18n.t("show_all", "Show all"), { activeFilter = HomeFilter.All }) },
                    )
                }
            }
            else -> FeedList(
                feed = lib.home,
                contentPadding = contentPadding.withTop(top),
                onOpen = onOpen,
                scrollToTop = scrollToTop,
                indicatorTop = top,
                videos = filteredVideos,
                filterScrollKey = activeFilter,
                header = {
                    if (!signedIn) {
                        item(key = "anon_banner") {
                            AnonHomeBanner(onSignIn = onSignIn, onSearch = onSearch)
                        }
                    }
                },
            )
        }
    }
}

enum class SubFilter(val label: String) {
    Videos("Videos"),
    Live("Live"),
    Community("Community"),
}

@Composable
fun SubFilterChips(
    selected: SubFilter,
    onSelect: (SubFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    val entries = SubFilter.entries
    val selectedIndex = entries.indexOf(selected).coerceAtLeast(0)
    val dark = isDarkScreensTheme()
    val pillShape = CircleShape
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .then(
                if (dark) {
                    Modifier
                        .clip(pillShape)
                        .background(Color(0xFF191F2C).copy(alpha = 0.90f))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), pillShape)
                } else {
                    Modifier
                }
            ),
    ) {
        LiquidGlassSliderTabs(
            options = entries.map { it.label },
            selectedIndex = selectedIndex,
            onSelect = { idx -> entries.getOrNull(idx)?.let(onSelect) },
            backdrop = LocalGlassBackdrop.current,
            modifier = Modifier.fillMaxWidth(),
            height = 38.dp,
            fontSize = 12.5.sp,
            accentSelectedText = true,
        )
    }
}

@Composable
fun SubscriptionsScreen(
    lib: LibraryData,
    contentPadding: PaddingValues,
    onOpen: (VideoItem) -> Unit,
    onSearch: () -> Unit,
    onSignIn: () -> Unit,
    onAccount: () -> Unit,
    scrollToTop: Int = 0,
    onOpenAllSubscriptions: () -> Unit = {},
) {
    val signedIn = Account.signedIn
    val c = MaterialTheme.colorScheme
    var selectedChannelId by remember { mutableStateOf<String?>(null) }
    var activeSubFilter by remember { mutableStateOf(SubFilter.Videos) }
    var channelCommunityPosts by remember { mutableStateOf<List<CommunityPost>>(emptyList()) }
    var loadingCommunity by remember { mutableStateOf(false) }

    LaunchedEffect(signedIn) {
        if (signedIn) {
            lib.subscriptions.ensureLoaded()
            if (lib.channels.isEmpty()) lib.loadChannels()
        } else {
            selectedChannelId = null
        }
    }
    LaunchedEffect(scrollToTop) { selectedChannelId = null }
    LaunchedEffect(selectedChannelId) {
        activeSubFilter = SubFilter.Videos
        channelCommunityPosts = emptyList()
    }
    val selectedChannel = remember(selectedChannelId, lib.channels) {
        selectedChannelId?.let { id -> lib.channels.find { it.id == id } }
    }
    LaunchedEffect(activeSubFilter, selectedChannelId) {
        if (activeSubFilter == SubFilter.Community && selectedChannel != null && channelCommunityPosts.isEmpty()) {
            loadingCommunity = true
            channelCommunityPosts = runCatching { InnerTube.channelCommunity(selectedChannel.id).posts }.getOrDefault(emptyList())
            loadingCommunity = false
        }
    }
    val channelFiltered = remember(lib.subscriptions.videos, selectedChannel) {
        val ch = selectedChannel ?: return@remember null
        lib.subscriptions.videos.filter { it.fromChannel(ch) }
    }
    val filteredVideos = remember(channelFiltered, lib.subscriptions.videos, activeSubFilter) {
        val base = channelFiltered ?: lib.subscriptions.videos
        when (activeSubFilter) {
            SubFilter.Videos -> if (channelFiltered != null) channelFiltered else null
            SubFilter.Live -> base.filter { it.isLive }
            SubFilter.Community -> null
        }
    }

    CollapsingHeaderLayout(
        resetKey = scrollToTop to listOf(lib.subscriptions.generation, selectedChannelId, lib.channels.size, activeSubFilter),
        header = {
            Column(Modifier.fillMaxWidth()) {
                ScreenHeader(title = I18n.t("subscriptions", "Subscriptions")) { HeaderActions(onSearch, onAccount) }
                if (signedIn && lib.channels.isNotEmpty()) {
                    SubscriptionsChannelStrip(
                        channels = lib.channels,
                        selectedId = selectedChannelId,
                        onSelect = { id -> selectedChannelId = id },
                        onAll = onOpenAllSubscriptions,
                    )
                    SubFilterChips(
                        selected = activeSubFilter,
                        onSelect = { activeSubFilter = it },
                    )
                }
            }
        },
    ) { top ->
        if (signedIn) {
            when {
                activeSubFilter == SubFilter.Community -> {
                    when {
                        selectedChannel == null -> {
                            Box(Modifier.fillMaxSize().padding(contentPadding.withTop(top))) {
                                EmptyState(
                                    icon = Icons.Rounded.Subscriptions,
                                    title = "Community posts",
                                    body = "Select a channel above to read its community posts and updates.",
                                )
                            }
                        }
                        loadingCommunity -> {
                            Box(Modifier.fillMaxWidth().padding(top = top + 60.dp), Alignment.Center) {
                                CircularProgressIndicator(color = c.primary, strokeWidth = 4.dp, modifier = Modifier.size(36.dp))
                            }
                        }
                        channelCommunityPosts.isEmpty() -> {
                            Box(Modifier.fillMaxSize().padding(contentPadding.withTop(top))) {
                                EmptyState(
                                    icon = Icons.Rounded.CloudOff,
                                    title = "No community posts",
                                    body = "No community posts found for ${selectedChannel.name}.",
                                )
                            }
                        }
                        else -> {
                            LazyColumn(contentPadding = contentPadding.withTop(top)) {
                                items(channelCommunityPosts, key = { it.id }) { post ->
                                    CommunityCard(post)
                                }
                            }
                        }
                    }
                }
                activeSubFilter == SubFilter.Live && filteredVideos.isNullOrEmpty() && !lib.subscriptions.loading -> {
                    Box(Modifier.fillMaxSize().padding(contentPadding.withTop(top))) {
                        EmptyState(
                            icon = Icons.Rounded.Subscriptions,
                            title = "No live streams",
                            body = if (selectedChannel != null) "${selectedChannel.name} isn't live right now."
                            else "None of your subscribed channels are live right now.",
                        )
                    }
                }
                selectedChannel != null && filteredVideos.isNullOrEmpty() && !lib.subscriptions.loading -> {
                    Box(Modifier.fillMaxSize().padding(contentPadding.withTop(top))) {
                        EmptyState(
                            icon = Icons.Rounded.Subscriptions,
                            title = "Nothing recent",
                            body = "No new uploads from ${selectedChannel.name} in this feed yet.",
                        )
                    }
                }
                else -> FeedList(
                    lib.subscriptions,
                    contentPadding.withTop(top),
                    onOpen,
                    scrollToTop = scrollToTop,
                    indicatorTop = top,
                    videos = filteredVideos,
                    filterScrollKey = selectedChannelId to activeSubFilter,
                )
            }
        } else {
            LazyColumn(contentPadding = contentPadding.withTop(top)) {
                item {
                    EmptyState(
                        icon = Icons.Rounded.Subscriptions,
                        title = "Your subscriptions",
                        body = "Sign in with Google to see new videos from the channels you follow.",
                        action = { PillButton("Sign in with Google", onSignIn) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SubscriptionsChannelStrip(
    channels: List<ChannelRef>,
    selectedId: String?,
    onSelect: (String?) -> Unit,
    onAll: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 10.dp),
    ) {
        items(channels, key = { it.id }) { ch ->
            val selected = ch.id == selectedId
            Column(
                Modifier
                    .width(68.dp)
                    .pressable { onSelect(if (selected) null else ch.id) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ChannelAvatar(ch.avatar, ch.name, size = 56, selected = selected, ringSlot = true)
                Spacer(Modifier.height(6.dp))
                Text(
                    ch.name,
                    fontSize = 12.sp,
                    color = c.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        item(key = "all_channels_action") {
            Column(
                Modifier
                    .width(68.dp)
                    .pressable(onClick = onAll),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(c.surfaceContainerHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Subscriptions,
                        contentDescription = "All channels",
                        tint = c.onSurface,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "All",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.onSurface,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun AllSubscriptionsScreen(
    channels: List<ChannelRef>,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val openChannel = LocalChannelOpener.current
    Box(Modifier.fillMaxSize().background(c.surface)) {
        Column(Modifier.fillMaxSize()) {
            BackScreenHeader(onBack = onBack) {
                Text(
                    "All subscriptions",
                    modifier = Modifier.weight(1f),
                    fontFamily = RoundedHeavy,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 24.sp,
                    letterSpacing = (-0.8).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            LazyColumn(contentPadding = contentPadding) {
                items(channels, key = { it.id }) { ch ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .pressable(onClick = { openChannel(ch.url) })
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ChannelAvatar(ch.avatar, ch.name, size = 48)
                        Spacer(Modifier.width(14.dp))
                        Text(
                            ch.name,
                            modifier = Modifier.weight(1f),
                            fontWeight = FontWeight.Medium,
                            fontSize = 16.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LibraryScreen(
    lib: LibraryData,
    contentPadding: PaddingValues,
    onOpen: (VideoItem) -> Unit,
    onOpenPlaylist: (PlaylistRef) -> Unit,
    onOpenChannel: (String) -> Unit = {},
    onOpenAllSubscriptions: () -> Unit = {},
    onSearch: () -> Unit,
    onSignIn: () -> Unit,
    onAccount: () -> Unit,
    scrollToTop: Int = 0,
) {
    val context = LocalContext.current
    val c = MaterialTheme.colorScheme
    val signedIn = Account.signedIn
    var showAllHistory by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        runCatching { WatchHistoryStore.init(context) }
    }
    LaunchedEffect(signedIn) {
        if (signedIn) {
            lib.history.ensureLoaded()
            if (lib.playlists.isEmpty()) lib.loadPlaylists()
            if (lib.channels.isEmpty()) lib.loadChannels()
        }
    }

    val mergedHistoryVideos = remember(WatchHistoryStore.entries, lib.history.videos, signedIn) {
        val local = WatchHistoryStore.entries.map { it.video }
        val seen = HashSet<String>()
        if (!signedIn || lib.history.videos.isEmpty()) {
            local.filter { seen.add(it.id) }
        } else {
            (local + lib.history.videos).filter { seen.add(it.id) }
        }
    }

    if (showAllHistory) {
        BackHandler { showAllHistory = false }
        WatchHistoryScreen(
            remoteHistory = if (signedIn) lib.history.videos else emptyList(),
            contentPadding = contentPadding,
            onBack = { showAllHistory = false },
            onOpen = onOpen,
        )
        return
    }

    CollapsingHeaderLayout(
        resetKey = scrollToTop to (lib.history.generation + WatchHistoryStore.entries.size),
        header = { ScreenHeader(title = I18n.t("tab_library", "Library")) { HeaderActions(onSearch, onAccount) } },
    ) { top ->
        PullToRefresh(
            enabled = signedIn,
            refreshing = lib.history.refreshing,
            onRefresh = { lib.history.refresh(); lib.loadPlaylists(); lib.loadChannels() },
            topPadding = top,
        ) {
            LazyColumn(state = rememberScrollToTop(scrollToTop), contentPadding = contentPadding.withTop(top)) {
                item(key = "historyTitle") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 16.dp, top = 16.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = I18n.t("history", "History"),
                            fontFamily = RoundedHeavy,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 21.sp,
                            letterSpacing = (-0.6).sp,
                        )
                        Surface(
                            modifier = Modifier.pressable { showAllHistory = true },
                            shape = CircleShape,
                            color = Color.Transparent,
                            border = BorderStroke(1.dp, c.outlineVariant.copy(alpha = 0.7f)),
                        ) {
                            Text(
                                text = "View all",
                                color = c.onSurface,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.5.sp,
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
                item(key = "history") {
                    when {
                        mergedHistoryVideos.isNotEmpty() -> LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(mergedHistoryVideos.take(25), key = { "h-" + it.id }) { video ->
                                HistoryCard(video) { onOpen(video) }
                            }
                        }
                        signedIn && lib.history.loading -> Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) {
                            CircularProgressIndicator(color = c.primary, strokeWidth = 4.dp, modifier = Modifier.size(28.dp))
                        }
                        else -> Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(c.surfaceContainerLow)
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                        ) {
                            Text(
                                text = if (WatchHistoryStore.paused)
                                    "Watch history is paused. Tap View all to turn it back on."
                                else
                                    "Videos you watch will appear here automatically.",
                                color = c.onSurfaceVariant,
                                fontSize = 13.5.sp,
                            )
                        }
                    }
                }

                if (!signedIn) {
                    item(key = "librarySignInBanner") {
                        Spacer(Modifier.height(14.dp))
                        AnonHomeBanner(onSignIn = onSignIn, onSearch = onSearch)
                    }
                }

                if (signedIn && lib.channels.isNotEmpty()) {
                    item(key = "subscriptionsTitle") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            SectionTitle(I18n.t("subscriptions", "Subscriptions"), modifier = Modifier.padding(0.dp))
                            Text(
                                "All",
                                color = c.primary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onOpenAllSubscriptions() }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                    item(key = "subscriptions") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            items(lib.channels, key = { "sub-" + it.id }) { ch ->
                                Column(
                                    modifier = Modifier
                                        .width(68.dp)
                                        .clickable { ch.url?.let(onOpenChannel) },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    ChannelAvatar(ch.avatar, ch.name, size = 56)
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        ch.name,
                                        fontSize = 12.sp,
                                        color = c.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "playlistsTitle") { SectionTitle("Playlists") }
                val playlistsToShow = if (signedIn) {
                    listOf(
                        PlaylistRef("WL", "Watch later", null, null),
                        PlaylistRef("MDL", "YTX Music Downloads", null, null),
                        PlaylistRef("LL", "Liked videos", null, null),
                    ) + lib.playlists
                } else {
                    listOf(
                        PlaylistRef("MDL", "YTX Music Downloads", null, null),
                    )
                }
                items(playlistsToShow.chunked(2), key = { row -> row.joinToString { it.id } }) { row ->
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { pl -> PlaylistTile(pl, Modifier.weight(1f)) { onOpenPlaylist(pl) } }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryCard(video: VideoItem, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val menu = LocalVideoMenu.current
    Column(
        Modifier
            .width(164.dp)
            .prefetchOnPress(video.id)
            .pressable(pressedScale = 0.97f, onLongClick = { menu(video) }, onClick = onClick),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp)),
        ) {
            Thumbnail(video.thumbnail, Modifier.fillMaxWidth().aspectRatio(16f / 9f), radius = 0, videoId = video.id)
            DurationPill(video.durationSec, Modifier.align(Alignment.BottomEnd).padding(6.dp), small = true, isLive = video.isLive)
            ResumeBar(video.id, Modifier.align(Alignment.BottomStart))
        }
        Spacer(Modifier.height(7.dp))
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = video.title.ifBlank { "Watched video" },
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 16.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (video.channel.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = video.channel,
                        fontSize = 11.5.sp,
                        color = c.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clickable(interactionSource = null, indication = null) { menu(video) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.MoreVert,
                    contentDescription = "Options",
                    tint = c.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

private enum class HistoryDayBucket(val title: String) {
    Today("Today"),
    Yesterday("Yesterday"),
    ThisWeek("This week"),
    Earlier("Earlier"),
}

private fun bucketForTimestamp(watchedAt: Long): HistoryDayBucket {
    if (watchedAt <= 0L) return HistoryDayBucket.Earlier
    val cal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val startOfToday = cal.timeInMillis
    val startOfYesterday = startOfToday - 86_400_000L
    val startOfWeek = startOfToday - 6 * 86_400_000L
    return when {
        watchedAt >= startOfToday -> HistoryDayBucket.Today
        watchedAt >= startOfYesterday -> HistoryDayBucket.Yesterday
        watchedAt >= startOfWeek -> HistoryDayBucket.ThisWeek
        else -> HistoryDayBucket.Earlier
    }
}

@Composable
fun WatchHistoryScreen(
    remoteHistory: List<VideoItem>,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onOpen: (VideoItem) -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val menu = LocalVideoMenu.current
    var searchQuery by remember { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }

    val allEntries = remember(WatchHistoryStore.entries, remoteHistory) {
        val local = WatchHistoryStore.entries
        val seen = HashSet<String>()
        val dedupedLocal = local.filter { seen.add(it.video.id) }
        if (remoteHistory.isEmpty()) dedupedLocal
        else dedupedLocal + remoteHistory.filter { seen.add(it.id) }.map { WatchHistoryEntry(it, 0L) }
    }

    val filteredEntries = remember(allEntries, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) allEntries
        else allEntries.filter {
            it.video.title.contains(q, ignoreCase = true) ||
                it.video.channel.contains(q, ignoreCase = true)
        }
    }

    val grouped = remember(filteredEntries) {
        filteredEntries.groupBy { bucketForTimestamp(it.watchedAt) }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear watch history?", fontWeight = FontWeight.Bold) },
            text = { Text("Your SSYoutube watch history on this device will be cleared.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        WatchHistoryStore.clearAll()
                        confirmClear = false
                    },
                ) {
                    Text("Clear watch history", color = c.primary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    Box(Modifier.fillMaxSize().background(c.surface)) {
        CollapsingHeaderLayout(
            header = {
                Column(Modifier.fillMaxWidth()) {
                    BackScreenHeader(onBack = onBack) {
                        Text(
                            text = "Watch history",
                            modifier = Modifier.weight(1f),
                            fontFamily = RoundedHeavy,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 22.sp,
                            letterSpacing = (-0.6).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (WatchHistoryStore.entries.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .pressable { confirmClear = true },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Rounded.Delete,
                                    contentDescription = "Clear watch history",
                                    tint = c.onSurface,
                                    modifier = Modifier.size(21.dp),
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .pressable { WatchHistoryStore.togglePaused() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (WatchHistoryStore.paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                contentDescription = if (WatchHistoryStore.paused) "Turn on watch history" else "Pause watch history",
                                tint = if (WatchHistoryStore.paused) c.primary else c.onSurface,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .height(42.dp)
                            .clip(CircleShape)
                            .background(c.surfaceContainerHigh)
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = c.onSurfaceVariant, modifier = Modifier.size(19.dp))
                        Spacer(Modifier.width(10.dp))
                        Box(Modifier.weight(1f)) {
                            if (searchQuery.isEmpty()) {
                                Text("Search watch history", color = c.onSurfaceVariant, fontSize = 14.sp)
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                textStyle = TextStyle(color = c.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Medium),
                                cursorBrush = SolidColor(c.primary),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            Box(
                                modifier = Modifier.size(32.dp).pressable { searchQuery = "" },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = c.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            },
        ) { top ->
            if (filteredEntries.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(contentPadding.withTop(top))) {
                    EmptyState(
                        icon = Icons.Rounded.History,
                        title = if (searchQuery.isNotBlank()) "No matching videos" else "No watch history",
                        body = if (searchQuery.isNotBlank())
                            "Nothing in your watch history matched “$searchQuery”."
                        else if (WatchHistoryStore.paused)
                            "Watch history is currently paused."
                        else
                            "Videos and Shorts you watch will show up here.",
                        action = if (WatchHistoryStore.paused) {
                            { PillButton("Turn on watch history", { WatchHistoryStore.togglePaused() }) }
                        } else null,
                    )
                }
            } else {
                LazyColumn(contentPadding = contentPadding.withTop(top)) {
                    if (WatchHistoryStore.paused) {
                        item(key = "paused_banner") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(c.surfaceContainerLow)
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "Watch history is paused",
                                    color = c.onSurfaceVariant,
                                    fontSize = 13.sp,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    "Turn on",
                                    color = c.primary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    modifier = Modifier.pressable { WatchHistoryStore.togglePaused() },
                                )
                            }
                        }
                    }

                    HistoryDayBucket.entries.forEach { bucket ->
                        val bucketItems = grouped[bucket].orEmpty()
                        if (bucketItems.isNotEmpty()) {
                            item(key = "bucket_${bucket.name}") {
                                Text(
                                    text = bucket.title,
                                    fontFamily = RoundedHeavy,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = c.onSurface,
                                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp),
                                )
                            }
                            itemsIndexed(bucketItems, key = { idx, entry -> "wh_${bucket.name}_${idx}_${entry.video.id}" }) { _, entry ->
                                val video = entry.video
                                val meta = remember(video.channel, video.views, video.uploaded, video.isLive) {
                                    metaLine(video.channel, video.views, video.uploaded, video.isLive)
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .prefetchOnPress(video.id)
                                        .pressable(
                                            onLongClick = { menu(video) },
                                            onClick = { onOpen(video) },
                                        )
                                        .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(156.dp)
                                            .clip(RoundedCornerShape(10.dp)),
                                    ) {
                                        Thumbnail(
                                            url = video.thumbnail,
                                            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                                            radius = 0,
                                            videoId = video.id,
                                        )
                                        DurationPill(
                                            seconds = video.durationSec,
                                            modifier = Modifier.align(Alignment.BottomEnd).padding(5.dp),
                                            small = true,
                                            isLive = video.isLive,
                                        )
                                        ResumeBar(video.id, Modifier.align(Alignment.BottomStart))
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = video.title.ifBlank { "Watched video" },
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 14.sp,
                                            lineHeight = 18.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (meta.isNotBlank()) {
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = meta,
                                                color = c.onSurfaceVariant,
                                                fontSize = 12.sp,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clickable(interactionSource = null, indication = null) {
                                                    WatchHistoryStore.remove(video.id)
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                Icons.Rounded.Close,
                                                contentDescription = "Remove from watch history",
                                                tint = c.onSurfaceVariant,
                                                modifier = Modifier.size(17.dp),
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clickable(interactionSource = null, indication = null) { menu(video) },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                Icons.Rounded.MoreVert,
                                                contentDescription = "Options",
                                                tint = c.onSurfaceVariant,
                                                modifier = Modifier.size(17.dp),
                                            )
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
}

@Composable
private fun PlaylistTile(playlist: PlaylistRef, modifier: Modifier, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(26.dp)
    val (icon, tone) = when (playlist.id) {
        "WL" -> Icons.Rounded.WatchLater to c.primaryContainer
        "MDL" -> Icons.Rounded.MusicNote to c.tertiaryContainer
        "LL" -> Icons.Rounded.ThumbUp to c.secondaryContainer
        "DL" -> Icons.Rounded.Download to c.secondaryContainer
        else -> Icons.AutoMirrored.Rounded.PlaylistPlay to c.secondaryContainer
    }
    Column(
        modifier = modifier
            .height(132.dp)
            .pressable(pressedScale = 0.97f, onClick = onClick)
            .clip(shape)
            .background(c.surfaceContainerLow)
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        if (playlist.thumbnail != null) {
            Thumbnail(playlist.thumbnail, Modifier.size(width = 72.dp, height = 44.dp), radius = 12)
        } else {
            Box(Modifier.size(52.dp).clip(CookieShape).background(tone), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = contentColorFor(tone))
            }
        }
        Column {
            Text(playlist.title, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            playlist.subtitle?.let { Text(it, color = c.onSurfaceVariant, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
        }
    }
}

@Composable
fun PlaylistScreen(
    playlist: PlaylistRef,
    feed: FeedState,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onOpen: (VideoItem) -> Unit,
    channelAvatarSeed: Map<String, String?> = emptyMap(),
) {
    LaunchedEffect(playlist.id) { feed.ensureLoaded() }
    val avatarSeed = remember(channelAvatarSeed) { channelAvatarSeed }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        CollapsingHeaderLayout(
            resetKey = feed.generation,
            header = {
                BackScreenHeader(onBack = onBack) {
                    Text(
                        playlist.title,
                        modifier = Modifier.weight(1f),
                        fontFamily = RoundedHeavy, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, letterSpacing = (-0.8).sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            },
        ) { top ->
            if (feed.videos.isEmpty() && !feed.loading && feed.error == null && !feed.hasMore) {
                val icon = if (playlist.id == "DL") Icons.Rounded.Download else Icons.Rounded.VideoLibrary
                val title = if (playlist.id == "DL") "No downloads yet" else "Nothing here yet"
                val body = if (playlist.id == "DL") "Downloaded videos will appear here." else "Videos you add to this playlist will show up here."
                Box(Modifier.padding(top = top)) { EmptyState(icon, title, body) }
            } else {
                FeedList(feed, contentPadding.withTop(top), onOpen, indicatorTop = top, channelAvatarSeed = avatarSeed)
            }
        }
    }
}

@Composable
private fun TextLink(text: String, onClick: () -> Unit) {
    Text(
        text,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 14.sp,
        modifier = Modifier.pressable(onClick = onClick).padding(8.dp),
    )
}

@Stable
class SearchState(private val scope: CoroutineScope) {
    var query by mutableStateOf("")
        private set
    var submitted by mutableStateOf("")
        private set
    var filter by mutableStateOf(YouTube.SearchFilter.All)
        private set
    var results by mutableStateOf<List<YouTube.SearchResult>>(emptyList())
        private set
    var suggestions by mutableStateOf<List<String>>(emptyList())
        private set
    var suggestionsLoading by mutableStateOf(false)
        private set
    var loading by mutableStateOf(false)
        private set
    var loadingMore by mutableStateOf(false)
        private set
    var hasMore by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var generation by mutableStateOf(0)
        private set

    private var job: Job? = null
    private var suggestJob: Job? = null
    private var moreJob: Job? = null
    private var nextPageToken: String? = null
    private var suggestGeneration = 0

    fun reset() {
        job?.cancel()
        suggestJob?.cancel()
        moreJob?.cancel()
        suggestGeneration++
        query = ""
        submitted = ""
        filter = YouTube.SearchFilter.All
        results = emptyList()
        suggestions = emptyList()
        suggestionsLoading = false
        loading = false
        loadingMore = false
        hasMore = false
        nextPageToken = null
        error = null
    }

    fun selectFilter(nextFilter: YouTube.SearchFilter) {
        if (filter == nextFilter) return
        filter = nextFilter
        if (submitted.isNotBlank()) {
            submit(submitted)
        }
    }

    fun updateQuery(text: String) {
        query = text
        suggestJob?.cancel()
        val ticket = ++suggestGeneration
        if (text.isBlank()) {
            suggestions = emptyList()
            suggestionsLoading = false
            if (submitted.isNotEmpty() || results.isNotEmpty() || error != null || loading) {
                submitted = ""
                results = emptyList()
                error = null
                loading = false
                loadingMore = false
                hasMore = false
                nextPageToken = null
                job?.cancel()
                moreJob?.cancel()
            }
            return
        }
        suggestJob = scope.launch {
            delay(200)
            if (ticket != suggestGeneration) return@launch
            suggestionsLoading = true
            val fetched = runCatching { YouTube.searchSuggestions(text) }
                .getOrNull()
                ?.map { it.trim() }
                ?.filter { it.isNotBlank() }
                ?.distinctBy { it.lowercase() }
            if (ticket == suggestGeneration) {
                if (fetched != null) suggestions = fetched
                suggestionsLoading = false
            }
        }
    }

    fun submit(explicitQuery: String? = null) {
        val q = (explicitQuery ?: query).trim()
        if (q.isEmpty()) return
        query = q
        runCatching { SearchHistory.add(q) }
        suggestGeneration++
        suggestJob?.cancel()
        moreJob?.cancel()
        suggestions = emptyList()
        suggestionsLoading = false
        submitted = q
        loading = true
        loadingMore = false
        hasMore = false
        nextPageToken = null
        error = null
        val activeFilter = filter
        job?.cancel()
        job = scope.launch {
            runCatching { YouTube.richSearchPage(q, activeFilter) }
                .onSuccess { page ->
                    var combined = page.items.distinctBy { it.key }
                    var token = page.next
                    if (combined.size < 14 && !token.isNullOrBlank()) {
                        runCatching { YouTube.richSearchPage(q, activeFilter, token) }.onSuccess { p2 ->
                            val seen = combined.mapTo(HashSet()) { it.key }
                            combined = combined + p2.items.filter { seen.add(it.key) }
                            token = p2.next
                        }
                    }
                    results = combined
                    nextPageToken = token
                    hasMore = !token.isNullOrBlank()
                    generation++
                    runCatching {
                        StreamCache.prefetchAll(
                            combined.filterIsInstance<YouTube.SearchResult.Video>().take(2).map { it.item.id },
                        )
                    }
                }
                .onFailure { error = YouTube.friendlyError(it) }
            loading = false
        }
    }

    fun loadMore() {
        val q = submitted
        val token = nextPageToken
        if (q.isBlank() || token.isNullOrBlank() || loading || loadingMore) return
        loadingMore = true
        val activeFilter = filter
        moreJob = scope.launch {
            runCatching { YouTube.richSearchPage(q, activeFilter, token) }
                .onSuccess { page ->
                    val seen = results.mapTo(HashSet()) { it.key }
                    val fresh = page.items.filter { seen.add(it.key) }
                    results = results + fresh
                    nextPageToken = page.next
                    hasMore = !page.next.isNullOrBlank()
                }
            loadingMore = false
        }
    }
}

@Composable
fun SearchScreen(
    state: SearchState,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onOpen: (VideoItem) -> Unit,
    scrollToTop: Int = 0,
) {
    val c = MaterialTheme.colorScheme
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val view = LocalView.current
    val searchFocus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val openChannel = LocalChannelOpener.current

    LaunchedEffect(Unit) { runCatching { SearchHistory.init(context) } }
    fun showSearchKeyboard() {
        scope.launch {
            runCatching {
                withFrameNanos { }
                delay(140)
                searchFocus.requestFocus()
                keyboard?.show()
            }
        }
    }
    LaunchedEffect(Unit) { showSearchKeyboard() }

    fun submit(explicitQuery: String? = null) {
        runCatching { focus.clearFocus(force = true) }
        runCatching { keyboard?.hide() }
        view.postDelayed({
            runCatching {
                val token = view.windowToken ?: return@runCatching
                val imm = view.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.hideSoftInputFromWindow(token, 0)
            }
        }, 120)
        state.submit(explicitQuery)
    }

    val draft = state.query.isNotBlank() &&
        (state.submitted.isEmpty() || state.query.trim() != state.submitted.trim())

    Box(Modifier.fillMaxSize().background(c.surface).overlayTouchBlock()) {
        CollapsingHeaderLayout(
            resetKey = scrollToTop to (state.generation to state.filter),
            header = {
                Column(Modifier.fillMaxWidth()) {
                    BackScreenHeader(onBack = onBack) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(CircleShape)
                                .background(c.surfaceContainerHigh)
                                .padding(start = 16.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Search, null, tint = c.onSurfaceVariant, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(10.dp))
                            Box(Modifier.weight(1f)) {
                                if (state.query.isEmpty()) {
                                    Text(
                                        "Search YouTube",
                                        color = c.onSurfaceVariant,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                                BasicTextField(
                                    value = state.query,
                                    onValueChange = state::updateQuery,
                                    singleLine = true,
                                    textStyle = TextStyle(color = c.onSurface, fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
                                    cursorBrush = SolidColor(c.primary),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(onSearch = { submit() }, onDone = { submit() }),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusRequester(searchFocus)
                                        .onPreviewKeyEvent { e ->
                                            if (e.key == Key.Enter || e.key == Key.NumPadEnter) {
                                                if (e.type == KeyEventType.KeyDown) submit()
                                                true
                                            } else false
                                        },
                                )
                            }
                            if (state.query.isNotEmpty()) {
                                Box(
                                    modifier = Modifier.size(40.dp).pressable {
                                        state.updateQuery("")
                                        showSearchKeyboard()
                                    },
                                    contentAlignment = Alignment.Center,
                                ) { Icon(Icons.Rounded.Close, "Clear", tint = c.onSurfaceVariant, modifier = Modifier.size(20.dp)) }
                            }
                        }
                    }
                    if (!draft && state.submitted.isNotEmpty()) {
                        val filters = YouTube.SearchFilter.entries
                        val selectedIndex = filters.indexOf(state.filter).coerceAtLeast(0)
                        val dark = isDarkScreensTheme()
                        val pillShape = CircleShape
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                                .then(
                                    if (dark) {
                                        Modifier
                                            .clip(pillShape)
                                            .background(Color(0xFF191F2C).copy(alpha = 0.90f))
                                            .border(1.dp, Color.White.copy(alpha = 0.14f), pillShape)
                                    } else {
                                        Modifier
                                    }
                                ),
                        ) {
                            LiquidGlassSliderTabs(
                                options = filters.map { it.label },
                                selectedIndex = selectedIndex,
                                onSelect = { idx ->
                                    filters.getOrNull(idx)?.let { picked ->
                                        state.selectFilter(picked)
                                    }
                                },
                                backdrop = LocalGlassBackdrop.current,
                                modifier = Modifier.fillMaxWidth(),
                                height = 38.dp,
                                fontSize = 11.5.sp,
                                accentSelectedText = true,
                            )
                        }
                    }
                }
            },
        ) { top ->
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.padding(top = if (!draft && state.results.isNotEmpty() && state.error == null) 0.dp else top)) {
                    when {
                        draft -> {
                            val matchingHistory = remember(SearchHistory.queries, state.query) {
                                val trimmed = state.query.trim()
                                SearchHistory.queries
                                    .filter { it.contains(trimmed, ignoreCase = true) }
                                    .distinctBy { it.lowercase() }
                            }
                            val nonHistorySuggestions = remember(state.suggestions, matchingHistory) {
                                state.suggestions
                                    .distinctBy { it.lowercase() }
                                    .filterNot { s -> matchingHistory.any { it.equals(s, ignoreCase = true) } }
                            }

                            if (state.suggestionsLoading && state.suggestions.isEmpty() && matchingHistory.isEmpty()) {
                                Box(Modifier.fillMaxWidth().padding(top = 32.dp), Alignment.Center) {
                                    CircularProgressIndicator(color = c.primary, strokeWidth = 4.dp, modifier = Modifier.size(32.dp))
                                }
                            } else if (state.suggestions.isEmpty() && matchingHistory.isEmpty()) {
                                EmptyState(
                                    icon = Icons.Rounded.Search,
                                    title = "Keep typing",
                                    body = "Suggestions appear as you enter a search.",
                                )
                            } else {
                                LazyColumn(contentPadding = contentPadding) {
                                    itemsIndexed(matchingHistory, key = { idx, q -> "hist-$idx-${q.lowercase()}" }) { _, query ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .pressable { submit(query) }
                                                .padding(start = 20.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(
                                                Icons.Rounded.History,
                                                "Recent search",
                                                tint = c.primary,
                                                modifier = Modifier.size(22.dp),
                                            )
                                            Spacer(Modifier.width(16.dp))
                                            Text(
                                                query,
                                                fontSize = 15.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .size(36.dp)
                                                    .pressable { SearchHistory.remove(query) },
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(Icons.Rounded.Close, "Remove", tint = c.onSurfaceVariant.copy(alpha = 0.7f), modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                    itemsIndexed(nonHistorySuggestions, key = { idx, s -> "sug-$idx-${s.lowercase()}" }) { _, suggestion ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .pressable { submit(suggestion) }
                                                .padding(horizontal = 20.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(
                                                Icons.Rounded.Search,
                                                null,
                                                tint = c.onSurfaceVariant,
                                                modifier = Modifier.size(22.dp),
                                            )
                                            Spacer(Modifier.width(16.dp))
                                            Text(
                                                suggestion,
                                                fontSize = 15.5.sp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        state.loading && state.results.isEmpty() -> Box(Modifier.fillMaxWidth().padding(top = 48.dp), Alignment.Center) {
                            CircularProgressIndicator(color = c.primary, strokeWidth = 4.dp, modifier = Modifier.size(36.dp))
                        }
                        state.error != null -> EmptyState(
                            icon = Icons.Rounded.CloudOff,
                            title = "Search didn't load",
                            body = state.error.orEmpty(),
                            action = { PillButton("Try again", { state.submit() }) },
                        )
                        state.submitted.isEmpty() -> {
                            val history = remember(SearchHistory.queries) {
                                SearchHistory.queries.distinctBy { it.lowercase() }
                            }
                            if (history.isNotEmpty()) {
                                LazyColumn(contentPadding = contentPadding) {
                                    item(key = "historyHeader") {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                "Recent searches",
                                                fontFamily = RoundedHeavy,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 16.sp,
                                                color = c.onSurface,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .pressable { SearchHistory.clear() }
                                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                            ) {
                                                Text(
                                                    "Clear all",
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 12.5.sp,
                                                    color = c.primary,
                                                )
                                            }
                                        }
                                    }
                                    itemsIndexed(history, key = { idx, q -> "hist-empty-$idx-${q.lowercase()}" }) { _, query ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .pressable { submit(query) }
                                                .padding(start = 20.dp, end = 10.dp, top = 7.dp, bottom = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(
                                                Icons.Rounded.History,
                                                null,
                                                tint = c.onSurfaceVariant,
                                                modifier = Modifier.size(22.dp),
                                            )
                                            Spacer(Modifier.width(16.dp))
                                            Text(
                                                query,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .size(36.dp)
                                                    .pressable { SearchHistory.remove(query) },
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(Icons.Rounded.Close, "Remove", tint = c.onSurfaceVariant.copy(alpha = 0.6f), modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            } else {
                                EmptyState(
                                    icon = Icons.Rounded.TravelExplore,
                                    title = "Search YouTube",
                                    body = "Results play straight away, with no ads and no sign-in.",
                                )
                            }
                        }
                        state.results.isEmpty() -> EmptyState(
                            icon = Icons.Rounded.History,
                            title = "Nothing found",
                            body = "No ${state.filter.label.lowercase()} matched “${state.submitted}”.",
                        )
                        else -> {
                            val uniqueResults = remember(state.results) {
                                state.results.distinctBy { it.key }
                            }
                            val list = rememberScrollToTop(scrollToTop)
                            LaunchedEffect(state.generation, state.filter) { list.scrollToItem(0) }
                            LazyColumn(state = list, contentPadding = contentPadding.withTop(top)) {
                                items(uniqueResults, key = { it.key }) { result ->
                                    when (result) {
                                        is YouTube.SearchResult.Video -> {
                                            VideoCard(result.item, onClick = {
                                                val currentQuery = state.submitted.trim().ifEmpty { state.query.trim() }
                                                if (currentQuery.isNotEmpty()) {
                                                    SearchHistory.add(currentQuery)
                                                }
                                                onOpen(result.item)
                                            })
                                        }
                                        is YouTube.SearchResult.Channel -> {
                                            SearchChannelRow(
                                                channel = result,
                                                onClick = { openChannel(result.url) },
                                            )
                                        }
                                        is YouTube.SearchResult.Playlist -> {
                                            SearchPlaylistRow(
                                                playlist = result,
                                                onClick = {
                                                    scope.launch {
                                                        val first = runCatching {
                                                            YouTube.firstPlaylistVideo(result.url)
                                                        }.getOrNull()
                                                        if (first != null) {
                                                            onOpen(first)
                                                        } else {
                                                            android.widget.Toast.makeText(
                                                                context,
                                                                "Couldn't open playlist",
                                                                android.widget.Toast.LENGTH_SHORT,
                                                            ).show()
                                                        }
                                                    }
                                                },
                                            )
                                        }
                                    }
                                }
                                if (state.hasMore || state.loadingMore) {
                                    item(key = "load-more-${uniqueResults.size}") {
                                        LaunchedEffect(uniqueResults.size, state.hasMore) {
                                            if (state.hasMore && !state.loadingMore) state.loadMore()
                                        }
                                        Box(
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            CircularProgressIndicator(
                                                color = c.primary,
                                                strokeWidth = 3.dp,
                                                modifier = Modifier.size(26.dp),
                                            )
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
}

@Composable
private fun SearchChannelRow(
    channel: YouTube.SearchResult.Channel,
    onClick: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChannelAvatar(channel.avatar, channel.name, size = 60)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = channel.name,
                fontWeight = FontWeight.Bold,
                fontSize = 15.5.sp,
                color = c.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (channel.subscribers > 0) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${formatCompactCount(channel.subscribers)} subscribers",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = c.onSurfaceVariant,
                )
            }
            if (channel.description.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = channel.description,
                    fontSize = 12.sp,
                    color = c.onSurfaceVariant.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SearchPlaylistRow(
    playlist: YouTube.SearchResult.Playlist,
    onClick: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(148.dp)
                .aspectRatio(16f / 9f),
        ) {
            Thumbnail(playlist.thumbnail, Modifier.fillMaxSize(), radius = 12)
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.78f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.PlaylistPlay,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp),
                )
                if (playlist.videoCount > 0) {
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = "${playlist.videoCount}",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = playlist.title,
                fontWeight = FontWeight.Bold,
                fontSize = 14.5.sp,
                lineHeight = 19.sp,
                color = c.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (playlist.channel.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = playlist.channel,
                    fontSize = 12.5.sp,
                    color = c.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = if (playlist.videoCount > 0) "Playlist · ${playlist.videoCount} videos" else "Playlist",
                fontSize = 12.sp,
                color = c.onSurfaceVariant.copy(alpha = 0.8f),
            )
        }
    }
}

private fun formatCompactCount(count: Long): String = when {
    count >= 1_000_000_000L -> String.format(java.util.Locale.US, "%.1fB", count / 1_000_000_000.0)
    count >= 1_000_000L -> String.format(java.util.Locale.US, "%.1fM", count / 1_000_000.0)
    count >= 1_000L -> String.format(java.util.Locale.US, "%.1fK", count / 1_000.0)
    else -> count.toString()
}
