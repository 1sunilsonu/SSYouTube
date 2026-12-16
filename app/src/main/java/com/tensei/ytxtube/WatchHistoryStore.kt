package com.tensei.ytxtube

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

data class WatchHistoryEntry(
    val video: VideoItem,
    val watchedAt: Long,
)

object WatchHistoryStore {
    private const val PREFS_NAME = "ytx_watch_history"
    private const val KEY_ITEMS = "items_json"
    private const val KEY_PAUSED = "history_paused"
    private const val MAX_ITEMS = 250

    private var prefs: SharedPreferences? = null

    var entries by mutableStateOf<List<WatchHistoryEntry>>(emptyList())
        private set

    var paused by mutableStateOf(false)
        private set

    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        val appContext = context.applicationContext ?: context
        val p = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = p
        paused = p.getBoolean(KEY_PAUSED, false)
        entries = decode(p.getString(KEY_ITEMS, null))
    }

    private fun ensurePrefs(): SharedPreferences? {
        prefs?.let { return it }
        val app = runCatching {
            Class.forName("android.app.ActivityThread")
                .getMethod("currentApplication")
                .invoke(null) as? Application
        }.getOrNull() ?: return null
        init(app)
        return prefs
    }

    @Synchronized
    fun record(item: VideoItem) {
        if (item.id.isBlank() || item.localUri != null) return
        ensurePrefs()
        if (paused) return

        val existing = entries.firstOrNull { it.video.id == item.id }?.video
        val merged = VideoItem(
            id = item.id,
            title = item.title.ifBlank { existing?.title.orEmpty() },
            channel = item.channel.ifBlank { existing?.channel.orEmpty() },
            channelUrl = item.channelUrl ?: existing?.channelUrl,
            thumbnail = item.thumbnail?.ifBlank { null }
                ?: existing?.thumbnail
                ?: "https://i.ytimg.com/vi/${item.id}/hqdefault.jpg",
            avatar = item.avatar ?: existing?.avatar,
            durationSec = if (item.durationSec > 0L) item.durationSec else (existing?.durationSec ?: 0L),
            views = if (item.views >= 0L) item.views else (existing?.views ?: -1L),
            uploaded = item.uploaded?.ifBlank { null } ?: existing?.uploaded,
        )

        val now = System.currentTimeMillis()
        val updated = buildList(entries.size + 1) {
            add(WatchHistoryEntry(video = merged, watchedAt = now))
            entries.forEach { entry ->
                if (entry.video.id != item.id && size < MAX_ITEMS) {
                    add(entry)
                }
            }
        }
        entries = updated
        save(updated)
    }

    @Synchronized
    fun remove(videoId: String) {
        if (videoId.isBlank()) return
        ensurePrefs()
        val updated = entries.filterNot { it.video.id == videoId }
        entries = updated
        save(updated)
    }

    @Synchronized
    fun clearAll() {
        ensurePrefs()
        entries = emptyList()
        prefs?.edit()?.remove(KEY_ITEMS)?.apply()
    }

    @Synchronized
    fun togglePaused() {
        ensurePrefs()
        val next = !paused
        paused = next
        prefs?.edit()?.putBoolean(KEY_PAUSED, next)?.apply()
    }

    private fun save(list: List<WatchHistoryEntry>) {
        val arr = JSONArray()
        list.forEach { entry ->
            val v = entry.video
            val obj = JSONObject().apply {
                put("id", v.id)
                put("title", v.title)
                put("channel", v.channel)
                put("channelUrl", v.channelUrl.orEmpty())
                put("thumbnail", v.thumbnail.orEmpty())
                put("avatar", v.avatar.orEmpty())
                put("durationSec", v.durationSec)
                put("views", v.views)
                put("uploaded", v.uploaded.orEmpty())
                put("watchedAt", entry.watchedAt)
            }
            arr.put(obj)
        }
        prefs?.edit()?.putString(KEY_ITEMS, arr.toString())?.apply()
    }

    private fun decode(raw: String?): List<WatchHistoryEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    if (id.isEmpty()) continue
                    val video = VideoItem(
                        id = id,
                        title = obj.optString("title"),
                        channel = obj.optString("channel"),
                        channelUrl = obj.optString("channelUrl").takeIf { it.isNotBlank() },
                        thumbnail = obj.optString("thumbnail").takeIf { it.isNotBlank() }
                            ?: "https://i.ytimg.com/vi/$id/hqdefault.jpg",
                        avatar = obj.optString("avatar").takeIf { it.isNotBlank() },
                        durationSec = obj.optLong("durationSec", 0L),
                        views = obj.optLong("views", -1L),
                        uploaded = obj.optString("uploaded").takeIf { it.isNotBlank() },
                    )
                    val watchedAt = obj.optLong("watchedAt", System.currentTimeMillis())
                    add(WatchHistoryEntry(video = video, watchedAt = watchedAt))
                }
            }
        }.getOrDefault(emptyList())
    }
}
