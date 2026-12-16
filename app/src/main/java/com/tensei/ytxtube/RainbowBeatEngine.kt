package com.tensei.ytxtube

import android.media.audiofx.Visualizer
import androidx.annotation.OptIn
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

object BeatSyncBus {
    var isPlaying by mutableStateOf(false)
        private set

    var beatEnergy by mutableFloatStateOf(0f)
        private set

    var bassKick by mutableFloatStateOf(0f)
        private set

    private var visualizer: Visualizer? = null
    private var attachedSessionId: Int = 0

    @Volatile
    private var liveVisualizerActive = false

    @Volatile
    private var rawBassLevel = 0f

    @OptIn(UnstableApi::class)
    fun attachToPlayer(player: ExoPlayer) {
        attachAudioSession(player.audioSessionId)
        updatePlayback(player.isPlaying)

        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                if (playing) attachAudioSession(player.audioSessionId)
                updatePlayback(playing)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    attachAudioSession(player.audioSessionId)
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

    fun updatePlayback(playing: Boolean) {
        isPlaying = playing
        if (!playing) {
            rawBassLevel = 0f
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
                            if (fft == null || fft.size < 16) return
                            var bassSum = 0f
                            val bins = minOf(8, fft.size / 2)
                            for (i in 1 until bins) {
                                val re = fft[i * 2].toFloat()
                                val im = fft[i * 2 + 1].toFloat()
                                bassSum += hypot(re, im)
                            }
                            rawBassLevel = (bassSum / (bins * 95f)).coerceIn(0f, 1.4f)
                            liveVisualizerActive = true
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
            liveVisualizerActive = false
        }
    }

    internal fun tickFrame(elapsedSec: Float) {
        if (!isPlaying) {
            beatEnergy *= 0.85f
            bassKick *= 0.80f
            return
        }
        val target = if (liveVisualizerActive) {
            rawBassLevel.coerceIn(0.15f, 1.25f)
        } else {
            val beatPhase = (elapsedSec * 2.15f) % 1f
            val kick = (1f - beatPhase).coerceIn(0f, 1f).pow(3.2f)
            val subWave = (sin(elapsedSec * 5.4f) * 0.5f + 0.5f) * 0.35f
            val swell = (sin(elapsedSec * 1.7f + 1.1f) * 0.5f + 0.5f) * 0.30f
            (0.28f + kick * 0.72f + subWave + swell).coerceIn(0.22f, 1.20f)
        }

        val attack = if (target > beatEnergy) 0.48f else 0.16f
        beatEnergy += (target - beatEnergy) * attack
        val kickDelta = (target - beatEnergy).coerceAtLeast(0f)
        bassKick = max(bassKick * 0.78f, (kickDelta * 2.4f).coerceIn(0f, 1f))
    }

    fun releaseVisualizer() {
        runCatching {
            visualizer?.enabled = false
            visualizer?.release()
        }
        visualizer = null
        liveVisualizerActive = false
    }
}

@Composable
fun RainbowBeatEdgeOverlay(
    dark: Boolean,
    isAmoled: Boolean,
    content: @Composable () -> Unit,
) {
    val playing = BeatSyncBus.isPlaying

    LaunchedEffect(playing) {
        var elapsed = 0f
        while (isActive) {
            BeatSyncBus.tickFrame(elapsed)
            delay(24L)
            elapsed += 0.024f
        }
    }

    val infinite = rememberInfiniteTransition(label = "rainbow_rgb_cycle")
    val hueShift by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "rgb_hue_shift",
    )

    Box(modifier = Modifier.fillMaxSize()) {
        content()

        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val minDim = size.minDimension
            val energy = if (playing) BeatSyncBus.beatEnergy.coerceIn(0.2f, 1.2f) else 0f
            val kick = if (playing) BeatSyncBus.bassKick.coerceIn(0f, 1f) else 0f

            val sat = if (dark) 0.95f else 0.80f
            val bright = if (dark) 1.0f else 0.92f

            fun rgbAt(offsetDeg: Float, alpha: Float): Color =
                Color.hsv((hueShift + offsetDeg) % 360f, sat, bright, alpha.coerceIn(0f, 1f))

            // 1. Charon kono (4 corners) par Beat-Reactive Rainbow Glow
            val cornerAlpha = when {
                playing && isAmoled -> 0.24f + energy * 0.26f + kick * 0.14f
                playing && dark -> 0.20f + energy * 0.22f + kick * 0.12f
                playing -> 0.14f + energy * 0.16f + kick * 0.08f
                dark -> 0.09f
                else -> 0.06f
            }
            val cornerRadius = minDim * (if (playing) (0.44f + energy * 0.22f + kick * 0.10f) else 0.36f)

            val corners = listOf(
                Offset(0f, 0f) to 0f,
                Offset(w, 0f) to 90f,
                Offset(w, h) to 180f,
                Offset(0f, h) to 270f,
            )

            corners.forEach { (center, degOffset) ->
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            rgbAt(degOffset, cornerAlpha),
                            rgbAt(degOffset + 45f, cornerBaseAlphaOr(cornerAlpha)),
                            Color.Transparent,
                        ),
                        center = center,
                        radius = cornerRadius,
                    ),
                    radius = cornerRadius,
                    center = center,
                )
            }

            // 2. Charon edges par chalta hua Rainbow RGB Border
            val centerPoint = Offset(w * 0.5f, h * 0.5f)
            val spectrum = listOf(
                rgbAt(0f, 1f),
                rgbAt(60f, 1f),
                rgbAt(120f, 1f),
                rgbAt(180f, 1f),
                rgbAt(240f, 1f),
                rgbAt(300f, 1f),
                rgbAt(360f, 1f),
            )

            val outerStroke = if (playing) (5.dp.toPx() + energy * 7.dp.toPx() + kick * 4.dp.toPx()) else 3.dp.toPx()
            val innerStroke = if (playing) (1.6.dp.toPx() + energy * 1.4.dp.toPx()) else 1.1.dp.toPx()
            val edgeAlpha = when {
                playing && dark -> (0.42f + energy * 0.38f).coerceAtMost(0.92f)
                playing -> (0.30f + energy * 0.30f).coerceAtMost(0.75f)
                dark -> 0.18f
                else -> 0.13f
            }

            val inset = 1.dp.toPx()
            val screenCorner = CornerRadius(24.dp.toPx(), 24.dp.toPx())

            drawRoundRect(
                brush = Brush.sweepGradient(
                    colors = spectrum.map { it.copy(alpha = edgeAlpha * 0.42f) },
                    center = centerPoint,
                ),
                topLeft = Offset.Zero,
                size = size,
                cornerRadius = screenCorner,
                style = Stroke(width = outerStroke),
            )
            drawRoundRect(
                brush = Brush.sweepGradient(
                    colors = spectrum.map { it.copy(alpha = edgeAlpha) },
                    center = centerPoint,
                ),
                topLeft = Offset(inset, inset),
                size = Size((w - inset * 2f).coerceAtLeast(1f), (h - inset * 2f).coerceAtLeast(1f)),
                cornerRadius = screenCorner,
                style = Stroke(width = innerStroke),
            )
        }
    }
}

private fun cornerBaseAlphaOr(alpha: Float): Float = alpha * 0.45f
