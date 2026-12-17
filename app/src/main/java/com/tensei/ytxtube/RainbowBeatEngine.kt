package com.tensei.ytxtube

import android.os.SystemClock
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import java.lang.ref.WeakReference

private const val RGB_CYCLE_MS = 12000L

object BeatSyncBus {
    var isPlaying by mutableStateOf(false)
        private set

    private var attachedPlayerRef: WeakReference<ExoPlayer>? = null

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(playing: Boolean) {
            updatePlayback(playing)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_IDLE || playbackState == Player.STATE_ENDED) {
                updatePlayback(false)
            }
        }
    }

    @OptIn(UnstableApi::class)
    fun attachToPlayer(player: ExoPlayer) {
        val previous = attachedPlayerRef?.get()
        if (previous === player) {
            updatePlayback(player.isPlaying)
            return
        }
        previous?.removeListener(playerListener)
        attachedPlayerRef = WeakReference(player)
        player.addListener(playerListener)
        updatePlayback(player.isPlaying)
    }

    fun updatePlayback(playing: Boolean) {
        isPlaying = playing
    }

    fun attachAudioSession(sessionId: Int) = Unit

    fun releaseVisualizer() {
        attachedPlayerRef?.get()?.removeListener(playerListener)
        attachedPlayerRef = null
        isPlaying = false
    }
}

@Composable
private fun rememberAmbientLightState(): Pair<Float, Float> {
    val lightAlpha by animateFloatAsState(
        targetValue = if (BeatSyncBus.isPlaying) 1f else 0f,
        animationSpec = tween(durationMillis = 500),
        label = "ambient_rgb_visibility",
    )
    val tick by if (lightAlpha > 0.005f) {
        val infinite = rememberInfiniteTransition(label = "ambient_rgb_clock")
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = RGB_CYCLE_MS.toInt(), easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "ambient_rgb_tick",
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }
    return lightAlpha to tick
}

private fun currentSyncedFlowAngle(): Float =
    ((SystemClock.elapsedRealtime() % RGB_CYCLE_MS) / RGB_CYCLE_MS.toFloat()) * 360f

private fun DrawScope.drawAmbientRgbBorder(
    flowAngle: Float,
    lightAlpha: Float,
    dark: Boolean,
    isAmoled: Boolean,
    cornerRadiusPx: Float,
    outerStrokePx: Float,
    midStrokePx: Float,
    coreStrokePx: Float,
    hugInside: Boolean,
) {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f || lightAlpha <= 0.005f) return

    val center = Offset(w * 0.5f, h * 0.5f)
    val sat = if (dark) 0.96f else 0.94f
    val brightness = if (dark) 1.0f else 0.95f

    fun spectrum(baseAlpha: Float): List<Color> = List(13) { i ->
        val hue = ((i * 30f) - flowAngle + 360f) % 360f
        Color.hsv(hue, sat, brightness, (baseAlpha * lightAlpha).coerceIn(0f, 1f))
    }

    fun drawLayer(strokePx: Float, baseAlpha: Float, insetFactor: Float) {
        val inset = strokePx * insetFactor
        val rectW = (w - inset * 2f).coerceAtLeast(1f)
        val rectH = (h - inset * 2f).coerceAtLeast(1f)
        val maxR = minOf(rectW, rectH) * 0.5f
        val r = (cornerRadiusPx - inset).coerceIn(0f, maxR)
        drawRoundRect(
            brush = Brush.sweepGradient(colors = spectrum(baseAlpha), center = center),
            topLeft = Offset(inset, inset),
            size = Size(rectW, rectH),
            cornerRadius = CornerRadius(r, r),
            style = Stroke(width = strokePx),
        )
    }

    val outerAlpha = when {
        isAmoled -> 0.24f
        dark -> 0.22f
        else -> 0.20f
    }
    val midAlpha = when {
        isAmoled -> 0.48f
        dark -> 0.46f
        else -> 0.44f
    }
    val coreAlpha = when {
        isAmoled -> 0.96f
        dark -> 0.94f
        else -> 0.92f
    }

    if (hugInside) {
        drawLayer(outerStrokePx, outerAlpha, insetFactor = 0.5f)
        drawLayer(midStrokePx, midAlpha, insetFactor = 0.5f)
        drawLayer(coreStrokePx, coreAlpha, insetFactor = 0.5f)
    } else {
        drawLayer(outerStrokePx, outerAlpha, insetFactor = 0f)
        drawLayer(midStrokePx, midAlpha, insetFactor = 0.25f)
        drawLayer(coreStrokePx, coreAlpha, insetFactor = 0.5f)
    }
}

@Composable
fun RainbowBeatEdgeOverlay(
    dark: Boolean,
    isAmoled: Boolean,
    content: @Composable () -> Unit,
) {
    val (lightAlpha, tick) = rememberAmbientLightState()

    Box(modifier = Modifier.fillMaxSize()) {
        content()

        if (lightAlpha > 0.005f) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val keepRedraw = tick
                val flowAngle = currentSyncedFlowAngle() + (keepRedraw * 0f)
                drawAmbientRgbBorder(
                    flowAngle = flowAngle,
                    lightAlpha = lightAlpha,
                    dark = dark,
                    isAmoled = isAmoled,
                    cornerRadiusPx = 30.dp.toPx(),
                    outerStrokePx = 8.5.dp.toPx(),
                    midStrokePx = 4.2.dp.toPx(),
                    coreStrokePx = 2.0.dp.toPx(),
                    hugInside = true,
                )
            }
        }
    }
}

@Composable
fun Modifier.rainbowGlassBorder(
    dark: Boolean? = null,
    isAmoled: Boolean = false,
    cornerRadius: Dp? = null,
): Modifier {
    val resolvedDark = dark ?: (MaterialTheme.colorScheme.background.luminance() < 0.5f)
    val (lightAlpha, tick) = rememberAmbientLightState()

    return this.drawWithContent {
        drawContent()
        if (lightAlpha > 0.005f) {
            val keepRedraw = tick
            val flowAngle = currentSyncedFlowAngle() + (keepRedraw * 0f)
            val resolvedRadius = cornerRadius?.toPx() ?: (minOf(size.width, size.height) * 0.5f)
            drawAmbientRgbBorder(
                flowAngle = flowAngle,
                lightAlpha = lightAlpha,
                dark = resolvedDark,
                isAmoled = isAmoled,
                cornerRadiusPx = resolvedRadius,
                outerStrokePx = 5.5.dp.toPx(),
                midStrokePx = 2.8.dp.toPx(),
                coreStrokePx = 1.6.dp.toPx(),
                hugInside = false,
            )
        }
    }
}
