package com.tensei.ytxtube

import androidx.annotation.OptIn
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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

object BeatSyncBus {
    var isPlaying by mutableStateOf(false)
        private set

    @OptIn(UnstableApi::class)
    fun attachToPlayer(player: ExoPlayer) {
        updatePlayback(player.isPlaying)
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                updatePlayback(playing)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_IDLE || playbackState == Player.STATE_ENDED) {
                    updatePlayback(false)
                }
            }
        })
    }

    fun updatePlayback(playing: Boolean) {
        isPlaying = playing
    }

    fun attachAudioSession(sessionId: Int) = Unit

    fun releaseVisualizer() {
        isPlaying = false
    }
}

@Composable
fun RainbowBeatEdgeOverlay(
    dark: Boolean,
    isAmoled: Boolean,
    content: @Composable () -> Unit,
) {
    val playing = BeatSyncBus.isPlaying
    val lightAlpha by animateFloatAsState(
        targetValue = if (playing) 1f else 0f,
        animationSpec = tween(durationMillis = 500),
        label = "ambient_rgb_visibility",
    )

    val infinite = rememberInfiniteTransition(label = "ambient_rgb_border")
    val flowAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "ambient_rgb_flow",
    )

    Box(modifier = Modifier.fillMaxSize()) {
        content()

        if (lightAlpha > 0.005f) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                if (w <= 0f || h <= 0f) return@Canvas

                val center = Offset(w * 0.5f, h * 0.5f)
                val sat = if (dark) 0.96f else 0.90f
                val brightness = if (dark) 1.0f else 0.92f

                fun spectrum(alpha: Float): List<Color> = List(13) { i ->
                    val hue = ((i * 30f) - flowAngle + 360f) % 360f
                    Color.hsv(hue, sat, brightness, (alpha * lightAlpha).coerceIn(0f, 1f))
                }

                val cornerRadius = CornerRadius(30.dp.toPx(), 30.dp.toPx())

                // Layer 1: Soft thin outer ambient glow hugging the 4 screen edges
                val outerStroke = 8.5.dp.toPx()
                val outerInset = outerStroke * 0.5f
                val outerAlpha = when {
                    isAmoled -> 0.24f
                    dark -> 0.20f
                    else -> 0.16f
                }
                drawRoundRect(
                    brush = Brush.sweepGradient(colors = spectrum(outerAlpha), center = center),
                    topLeft = Offset(outerInset, outerInset),
                    size = Size(
                        (w - outerStroke).coerceAtLeast(1f),
                        (h - outerStroke).coerceAtLeast(1f),
                    ),
                    cornerRadius = cornerRadius,
                    style = Stroke(width = outerStroke),
                )

                // Layer 2: Medium neon blend along the perimeter
                val midStroke = 4.2.dp.toPx()
                val midInset = midStroke * 0.5f
                val midAlpha = when {
                    isAmoled -> 0.48f
                    dark -> 0.42f
                    else -> 0.34f
                }
                drawRoundRect(
                    brush = Brush.sweepGradient(colors = spectrum(midAlpha), center = center),
                    topLeft = Offset(midInset, midInset),
                    size = Size(
                        (w - midStroke).coerceAtLeast(1f),
                        (h - midStroke).coerceAtLeast(1f),
                    ),
                    cornerRadius = cornerRadius,
                    style = Stroke(width = midStroke),
                )

                // Layer 3: Crisp thin full-color RGB border line
                val coreStroke = 2.0.dp.toPx()
                val coreInset = coreStroke * 0.5f
                val coreAlpha = when {
                    isAmoled -> 0.96f
                    dark -> 0.90f
                    else -> 0.84f
                }
                drawRoundRect(
                    brush = Brush.sweepGradient(colors = spectrum(coreAlpha), center = center),
                    topLeft = Offset(coreInset, coreInset),
                    size = Size(
                        (w - coreStroke).coerceAtLeast(1f),
                        (h - coreStroke).coerceAtLeast(1f),
                    ),
                    cornerRadius = cornerRadius,
                    style = Stroke(width = coreStroke),
                )
            }
        }
    }
}
