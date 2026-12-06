object StreamCache {
    private const val MAX_AGE_MS = 4 * 60 * 60 * 1000L
    private class Entry(val info: StreamInfo, val loadedAt: Long)
    private val entries = ConcurrentHashMap<String, Entry>()

    fun invalidate(id: String) { entries.remove(id) }

    fun invalidateAll() = entries.clear()

    fun get(id: String): StreamInfo? =
        entries[id]?.takeIf { System.currentTimeMillis() - it.loadedAt < MAX_AGE_MS }?.info

    private val inflight = ConcurrentHashMap<String, FutureTask<StreamInfo>>()

    fun getOrLoad(id: String): StreamInfo {
        SessionWarmup.onPlaybackRequested()
        return loadInternal(id, speculative = false)
    }

    /** Used by SessionWarmup on a background thread without cancelling pending warmup gates. */
    fun getSpeculative(id: String): StreamInfo? =
        runCatching { loadInternal(id, speculative = true) }.getOrNull()

    private fun loadInternal(id: String, speculative: Boolean): StreamInfo {
        get(id)?.let { return it }
        val mine = FutureTask {
            try {
                fetchAndCache(id, speculative)
            } catch (t: Throwable) {
                if (t is org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException) {
                    entries.remove(id)
                    fetchAndCache(id, speculative)
                } else throw t
            }
        }
        val running = inflight.putIfAbsent(id, mine)
        val task = running ?: mine.also { it.run() }
        try {
            return task.get()
        } catch (e: ExecutionException) {
            throw e.cause ?: e
        } finally {
            if (running == null) inflight.remove(id, mine)
        }
    }

    private fun fetchAndCache(id: String, speculative: Boolean): StreamInfo {
        return StreamInfo.getInfo(ServiceList.YouTube, YouTube.watchUrl(id)).also {
            entries[id] = Entry(it, System.currentTimeMillis())
            Net.noteMediaHost(StreamSelection.pick(it).let { p -> (p.video ?: p.muxed)?.content })
            SessionWarmup.markWarm()
            if (!speculative) {
                CaptionTracks.put(id, CaptionTracks.fromStreamInfo(it))
                if (it.subtitles.isEmpty()) runCatching { CaptionTracks.load(id) }
            }
        }
    }

    private val prefetcher = Executors.newFixedThreadPool(4)

    fun prefetch(id: String, fromUserTap: Boolean = true) {
        if (fromUserTap) SessionWarmup.onPlaybackRequested()
        if (get(id) != null || inflight.containsKey(id)) return
        prefetcher.execute { runCatching { loadInternal(id, speculative = !fromUserTap) } }
    }

    fun prefetchAll(ids: Iterable<String>) {
        ids.forEach { prefetch(it, fromUserTap = false) }
    }
}
