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
            val fetched = runCatching { YouTube.searchSuggestions(text) }.getOrNull()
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
        SearchHistory.add(q)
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
                    var combined = page.items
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
                    // MeeTube optimization: warm top 2 playable results for instant click-to-play
                    StreamCache.prefetchAll(
                        combined.filterIsInstance<YouTube.SearchResult.Video>().take(2).map { it.item.id },
                    )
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

    LaunchedEffect(Unit) { SearchHistory.init(context) }
    fun showSearchKeyboard() {
        scope.launch {
            delay(80)
            runCatching { searchFocus.requestFocus() }
            keyboard?.show()
        }
    }
    LaunchedEffect(Unit) { showSearchKeyboard() }

    fun submit(explicitQuery: String? = null) {
        focus.clearFocus(force = true)
        keyboard?.hide()
        view.postDelayed({
            view.context.getSystemService(InputMethodManager::class.java)
                ?.hideSoftInputFromWindow(view.windowToken, 0)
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
                        LiquidGlassSliderTabs(
                            options = filters.map { it.label },
                            selectedIndex = selectedIndex,
                            onSelect = { idx ->
                                filters.getOrNull(idx)?.let { picked ->
                                    state.selectFilter(picked)
                                }
                            },
                            backdrop = LocalGlassBackdrop.current,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            height = 38.dp,
                            fontSize = 11.5.sp,
                            accentSelectedText = true,
                        )
                    }
                }
            },
        ) { top ->
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.padding(top = if (!draft && state.results.isNotEmpty() && state.error == null) 0.dp else top)) {
                    when {
                        draft -> {
                            val matchingHistory = SearchHistory.queries.filter {
                                it.contains(state.query.trim(), ignoreCase = true)
                            }
                            val nonHistorySuggestions = state.suggestions.filterNot { s ->
                                matchingHistory.any { it.equals(s, ignoreCase = true) }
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
                                    items(matchingHistory, key = { "hist-$it" }) { query ->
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
                                    items(nonHistorySuggestions, key = { "sug-$it" }) { suggestion ->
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
                            val history = SearchHistory.queries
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
                                    items(history, key = { "hist-$it" }) { query ->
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
                            val list = rememberScrollToTop(scrollToTop)
                            LaunchedEffect(state.generation, state.filter) { list.scrollToItem(0) }
                            LazyColumn(state = list, contentPadding = contentPadding.withTop(top)) {
                                items(state.results, key = { it.key }) { result ->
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
                                                        val first = YouTube.firstPlaylistVideo(result.url)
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
                                    item(key = "load-more-${state.results.size}") {
                                        LaunchedEffect(state.results.size, state.hasMore) {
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
                    .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.78f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.PlaylistPlay,
                    contentDescription = null,
                    tint = androidx.compose.ui.graphics.Color.White,
                    modifier = Modifier.size(14.dp),
                )
                if (playlist.videoCount > 0) {
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = "${playlist.videoCount}",
                        color = androidx.compose.ui.graphics.Color.White,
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
