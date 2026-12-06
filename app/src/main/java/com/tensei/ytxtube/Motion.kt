package com.tensei.ytxtube

import android.content.Context
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp

object Motion {
    val Emphasized = CubicBezierEasing(0.2f, 0.9f, 0.2f, 1f)
    val Morph = CubicBezierEasing(0.35f, 0f, 0.15f, 1.12f)
    const val PageEnterMs = 200
    const val PageRiseMs = 240
    const val PageExitMs = 90

    const val MorphMs = 360

    const val CollapseMs = 240

    const val ControlsHideMs = 2_000L

    const val ScrubChromeMs = 200

    const val HoldSpeedMs = 580L
}

private object ReducedMotionCache {
    @Volatile
    private var cached: Boolean? = null

    fun isReduced(context: Context): Boolean {
        cached?.let { return it }
        val value = runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        }.getOrDefault(1f) == 0f
        cached = value
        return value
    }
}

@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) { ReducedMotionCache.isReduced(context) }
}

internal val TvFocusColor = Color(0xFF3EA6FF)

fun Modifier.tvFocusRing(
    radius: androidx.compose.ui.unit.Dp = 22.dp,
    color: Color = TvFocusColor,
): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    onFocusChanged { focused = it.isFocused }
        .drawWithContent {
            drawContent()
            if (focused) {
                val stroke = 2.dp.toPx()
                drawRoundRect(
                    color = color,
                    topLeft = Offset(stroke / 2f, stroke / 2f),
                    size = Size(size.width - stroke, size.height - stroke),
                    cornerRadius = CornerRadius(radius.toPx(), radius.toPx()),
                    style = Stroke(stroke),
                )
            }
        }
}

/**
 * Zero-allocation pressable modifier: avoids spawning per-item InteractionSource coroutines
 * and Animatable state during fast and slow LazyColumn scrolling.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.pressable(
    enabled: Boolean = true,
    pressedScale: Float = 0.94f,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier = composed {
    if (!enabled) return@composed this
    val view = LocalView.current
    val tv = TvMode.isTv
    this
        .then(if (tv) Modifier.tvFocusRing() else Modifier)
        .combinedClickable(
            interactionSource = null,
            indication = null,
            enabled = true,
            onLongClick = onLongClick?.let { long ->
                {
                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    long()
                }
            },
            onClick = {
                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onClick()
            },
        )
}
