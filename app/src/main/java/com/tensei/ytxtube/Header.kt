package com.tensei.ytxtube

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

@Composable
fun CollapsingHeaderLayout(
    resetKey: Any? = null,
    header: @Composable () -> Unit,
    content: @Composable (top: Dp) -> Unit,
) {
    val density = LocalDensity.current
    val c = MaterialTheme.colorScheme
    val reduced = rememberReducedMotion()
    val scope = rememberCoroutineScope()
    var headerPx by remember { mutableIntStateOf(0) }
    val offsetAnim = remember { Animatable(0f) }
    val settleSpec = remember { spring<Float>(dampingRatio = 0.92f, stiffness = 460f) }

    LaunchedEffect(resetKey) {
        if (offsetAnim.value != 0f) {
            if (reduced) {
                offsetAnim.snapTo(0f)
            } else {
                offsetAnim.animateTo(0f, settleSpec)
            }
        }
    }

    val connection = remember(reduced, scope) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                val h = headerPx.toFloat()
                if (h <= 0f || consumed.y == 0f) return Offset.Zero
                val next = (offsetAnim.value + consumed.y).coerceIn(-h, 0f)
                if (next != offsetAnim.value) {
                    scope.launch(start = CoroutineStart.UNDISPATCHED) {
                        offsetAnim.snapTo(next)
                    }
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                val h = headerPx.toFloat()
                val v = offsetAnim.value
                if (h > 0f && v < 0f && v > -h) {
                    val target = if (v < -h / 2f) -h else 0f
                    if (reduced) {
                        offsetAnim.snapTo(target)
                    } else {
                        offsetAnim.animateTo(target, settleSpec)
                    }
                }
                return Velocity.Zero
            }
        }
    }

    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val surfaceColor = c.surface
    val effectsOn = GlassQuality.effectsSupported
    val headerBg = remember(surfaceColor, effectsOn) {
        if (effectsOn) {
            Brush.verticalGradient(
                0f to surfaceColor.copy(alpha = 0.95f),
                0.62f to surfaceColor.copy(alpha = 0.76f),
                1f to surfaceColor.copy(alpha = 0.0f),
            )
        } else {
            Brush.verticalGradient(listOf(surfaceColor, surfaceColor))
        }
    }
    val vignette = remember(surfaceColor) { vignetteBrush(surfaceColor, opaqueAtTop = true) }

    Box(Modifier.fillMaxSize().nestedScroll(connection)) {
        // Direct content rendering without duplicate nested layerBackdrop capture
        Box(Modifier.fillMaxSize()) {
            content(with(density) { headerPx.toDp() })
        }

        Box(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height((statusTop + 72.dp) / 2)
                .graphicsLayer {
                    val h = headerPx
                    alpha = if (h > 0) (-offsetAnim.value / h).coerceIn(0f, 1f) else 0f
                }
                .drawBehind { drawRect(vignette) },
        )
        Box(
            Modifier
                .fillMaxWidth()
                .onSizeChanged { if (headerPx != it.height) headerPx = it.height }
                .graphicsLayer { translationY = offsetAnim.value }
                .background(headerBg),
        ) {
            header()
        }
    }
}

const val VignetteAlpha = 0.76f

fun vignetteBrush(color: Color, opaqueAtTop: Boolean): Brush {
    val stops = 12
    return Brush.verticalGradient(
        *Array(stops + 1) { i ->
            val t = i / stops.toFloat()
            val strength = if (opaqueAtTop) 1f - t else t
            t to color.copy(alpha = VignetteAlpha * strength * strength * (3f - 2f * strength))
        },
    )
}

fun PaddingValues.withTop(top: Dp) = PaddingValues(top = top, bottom = calculateBottomPadding())
