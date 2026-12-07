package com.tensei.ytxtube

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import kotlin.math.abs
import kotlin.math.sign
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

private fun View.navHaptic(
    vibrator: Vibrator?,
    durationMs: Long = 10L,
    amplitude: Int = 110,
) {
    val done = vibrator?.hasVibrator() == true && runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(durationMs, amplitude.coerceIn(1, 255)))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(durationMs)
        }
    }.isSuccess
    if (!done) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
}

/**
 * GPU-cached 3D Convex Water Droplet Lens:
 * - Crystal-clear center so underlying bar/icons show through
 * - Dark-silver refractive optical rim around the edge
 * - Sharp top-left curved white specular crescent + bottom caustic light arc
 */
private fun Modifier.waterDropletSphere(isLightTheme: Boolean): Modifier = drawWithCache {
    val radius = size.height / 2f
    val corner = CornerRadius(radius, radius)
    val minDim = size.minDimension.coerceAtLeast(1f)

    // 1. Clear convex water body with subtle refractive edge darkening
    val clearWaterBody = Brush.radialGradient(
        0.00f to Color.White.copy(alpha = if (isLightTheme) 0.22f else 0.10f),
        0.58f to Color.White.copy(alpha = if (isLightTheme) 0.14f else 0.06f),
        0.84f to Color(0xFF5A6B82).copy(alpha = if (isLightTheme) 0.24f else 0.34f),
        1.00f to Color(0xFF2B3545).copy(alpha = if (isLightTheme) 0.44f else 0.58f),
        center = Offset(size.width * 0.50f, size.height * 0.48f),
        radius = (size.maxDimension * 0.54f).coerceAtLeast(1f),
    )

    // 2. Soft top-left wet light bloom
    val topLeftGlow = Brush.radialGradient(
        colors = listOf(
            Color.White.copy(alpha = if (isLightTheme) 0.85f else 0.55f),
            Color.White.copy(alpha = if (isLightTheme) 0.22f else 0.10f),
            Color.Transparent,
        ),
        center = Offset(size.width * 0.30f, size.height * 0.24f),
        radius = minDim * 0.50f,
    )

    // 3. Bottom caustic light bounce
    val bottomCausticGlow = Brush.radialGradient(
        colors = listOf(
            Color.White.copy(alpha = if (isLightTheme) 0.72f else 0.38f),
            Color(0xFFB8D8FF).copy(alpha = if (isLightTheme) 0.24f else 0.12f),
            Color.Transparent,
        ),
        center = Offset(size.width * 0.54f, size.height * 0.84f),
        radius = minDim * 0.44f,
    )

    // 4. Outer glass meniscus border
    val outerRimBrush = Brush.verticalGradient(
        0.0f to Color.White.copy(alpha = if (isLightTheme) 0.98f else 0.76f),
        0.48f to Color(0xFF6B7B92).copy(alpha = if (isLightTheme) 0.46f else 0.32f),
        1.0f to Color.White.copy(alpha = if (isLightTheme) 0.92f else 0.62f),
    )

    // 5. Curved specular crescent highlight (top-left) & caustic arc (bottom)
    val topCrescentBrush = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = if (isLightTheme) 0.98f else 0.82f),
            Color.White.copy(alpha = 0.0f),
        ),
        start = Offset(size.width * 0.16f, size.height * 0.14f),
        end = Offset(size.width * 0.72f, size.height * 0.52f),
    )
    val bottomCrescentBrush = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.0f),
            Color.White.copy(alpha = if (isLightTheme) 0.90f else 0.58f),
            Color.White.copy(alpha = 0.0f),
        ),
        start = Offset(size.width * 0.22f, size.height * 0.86f),
        end = Offset(size.width * 0.78f, size.height * 0.86f),
    )

    val outerStrokePx = 1.4.dp.toPx()
    val crescentStrokePx = 2.1.dp.toPx()
    val insetPx = 3.2.dp.toPx()

    onDrawBehind {
        drawRoundRect(brush = clearWaterBody, cornerRadius = corner)
        drawRoundRect(brush = topLeftGlow, cornerRadius = corner)
        drawRoundRect(brush = bottomCausticGlow, cornerRadius = corner)
        drawRoundRect(brush = outerRimBrush, cornerRadius = corner, style = Stroke(width = outerStrokePx))

        val arcW = (size.width - insetPx * 2f).coerceAtLeast(4f)
        val arcH = (size.height - insetPx * 2f).coerceAtLeast(4f)
        drawArc(
            brush = topCrescentBrush,
            startAngle = 195f,
            sweepAngle = 105f,
            useCenter = false,
            topLeft = Offset(insetPx, insetPx),
            size = Size(arcW, arcH),
            style = Stroke(width = crescentStrokePx, cap = StrokeCap.Round),
        )
        drawArc(
            brush = bottomCrescentBrush,
            startAngle = 38f,
            sweepAngle = 104f,
            useCenter = false,
            topLeft = Offset(insetPx, insetPx),
            size = Size(arcW, arcH),
            style = Stroke(width = crescentStrokePx * 0.85f, cap = StrokeCap.Round),
        )
    }
}

