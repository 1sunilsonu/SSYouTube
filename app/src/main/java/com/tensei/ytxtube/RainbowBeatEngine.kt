package com.tensei.ytxtube

import android.media.audiofx.Visualizer
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

enum class RgbMoodProfile {
    BASS_MUSIC,
    LOFI_SLOW,
    MOVIE_CINEMA,
    NORMAL_VIDEO,
}

object BeatSyncBus {
    var isPlaying by mutableStateOf(false)
        private set

    var beatEnergy by mutableFloatStateOf(0f)
        private set

    var bassKick by mutableFloatStateOf(0f)
        private set

    var hueAngle by mutableFloatStateOf(0f)
        private set

    var moodProfile by mutableStateOf(RgbMoodProfile.NORMAL_VIDEO)
        private set

    private var visualizer: Visualizer? = null
    private var attachedSessionId: Int = 0

    @Volatile
    private var lastLiveFftMs: Long = 0L

    @Volatile
    private var liveSubBass: Float = 0f

    @Volatile
    private var liveMidPunch: Float = 0f

    @OptIn(UnstableApi::class)
    fun attachToPlayer(player: ExoPlayer) {
        attachAudioSession(player.audioSessionId)
        updatePlayback(player.isPlaying)
        classifyFromMediaItem(player.currentMediaItem)

        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                classifyFromMediaItem(mediaItem)
                attachAudioSession(player.audioSessionId)
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                if (playing) {
                    attachAudioSession(player.audioSessionId)
                    classifyFromMediaItem(player.currentMediaItem)
                }
                updatePlayback(playing)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    attachAudioSession(player.audioSessionId)
                    classifyFromMediaItem(player.currentMediaItem)
                } else if (playbackState == Player.STATE_IDLE || playbackState == Player.STATE_ENDED) {
                    updatePlayback(false)
                }
            }
        })

        player.addAnalyticsListener(object : AnalyticsListener {
            override fun onAudioSessionIdChanged(
                eventTime: AnalyticsListener.EventTime,
                audioSessionId: Int,
            ) {
                attachAudioSession(audioSessionId)
            }
        })
    }

    private fun classifyFromMediaItem(mediaItem: MediaItem?) {
        val id = mediaItem?.mediaId?.ifBlank { null }
        val cachedInfo = id?.let { StreamCache.get(it) }
        val title = (cachedInfo?.name ?: mediaItem?.mediaMetadata?.title?.toString()).orEmpty()
        val artist = (cachedInfo?.uploaderName ?: mediaItem?.mediaMetadata?.artist?.toString()).orEmpty()
        val durationSec = cachedInfo?.duration ?: 0L
        val category = runCatching { cachedInfo?.category }.getOrNull().orEmpty()

        moodProfile = detectProfile(title, artist, durationSec, category)
    }

    private fun detectProfile(
        title: String,
        artist: String,
        durationSec: Long,
        category: String,
    ): RgbMoodProfile {
        val text = "$title $artist $category".lowercase()

        val lofiKeys = listOf(
            "lofi", "lo-fi", "slowed", "reverb", "sad", "chill", "acoustic",
            "unplugged", "instrumental", "piano", "flute", "relaxing", "sleep",
            "ghazal", "sufi", "soulful", "heartbreak", "mashup", "aesthetic",
        )
        if (lofiKeys.any { it in text }) {
            return RgbMoodProfile.LOFI_SLOW
        }

        val bassMusicKeys = listOf(
            "dj", "remix", "bass", "boosted", "edm", "phonk", "trap", "hip hop",
            "rap", "party", "club", "dance", "bhangra", "haryanvi", "bhojpuri",
            "punjabi", "garba", "dhol", "official video", "official audio",
            "lyrical", "song", "songs", "gane", "gaana", "music", "jukebox",
            "nonstop", "ncs", "badshah", "honey singh", "diljit", "sidhu",
            "karan aujla", "ap dhillon", "raftaar", "emiway", "mc stan",
            "arijit", "jubin", "atif", "darshan", "shreya", "neha kakkar",
        )
        val isMusic = bassMusicKeys.any { it in text } || category.equals("Music", ignoreCase = true)

        val movieKeys = listOf(
            "full movie", "hindi movie", "south movie", "dubbed movie",
            "bollywood movie", "hollywood movie", "web series", "episode",
            "trailer", "teaser", "cinema", "film", "documentary",
        )
        if (!isMusic && (movieKeys.any { it in text } || durationSec >= 25 * 60L)) {
            return RgbMoodProfile.MOVIE_CINEMA
        }

        if (isMusic) {
            return RgbMoodProfile.BASS_MUSIC
        }

        return RgbMoodProfile.NORMAL_VIDEO
    }

    fun updatePlayback(playing: Boolean) {
        isPlaying = playing
        if (!playing) {
            liveSubBass = 0f
            liveMidPunch = 0f
            beatEnergy = 0f
            bassKick = 0f
        }
    }

    fun attachAudioSession(sessionId: Int) {
        if (sessionId <= 0 || sessionId == attachedSessionId) return
        attachedSessionId = sessionId
        releaseVisualizer()
        runCatching {
            val vis = Visualizer(sessionId).apply {
                captureSize = Visualizer.getCaptureSizeRange()[0].coerceAtLeast(128)
                setDataCaptureListener(
                    object : Visualizer.OnDataCaptureListener {
                        override fun onWaveFormDataCapture(
                            v: Visualizer?,
                            waveform: ByteArray?,
                            samplingRate: Int,
                        ) = Unit

                        override fun onFftDataCapture(
                            v: Visualizer?,
                            fft: ByteArray?,
                            samplingRate: Int,
                        ) {
                            if (fft == null || fft.size < 24) return
                            var subSum = 0f
                            for (i in 1..4) {
                                val re = fft[i * 2].toFloat()
                                val im = fft[i * 2 + 1].toFloat()
                                subSum += hypot(re, im)
                            }
                            var midSum = 0f
                            for (i in 5..12) {
                                val re = fft[i * 2].toFloat()
                                val im = fft[i * 2 + 1].toFloat()
                                midSum += hypot(re, im)
                            }
                            val subNorm = (subSum / (4f * 88f)).coerceIn(0f, 1.5f)
                            val midNorm = (midSum / (8f * 75f)).coerceIn(0f, 1.3f)

                            // Only trust Visualizer if actual non-silent audio signal is present
                            if (subNorm > 0.018f || midNorm > 0.018f) {
                                liveSubBass = subNorm
                                liveMidPunch = midNorm
                                lastLiveFftMs = SystemClock.elapsedRealtime()
                            }
                        }
                    },
                    Visualizer.getMaxCaptureRate() / 2,
                    false,
                    true,
                )
                enabled = true
            }
            visualizer = vis
        }.onFailure {
            lastLiveFftMs = 0L
        }
    }

    internal fun tickFrame(elapsedSec: Float, dtSec: Float) {
        val profile = moodProfile

        // Smooth hue rotation speed automatically adjusted by content mood
        val degPerSec = when {
            !isPlaying -> 18f
            profile == RgbMoodProfile.BASS_MUSIC -> 88f + beatEnergy * 42f
            profile == RgbMoodProfile.LOFI_SLOW -> 30f + beatEnergy * 10f
            profile == RgbMoodProfile.MOVIE_CINEMA -> 20f
            profile == RgbMoodProfile.NORMAL_VIDEO -> 42f
            else -> 42f
        }
        hueAngle = (hueAngle + degPerSec * dtSec) % 360f

        if (!isPlaying) {
            beatEnergy *= 0.88f
            bassKick *= 0.82f
            return
        }

        val hasRealFft = (SystemClock.elapsedRealtime() - lastLiveFftMs) < 350L

        val (targetEnergy, rawKick) = if (hasRealFft) {
            val weighted = when (profile) {
                RgbMoodProfile.BASS_MUSIC -> (liveSubBass * 0.82f + liveMidPunch * 0.35f).coerceIn(0.15f, 1.30f)
                RgbMoodProfile.LOFI_SLOW -> (liveSubBass * 0.55f + liveMidPunch * 0.25f).coerceIn(0.12f, 0.72f)
                RgbMoodProfile.MOVIE_CINEMA -> (liveSubBass * 0.45f).coerceIn(0.08f, 0.52f)
                RgbMoodProfile.NORMAL_VIDEO -> (liveSubBass * 0.45f + liveMidPunch * 0.30f).coerceIn(0.10f, 0.65f)
            }
            val delta = (weighted - beatEnergy).coerceAtLeast(0f)
            weighted to (delta * 2.8f).coerceIn(0f, 1f)
        } else {
            // Mood-matched natural rhythm synthesis when OEM restricts Visualizer
            when (profile) {
                RgbMoodProfile.BASS_MUSIC -> {
                    // ~122 BPM punchy bass + groove syncopation
                    val beatPos = (elapsedSec * 2.04f) % 1f
                    val kick = (1f - beatPos).coerceIn(0f, 1f).pow(3.4f)
                    val offBeat = sin(elapsedSec * PI.toFloat() * 4.08f).coerceAtLeast(0f).pow(2f) * 0.28f
                    val energy = (0.28f + kick * 0.78f + offBeat).coerceIn(0.24f, 1.22f)
                    energy to kick
                }
                RgbMoodProfile.LOFI_SLOW -> {
                    // ~72 BPM slow, dreamy lo-fi wave
                    val slowBeat = (elapsedSec * 1.20f) % 1f
                    val softPulse = sin(slowBeat * PI.toFloat()).pow(2f) * 0.34f
                    val warmDrift = (sin(elapsedSec * 1.3f) * 0.5f + 0.5f) * 0.18f
                    val energy = (0.20f + softPulse + warmDrift).coerceIn(0.18f, 0.66f)
                    energy to (softPulse * 0.75f)
                }
                RgbMoodProfile.MOVIE_CINEMA -> {
                    // Ultra-calm cinema ambilight breathing
                    val swell = (sin(elapsedSec * 0.85f) * 0.5f + 0.5f) * 0.22f
                    val energy = (0.14f + swell).coerceIn(0.12f, 0.38f)
                    energy to 0f
                }
                RgbMoodProfile.NORMAL_VIDEO -> {
                    // Gentle, clean ambient motion for normal videos
                    val wave = (sin(elapsedSec * 1.8f) * 0.5f + 0.5f) * 0.24f
                    val energy = (0.18f + wave).coerceIn(0.15f, 0.48f)
                    energy to (wave * 0.35f)
                }
            }
        }

        val smoothing = when (profile) {
            RgbMoodProfile.BASS_MUSIC -> if (targetEnergy > beatEnergy) 0.52f else 0.18f
            RgbMoodProfile.LOFI_SLOW -> 0.14f
            RgbMoodProfile.MOVIE_CINEMA -> 0.08f
            RgbMoodProfile.NORMAL_VIDEO -> 0.16f
        }
        beatEnergy += (targetEnergy - beatEnergy) * smoothing
        bassKick = max(bassKick * 0.80f, rawKick)
    }

    fun releaseVisualizer() {
        runCatching {
            visualizer?.enabled = false
            visualizer?.release()
        }
        visualizer = null
        lastLiveFftMs = 0L
    }
}

