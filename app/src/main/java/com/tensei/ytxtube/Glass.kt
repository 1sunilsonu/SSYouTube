package com.tensei.ytxtube

import android.app.ActivityManager
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.isRuntimeShaderSupported
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow

object GlassQuality {
    private fun checkRuntimeShaderSafe(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            runCatching { isRuntimeShaderSupported() }.getOrDefault(false)

    @Volatile
    private var deviceSupports = checkRuntimeShaderSafe()

    var effectsSupported by mutableStateOf(deviceSupports)
        private set

    fun init(context: Context) {
        val am = runCatching { context.getSystemService(ActivityManager::class.java) }.getOrNull()
        val hasEnoughRam = runCatching {
            if (am == null) true
            else {
                val info = ActivityManager.MemoryInfo()
                am.getMemoryInfo(info)
                info.totalMem <= 0L || info.totalMem >= 3_500_000_000L
            }
        }.getOrDefault(true)
        deviceSupports = checkRuntimeShaderSafe() && am?.isLowRamDevice != true && hasEnoughRam
        effectsSupported = deviceSupports && GlassSettings.enabled
    }

    fun setEnabled(enabled: Boolean) {
        effectsSupported = deviceSupports && enabled
    }
}

object GlassSettings {
    private const val PREFS = "appearance"
    private const val KEY = "liquid_glass"

    private var prefs: SharedPreferences? = null

    var enabled by mutableStateOf(true)
        private set

    fun init(context: Context) {
        runCatching {
            val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).also { prefs = it }
            enabled = p.getBoolean(KEY, true)
        }.onFailure {
            enabled = false
        }
        GlassQuality.setEnabled(enabled)
    }

    fun updateEnabled(value: Boolean) {
        enabled = value
        runCatching { prefs?.edit()?.putBoolean(KEY, value)?.apply() }
        GlassQuality.setEnabled(value)
    }
}

private val GlassSurfaceSheen = Brush.verticalGradient(
    0f to Color.White.copy(alpha = 0.18f),
    0.45f to Color.Transparent,
    1f to Color.White.copy(alpha = 0.05f),
)

private val FallbackSurfaceSheen = Brush.verticalGradient(
    0f to Color.White.copy(alpha = 0.14f),
    0.5f to Color.Transparent,
    1f to Color.Black.copy(alpha = 0.04f),
)

@Composable
fun glassFill(alpha: Float = 1f): Color {
    if (!GlassQuality.effectsSupported) {
        return MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val isLight = !isSystemInDarkTheme() && ThemeSettings.mode != "dark" && ThemeSettings.mode != "amoled"
    val isAmoled = ThemeSettings.mode == "amoled"
    return when {
        isLight -> Color(0xFFF6F8FC).copy(alpha = (0.72f * alpha).coerceIn(0f, 1f))
        isAmoled -> Color(0xFF0C0E12).copy(alpha = (0.68f * alpha).coerceIn(0f, 1f))
        else -> Color(0xFF161A22).copy(alpha = (0.56f * alpha).coerceIn(0f, 1f))
    }
}

@Composable
fun glassOverlayFill(alpha: Float = 1f): Color =
    if (!GlassQuality.effectsSupported) Color(0xFF1C1C1E) else glassFill(alpha)

val LocalGlassBackdrop = staticCompositionLocalOf<Backdrop?> { null }

@Immutable
data class GlassSpec(
    val shape: Shape,
    val tint: Color,
    val blur: Dp,
    val refractionHeight: Dp,
    val refractionAmount: Dp,
    val shadow: Shadow?,
    val highlight: Highlight?,
    val innerShadow: InnerShadow?,
    val chromaticAberration: Boolean,
)

@Composable
fun glassSpec(
    shape: Shape = androidx.compose.foundation.shape.RoundedCornerShape(26.dp),
    tint: Color = glassFill(),
    blur: Dp = 8.dp,
    refractionHeight: Dp = 14.dp,
    refractionAmount: Dp = 22.dp,
    shadow: Shadow? = Shadow.Default,
    highlight: Highlight? = Highlight.Default,
    innerShadow: InnerShadow? = null,
    chromaticAberration: Boolean = false,
): GlassSpec {
    val supported = GlassQuality.effectsSupported
    val resolvedTint = when {
        !tint.isSpecified -> Color.Transparent
        supported || tint == Color.Transparent -> tint
        else -> tint.copy(alpha = 1f)
    }
    return remember(shape, resolvedTint, blur, refractionHeight, refractionAmount, shadow, highlight, innerShadow, chromaticAberration, supported) {
        GlassSpec(
            shape = shape,
            tint = resolvedTint,
            blur = blur.coerceAtMost(8.dp),
            refractionHeight = refractionHeight.coerceAtMost(14.dp),
            refractionAmount = refractionAmount.coerceAtMost(22.dp),
            shadow = shadow,
            highlight = highlight,
            innerShadow = innerShadow,
            chromaticAberration = chromaticAberration,
        )
    }
}

fun Modifier.liquidGlass(backdrop: Backdrop, spec: GlassSpec): Modifier =
    if (GlassQuality.effectsSupported) {
        drawBackdrop(
            backdrop = backdrop,
            shape = { spec.shape },
            effects = {
                val blurPx = spec.blur.toPx()
                if (blurPx > 0.5f) blur(blurPx)
                val refH = spec.refractionHeight.toPx()
                val refA = spec.refractionAmount.toPx()
                if (refH > 0.5f && refA > 0.5f) {
                    lens(
                        refH,
                        refA,
                        chromaticAberration = spec.chromaticAberration,
                    )
                }
            },
            highlight = spec.highlight?.let { h -> { h } },
            shadow = spec.shadow?.let { s -> { s } },
            innerShadow = spec.innerShadow?.let { s -> { s } },
            onDrawSurface = {
                if (spec.tint.isSpecified) drawRect(spec.tint)
                drawRect(GlassSurfaceSheen)
            },
        )
    } else {
        fallbackGlass(spec)
    }

private fun Modifier.fallbackGlass(spec: GlassSpec): Modifier {
    val bg = when {
        !spec.tint.isSpecified -> Color.Transparent
        spec.tint == Color.Transparent -> Color.Transparent
        else -> spec.tint.copy(alpha = 1f)
    }
    return this
        .clip(spec.shape)
        .background(bg)
        .drawBehind { drawRect(FallbackSurfaceSheen) }
        .border(1.dp, Color.White.copy(alpha = 0.14f), spec.shape)
}