internal val LocalLiquidBottomTabScale =
    staticCompositionLocalOf { { 1f } }

@Composable
fun RowScope.LiquidBottomTab(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val scale = LocalLiquidBottomTabScale.current
    val view = LocalView.current
    val vibrator = remember(view.context) {
        view.context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }
    Column(
        modifier
            .then(if (TvMode.isTv) Modifier.tvFocusRing(radius = 20.dp) else Modifier)
            .clip(Capsule())
            .clickable(
                interactionSource = null,
                indication = null,
                role = Role.Tab,
                onClick = {
                    view.navHaptic(vibrator, 10L, 120)
                    onClick()
                }
            )
            .fillMaxHeight()
            .weight(1f)
            .graphicsLayer {
                val lensMagnify = if (selected) 1.07f else 1f
                val s = scale() * lensMagnify
                scaleX = s
                scaleY = s
            },
        verticalArrangement = Arrangement.spacedBy(2f.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content
    )
}

@Composable
fun LiquidBottomTabs(
    selectedTabIndex: () -> Int,
    onTabSelected: (index: Int) -> Unit,
    backdrop: Backdrop,
    tabsCount: Int,
    modifier: Modifier = Modifier,
    isDarkSurface: Boolean = false,
    content: @Composable RowScope.() -> Unit
) {
    val isLightTheme = !isDarkSurface && !isSystemInDarkTheme() && ThemeSettings.mode != "dark" && ThemeSettings.mode != "amoled"
    val isAmoled = ThemeSettings.mode == "amoled"
    val glassSupported = GlassQuality.effectsSupported
    val solidContainer = if (isAmoled) Color.Black else MaterialTheme.colorScheme.surfaceContainer
    // Smoked translucent glass track (like Design #3) so the clear 3D water droplet pops vividly
    val containerColor = when {
        !glassSupported -> solidContainer
        isAmoled -> Color(0xFF0A0A0C).copy(alpha = 0.72f)
        isLightTheme -> Color(0xFF3A4250).copy(alpha = 0.24f)
        else -> Color(0xFF14171F).copy(alpha = 0.62f)
    }

    // Outer container is 68.dp tall while glass bar is 60.dp tall -> 68.dp droplet bulges 4.dp above & below!
    BoxWithConstraints(
        modifier.height(68.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        val density = LocalDensity.current
        val horizontalPadPx = with(density) { 8f.dp.toPx() }
        val tabWidthPx = (constraints.maxWidth.toFloat() - horizontalPadPx) / tabsCount
        val dropletSizeDp = 68.dp
        val dropletSizePx = with(density) { dropletSizeDp.toPx() }
        val dropletCenterOffsetPx = (tabWidthPx - dropletSizePx) / 2f

        val offsetAnimation = remember { Animatable(0f) }
        val panelOffset by remember(density) {
            derivedStateOf {
                val fraction = (offsetAnimation.value / constraints.maxWidth).fastCoerceIn(-1f, 1f)
                with(density) {
                    4f.dp.toPx() * fraction.sign * EaseOut.transform(abs(fraction))
                }
            }
        }

        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val animationScope = rememberCoroutineScope()
        val view = LocalView.current
        val vibrator = remember(view.context) {
            view.context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        var currentIndex by remember(selectedTabIndex) {
            mutableIntStateOf(selectedTabIndex())
        }
        val dampedDragAnimation = remember(animationScope) {
            DampedDragAnimation(
                animationScope = animationScope,
                initialValue = selectedTabIndex().toFloat(),
                valueRange = 0f..(tabsCount - 1).toFloat(),
                visibilityThreshold = 0.001f,
                initialScale = 1f,
                pressedScale = 1.18f,
                onDragStarted = {
                    view.navHaptic(vibrator, 14L, 150)
                },
                onDragStopped = {
                    val targetIndex = targetValue.fastRoundToInt().fastCoerceIn(0, tabsCount - 1)
                    view.navHaptic(vibrator, 16L, 170)
                    currentIndex = targetIndex
                    animateToValue(targetIndex.toFloat())
                    animationScope.launch {
                        offsetAnimation.animateTo(
                            0f,
                            spring(1f, 320f, 0.5f)
                        )
                    }
                },
                onDrag = { _, dragAmount ->
                    val before = targetValue.fastRoundToInt()
                    updateValue(
                        (targetValue + dragAmount.x / tabWidthPx * if (isLtr) 1f else -1f)
                            .fastCoerceIn(0f, (tabsCount - 1).toFloat())
                    )

                    if (targetValue.fastRoundToInt() != before) {
                        view.navHaptic(vibrator, 12L, 150)
                    }
                    animationScope.launch {
                        offsetAnimation.snapTo(offsetAnimation.value + dragAmount.x)
                    }
                }
            )
        }
        LaunchedEffect(selectedTabIndex) {
            snapshotFlow { selectedTabIndex() }
                .collectLatest { index ->
                    currentIndex = index
                    if (dampedDragAnimation.targetValue != index.toFloat()) {
                        dampedDragAnimation.animateToValue(index.toFloat())
                    }
                }
        }
        LaunchedEffect(dampedDragAnimation) {
            snapshotFlow { currentIndex }
                .drop(1)
                .collectLatest { index ->
                    dampedDragAnimation.animateToValue(index.toFloat())
                    onTabSelected(index)
                }
        }

        val interactiveHighlight = remember(animationScope) {
            InteractiveHighlight(
                animationScope = animationScope,
                position = { size, _ ->
                    Offset(
                        if (isLtr) (dampedDragAnimation.value + 0.5f) * tabWidthPx + panelOffset
                        else size.width - (dampedDragAnimation.value + 0.5f) * tabWidthPx + panelOffset,
                        size.height / 2f
                    )
                }
            )
        }

        val trackRimBrush = remember(isLightTheme) {
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = if (isLightTheme) 0.88f else 0.36f),
                    Color.White.copy(alpha = if (isLightTheme) 0.28f else 0.10f),
                )
            )
        }

        // Smoked translucent glass capsule track (60.dp)
        Box(
            Modifier
                .graphicsLayer {
                    translationX = panelOffset
                    val progress = dampedDragAnimation.pressProgress
                    val scale = lerp(1f, 1f + 8f.dp.toPx() / size.width.coerceAtLeast(1f), progress)
                    scaleX = scale
                    scaleY = scale
                }
                .then(
                    if (glassSupported) {
                        Modifier
                            .shadow(
                                elevation = 8.dp,
                                shape = Capsule(),
                                ambientColor = Color.Black.copy(alpha = 0.28f),
                                spotColor = Color.Black.copy(alpha = 0.28f),
                            )
                            .drawBackdrop(
                                backdrop = backdrop,
                                shape = { Capsule() },
                                effects = {
                                    blur(7.5f.dp.toPx())
                                    lens(11f.dp.toPx(), 14f.dp.toPx())
                                },
                                onDrawSurface = { drawRect(containerColor) }
                            )
                            .border(1.dp, trackRimBrush, Capsule())
                    } else {
                        Modifier
                            .clip(Capsule())
                            .background(containerColor)
                            .border(
                                1.dp,
                                if (isLightTheme) Color.White.copy(alpha = 0.90f) else MaterialTheme.colorScheme.outlineVariant,
                                Capsule(),
                            )
                    }
                )
                .then(interactiveHighlight.modifier)
                .height(60f.dp)
                .fillMaxWidth()
        )

        // Bulging 3D Circular Water Droplet Sphere (68.dp diameter -> extends 4.dp above & below track)
        val isDropletAnimating = dampedDragAnimation.pressProgress > 0.01f ||
            abs(dampedDragAnimation.value - dampedDragAnimation.targetValue) > 0.02f
        Box(
            Modifier
                .padding(horizontal = 4f.dp)
                .graphicsLayer {
                    val slotX = if (isLtr) dampedDragAnimation.value * tabWidthPx
                    else size.width - (dampedDragAnimation.value + 1f) * tabWidthPx
                    translationX = slotX + dropletCenterOffsetPx + panelOffset
                    scaleX = dampedDragAnimation.scaleX
                    scaleY = dampedDragAnimation.scaleY
                    val velocity = dampedDragAnimation.velocity / 10f
                    scaleX /= 1f - (velocity * 0.75f).fastCoerceIn(-0.22f, 0.22f)
                    scaleY *= 1f - (velocity * 0.28f).fastCoerceIn(-0.22f, 0.22f)
                }
                .then(
                    if (glassSupported && isDropletAnimating) {
                        Modifier
                            .shadow(8.dp, CircleShape)
                            .drawBackdrop(
                                backdrop = backdrop,
                                shape = { CircleShape },
                                effects = {
                                    val progress = dampedDragAnimation.pressProgress.coerceAtLeast(0.55f)
                                    lens(
                                        14f.dp.toPx() * progress,
                                        20f.dp.toPx() * progress,
                                        chromaticAberration = true
                                    )
                                },
                                highlight = {
                                    Highlight.Default.copy(alpha = if (isLightTheme) 0.92f else 0.56f)
                                },
                                shadow = {
                                    Shadow(alpha = if (isLightTheme) 0.18f else 0.32f)
                                },
                                innerShadow = {
                                    InnerShadow(radius = 6f.dp, alpha = 0.65f)
                                },
                                onDrawSurface = {
                                    drawRect(Color.White.copy(alpha = 0.06f))
                                }
                            )
                            .waterDropletSphere(isLightTheme)
                    } else if (glassSupported) {
                        Modifier
                            .shadow(
                                elevation = 7.dp,
                                shape = CircleShape,
                                ambientColor = Color.Black.copy(alpha = 0.30f),
                                spotColor = Color.Black.copy(alpha = 0.30f),
                            )
                            .clip(CircleShape)
                            .waterDropletSphere(isLightTheme)
                    } else {
                        Modifier
                            .clip(CircleShape)
                            .background(if (isLightTheme) Color.White else MaterialTheme.colorScheme.surfaceContainerHighest)
                    }
                )
                .size(dropletSizeDp)
        )

        CompositionLocalProvider(
            LocalLiquidBottomTabScale provides {
                lerp(1f, 1.12f, dampedDragAnimation.pressProgress)
            }
        ) {
            Row(
                Modifier
                    .graphicsLayer {
                        translationX = panelOffset
                    }
                    .then(interactiveHighlight.gestureModifier)
                    .then(dampedDragAnimation.modifier)
                    .height(60f.dp)
                    .fillMaxWidth()
                    .padding(4f.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = content
            )
        }
    }
}

@Composable
fun LiquidBottomBar(
    selectedTabIndex: () -> Int,
    onTabSelected: (index: Int) -> Unit,
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    tabsCount: Int = Tab.entries.size,
    isDarkSurface: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    LiquidBottomTabs(
        selectedTabIndex = selectedTabIndex,
        onTabSelected = onTabSelected,
        backdrop = backdrop,
        tabsCount = tabsCount,
        modifier = modifier,
        isDarkSurface = isDarkSurface,
        content = content
    )
}

@Composable
fun RowScope.LiquidNavTab(
    tab: Tab,
    selected: Boolean,
    isDarkSurface: Boolean = false,
    onClick: () -> Unit
) {
    val isLightTheme = !isDarkSurface && !isSystemInDarkTheme() && ThemeSettings.mode != "dark" && ThemeSettings.mode != "amoled"
    val selectedRed = if (isLightTheme) Color(0xFFE52D27) else Color(0xFFFF2B2B)
    val contentColor = when {
        selected -> selectedRed
        isLightTheme -> Color(0xFF141820).copy(alpha = 0.88f)
        else -> Color.White.copy(alpha = 0.92f)
    }
    val active = tab == Tab.Downloads && Downloads.busy

    LiquidBottomTab(onClick = onClick, selected = selected) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(26.dp)
        ) {
            if (active) {
                CircularProgressIndicator(
                    progress = { Downloads.progress },
                    color = contentColor,
                    strokeWidth = 1.5.dp,
                    modifier = Modifier.size(24.dp)
                )
            }
            Icon(
                if (selected) tab.selectedIcon else tab.icon,
                contentDescription = tab.label,
                tint = contentColor,
                modifier = Modifier.size(if (active) 17.dp else 21.dp)
            )
        }

        BasicText(
            text = tab.label,
            modifier = Modifier.fillMaxWidth(),
            style = TextStyle(
                color = contentColor,
                fontSize = 10.5.sp,
                letterSpacing = 0.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
            softWrap = false,
            autoSize = TextAutoSize.StepBased(
                minFontSize = 8.sp,
                maxFontSize = 10.5.sp,
                stepSize = 0.5.sp,
            ),
        )
    }
}

