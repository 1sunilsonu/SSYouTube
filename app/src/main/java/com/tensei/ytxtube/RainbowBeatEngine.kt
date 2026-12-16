package com.tensei.ytxtube

import android.media.audiofx.Visualizer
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
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import kotlin.math.abs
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
                            val normalized = (bassSum / (bins * 95f)).coerceIn(0f, 1.4f)
                            rawBassLevel = normalized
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
            // Multi-harmonic musical rhythm envelope when OS restricts Visualizer
            val beatPhase = (elapsedSec * 2.15f) % 1f
            val kick = (1f - beatPhase).coerceIn(0f, 1f).pow(3.2f)
            val subWave = (sin(elapsedSec * 5.4f) * 0.5f + 0.5f) * 0.35f
            val vocalSwell = (sin(elapsedSec * 1.7f + 1.1f) * 0.5f + 0.5f) * 0.30f
            (0.28f + kick * 0.72f + subWave + vocalSwell).coerceIn(0.22f, 1.20f)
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
        var t = 0f
        while (isActive) {
            BeatSyncBus.tickFrame(t)
            delay(24L)
            t += 0.024f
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

            val sat = if (dark) 0.95f else 0.82f
            val valBright = if (dark) 1.0f else 0.92f

            fun rgbAt(offsetDeg: Float, alpha: Float): Color =
                Color.hsv((hueShift + offsetDeg) % 360f, sat, valBright, alpha.coerceIn(0f, 1f))

            // 1. 4-Corner Beat-Reactive Rainbow Blooms
            val cornerBaseAlpha = when {
                playing && isAmoled -> 0.24f + energy * 0.26f + kick * 0.14f
                playing && dark -> 0.20f + energy * 0.22f + kick * 0.12f
                playing -> 0.14f + energy * 0.16f + kick * 0.08f
                dark -> 0.08f
                else -> 0.055f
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
                            rgbAt(degOffset, cornerBaseAlpha),
                            rgbAt(degOffset + 45f, cornerBaseAlpha * 0.45f),
                            Color.Transparent,
                        ),
                        center = center,
                        radius = cornerRadius,
                    ),
                    radius = cornerRadius,
                    center = center,
                )
            }

            // 2. Rotating Rainbow RGB Perimeter Neon Border (Pulses with Beat)
            val screenCenter = Offset(w * 0.5f, h * 0.5f)
            val rainbowSpectrum = listOf(
                rgbAt(0f, 1f),
                rgbAt(60f, 1f),
                rgbAt(120f, 1f),
                rgbAt(180f, 1f),
                rgbAt(240f, 1f),
                rgbAt(300f, 1f),
                rgbAt(360f, 1f),
            )

            val outerStrokePx = (if (playing) (5.dp.toPx() + energy * 7.dp.toPx() + kick * 4.dp.toPx()) else 3.dp.toPx())
            val innerStrokePx = (if (playing) (1.6.dp.toPx() + energy * 1.4.dp.toPx()) else 1.dp.toPx())
            val edgeAlpha = when {
                playing && dark -> (0.42f + energy * 0.38f).coerceAtMost(0.92f)
                playing -> (0.30f + energy * 0.30f).coerceAtMost(0.75f)
                dark -> 0.16f
                else -> 0.12f
            }
            val screenCorner = CornerRadius(24.dp.toPx(), 24.dp.toPx())

            rotate(degrees = hueShift, pivot = screenCenter) {
                // Soft outer neon halo along all 4 edges & corners
                drawRoundRect(
                    brush = Brush.sweepGradient(
                        colors = rainbowSpectrum.map { it.copy(alpha = edgeAlpha * 0.42f) },
                        center = screenCenter,
                    ),
                    topLeft = Offset.Zero,
                    size = size,
                    cornerRadius = screenCorner,
                    style = Stroke(width = outerStrokePx),
                )
                // Crisp inner RGB laser edge
                drawRoundRect(
                    brush = Brush.sweepGradient(
                        colors = rainbowSpectrum.map { it.copy(alpha = edgeAlpha) },
                        center = screenCenter,
                    ),
                    topLeft = Offset(1.dp.toPx(), 1.dp.toPx()),
                    size = Size(abs(w - 2.dp.toPx()), abs(h - 2.dp.toPx())),
                    cornerRadius = screenCorner,
                    style = Stroke(width = innerStrokePx),
                )
            }
        }
    }
}
