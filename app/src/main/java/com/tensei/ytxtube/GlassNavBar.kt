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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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

internal val LocalLiquidBottomTabScale =
    staticCompositionLocalOf { { 1f } }

@Composable
fun RowScope.LiquidBottomTab(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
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
                val s = scale()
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
    val containerColor = when {
        !glassSupported -> solidContainer
        isAmoled -> Color(0xFF0A0A0C).copy(alpha = 0.76f)
        isLightTheme -> Color(0xFFF2F4F8).copy(alpha = 0.80f)
        else -> Color(0xFF141416).copy(alpha = 0.68f)
    }

    BoxWithConstraints(
        modifier,
        contentAlignment = Alignment.CenterStart
    ) {
        val density = LocalDensity.current
        val tabWidth = with(density) {
            (constraints.maxWidth.toFloat() - 8f.dp.toPx()) / tabsCount
        }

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
                pressedScale = 76f / 56f,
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
                        (targetValue + dragAmount.x / tabWidth * if (isLtr) 1f else -1f)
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
                        if (isLtr) (dampedDragAnimation.value + 0.5f) * tabWidth + panelOffset
                        else size.width - (dampedDragAnimation.value + 0.5f) * tabWidth + panelOffset,
                        size.height / 2f
                    )
                }
            )
        }

        val rimBrush = remember(isLightTheme) {
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = if (isLightTheme) 0.95f else 0.34f),
                    Color.White.copy(alpha = if (isLightTheme) 0.35f else 0.08f),
                )
            )
        }

        Box(
            Modifier
                .graphicsLayer {
                    translationX = panelOffset
                    val progress = dampedDragAnimation.pressProgress
                    val scale = lerp(1f, 1f + 10f.dp.toPx() / size.width.coerceAtLeast(1f), progress)
                    scaleX = scale
                    scaleY = scale
                }
                .then(
                    if (glassSupported) {
                        Modifier
                            .shadow(if (isLightTheme) 6.dp else 10.dp, Capsule(), ambientColor = Color.Black.copy(alpha = 0.28f), spotColor = Color.Black.copy(alpha = 0.28f))
                            .drawBackdrop(
                                backdrop = backdrop,
                                shape = { Capsule() },
                                effects = {
                                    blur(6.5f.dp.toPx())
                                    lens(10f.dp.toPx(), 12f.dp.toPx())
                                },
                                onDrawSurface = { drawRect(containerColor) }
                            )
                            .border(1.dp, rimBrush, Capsule())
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
                .height(62f.dp)
                .fillMaxWidth()
        )
        val isDraggingPill = dampedDragAnimation.pressProgress > 0.01f
        Box(
            Modifier
                .padding(horizontal = 4f.dp)
                .graphicsLayer {
                    translationX =
                        if (isLtr) dampedDragAnimation.value * tabWidth + panelOffset
                        else size.width - (dampedDragAnimation.value + 1f) * tabWidth + panelOffset
                    scaleX = dampedDragAnimation.scaleX
                    scaleY = dampedDragAnimation.scaleY
                    val velocity = dampedDragAnimation.velocity / 10f
                    scaleX /= 1f - (velocity * 0.75f).fastCoerceIn(-0.2f, 0.2f)
                    scaleY *= 1f - (velocity * 0.25f).fastCoerceIn(-0.2f, 0.2f)
                }
                .then(
                    if (glassSupported && isDraggingPill) {
                        Modifier.drawBackdrop(
                            backdrop = backdrop,
                            shape = { Capsule() },
                            effects = {
                                val progress = dampedDragAnimation.pressProgress
                                if (progress < 0.999f) blur(7f.dp.toPx() * (1f - progress))
                                lens(
                                    8f.dp.toPx() * progress,
                                    12f.dp.toPx() * progress,
                                    chromaticAberration = false
                                )
                            },
                            highlight = {
                                val progress = dampedDragAnimation.pressProgress
                                Highlight.Default.copy(alpha = (if (isLightTheme) 0.70f else 0.26f) + 0.24f * progress)
                            },
                            shadow = {
                                val progress = dampedDragAnimation.pressProgress
                                Shadow(alpha = (if (isLightTheme) 0.10f else 0.20f) + progress * 0.20f)
                            },
                            innerShadow = {
                                val progress = dampedDragAnimation.pressProgress
                                InnerShadow(
                                    radius = 6f.dp * progress,
                                    alpha = progress * 0.8f
                                )
                            },
                            onDrawSurface = {
                                val progress = dampedDragAnimation.pressProgress
                                drawRect(
                                    if (isLightTheme) Color.White.copy(alpha = 0.90f)
                                    else Color.Black.copy(alpha = 0.44f),
                                    alpha = 1f - progress
                                )
                                drawRect(
                                    if (isLightTheme) Color.White.copy(alpha = 0.20f * progress)
                                    else Color.Black.copy(alpha = 0.04f * progress)
                                )
                            }
                        )
                    } else if (glassSupported) {
                        Modifier
                            .shadow(if (isLightTheme) 3.dp else 2.dp, Capsule())
                            .clip(Capsule())
                            .background(
                                if (isLightTheme) Color.White.copy(alpha = 0.88f)
                                else Color.White.copy(alpha = 0.14f)
                            )
                            .border(
                                0.75.dp,
                                if (isLightTheme) Color.White else Color.White.copy(alpha = 0.28f),
                                Capsule()
                            )
                    } else {
                        Modifier
                            .clip(Capsule())
                            .background(if (isLightTheme) Color.White else MaterialTheme.colorScheme.surfaceContainerHighest)
                    }
                )
                .height(54f.dp)
                .fillMaxWidth(1f / tabsCount)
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
                    .height(62f.dp)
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
        isLightTheme -> Color(0xFF1A1D24).copy(alpha = 0.78f)
        else -> Color.White.copy(alpha = 0.92f)
    }
    val active = tab == Tab.Downloads && Downloads.busy

    LiquidBottomTab(onClick = onClick) {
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
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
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
    height: Dp = 40.dp,
    fontSize: TextUnit = 12.5.sp,
    accentSelectedText: Boolean = false,
) {
    if (options.isEmpty()) return
    val tabsCount = options.size
    val safeSelected = selectedIndex.coerceIn(0, tabsCount - 1)
    val isLightTheme = !isSystemInDarkTheme() && ThemeSettings.mode != "dark" && ThemeSettings.mode != "amoled"
    val isAmoled = ThemeSettings.mode == "amoled"
    val glassSupported = backdrop != null && GlassQuality.effectsSupported

    val trackColor = when {
        isLightTheme -> Color(0xFFE5E8F0).copy(alpha = 0.76f)
        isAmoled -> Color(0xFF0A0B0F).copy(alpha = 0.80f)
        else -> Color(0xFF151820).copy(alpha = 0.68f)
    }
    val trackBorder = when {
        isLightTheme -> Color.White.copy(alpha = 0.92f)
        isAmoled -> Color.White.copy(alpha = 0.18f)
        else -> Color.White.copy(alpha = 0.16f)
    }
    val pillColor = when {
        isLightTheme -> Color.White.copy(alpha = 0.92f)
        isAmoled -> Color(0xFF1D2029).copy(alpha = 0.88f)
        else -> Color(0xFF282D3A).copy(alpha = 0.82f)
    }

    BoxWithConstraints(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.CenterStart,
    ) {
        val density = LocalDensity.current
        val padPx = with(density) { 6.dp.toPx() }
        val tabWidth = ((constraints.maxWidth.toFloat() - padPx).coerceAtLeast(1f)) / tabsCount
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
                pressedScale = 1.07f,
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
                        (targetValue + dragAmount.x / tabWidth * if (isLtr) 1f else -1f)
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
                        if (isLtr) (dampedDragAnimation.value + 0.5f) * tabWidth + panelOffset
                        else size.width - (dampedDragAnimation.value + 0.5f) * tabWidth + panelOffset,
                        size.height / 2f
                    )
                }
            )
        }

        Box(
            Modifier
                .graphicsLayer { translationX = panelOffset }
                .then(
                    if (glassSupported && backdrop != null) {
                        Modifier.drawBackdrop(
                            backdrop = backdrop,
                            shape = { Capsule() },
                            effects = {
                                blur(8f.dp.toPx())
                                lens(8f.dp.toPx(), 10f.dp.toPx())
                            },
                            highlight = {
                                Highlight.Default.copy(alpha = if (isLightTheme) 0.72f else 0.28f)
                            },
                            shadow = {
                                Shadow(alpha = if (isLightTheme) 0.10f else 0.22f)
                            },
                            onDrawSurface = { drawRect(trackColor) }
                        )
                    } else {
                        Modifier
                            .clip(Capsule())
                            .background(trackColor)
                            .border(1.dp, trackBorder, Capsule())
                    }
                )
                .then(interactiveHighlight.modifier)
                .height(height)
                .fillMaxWidth()
        )

        val pillHeight = (height - 6.dp).coerceAtLeast(24.dp)
        val isDraggingSliderPill = dampedDragAnimation.pressProgress > 0.01f
        Box(
            Modifier
                .padding(horizontal = 3.dp)
                .graphicsLayer {
                    translationX =
                        if (isLtr) dampedDragAnimation.value * tabWidth + panelOffset
                        else size.width - (dampedDragAnimation.value + 1f) * tabWidth + panelOffset
                    scaleX = dampedDragAnimation.scaleX
                    scaleY = dampedDragAnimation.scaleY
                    val velocity = dampedDragAnimation.velocity / 10f
                    scaleX /= 1f - (velocity * 0.65f).fastCoerceIn(-0.18f, 0.18f)
                    scaleY *= 1f - (velocity * 0.22f).fastCoerceIn(-0.18f, 0.18f)
                }
                .then(
                    if (glassSupported && backdrop != null && isDraggingSliderPill) {
                        Modifier.drawBackdrop(
                            backdrop = backdrop,
                            shape = { Capsule() },
                            effects = {
                                val progress = dampedDragAnimation.pressProgress
                                if (progress < 0.999f) blur(7f.dp.toPx() * (1f - progress))
                                lens(
                                    7f.dp.toPx() * progress,
                                    10f.dp.toPx() * progress,
                                    chromaticAberration = false
                                )
                            },
                            highlight = {
                                Highlight.Default.copy(alpha = if (isLightTheme) 0.80f else 0.36f)
                            },
                            shadow = {
                                Shadow(alpha = if (isLightTheme) 0.12f else 0.26f)
                            },
                            onDrawSurface = { drawRect(pillColor) }
                        )
                    } else {
                        Modifier
                            .shadow(if (isLightTheme) 4.dp else 2.dp, Capsule())
                            .clip(Capsule())
                            .background(pillColor)
                            .border(
                                1.dp,
                                if (isLightTheme) Color.White else Color.White.copy(alpha = 0.24f),
                                Capsule()
                            )
                    }
                )
                .height(pillHeight)
                .fillMaxWidth(1f / tabsCount)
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
                    isLightTheme -> Color(0xFF1E222B).copy(alpha = 0.72f)
                    else -> Color.White.copy(alpha = 0.72f)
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