@Composable
fun LiquidGlassSliderTabs(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    backdrop: Backdrop?,
    modifier: Modifier = Modifier,
    height: Dp = 38.dp,
    fontSize: TextUnit = 12.5.sp,
    accentSelectedText: Boolean = false,
) {
    if (options.isEmpty()) return
    val tabsCount = options.size
    val safeSelected = selectedIndex.coerceIn(0, tabsCount - 1)
    val isLightTheme = !isSystemInDarkTheme() && ThemeSettings.mode != "dark" && ThemeSettings.mode != "amoled"
    val isAmoled = ThemeSettings.mode == "amoled"
    val glassSupported = backdrop != null && GlassQuality.effectsSupported

    // Pastel cyan-to-rose frosted glass track matching Design #3 top filter bar
    val trackBrush = remember(isLightTheme, isAmoled) {
        when {
            isLightTheme -> Brush.horizontalGradient(
                listOf(
                    Color(0xFFCDE7F6).copy(alpha = 0.90f),
                    Color(0xFFE3EBF6).copy(alpha = 0.90f),
                    Color(0xFFF3D7E2).copy(alpha = 0.90f),
                )
            )
            isAmoled -> Brush.horizontalGradient(
                listOf(
                    Color(0xFF101822).copy(alpha = 0.88f),
                    Color(0xFF1A151E).copy(alpha = 0.88f),
                )
            )
            else -> Brush.horizontalGradient(
                listOf(
                    Color(0xFF1A2838).copy(alpha = 0.84f),
                    Color(0xFF222735).copy(alpha = 0.84f),
                    Color(0xFF32202B).copy(alpha = 0.84f),
                )
            )
        }
    }
    val trackBorder = when {
        isLightTheme -> Color.White.copy(alpha = 0.96f)
        isAmoled -> Color.White.copy(alpha = 0.22f)
        else -> Color.White.copy(alpha = 0.20f)
    }

    val dropletHeight = height + 8.dp
    // Outer container is 8.dp taller than track so the 3D water droplet bulges 4.dp above & below!
    BoxWithConstraints(
        modifier = modifier.fillMaxWidth().height(dropletHeight),
        contentAlignment = Alignment.CenterStart,
    ) {
        val density = LocalDensity.current
        val padPx = with(density) { 6.dp.toPx() }
        val tabWidthPx = ((constraints.maxWidth.toFloat() - padPx).coerceAtLeast(1f)) / tabsCount
        val dropletHeightPx = with(density) { dropletHeight.toPx() }
        val dropletWidthDp = with(density) { maxOf(dropletHeightPx, tabWidthPx * 0.94f).toDp() }
        val dropletWidthPx = with(density) { dropletWidthDp.toPx() }
        val dropletCenterOffsetPx = (tabWidthPx - dropletWidthPx) / 2f

        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val animationScope = rememberCoroutineScope()
        val view = LocalView.current
        val vibrator = remember(view.context) {
            view.context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }

        val offsetAnimation = remember { Animatable(0f) }
        val panelOffset by remember(density) {
            derivedStateOf {
                val fraction = (offsetAnimation.value / constraints.maxWidth.coerceAtLeast(1)).fastCoerceIn(-1f, 1f)
                with(density) {
                    2.5.dp.toPx() * fraction.sign * EaseOut.transform(abs(fraction))
                }
            }
        }

        var currentIndex by remember { mutableIntStateOf(safeSelected) }
        val dampedDragAnimation = remember(animationScope, tabsCount) {
            DampedDragAnimation(
                animationScope = animationScope,
                initialValue = safeSelected.toFloat(),
                valueRange = 0f..(tabsCount - 1).toFloat(),
                visibilityThreshold = 0.001f,
                initialScale = 1f,
                pressedScale = 1.12f,
                onDragStarted = {
                    view.navHaptic(vibrator, 10L, 110)
                },
                onDragStopped = {
                    val targetIndex = targetValue.fastRoundToInt().fastCoerceIn(0, tabsCount - 1)
                    view.navHaptic(vibrator, 12L, 130)
                    currentIndex = targetIndex
                    animateToValue(targetIndex.toFloat())
                    animationScope.launch {
                        offsetAnimation.animateTo(0f, spring(1f, 320f, 0.5f))
                    }
                },
                onDrag = { _, dragAmount ->
                    val before = targetValue.fastRoundToInt()
                    updateValue(
                        (targetValue + dragAmount.x / tabWidthPx * if (isLtr) 1f else -1f)
                            .fastCoerceIn(0f, (tabsCount - 1).toFloat())
                    )
                    if (targetValue.fastRoundToInt() != before) {
                        view.navHaptic(vibrator, 9L, 110)
                    }
                    animationScope.launch {
                        offsetAnimation.snapTo(offsetAnimation.value + dragAmount.x)
                    }
                }
            )
        }

        LaunchedEffect(safeSelected) {
            currentIndex = safeSelected
            if (dampedDragAnimation.targetValue != safeSelected.toFloat()) {
                dampedDragAnimation.animateToValue(safeSelected.toFloat())
            }
        }
        LaunchedEffect(dampedDragAnimation) {
            snapshotFlow { currentIndex }
                .drop(1)
                .collectLatest { index ->
                    dampedDragAnimation.animateToValue(index.toFloat())
                    onSelect(index)
                }
        }

        val interactiveHighlight = remember(animationScope) {
            InteractiveHighlight(
                animationScope = animationScope,
                position = { size, _ ->
                    Offset(
                        if (isLtr) (dampedDragAnimation.value + 0.5f) * tabWidthPx + panelOffset
                        else size.width - (dampedDragAnimation.value + 0.5f) * tabWidthPx + panelOffset,
                        size.height / 2f
                    )
                }
            )
        }

        // Frosted pastel glass track
        Box(
            Modifier
                .graphicsLayer { translationX = panelOffset }
                .shadow(
                    elevation = if (isLightTheme) 5.dp else 4.dp,
                    shape = Capsule(),
                    ambientColor = Color.Black.copy(alpha = 0.16f),
                    spotColor = Color.Black.copy(alpha = 0.16f),
                )
                .then(
                    if (glassSupported && backdrop != null) {
                        Modifier
                            .drawBackdrop(
                                backdrop = backdrop,
                                shape = { Capsule() },
                                effects = {
                                    blur(7f.dp.toPx())
                                    lens(8f.dp.toPx(), 10f.dp.toPx())
                                },
                                onDrawSurface = { drawRect(trackBrush) }
                            )
                            .border(1.dp, trackBorder, Capsule())
                    } else {
                        Modifier
                            .clip(Capsule())
                            .background(trackBrush)
                            .border(1.dp, trackBorder, Capsule())
                    }
                )
                .then(interactiveHighlight.modifier)
                .height(height)
                .fillMaxWidth()
        )

        // Bulging 3D Water Droplet Bubble on Top Filter Tabs (extends 4.dp above & below track)
        val isDropletAnimating = dampedDragAnimation.pressProgress > 0.01f ||
            abs(dampedDragAnimation.value - dampedDragAnimation.targetValue) > 0.02f
        Box(
            Modifier
                .padding(horizontal = 3.dp)
                .graphicsLayer {
                    val slotX = if (isLtr) dampedDragAnimation.value * tabWidthPx
                    else size.width - (dampedDragAnimation.value + 1f) * tabWidthPx
                    translationX = slotX + dropletCenterOffsetPx + panelOffset
                    scaleX = dampedDragAnimation.scaleX
                    scaleY = dampedDragAnimation.scaleY
                    val velocity = dampedDragAnimation.velocity / 10f
                    scaleX /= 1f - (velocity * 0.65f).fastCoerceIn(-0.18f, 0.18f)
                    scaleY *= 1f - (velocity * 0.22f).fastCoerceIn(-0.18f, 0.18f)
                }
                .then(
                    if (glassSupported && backdrop != null && isDropletAnimating) {
                        Modifier
                            .shadow(6.dp, CircleShape)
                            .drawBackdrop(
                                backdrop = backdrop,
                                shape = { CircleShape },
                                effects = {
                                    val progress = dampedDragAnimation.pressProgress.coerceAtLeast(0.50f)
                                    lens(
                                        10f.dp.toPx() * progress,
                                        16f.dp.toPx() * progress,
                                        chromaticAberration = true
                                    )
                                },
                                highlight = {
                                    Highlight.Default.copy(alpha = if (isLightTheme) 0.90f else 0.50f)
                                },
                                shadow = {
                                    Shadow(alpha = if (isLightTheme) 0.16f else 0.28f)
                                },
                                onDrawSurface = {
                                    drawRect(Color.White.copy(alpha = 0.06f))
                                }
                            )
                            .waterDropletSphere(isLightTheme)
                    } else {
                        Modifier
                            .shadow(
                                elevation = 6.dp,
                                shape = CircleShape,
                                ambientColor = Color.Black.copy(alpha = 0.24f),
                                spotColor = Color.Black.copy(alpha = 0.24f),
                            )
                            .clip(CircleShape)
                            .waterDropletSphere(isLightTheme)
                    }
                )
                .height(dropletHeight)
                .width(dropletWidthDp)
        )

        val activeVisualIndex = dampedDragAnimation.value.fastRoundToInt().fastCoerceIn(0, tabsCount - 1)
        Row(
            Modifier
                .graphicsLayer { translationX = panelOffset }
                .then(interactiveHighlight.gestureModifier)
                .then(dampedDragAnimation.modifier)
                .height(height)
                .fillMaxWidth()
                .padding(horizontal = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEachIndexed { index, label ->
                val isSelected = index == activeVisualIndex
                val textColor = when {
                    isSelected && accentSelectedText -> if (isLightTheme) Color(0xFFE52D27) else Color(0xFFFF3B3B)
                    isSelected && isLightTheme -> Color(0xFF0E1015)
                    isSelected -> Color.White
                    isLightTheme -> Color(0xFF1A1F28).copy(alpha = 0.82f)
                    else -> Color.White.copy(alpha = 0.80f)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(Capsule())
                        .clickable(
                            interactionSource = null,
                            indication = null,
                            role = Role.Tab,
                            onClick = {
                                view.navHaptic(vibrator, 9L, 100)
                                onSelect(index)
                            }
                        )
                        .graphicsLayer {
                            val s = if (isSelected) 1.06f else 1f
                            scaleX = s
                            scaleY = s
                        }
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        text = label,
                        modifier = Modifier.fillMaxWidth(),
                        style = TextStyle(
                            color = textColor,
                            fontSize = fontSize,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                        ),
                        maxLines = 1,
                        softWrap = false,
                        autoSize = TextAutoSize.StepBased(
                            minFontSize = 9.sp,
                            maxFontSize = fontSize,
                            stepSize = 0.5.sp,
                        ),
                    )
                }
            }
        }
    }
}
