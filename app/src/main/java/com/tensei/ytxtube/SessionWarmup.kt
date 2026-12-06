package com.tensei.ytxtube

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.Process
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * First-run & cold-start YouTube session warmup (ported from MeeTube's SessionWarmup).
 * Pre-warms NewPipe's visitor identity, player JS descrambler, and TLS connections on a
 * low-priority daemon thread while the user browses Home, and immediately yields if the
 * user taps a real video.
 */
object SessionWarmup {
    private const val PREFS_NAME = "ssyoutube_session"
    private const val KEY_SETUP_DONE = "first_setup_done"
    private const val WARMUP_VIDEO_ID = "aqz-KE-bpKQ"
    private const val START_DELAY_MS = 1_200L
    private const val LAUNCH_FALLBACK_DELAY_MS = 15_000L

    private const val STATE_IDLE = 0
    private const val STATE_FALLBACK_SCHEDULED = 1
    private const val STATE_SCHEDULED = 2
    private const val STATE_RUNNING = 3
    private const val STATE_DONE = 4
    private const val STATE_CANCELLED = 5

    private val state = AtomicInteger(STATE_IDLE)
    private val warmFlag = AtomicBoolean(false)
    private val handler = Handler(Looper.getMainLooper())

    @Volatile
    private var appContext: Context? = null

    /** Call once on app startup (Application.onCreate or MainActivity.onCreate). */
    fun init(context: Context) {
        val app = context.applicationContext
        appContext = app
        Net.startConnectionPoolEviction(app)
        Net.warmUpStartupConnections()

        val persistedWarm = runCatching {
            app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_SETUP_DONE, false)
        }.getOrDefault(false)
        if (persistedWarm) {
            warmFlag.set(true)
        }

        if (state.compareAndSet(STATE_IDLE, STATE_FALLBACK_SCHEDULED)) {
            handler.postDelayed({ start(app) }, LAUNCH_FALLBACK_DELAY_MS)
        }
    }

    /** Kick the background warmup once the first feed has painted. Safe to call repeatedly. */
    fun start(context: Context? = appContext) {
        val app = (context ?: appContext)?.applicationContext ?: return
        appContext = app
        while (true) {
            val cur = state.get()
            if (cur >= STATE_SCHEDULED) return
            if (state.compareAndSet(cur, STATE_SCHEDULED)) break
        }
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ beginFetch() }, START_DELAY_MS)
    }

    private fun beginFetch() {
        if (!state.compareAndSet(STATE_SCHEDULED, STATE_RUNNING)) return
        val thread = Thread({
            try {
                Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
                val info = StreamCache.getSpeculative(WARMUP_VIDEO_ID)
                if (info != null) {
                    markWarm()
                }
            } catch (_: Throwable) {
                // Offline or transient failure: first real playback will warm the session instead.
            } finally {
                state.compareAndSet(STATE_RUNNING, STATE_DONE)
            }
        }, "ssyoutube-session-warmup")
        thread.isDaemon = true
        thread.start()
    }

    fun isWarm(): Boolean = warmFlag.get()

    /** Real user video tap takes priority: cancel any pending speculative warmup immediately. */
    fun onPlaybackRequested() {
        while (true) {
            val cur = state.get()
            if (cur == STATE_RUNNING || cur == STATE_DONE || cur == STATE_CANCELLED) break
            if (state.compareAndSet(cur, STATE_CANCELLED)) {
                handler.removeCallbacksAndMessages(null)
                break
            }
        }
    }

    /** Cancel pending speculative work when OS signals memory pressure. */
    fun onMemoryPressure() {
        onPlaybackRequested()
    }

    /** Persist that the YouTube session & JS extractor are warm on this install. */
    fun markWarm(context: Context? = appContext) {
        handler.removeCallbacksAndMessages(null)
        state.set(STATE_DONE)
        if (!warmFlag.compareAndSet(false, true)) return
        val app = (context ?: appContext)?.applicationContext ?: return
        runCatching {
            app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_SETUP_DONE, true)
                .apply()
        }
    }
}