@Composable
fun RainbowBeatEdgeOverlay(
    dark: Boolean,
    isAmoled: Boolean,
    content: @Composable () -> Unit,
) {
    val playing = BeatSyncBus.isPlaying
    val profile = BeatSyncBus.moodProfile

    LaunchedEffect(playing, profile) {
        var elapsed = 0f
        while (isActive) {
            BeatSyncBus.tickFrame(elapsed, 0.025f)
            delay(25L)
            elapsed += 0.025f
        }
    }

    val intensityScale by animateFloatAsState(
        targetValue = when {
            !playing -> 0.32f
            profile == RgbMoodProfile.BASS_MUSIC -> 1.0f
            profile == RgbMoodProfile.LOFI_SLOW -> 0.68f
            profile == RgbMoodProfile.MOVIE_CINEMA -> 0.42f
            else -> 0.52f
        },
        animationSpec = tween(durationMillis = 650),
        label = "rgb_profile_intensity",
    )

    Box(modifier = Modifier.fillMaxSize()) {
        content()

        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val minDim = size.minDimension
            val hue = BeatSyncBus.hueAngle
            val energy = BeatSyncBus.beatEnergy.coerceIn(0f, 1.3f) * intensityScale
            val kick = BeatSyncBus.bassKick.coerceIn(0f, 1f) * intensityScale

            val sat = when {
                profile == RgbMoodProfile.LOFI_SLOW && dark -> 0.80f
                profile == RgbMoodProfile.LOFI_SLOW -> 0.68f
                dark -> 0.94f
                else -> 0.80f
            }
            val bright = if (dark) 1.0f else 0.93f

            fun rgbAt(offsetDeg: Float, alpha: Float): Color =
                Color.hsv((hue + offsetDeg) % 360f, sat, bright, alpha.coerceIn(0f, 1f))

            // 1. Charon kono (4 corners) par ghoomti hui Rainbow RGB Circular Light
            val baseCornerAlpha = when {
                !playing && dark -> 0.08f
                !playing -> 0.055f
                isAmoled -> 0.14f + energy * 0.28f + kick * 0.14f
                dark -> 0.12f + energy * 0.24f + kick * 0.12f
                else -> 0.09f + energy * 0.17f + kick * 0.08f
            }
            val cornerRadius = minDim * (0.34f + energy * 0.24f + kick * 0.11f)
            val ringRadius = minDim * (0.14f + energy * 0.07f + kick * 0.04f)
            val ringStroke = (2.2.dp.toPx() + energy * 3.2.dp.toPx() + kick * 2.dp.toPx())

            val corners = listOf(
                Offset(0f, 0f) to 0f,
                Offset(w, 0f) to 90f,
                Offset(w, h) to 180f,
                Offset(0f, h) to 270f,
            )

            val cornerSpectrum = listOf(
                rgbAt(0f, 1f),
                rgbAt(60f, 1f),
                rgbAt(120f, 1f),
                rgbAt(180f, 1f),
                rgbAt(240f, 1f),
                rgbAt(300f, 1f),
                rgbAt(360f, 1f),
            )

            corners.forEachIndexed { idx, (center, degOffset) ->
                // Soft radial Rainbow glow in each corner
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            rgbAt(degOffset, baseCornerAlpha),
                            rgbAt(degOffset + 50f, baseCornerAlpha * 0.45f),
                            Color.Transparent,
                        ),
                        center = center,
                        radius = cornerRadius,
                    ),
                    radius = cornerRadius,
                    center = center,
                )

                // Rotating Rainbow RGB circle ring in all 4 corners
                val spinDir = if (idx % 2 == 0) 1f else -1f
                rotate(degrees = hue * spinDir + degOffset, pivot = center) {
                    drawCircle(
                        brush = Brush.sweepGradient(
                            colors = cornerSpectrum.map {
                                it.copy(alpha = (baseCornerAlpha * 1.35f).coerceAtMost(0.85f))
                            },
                            center = center,
                        ),
                        radius = ringRadius,
                        center = center,
                        style = Stroke(width = ringStroke, cap = StrokeCap.Round),
                    )
                }
            }

            // 2. Screen ke charon borders par smooth Rainbow RGB Edge Wave
            val screenCenter = Offset(w * 0.5f, h * 0.5f)
            val edgeAlpha = when {
                !playing && dark -> 0.14f
                !playing -> 0.10f
                dark -> (0.22f + energy * 0.46f + kick * 0.16f).coerceAtMost(0.90f)
                else -> (0.16f + energy * 0.34f + kick * 0.12f).coerceAtMost(0.72f)
            }
            val outerStroke = 2.5.dp.toPx() + energy * 6.5.dp.toPx() + kick * 3.5.dp.toPx()
            val innerStroke = 1.0.dp.toPx() + energy * 1.4.dp.toPx()
            val inset = 1.dp.toPx()
            val screenCorner = CornerRadius(24.dp.toPx(), 24.dp.toPx())

            drawRoundRect(
                brush = Brush.sweepGradient(
                    colors = cornerSpectrum.map { it.copy(alpha = edgeAlpha * 0.38f) },
                    center = screenCenter,
                ),
                topLeft = Offset.Zero,
                size = size,
                cornerRadius = screenCorner,
                style = Stroke(width = outerStroke),
            )
            drawRoundRect(
                brush = Brush.sweepGradient(
                    colors = cornerSpectrum.map { it.copy(alpha = edgeAlpha) },
                    center = screenCenter,
                ),
                topLeft = Offset(inset, inset),
                size = Size((w - inset * 2f).coerceAtLeast(1f), (h - inset * 2f).coerceAtLeast(1f)),
                cornerRadius = screenCorner,
                style = Stroke(width = innerStroke),
            )
        }
    }
}
